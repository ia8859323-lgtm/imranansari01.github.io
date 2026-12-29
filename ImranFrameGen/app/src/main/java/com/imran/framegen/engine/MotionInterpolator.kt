package com.imran.framegen.engine

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin real motion-compensated frame interpolation engine (zero native deps, JVM-testable).
 * Supports:
 * - BLEND: fast linear blend between frame A and B
 * - MOTION_COMP: bidirectional block-matching optical flow (SAD) with occlusion-aware fallback
 * - HYBRID_SHARP: motion-compensated synthesis + light edge-preserving sharpen for HUD clarity
 */
object MotionInterpolator {

    data class MotionField(
        val cols: Int,
        val rows: Int,
        val blockSize: Int,
        val dx: IntArray,
        val dy: IntArray
    )

    fun align16(value: Int): Int {
        val aligned = (value / 16) * 16
        return aligned.coerceAtLeast(16)
    }

    fun computeTargetFps(sourceFps: Int): Int {
        return when {
            sourceFps <= 0 -> 60
            sourceFps <= 60 -> (sourceFps * 2).coerceAtMost(120)
            sourceFps < 120 -> 120
            else -> 120
        }
    }

    fun extractLuma(argb: IntArray, outLuma: ByteArray) {
        val n = argb.size
        var i = 0
        while (i < n) {
            val c = argb[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            outLuma[i] = ((r * 77 + g * 150 + b * 29) shr 8).toByte()
            i++
        }
    }

    /**
     * Computes forward motion vectors (from lumaA -> lumaB) per macroblock using fast
     * diamond/coarse-grid Sum-of-Absolute-Differences (SAD).
     */
    fun estimateMotionVectors(
        lumaA: ByteArray,
        lumaB: ByteArray,
        width: Int,
        height: Int,
        blockSize: Int = 16,
        searchRadius: Int = 8
    ): MotionField {
        val cols = (width + blockSize - 1) / blockSize
        val rows = (height + blockSize - 1) / blockSize
        val dxArr = IntArray(cols * rows)
        val dyArr = IntArray(cols * rows)

        val coarseStep = 2
        val maxX = width - 1
        val maxY = height - 1

        for (by in 0 until rows) {
            val y0 = by * blockSize
            val yEnd = (y0 + blockSize).coerceAtMost(height)
            for (bx in 0 until cols) {
                val x0 = bx * blockSize
                val xEnd = (x0 + blockSize).coerceAtMost(width)

                // Zero-motion baseline cost with a tiny bias to keep static HUD rock-steady
                val zeroCost = computeBlockSad(lumaA, lumaB, width, x0, y0, xEnd, yEnd, 0, 0, maxX, maxY, step = 2)
                var bestCost = zeroCost - 32
                var bestDx = 0
                var bestDy = 0

                if (zeroCost > 40) {
                    // Stage 1: coarse search
                    var oy = -searchRadius
                    while (oy <= searchRadius) {
                        var ox = -searchRadius
                        while (ox <= searchRadius) {
                            if (ox != 0 || oy != 0) {
                                val cost = computeBlockSad(lumaA, lumaB, width, x0, y0, xEnd, yEnd, ox, oy, maxX, maxY, step = 2)
                                if (cost < bestCost) {
                                    bestCost = cost
                                    bestDx = ox
                                    bestDy = oy
                                }
                            }
                            ox += coarseStep
                        }
                        oy += coarseStep
                    }

                    // Stage 2: fine ±1 pixel refinement around best candidate
                    val refX = bestDx
                    val refY = bestDy
                    for (oyf in (refY - 1)..(refY + 1)) {
                        if (oyf < -searchRadius || oyf > searchRadius) continue
                        for (oxf in (refX - 1)..(refX + 1)) {
                            if (oxf < -searchRadius || oxf > searchRadius) continue
                            if (oxf == refX && oyf == refY) continue
                            val cost = computeBlockSad(lumaA, lumaB, width, x0, y0, xEnd, yEnd, oxf, oyf, maxX, maxY, step = 2)
                            if (cost < bestCost) {
                                bestCost = cost
                                bestDx = oxf
                                bestDy = oyf
                            }
                        }
                    }
                }

                val idx = by * cols + bx
                dxArr[idx] = bestDx
                dyArr[idx] = bestDy
            }
        }

        return MotionField(cols, rows, blockSize, dxArr, dyArr)
    }

    private fun computeBlockSad(
        lumaA: ByteArray,
        lumaB: ByteArray,
        width: Int,
        x0: Int,
        y0: Int,
        xEnd: Int,
        yEnd: Int,
        dx: Int,
        dy: Int,
        maxX: Int,
        maxY: Int,
        step: Int
    ): Int {
        var sum = 0
        var y = y0
        while (y < yEnd) {
            val ny = (y + dy).coerceIn(0, maxY)
            val rowA = y * width
            val rowB = ny * width
            var x = x0
            while (x < xEnd) {
                val nx = (x + dx).coerceIn(0, maxX)
                val va = lumaA[rowA + x].toInt() and 0xFF
                val vb = lumaB[rowB + nx].toInt() and 0xFF
                sum += abs(va - vb)
                x += step
            }
            y += step
        }
        return sum
    }

    /**
     * Synthesizes an intermediate ARGB frame at time t in (0, 1) (default 0.5 for 2x FPS).
     * Returns the computed MotionField when MOTION_COMP or HYBRID_SHARP is used.
     */
    fun interpolateFrame(
        frameA: IntArray,
        frameB: IntArray,
        lumaA: ByteArray,
        lumaB: ByteArray,
        width: Int,
        height: Int,
        mode: InterpolationMode,
        outPixels: IntArray,
        t: Float = 0.5f,
        blockSize: Int = 16,
        searchRadius: Int = 8
    ): MotionField? {
        if (mode == InterpolationMode.BLEND) {
            blendLinear(frameA, frameB, outPixels, t)
            return null
        }

        val field = estimateMotionVectors(lumaA, lumaB, width, height, blockSize, searchRadius)
        val cols = field.cols
        val maxX = width - 1
        val maxY = height - 1
        val invT = 1f - t

        for (y in 0 until height) {
            val by = y / blockSize
            val rowOffset = y * width
            for (x in 0 until width) {
                val bx = x / blockSize
                val bIdx = by * cols + bx
                val mvx = field.dx[bIdx]
                val mvy = field.dy[bIdx]

                val cA: Int
                val cB: Int
                if (mvx == 0 && mvy == 0) {
                    cA = frameA[rowOffset + x]
                    cB = frameB[rowOffset + x]
                } else {
                    val ax = (x - (mvx * t).roundToInt()).coerceIn(0, maxX)
                    val ay = (y - (mvy * t).roundToInt()).coerceIn(0, maxY)
                    val bxCoord = (x + (mvx * invT).roundToInt()).coerceIn(0, maxX)
                    val byCoord = (y + (mvy * invT).roundToInt()).coerceIn(0, maxY)
                    cA = frameA[ay * width + ax]
                    cB = frameB[byCoord * width + bxCoord]
                }

                val rA = (cA shr 16) and 0xFF
                val gA = (cA shr 8) and 0xFF
                val bA = cA and 0xFF

                val rB = (cB shr 16) and 0xFF
                val gB = (cB shr 8) and 0xFF
                val bB = cB and 0xFF

                val diff = abs(rA - rB) + abs(gA - gB) + abs(bA - bB)
                val outR: Int
                val outG: Int
                val outB: Int
                if (diff > 180) {
                    // Occlusion fallback: blend unwarped co-located pixels to prevent tearing artifacts
                    val uA = frameA[rowOffset + x]
                    val uB = frameB[rowOffset + x]
                    outR = (((uA shr 16) and 0xFF) * invT + ((uB shr 16) and 0xFF) * t).toInt()
                    outG = (((uA shr 8) and 0xFF) * invT + ((uB shr 8) and 0xFF) * t).toInt()
                    outB = ((uA and 0xFF) * invT + (uB and 0xFF) * t).toInt()
                } else {
                    outR = (rA * invT + rB * t).toInt()
                    outG = (gA * invT + gB * t).toInt()
                    outB = (bA * invT + bB * t).toInt()
                }

                outPixels[rowOffset + x] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }

        if (mode == InterpolationMode.HYBRID_SHARP) {
            applyMildSharpen(outPixels, width, height)
        }

        return field
    }

    fun blendLinear(frameA: IntArray, frameB: IntArray, outPixels: IntArray, t: Float = 0.5f) {
        val wB = (t * 256f).roundToInt().coerceIn(0, 256)
        val wA = 256 - wB
        val n = frameA.size
        var i = 0
        while (i < n) {
            val a = frameA[i]
            val b = frameB[i]
            val r = (((a shr 16) and 0xFF) * wA + ((b shr 16) and 0xFF) * wB) shr 8
            val g = (((a shr 8) and 0xFF) * wA + ((b shr 8) and 0xFF) * wB) shr 8
            val bl = ((a and 0xFF) * wA + (b and 0xFF) * wB) shr 8
            outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
            i++
        }
    }

    private fun applyMildSharpen(pixels: IntArray, width: Int, height: Int) {
        if (width < 3 || height < 3) return
        val copy = pixels.copyOf()
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val idx = row + x
                val c = copy[idx]
                val l = copy[idx - 1]
                val r = copy[idx + 1]
                val u = copy[idx - width]
                val d = copy[idx + width]

                val rc = (c shr 16) and 0xFF
                val gc = (c shr 8) and 0xFF
                val bc = c and 0xFF

                val rAvg = (((l shr 16) and 0xFF) + ((r shr 16) and 0xFF) + ((u shr 16) and 0xFF) + ((d shr 16) and 0xFF)) shr 2
                val gAvg = (((l shr 8) and 0xFF) + ((r shr 8) and 0xFF) + ((u shr 8) and 0xFF) + ((d shr 8) and 0xFF)) shr 2
                val bAvg = ((l and 0xFF) + (r and 0xFF) + (u and 0xFF) + (d and 0xFF)) shr 2

                val outR = (rc + ((rc - rAvg) shr 2)).coerceIn(0, 255)
                val outG = (gc + ((gc - gAvg) shr 2)).coerceIn(0, 255)
                val outB = (bc + ((bc - bAvg) shr 2)).coerceIn(0, 255)
                pixels[idx] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
    }

    /**
     * Renders cyan motion vector arrows onto a copy of the frame for visual inspection.
     */
    fun renderMotionVectorPreview(
        baseArgb: IntArray,
        width: Int,
        height: Int,
        field: MotionField
    ): IntArray {
        val out = baseArgb.copyOf()
        val bs = field.blockSize
        val half = bs / 2
        val arrowColor = 0xFF00E5A0.toInt()
        val dotColor = 0xFF38BDF8.toInt()

        for (by in 0 until field.rows) {
            val cy = (by * bs + half).coerceAtMost(height - 1)
            for (bx in 0 until field.cols) {
                val cx = (bx * bs + half).coerceAtMost(width - 1)
                val idx = by * field.cols + bx
                val vx = field.dx[idx]
                val vy = field.dy[idx]
                val mag = sqrt((vx * vx + vy * vy).toDouble())
                if (mag < 1.0) continue

                val tx = (cx + vx * 2).coerceIn(0, width - 1)
                val ty = (cy + vy * 2).coerceIn(0, height - 1)
                drawLine(out, width, height, cx, cy, tx, ty, arrowColor)
                // Head dot
                out[ty * width + tx] = dotColor
            }
        }
        return out
    }

    private fun drawLine(
        pixels: IntArray,
        width: Int,
        height: Int,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        color: Int
    ) {
        val dx = abs(x1 - x0)
        val dy = abs(y1 - y0)
        val steps = maxOf(dx, dy).coerceAtLeast(1)
        for (i in 0..steps) {
            val x = (x0 + (x1 - x0) * i / steps).coerceIn(0, width - 1)
            val y = (y0 + (y1 - y0) * i / steps).coerceIn(0, height - 1)
            pixels[y * width + x] = color
        }
    }
}
