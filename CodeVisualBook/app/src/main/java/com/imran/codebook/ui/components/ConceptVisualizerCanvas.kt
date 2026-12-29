package com.imran.codebook.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.codebook.model.AnimKind
import com.imran.codebook.ui.theme.AmberWarn
import com.imran.codebook.ui.theme.BlueGlow
import com.imran.codebook.ui.theme.BorderGlow
import com.imran.codebook.ui.theme.CardSlate
import com.imran.codebook.ui.theme.CodeBg
import com.imran.codebook.ui.theme.CyanGlow
import com.imran.codebook.ui.theme.EmeraldOk
import com.imran.codebook.ui.theme.PanelDark
import com.imran.codebook.ui.theme.RoseErr
import com.imran.codebook.ui.theme.SpaceBg
import com.imran.codebook.ui.theme.TextHi
import com.imran.codebook.ui.theme.TextMid
import com.imran.codebook.ui.theme.VioletGlow
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive 60/120 FPS Animated Canvas Visualizer covering ALL 14 core programming concepts.
 * Includes Play/Pause, Step, Reset controls and live Hindi narration synchronized to the active step.
 */
@Composable
fun ConceptVisualizerCard(
    animKind: AnimKind,
    accent: Color,
    stepsHi: List<String>,
    pageKey: String
) {
    var playing by remember(pageKey) { mutableStateOf(true) }
    var activeStep by remember(pageKey) { mutableIntStateOf(0) }
    val stepCount = stepsHi.size.coerceAtLeast(1)

    LaunchedEffect(playing, pageKey, stepCount) {
        while (playing) {
            delay(2300L)
            activeStep = (activeStep + 1) % stepCount
        }
    }

    val inf = rememberInfiniteTransition(label = "concept_anim")
    val rawPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    val phase = if (playing) rawPhase else 0.5f

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = CardSlate,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(8.dp), color = accent.copy(alpha = 0.16f)) {
                    Text(
                        text = "● ${animKind.labelHi}",
                        color = accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "स्टेप ${activeStep + 1}/$stepCount",
                    color = TextMid,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Live 120Hz Animated Canvas Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CodeBg)
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawConceptBackgroundGrid(accent)
                    when (animKind) {
                        AnimKind.VARIABLE_BOX -> drawVariableBoxes(phase, activeStep, accent)
                        AnimKind.DATA_TYPES -> drawDataTypes(phase, activeStep, accent)
                        AnimKind.OPERATOR_PIPE -> drawOperatorPipe(phase, activeStep, accent)
                        AnimKind.IF_ELSE_GATE -> drawIfElseGate(phase, activeStep)
                        AnimKind.LOOP_WHEEL -> drawLoopWheel(phase, activeStep, accent)
                        AnimKind.COLLECTION_ARRAY -> drawArraySlots(phase, activeStep, accent)
                        AnimKind.DICT_MAP -> drawDictMap(phase, activeStep, accent)
                        AnimKind.FUNCTION_MACHINE -> drawFunctionMachine(phase, activeStep, accent)
                        AnimKind.CLASS_BLUEPRINT -> drawClassBlueprint(phase, activeStep, accent)
                        AnimKind.ASYNC_STREAM -> drawAsyncLanes(phase, activeStep, accent)
                        AnimKind.MEMORY_POINTER -> drawMemoryPointer(phase, activeStep, accent)
                        AnimKind.SQL_TABLE -> drawSqlTable(phase, activeStep, accent)
                        AnimKind.WEB_LAYOUT -> drawWebBoxModel(phase, activeStep, accent)
                        AnimKind.ERROR_SHIELD -> drawErrorShield(phase, activeStep)
                    }
                }
                // Overlay subtle step tag
                Text(
                    text = when (animKind) {
                        AnimKind.VARIABLE_BOX -> "name=\"Imran\"  age=24  score=98.5"
                        AnimKind.DATA_TYPES -> "str | int | float | bool"
                        AnimKind.OPERATOR_PIPE -> "Input A  →  [ OP ]  →  Result"
                        AnimKind.IF_ELSE_GATE -> if (activeStep % 2 == 0) "CONDITION == TRUE" else "CONDITION == FALSE"
                        AnimKind.LOOP_WHEEL -> "i = ${activeStep % 4}  →  repeating..."
                        AnimKind.COLLECTION_ARRAY -> "index: [0]  [1]  [2]  [3]"
                        AnimKind.DICT_MAP -> "key  ──▶  value (O(1) lookup)"
                        AnimKind.FUNCTION_MACHINE -> "input  ──▶  fn()  ──▶  return"
                        AnimKind.CLASS_BLUEPRINT -> "Class  ──▶  obj1, obj2"
                        AnimKind.ASYNC_STREAM -> "UI Thread  ||  Async Worker"
                        AnimKind.MEMORY_POINTER -> "ptr ──▶ 0x7FA4 [value]"
                        AnimKind.SQL_TABLE -> "SELECT  FROM  WHERE"
                        AnimKind.WEB_LAYOUT -> "Margin > Border > Padding > Content"
                        AnimKind.ERROR_SHIELD -> "try { }  →  [SHIELD]  →  catch"
                    },
                    color = TextHi.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
            }

            // Live Hindi Narration Box
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = PanelDark,
                border = BorderStroke(1.dp, BorderGlow)
            ) {
                Text(
                    text = "💡 ${stepsHi.getOrElse(activeStep) { "" }}",
                    color = TextHi,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }

            // Playback Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { activeStep = 0; playing = false },
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(PanelDark)
                ) {
                    Icon(Icons.Rounded.Replay, contentDescription = "Reset", tint = TextMid, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                IconButton(
                    onClick = { playing = !playing },
                    modifier = Modifier.size(42.dp).clip(CircleShape).background(accent)
                ) {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = SpaceBg,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                IconButton(
                    onClick = { playing = false; activeStep = (activeStep + 1) % stepCount },
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(PanelDark)
                ) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next Step", tint = CyanGlow, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

private fun DrawScope.drawConceptBackgroundGrid(accent: Color) {
    val step = 36f
    val gridColor = accent.copy(alpha = 0.06f)
    var x = 0f
    while (x < size.width) {
        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = 0f
    while (y < size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

private fun DrawScope.drawVariableBoxes(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    val colors = listOf(EmeraldOk, BlueGlow, AmberWarn)
    val boxW = w * 0.24f
    val boxH = h * 0.40f
    val gap = w * 0.06f
    val startX = (w - (boxW * 3 + gap * 2)) / 2f
    val y = h * 0.44f

    for (i in 0..2) {
        val bx = startX + i * (boxW + gap)
        val active = (step % 3) == i
        val col = colors[i]
        drawRoundRect(
            color = if (active) col.copy(alpha = 0.25f) else PanelDark,
            topLeft = Offset(bx, y),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(14f, 14f)
        )
        drawRoundRect(
            color = if (active) col else col.copy(alpha = 0.45f),
            topLeft = Offset(bx, y),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(14f, 14f),
            style = Stroke(width = if (active) 4.5f else 2f)
        )
        // Falling value orb into active box
        if (active) {
            val orbY = h * 0.20f + phase * (y + boxH * 0.5f - h * 0.20f)
            drawCircle(col.copy(alpha = 0.35f), radius = 18f, center = Offset(bx + boxW / 2f, orbY))
            drawCircle(col, radius = 9f, center = Offset(bx + boxW / 2f, orbY))
        } else {
            drawCircle(col.copy(alpha = 0.65f), radius = 8f, center = Offset(bx + boxW / 2f, y + boxH / 2f))
        }
    }
    // Glowing top bus line
    drawLine(accent.copy(alpha = 0.45f), Offset(startX, h * 0.20f), Offset(w - startX, h * 0.20f), strokeWidth = 3f)
}

private fun DrawScope.drawDataTypes(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    val colors = listOf(EmeraldOk, BlueGlow, CyanGlow, VioletGlow)
    val slotW = w * 0.19f
    val gap = w * 0.04f
    val startX = (w - (slotW * 4 + gap * 3)) / 2f
    val slotY = h * 0.52f
    val slotH = h * 0.32f
    val activeIdx = step % 4

    for (i in 0..3) {
        val sx = startX + i * (slotW + gap)
        val c = colors[i]
        drawRoundRect(
            color = c.copy(alpha = if (i == activeIdx) 0.28f else 0.08f),
            topLeft = Offset(sx, slotY),
            size = Size(slotW, slotH),
            cornerRadius = CornerRadius(12f, 12f)
        )
        drawRoundRect(
            color = c,
            topLeft = Offset(sx, slotY),
            size = Size(slotW, slotH),
            cornerRadius = CornerRadius(12f, 12f),
            style = Stroke(width = if (i == activeIdx) 4f else 2f)
        )
        val blockCx = sx + slotW / 2f
        val blockY = if (i == activeIdx) {
            h * 0.22f + sin(phase * PI.toFloat()) * (slotY + slotH * 0.5f - h * 0.22f)
        } else {
            slotY + slotH * 0.5f
        }
        drawCircle(c, radius = if (i == activeIdx) 13f else 9f, center = Offset(blockCx, blockY))
    }
    drawLine(accent.copy(alpha = 0.25f), Offset(0f, slotY), Offset(w, slotY), strokeWidth = 2f)
}

private fun DrawScope.drawOperatorPipe(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    val cy = h * 0.56f
    val midX = w * 0.5f

    // Pipes
    drawLine(BlueGlow.copy(alpha = 0.5f), Offset(w * 0.08f, cy - 22f), Offset(midX - 38f, cy), strokeWidth = 6f)
    drawLine(AmberWarn.copy(alpha = 0.5f), Offset(w * 0.08f, cy + 22f), Offset(midX - 38f, cy), strokeWidth = 6f)
    drawLine(EmeraldOk.copy(alpha = 0.7f), Offset(midX + 38f, cy), Offset(w * 0.92f, cy), strokeWidth = 8f)

    // Moving inputs
    val t = phase.coerceIn(0f, 1f)
    if (t < 0.55f) {
        val f = t / 0.55f
        val x = w * 0.12f + f * (midX - 42f - w * 0.12f)
        drawCircle(BlueGlow, 11f, Offset(x, cy - 22f * (1f - f)))
        drawCircle(AmberWarn, 11f, Offset(x, cy + 22f * (1f - f)))
    } else {
        val f = (t - 0.55f) / 0.45f
        val x = midX + 42f + f * (w * 0.88f - (midX + 42f))
        drawCircle(EmeraldOk.copy(alpha = 0.35f), 20f, Offset(x, cy))
        drawCircle(EmeraldOk, 12f, Offset(x, cy))
    }

    // Center operator core
    val pulse = 1f + sin(phase * 2 * PI.toFloat()) * 0.08f
    drawRoundRect(
        color = CardSlate,
        topLeft = Offset(midX - 36f * pulse, cy - 30f * pulse),
        size = Size(72f * pulse, 60f * pulse),
        cornerRadius = CornerRadius(14f, 14f)
    )
    drawRoundRect(
        color = if (step % 2 == 0) accent else CyanGlow,
        topLeft = Offset(midX - 36f * pulse, cy - 30f * pulse),
        size = Size(72f * pulse, 60f * pulse),
        cornerRadius = CornerRadius(14f, 14f),
        style = Stroke(width = 4f)
    )
}

private fun DrawScope.drawIfElseGate(phase: Float, step: Int) {
    val w = size.width
    val h = size.height
    val isTrue = step % 2 == 0
    val gx = w * 0.42f
    val gy = h * 0.56f

    // Input line
    drawLine(CyanGlow.copy(alpha = 0.6f), Offset(w * 0.08f, gy), Offset(gx - 34f, gy), strokeWidth = 5f)
    // True branch (top emerald)
    drawLine(EmeraldOk.copy(alpha = if (isTrue) 1f else 0.25f), Offset(gx + 34f, gy), Offset(w * 0.88f, h * 0.34f), strokeWidth = if (isTrue) 7f else 3f)
    // False branch (bottom rose)
    drawLine(RoseErr.copy(alpha = if (!isTrue) 1f else 0.25f), Offset(gx + 34f, gy), Offset(w * 0.88f, h * 0.78f), strokeWidth = if (!isTrue) 7f else 3f)

    // Decision diamond
    val diamond = Path().apply {
        moveTo(gx, gy - 34f)
        lineTo(gx + 34f, gy)
        lineTo(gx, gy + 34f)
        lineTo(gx - 34f, gy)
        close()
    }
    drawPath(diamond, color = CardSlate)
    drawPath(diamond, color = if (isTrue) EmeraldOk else RoseErr, style = Stroke(width = 4f))

    // Travelling packet
    val px: Float
    val py: Float
    val pCol: Color
    if (phase < 0.42f) {
        val f = phase / 0.42f
        px = w * 0.10f + f * (gx - 34f - w * 0.10f)
        py = gy
        pCol = CyanGlow
    } else {
        val f = (phase - 0.42f) / 0.58f
        val endY = if (isTrue) h * 0.34f else h * 0.78f
        px = gx + 34f + f * (w * 0.86f - (gx + 34f))
        py = gy + f * (endY - gy)
        pCol = if (isTrue) EmeraldOk else RoseErr
    }
    drawCircle(pCol.copy(alpha = 0.32f), 19f, Offset(px, py))
    drawCircle(pCol, 10f, Offset(px, py))
}

private fun DrawScope.drawLoopWheel(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    val cx = w * 0.38f
    val cy = h * 0.56f
    val r = h * 0.30f

    drawCircle(accent.copy(alpha = 0.25f), radius = r, center = Offset(cx, cy), style = Stroke(width = 8f))
    val angle = (phase * 360f) % 360f
    drawArc(
        color = accent,
        startAngle = -90f,
        sweepAngle = angle,
        useCenter = false,
        topLeft = Offset(cx - r, cy - r),
        size = Size(r * 2f, r * 2f),
        style = Stroke(width = 8f)
    )
    val rad = Math.toRadians((angle - 90f).toDouble())
    drawCircle(EmeraldOk, 10f, Offset((cx + cos(rad) * r).toFloat(), (cy + sin(rad) * r).toFloat()))

    // Iteration bars accumulating on right
    val filled = (step % 4) + 1
    for (i in 0..3) {
        val bx = w * 0.65f
        val by = h * 0.26f + i * 28f
        val active = i < filled
        drawRoundRect(
            color = if (active) EmeraldOk.copy(alpha = 0.85f) else PanelDark,
            topLeft = Offset(bx, by),
            size = Size(w * 0.25f * (if (active) 1f else 0.7f), 16f),
            cornerRadius = CornerRadius(6f, 6f)
        )
    }
}

private fun DrawScope.drawArraySlots(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    val count = 5
    val slotW = w * 0.145f
    val gap = w * 0.025f
    val startX = (w - (slotW * count + gap * (count - 1))) / 2f
    val y = h * 0.44f
    val slotH = h * 0.34f
    val focusIdx = ((phase * count).toInt() + step) % count

    for (i in 0 until count) {
        val sx = startX + i * (slotW + gap)
        val isFocus = i == focusIdx
        drawRoundRect(
            color = if (isFocus) accent.copy(alpha = 0.28f) else PanelDark,
            topLeft = Offset(sx, y),
            size = Size(slotW, slotH),
            cornerRadius = CornerRadius(10f, 10f)
        )
        drawRoundRect(
            color = if (isFocus) accent else BorderGlow,
            topLeft = Offset(sx, y),
            size = Size(slotW, slotH),
            cornerRadius = CornerRadius(10f, 10f),
            style = Stroke(width = if (isFocus) 4f else 2f)
        )
        if (isFocus) {
            // Pointer triangle above focused slot
            val px = sx + slotW / 2f
            val ptr = Path().apply {
                moveTo(px, y - 8f)
                lineTo(px - 9f, y - 22f)
                lineTo(px + 9f, y - 22f)
                close()
            }
            drawPath(ptr, AmberWarn)
        }
        drawCircle(
            color = if (isFocus) EmeraldOk else TextMid.copy(alpha = 0.55f),
            radius = if (isFocus) 11f else 7f,
            center = Offset(sx + slotW / 2f, y + slotH / 2f)
        )
    }
}

private fun DrawScope.drawDictMap(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    val rows = 3
    val activeRow = step % rows
    for (i in 0 until rows) {
        val ry = h * 0.28f + i * (h * 0.22f)
        val active = i == activeRow
        // Key box
        drawRoundRect(
            color = if (active) accent.copy(alpha = 0.30f) else PanelDark,
            topLeft = Offset(w * 0.12f, ry),
            size = Size(w * 0.26f, h * 0.14f),
            cornerRadius = CornerRadius(8f, 8f)
        )
        // Arrow beam
        val midY = ry + h * 0.07f
        drawLine(
            color = if (active) EmeraldOk else BorderGlow,
            start = Offset(w * 0.40f, midY),
            end = Offset(w * 0.60f, midY),
            strokeWidth = if (active) 5f else 2f
        )
        if (active) {
            val bx = w * 0.40f + phase * (w * 0.20f)
            drawCircle(EmeraldOk, 7f, Offset(bx, midY))
        }
        // Value box
        drawRoundRect(
            color = if (active) EmeraldOk.copy(alpha = 0.28f) else PanelDark,
            topLeft = Offset(w * 0.62f, ry),
            size = Size(w * 0.26f, h * 0.14f),
            cornerRadius = CornerRadius(8f, 8f)
        )
    }
}

private fun DrawScope.drawFunctionMachine(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    val cy = h * 0.56f
    val mw = w * 0.34f
    val mh = h * 0.44f
    val mx = (w - mw) / 2f
    val my = cy - mh / 2f

    // Input & Output conveyor lines
    drawLine(BlueGlow.copy(alpha = 0.6f), Offset(w * 0.06f, cy), Offset(mx, cy), strokeWidth = 6f)
    drawLine(EmeraldOk.copy(alpha = 0.6f), Offset(mx + mw, cy), Offset(w * 0.94f, cy), strokeWidth = 6f)

    // Machine body
    drawRoundRect(CardSlate, Offset(mx, my), Size(mw, mh), CornerRadius(18f, 18f))
    drawRoundRect(accent, Offset(mx, my), Size(mw, mh), CornerRadius(18f, 18f), style = Stroke(4f))

    // Spinning gear ring inside machine
    val rot = phase * 360f
    drawArc(
        color = if (step % 2 == 0) VioletGlow else CyanGlow,
        startAngle = rot,
        sweepAngle = 220f,
        useCenter = false,
        topLeft = Offset(w / 2f - 26f, cy - 26f),
        size = Size(52f, 52f),
        style = Stroke(6f)
    )

    // Moving data cube
    if (phase < 0.5f) {
        val x = w * 0.08f + (phase / 0.5f) * (mx - w * 0.08f)
        drawCircle(BlueGlow, 11f, Offset(x, cy))
    } else {
        val x = mx + mw + ((phase - 0.5f) / 0.5f) * (w * 0.92f - (mx + mw))
        drawCircle(EmeraldOk.copy(alpha = 0.35f), 20f, Offset(x, cy))
        drawCircle(EmeraldOk, 11f, Offset(x, cy))
    }
}

private fun DrawScope.drawClassBlueprint(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    // Top Blueprint template
    val bw = w * 0.36f
    val bx = (w - bw) / 2f
    drawRoundRect(accent.copy(alpha = 0.18f), Offset(bx, h * 0.18f), Size(bw, h * 0.24f), CornerRadius(12f, 12f))
    drawRoundRect(accent, Offset(bx, h * 0.18f), Size(bw, h * 0.24f), CornerRadius(12f, 12f), style = Stroke(3f))

    // Spawning 3 object instances
    val ow = w * 0.22f
    val gap = w * 0.06f
    val sx = (w - (ow * 3 + gap * 2)) / 2f
    val oy = h * 0.62f
    val cols = listOf(EmeraldOk, VioletGlow, AmberWarn)
    for (i in 0..2) {
        val ox = sx + i * (ow + gap)
        val active = (step % 3) == i
        drawLine(
            color = cols[i].copy(alpha = if (active) 0.9f else 0.35f),
            start = Offset(w / 2f, h * 0.42f),
            end = Offset(ox + ow / 2f, oy),
            strokeWidth = if (active) 4f else 2f
        )
        if (active) {
            val px = w / 2f + phase * (ox + ow / 2f - w / 2f)
            val py = h * 0.42f + phase * (oy - h * 0.42f)
            drawCircle(cols[i], 7f, Offset(px, py))
        }
        drawRoundRect(cols[i].copy(alpha = if (active) 0.28f else 0.10f), Offset(ox, oy), Size(ow, h * 0.24f), CornerRadius(10f, 10f))
        drawRoundRect(cols[i], Offset(ox, oy), Size(ow, h * 0.24f), CornerRadius(10f, 10f), style = Stroke(if (active) 3.5f else 1.8f))
    }
}

private fun DrawScope.drawAsyncLanes(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    val y1 = h * 0.40f
    val y2 = h * 0.70f

    drawLine(CyanGlow.copy(alpha = 0.4f), Offset(w * 0.08f, y1), Offset(w * 0.92f, y1), strokeWidth = 8f)
    drawLine(accent.copy(alpha = 0.4f), Offset(w * 0.08f, y2), Offset(w * 0.92f, y2), strokeWidth = 8f)

    // Smooth UI lane packets
    for (i in 0..2) {
        val f = (phase + i * 0.33f) % 1f
        drawCircle(CyanGlow, 10f, Offset(w * 0.08f + f * w * 0.84f, y1))
    }
    // Background async packet returning result
    val bf = phase
    val bx = w * 0.08f + bf * w * 0.84f
    drawCircle(EmeraldOk.copy(alpha = 0.35f), 19f, Offset(bx, y2))
    drawCircle(EmeraldOk, 11f, Offset(bx, y2))
    if (bf > 0.75f || step % 2 == 1) {
        drawLine(AmberWarn, Offset(w * 0.82f, y2 - 12f), Offset(w * 0.82f, y1 + 12f), strokeWidth = 4f)
    }
}

private fun DrawScope.drawMemoryPointer(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    val y = h * 0.40f
    val boxH = h * 0.36f
    // Pointer box on left
    drawRoundRect(VioletGlow.copy(alpha = 0.22f), Offset(w * 0.12f, y), Size(w * 0.24f, boxH), CornerRadius(12f, 12f))
    drawRoundRect(VioletGlow, Offset(w * 0.12f, y), Size(w * 0.24f, boxH), CornerRadius(12f, 12f), style = Stroke(3.5f))
    // Arrow beam
    val ay = y + boxH / 2f
    drawLine(accent, Offset(w * 0.36f, ay), Offset(w * 0.63f, ay), strokeWidth = 5f)
    val bx = w * 0.36f + phase * (w * 0.27f)
    drawCircle(AmberWarn, 8f, Offset(bx, ay))
    // Target RAM box on right
    val active = step % 2 == 1
    drawRoundRect((if (active) EmeraldOk else CyanGlow).copy(alpha = 0.24f), Offset(w * 0.64f, y), Size(w * 0.24f, boxH), CornerRadius(12f, 12f))
    drawRoundRect(if (active) EmeraldOk else CyanGlow, Offset(w * 0.64f, y), Size(w * 0.24f, boxH), CornerRadius(12f, 12f), style = Stroke(3.5f))
}

private fun DrawScope.drawSqlTable(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    val tx = w * 0.10f
    val tw = w * 0.80f
    val rowH = h * 0.145f
    val startY = h * 0.24f
    for (r in 0..3) {
        val ry = startY + r * (rowH + 6f)
        val isMatch = r == 0 || (r % 2 == (step % 2))
        val col = when {
            r == 0 -> accent.copy(alpha = 0.32f)
            isMatch -> EmeraldOk.copy(alpha = 0.18f + 0.12f * sin(phase * PI.toFloat()))
            else -> PanelDark
        }
        drawRoundRect(col, Offset(tx, ry), Size(tw, rowH), CornerRadius(8f, 8f))
        if (isMatch && r > 0) {
            drawRoundRect(EmeraldOk, Offset(tx, ry), Size(tw, rowH), CornerRadius(8f, 8f), style = Stroke(2.2f))
        }
        // Columns inside row
        for (c in 1..2) {
            drawLine(BorderGlow, Offset(tx + tw * c / 3f, ry + 4f), Offset(tx + tw * c / 3f, ry + rowH - 4f), strokeWidth = 1.5f)
        }
    }
}

private fun DrawScope.drawWebBoxModel(phase: Float, step: Int, accent: Color) {
    val w = size.width
    val h = size.height
    val pulse = sin(phase * PI.toFloat()) * 6f
    // Margin (amber)
    drawRoundRect(AmberWarn.copy(alpha = 0.14f), Offset(w * 0.12f - pulse, h * 0.22f - pulse * 0.5f), Size(w * 0.76f + pulse * 2, h * 0.66f + pulse), CornerRadius(14f, 14f))
    drawRoundRect(AmberWarn, Offset(w * 0.12f - pulse, h * 0.22f - pulse * 0.5f), Size(w * 0.76f + pulse * 2, h * 0.66f + pulse), CornerRadius(14f, 14f), style = Stroke(2.5f))
    // Border / Padding (accent)
    drawRoundRect(accent.copy(alpha = 0.22f), Offset(w * 0.20f, h * 0.30f), Size(w * 0.60f, h * 0.50f), CornerRadius(12f, 12f))
    drawRoundRect(accent, Offset(w * 0.20f, h * 0.30f), Size(w * 0.60f, h * 0.50f), CornerRadius(12f, 12f), style = Stroke(3.5f))
    // Content (emerald)
    val innerShift = if (step % 2 == 0) 0f else 18f
    drawRoundRect(EmeraldOk.copy(alpha = 0.38f), Offset(w * 0.30f + innerShift * 0.3f, h * 0.40f), Size(w * 0.40f - innerShift * 0.6f, h * 0.30f), CornerRadius(10f, 10f))
}

private fun DrawScope.drawErrorShield(phase: Float, step: Int) {
    val w = size.width
    val h = size.height
    val cy = h * 0.56f
    val shieldX = w * 0.62f

    // Incoming red error bolt
    val bx = w * 0.12f + (phase.coerceAtMost(0.85f) / 0.85f) * (shieldX - 24f - w * 0.12f)
    drawLine(RoseErr.copy(alpha = 0.45f), Offset(w * 0.10f, cy), Offset(bx, cy), strokeWidth = 5f)
    drawCircle(RoseErr, 11f, Offset(bx, cy))

    // Glowing catch shield
    val shieldPulse = 1f + sin(phase * 2 * PI.toFloat()) * 0.08f
    val sPath = Path().apply {
        moveTo(shieldX, cy - 38f * shieldPulse)
        lineTo(shieldX + 34f * shieldPulse, cy - 22f * shieldPulse)
        lineTo(shieldX + 26f * shieldPulse, cy + 20f * shieldPulse)
        lineTo(shieldX, cy + 40f * shieldPulse)
        lineTo(shieldX - 26f * shieldPulse, cy + 20f * shieldPulse)
        lineTo(shieldX - 34f * shieldPulse, cy - 22f * shieldPulse)
        close()
    }
    drawPath(sPath, color = EmeraldOk.copy(alpha = 0.25f))
    drawPath(sPath, color = if (step % 2 == 0) EmeraldOk else CyanGlow, style = Stroke(4.5f))

    // Safe handled pulse out
    drawCircle(EmeraldOk.copy(alpha = 0.7f), radius = 10f, center = Offset(w * 0.84f, cy))
}
