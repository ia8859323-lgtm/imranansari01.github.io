package com.imran.framegen.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.framegen.engine.ClipDurationCap
import com.imran.framegen.engine.InterpolationMode
import com.imran.framegen.engine.OutputResolution
import com.imran.framegen.ui.FrameGenUiState
import com.imran.framegen.ui.theme.AmberWarn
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
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
    state: FrameGenUiState,
    isHi: Boolean,
    onPickVideo: () -> Unit,
    onSelectMode: (InterpolationMode) -> Unit,
    onSelectResolution: (OutputResolution) -> Unit,
    onSelectDuration: (ClipDurationCap) -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var previewTab by remember { mutableIntStateOf(1) } // 0=Orig, 1=Interpolated, 2=Vectors

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Intro / Pick Video Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isHi) "वीडियो / गेमप्ले 2× FPS जनरेटर" else "Video 2× FPS Frame Generator",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (isHi) {
                        "कोई भी 30 या 60 FPS गेमप्ले/स्क्रीन रिकॉर्डिंग चुनें — यह हर दो असली फ़्रेमों के बीच एक नया मोशन-कंपेंसेटेड फ़्रेम बनाकर 60 या 120 FPS MP4 गैलरी में सेव करेगा।"
                    } else {
                        "Pick any 30 or 60 FPS gameplay clip — synthesizes real motion-compensated frames between pairs and saves a smooth 60 or 120 FPS MP4."
                    },
                    color = TextSecondary,
                    fontSize = 11.sp
                )

                Button(
                    onClick = onPickVideo,
                    enabled = !state.isProcessing,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanAccent, contentColor = BgDark)
                ) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.selectedVideo == null) {
                            if (isHi) "गैलरी से वीडियो चुनें" else "Pick Gameplay Video"
                        } else {
                            if (isHi) "दूसरा वीडियो चुनें" else "Choose Another Video"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                state.selectedVideo?.let { meta ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = BgDark,
                        border = BorderStroke(1.dp, BorderDark)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(meta.displayName, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${meta.width}×${meta.height}  •  ${DeviceMonitor.formatDuration(meta.durationMs)}",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "${meta.sourceFps} → ${meta.targetFps} FPS",
                                    color = MintGlow,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }

        // Settings Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, BorderDark)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isHi) "इंटरपोलेशन मोड चुनें" else "Interpolation Mode",
                    color = MintGlow,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                InterpolationMode.entries.forEach { m ->
                    val selected = state.mode == m
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .clickable(enabled = !state.isProcessing) { onSelectMode(m) },
                        shape = RoundedCornerShape(11.dp),
                        color = if (selected) MintGlow.copy(alpha = 0.14f) else BgDark,
                        border = BorderStroke(1.dp, if (selected) MintGlow else BorderDark)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                            Text(
                                text = if (isHi) m.labelHi else m.labelEn,
                                color = if (selected) MintGlow else TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isHi) m.descHi else m.descEn,
                                color = TextSecondary,
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                Text(
                    text = if (isHi) "आउटपुट क्वालिटी" else "Output Resolution",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutputResolution.entries.forEach { res ->
                        val active = state.resolution == res
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !state.isProcessing) { onSelectResolution(res) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) CyanAccent else BgDark,
                            border = BorderStroke(1.dp, if (active) CyanAccent else BorderDark)
                        ) {
                            Text(
                                text = res.label,
                                color = if (active) BgDark else TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }

                Text(
                    text = if (isHi) "क्लिप लंबाई" else "Clip Length",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ClipDurationCap.entries.forEach { cap ->
                        val active = state.durationCap == cap
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !state.isProcessing) { onSelectDuration(cap) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MintGlow else BgDark,
                            border = BorderStroke(1.dp, if (active) MintGlow else BorderDark)
                        ) {
                            Text(
                                text = if (isHi) cap.labelHi else cap.labelEn,
                                color = if (active) BgDark else TextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // Action button
        if (!state.isProcessing) {
            val targetLabel = state.selectedVideo?.let { "${it.sourceFps} → ${it.targetFps} FPS" } ?: "2× FPS"
            Button(
                onClick = onStart,
                enabled = state.selectedVideo != null,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MintGlow,
                    contentColor = BgDark,
                    disabledContainerColor = SurfaceDark,
                    disabledContentColor = TextSecondary
                )
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isHi) "$targetLabel वीडियो जनरेट करें" else "Generate $targetLabel Video",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            }
        } else {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, RoseAlert)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = RoseAlert, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isHi) "प्रोसेसिंग रोकें" else "Cancel Processing", color = RoseAlert, fontWeight = FontWeight.Bold)
            }
        }

        // Live Progress + Preview Frame
        val prog = state.progress
        if (state.isProcessing || prog.generatedOutputFrames > 0) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CardDark),
                border = BorderStroke(1.dp, MintGlow.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "${(prog.fraction * 100).roundToInt()}%  •  ${prog.phase}",
                            color = MintGlow,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${String.format("%.1f", prog.processingFps)} fps • ETA ${prog.etaSeconds}s",
                            color = AmberWarn,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    LinearProgressIndicator(
                        progress = { prog.fraction },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                        color = MintGlow,
                        trackColor = SurfaceDark
                    )
                    Text(
                        text = if (isHi) {
                            "इनपुट फ़्रेम: ${prog.processedInputFrames}/${prog.estimatedTotalInputFrames}  |  नए आउटपुट फ़्रेम: ${prog.generatedOutputFrames}"
                        } else {
                            "Input: ${prog.processedInputFrames}/${prog.estimatedTotalInputFrames}  |  Output: ${prog.generatedOutputFrames} frames"
                        },
                        color = TextSecondary,
                        fontSize = 10.sp
                    )

                    if (prog.previewInterpolated != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                if (isHi) "असली" else "Original",
                                if (isHi) "नया फ़्रेम" else "Interpolated",
                                if (isHi) "वेक्टर" else "Vectors"
                            ).forEachIndexed { idx, label ->
                                val active = previewTab == idx
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { previewTab = idx },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) CyanAccent else BgDark
                                ) {
                                    Text(
                                        text = label,
                                        color = if (active) BgDark else TextSecondary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(vertical = 5.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                        val bmp = when (previewTab) {
                            0 -> prog.previewOriginal ?: prog.previewInterpolated
                            2 -> prog.previewVectors ?: prog.previewInterpolated
                            else -> prog.previewInterpolated
                        }
                        bmp?.let {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "Frame preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BgDark)
                            )
                        }
                    }
                }
            }
        }

        // Completed Output Card
        state.lastOutputUri?.let { outUri ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MintGlow.copy(alpha = 0.1f)),
                border = BorderStroke(1.dp, MintGlow)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isHi) "✓ स्मूथ वीडियो तैयार है!" else "✓ Smooth Video Ready!",
                        color = MintGlow,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { playVideo(context, outUri) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MintGlow, contentColor = BgDark)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isHi) "चलाकर देखें" else "Play", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { shareVideo(context, outUri) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CyanAccent)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isHi) "शेयर करें" else "Share", color = CyanAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

fun playVideo(context: android.content.Context, uri: Uri) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}

fun shareVideo(context: android.content.Context, uri: Uri) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share FrameGen Video"))
    }
}
