package com.imran.framegen.util

import android.app.Activity
import android.app.ActivityManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.BatteryManager
import android.os.Build
import android.provider.MediaStore
import android.view.Display
import android.view.WindowManager
import com.imran.framegen.engine.DeviceStats
import com.imran.framegen.engine.SavedClip
import kotlin.math.roundToInt

object DeviceMonitor {

    fun collectDeviceStats(context: Context): DeviceStats {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && context is Activity) {
            context.display
        } else {
            @Suppress("DEPRECATION")
            wm.defaultDisplay
        }
        val activeHz = display?.refreshRate ?: 60f
        val modes = display?.supportedModes?.map { it.refreshRate }
            ?.distinctBy { it.roundToInt() }
            ?.sortedDescending()
            ?: listOf(activeHz)

        val battIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempTenths = battIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val level = battIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = battIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val availMb = memInfo.availMem / (1024L * 1024L)

        val maxAvc1080 = queryMaxAvc1080pFps()
        val soc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it != Build.UNKNOWN && it.isNotBlank() } ?: Build.HARDWARE
        } else {
            Build.HARDWARE
        }

        return DeviceStats(
            model = "${Build.MANUFACTURER} ${Build.MODEL}",
            hardware = Build.HARDWARE,
            socModel = soc,
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            activeRefreshRateHz = activeHz,
            supportedRefreshRates = modes,
            batteryTempC = tempTenths / 10f,
            batteryPercent = if (level >= 0 && scale > 0) (level * 100 / scale) else 0,
            usedRamMb = (totalMb - availMb).coerceAtLeast(0L),
            totalRamMb = totalMb,
            maxAvc1080pFps = maxAvc1080,
            isCharging = isCharging
        )
    }

    /**
     * Requests the highest available display refresh rate (120Hz on OnePlus 11).
     */
    fun requestPeakRefreshRate(activity: Activity) {
        runCatching {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            } ?: return
            val peak = display.supportedModes.maxByOrNull { it.refreshRate } ?: return
            val attrs = activity.window.attributes
            attrs.preferredDisplayModeId = peak.modeId
            attrs.preferredRefreshRate = peak.refreshRate
            activity.window.attributes = attrs
        }
    }

    private fun queryMaxAvc1080pFps(): Int {
        return runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            var best = 60
            for (info in list.codecInfos) {
                if (!info.isEncoder) continue
                if (!info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) }) continue
                val caps = info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities ?: continue
                if (caps.isSizeSupported(1920, 1080)) {
                    val fps = caps.getSupportedFrameRatesFor(1920, 1080).upper.toInt()
                    if (fps > best) best = fps
                }
            }
            best.coerceAtMost(240)
        }.getOrDefault(60)
    }

    fun listSavedClips(context: Context): List<SavedClip> {
        val result = mutableListOf<SavedClip>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.RELATIVE_PATH
        )
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"
        val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("%ImranFrameGen%")
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                while (cursor.moveToNext() && result.size < 40) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "clip.mp4"
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val dur = cursor.getLong(durCol)
                    val isInterp = name.contains("_FG.mp4", ignoreCase = true)
                    val fpsGuess = Regex("(\\d{2,3})fps", RegexOption.IGNORE_CASE)
                        .find(name)?.groupValues?.get(1)?.toIntOrNull()
                        ?: probeFpsQuick(context, uri, dur)
                    result.add(
                        SavedClip(
                            uri = uri,
                            displayName = name,
                            durationMs = dur,
                            width = cursor.getInt(wCol),
                            height = cursor.getInt(hCol),
                            fps = fpsGuess,
                            sizeBytes = cursor.getLong(sizeCol),
                            isInterpolated = isInterp,
                            dateAddedSec = cursor.getLong(dateCol)
                        )
                    )
                }
            }
        }
        return result
    }

    private fun probeFpsQuick(context: Context, uri: android.net.Uri, durMs: Long): Int {
        if (durMs <= 0L) return 0
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            val frames = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0
            if (frames > 0) (frames * 1000.0 / durMs).roundToInt() else 0
        } catch (_: Exception) {
            0
        } finally {
            runCatching { mmr.release() }
        }
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60
        val s = totalSec % 60
        return String.format("%d:%02d", m, s)
    }

    fun formatSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) String.format("%.1f MB", mb) else "${bytes / 1024} KB"
    }
}
