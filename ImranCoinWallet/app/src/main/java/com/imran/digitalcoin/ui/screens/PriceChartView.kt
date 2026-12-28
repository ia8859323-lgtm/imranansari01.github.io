package com.imran.digitalcoin.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imran.digitalcoin.data.FormatUtils
import com.imran.digitalcoin.data.PricePoint
import com.imran.digitalcoin.ui.theme.Amber400
import com.imran.digitalcoin.ui.theme.Amber500
import com.imran.digitalcoin.ui.theme.Emerald400
import com.imran.digitalcoin.ui.theme.Rose400
import com.imran.digitalcoin.ui.theme.Slate400
import com.imran.digitalcoin.ui.theme.Slate700
import com.imran.digitalcoin.ui.theme.Slate900
import kotlin.math.roundToInt

@Composable
fun PriceChartView(
    points: List<PricePoint>,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) return
    var selectedIdx by remember(points) { mutableStateOf<Int?>(null) }

    val minVal = points.minOf { it.price }
    val maxVal = points.maxOf { it.price }
    val span = (maxVal - minVal).takeIf { it > 0.001 } ?: 1.0
    val change = FormatUtils.percentChange(points)
    val accent = if (change >= 0) Emerald400 else Rose400

    val activePoint = selectedIdx?.let { points.getOrNull(it) } ?: points.last()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Slate900)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(activePoint.label, color = Slate400, fontSize = 11.sp)
                Text(
                    FormatUtils.formatInr(activePoint.price),
                    color = Amber400,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.16f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                val sign = if (change >= 0) "+" else ""
                Text(
                    text = "$sign${String.format("%.2f", change)}%",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val stepX = size.width.toFloat() / (points.size - 1)
                        val idx = (offset.x / stepX).roundToInt().coerceIn(0, points.lastIndex)
                        selectedIdx = idx
                    }
                }
                .pointerInput(points) {
                    detectHorizontalDragGestures(
                        onDragEnd = { },
                        onHorizontalDrag = { changeEvent, _ ->
                            val stepX = size.width.toFloat() / (points.size - 1)
                            val idx = (changeEvent.position.x / stepX).roundToInt()
                                .coerceIn(0, points.lastIndex)
                            selectedIdx = idx
                        }
                    )
                }
        ) {
            val w = size.width
            val h = size.height
            val padTop = 18f
            val padBottom = 18f
            val usableH = h - padTop - padBottom

            // Horizontal guide lines
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
            repeat(3) { i ->
                val y = padTop + (usableH * i / 2f)
                drawLine(
                    color = Slate700.copy(alpha = 0.7f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.5f,
                    pathEffect = dash
                )
            }

            val coords = points.mapIndexed { idx, p ->
                val x = if (points.size == 1) 0f else w * idx / (points.size - 1).toFloat()
                val normalized = ((p.price - minVal) / span).toFloat()
                val y = padTop + usableH * (1f - normalized)
                Offset(x, y)
            }

            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 0 until coords.lastIndex) {
                    val p0 = coords[i]
                    val p1 = coords[i + 1]
                    val cx = (p0.x + p1.x) / 2f
                    cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, h)
                lineTo(coords.first().x, h)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(Amber500.copy(alpha = 0.32f), Color.Transparent),
                    startY = padTop,
                    endY = h
                )
            )

            drawPath(
                path = linePath,
                color = Amber400,
                style = Stroke(width = 5f, cap = StrokeCap.Round)
            )

            val focusIdx = selectedIdx ?: coords.lastIndex
            val focus = coords[focusIdx]
            drawLine(
                color = Amber400.copy(alpha = 0.45f),
                start = Offset(focus.x, padTop),
                end = Offset(focus.x, h - padBottom),
                strokeWidth = 2f,
                pathEffect = dash
            )
            drawCircle(color = Amber400.copy(alpha = 0.25f), radius = 16f, center = focus)
            drawCircle(color = Amber400, radius = 8f, center = focus)
            drawCircle(color = Slate900, radius = 4f, center = focus)
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEachIndexed { idx, point ->
                val isSelected = (selectedIdx ?: points.lastIndex) == idx
                Text(
                    text = point.label,
                    color = if (isSelected) Amber400 else Slate400,
                    fontSize = 10.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                )
            }
        }
    }
}
