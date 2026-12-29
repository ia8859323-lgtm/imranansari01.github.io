package com.imran.framegen.recorder

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.imran.framegen.MainActivity
import com.imran.framegen.engine.MotionInterpolator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RecorderState(
    val isRecording: Boolean = false,
    val elapsedSeconds: Int = 0,
    val targetFps: Int = 60,
    val lastSavedUri: Uri? = null,
    val lastError: String? = null
)

/**
 * Android 14/15 compliant foreground service for screen recording via MediaProjection.
 * Saves H.264 MP4 directly to Movies/ImranFrameGen/ so it can be interpolated to 2x FPS in Studio.
 */
class ScreenRecorderService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var activeUri: Uri? = null
    private val handler = Handler(Looper.getMainLooper())
    private var startTimeMs = 0L

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (_state.value.isRecording) {
                val secs = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt()
                _state.value = _state.value.copy(elapsedSeconds = secs)
                handler.postDelayed(this, 1000L)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val fps = intent.getIntExtra(EXTRA_FPS, 60).coerceIn(24, 60)
                val maxShort = intent.getIntExtra(EXTRA_SHORT_SIDE, 720)
                val withAudio = intent.getBooleanExtra(EXTRA_WITH_AUDIO, false)

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    _state.value = _state.value.copy(isRecording = false, lastError = "Screen capture permission denied")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForeground(NOTIF_ID, buildNotification(fps))
                startRecording(resultCode, resultData, fps, maxShort, withAudio)
            }

            ACTION_STOP -> {
                stopRecordingAndFinish()
            }
        }
        return START_NOT_STICKY
    }

    private fun startRecording(resultCode: Int, data: Intent, fps: Int, targetShortSide: Int, withAudio: Boolean) {
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            val rawW = metrics.widthPixels
            val rawH = metrics.heightPixels
            val shortSide = minOf(rawW, rawH).coerceAtLeast(1)
            val scale = if (shortSide > targetShortSide) targetShortSide.toFloat() / shortSide.toFloat() else 1f
            val recW = MotionInterpolator.align16((rawW * scale).toInt())
            val recH = MotionInterpolator.align16((rawH * scale).toInt())
            val dpi = metrics.densityDpi

            val name = "Rec_${fps}fps_${System.currentTimeMillis()}.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ImranFrameGen")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore insert failed")
            activeUri = uri
            val pfd = contentResolver.openFileDescriptor(uri, "rw") ?: error("Failed to open output file")
            outputPfd = pfd

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            if (withAudio) {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            if (withAudio) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioEncodingBitRate(128_000)
                recorder.setAudioSamplingRate(44_100)
            }
            recorder.setVideoSize(recW, recH)
            recorder.setVideoFrameRate(fps)
            recorder.setVideoEncodingBitRate((recW * recH * fps * 0.14).toInt().coerceIn(4_000_000, 24_000_000))
            recorder.setOutputFile(pfd.fileDescriptor)
            recorder.prepare()
            mediaRecorder = recorder

            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mpm.getMediaProjection(resultCode, data) ?: error("MediaProjection null")
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    handler.post { stopRecordingAndFinish() }
                }
            }, handler)
            mediaProjection = projection

            virtualDisplay = projection.createVirtualDisplay(
                "ImranFrameGenCapture",
                recW,
                recH,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                handler
            )
            recorder.start()
            startTimeMs = System.currentTimeMillis()
            _state.value = RecorderState(isRecording = true, elapsedSeconds = 0, targetFps = fps, lastSavedUri = null, lastError = null)
            handler.postDelayed(tickRunnable, 1000L)
        } catch (e: Exception) {
            cleanupResources(deletePending = true)
            _state.value = RecorderState(isRecording = false, lastError = e.message ?: "Recording failed")
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopRecordingAndFinish() {
        handler.removeCallbacks(tickRunnable)
        val saved = activeUri
        val wasRecording = _state.value.isRecording
        cleanupResources(deletePending = false)
        if (saved != null && wasRecording && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            runCatching { contentResolver.update(saved, done, null, null) }
        }
        _state.value = _state.value.copy(
            isRecording = false,
            lastSavedUri = if (wasRecording) saved else _state.value.lastSavedUri
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupResources(deletePending: Boolean) {
        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { outputPfd?.close() }
        outputPfd = null
        if (deletePending) {
            activeUri?.let { runCatching { contentResolver.delete(it, null, null) } }
        }
        activeUri = null
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        cleanupResources(deletePending = false)
        super.onDestroy()
    }

    private fun buildNotification(fps: Int): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "FrameGen Screen Recorder", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenRecorderService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("FrameGen Recording ($fps FPS)")
            .setContentText("गेमप्ले रिकॉर्ड हो रहा है — पूरा होने पर Stop दबाएँ")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopIntent)
            .build()
    }

    companion object {
        const val ACTION_START = "com.imran.framegen.REC_START"
        const val ACTION_STOP = "com.imran.framegen.REC_STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_FPS = "fps"
        const val EXTRA_SHORT_SIDE = "short_side"
        const val EXTRA_WITH_AUDIO = "with_audio"
        private const val CHANNEL_ID = "framegen_recorder"
        private const val NOTIF_ID = 4401

        private val _state = MutableStateFlow(RecorderState())
        val state: StateFlow<RecorderState> = _state.asStateFlow()

        fun clearError() {
            _state.value = _state.value.copy(lastError = null)
        }

        fun consumeSavedUri() {
            _state.value = _state.value.copy(lastSavedUri = null)
        }
    }
}
