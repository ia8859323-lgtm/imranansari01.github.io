package com.imran.jarvis.link

import android.content.Context
import android.os.Build
import com.imran.jarvis.core.JarvisPrefs
import com.imran.jarvis.core.JarvisSafetyGuard
import com.imran.jarvis.net.SimpleWebSocketClient
import com.imran.jarvis.service.GeminiHandToolExecutor
import com.imran.jarvis.service.JarvisAccessibilityService
import com.imran.jarvis.service.JarvisAgentExecutor
import com.imran.jarvis.service.JarvisPointerOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RemoteLinkStatus { DISCONNECTED, CONNECTING, CONNECTED, ERROR }

data class RemoteLinkState(
    val status: RemoteLinkStatus = RemoteLinkStatus.DISCONNECTED,
    val roomCode: String = "",
    val controllerCount: Int = 0,
    val isStreamingScreen: Boolean = false,
    val commandsHandled: Int = 0,
    val lastCommand: String = "",
    val statusText: String = "रिमोट लिंक बंद है"
)

/**
 * Connects this phone's Accessibility "Hand" online to a `GeminiHandBridge` relay server
 * so a linked browser/PC Gemini Live session can see the screen (except banking/UPI/PIN apps)
 * and execute real-time hand actions remotely.
 */
object RemoteHandLinkManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wsClient: SimpleWebSocketClient? = null
    private var streamJob: Job? = null
    private var appContext: Context? = null

    private val _state = MutableStateFlow(RemoteLinkState())
    val state: StateFlow<RemoteLinkState> = _state.asStateFlow()

    fun connect(context: Context, bridgeUrl: String, roomCode: String, token: String): Result<Unit> {
        val ctx = context.applicationContext
        val cleanUrl = bridgeUrl.trim()
        val cleanRoom = RemoteHandProtocol.normalizeRoomCode(roomCode)
        if (cleanUrl.isBlank()) {
            return Result.failure(IllegalArgumentException("पहले Bridge Server URL डालें (उदा: ws://192.168.1.5:8787 या wss://...)."))
        }
        if (cleanRoom.length < 4) {
            return Result.failure(IllegalArgumentException("कम से कम 4 अक्षर का Room Code डालें (उदा: IMRAN1)."))
        }

        val prefs = JarvisPrefs(ctx)
        prefs.setBridgeUrl(cleanUrl)
        prefs.setBridgeRoom(cleanRoom)
        prefs.setBridgeToken(token.trim())

        disconnect(silent = true)
        appContext = ctx

        _state.value = RemoteLinkState(
            status = RemoteLinkStatus.CONNECTING,
            roomCode = cleanRoom,
            statusText = "Bridge से जुड़ रहा है ($cleanRoom)..."
        )

        val wsUrl = RemoteHandProtocol.buildPhoneWsUrl(cleanUrl, cleanRoom, token)
        val client = SimpleWebSocketClient(
            url = wsUrl,
            listener = object : SimpleWebSocketClient.Listener {
                override fun onOpen() {
                    val dm = ctx.resources.displayMetrics
                    val a11y = JarvisAccessibilityService.instance != null
                    val pkg = JarvisAccessibilityService.currentForegroundPackage
                    val hello = RemoteHandProtocol.buildPhoneHello(
                        deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
                        screenWidth = dm.widthPixels,
                        screenHeight = dm.heightPixels,
                        a11yConnected = a11y,
                        isProtected = JarvisSafetyGuard.isProtectedPackage(pkg)
                    )
                    wsClient?.sendText(hello.toString())
                    _state.update {
                        it.copy(
                            status = RemoteLinkStatus.CONNECTED,
                            statusText = "✓ ऑनलाइन लिंक्ड! Room: $cleanRoom"
                        )
                    }
                    JarvisAgentExecutor.logExternalAction("REMOTE_LINK", true, "Bridge से जुड़ा (Room: $cleanRoom)")
                    scope.launch { pushScreenSnapshot(ctx, includeTree = true) }
                }

                override fun onText(text: String) {
                    handleBridgeMessage(ctx, text)
                }

                override fun onClosed(code: Int, reason: String) {
                    cleanupStream()
                    _state.update {
                        it.copy(
                            status = RemoteLinkStatus.DISCONNECTED,
                            controllerCount = 0,
                            isStreamingScreen = false,
                            statusText = if (reason.isBlank()) "लिंक डिस्कनेक्ट ($code)" else "डिस्कनेक्ट: $reason"
                        )
                    }
                }

                override fun onFailure(error: Throwable) {
                    cleanupStream()
                    val msg = error.message ?: "Bridge कनेक्शन विफल"
                    _state.update {
                        it.copy(
                            status = RemoteLinkStatus.ERROR,
                            controllerCount = 0,
                            isStreamingScreen = false,
                            statusText = "लिंक एरर: $msg"
                        )
                    }
                }
            }
        )
        wsClient = client
        client.connect()
        return Result.success(Unit)
    }

    fun disconnect(silent: Boolean = false) {
        cleanupStream()
        val client = wsClient
        wsClient = null
        runCatching { client?.close(1000, "Phone unlinked") }
        if (!silent) {
            _state.update {
                RemoteLinkState(
                    status = RemoteLinkStatus.DISCONNECTED,
                    statusText = "रिमोट लिंक बंद कर दिया गया"
                )
            }
            JarvisAgentExecutor.logExternalAction("REMOTE_LINK", true, "फ़ोन लिंक सुरक्षित रूप से डिस्कनेक्ट किया गया")
        }
    }

    private fun handleBridgeMessage(ctx: Context, rawJson: String) {
        when (val msg = RemoteHandProtocol.parseBridgeMessage(rawJson)) {
            is RemoteHandProtocol.BridgeMessage.Paired -> {
                _state.update {
                    it.copy(
                        controllerCount = msg.controllerCount,
                        statusText = if (msg.controllerCount > 0) {
                            "● Live Hand Active • ${msg.controllerCount} कंट्रोलर जुड़े"
                        } else {
                            "✓ Room ${msg.room} तैयार — PC/Web से जुड़ें"
                        }
                    )
                }
            }
            is RemoteHandProtocol.BridgeMessage.Ping -> {
                wsClient?.sendText(RemoteHandProtocol.buildPong(msg.ts).toString())
            }
            is RemoteHandProtocol.BridgeMessage.RequestScreen -> {
                scope.launch { pushScreenSnapshot(ctx, includeTree = msg.includeTree) }
            }
            is RemoteHandProtocol.BridgeMessage.StreamControl -> {
                setScreenStreaming(ctx, msg.enabled)
            }
            is RemoteHandProtocol.BridgeMessage.ExecuteTool -> {
                scope.launch {
                    val cmd = msg.command
                    _state.update { it.copy(lastCommand = cmd.toolName) }
                    val result = GeminiHandToolExecutor.executeTool(
                        context = ctx,
                        toolName = cmd.toolName,
                        args = cmd.args,
                        sourceTag = "REMOTE",
                        includeScreenshot = true
                    )
                    wsClient?.sendText(
                        RemoteHandProtocol.buildToolResult(
                            callId = cmd.callId,
                            toolName = cmd.toolName,
                            ok = result.ok,
                            detail = result.detail,
                            screenChanged = result.screenChanged,
                            screenTree = result.screenTree,
                            isProtected = result.isProtected
                        ).toString()
                    )
                    val dm = ctx.resources.displayMetrics
                    wsClient?.sendText(
                        RemoteHandProtocol.buildScreenFrame(
                            jpegBase64 = result.freshScreenshotBase64,
                            packageName = result.packageName,
                            screenTree = result.screenTree,
                            isProtected = result.isProtected,
                            screenWidth = dm.widthPixels,
                            screenHeight = dm.heightPixels
                        ).toString()
                    )
                    _state.update { it.copy(commandsHandled = it.commandsHandled + 1) }
                }
            }
            is RemoteHandProtocol.BridgeMessage.Error -> {
                _state.update { it.copy(status = RemoteLinkStatus.ERROR, statusText = "Bridge एरर: ${msg.message}") }
            }
            RemoteHandProtocol.BridgeMessage.Unknown -> Unit
        }
    }

    private fun setScreenStreaming(ctx: Context, enable: Boolean) {
        cleanupStream()
        _state.update { it.copy(isStreamingScreen = enable) }
        if (!enable) return
        streamJob = scope.launch {
            while (wsClient?.isOpen() == true && _state.value.isStreamingScreen) {
                pushScreenSnapshot(ctx, includeTree = false)
                delay(1400L)
            }
        }
    }

    private suspend fun pushScreenSnapshot(ctx: Context, includeTree: Boolean) {
        val svc = JarvisAccessibilityService.instance
        val dm = ctx.resources.displayMetrics
        if (svc == null) {
            wsClient?.sendText(
                RemoteHandProtocol.buildScreenFrame(
                    jpegBase64 = null,
                    packageName = "",
                    screenTree = "[Accessibility Service OFF]",
                    isProtected = false,
                    screenWidth = dm.widthPixels,
                    screenHeight = dm.heightPixels
                ).toString()
            )
            return
        }
        val snap = svc.dumpInteractiveScreen()
        val isProt = snap.isProtected || JarvisSafetyGuard.isProtectedPackage(snap.packageName)
        val shot = if (!isProt && JarvisPrefs(ctx).isVisionEnabled()) {
            JarvisAgentExecutor.setOverlayHiddenForScreenshot(true)
            JarvisPointerOverlay.setTemporarilyHidden(true)
            delay(100L)
            try {
                svc.captureScreenJpegBase64(maxWidthPx = 440, jpegQuality = 56)
            } finally {
                JarvisAgentExecutor.setOverlayHiddenForScreenshot(false)
                JarvisPointerOverlay.setTemporarilyHidden(false)
            }
        } else null

        wsClient?.sendText(
            RemoteHandProtocol.buildScreenFrame(
                jpegBase64 = shot,
                packageName = snap.packageName,
                screenTree = if (includeTree) snap.toCompactPrompt() else "",
                isProtected = isProt,
                screenWidth = snap.screenWidth,
                screenHeight = snap.screenHeight
            ).toString()
        )
    }

    private fun cleanupStream() {
        streamJob?.cancel()
        streamJob = null
    }
}
