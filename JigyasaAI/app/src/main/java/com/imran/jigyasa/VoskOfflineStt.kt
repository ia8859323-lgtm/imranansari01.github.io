package com.imran.jigyasa

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * 100% Offline Hindi Speech Recognition backed by bundled Vosk model (vosk-model-small-hi-0.22).
 * Streams AudioRecord PCM directly so we get live RMS amplitude bars and deterministic mic release.
 */
class VoskOfflineStt(
    private val context: Context,
    private val listener: Listener
) {
    interface Listener {
        fun onVoskStatus(status: String, ready: Boolean, message: String)
        fun onSttRms(level0to100: Int)
        fun onSttPartial(text: String)
        fun onSttFinal(text: String)
        fun onSttError(message: String)
    }

    companion object {
        private const val SAMPLE_RATE = 16000
        private const val ASSET_MODEL_DIR = "model-hi"
        private const val READY_MARKER = ".jigyasa_hi_ready_v1"
        private const val MAX_LISTEN_MS = 25000L
        private const val SILENCE_END_MS = 1800L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val isLoading = AtomicBoolean(false)
    private val isReady = AtomicBoolean(false)
    private val isListening = AtomicBoolean(false)
    private var model: Model? = null
    private var workerThread: Thread? = null
    private var lastStatus = "idle"
    private var lastMessage = "ऑफ़लाइन हिंदी मॉडल लोड हो रहा है…"

    fun getStatusJson(): String {
        return JSONObject().apply {
            put("status", lastStatus)
            put("ready", isReady.get())
            put("message", lastMessage)
        }.toString()
    }

    fun prepareAsync() {
        if (isReady.get() || !isLoading.compareAndSet(false, true)) return
        updateStatus("loading", false, "ऑफ़लाइन हिंदी वॉइस मॉडल तैयार हो रहा है (पहली बार कुछ सेकंड)…")
        Thread({
            try {
                LibVosk.setLogLevel(LogLevel.WARNINGS)
                val targetDir = File(context.filesDir, ASSET_MODEL_DIR)
                val marker = File(targetDir, READY_MARKER)
                if (!marker.exists()) {
                    if (targetDir.exists()) targetDir.deleteRecursively()
                    copyAssetFolder(ASSET_MODEL_DIR, targetDir)
                    marker.writeText("ok")
                }
                model = Model(targetDir.absolutePath)
                isReady.set(true)
                updateStatus("ready", true, "ऑफ़लाइन हिंदी Vosk मॉडल तैयार ✓")
            } catch (t: Throwable) {
                isReady.set(false)
                updateStatus("error", false, "ऑफ़लाइन मॉडल लोड विफल: ${t.message}")
            } finally {
                isLoading.set(false)
            }
        }, "VoskLoader").start()
    }

    private fun updateStatus(status: String, ready: Boolean, message: String) {
        lastStatus = status
        lastMessage = message
        mainHandler.post { listener.onVoskStatus(status, ready, message) }
    }

    private fun copyAssetFolder(assetPath: String, outDir: File) {
        val children = context.assets.list(assetPath) ?: emptyArray()
        if (children.isEmpty()) {
            outDir.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                FileOutputStream(outDir).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
        } else {
            outDir.mkdirs()
            for (child in children) {
                copyAssetFolder("$assetPath/$child", File(outDir, child))
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startListening() {
        if (!isReady.get() || model == null) {
            prepareAsync()
            mainHandler.post {
                listener.onSttError("ऑफ़लाइन हिंदी मॉडल अभी तैयार हो रहा है — कृपया 3–5 सेकंड में दोबारा दबाएँ।")
            }
            return
        }
        stopListening()

        val activeModel = model ?: return
        isListening.set(true)

        val thread = Thread({
            var audioRecord: AudioRecord? = null
            var recognizer: Recognizer? = null
            val accumulated = StringBuilder()
            var lastSpeechAt = System.currentTimeMillis()
            var hasHeardSpeech = false
            val startedAt = System.currentTimeMillis()

            try {
                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)
                val bufSize = minBuf * 2

                audioRecord = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
                if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
                    throw IllegalStateException("माइक चालू नहीं हो सका (AudioRecord error)")
                }

                recognizer = Recognizer(activeModel, SAMPLE_RATE.toFloat())
                val buffer = ByteArray(4096)
                audioRecord.startRecording()

                while (isListening.get()) {
                    val read = audioRecord.read(buffer, 0, buffer.size)
                    if (read <= 0) continue

                    // Live RMS level for avatar waveform bars
                    val rms = computeRmsLevel(buffer, read)
                    mainHandler.post { listener.onSttRms(rms) }
                    if (rms > 24) {
                        lastSpeechAt = System.currentTimeMillis()
                    }

                    if (recognizer.acceptWaveForm(buffer, read)) {
                        val text = extractField(recognizer.result, "text")
                        if (text.isNotBlank()) {
                            if (accumulated.isNotEmpty()) accumulated.append(' ')
                            accumulated.append(text)
                            hasHeardSpeech = true
                            lastSpeechAt = System.currentTimeMillis()
                            val snapshot = accumulated.toString()
                            mainHandler.post { listener.onSttPartial(snapshot) }
                        }
                    } else {
                        val partial = extractField(recognizer.partialResult, "partial")
                        if (partial.isNotBlank()) {
                            hasHeardSpeech = true
                            lastSpeechAt = System.currentTimeMillis()
                            val combined = if (accumulated.isEmpty()) partial else "$accumulated $partial"
                            mainHandler.post { listener.onSttPartial(combined) }
                        }
                    }

                    val now = System.currentTimeMillis()
                    if (hasHeardSpeech && now - lastSpeechAt >= SILENCE_END_MS) {
                        break
                    }
                    if (!hasHeardSpeech && now - startedAt >= 12000L) {
                        break
                    }
                    if (now - startedAt >= MAX_LISTEN_MS) {
                        break
                    }
                }

                val tail = recognizer?.finalResult?.let { extractField(it, "text") }.orEmpty()
                if (tail.isNotBlank()) {
                    if (accumulated.isNotEmpty()) accumulated.append(' ')
                    accumulated.append(tail)
                }

                val finalText = accumulated.toString().trim()
                if (isListening.get()) {
                    isListening.set(false)
                    mainHandler.post {
                        listener.onSttRms(0)
                        if (finalText.isNotEmpty()) listener.onSttFinal(finalText)
                        else listener.onSttError("आवाज़ नहीं सुनी गई — कृपया माइक के पास थोड़ा साफ़ बोलें।")
                    }
                }
            } catch (t: Throwable) {
                if (isListening.get()) {
                    isListening.set(false)
                    mainHandler.post {
                        listener.onSttRms(0)
                        listener.onSttError("माइक त्रुटि: ${t.message}")
                    }
                }
            } finally {
                try {
                    audioRecord?.stop()
                } catch (_: Throwable) {
                }
                try {
                    audioRecord?.release()
                } catch (_: Throwable) {
                }
                try {
                    recognizer?.close()
                } catch (_: Throwable) {
                }
            }
        }, "VoskListen")
        workerThread = thread
        thread.start()
    }

    fun stopListening() {
        isListening.set(false)
        val t = workerThread
        workerThread = null
        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(900)
            } catch (_: InterruptedException) {
            }
        }
        mainHandler.post { listener.onSttRms(0) }
    }

    fun release() {
        stopListening()
        try {
            model?.close()
        } catch (_: Throwable) {
        }
        model = null
        isReady.set(false)
    }

    private fun computeRmsLevel(buf: ByteArray, length: Int): Int {
        var sum = 0.0
        var count = 0
        var i = 0
        while (i + 1 < length) {
            val lo = buf[i].toInt() and 0xFF
            val hi = buf[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble()
            sum += sample * sample
            count++
            i += 2
        }
        if (count == 0) return 0
        val rms = sqrt(sum / count)
        if (rms < 1.0) return 0
        val db = 20.0 * log10(rms / 32767.0) // roughly -90 .. 0 dB
        return (((db + 55.0) / 48.0) * 100.0).toInt().coerceIn(0, 100)
    }

    private fun extractField(jsonStr: String?, key: String): String {
        if (jsonStr.isNullOrBlank()) return ""
        return try {
            JSONObject(jsonStr).optString(key, "").trim()
        } catch (_: Throwable) {
            ""
        }
    }
}
