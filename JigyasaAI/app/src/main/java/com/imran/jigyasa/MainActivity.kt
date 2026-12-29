package com.imran.jigyasa

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.io.File

/**
 * Jigyasa AI Native Android Shell:
 * Hosts the offline-bundled avatar UI + provides strict, non-overlapping native audio hardware bridge:
 * - Vosk 100% Offline Hindi STT (bundled 44 MB model-hi)
 * - Android System SpeechRecognizer (switchable for Hinglish/English)
 * - Native Android TextToSpeech with Male/Female voice selection + onRangeStart lip-sync
 * - PCM synthesized turn-taking chimes
 * - Native file persistence + SAF JSON Export/Import + Image Picker
 */
class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var chimePlayer: AudioChimePlayer
    private lateinit var ttsController: TtsController
    private lateinit var voskStt: VoskOfflineStt
    private lateinit var systemStt: SystemSttController

    private val mainHandler = Handler(Looper.getMainLooper())
    private val memoryFile by lazy { File(filesDir, "jigyasa_memory.json") }

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingExportJson: String? = null
    private var pendingListenRequest: Triple<String, String, Boolean>? = null

    // Runtime microphone permission launcher
    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        emitJs("onMicPermission", JSONObject().put("granted", granted).toString())
        if (granted) {
            val pending = pendingListenRequest
            pendingListenRequest = null
            if (pending != null) {
                startListeningInternal(pending.first, pending.second, pending.third)
            }
        } else {
            pendingListenRequest = null
            chimePlayer.play("stop")
            Toast.makeText(this, "बोलकर पूछने के लिए माइक्रोफ़ोन अनुमति आवश्यक है।", Toast.LENGTH_LONG).show()
        }
    }

    // Image picker for Teach Studio Visual Mode
    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = filePathCallback
        filePathCallback = null
        if (cb == null) return@registerForActivityResult
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val data = result.data
            val uris = mutableListOf<Uri>()
            data?.data?.let { uris.add(it) }
            val clip = data?.clipData
            if (clip != null) {
                for (i in 0 until clip.itemCount) {
                    clip.getItemAt(i).uri?.let { uris.add(it) }
                }
            }
            cb.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
        } else {
            cb.onReceiveValue(null)
        }
    }

    // SAF JSON Export launcher
    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val json = pendingExportJson
        pendingExportJson = null
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null && json != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(this, "नॉलेज पैक सेव हो गया ✓", Toast.LENGTH_SHORT).show()
                emitJs("onExportResult", JSONObject().put("ok", true).toString())
            } catch (t: Throwable) {
                emitJs("onExportResult", JSONObject().put("ok", false).put("error", t.message).toString())
            }
        }
    }

    // SAF JSON Import launcher
    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            try {
                val content = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                if (!content.isNullOrBlank()) {
                    emitJs("onImportJson", JSONObject().put("json", content).toString())
                }
            } catch (t: Throwable) {
                Toast.makeText(this, "इम्पोर्ट त्रुटि: ${t.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        chimePlayer = AudioChimePlayer()

        ttsController = TtsController(this, object : TtsController.Listener {
            override fun onTtsReady(ready: Boolean, voiceInfo: String) {
                emitJs("onTtsReady", JSONObject().put("ready", ready).put("voice", voiceInfo).toString())
            }

            override fun onTtsStart(sessionId: Int) {
                emitJs("onTtsStart", JSONObject().put("sessionId", sessionId).toString())
            }

            override fun onTtsRange(sessionId: Int, globalCharIndex: Int) {
                emitJs("onTtsRange", JSONObject().put("sessionId", sessionId).put("index", globalCharIndex).toString())
            }

            override fun onTtsDone(sessionId: Int) {
                emitJs("onTtsDone", JSONObject().put("sessionId", sessionId).toString())
            }

            override fun onTtsError(sessionId: Int, message: String) {
                emitJs("onTtsError", JSONObject().put("sessionId", sessionId).put("message", message).toString())
            }
        })

        voskStt = VoskOfflineStt(this, object : VoskOfflineStt.Listener {
            override fun onVoskStatus(status: String, ready: Boolean, message: String) {
                emitJs(
                    "onVoskStatus",
                    JSONObject().put("status", status).put("ready", ready).put("message", message).toString()
                )
            }

            override fun onSttRms(level0to100: Int) {
                emitJs("onSttRms", JSONObject().put("level", level0to100).toString())
            }

            override fun onSttPartial(text: String) {
                emitJs("onSttPartial", JSONObject().put("text", text).toString())
            }

            override fun onSttFinal(text: String) {
                emitJs("onSttFinal", JSONObject().put("text", text).toString())
            }

            override fun onSttError(message: String) {
                chimePlayer.play("stop")
                emitJs("onSttError", JSONObject().put("message", message).toString())
            }
        })

        systemStt = SystemSttController(this, object : SystemSttController.Listener {
            override fun onSttRms(level0to100: Int) {
                emitJs("onSttRms", JSONObject().put("level", level0to100).toString())
            }

            override fun onSttPartial(text: String) {
                emitJs("onSttPartial", JSONObject().put("text", text).toString())
            }

            override fun onSttFinal(text: String) {
                emitJs("onSttFinal", JSONObject().put("text", text).toString())
            }

            override fun onSttError(message: String) {
                chimePlayer.play("stop")
                emitJs("onSttError", JSONObject().put("message", message).toString())
            }
        })

        webView = WebView(this).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                cacheMode = WebSettings.LOAD_DEFAULT
                builtInZoomControls = false
                displayZoomControls = false
                textZoom = 100
            }
            addJavascriptInterface(AndroidBridge(), "AndroidAI")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    // Push current offline Vosk status once page finishes loading
                    emitJs("onVoskStatus", voskStt.getStatusJson())
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    this@MainActivity.filePathCallback?.onReceiveValue(null)
                    this@MainActivity.filePathCallback = filePathCallback
                    return try {
                        val intent = fileChooserParams?.createIntent()
                            ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "image/*"
                            }
                        fileChooserLauncher.launch(intent)
                        true
                    } catch (_: Throwable) {
                        this@MainActivity.filePathCallback = null
                        false
                    }
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    if (request == null) return
                    val hasMic = ContextCompat.checkSelfPermission(
                        this@MainActivity, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMic) {
                        request.grant(request.resources)
                    } else {
                        request.deny()
                    }
                }
            }
        }

        setContentView(webView)
        webView.loadUrl("file:///android_asset/index.html")

        // Preload bundled 44MB offline Hindi Vosk model in background immediately
        voskStt.prepareAsync()

        // Smart back button handling (close open modal dialog first)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript(
                    "(function(){var d=document.getElementById('settingsDialog');if(d&&d.open){d.close();return true;}return false;})()"
                ) { res ->
                    if (res != "true") {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
    }

    /**
     * Strict hardware turn-taking mutex:
     * Starting listening ALWAYS stops TTS first so the mic physically never captures AI speech.
     */
    private fun startListeningInternal(engine: String, langTag: String, preferOffline: Boolean) {
        ttsController.stop()
        voskStt.stopListening()
        systemStt.stopListening()
        chimePlayer.play("listen")

        // Slight gap so chime finishes fading before microphone capture opens
        mainHandler.postDelayed({
            val wantSystem = engine == "system"
            if (wantSystem) {
                systemStt.startListening(langTag, preferOffline)
            } else {
                voskStt.startListening()
            }
        }, 190L)
    }

    private fun stopListeningInternal() {
        voskStt.stopListening()
        systemStt.stopListening()
    }

    private fun emitJs(fnName: String, jsonPayload: String) {
        mainHandler.post {
            if (!::webView.isInitialized) return@post
            val quoted = JSONObject.quote(jsonPayload)
            webView.evaluateJavascript(
                "window.NativeBridgeCallbacks && window.NativeBridgeCallbacks.$fnName && window.NativeBridgeCallbacks.$fnName(JSON.parse($quoted));",
                null
            )
        }
    }

    override fun onPause() {
        super.onPause()
        stopListeningInternal()
        ttsController.stop()
    }

    override fun onDestroy() {
        voskStt.release()
        systemStt.release()
        ttsController.release()
        chimePlayer.release()
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }

    private inner class AndroidBridge {

        @JavascriptInterface
        fun isNative(): Boolean = true

        @JavascriptInterface
        fun getAppInfo(): String {
            return JSONObject().apply {
                put("version", BuildConfig.VERSION_NAME)
                put("sdk", android.os.Build.VERSION.SDK_INT)
                put("offlineModel", "vosk-model-small-hi-0.22")
            }.toString()
        }

        @JavascriptInterface
        fun hasMicPermission(): Boolean {
            return ContextCompat.checkSelfPermission(
                this@MainActivity, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        }

        @JavascriptInterface
        fun requestMicPermission() {
            mainHandler.post {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        @JavascriptInterface
        fun getVoskStatus(): String = voskStt.getStatusJson()

        @JavascriptInterface
        fun getAvailableVoices(): String = ttsController.getVoicesSummaryJson()

        @JavascriptInterface
        fun playChime(kind: String) {
            chimePlayer.play(kind)
        }

        @JavascriptInterface
        fun startListen(engine: String, langTag: String, preferOffline: Boolean) {
            mainHandler.post {
                if (hasMicPermission()) {
                    startListeningInternal(engine, langTag, preferOffline)
                } else {
                    pendingListenRequest = Triple(engine, langTag, preferOffline)
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }

        @JavascriptInterface
        fun stopListen() {
            mainHandler.post {
                stopListeningInternal()
            }
        }

        @JavascriptInterface
        fun speak(text: String, langTag: String, gender: String, rate: Float): Int {
            // Strict Mutex: STOP mic synchronously before speaking!
            stopListeningInternal()
            return ttsController.speak(
                rawText = text,
                langTag = langTag,
                isFemale = gender.equals("female", ignoreCase = true),
                rate = rate
            )
        }

        @JavascriptInterface
        fun stopSpeak() {
            ttsController.stop()
        }

        @JavascriptInterface
        fun saveMemoryFile(json: String): Boolean {
            return try {
                memoryFile.writeText(json, Charsets.UTF_8)
                true
            } catch (_: Throwable) {
                false
            }
        }

        @JavascriptInterface
        fun loadMemoryFile(): String {
            return try {
                if (memoryFile.exists()) memoryFile.readText(Charsets.UTF_8) else ""
            } catch (_: Throwable) {
                ""
            }
        }

        @JavascriptInterface
        fun exportJsonDialog(json: String, filename: String) {
            mainHandler.post {
                pendingExportJson = json
                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                    putExtra(Intent.EXTRA_TITLE, filename.ifBlank { "jigyasa-knowledge-pack.json" })
                }
                try {
                    exportLauncher.launch(intent)
                } catch (_: Throwable) {
                    Toast.makeText(this@MainActivity, "फ़ाइल सेव डायलॉग नहीं खुल सका।", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun importJsonDialog() {
            mainHandler.post {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain"))
                }
                try {
                    importLauncher.launch(intent)
                } catch (_: Throwable) {
                    Toast.makeText(this@MainActivity, "फ़ाइल पिकर नहीं खुल सका।", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun copyText(text: String) {
            mainHandler.post {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("JigyasaAI", text))
                Toast.makeText(this@MainActivity, "कॉपी हो गया ✓", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
