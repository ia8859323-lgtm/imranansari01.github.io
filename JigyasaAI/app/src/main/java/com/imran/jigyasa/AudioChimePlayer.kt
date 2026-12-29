package com.imran.jigyasa

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Synthesizes crisp, zero-latency PCM turn-taking audio chimes without external MP3 assets.
 */
class AudioChimePlayer {
    private val sampleRate = 24000
    private val executor = Executors.newSingleThreadExecutor()

    fun play(kind: String) {
        executor.execute {
            try {
                val samples = when (kind) {
                    "listen" -> buildNotes(listOf(523.25 to 65, 659.25 to 85), 0.22)
                    "work" -> buildNotes(listOf(440.0 to 50), 0.14)
                    "learn" -> buildNotes(listOf(523.25 to 60, 659.25 to 60, 783.99 to 110), 0.22)
                    "stop" -> buildNotes(listOf(392.0 to 65, 293.66 to 95), 0.18)
                    "speak" -> buildNotes(listOf(587.33 to 40), 0.10)
                    else -> buildNotes(listOf(493.88 to 55), 0.15)
                }
                playPcm(samples)
            } catch (_: Throwable) {
                // Non-critical UI feedback sound
            }
        }
    }

    private fun buildNotes(notes: List<Pair<Double, Int>>, gain: Double): ShortArray {
        val gapSamples = (sampleRate * 0.015).toInt()
        val total = notes.sumOf { (sampleRate * it.second) / 1000 } + gapSamples * (notes.size - 1).coerceAtLeast(0)
        val out = ShortArray(total)
        var offset = 0
        notes.forEachIndexed { idx, (freq, ms) ->
            val len = (sampleRate * ms) / 1000
            val fadeLen = (sampleRate * 0.012).toInt().coerceAtMost(len / 2).coerceAtLeast(1)
            for (i in 0 until len) {
                val t = i.toDouble() / sampleRate
                val env = when {
                    i < fadeLen -> i.toDouble() / fadeLen
                    i > len - fadeLen -> (len - i).toDouble() / fadeLen
                    else -> 1.0
                }
                val wave = sin(2.0 * PI * freq * t) + 0.18 * sin(4.0 * PI * freq * t)
                out[offset + i] = (wave * env * gain * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            offset += len
            if (idx < notes.lastIndex) offset += gapSamples
        }
        return out
    }

    private fun playPcm(samples: ShortArray) {
        val byteSize = samples.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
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
            .setBufferSizeInBytes(byteSize)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            track.write(samples, 0, samples.size)
            track.play()
            val durMs = (samples.size * 1000L) / sampleRate + 60L
            Thread.sleep(durMs)
        } finally {
            try {
                track.stop()
            } catch (_: Throwable) {
            }
            track.release()
        }
    }

    fun release() {
        executor.shutdownNow()
    }
}
