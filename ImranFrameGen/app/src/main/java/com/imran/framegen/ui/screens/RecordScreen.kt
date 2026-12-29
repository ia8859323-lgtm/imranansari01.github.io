package com.imran.framegen.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.framegen.engine.SavedClip
import com.imran.framegen.recorder.RecorderState
import com.imran.framegen.ui.FrameGenUiState
import com.imran.framegen.ui.theme.BgDark
import com.imran.framegen.ui.theme.BorderDark
import com.imran.framegen.ui.theme.CardDark
import com.imran.framegen.ui.theme.CyanAccent
import com.imran.framegen.ui.theme.MintGlow
import com.imran.framegen.ui.theme.RoseAlert
import com.imran.framegen.ui.theme.SurfaceDark
import com.imran.framegen.ui.theme.TextPrimary
import com.imran.framegen.ui.theme.TextSecondary
import com.imran.framegen.util.DeviceMonitor

@Composable
fun RecordScreen(
    state: FrameGenUiState,
    recorderState: RecorderState,
    isHi: Boolean,
    onSetFps: (Int) -> Unit,
    onSetShortSide: (Int) -> Unit,
    onSetAudio: (Boolean) -> Unit,
    onStartRecord: () -> Unit,
    onStopRecord: () -> Unit,
    onRefreshClips: () -> Unit,
    onInterpolateClip: (SavedClip) -> Unit,
    onDeleteClip: (SavedClip) -> Unit
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Recorder card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, if (recorderState.isRecording) RoseAlert else BorderDark)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isHi) "इन-ऐप गेमप्ले स्क्रीन रिकॉर्डर" else "Gameplay Screen Recorder",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    if (recorderState.isRecording) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RoseAlert.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, RoseAlert)
                        ) {
                            Text(
                                text = "● REC ${DeviceMonitor.formatDuration(recorderState.elapsedSeconds * 1000L)}",
                                color = RoseAlert,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Text(
                    text = if (isHi) {
                        "किसी भी ऑफ़लाइन या 30/60 FPS गेम को रिकॉर्ड करें — रिकॉर्ड होते ही वह नीचे दिखेगा, जहाँ से 1 टैप में 2× FPS बना सकते हैं।"
                    } else {
                        "Record any 30/60 FPS game — clips appear below for 1-tap 2× FPS frame generation."
                    },
                    color = TextSecondary,
                    fontSize = 11.sp
                )

                Text(if (isHi) "रिकॉर्डिंग FPS" else "Capture FPS", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 60).forEach { fps ->
                        val active = state.recordFps == fps
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !recorderState.isRecording) { onSetFps(fps) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MintGlow else BgDark,
                            border = BorderStroke(1.dp, if (active) MintGlow else BorderDark)
                        ) {
                            Text(
                                text = "$fps FPS → ${fps * 2} FPS",
                                color = if (active) BgDark else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }

                Text(if (isHi) "रेज़ोल्यूशन" else "Resolution", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(720 to "720p Fast", 1080 to "1080p HD").forEach { (shortSide, label) ->
                        val active = state.recordShortSide == shortSide
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !recorderState.isRecording) { onSetShortSide(shortSide) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) CyanAccent else BgDark,
                            border = BorderStroke(1.dp, if (active) CyanAccent else BorderDark)
                        ) {
                            Text(
                                text = label,
                                color = if (active) BgDark else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isHi) "माइक ऑडियो रिकॉर्ड करें" else "Record Mic Audio",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = state.recordAudio,
                        enabled = !recorderState.isRecording,
                        onCheckedChange = onSetAudio,
                        colors = SwitchDefaults.colors(checkedThumbColor = BgDark, checkedTrackColor = CyanAccent)
                    )
                }

                if (!recorderState.isRecording) {
                    Button(
                        onClick = onStartRecord,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RoseAlert, contentColor = Color.White)
                    ) {
                        Icon(Icons.Rounded.FiberManualRecord, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isHi) "रिकॉर्डिंग शुरू करें" else "Start Screen Recording", fontWeight = FontWeight.ExtraBold)
                    }
                } else {
                    Button(
                        onClick = onStopRecord,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark, contentColor = RoseAlert),
                        border = BorderStroke(1.dp, RoseAlert)
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isHi) "रिकॉर्डिंग रोकें और सेव करें" else "Stop & Save Recording", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        // Saved Clips List
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isHi) "सेव किए गए क्लिप (${state.savedClips.size})" else "Saved Clips (${state.savedClips.size})",
                color = TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onRefreshClips, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = CyanAccent, modifier = Modifier.size(18.dp))
            }
        }

        if (state.savedClips.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = CardDark),
                border = BorderStroke(1.dp, BorderDark)
            ) {
                Text(
                    text = if (isHi) {
                        "अभी कोई रिकॉर्डिंग नहीं है। ऊपर से स्क्रीन रिकॉर्ड करें या 'स्टूडियो' टैब से गैलरी वीडियो चुनें।"
                    } else {
                        "No clips yet. Record your screen above or pick a video in the Studio tab."
                    },
                    color = TextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            state.savedClips.forEach { clip ->
                ClipCard(
                    clip = clip,
                    isHi = isHi,
                    onPlay = { playVideo(context, clip.uri) },
                    onShare = { shareVideo(context, clip.uri) },
                    onInterpolate = { onInterpolateClip(clip) },
                    onDelete = { onDeleteClip(clip) }
                )
            }
        }
    }
}

@Composable
private fun ClipCard(
    clip: SavedClip,
    isHi: Boolean,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onInterpolate: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, if (clip.isInterpolated) MintGlow.copy(alpha = 0.45f) else BorderDark)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(clip.displayName, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(
                        text = "${clip.width}×${clip.height} • ${DeviceMonitor.formatDuration(clip.durationMs)} • ${DeviceMonitor.formatSize(clip.sizeBytes)}",
                        color = TextSecondary,
                        fontSize = 10.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background((if (clip.isInterpolated) MintGlow else CyanAccent).copy(alpha = 0.16f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (clip.fps > 0) "${clip.fps} FPS" else if (clip.isInterpolated) "2×" else "RAW",
                        color = if (clip.isInterpolated) MintGlow else CyanAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onPlay,
                    shape = RoundedCornerShape(8.dp),
                    color = SurfaceDark,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 7.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(if (isHi) "प्ले" else "Play", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (!clip.isInterpolated) {
                    Surface(
                        onClick = onInterpolate,
                        shape = RoundedCornerShape(8.dp),
                        color = MintGlow,
                        modifier = Modifier.weight(1.3f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 7.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = BgDark, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(if (isHi) "2× FPS बनाएं" else "Make 2× FPS", color = BgDark, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
                IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share", tint = CyanAccent, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = RoseAlert, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
