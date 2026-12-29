package com.imran.framegen.engine

import android.graphics.Bitmap
import android.net.Uri

enum class InterpolationMode(val labelHi: String, val labelEn: String, val descHi: String, val descEn: String) {
    BLEND(
        "फ़ास्ट ब्लेंड",
        "Fast Blend",
        "सबसे तेज़ 2× फ़्रेम (कम हीटिंग)",
        "Fastest 2× frames (lowest heat)"
    ),
    MOTION_COMP(
        "मोशन फ़्लो (AI-स्टाइल)",
        "Motion Flow",
        "ब्लॉक-मैचिंग ऑप्टिकल फ़्लो — स्मूथ मूवमेंट",
        "Block-matching optical flow — smooth motion"
    ),
    HYBRID_SHARP(
        "हाइब्रिड शार्प",
        "Hybrid Sharp",
        "गेम HUD व क्रॉसहेयर शार्प रखने के लिए बेस्ट",
        "Best for crisp game HUD & crosshairs"
    )
}

enum class OutputResolution(val maxLongSide: Int, val label: String) {
    P720(1280, "720p Fast"),
    P1080(1920, "1080p HD")
}

enum class ClipDurationCap(val maxSeconds: Int, val labelHi: String, val labelEn: String) {
    SEC_10(10, "10 सेकंड (तेज़ टेस्ट)", "10s (Quick Test)"),
    SEC_30(30, "30 सेकंड", "30s"),
    FULL(0, "पूरा वीडियो", "Full Video")
}

data class VideoMeta(
    val uri: Uri,
    val displayName: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val sourceFps: Int,
    val rotation: Int = 0,
    val sizeBytes: Long = 0L
) {
    val targetFps: Int get() = MotionInterpolator.computeTargetFps(sourceFps)
}

data class InterpolationProgress(
    val processedInputFrames: Int = 0,
    val estimatedTotalInputFrames: Int = 0,
    val generatedOutputFrames: Int = 0,
    val processingFps: Float = 0f,
    val etaSeconds: Int = 0,
    val phase: String = "",
    val previewOriginal: Bitmap? = null,
    val previewInterpolated: Bitmap? = null,
    val previewVectors: Bitmap? = null
) {
    val fraction: Float
        get() = if (estimatedTotalInputFrames > 0) {
            (processedInputFrames.toFloat() / estimatedTotalInputFrames.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

data class SavedClip(
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val sizeBytes: Long,
    val isInterpolated: Boolean,
    val dateAddedSec: Long
)

data class DeviceStats(
    val model: String = "",
    val hardware: String = "",
    val socModel: String = "",
    val androidVersion: String = "",
    val activeRefreshRateHz: Float = 60f,
    val supportedRefreshRates: List<Float> = emptyList(),
    val batteryTempC: Float = 0f,
    val batteryPercent: Int = 0,
    val usedRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val maxAvc1080pFps: Int = 0,
    val isCharging: Boolean = false
)
