package com.example.engine.glb

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class CacheSummary(
    val cachedFiles: Int,
    val totalFiles: Int,
    val totalSizeMb: Float
)

data class LoadingProgressState(
    val progressPercent: Int = 0,
    val elapsedSeconds: Float = 0f,
    val estimatedRemainingSeconds: Float = 0f,
    val statusLines: List<String> = listOf("Initializing MindVerse 3D Asset Loader..."),
    val isFinished: Boolean = false,
    val usedSafeMode: Boolean = false,
    val loadedCount: Int = 0,
    val totalCount: Int = GlbAssetId.entries.size,
    val downloadedMb: Float = 0f,
    val speedMbps: Float = 0f
)

class GlbDownloader(private val context: Context) {
    private val cacheDir: File = File(context.filesDir, "glb_cache").apply { mkdirs() }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun getCacheSummary(): CacheSummary {
        var count = 0
        var bytes = 0L
        for (asset in GlbAssetId.entries) {
            val f = File(cacheDir, asset.fileName)
            if (isValidCachedGlb(f)) {
                count++
                bytes += f.length()
            }
        }
        return CacheSummary(
            cachedFiles = count,
            totalFiles = GlbAssetId.entries.size,
            totalSizeMb = bytes / (1024f * 1024f)
        )
    }

    fun clearCorruptOrAllCache() {
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    suspend fun downloadOnlyAllAssets(
        onProgress: (LoadingProgressState) -> Unit
    ): CacheSummary = withContext(Dispatchers.IO) {
        downloadAllInternal(parseAfterDownload = false, onProgress = onProgress)
        getCacheSummary()
    }

    suspend fun loadAllAssets(
        safeModeOnly: Boolean,
        onProgress: (LoadingProgressState) -> Unit
    ): Map<GlbAssetId, LoadedGlbData> = withContext(Dispatchers.IO) {
        if (safeModeOnly) {
            onProgress(
                LoadingProgressState(
                    progressPercent = 100,
                    elapsedSeconds = 0f,
                    estimatedRemainingSeconds = 0f,
                    statusLines = listOf("Safe Mode enabled: launching Ancient Village with procedural 3D assets."),
                    isFinished = true,
                    usedSafeMode = true,
                    loadedCount = GlbAssetId.entries.size,
                    totalCount = GlbAssetId.entries.size
                )
            )
            return@withContext emptyMap()
        }
        downloadAllInternal(parseAfterDownload = true, onProgress = onProgress)
    }

    private suspend fun downloadAllInternal(
        parseAfterDownload: Boolean,
        onProgress: (LoadingProgressState) -> Unit
    ): Map<GlbAssetId, LoadedGlbData> = coroutineScope {
        val assets = GlbAssetId.entries
        val total = assets.size
        val results = LinkedHashMap<GlbAssetId, LoadedGlbData>()
        val startMs = System.currentTimeMillis()
        val logRing = ArrayDeque<String>(4)
        val logMutex = Mutex()
        val parseMutex = Mutex()
        val completedCount = AtomicInteger(0)
        val totalDownloadedBytes = AtomicLong(0L)
        val lastEmitMs = AtomicLong(0L)

        val latestLines = AtomicReference(listOf("Initializing MindVerse 3D Asset Loader..."))

        suspend fun emitProgress(line: String?, force: Boolean = false, finished: Boolean = false) {
            val now = System.currentTimeMillis()
            if (!force && line == null && now - lastEmitMs.get() < 160L) return
            logMutex.withLock {
                if (line != null) {
                    if (logRing.size >= 4) logRing.removeFirst()
                    logRing.addLast(line)
                    latestLines.set(logRing.toList())
                }
                lastEmitMs.set(now)
                val done = completedCount.get()
                val elapsedSec = ((now - startMs) / 1000f).coerceAtLeast(0.1f)
                val dlMb = totalDownloadedBytes.get() / (1024f * 1024f)
                val speed = dlMb / elapsedSec
                val pct = ((done.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(0, 100)
                val eta = if (done > 0 && !finished) (elapsedSec / done) * (total - done) else 0f
                onProgress(
                    LoadingProgressState(
                        progressPercent = pct,
                        elapsedSeconds = elapsedSec,
                        estimatedRemainingSeconds = eta,
                        statusLines = latestLines.get(),
                        isFinished = finished,
                        usedSafeMode = false,
                        loadedCount = done,
                        totalCount = total,
                        downloadedMb = dlMb,
                        speedMbps = speed
                    )
                )
            }
        }

        emitProgress("Downloading & caching $total GLB assets (3 parallel streams)...", force = true)

        val semaphore = Semaphore(3)
        val jobs = assets.mapIndexed { index, asset ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val cachedFile = File(cacheDir, asset.fileName)
                    try {
                        if (!isValidCachedGlb(cachedFile)) {
                            emitProgress("[${index + 1}/$total] Fetching ${asset.displayName}...", force = true)
                            downloadToFile(asset.url, cachedFile) { deltaBytes ->
                                totalDownloadedBytes.addAndGet(deltaBytes)
                                // Non-blocking rate-limited UI update via atomic timestamp check
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs.get() >= 250L) {
                                    lastEmitMs.set(now)
                                    val done = completedCount.get()
                                    val elapsedSec = ((now - startMs) / 1000f).coerceAtLeast(0.1f)
                                    val dlMb = totalDownloadedBytes.get() / (1024f * 1024f)
                                    onProgress(
                                        LoadingProgressState(
                                            progressPercent = ((done.toFloat() / total) * 100f).toInt().coerceIn(0, 99),
                                            elapsedSeconds = elapsedSec,
                                            estimatedRemainingSeconds = if (done > 0) (elapsedSec / done) * (total - done) else 0f,
                                            statusLines = latestLines.get(),
                                            isFinished = false,
                                            usedSafeMode = false,
                                            loadedCount = done,
                                            totalCount = total,
                                            downloadedMb = dlMb,
                                            speedMbps = dlMb / elapsedSec
                                        )
                                    )
                                }
                            }
                        } else {
                            totalDownloadedBytes.addAndGet(cachedFile.length())
                            emitProgress("[${index + 1}/$total] Cached: ${asset.displayName} (${cachedFile.length() / 1024} KB)")
                        }

                        if (parseAfterDownload) {
                            // Parse one GLB at a time to keep peak heap memory low on mid-range phones
                            parseMutex.withLock {
                                emitProgress("[${index + 1}/$total] Optimizing ${asset.displayName} (256px cap)...")
                                val parsed = try {
                                    GlbParser.parseFile(cachedFile, asset)
                                } catch (parseErr: Throwable) {
                                    // Recover automatically from partial/corrupt cache
                                    cachedFile.delete()
                                    downloadToFile(asset.url, cachedFile) { delta -> totalDownloadedBytes.addAndGet(delta) }
                                    GlbParser.parseFile(cachedFile, asset)
                                }
                                if (parsed.meshes.isNotEmpty()) {
                                    synchronized(results) { results[asset] = parsed }
                                } else {
                                    parsed.freeCpuCaches()
                                }
                            }
                        }
                        completedCount.incrementAndGet()
                        emitProgress("[${index + 1}/$total] Ready: ${asset.displayName}", force = true)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Throwable) {
                        completedCount.incrementAndGet()
                        val errMsg = e.message?.take(44) ?: e.javaClass.simpleName
                        emitProgress("[${index + 1}/$total] Fallback (${asset.displayName}): $errMsg", force = true)
                    }
                }
            }
        }
        jobs.awaitAll()

        emitProgress(
            "Complete: ${if (parseAfterDownload) results.size else getCacheSummary().cachedFiles}/$total models ready.",
            force = true,
            finished = true
        )
        results
    }

    private fun isValidCachedGlb(file: File): Boolean {
        if (!file.exists() || file.length() < 128L) return false
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val magic = Integer.reverseBytes(raf.readInt())
                magic == 0x46546C67 // "glTF"
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun downloadToFile(url: String, target: File, onBytes: (Long) -> Unit) {
        val tempFile = File(target.parentFile, "${target.name}.tmp")
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            val body = response.body ?: throw IllegalStateException("Empty body")
            val expectedLen = body.contentLength()
            var written = 0L
            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        output.write(buf, 0, read)
                        written += read
                        onBytes(read.toLong())
                    }
                    output.flush()
                }
            }
            if (expectedLen > 0 && written < expectedLen) {
                tempFile.delete()
                throw IllegalStateException("Incomplete download ($written/$expectedLen)")
            }
        }
        if (!isValidCachedGlb(tempFile)) {
            tempFile.delete()
            throw IllegalStateException("Invalid GLB header")
        }
        if (target.exists()) target.delete()
        if (!tempFile.renameTo(target)) {
            tempFile.copyTo(target, overwrite = true)
            tempFile.delete()
        }
    }
}
