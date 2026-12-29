package com.imran.framegen

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Speed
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.imran.framegen.recorder.ScreenRecorderService
import com.imran.framegen.ui.FrameGenViewModel
import com.imran.framegen.ui.StudioTab
import com.imran.framegen.ui.screens.LabScreen
import com.imran.framegen.ui.screens.MonitorScreen
import com.imran.framegen.ui.screens.RecordScreen
import com.imran.framegen.ui.screens.StudioScreen
import com.imran.framegen.ui.theme.BgDark
import com.imran.framegen.ui.theme.BorderDark
import com.imran.framegen.ui.theme.CardDark
import com.imran.framegen.ui.theme.CyanAccent
import com.imran.framegen.ui.theme.FrameGenTheme
import com.imran.framegen.ui.theme.MintGlow
import com.imran.framegen.ui.theme.RoseAlert
import com.imran.framegen.ui.theme.TextPrimary
import com.imran.framegen.ui.theme.TextSecondary
import com.imran.framegen.util.DeviceMonitor
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val viewModel: FrameGenViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#090D16")),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.parseColor("#090D16"))
        )
        super.onCreate(savedInstanceState)
        DeviceMonitor.requestPeakRefreshRate(this)

        setContent {
            FrameGenTheme {
                FrameGenApp(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        DeviceMonitor.requestPeakRefreshRate(this)
        viewModel.refreshDeviceStats()
        viewModel.refreshSavedClips()
    }
}

@Composable
private fun FrameGenApp(viewModel: FrameGenViewModel) {
    val state by viewModel.state.collectAsState()
    val recState by ScreenRecorderService.state.collectAsState()
    val isHi = state.isHindi
    val context = LocalContext.current
    val activity = context as? Activity
    val snackbarHostState = remember { SnackbarHostState() }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onVideoPicked(uri, jumpToStudio = true)
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            val svcIntent = Intent(context, ScreenRecorderService::class.java).apply {
                action = ScreenRecorderService.ACTION_START
                putExtra(ScreenRecorderService.EXTRA_RESULT_CODE, res.resultCode)
                putExtra(ScreenRecorderService.EXTRA_RESULT_DATA, res.data)
                putExtra(ScreenRecorderService.EXTRA_FPS, state.recordFps)
                putExtra(ScreenRecorderService.EXTRA_SHORT_SIDE, state.recordShortSide)
                putExtra(ScreenRecorderService.EXTRA_WITH_AUDIO, state.recordAudio)
            }
            ContextCompat.startForegroundService(context, svcIntent)
            viewModel.showMessage(if (isHi) "रिकॉर्डिंग शुरू हो गई!" else "Recording started!")
        } else {
            viewModel.showMessage(if (isHi) "स्क्रीन कैप्चर अनुमति नहीं मिली।" else "Screen capture permission denied.", true)
        }
    }

    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(recState.lastError) {
        recState.lastError?.let { err ->
            viewModel.showMessage(err, true)
            ScreenRecorderService.clearError()
        }
    }

    LaunchedEffect(recState.lastSavedUri) {
        recState.lastSavedUri?.let { uri ->
            viewModel.refreshSavedClips()
            viewModel.onVideoPicked(uri, jumpToStudio = false)
            viewModel.showMessage(
                if (isHi) "रिकॉर्डिंग सेव हो गई! '2× FPS बनाएं' दबाएँ।" else "Recording saved! Tap 'Make 2× FPS'."
            )
            ScreenRecorderService.consumeSavedUri()
        }
    }

    fun requestStartRecording() {
        if (activity != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 201)
            }
            if (state.recordAudio &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.RECORD_AUDIO), 202)
                viewModel.showMessage(if (isHi) "माइक अनुमति दें और दोबारा Start दबाएँ।" else "Grant mic permission and tap Start again.")
                return
            }
        }
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        containerColor = BgDark,
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = if (state.isError) RoseAlert else MintGlow,
                    contentColor = BgDark,
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        topBar = {
            Surface(color = CardDark, shadowElevation = 4.dp) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = MintGlow, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("FrameGen Studio", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} • ${state.deviceStats.activeRefreshRateHz.roundToInt()}Hz Panel",
                                color = CyanAccent,
                                fontSize = 10.sp
                            )
                        }
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { viewModel.toggleLang() },
                            shape = RoundedCornerShape(16.dp),
                            color = BgDark,
                            border = BorderStroke(1.dp, MintGlow.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = if (isHi) "हिं | EN" else "EN | हिं",
                                color = MintGlow,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(BorderDark))
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = CardDark) {
                val items = listOf(
                    Triple(StudioTab.LAB, if (isHi) "120Hz लैब" else "120Hz Lab", Icons.Rounded.Speed),
                    Triple(StudioTab.STUDIO, if (isHi) "स्टूडियो" else "Studio", Icons.Rounded.AutoAwesome),
                    Triple(StudioTab.RECORD, if (isHi) "रिकॉर्ड" else "Record", Icons.Rounded.FiberManualRecord),
                    Triple(StudioTab.MONITOR, if (isHi) "मॉनिटर" else "Monitor", Icons.Rounded.Memory)
                )
                items.forEach { (tab, label, icon) ->
                    NavigationBarItem(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = label, modifier = Modifier.size(21.dp)) },
                        label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BgDark,
                            selectedTextColor = MintGlow,
                            indicatorColor = MintGlow,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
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
                label = "framegen_tab"
            ) { tab ->
                when (tab) {
                    StudioTab.LAB -> LabScreen(isHi = isHi, displayHz = state.deviceStats.activeRefreshRateHz)
                    StudioTab.STUDIO -> StudioScreen(
                        state = state,
                        isHi = isHi,
                        onPickVideo = {
                            pickVideoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        onSelectMode = { viewModel.setMode(it) },
                        onSelectResolution = { viewModel.setResolution(it) },
                        onSelectDuration = { viewModel.setDurationCap(it) },
                        onStart = { viewModel.startInterpolation() },
                        onCancel = { viewModel.cancelInterpolation() }
                    )
                    StudioTab.RECORD -> RecordScreen(
                        state = state,
                        recorderState = recState,
                        isHi = isHi,
                        onSetFps = { viewModel.setRecordFps(it) },
                        onSetShortSide = { viewModel.setRecordShortSide(it) },
                        onSetAudio = { viewModel.setRecordAudio(it) },
                        onStartRecord = { requestStartRecording() },
                        onStopRecord = {
                            context.startService(
                                Intent(context, ScreenRecorderService::class.java).apply {
                                    action = ScreenRecorderService.ACTION_STOP
                                }
                            )
                        },
                        onRefreshClips = { viewModel.refreshSavedClips() },
                        onInterpolateClip = { clip -> viewModel.onVideoPicked(clip.uri, jumpToStudio = true) },
                        onDeleteClip = { clip -> viewModel.deleteClip(clip) }
                    )
                    StudioTab.MONITOR -> MonitorScreen(
                        stats = state.deviceStats,
                        isHi = isHi,
                        onRefresh = { viewModel.refreshDeviceStats() }
                    )
                }
            }
        }
    }
}
