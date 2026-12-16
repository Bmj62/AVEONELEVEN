package com.example.core

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Low-latency offline procedural PCM audio synthesizer.
 * Pre-caches short PCM waveforms to eliminate per-event math and prevent queue lag.
 */
class SoundEngine {
    private val executor = Executors.newFixedThreadPool(2)
    @Volatile
    var soundEnabled: Boolean = true

    private val isRobolectric: Boolean =
        Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

    private val lastClickMs = AtomicLong(0L)
    private val lastKickMs = AtomicLong(0L)

    private val uiClickPcm: ShortArray by lazy {
        synthesize(36) { t, _ ->
            sin(2.0 * PI * 920.0 * t).toFloat() * exp(-t * 90.0).toFloat() * 0.35f
        }
    }

    private val kickLightPcm: ShortArray by lazy {
        synthesize(90) { t, _ ->
            val env = exp(-t * 38.0).toFloat()
            val freq = 145f * exp(-t * 14.0).toFloat()
            (sin(2.0 * PI * freq * t).toFloat() * 0.8f + (Random.nextFloat() * 2f - 1f) * 0.2f) * env
        }
    }

    private val kickHeavyPcm: ShortArray by lazy {
        synthesize(105) { t, _ ->
            val env = exp(-t * 32.0).toFloat()
            val freq = 115f * exp(-t * 14.0).toFloat()
            (sin(2.0 * PI * freq * t).toFloat() * 0.85f + (Random.nextFloat() * 2f - 1f) * 0.25f) * env
        }
    }

    private val whistleShortPcm: ShortArray by lazy {
        synthesize(220) { t, dur ->
            val attack = (t / 0.025f).coerceIn(0f, 1f)
            val release = ((dur - t) / 0.04f).coerceIn(0f, 1f)
            val trill = 1f + 0.04f * sin(2.0 * PI * 38.0 * t).toFloat()
            val raw = 0.55f * sin(2.0 * PI * 2780f * trill * t).toFloat() +
                0.45f * sin(2.0 * PI * 2940f * trill * t).toFloat()
            raw * attack * release * 0.42f
        }
    }

    private val whistleLongPcm: ShortArray by lazy {
        synthesize(500) { t, dur ->
            val attack = (t / 0.025f).coerceIn(0f, 1f)
            val release = ((dur - t) / 0.05f).coerceIn(0f, 1f)
            val trill = 1f + 0.04f * sin(2.0 * PI * 38.0 * t).toFloat()
            val raw = 0.55f * sin(2.0 * PI * 2780f * trill * t).toFloat() +
                0.45f * sin(2.0 * PI * 2940f * trill * t).toFloat()
            raw * attack * release * 0.42f
        }
    }

    private val postClangPcm: ShortArray by lazy {
        synthesize(290) { t, _ ->
            val env = exp(-t * 12.0).toFloat()
            (sin(2.0 * PI * 640.0 * t).toFloat() * 0.6f + sin(2.0 * PI * 1290.0 * t).toFloat() * 0.4f) * env * 0.55f
        }
    }

    private val netSwishPcm: ShortArray by lazy {
        synthesize(190) { t, _ ->
            (Random.nextFloat() * 2f - 1f) * exp(-t * 15.0).toFloat() * 0.42f
        }
    }

    private val goalRoarPcm: ShortArray by lazy {
        synthesize(880) { t, dur ->
            val attack = (t / 0.12f).coerceIn(0f, 1f)
            val release = ((dur - t) / 0.28f).coerceIn(0f, 1f)
            ((Random.nextFloat() * 2f - 1f) * 0.45f + sin(2.0 * PI * 140.0 * t).toFloat() * 0.35f) * attack * release
        }
    }

    fun playKick(powerRatio: Float = 0.7f) {
        if (!soundEnabled || isRobolectric) return
        val now = System.currentTimeMillis()
        if (now - lastKickMs.getAndSet(now) < 55L) return
        playPcmAsync(if (powerRatio > 0.6f) kickHeavyPcm else kickLightPcm)
    }

    fun playWhistle(longBlast: Boolean = false) {
        if (!soundEnabled || isRobolectric) return
        playPcmAsync(if (longBlast) whistleLongPcm else whistleShortPcm)
    }

    fun playPostClang() {
        if (!soundEnabled || isRobolectric) return
        playPcmAsync(postClangPcm)
    }

    fun playNetSwish() {
        if (!soundEnabled || isRobolectric) return
        playPcmAsync(netSwishPcm)
    }

    fun playGoalRoar() {
        if (!soundEnabled || isRobolectric) return
        playPcmAsync(goalRoarPcm)
    }

    fun playUiClick() {
        if (!soundEnabled || isRobolectric) return
        val now = System.currentTimeMillis()
        if (now - lastClickMs.getAndSet(now) < 45L) return
        playPcmAsync(uiClickPcm)
    }

    private fun synthesize(durationMs: Int, generator: (tSec: Float, totalSec: Float) -> Float): ShortArray {
        val sampleRate = 22050
        val numSamples = (sampleRate * durationMs) / 1000
        val buffer = ShortArray(numSamples)
        val totalSec = durationMs / 1000f
        for (i in 0 until numSamples) {
            val t = i.toFloat() / sampleRate
            buffer[i] = (generator(t, totalSec).coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
        }
        return buffer
    }

    private fun playPcmAsync(buffer: ShortArray) {
        executor.execute {
            try {
                val sampleRate = 22050
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val track = AudioTrack.Builder()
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
                    .setBufferSizeInBytes(maxOf(minBuf, buffer.size * 2))
                    .build()
                track.write(buffer, 0, buffer.size)
                track.play()
                val durationMs = (buffer.size * 1000L) / sampleRate + 30L
                Thread.sleep(durationMs)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Ignore audio hardware failures on headless/muted devices
            }
        }
    }
}
