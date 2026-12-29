package com.imran.framegen.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Hardware-accelerated MediaCodec video pipeline that decodes source frames, synthesizes real
 * intermediate frames with [MotionInterpolator] (30→60 or 60→120 FPS), encodes H.264 MP4 with
 * audio passthrough, and saves straight into Movies/ImranFrameGen/.
 */
class VideoInterpolationEngine(private val context: Context) {

    fun inspectVideo(uri: Uri): VideoMeta? {
        val mmr = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        return try {
            mmr.setDataSource(context, uri)
            val width = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rotation = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val frameCount = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0

            var sourceFps = 0
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        sourceFps = runCatching { fmt.getInteger(MediaFormat.KEY_FRAME_RATE) }
                            .getOrElse { fmt.getFloat(MediaFormat.KEY_FRAME_RATE).roundToInt() }
                    }
                    break
                }
            }
            if (sourceFps <= 0 && frameCount > 0 && durationMs > 0) {
                sourceFps = (frameCount * 1000.0 / durationMs).roundToInt()
            }
            if (sourceFps <= 0) sourceFps = 30

            var displayName = "gameplay.mp4"
            var sizeBytes = 0L
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) displayName = cursor.getString(nameIdx)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                    }
                }

            val effW = if (rotation == 90 || rotation == 270) height else width
            val effH = if (rotation == 90 || rotation == 270) width else height
            VideoMeta(
                uri = uri,
                displayName = displayName,
                width = effW.coerceAtLeast(16),
                height = effH.coerceAtLeast(16),
                durationMs = durationMs,
                sourceFps = sourceFps.coerceIn(10, 120),
                rotation = rotation,
                sizeBytes = sizeBytes
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { mmr.release() }
            runCatching { extractor.release() }
        }
    }

    suspend fun interpolateVideo(
        meta: VideoMeta,
        mode: InterpolationMode,
        resolution: OutputResolution,
        durationCap: ClipDurationCap,
        onProgress: (InterpolationProgress) -> Unit
    ): Result<Uri> = withContext(Dispatchers.Default) {
        val tempFile = File(context.cacheDir, "framegen_${System.currentTimeMillis()}.mp4")
        var extractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            val targetFps = meta.targetFps
            val (outW, outH) = computeOutputSize(meta.width, meta.height, resolution.maxLongSide)
            val maxUs = if (durationCap.maxSeconds > 0) durationCap.maxSeconds * 1_000_000L else Long.MAX_VALUE
            val estDurationSec = if (durationCap.maxSeconds > 0) {
                minOf(meta.durationMs / 1000f, durationCap.maxSeconds.toFloat())
            } else {
                meta.durationMs / 1000f
            }.coerceAtLeast(1f)
            val estTotalInputFrames = (estDurationSec * meta.sourceFps).roundToInt().coerceAtLeast(2)

            extractor = MediaExtractor().apply { setDataSource(context, meta.uri, null) }
            var videoTrackIdx = -1
            var audioTrackIdx = -1
            var videoFormat: MediaFormat? = null
            var audioFormat: MediaFormat? = null

            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoTrackIdx == -1) {
                    videoTrackIdx = i
                    videoFormat = fmt
                } else if (mime.startsWith("audio/") && audioTrackIdx == -1) {
                    audioTrackIdx = i
                    audioFormat = fmt
                }
            }
            if (videoTrackIdx == -1 || videoFormat == null) error("No video track found")
            val videoMime = videoFormat.getString(MediaFormat.KEY_MIME) ?: error("Missing video MIME")
            extractor.selectTrack(videoTrackIdx)

            // Configure decoder for flexible YUV420 Image output
            videoFormat.setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
            )
            decoder = MediaCodec.createDecoderByType(videoMime).apply {
                configure(videoFormat, null, null, 0)
                start()
            }

            // Configure H.264 encoder for target 2x FPS
            val bitrate = (outW * outH * targetFps * 0.11).roundToInt().coerceIn(3_500_000, 32_000_000)
            val encFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                start()
            }

            muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val enc = encoder ?: error("Encoder not initialized")
            val mx = muxer ?: error("Muxer not initialized")
            var muxVideoTrack = -1
            var muxAudioTrack = -1
            val encInfo = MediaCodec.BufferInfo()
            val decInfo = MediaCodec.BufferInfo()

            fun drainEncoder(endOfStream: Boolean) {
                while (true) {
                    val idx = enc.dequeueOutputBuffer(encInfo, if (endOfStream) 10_000L else 0L)
                    when {
                        idx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) return
                        }
                        idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxerStarted) {
                                muxVideoTrack = mx.addTrack(enc.outputFormat)
                                if (audioFormat != null) {
                                    muxAudioTrack = runCatching { mx.addTrack(audioFormat) }.getOrDefault(-1)
                                }
                                mx.start()
                                muxerStarted = true
                            }
                        }
                        idx >= 0 -> {
                            val outBuf = enc.getOutputBuffer(idx)
                            if (outBuf != null && encInfo.size > 0 && (encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted) {
                                outBuf.position(encInfo.offset)
                                outBuf.limit(encInfo.offset + encInfo.size)
                                mx.writeSampleData(muxVideoTrack, outBuf, encInfo)
                            }
                            enc.releaseOutputBuffer(idx, false)
                            if ((encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                        }
                    }
                }
            }

            fun feedEncoderFrame(argb: IntArray, ptsUs: Long) {
                while (true) {
                    val inIdx = enc.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val img = enc.getInputImage(inIdx)
                        if (img != null) {
                            YuvUtils.writeArgbToImageYuv(argb, outW, outH, img)
                            enc.queueInputBuffer(inIdx, 0, outW * outH * 3 / 2, ptsUs, 0)
                        } else {
                            val buf = enc.getInputBuffer(inIdx)
                            buf?.clear()
                            enc.queueInputBuffer(inIdx, 0, 0, ptsUs, 0)
                        }
                        break
                    } else {
                        drainEncoder(false)
                    }
                }
                drainEncoder(false)
            }

            val pixels = outW * outH
            var prevArgb = IntArray(pixels)
            var currArgb = IntArray(pixels)
            val interpArgb = IntArray(pixels)
            var prevLuma = ByteArray(pixels)
            var currLuma = ByteArray(pixels)
            var hasPrev = false
            var prevPtsUs = 0L

            var inputDone = false
            var outputDone = false
            var inputFrameCount = 0
            var outputFrameCount = 0
            val startWallMs = System.currentTimeMillis()
            var lastPreviewMs = 0L
            val frameStepUs = (1_000_000L / targetFps).coerceAtLeast(1L)

            while (!outputDone && isActive) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val buf = decoder.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(buf, 0)
                        val sampleTime = extractor.sampleTime
                        if (sampleSize < 0 || (sampleTime > maxUs && inputFrameCount > 1)) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, sampleSize, sampleTime.coerceAtLeast(0L), 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = decoder.dequeueOutputBuffer(decInfo, 10_000L)
                if (outIdx >= 0) {
                    val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    val img = if (!isEos && decInfo.size > 0) decoder.getOutputImage(outIdx) else null
                    if (img != null) {
                        YuvUtils.imageYuvToArgbScaled(img, outW, outH, meta.rotation, currArgb)
                        img.close()
                        val ptsUs = outputFrameCount * frameStepUs
                        inputFrameCount++

                        if (!hasPrev) {
                            MotionInterpolator.extractLuma(currArgb, currLuma)
                            feedEncoderFrame(currArgb, ptsUs)
                            outputFrameCount++
                            prevPtsUs = decInfo.presentationTimeUs
                            hasPrev = true
                        } else {
                            MotionInterpolator.extractLuma(currArgb, currLuma)
                            // Synthesize real intermediate frame at t = 0.5
                            val field = MotionInterpolator.interpolateFrame(
                                frameA = prevArgb,
                                frameB = currArgb,
                                lumaA = prevLuma,
                                lumaB = currLuma,
                                width = outW,
                                height = outH,
                                mode = mode,
                                outPixels = interpArgb,
                                t = 0.5f,
                                blockSize = 16,
                                searchRadius = 8
                            )
                            val midPts = outputFrameCount * frameStepUs
                            feedEncoderFrame(interpArgb, midPts)
                            outputFrameCount++

                            val endPts = outputFrameCount * frameStepUs
                            feedEncoderFrame(currArgb, endPts)
                            outputFrameCount++
                            prevPtsUs = decInfo.presentationTimeUs

                            val now = System.currentTimeMillis()
                            if (now - lastPreviewMs > 650L || inputFrameCount == 2) {
                                lastPreviewMs = now
                                val elapsedSec = ((now - startWallMs) / 1000f).coerceAtLeast(0.1f)
                                val pFps = inputFrameCount / elapsedSec
                                val remain = ((estTotalInputFrames - inputFrameCount).coerceAtLeast(0) / pFps.coerceAtLeast(0.1f)).roundToInt()

                                val previewOrig = createThumb(currArgb, outW, outH, 320)
                                val previewInterp = createThumb(interpArgb, outW, outH, 320)
                                val previewVec = if (field != null) {
                                    val vecPixels = MotionInterpolator.renderMotionVectorPreview(prevArgb, outW, outH, field)
                                    createThumb(vecPixels, outW, outH, 320)
                                } else null

                                onProgress(
                                    InterpolationProgress(
                                        processedInputFrames = inputFrameCount,
                                        estimatedTotalInputFrames = max(estTotalInputFrames, inputFrameCount),
                                        generatedOutputFrames = outputFrameCount,
                                        processingFps = pFps,
                                        etaSeconds = remain,
                                        phase = "${meta.sourceFps} → $targetFps FPS",
                                        previewOriginal = previewOrig,
                                        previewInterpolated = previewInterp,
                                        previewVectors = previewVec
                                    )
                                )
                            }
                        }

                        // Swap buffers (zero allocation!)
                        val tmpA = prevArgb
                        prevArgb = currArgb
                        currArgb = tmpA
                        val tmpL = prevLuma
                        prevLuma = currLuma
                        currLuma = tmpL
                    }
                    decoder.releaseOutputBuffer(outIdx, false)
                    if (isEos) outputDone = true
                }
            }

            if (!isActive) {
                error("CANCELLED")
            }

            // Signal EOS to encoder and flush
            val eosIn = encoder.dequeueInputBuffer(10_000L)
            if (eosIn >= 0) {
                encoder.queueInputBuffer(eosIn, 0, 0, outputFrameCount * frameStepUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            drainEncoder(true)

            // Copy original audio track (capped to output duration)
            if (muxerStarted && audioTrackIdx != -1 && muxAudioTrack != -1) {
                val audioExtractor = MediaExtractor()
                try {
                    audioExtractor.setDataSource(context, meta.uri, null)
                    audioExtractor.selectTrack(audioTrackIdx)
                    val audioBuf = ByteBuffer.allocate(256 * 1024)
                    val info = MediaCodec.BufferInfo()
                    val audioLimitUs = max(prevPtsUs, outputFrameCount * frameStepUs)
                    while (true) {
                        val size = audioExtractor.readSampleData(audioBuf, 0)
                        if (size < 0) break
                        val t = audioExtractor.sampleTime
                        if (t > audioLimitUs) break
                        info.offset = 0
                        info.size = size
                        info.presentationTimeUs = t.coerceAtLeast(0L)
                        info.flags = if ((audioExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else 0
                        runCatching { muxer.writeSampleData(muxAudioTrack, audioBuf, info) }
                        audioExtractor.advance()
                    }
                } finally {
                    runCatching { audioExtractor.release() }
                }
            }

            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            decoder = null
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            encoder = null
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }
            muxer = null
            runCatching { extractor.release() }
            extractor = null

            val cleanBase = meta.displayName.substringBeforeLast(".").replace(Regex("[^A-Za-z0-9_-]"), "_").take(28)
            val fileName = "${cleanBase}_${targetFps}fps_FG.mp4"
            val savedUri = saveTempToGallery(tempFile, fileName)
            Result.success(savedUri)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor?.release() }
            runCatching { if (tempFile.exists()) tempFile.delete() }
        }
    }

    private fun computeOutputSize(srcW: Int, srcH: Int, maxLongSide: Int): Pair<Int, Int> {
        val longSide = max(srcW, srcH).coerceAtLeast(16)
        val scale = if (longSide > maxLongSide) maxLongSide.toFloat() / longSide.toFloat() else 1f
        val w = MotionInterpolator.align16((srcW * scale).roundToInt())
        val h = MotionInterpolator.align16((srcH * scale).roundToInt())
        return w to h
    }

    private fun createThumb(argb: IntArray, w: Int, h: Int, maxW: Int): Bitmap {
        val bmp = Bitmap.createBitmap(argb, w, h, Bitmap.Config.ARGB_8888)
        if (w <= maxW) return bmp
        val th = (h * (maxW.toFloat() / w)).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bmp, maxW, th, true)
        bmp.recycle()
        return scaled
    }

    private fun saveTempToGallery(tempFile: File, displayName: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ImranFrameGen")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create MediaStore entry")
        resolver.openOutputStream(uri)?.use { out ->
            tempFile.inputStream().use { input -> input.copyTo(out) }
        } ?: error("Could not write output MP4")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }
}
