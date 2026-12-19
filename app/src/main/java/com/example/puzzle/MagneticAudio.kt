package com.example.puzzle

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Synthesizes a crisp neodymium speedcube snap-clack without external audio files.
 */
object MagneticAudio {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private const val SAMPLE_RATE = 44100

    private val snapSingle: ShortArray by lazy { synthesize(isDouble = false, isBig = false) }
    private val snapDouble: ShortArray by lazy { synthesize(isDouble = true, isBig = false) }
    private val snapBig: ShortArray by lazy { synthesize(isDouble = false, isBig = true) }

    fun playSnap(isDouble: Boolean, isBig: Boolean) {
        scope.launch {
            try {
                val samples = when {
                    isBig -> snapBig
                    isDouble -> snapDouble
                    else -> snapSingle
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.setNotificationMarkerPosition(samples.size)
                track.setPlaybackPositionUpdateListener(object : AudioTrack.OnPlaybackPositionUpdateListener {
                    override fun onMarkerReached(t: AudioTrack?) {
                        runCatching { t?.release() }
                    }
                    override fun onPeriodicNotification(t: AudioTrack?) = Unit
                })
                track.play()
            } catch (_: Throwable) {
                // Audio skipped gracefully if unavailable on headless devices
            }
        }
    }

    private fun synthesize(isDouble: Boolean, isBig: Boolean): ShortArray {
        val len = (SAMPLE_RATE * 0.045).toInt()
        val out = ShortArray(len)
        val rng = Random(4219)
        val baseFreq = when {
            isBig -> 210.0
            isDouble -> 280.0
            else -> 250.0
        }
        var phase = 0.0
        var prevNoise = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val noiseEnv = exp(-t / 0.0042)
            val rawNoise = (rng.nextDouble() * 2.0 - 1.0) * noiseEnv
            // Light bandpass-style smoothing
            val bp = (rawNoise - prevNoise * 0.55) * 0.55
            prevNoise = rawNoise

            val instFreq = baseFreq * (1.45 - 0.90 * (t / 0.036).coerceIn(0.0, 1.0))
            phase += 2.0 * PI * instFreq / SAMPLE_RATE
            val oscEnv = exp(-t / 0.011)
            val body = sin(phase) * oscEnv * 0.30

            val mixed = (bp * 0.55 + body).coerceIn(-1.0, 1.0)
            out[i] = (mixed * 11000).toInt().toShort()
        }
        return out
    }
}
