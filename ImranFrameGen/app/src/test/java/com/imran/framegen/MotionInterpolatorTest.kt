package com.imran.framegen

import com.imran.framegen.engine.InterpolationMode
import com.imran.framegen.engine.MotionInterpolator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionInterpolatorTest {

    @Test
    fun alignsDimensionsAndDoublesFps() {
        assertEquals(1280, MotionInterpolator.align16(1280))
        assertEquals(720, MotionInterpolator.align16(720))
        assertEquals(720, MotionInterpolator.align16(725))
        assertEquals(16, MotionInterpolator.align16(3))

        assertEquals(60, MotionInterpolator.computeTargetFps(30))
        assertEquals(120, MotionInterpolator.computeTargetFps(60))
        assertEquals(120, MotionInterpolator.computeTargetFps(90))
        assertEquals(60, MotionInterpolator.computeTargetFps(0))
    }

    @Test
    fun blendsLinearMidpointCorrectly() {
        val a = intArrayOf(0xFF000000.toInt(), 0xFF646464.toInt())
        val b = intArrayOf(0xFFFFFFFF.toInt(), 0xFFC8C8C8.toInt())
        val out = IntArray(2)
        MotionInterpolator.blendLinear(a, b, out, 0.5f)
        val r0 = (out[0] shr 16) and 0xFF
        val r1 = (out[1] shr 16) and 0xFF
        assertTrue(r0 in 126..129)
        assertTrue(r1 in 149..151)
    }

    @Test
    fun detectsMotionAndSynthesizesMidpointFrame() {
        val w = 64
        val h = 64
        val n = w * h
        val frameA = IntArray(n) { 0xFF101010.toInt() }
        val frameB = IntArray(n) { 0xFF101010.toInt() }

        // Draw a bright 16x16 square at x=16..31 in A, shifted +6 px right (x=22..37) in B
        for (y in 20 until 36) {
            for (x in 16 until 32) {
                frameA[y * w + x] = 0xFFFFFFFF.toInt()
            }
            for (x in 22 until 38) {
                frameB[y * w + x] = 0xFFFFFFFF.toInt()
            }
        }

        val lumaA = ByteArray(n)
        val lumaB = ByteArray(n)
        MotionInterpolator.extractLuma(frameA, lumaA)
        MotionInterpolator.extractLuma(frameB, lumaB)

        val out = IntArray(n)
        val field = MotionInterpolator.interpolateFrame(
            frameA = frameA,
            frameB = frameB,
            lumaA = lumaA,
            lumaB = lumaB,
            width = w,
            height = h,
            mode = InterpolationMode.MOTION_COMP,
            outPixels = out,
            t = 0.5f,
            blockSize = 16,
            searchRadius = 8
        )
        assertNotNull(field)

        // Check block (bx=1, by=1) covering the moving square detected rightward motion (~+6 px)
        val idx = 1 * field!!.cols + 1
        assertTrue("Expected positive dx around +6, got ${field.dx[idx]}", field.dx[idx] in 4..8)
        assertTrue("Expected dy near 0, got ${field.dy[idx]}", field.dy[idx] in -1..1)

        // Midpoint x center should be bright around x=27 (shifted +3 px from 24)
        val midR = (out[28 * w + 27] shr 16) and 0xFF
        assertTrue("Expected bright midpoint pixel, got $midR", midR > 200)
    }
}
