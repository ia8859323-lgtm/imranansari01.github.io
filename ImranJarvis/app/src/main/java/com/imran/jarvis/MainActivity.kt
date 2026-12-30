package com.imran.jarvis

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.imran.jarvis.core.OrbState
import com.imran.jarvis.link.RemoteHandLinkManager
import com.imran.jarvis.link.RemoteLinkStatus
import com.imran.jarvis.service.GeminiLiveSessionManager
import com.imran.jarvis.service.JarvisAccessibilityService
import com.imran.jarvis.service.JarvisOverlayService
import com.imran.jarvis.service.LiveConnectionState
import com.imran.jarvis.ui.JarvisTab
import com.imran.jarvis.ui.JarvisViewModel
import com.imran.jarvis.ui.screens.AssistantTab
import com.imran.jarvis.ui.screens.BrainTab
import com.imran.jarvis.ui.screens.ControlTab
import com.imran.jarvis.ui.screens.LinkTab
import com.imran.jarvis.ui.screens.SafetyTab
import com.imran.jarvis.ui.theme.AlertRose
import com.imran.jarvis.ui.theme.ArcBlue
import com.imran.jarvis.ui.theme.ArcCyan
import com.imran.jarvis.ui.theme.BorderCyan
import com.imran.jarvis.ui.theme.JarvisTheme
import com.imran.jarvis.ui.theme.OkEmerald
import com.imran.jarvis.ui.theme.PanelDark
import com.imran.jarvis.ui.theme.SpaceBg
import com.imran.jarvis.ui.theme.TextHi
import com.imran.jarvis.ui.theme.TextMid

class MainActivity : ComponentActivity() {

    private val viewModel: JarvisViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#050A14")),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#050A14"))
        )
        super.onCreate(savedInstanceState)
        handleAutoListenIntent(intent)

        setContent {
            JarvisTheme {
                JarvisApp(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAutoListenIntent(intent)
    }

    private fun handleAutoListenIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(JarvisOverlayService.EXTRA_AUTO_LISTEN, false) == true) {
            intent.removeExtra(JarvisOverlayService.EXTRA_AUTO_LISTEN)
            viewModel.selectTab(JarvisTab.ASSISTANT)
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                viewModel.startListening()
            }
        }
    }
}

@Composable
private fun JarvisApp(viewModel: JarvisViewModel) {
    val state by viewModel.state.collectAsState()
    val isA11yOn by JarvisAccessibilityService.isConnected.collectAsState()
    val isOverlayOn by JarvisOverlayService.isRunning.collectAsState()
    val isHandsFreeLive by JarvisOverlayService.isHandsFree.collectAsState()
    val liveCall by GeminiLiveSessionManager.state.collectAsState()
    val remoteLink by RemoteHandLinkManager.state.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    fun toggleGeminiLiveCall() {
        val active = liveCall.connection == LiveConnectionState.CONNECTING ||
            liveCall.connection == LiveConnectionState.READY ||
            liveCall.connection == LiveConnectionState.ACTIVE_TOOL
        if (active) {
            viewModel.stopGeminiLiveCall()
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (activity != null) {
                ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.RECORD_AUDIO), 304)
            }
            viewModel.showToast("Gemini Live कॉल के लिए माइक अनुमति दें और दोबारा दबाएँ।", true)
            return
        }
        // Release hands-free SpeechRecognizer before starting full-duplex AudioRecord
        if (isHandsFreeLive) {
            viewModel.syncHandsFreePref(false)
            if (isOverlayOn) {
                context.startService(
                    Intent(context, JarvisOverlayService::class.java).apply { action = JarvisOverlayService.ACTION_HANDS_FREE_OFF }
                )
            }
        }
        viewModel.startGeminiLiveCall()
    }

    fun toggleMic() {
        if (state.orbState == OrbState.LISTENING) {
            viewModel.stopListening()
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (activity != null) {
                ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.RECORD_AUDIO), 301)
            }
            viewModel.showToast("कृपया माइक अनुमति दें और दोबारा ऑर्ब दबाएँ।")
            return
        }
        viewModel.startListening()
    }

    fun toggleOverlay(enable: Boolean) {
        if (!enable) {
            viewModel.syncHandsFreePref(false)
            context.startService(
                Intent(context, JarvisOverlayService::class.java).apply { action = JarvisOverlayService.ACTION_STOP }
            )
            return
        }
        if (!Settings.canDrawOverlays(context)) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            context.startActivity(intent)
            viewModel.showToast("'Display over other apps' अनुमति चालू करें और दोबारा स्विच दबाएँ।")
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            activity != null &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 302)
        }
        ContextCompat.startForegroundService(
            context,
            Intent(context, JarvisOverlayService::class.java).apply { action = JarvisOverlayService.ACTION_START }
        )
        viewModel.showToast("✓ फ़्लोटिंग Jarvis Mini-HUD + 120Hz ऐरो चालू!")
    }

    fun toggleHandsFree(enable: Boolean) {
        if (!enable) {
            viewModel.syncHandsFreePref(false)
            if (isOverlayOn) {
                context.startService(
                    Intent(context, JarvisOverlayService::class.java).apply { action = JarvisOverlayService.ACTION_HANDS_FREE_OFF }
                )
            }
            viewModel.showToast("लाइव हैंड्स-फ्री मोड बंद।")
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (activity != null) {
                ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.RECORD_AUDIO), 303)
            }
            viewModel.showToast("लाइव सुनने के लिए पहले माइक अनुमति दें।", true)
            return
        }
        if (!Settings.canDrawOverlays(context)) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            )
            viewModel.showToast("बैकग्राउंड में सुनने के लिए 'Display over other apps' चालू करें।", true)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            activity != null &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 302)
        }
        if (GeminiLiveSessionManager.isConnectedOrConnecting()) {
            viewModel.stopGeminiLiveCall()
        }
        viewModel.syncHandsFreePref(true)
        ContextCompat.startForegroundService(
            context,
            Intent(context, JarvisOverlayService::class.java).apply { action = JarvisOverlayService.ACTION_HANDS_FREE_ON }
        )
        viewModel.showToast("✓ LIVE हैंड्स-फ्री चालू! अब सिर्फ़ 'जार्विस' बोलिए।")
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        containerColor = SpaceBg,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = if (state.isToastError) AlertRose else OkEmerald,
                    contentColor = SpaceBg,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        topBar = {
            Surface(color = PanelDark, shadowElevation = 4.dp) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("IMRAN JARVIS AI", color = TextHi, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            val sub = when {
                                liveCall.connection == LiveConnectionState.READY || liveCall.connection == LiveConnectionState.ACTIVE_TOOL ->
                                    "v${BuildConfig.VERSION_NAME} • ● GEMINI LIVE HAND ON"
                                remoteLink.status == RemoteLinkStatus.CONNECTED ->
                                    "v${BuildConfig.VERSION_NAME} • ⇄ BRIDGE LINKED (${remoteLink.roomCode})"
                                isHandsFreeLive -> "v${BuildConfig.VERSION_NAME} • LIVE MIC ON"
                                isA11yOn -> "v${BuildConfig.VERSION_NAME} • Screen Vision ON"
                                else -> "v${BuildConfig.VERSION_NAME} • Basic Control"
                            }
                            Text(
                                text = sub,
                                color = if (isHandsFreeLive || isA11yOn || remoteLink.status == RemoteLinkStatus.CONNECTED || liveCall.connection == LiveConnectionState.READY) OkEmerald else ArcBlue,
                                fontSize = 10.sp
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = (if (state.geminiApiKey.isNotBlank()) OkEmerald else ArcCyan).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (liveCall.connection == LiveConnectionState.READY || liveCall.connection == LiveConnectionState.ACTIVE_TOOL) "LIVE-1"
                                else if (state.geminiApiKey.isNotBlank()) state.selectedModel.shortBadge else "OFFLINE",
                                color = if (state.geminiApiKey.isNotBlank()) OkEmerald else ArcCyan,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BorderCyan))
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = PanelDark) {
                val items = listOf(
                    Triple(JarvisTab.ASSISTANT, "Jarvis", Icons.Rounded.Mic),
                    Triple(JarvisTab.LINK, "लिंक", Icons.Rounded.Link),
                    Triple(JarvisTab.CONTROL, "ऑटो", Icons.Rounded.Tune),
                    Triple(JarvisTab.BRAIN, "दिमाग", Icons.Rounded.Psychology),
                    Triple(JarvisTab.SAFETY, "सुरक्षा", Icons.Rounded.Shield)
                )
                items.forEach { (tab, label, icon) ->
                    NavigationBarItem(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp)) },
                        label = { Text(label, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SpaceBg,
                            selectedTextColor = ArcCyan,
                            indicatorColor = ArcCyan,
                            unselectedIconColor = TextMid,
                            unselectedTextColor = TextMid
                        )
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            AnimatedContent(
                targetState = state.activeTab,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "jarvis_tab"
            ) { tab ->
                when (tab) {
                    JarvisTab.ASSISTANT -> AssistantTab(
                        state = state,
                        liveCall = liveCall,
                        isHandsFreeLive = isHandsFreeLive,
                        onToggleLiveCall = { toggleGeminiLiveCall() },
                        onToggleLiveMute = { viewModel.toggleLiveMute() },
                        onPushLiveScreen = { viewModel.pushLiveScreenNow() },
                        onToggleHandsFree = { toggleHandsFree(it) },
                        onMicToggle = { toggleMic() },
                        onSendText = { viewModel.submitCommand(it) },
                        onCancelTask = { viewModel.cancelActiveTask() },
                        onConfirmDecision = { viewModel.respondConfirmation(it) }
                    )
                    JarvisTab.LINK -> LinkTab(
                        state = state,
                        liveCall = liveCall,
                        remoteLink = remoteLink,
                        isAccessibilityOn = isA11yOn,
                        onToggleLiveCall = { toggleGeminiLiveCall() },
                        onConnectBridge = { url, room, token -> viewModel.connectRemoteBridge(url, room, token) },
                        onDisconnectBridge = { viewModel.disconnectRemoteBridge() },
                        onOpenAccessibility = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    )
                    JarvisTab.CONTROL -> ControlTab(
                        state = state,
                        isAccessibilityOn = isA11yOn,
                        isOverlayRunning = isOverlayOn,
                        onToggleOverlay = { toggleOverlay(it) },
                        onToggleVision = { viewModel.setVisionEnabled(it) },
                        onTogglePointerArrow = { viewModel.setPointerArrowEnabled(it) },
                        onToggleAutoVerify = { viewModel.setAutoVerifyEnabled(it) },
                        onOpenAccessibility = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        },
                        onDirectAction = { act, label -> viewModel.executeDirectAction(act, label) }
                    )
                    JarvisTab.BRAIN -> BrainTab(
                        state = state,
                        onSaveKey = { viewModel.saveGeminiKey(it) },
                        onTestApi = { viewModel.testGeminiConnection() },
                        onSelectModel = { viewModel.setSelectedModel(it) },
                        onSelectLiveVoice = { viewModel.setLiveVoice(it) },
                        onSelectLiveThinking = { viewModel.setLiveThinkingMode(it) },
                        onSetLiveContinuousVision = { viewModel.setLiveContinuousVision(it) },
                        onSetWakeWord = { viewModel.setWakeWordRequired(it) },
                        onSetHindi = { viewModel.setHindiVoice(it) },
                        onSetTts = { viewModel.setTtsEnabled(it) },
                        onClearHistory = { viewModel.clearHistory() }
                    )
                    JarvisTab.SAFETY -> SafetyTab(
                        state = state,
                        onToggleConfirmBeforePost = { viewModel.setConfirmBeforePost(it) }
                    )
                }
            }
        }
    }
}
