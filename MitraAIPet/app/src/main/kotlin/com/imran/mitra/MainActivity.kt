package com.imran.mitra

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.OpenableColumns
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import dev.ffmpegkit.llama.LlamaModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : Activity() {

    companion object {
        private const val REQ_RECORD_AUDIO = 1001
        private const val REQ_PICK_GGUF = 1002
        private const val MAX_REDIRECTS = 6
        private val GGUF_MAGIC = byteArrayOf(0x47, 0x47, 0x55, 0x46) // "GGUF"
    }

    private lateinit var webView: WebView
    private lateinit var modelsDir: File
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Voice
    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var pendingSttLang: String? = null

    // Local LLM State
    @Volatile private var activeModel: LlamaModel? = null
    @Volatile private var activeModelName: String = ""
    private val isLoadingModel = AtomicBoolean(false)
    private val isGenerating = AtomicBoolean(false)
    private val isDownloading = AtomicBoolean(false)
    private val cancelDownloadFlag = AtomicBoolean(false)
    @Volatile private var downloadingName: String = ""
    private var downloadJob: Job? = null

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        modelsDir = File(filesDir, "models").apply { mkdirs() }

        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.parseColor("#0b1120")
        window.navigationBarColor = Color.parseColor("#0b1120")

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#0b1120"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            settings.setSupportMultipleWindows(false)
            settings.builtInZoomControls = false
            settings.displayZoomControls = false

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val url = request?.url?.toString() ?: return true
                    return !url.startsWith("file:///android_asset/")
                }
            }
            webChromeClient = WebChromeClient()
            addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        }

        setContentView(webView)
        initTts()
        webView.loadUrl("file:///android_asset/index.html")
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    val hi = Locale("hi", "IN")
                    val engine = tts
                    if (engine != null && engine.isLanguageAvailable(hi) >= TextToSpeech.LANG_AVAILABLE) {
                        engine.language = hi
                    }
                    engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            emitJs("window.__nativeTtsEvent && window.__nativeTtsEvent('start')")
                        }
                        override fun onDone(utteranceId: String?) {
                            emitJs("window.__nativeTtsEvent && window.__nativeTtsEvent('done')")
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            emitJs("window.__nativeTtsEvent && window.__nativeTtsEvent('error')")
                        }
                        override fun onError(utteranceId: String?, errorCode: Int) {
                            emitJs("window.__nativeTtsEvent && window.__nativeTtsEvent('error')")
                        }
                    })
                    emitJs("typeof pickHindiVoice === 'function' && pickHindiVoice()")
                } else {
                    ttsReady = false
                }
            }
        } catch (_: Throwable) {
            ttsReady = false
        }
    }

    private fun emitJs(script: String) {
        mainHandler.post {
            try {
                webView.evaluateJavascript(script, null)
            } catch (_: Throwable) {
            }
        }
    }

    private fun emitSttEvent(event: String, payload: String) {
        emitJs("window.__nativeSttEvent && window.__nativeSttEvent(${JSONObject.quote(event)}, ${JSONObject.quote(payload)})")
    }

    private fun emitLlmEvent(event: String, json: JSONObject) {
        emitJs("window.__nativeLlmEvent && window.__nativeLlmEvent(${JSONObject.quote(event)}, ${json})")
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('.')
        val ensured = if (base.lowercase(Locale.ROOT).endsWith(".gguf")) base else "$base.gguf"
        return if (ensured.length < 6) "model_${System.currentTimeMillis()}.gguf" else ensured.take(96)
    }

    private fun hasGgufMagic(file: File): Boolean {
        if (!file.exists() || file.length() < 1024L * 1024L) return false
        return try {
            FileInputStream(file).use { fis ->
                val head = ByteArray(4)
                fis.read(head) == 4 && head.contentEquals(GGUF_MAGIC)
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun getAvailableBytes(): Long {
        return try {
            val st = StatFs(modelsDir.absolutePath)
            st.availableBytes
        } catch (_: Throwable) {
            -1L
        }
    }

    private fun buildStatusJson(): JSONObject {
        val arr = JSONArray()
        val files = modelsDir.listFiles { f -> f.isFile && f.name.lowercase(Locale.ROOT).endsWith(".gguf") }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) } ?: emptyList()
        for (f in files) {
            arr.put(JSONObject().apply {
                put("name", f.name)
                put("sizeMB", Math.round((f.length() / (1024.0 * 1024.0)) * 10.0) / 10.0)
                put("isLoaded", activeModel != null && activeModelName == f.name)
            })
        }
        val avail = getAvailableBytes()
        val freeMB = if (avail >= 0) Math.round(avail / (1024.0 * 1024.0)) else -1L
        val sysInfo = try { Llama.getSystemInfo().take(120) } catch (_: Throwable) { "CPU/NEON" }
        return JSONObject().apply {
            put("loaded", activeModel?.isLoaded == true)
            put("loadedName", activeModelName)
            put("loading", isLoadingModel.get())
            put("generating", isGenerating.get())
            put("downloading", isDownloading.get())
            put("downloadName", downloadingName)
            put("freeMB", freeMB)
            put("models", arr)
            put("engineInfo", sysInfo)
        }
    }

    private fun openHttpsFollowingRedirects(initialUrl: String): HttpURLConnection {
        var current = initialUrl
        var redirects = 0
        while (redirects <= MAX_REDIRECTS) {
            val parsed = URL(current)
            if (!parsed.protocol.equals("https", ignoreCase = true)) {
                throw IllegalArgumentException("केवल HTTPS लिंक मान्य हैं!")
            }
            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20000
                readTimeout = 30000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "MitraAIPet/2.0 (Android)")
            }
            conn.connect()
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("Redirect location missing")
                conn.disconnect()
                current = if (loc.startsWith("http", ignoreCase = true)) loc else URL(parsed, loc).toString()
                redirects++
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                throw IllegalStateException("HTTP $code त्रुटि — लिंक या इंटरनेट जाँचें")
            }
            return conn
        }
        throw IllegalStateException("बहुत अधिक redirects")
    }

    private fun startRecognitionInternal(lang: String) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                emitSttEvent("error", "unavailable")
                return@post
            }
            try {
                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
                        setRecognitionListener(object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) { emitSttEvent("ready", "") }
                            override fun onBeginningOfSpeech() {}
                            override fun onRmsChanged(rmsdB: Float) { emitSttEvent("rms", rmsdB.toString()) }
                            override fun onBufferReceived(buffer: ByteArray?) {}
                            override fun onEndOfSpeech() {}
                            override fun onError(error: Int) {
                                val code = when (error) {
                                    SpeechRecognizer.ERROR_NO_MATCH,
                                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no_speech"
                                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "permission"
                                    SpeechRecognizer.ERROR_NETWORK,
                                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "network"
                                    else -> "code_$error"
                                }
                                emitSttEvent("error", code)
                            }
                            override fun onResults(results: Bundle?) {
                                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: ""
                                emitSttEvent("result", text)
                            }
                            override fun onPartialResults(partialResults: Bundle?) {
                                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                                if (!text.isNullOrEmpty()) emitSttEvent("partial", text)
                            }
                            override fun onEvent(eventType: Int, params: Bundle?) {}
                        })
                    }
                } else {
                    speechRecognizer?.cancel()
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (lang.isNotEmpty()) lang else "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                }
                speechRecognizer?.startListening(intent)
            } catch (_: Throwable) {
                emitSttEvent("error", "init_failed")
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "imported_model.gguf"
        } catch (_: Throwable) {
            "imported_model.gguf"
        }
    }

    private fun importModelFromUri(uri: Uri) {
        if (!isDownloading.compareAndSet(false, true)) {
            emitLlmEvent("download_error", JSONObject().put("message", "पहले से एक डाउनलोड/इंपोर्ट चालू है।"))
            return
        }
        val safeName = sanitizeFileName(queryDisplayName(uri))
        downloadingName = safeName
        cancelDownloadFlag.set(false)

        downloadJob = scope.launch {
            val partFile = File(modelsDir, "$safeName.part")
            val finalFile = File(modelsDir, safeName)
            try {
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buf = ByteArray(64 * 1024)
                        var copied = 0L
                        var lastEmit = 0L
                        while (true) {
                            if (cancelDownloadFlag.get()) throw InterruptedException("Cancelled")
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            copied += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit > 250) {
                                lastEmit = now
                                emitLlmEvent("download_progress", JSONObject().apply {
                                    put("name", safeName)
                                    put("percent", -1)
                                    put("downloadedMB", Math.round(copied / (1024.0 * 1024.0) * 10.0) / 10.0)
                                    put("totalMB", 0)
                                    put("speedMbps", 0)
                                    put("mode", "import")
                                })
                            }
                        }
                    }
                } ?: throw IllegalStateException("फ़ाइल खोली नहीं जा सकी।")

                if (!hasGgufMagic(partFile)) {
                    partFile.delete()
                    throw IllegalStateException("यह वैध .gguf मॉडल फ़ाइल नहीं है (GGUF हेडर नहीं मिला)।")
                }
                if (finalFile.exists()) finalFile.delete()
                partFile.renameTo(finalFile)
                isDownloading.set(false)
                downloadingName = ""
                emitLlmEvent("download_done", JSONObject().apply {
                    put("name", safeName)
                    put("status", buildStatusJson())
                })
            } catch (t: Throwable) {
                partFile.delete()
                isDownloading.set(false)
                downloadingName = ""
                val msg = if (t is InterruptedException) "इंपोर्ट रद्द किया गया।" else (t.message ?: "इंपोर्ट विफल")
                emitLlmEvent("download_error", JSONObject().apply {
                    put("message", msg)
                    put("status", buildStatusJson())
                })
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_GGUF && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            importModelFromUri(uri)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_RECORD_AUDIO) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                val lang = pendingSttLang ?: "hi-IN"
                pendingSttLang = null
                startRecognitionInternal(lang)
            } else {
                pendingSttLang = null
                emitSttEvent("error", "permission")
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        cancelDownloadFlag.set(true)
        downloadJob?.cancel()
        activeModel?.let {
            try { Llama.releaseModel(it) } catch (_: Throwable) {}
            activeModel = null
        }
        speechRecognizer?.let {
            try { it.cancel(); it.destroy() } catch (_: Throwable) {}
            speechRecognizer = null
        }
        tts?.let {
            try { it.stop(); it.shutdown() } catch (_: Throwable) {}
            tts = null
        }
        scope.cancel()
        try { webView.destroy() } catch (_: Throwable) {}
        super.onDestroy()
    }

    inner class AndroidBridge {

        // --- Voice TTS ---
        @JavascriptInterface
        fun speak(text: String?, emotion: String?, pitch: Double, rate: Double, voiceName: String?): Boolean {
            val engine = tts ?: return false
            if (!ttsReady || text.isNullOrBlank()) return false
            return try {
                if (!voiceName.isNullOrEmpty()) {
                    engine.voices?.firstOrNull { it.name == voiceName }?.let { engine.voice = it }
                } else {
                    val hi = Locale("hi", "IN")
                    if (engine.isLanguageAvailable(hi) >= TextToSpeech.LANG_AVAILABLE) {
                        engine.language = hi
                    }
                }
                engine.setPitch(pitch.toFloat().coerceIn(0.6f, 2.0f))
                engine.setSpeechRate(rate.toFloat().coerceIn(0.6f, 1.6f))
                val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
                res == TextToSpeech.SUCCESS
            } catch (_: Throwable) {
                false
            }
        }

        @JavascriptInterface
        fun stopSpeaking() {
            try { tts?.stop() } catch (_: Throwable) {}
        }

        @JavascriptInterface
        fun getVoicesJson(): String {
            val arr = JSONArray()
            val engine = tts
            if (ttsReady && engine != null) {
                try {
                    engine.voices?.forEach { v ->
                        arr.put(JSONObject().apply {
                            put("name", v.name)
                            put("lang", v.locale?.toLanguageTag() ?: "")
                        })
                    }
                } catch (_: Throwable) {}
            }
            return arr.toString()
        }

        // --- Voice STT ---
        @JavascriptInterface
        fun startListening(lang: String?) {
            mainHandler.post {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    pendingSttLang = if (!lang.isNullOrEmpty()) lang else "hi-IN"
                    requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_RECORD_AUDIO)
                    return@post
                }
                startRecognitionInternal(lang ?: "hi-IN")
            }
        }

        @JavascriptInterface
        fun stopListening() {
            mainHandler.post {
                try { speechRecognizer?.stopListening() } catch (_: Throwable) {}
                emitSttEvent("end", "")
            }
        }

        // --- Haptics ---
        @JavascriptInterface
        @Suppress("DEPRECATION")
        fun vibrate(ms: Long) {
            try {
                val clamped = ms.coerceIn(10L, 200L)
                val vib: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
                } else {
                    getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (vib != null && vib.hasVibrator()) {
                    vib.vibrate(VibrationEffect.createOneShot(clamped, VibrationEffect.DEFAULT_AMPLITUDE))
                }
            } catch (_: Throwable) {}
        }

        // --- Local LLM Hub (llama.cpp) ---
        @JavascriptInterface
        fun getLlmStatusJson(): String {
            return buildStatusJson().toString()
        }

        @JavascriptInterface
        fun downloadModel(url: String?, fileName: String?) {
            val cleanUrl = url?.trim() ?: ""
            if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
                emitLlmEvent("download_error", JSONObject().put("message", "कृपया सही https:// .gguf लिंक डालें।"))
                return
            }
            if (!isDownloading.compareAndSet(false, true)) {
                emitLlmEvent("download_error", JSONObject().put("message", "पहले से एक डाउनलोड चालू है!"))
                return
            }
            val safeName = sanitizeFileName(
                if (!fileName.isNullOrBlank()) fileName else cleanUrl.substringBefore('?').substringAfterLast('/')
            )
            downloadingName = safeName
            cancelDownloadFlag.set(false)

            emitLlmEvent("download_progress", JSONObject().apply {
                put("name", safeName)
                put("percent", 0)
                put("downloadedMB", 0)
                put("totalMB", 0)
                put("speedMbps", 0)
                put("mode", "download")
            })

            downloadJob = scope.launch {
                val partFile = File(modelsDir, "$safeName.part")
                val finalFile = File(modelsDir, safeName)
                var conn: HttpURLConnection? = null
                try {
                    conn = openHttpsFollowingRedirects(cleanUrl)
                    val totalBytes = conn.contentLengthLong
                    val availBytes = getAvailableBytes()
                    if (totalBytes > 0 && availBytes > 0 && availBytes < totalBytes + 64L * 1024L * 1024L) {
                        throw IllegalStateException("फ़ोन में पर्याप्त खाली जगह नहीं है!")
                    }
                    BufferedInputStream(conn.inputStream, 64 * 1024).use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buf = ByteArray(64 * 1024)
                            var downloaded = 0L
                            val startedAt = System.currentTimeMillis()
                            var lastEmit = 0L
                            while (true) {
                                if (cancelDownloadFlag.get()) throw InterruptedException("Cancelled")
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 250) {
                                    lastEmit = now
                                    val elapsedSec = ((now - startedAt).coerceAtLeast(1L)) / 1000.0
                                    val speedMBs = (downloaded / (1024.0 * 1024.0)) / elapsedSec
                                    val pct = if (totalBytes > 0) ((downloaded * 100.0) / totalBytes).toInt().coerceIn(0, 99) else -1
                                    emitLlmEvent("download_progress", JSONObject().apply {
                                        put("name", safeName)
                                        put("percent", pct)
                                        put("downloadedMB", Math.round(downloaded / (1024.0 * 1024.0) * 10.0) / 10.0)
                                        put("totalMB", if (totalBytes > 0) Math.round(totalBytes / (1024.0 * 1024.0) * 10.0) / 10.0 else 0)
                                        put("speedMbps", Math.round(speedMBs * 10.0) / 10.0)
                                        put("mode", "download")
                                    })
                                }
                            }
                        }
                    }

                    if (!hasGgufMagic(partFile)) {
                        partFile.delete()
                        throw IllegalStateException("डाउनलोड की गई फ़ाइल वैध GGUF मॉडल नहीं है (गलत URL या अधूरा डाउनलोड)।")
                    }
                    if (finalFile.exists()) finalFile.delete()
                    partFile.renameTo(finalFile)
                    isDownloading.set(false)
                    downloadingName = ""
                    emitLlmEvent("download_done", JSONObject().apply {
                        put("name", safeName)
                        put("status", buildStatusJson())
                    })
                } catch (t: Throwable) {
                    partFile.delete()
                    isDownloading.set(false)
                    downloadingName = ""
                    val msg = if (t is InterruptedException) "डाउनलोड रद्द किया गया।" else (t.message ?: "डाउनलोड विफल हुआ")
                    emitLlmEvent("download_error", JSONObject().apply {
                        put("message", msg)
                        put("status", buildStatusJson())
                    })
                } finally {
                    try { conn?.disconnect() } catch (_: Throwable) {}
                }
            }
        }

        @JavascriptInterface
        fun cancelDownload() {
            cancelDownloadFlag.set(true)
            downloadJob?.cancel()
        }

        @JavascriptInterface
        fun pickLocalModel() {
            mainHandler.post {
                try {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    startActivityForResult(intent, REQ_PICK_GGUF)
                } catch (_: Throwable) {
                    emitLlmEvent("download_error", JSONObject().put("message", "फ़ाइल पिकर नहीं खुल सका।"))
                }
            }
        }

        @JavascriptInterface
        fun loadLocalModel(fileName: String?) {
            val safeName = sanitizeFileName(fileName ?: "")
            val file = File(modelsDir, safeName)
            if (!file.exists()) {
                emitLlmEvent("load_error", JSONObject().put("message", "मॉडल फ़ाइल नहीं मिली: $safeName"))
                return
            }
            if (!isLoadingModel.compareAndSet(false, true)) {
                emitLlmEvent("load_error", JSONObject().put("message", "एक मॉडल पहले से लोड हो रहा है..."))
                return
            }
            emitLlmEvent("load_start", JSONObject().put("name", safeName))

            scope.launch {
                try {
                    activeModel?.let {
                        try { Llama.releaseModel(it) } catch (_: Throwable) {}
                        activeModel = null
                        activeModelName = ""
                    }
                    val threads = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(2, 6)
                    val cfg = LlamaConfig(
                        contextSize = 1024,
                        threads = threads,
                        gpuLayers = 0,
                        temperature = 0.72f,
                        topP = 0.9f,
                        topK = 40,
                        seed = -1
                    )
                    val loaded = Llama.loadModel(file.absolutePath, cfg)
                    activeModel = loaded
                    activeModelName = safeName
                    isLoadingModel.set(false)
                    emitLlmEvent("load_done", JSONObject().apply {
                        put("name", safeName)
                        put("status", buildStatusJson())
                    })
                } catch (t: Throwable) {
                    activeModel = null
                    activeModelName = ""
                    isLoadingModel.set(false)
                    emitLlmEvent("load_error", JSONObject().apply {
                        put("message", t.message ?: "मॉडल लोड करने में समस्या आई (RAM कम हो सकती है)।")
                        put("status", buildStatusJson())
                    })
                }
            }
        }

        @JavascriptInterface
        fun unloadLocalModel() {
            scope.launch {
                activeModel?.let {
                    try { Llama.releaseModel(it) } catch (_: Throwable) {}
                }
                activeModel = null
                activeModelName = ""
                emitLlmEvent("unloaded", JSONObject().put("status", buildStatusJson()))
            }
        }

        @JavascriptInterface
        fun deleteLocalModel(fileName: String?) {
            val safeName = sanitizeFileName(fileName ?: "")
            scope.launch {
                if (activeModelName == safeName) {
                    activeModel?.let { try { Llama.releaseModel(it) } catch (_: Throwable) {} }
                    activeModel = null
                    activeModelName = ""
                }
                val file = File(modelsDir, safeName)
                if (file.exists()) file.delete()
                emitLlmEvent("deleted", JSONObject().apply {
                    put("name", safeName)
                    put("status", buildStatusJson())
                })
            }
        }

        @JavascriptInterface
        fun generateLlm(userPrompt: String?, systemPrompt: String?, maxTokens: Int) {
            val model = activeModel
            if (model == null || !model.isLoaded) {
                emitLlmEvent("reply", JSONObject().put("ok", false).put("error", "कोई लोकल LLM लोड नहीं है।"))
                return
            }
            if (!isGenerating.compareAndSet(false, true)) {
                emitLlmEvent("reply", JSONObject().put("ok", false).put("error", "पहले सवाल का जवाब तैयार हो रहा है..."))
                return
            }
            val prompt = userPrompt ?: ""
            val sys = systemPrompt ?: ""
            val maxT = maxTokens.coerceIn(32, 256)

            scope.launch {
                try {
                    val res = Llama.complete(
                        model = model,
                        prompt = prompt,
                        systemPrompt = sys,
                        maxTokens = maxT
                    )
                    isGenerating.set(false)
                    emitLlmEvent("reply", JSONObject().apply {
                        put("ok", true)
                        put("text", res.text)
                        put("tokensGenerated", res.tokensGenerated)
                        put("tokensPerSecond", Math.round(res.tokensPerSecond * 10.0) / 10.0)
                        put("timeMs", res.generateTimeMs)
                        put("modelName", activeModelName)
                    })
                } catch (t: Throwable) {
                    isGenerating.set(false)
                    emitLlmEvent("reply", JSONObject().apply {
                        put("ok", false)
                        put("error", t.message ?: "LLM जवाब बनाते समय त्रुटि आई।")
                    })
                }
            }
        }
    }
}
