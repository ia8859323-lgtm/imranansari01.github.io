package com.imran.jigyasa

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlin.math.roundToInt

/**
 * Clean, bug-free wrapper around Android's system SpeechRecognizer:
 * - Always runs on MainLooper
 * - Properly destroys & recreates recognizer to eliminate ERROR_RECOGNIZER_BUSY lockups
 * - Normalizes RMS dB to 0..100 for live avatar waveform feedback
 */
class SystemSttController(
    private val context: Context,
    private val listener: Listener
) {
    interface Listener {
        fun onSttRms(level0to100: Int)
        fun onSttPartial(text: String)
        fun onSttFinal(text: String)
        fun onSttError(message: String)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var active = false

    fun startListening(langTag: String, preferOffline: Boolean) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                listener.onSttError("इस फ़ोन में Google/सिस्टम स्पीच रिकग्निशन उपलब्ध नहीं है — कृपया Vosk ऑफ़लाइन हिंदी चुनें।")
                return@post
            }
            destroyInternal()
            active = true

            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = sr
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    if (!active) return
                    val norm = (((rmsdB + 2f) / 12f) * 100f).roundToInt().coerceIn(0, 100)
                    listener.onSttRms(norm)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    listener.onSttRms(0)
                }

                override fun onError(error: Int) {
                    if (!active) return
                    active = false
                    listener.onSttRms(0)
                    destroyInternal()
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "आवाज़ स्पष्ट नहीं समझ आई — दोबारा बोलें या ऑफ़लाइन Vosk चुनें।"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "कोई आवाज़ सुनाई नहीं दी।"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "माइक्रोफ़ोन अनुमति नहीं मिली।"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "इंटरनेट नेटवर्क समस्या — सेटिंग्स में Vosk ऑफ़लाइन हिंदी चुनें।"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "माइक सेवा व्यस्त थी — अब दोबारा प्रयास करें।"
                        SpeechRecognizer.ERROR_AUDIO -> "ऑडियो रिकॉर्डिंग त्रुटि हुई।"
                        else -> "स्पीच त्रुटि ($error) — दोबारा कोशिश करें।"
                    }
                    listener.onSttError(msg)
                }

                override fun onResults(results: Bundle?) {
                    if (!active) return
                    active = false
                    listener.onSttRms(0)
                    val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = list?.firstOrNull()?.trim().orEmpty()
                    destroyInternal()
                    if (text.isNotEmpty()) listener.onSttFinal(text)
                    else listener.onSttError("आवाज़ नहीं सुनी गई — दोबारा बोलें।")
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (!active) return
                    val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = list?.firstOrNull()?.trim().orEmpty()
                    if (text.isNotEmpty()) listener.onSttPartial(text)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag.ifBlank { "hi-IN" })
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag.ifBlank { "hi-IN" })
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
            }
            try {
                sr.startListening(intent)
            } catch (t: Throwable) {
                active = false
                destroyInternal()
                listener.onSttError("सिस्टम माइक शुरू नहीं हुआ: ${t.message}")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            active = false
            try {
                recognizer?.stopListening()
                recognizer?.cancel()
            } catch (_: Throwable) {
            }
            destroyInternal()
            listener.onSttRms(0)
        }
    }

    private fun destroyInternal() {
        try {
            recognizer?.destroy()
        } catch (_: Throwable) {
        }
        recognizer = null
    }

    fun release() {
        stopListening()
    }
}
