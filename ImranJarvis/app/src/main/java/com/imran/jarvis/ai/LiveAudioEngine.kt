package com.imran.jarvis.ai

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-duplex PCM audio engine tailored for `gemini-live-1`:
 * - Capture: 16 kHz, 16-bit LE mono PCM (`VOICE_COMMUNICATION` + hardware AEC/NS/AGC)
 * - Playback: 24 kHz, 16-bit LE mono PCM with instant flush on barge-in (`interrupted`)
 */
class LiveAudioEngine(
    private val context: Context,
    private val onMicChunk: (ByteArray) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit
) {
    private val running = AtomicBoolean(false)
    private val muted = AtomicBoolean(false)
    private val sawNonZeroOutput = AtomicBoolean(false)
    private val playQueue = LinkedBlockingQueue<ByteArray>(160)

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var agc: AutomaticGainControl? = null
    private var recordThread: Thread? = null
    private var playThread: Thread? = null
    private var prevAudioMode: Int = AudioManager.MODE_NORMAL
    private var prevSpeakerOn: Boolean = false

    fun setMuted(isMuted: Boolean) {
        muted.set(isMuted)
    }

    fun isMuted(): Boolean = muted.get()

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (!running.compareAndSet(false, true)) return true
        sawNonZeroOutput.set(false)
        playQueue.clear()

        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        prevAudioMode = am.mode
        prevSpeakerOn = am.isSpeakerphoneOn
        runCatching {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            routeToSpeaker(am)
        }

        val recMin = AudioRecord.getMinBufferSize(
            GeminiLiveProtocol.INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val record = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                GeminiLiveProtocol.INPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                recMin * 2
            )
        }.getOrNull()

        if (record == null || record.state != AudioRecord.STATE_INITIALIZED) {
            record?.release()
            restoreAudioMode(am)
            running.set(false)
            return false
        }

        val sessionId = record.audioSessionId
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }
            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }
            if (AutomaticGainControl.isAvailable()) {
                agc = AutomaticGainControl.create(sessionId)?.apply { enabled = true }
            }
        }

        val playMin = AudioTrack.getMinBufferSize(
            GeminiLiveProtocol.OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4800)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(GeminiLiveProtocol.OUTPUT_SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(playMin * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        audioRecord = record
        audioTrack = track
        runCatching { track.play() }
        runCatching { record.startRecording() }

        recordThread = Thread({ captureLoop(record) }, "jarvis-live-mic").apply {
            isDaemon = true
            start()
        }
        playThread = Thread({ playbackLoop(track) }, "jarvis-live-speaker").apply {
            isDaemon = true
            start()
        }
        return true
    }

    fun enqueuePlayback(pcm24kBytes: ByteArray) {
        if (!running.get() || pcm24kBytes.isEmpty()) return
        if (!sawNonZeroOutput.get()) {
            if (GeminiLiveProtocol.isLeadingZeroPcm(pcm24kBytes)) return
            sawNonZeroOutput.set(true)
        }
        if (!playQueue.offer(pcm24kBytes)) {
            playQueue.poll()
            playQueue.offer(pcm24kBytes)
        }
    }

    /** Immediately drops buffered model speech for real-time barge-in / interruption. */
    fun flushPlayback() {
        playQueue.clear()
        sawNonZeroOutput.set(false)
        audioTrack?.let { tr ->
            runCatching {
                tr.pause()
                tr.flush()
                tr.play()
            }
        }
        onSpeakingChanged(false)
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        playQueue.clear()
        runCatching { aec?.release() }; aec = null
        runCatching { ns?.release() }; ns = null
        runCatching { agc?.release() }; agc = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
        onSpeakingChanged(false)
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        restoreAudioMode(am)
    }

    private fun captureLoop(record: AudioRecord) {
        // ~64 ms chunks of 16 kHz 16-bit mono PCM (1024 samples = 2048 bytes)
        val chunk = ByteArray(2048)
        while (running.get()) {
            val read = runCatching { record.read(chunk, 0, chunk.size) }.getOrDefault(-1)
            if (read > 0 && !muted.get()) {
                val copy = if (read == chunk.size) chunk.clone() else chunk.copyOf(read)
                onMicChunk(copy)
            } else if (read < 0) {
                Thread.sleep(20L)
            }
        }
    }

    private fun playbackLoop(track: AudioTrack) {
        var isSpeaking = false
        while (running.get()) {
            val chunk = playQueue.poll(180, TimeUnit.MILLISECONDS)
            if (chunk == null) {
                if (isSpeaking && playQueue.isEmpty()) {
                    isSpeaking = false
                    onSpeakingChanged(false)
                }
                continue
            }
            if (!isSpeaking) {
                isSpeaking = true
                onSpeakingChanged(true)
            }
            var offset = 0
            while (running.get() && offset < chunk.size) {
                val written = runCatching { track.write(chunk, offset, chunk.size - offset) }.getOrDefault(-1)
                if (written <= 0) break
                offset += written
            }
        }
        if (isSpeaking) {
            onSpeakingChanged(false)
        }
    }

    private fun routeToSpeaker(am: AudioManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val speaker = am.availableCommunicationDevices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            }
            if (speaker != null) {
                am.setCommunicationDevice(speaker)
                return
            }
        }
        @Suppress("DEPRECATION")
        am.isSpeakerphoneOn = true
    }

    private fun restoreAudioMode(am: AudioManager) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = prevSpeakerOn
            }
            am.mode = prevAudioMode
        }
    }
}
