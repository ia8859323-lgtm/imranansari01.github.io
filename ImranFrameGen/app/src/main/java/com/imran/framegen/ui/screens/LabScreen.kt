package com.imran.framegen.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun LabScreen(
    isHi: Boolean,
    displayHz: Float
) {
    var speed by remember { mutableFloatStateOf(1.0f) }
    var showVectors by remember { mutableStateOf(true) }
    var paused by remember { mutableStateOf(false) }

    var phase by remember { mutableFloatStateOf(0f) }
    var measuredFps by remember { mutableFloatStateOf(displayHz) }
    var lastFrameNanos by remember { mutableLongStateOf(0L) }
    val frameTimesMs = remember { mutableStateListOf<Float>() }

    // Separate quantized sample timers to authentically show 30 vs 60 vs native 120 FPS motion
    var phase30 by remember { mutableFloatStateOf(0f) }
    var phase60 by remember { mutableFloatStateOf(0f) }
    var acc30 by remember { mutableFloatStateOf(0f) }
    var acc60 by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(paused, speed) {
        lastFrameNanos = 0L
        while (!paused) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val dtSec = ((frameNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.08f)
                    val dtMs = dtSec * 1000f
                    measuredFps = measuredFps * 0.85f + (1f / dtSec) * 0.15f
                    frameTimesMs.add(dtMs)
                    if (frameTimesMs.size > 60) frameTimesMs.removeAt(0)

                    phase = (phase + dtSec * 0.65f * speed) % 1000f
                    acc30 += dtSec
                    acc60 += dtSec
                    if (acc30 >= 1f / 30f) {
                        phase30 = phase
                        acc30 %= (1f / 30f)
                    }
                    if (acc60 >= 1f / 60f) {
                        phase60 = phase
                        acc60 %= (1f / 60f)
                    }
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Header stats card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, MintGlow.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHi) "120Hz लाइव फ़्रेम इंटरपोलेशन लैब" else "120Hz Live FrameGen Lab",
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (isHi) {
                            "एक ही स्क्रीन पर 30 बनाम 60 बनाम 120 FPS का असली फ़र्क देखें"
                        } else {
                            "Compare true 30 vs 60 vs 120 FPS smoothness side-by-side"
                        },
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MintGlow.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MintGlow.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${measuredFps.roundToInt()} FPS",
                            color = MintGlow,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "Panel ${displayHz.roundToInt()}Hz",
                            color = CyanAccent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 3 Live Comparison Lanes: 30 FPS vs 60 FPS vs 120 FPS Interpolated
        MotionLaneCard(
            title = if (isHi) "30 FPS (ऑफ़लाइन गेम बेस)" else "30 FPS (Offline Base)",
            badge = "30 FPS",
            accent = RoseAlert,
            phase = phase30,
            isInterpolated = false,
            showVectors = false
        )
        MotionLaneCard(
            title = if (isHi) "60 FPS (स्टैंडर्ड स्मूथ)" else "60 FPS (Standard Smooth)",
            badge = "60 FPS",
            accent = AmberWarn,
            phase = phase60,
            isInterpolated = false,
            showVectors = false
        )
        MotionLaneCard(
            title = if (isHi) "120 FPS (मोशन फ़्लो इंटरपोलेटेड)" else "120 FPS (Interpolated Display)",
            badge = "${measuredFps.roundToInt()} FPS",
            accent = MintGlow,
            phase = phase,
            isInterpolated = true,
            showVectors = showVectors
        )

        // Frame Time Graph
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, BorderDark)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isHi) "लाइव फ़्रेम-टाइम ग्राफ़ (ms)" else "Live Frame-Time Graph (ms)",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val lastMs = frameTimesMs.lastOrNull() ?: 8.3f
                    Text(
                        text = String.format("%.1f ms  •  120Hz = 8.3ms", lastMs),
                        color = CyanAccent,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(BgDark)
                ) {
                    // 8.3ms reference line (120Hz)
                    val maxMs = 34f
                    val y120 = size.height * (1f - (8.33f / maxMs))
                    val y60 = size.height * (1f - (16.66f / maxMs))
                    drawLine(MintGlow.copy(alpha = 0.28f), Offset(0f, y120), Offset(size.width, y120), 1.5f)
                    drawLine(AmberWarn.copy(alpha = 0.25f), Offset(0f, y60), Offset(size.width, y60), 1.5f)

                    if (frameTimesMs.size >= 2) {
                        val path = Path()
                        frameTimesMs.forEachIndexed { i, ms ->
                            val x = (i.toFloat() / 59f) * size.width
                            val y = size.height * (1f - (ms / maxMs).coerceIn(0f, 1f))
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, CyanAccent, style = Stroke(width = 3f))
                    }
                }
            }
        }

        // Controls Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, BorderDark)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isHi) "मूवमेंट स्पीड: ${String.format("%.1fx", speed)}" else "Pan Speed: ${String.format("%.1fx", speed)}",
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        onClick = { paused = !paused },
                        shape = RoundedCornerShape(8.dp),
                        color = SurfaceDark,
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = if (paused) (if (isHi) "चलाएँ" else "Play") else (if (isHi) "रोकें" else "Pause"),
                            color = CyanAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
                Slider(
                    value = speed,
                    onValueChange = { speed = it },
                    valueRange = 0.4f..2.6f,
                    colors = SliderDefaults.colors(
                        thumbColor = MintGlow,
                        activeTrackColor = MintGlow,
                        inactiveTrackColor = SurfaceDark
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHi) "मोशन वेक्टर प्रीव्यू" else "Show Motion Vectors",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isHi) "इंटरपोलेटेड फ़्रेम की दिशा तीर दिखाएँ" else "Overlay motion-flow direction arrows",
                            color = TextSecondary,
                            fontSize = 10.sp
                        )
                    }
                    Switch(
                        checked = showVectors,
                        onCheckedChange = { showVectors = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BgDark,
                            checkedTrackColor = MintGlow
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun MotionLaneCard(
    title: String,
    badge: String,
    accent: Color,
    phase: Float,
    isInterpolated: Boolean,
    showVectors: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CardDark)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(badge, color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(BgDark)
        ) {
            // Subtle scrolling grid lines to reveal panning judder vs smoothness
            val gridStep = 44f
            val scrollOffset = ((phase * 320f) % gridStep)
            var gx = -scrollOffset
            while (gx < size.width + gridStep) {
                drawLine(BorderDark.copy(alpha = 0.55f), Offset(gx, 0f), Offset(gx, size.height), 1f)
                gx += gridStep
            }

            // Moving BGMI-style high-contrast target block (ping-pong)
            val norm = 0.5f + 0.42f * sin(phase * 2.0 * PI).toFloat()
            val dir = if (kotlin.math.cos(phase * 2.0 * PI) >= 0) 1f else -1f
            val boxW = 46f
            val boxH = 42f
            val cx = norm * (size.width - boxW) + boxW / 2f
            val cy = size.height / 2f

            if (isInterpolated) {
                // Soft ghost trail representing previous + synthesized intermediate frame
                drawRoundRect(
                    color = CyanAccent.copy(alpha = 0.2f),
                    topLeft = Offset(cx - boxW / 2f - dir * 16f, cy - boxH / 2f),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(10f, 10f)
                )
            }

            drawRoundRect(
                color = accent,
                topLeft = Offset(cx - boxW / 2f, cy - boxH / 2f),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(10f, 10f)
            )
            // Target crosshair dot inside moving block
            drawCircle(BgDark, radius = 8f, center = Offset(cx, cy))
            drawCircle(Color.White, radius = 3f, center = Offset(cx, cy))

            if (showVectors && abs(dir) > 0f) {
                val arrowStart = Offset(cx, cy)
                val arrowEnd = Offset(cx + dir * 42f, cy)
                drawLine(CyanAccent, arrowStart, arrowEnd, strokeWidth = 3f)
                drawCircle(CyanAccent, radius = 4f, center = arrowEnd)
            }
        }
    }
}
