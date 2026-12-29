package com.imran.jigyasa

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Reliable native Android TextToSpeech controller with:
 * - Hindi/English Male & Female voice selection
 * - AudioFocus management (USAGE_ASSISTANT / SPEECH)
 * - Automatic sentence chunking (no silent truncation on long PhD replies)
 * - Exact character offset callbacks via onRangeStart for real-time avatar lip-sync
 */
class TtsController(
    private val context: Context,
    private val listener: Listener
) {
    interface Listener {
        fun onTtsReady(ready: Boolean, voiceInfo: String)
        fun onTtsStart(sessionId: Int)
        fun onTtsRange(sessionId: Int, globalCharIndex: Int)
        fun onTtsDone(sessionId: Int)
        fun onTtsError(sessionId: Int, message: String)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var tts: TextToSpeech? = null
    private val ready = AtomicBoolean(false)
    private val currentSession = AtomicInteger(0)

    private var activeChunks: List<Pair<Int, String>> = emptyList()
    private var chunkIndex = 0
    private var focusRequest: AudioFocusRequest? = null

    private val speechAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    init {
        initEngine()
    }

    private fun initEngine() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                val ok = status == TextToSpeech.SUCCESS
                ready.set(ok)
                if (ok) {
                    tts?.setAudioAttributes(speechAttrs)
                    tts?.setOnUtteranceProgressListener(progressListener)
                    val hiLocale = Locale("hi", "IN")
                    val res = tts?.isLanguageAvailable(hiLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
                    if (res >= TextToSpeech.LANG_AVAILABLE) {
                        tts?.language = hiLocale
                    } else {
                        tts?.language = Locale("en", "IN")
                    }
                    val activeVoice = tts?.voice?.name ?: "default"
                    mainHandler.post { listener.onTtsReady(true, activeVoice) }
                } else {
                    mainHandler.post { listener.onTtsReady(false, "TTS init failed ($status)") }
                }
            }
        } catch (t: Throwable) {
            ready.set(false)
            mainHandler.post { listener.onTtsReady(false, t.message ?: "TTS unavailable") }
        }
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            val sid = parseSessionId(utteranceId)
            if (sid != currentSession.get()) return
            if (parseChunkIdx(utteranceId) == 0) {
                mainHandler.post { listener.onTtsStart(sid) }
            }
        }

        override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
            val sid = parseSessionId(utteranceId)
            if (sid != currentSession.get()) return
            val cIdx = parseChunkIdx(utteranceId)
            val baseOffset = activeChunks.getOrNull(cIdx)?.first ?: 0
            mainHandler.post { listener.onTtsRange(sid, baseOffset + start) }
        }

        override fun onDone(utteranceId: String?) {
            val sid = parseSessionId(utteranceId)
            if (sid != currentSession.get()) return
            mainHandler.post { speakNextChunk(sid) }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            val sid = parseSessionId(utteranceId)
            if (sid != currentSession.get()) return
            abandonFocus()
            mainHandler.post { listener.onTtsError(sid, "ऑडियो आउटपुट त्रुटि हुई।") }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            val sid = parseSessionId(utteranceId)
            if (sid != currentSession.get()) return
            abandonFocus()
            mainHandler.post { listener.onTtsError(sid, "TTS त्रुटि कोड: $errorCode") }
        }
    }

    fun speak(rawText: String, langTag: String, isFemale: Boolean, rate: Float): Int {
        val sid = currentSession.incrementAndGet()
        if (!ready.get() || tts == null) {
            mainHandler.post { listener.onTtsError(sid, "फ़ोन का TTS इंजन तैयार नहीं है।") }
            return sid
        }

        val cleaned = rawText
            .replace(Regex("```[\\s\\S]*?```"), " — मैंने कोड स्क्रीन पर दिखा दिया है। ")
            .replace(Regex("[#*_`>]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isEmpty()) {
            mainHandler.post { listener.onTtsDone(sid) }
            return sid
        }

        val engine = tts ?: return sid
        try {
            engine.stop()
            val targetLocale = Locale.forLanguageTag(langTag.ifBlank { "hi-IN" })
            val bestVoice = pickVoice(engine, targetLocale, isFemale)
            if (bestVoice != null) {
                engine.voice = bestVoice
            } else {
                val avail = engine.isLanguageAvailable(targetLocale)
                if (avail >= TextToSpeech.LANG_AVAILABLE) engine.language = targetLocale
                else if (engine.isLanguageAvailable(Locale("hi", "IN")) >= TextToSpeech.LANG_AVAILABLE) engine.language = Locale("hi", "IN")
                else engine.language = Locale("en", "IN")
            }
            engine.setSpeechRate(rate.coerceIn(0.65f, 1.5f))
            engine.setPitch(if (isFemale) 1.07f else 0.88f)
        } catch (_: Throwable) {
        }

        // Chunk by sentence boundaries to prevent silent cut-off on long answers
        activeChunks = splitIntoChunks(cleaned, 320)
        chunkIndex = 0
        requestFocus()
        speakNextChunk(sid)
        return sid
    }

    private fun speakNextChunk(sid: Int) {
        if (sid != currentSession.get()) return
        val engine = tts ?: return
        if (chunkIndex >= activeChunks.size) {
            abandonFocus()
            listener.onTtsDone(sid)
            return
        }
        val idx = chunkIndex++
        val chunkText = activeChunks[idx].second
        val uttId = "s${sid}_c${idx}"
        val res = engine.speak(chunkText, TextToSpeech.QUEUE_FLUSH, null, uttId)
        if (res != TextToSpeech.SUCCESS) {
            abandonFocus()
            listener.onTtsError(sid, "TTS प्ले शुरू नहीं हो सका ($res)")
        }
    }

    fun stop() {
        currentSession.incrementAndGet()
        activeChunks = emptyList()
        chunkIndex = 0
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
        abandonFocus()
    }

    fun release() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
    }

    fun getVoicesSummaryJson(): String {
        val arr = JSONArray()
        val voices = try { tts?.voices ?: emptySet() } catch (_: Throwable) { emptySet() }
        voices.filter {
            val l = it.locale.language.lowercase()
            l == "hi" || l == "en"
        }.take(25).forEach { v ->
            arr.put(JSONObject().apply {
                put("name", v.name)
                put("lang", v.locale.toLanguageTag())
                put("offline", !v.isNetworkConnectionRequired)
            })
        }
        return arr.toString()
    }

    private fun pickVoice(engine: TextToSpeech, locale: Locale, isFemale: Boolean): Voice? {
        val all = try { engine.voices ?: return null } catch (_: Throwable) { return null }
        val langMatch = all.filter { it.locale.language.equals(locale.language, ignoreCase = true) }
        val countryMatch = langMatch.filter { it.locale.country.equals(locale.country, ignoreCase = true) }
        val pool = when {
            countryMatch.isNotEmpty() -> countryMatch
            langMatch.isNotEmpty() -> langMatch
            else -> all.filter { it.locale.language.equals("hi", true) || it.locale.language.equals("en", true) }
        }
        if (pool.isEmpty()) return null

        // Common Google/Samsung Hindi & Indian English voice ID hints
        val femaleHints = listOf("hia", "hic", "hie", "hin-ind-f", "female", "swara", "neerja", "kalpana", "samantha", "lekha", "ioa", "ene", "end")
        val maleHints = listOf("hid", "hif", "hib", "hin-ind-m", "male", "madhur", "prabhat", "ravi", "hemant", "rishi", "iob", "iod", "enc")
        val hints = if (isFemale) femaleHints else maleHints

        // Prefer offline local voices when available and matching gender hint
        val scored = pool.sortedByDescending { v ->
            val n = v.name.lowercase()
            var score = 0
            if (hints.any { n.contains(it) }) score += 10
            if (!v.isNetworkConnectionRequired) score += 3
            if (v.quality >= Voice.QUALITY_HIGH) score += 2
            score
        }
        return scored.firstOrNull()
    }

    private fun splitIntoChunks(text: String, maxLen: Int): List<Pair<Int, String>> {
        val out = mutableListOf<Pair<Int, String>>()
        var start = 0
        while (start < text.length) {
            if (text.length - start <= maxLen) {
                out.add(start to text.substring(start).trim())
                break
            }
            val endLimit = start + maxLen
            var cut = -1
            for (i in endLimit downTo start + maxLen / 2) {
                val c = text[i]
                if (c == '।' || c == '.' || c == '?' || c == '!' || c == '\n') {
                    cut = i + 1
                    break
                }
            }
            if (cut == -1) {
                for (i in endLimit downTo start + maxLen / 2) {
                    if (text[i] == ' ' || text[i] == ',') {
                        cut = i + 1
                        break
                    }
                }
            }
            if (cut == -1) cut = endLimit
            val piece = text.substring(start, cut).trim()
            if (piece.isNotEmpty()) out.add(start to piece)
            start = cut
        }
        return out
    }

    private fun requestFocus() {
        try {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(speechAttrs)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener { }
                .build()
            focusRequest = req
            audioManager.requestAudioFocus(req)
        } catch (_: Throwable) {
        }
    }

    private fun abandonFocus() {
        try {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } catch (_: Throwable) {
        }
        focusRequest = null
    }

    private fun parseSessionId(uttId: String?): Int {
        if (uttId == null) return -1
        return uttId.substringAfter("s", "-1").substringBefore("_", "-1").toIntOrNull() ?: -1
    }

    private fun parseChunkIdx(uttId: String?): Int {
        if (uttId == null) return 0
        return uttId.substringAfter("_c", "0").toIntOrNull() ?: 0
    }
}
