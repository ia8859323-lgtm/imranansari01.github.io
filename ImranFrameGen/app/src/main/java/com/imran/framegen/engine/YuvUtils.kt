package com.imran.framegen.engine

import android.media.Image

/**
 * Stride-safe YUV_420_888 <-> ARGB converters compatible with Qualcomm Snapdragon (NV12/I420)
 * MediaCodec hardware decoders and encoders.
 */
object YuvUtils {

    fun imageYuvToArgbScaled(
        image: Image,
        dstWidth: Int,
        dstHeight: Int,
        rotationDeg: Int,
        outArgb: IntArray
    ) {
        val srcW = image.width
        val srcH = image.height
        val planes = image.planes
        val yBuf = planes[0].buffer
        val uBuf = planes[1].buffer
        val vBuf = planes[2].buffer
        val yRowStride = planes[0].rowStride
        val yPixStride = planes[0].pixelStride
        val uRowStride = planes[1].rowStride
        val uPixStride = planes[1].pixelStride
        val vRowStride = planes[2].rowStride
        val vPixStride = planes[2].pixelStride

        val yCap = yBuf.capacity()
        val uCap = uBuf.capacity()
        val vCap = vBuf.capacity()

        val normRot = ((rotationDeg % 360) + 360) % 360
        for (dy in 0 until dstHeight) {
            val fy = dy.toFloat() / dstHeight.toFloat()
            for (dx in 0 until dstWidth) {
                val fx = dx.toFloat() / dstWidth.toFloat()
                val (sx, sy) = when (normRot) {
                    90 -> ((fy * srcW).toInt() to ((1f - fx) * srcH).toInt())
                    180 -> (((1f - fx) * srcW).toInt() to ((1f - fy) * srcH).toInt())
                    270 -> (((1f - fy) * srcW).toInt() to (fx * srcH).toInt())
                    else -> ((fx * srcW).toInt() to (fy * srcH).toInt())
                }
                val cx = sx.coerceIn(0, srcW - 1)
                val cy = sy.coerceIn(0, srcH - 1)

                val yIdx = (cy * yRowStride + cx * yPixStride).coerceIn(0, yCap - 1)
                val uvX = cx shr 1
                val uvY = cy shr 1
                val uIdx = (uvY * uRowStride + uvX * uPixStride).coerceIn(0, uCap - 1)
                val vIdx = (uvY * vRowStride + uvX * vPixStride).coerceIn(0, vCap - 1)

                val y = (yBuf.get(yIdx).toInt() and 0xFF) - 16
                val u = (uBuf.get(uIdx).toInt() and 0xFF) - 128
                val v = (vBuf.get(vIdx).toInt() and 0xFF) - 128

                val yVal = if (y < 0) 0 else y
                val r = (1192 * yVal + 1634 * v) shr 10
                val g = (1192 * yVal - 833 * v - 400 * u) shr 10
                val b = (1192 * yVal + 2066 * u) shr 10

                outArgb[dy * dstWidth + dx] =
                    (0xFF shl 24) or
                        (r.coerceIn(0, 255) shl 16) or
                        (g.coerceIn(0, 255) shl 8) or
                        b.coerceIn(0, 255)
            }
        }
    }

    fun writeArgbToImageYuv(argb: IntArray, width: Int, height: Int, image: Image) {
        val planes = image.planes
        val yBuf = planes[0].buffer
        val uBuf = planes[1].buffer
        val vBuf = planes[2].buffer

        val yRowStride = planes[0].rowStride
        val yPixStride = planes[0].pixelStride
        val uRowStride = planes[1].rowStride
        val uPixStride = planes[1].pixelStride
        val vRowStride = planes[2].rowStride
        val vPixStride = planes[2].pixelStride

        val yCap = yBuf.capacity()
        val uCap = uBuf.capacity()
        val vCap = vBuf.capacity()

        for (y in 0 until height) {
            val rowOffset = y * width
            val yPlaneRow = y * yRowStride
            val uvRow = y shr 1
            val uPlaneRow = uvRow * uRowStride
            val vPlaneRow = uvRow * vRowStride

            for (x in 0 until width) {
                val c = argb[rowOffset + x]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF

                val yVal = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).coerceIn(16, 235)
                val yIdx = yPlaneRow + x * yPixStride
                if (yIdx < yCap) {
                    yBuf.put(yIdx, yVal.toByte())
                }

                if ((y and 1) == 0 && (x and 1) == 0) {
                    val uvCol = x shr 1
                    val uVal = (((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128).coerceIn(16, 240)
                    val vVal = (((112 * r - 94 * g - 18 * b + 128) shr 8) + 128).coerceIn(16, 240)
                    val uIdx = uPlaneRow + uvCol * uPixStride
                    val vIdx = vPlaneRow + uvCol * vPixStride
                    if (uIdx < uCap) uBuf.put(uIdx, uVal.toByte())
                    if (vIdx < vCap) vBuf.put(vIdx, vVal.toByte())
                }
            }
        }
    }
}
