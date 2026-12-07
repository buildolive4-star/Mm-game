package com.example.engine.glb

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class LoadingProgressState(
    val progressPercent: Int = 0,
    val elapsedSeconds: Float = 0f,
    val estimatedRemainingSeconds: Float = 0f,
    val statusLines: List<String> = listOf("Initializing MindVerse 3D Asset Loader..."),
    val isFinished: Boolean = false,
    val usedSafeMode: Boolean = false,
    val loadedCount: Int = 0,
    val totalCount: Int = GlbAssetId.entries.size
)

class GlbDownloader(private val context: Context) {
    private val cacheDir: File = File(context.filesDir, "glb_cache").apply { mkdirs() }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun loadAllAssets(
        safeModeOnly: Boolean,
        onProgress: (LoadingProgressState) -> Unit
    ): Map<GlbAssetId, LoadedGlbData> = withContext(Dispatchers.IO) {
        val assets = GlbAssetId.entries
        val total = assets.size
        val results = LinkedHashMap<GlbAssetId, LoadedGlbData>()
        val startMs = System.currentTimeMillis()
        val logRing = ArrayDeque<String>(4)

        fun pushLog(msg: String, completed: Int, finished: Boolean = false, safeMode: Boolean = false) {
            if (logRing.size >= 4) logRing.removeFirst()
            logRing.addLast(msg)
            val elapsedSec = (System.currentTimeMillis() - startMs) / 1000f
            val pct = ((completed.toFloat() / total.toFloat()) * 100f).toInt().coerceIn(0, 100)
            val eta = if (completed > 0 && !finished) {
                (elapsedSec / completed) * (total - completed)
            } else {
                0f
            }
            onProgress(
                LoadingProgressState(
                    progressPercent = pct,
                    elapsedSeconds = elapsedSec,
                    estimatedRemainingSeconds = eta,
                    statusLines = logRing.toList(),
                    isFinished = finished,
                    usedSafeMode = safeMode,
                    loadedCount = completed,
                    totalCount = total
                )
            )
        }

        if (safeModeOnly) {
            pushLog("Safe Mode enabled: using lightweight 3D village geometry.", total, finished = true, safeMode = true)
            return@withContext results
        }

        pushLog("Preparing ${total} GLB models (texture cap 256px / hero 384px)...", 0)

        for ((index, asset) in assets.withIndex()) {
            try {
                val cachedFile = File(cacheDir, asset.fileName)
                val needsDownload = !cachedFile.exists() || cachedFile.length() < 1024L
                if (needsDownload) {
                    pushLog("[${index + 1}/$total] Fetching ${asset.displayName}...", index)
                    downloadToFile(asset.url, cachedFile)
                } else {
                    pushLog("[${index + 1}/$total] Cached ${asset.displayName} (${cachedFile.length() / 1024} KB)", index)
                }

                pushLog("[${index + 1}/$total] Optimizing ${asset.displayName}...", index)
                val parsed = GlbParser.parseFile(cachedFile, asset)
                results[asset] = parsed
                pushLog("[${index + 1}/$total] Ready: ${asset.displayName}", index + 1)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                val errMsg = e.message?.take(48) ?: e.javaClass.simpleName
                pushLog("[${index + 1}/$total] Fallback for ${asset.displayName}: $errMsg", index + 1)
            }
        }

        pushLog("Village scene ready (${results.size}/$total GLBs loaded).", total, finished = true)
        results
    }

    private fun downloadToFile(url: String, target: File) {
        val tempFile = File(target.parentFile, "${target.name}.tmp")
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            val body = response.body ?: throw IllegalStateException("Empty response")
            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read < 0) break
                        output.write(buf, 0, read)
                    }
                    output.flush()
                }
            }
        }
        if (target.exists()) target.delete()
        if (!tempFile.renameTo(target)) {
            tempFile.copyTo(target, overwrite = true)
            tempFile.delete()
        }
    }
}
