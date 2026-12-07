package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class SoundEffectsManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleRate = 22050
    @Volatile
    var isPaused: Boolean = false
        private set

    private var lastFootstepMs: Long = 0L

    private val footstepSandstone: ShortArray by lazy { generateFootstep(bright = true) }
    private val footstepGrass: ShortArray by lazy { generateFootstep(bright = false) }
    private val jumpBuffer: ShortArray by lazy { generateJumpWhoosh() }
    private val bellBuffer: ShortArray by lazy { generateTempleBell() }
    private val scrollBuffer: ShortArray by lazy { generateScrollChime() }
    private val clickBuffer: ShortArray by lazy { generateUiClick() }

    fun onPause() {
        isPaused = true
    }

    fun onResume() {
        isPaused = false
    }

    fun playFootstep(onSandstone: Boolean, speedRatio: Float) {
        if (isPaused) return
        val now = System.currentTimeMillis()
        val interval = if (speedRatio > 0.72f) 330L else 470L
        if (now - lastFootstepMs < interval) return
        lastFootstepMs = now
        playSamples(if (onSandstone) footstepSandstone else footstepGrass, 0.25f)
    }

    fun playJump() {
        if (isPaused) return
        playSamples(jumpBuffer, 0.35f)
    }

    fun playTempleBell() {
        if (isPaused) return
        playSamples(bellBuffer, 0.65f)
    }

    fun playScrollCollect() {
        if (isPaused) return
        playSamples(scrollBuffer, 0.55f)
    }

    fun playUiClick() {
        if (isPaused) return
        playSamples(clickBuffer, 0.3f)
    }

    private fun playSamples(samples: ShortArray, volume: Float) {
        scope.launch {
            if (isPaused) return@launch
            var track: AudioTrack? = null
            try {
                val byteCount = samples.size * 2
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(byteCount)
                    .build()
                track.write(samples, 0, samples.size)
                track.setVolume(volume)
                track.play()
                val durationMs = (samples.size * 1000L) / sampleRate + 60L
                kotlinx.coroutines.delay(durationMs)
            } catch (_: Throwable) {
            } finally {
                try {
                    track?.stop()
                    track?.release()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun generateFootstep(bright: Boolean): ShortArray {
        val count = (sampleRate * 0.085f).toInt()
        val out = ShortArray(count)
        val rng = Random(if (bright) 11 else 29)
        var lp = 0f
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val env = exp((-t * 48f).toDouble()).toFloat()
            val noise = (rng.nextFloat() * 2f - 1f)
            lp = lp * (if (bright) 0.55f else 0.78f) + noise * (if (bright) 0.45f else 0.22f)
            val thud = sin(2.0 * PI * (if (bright) 165.0 else 110.0) * t).toFloat() * exp((-t * 60f).toDouble()).toFloat()
            val s = ((lp * 0.45f + thud * 0.55f) * env * 14000f).toInt().coerceIn(-32767, 32767)
            out[i] = s.toShort()
        }
        return out
    }

    private fun generateJumpWhoosh(): ShortArray {
        val count = (sampleRate * 0.18f).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toFloat() / sampleRate
            val freq = 190f + t * 880f
            val env = sin(PI * (i.toDouble() / count)).toFloat() * exp((-t * 6f).toDouble()).toFloat()
            val sample = sin(2.0 * PI * freq * t).toFloat() * env * 11000f
            out[i] = sample.toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateTempleBell(): ShortArray {
        val count = (sampleRate * 2.4f).toInt()
        val out = ShortArray(count)
        val partials = doubleArrayOf(220.0, 440.0, 659.25, 880.0, 1188.0, 1568.0)
        val amps = doubleArrayOf(0.45, 0.30, 0.22, 0.18, 0.10, 0.06)
        val decays = doubleArrayOf(1.1, 1.4, 1.8, 2.3, 3.0, 3.8)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val attack = (t / 0.012).coerceAtMost(1.0)
            var sum = 0.0
            for (p in partials.indices) {
                sum += sin(2.0 * PI * partials[p] * t) * amps[p] * exp(-t * decays[p])
            }
            out[i] = (sum * attack * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateScrollChime(): ShortArray {
        val count = (sampleRate * 0.75f).toInt()
        val out = ShortArray(count)
        val notes = doubleArrayOf(523.25, 659.25, 783.99, 1046.5)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            var sum = 0.0
            for (n in notes.indices) {
                val start = n * 0.08
                if (t >= start) {
                    val lt = t - start
                    sum += sin(2.0 * PI * notes[n] * lt) * exp(-lt * 4.5) * 0.35
                }
            }
            out[i] = (sum * 18000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateUiClick(): ShortArray {
        val count = (sampleRate * 0.04f).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * 95.0)
            val s = sin(2.0 * PI * 680.0 * t) * env * 9000.0
            out[i] = s.toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    fun release() {
        isPaused = true
        scope.cancel()
    }
}
