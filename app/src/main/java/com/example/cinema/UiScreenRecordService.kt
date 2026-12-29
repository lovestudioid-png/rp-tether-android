package com.example.cinema

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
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
import android.view.Display
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UiRecordServiceState(
    val isRecording: Boolean = false,
    val elapsedSec: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val lastResult: ProxyRecordingResult? = null,
    val lastError: String? = null,
    val resultTick: Int = 0,
)

/**
 * Pure dimension math for full-UI tutorial MP4 screen recordings.
 * Preserves native portrait (9:16) or landscape orientation while aligning
 * both dimensions to multiples of 16 for universal H.264 encoder compatibility.
 */
object UiRecordMath {
    const val DEFAULT_MAX_LONG_EDGE = 1280
    const val TUTORIAL_MIN_BITRATE_MBPS = 3

    fun computeScreenDimensions(
        rawWidth: Int,
        rawHeight: Int,
        maxLongEdge: Int = DEFAULT_MAX_LONG_EDGE,
    ): Pair<Int, Int> {
        val safeW = rawWidth.coerceAtLeast(16)
        val safeH = rawHeight.coerceAtLeast(16)
        val isPortrait = safeH > safeW
        val longEdge = maxOf(safeW, safeH)
        val scale = if (longEdge > maxLongEdge) maxLongEdge.toFloat() / longEdge else 1f
        val scaledW = safeW * scale
        val scaledH = safeH * scale
        val alignedW = (((scaledW / 16f).toInt()) * 16).coerceIn(128, maxLongEdge)
        val alignedH = (((scaledH / 16f).toInt()) * 16).coerceIn(128, maxLongEdge)
        // Ensure orientation wasn't accidentally inverted by rounding
        return if (isPortrait && alignedW > alignedH) alignedH to alignedW else alignedW to alignedH
    }

    /** Boosts low proxy bitrates slightly so tiny UI labels & scopes remain razor-sharp in tutorials. */
    fun computeTutorialBitrateBps(requestedMbps: Int): Int {
        val clamped = requestedMbps.coerceIn(1, 6).coerceAtLeast(TUTORIAL_MIN_BITRATE_MBPS)
        return clamped * 1_000_000
    }
}

/**
 * Android 14/15/16 compliant MediaProjection foreground service that records the entire
 * RP Tether app UI (live view, scopes, dials, LUTs, framing guides, menus) directly to
 * `Movies/RP Tether/RP_UI_TUTORIAL_*.mp4` at 24fps for creating tutorials.
 */
class UiScreenRecordService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var pfd: ParcelFileDescriptor? = null
    private var outputUri: Uri? = null
    private var fallbackFile: File? = null
    private var activeFilename: String = ""
    private var activeWidth: Int = 0
    private var activeHeight: Int = 0
    private var startWallMs: Long = 0L
    private var activeRecording: Boolean = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val fileDateFmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    private val tickerRunnable = object : Runnable {
        override fun run() {
            if (!activeRecording) return
            val elapsed = ((System.currentTimeMillis() - startWallMs) / 1000L).toInt().coerceAtLeast(0)
            _state.value = _state.value.copy(isRecording = true, elapsedSec = elapsed)
            mainHandler.postDelayed(this, 500L)
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            // System or user stopped projection from status bar — finalize MP4 cleanly
            stopAndFinalize(reason = "Stopped by system")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val dataIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val bitrateMbps = intent.getIntExtra(EXTRA_BITRATE_MBPS, 4)
                val fps = intent.getIntExtra(EXTRA_FPS, ProxyVideoMath.TARGET_CFR_FPS)
                if (resultCode == Activity.RESULT_OK && dataIntent != null) {
                    promoteToForeground()
                    beginCapture(resultCode, dataIntent, bitrateMbps, fps)
                } else {
                    publishError("Screen capture permission was not granted")
                    stopSelf()
                }
            }
            ACTION_STOP -> {
                stopAndFinalize(reason = "Stopped by user")
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (activeRecording) {
            stopAndFinalize(reason = "Service destroyed")
        }
        super.onDestroy()
    }

    private fun promoteToForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Tutorial UI Recording",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shown while recording full app UI tutorial videos"
            }
            manager?.createNotificationChannel(channel)
        }

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = Intent(this, UiScreenRecordService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val notification = builder
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("RP Tether • Recording App UI")
            .setContentText("Saving 24fps tutorial MP4 to Movies/RP Tether")
            .setContentIntent(contentPending)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Stop",
                    stopPending,
                ).build(),
            )
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun beginCapture(resultCode: Int, dataIntent: Intent, bitrateMbps: Int, fps: Int) {
        if (activeRecording) return
        try {
            val projectionManager = getSystemService(MediaProjectionManager::class.java)
                ?: throw IllegalStateException("MediaProjection unavailable on this device")
            val projection = projectionManager.getMediaProjection(resultCode, dataIntent)
                ?: throw IllegalStateException("Failed to acquire screen capture session")
            projection.registerCallback(projectionCallback, mainHandler)
            mediaProjection = projection

            // Read live screen dimensions via DisplayManager (works across API 24-37+)
            val displayManager = getSystemService(DisplayManager::class.java)
            val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            display?.getRealMetrics(metrics)
            val rawW = if (metrics.widthPixels > 0) metrics.widthPixels else 1920
            val rawH = if (metrics.heightPixels > 0) metrics.heightPixels else 1080
            val dpi = if (metrics.densityDpi > 0) metrics.densityDpi else DisplayMetrics.DENSITY_HIGH

            val (encW, encH) = UiRecordMath.computeScreenDimensions(rawW, rawH)
            activeWidth = encW
            activeHeight = encH

            val filename = "RP_UI_TUTORIAL_${fileDateFmt.format(Date())}.mp4"
            activeFilename = filename

            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            // Prepare MediaStore output FD (zero broad storage permissions needed)
            val descriptor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/RP Tether")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Cannot create MediaStore MP4 entry")
                outputUri = uri
                contentResolver.openFileDescriptor(uri, "rw")
                    ?: throw IllegalStateException("Cannot open MP4 output descriptor")
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "RP Tether",
                ).apply { mkdirs() }
                val file = File(dir, filename)
                fallbackFile = file
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_READ_WRITE)
            }
            pfd = descriptor

            recorder.apply {
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setVideoSize(encW, encH)
                setVideoFrameRate(fps.coerceIn(15, 60))
                setVideoEncodingBitRate(UiRecordMath.computeTutorialBitrateBps(bitrateMbps))
                setOutputFile(descriptor.fileDescriptor)
                prepare()
            }
            mediaRecorder = recorder

            val vd = projection.createVirtualDisplay(
                "RpTetherTutorialDisplay",
                encW,
                encH,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                mainHandler,
            ) ?: throw IllegalStateException("Failed to create virtual display")
            virtualDisplay = vd

            recorder.start()
            activeRecording = true
            startWallMs = System.currentTimeMillis()
            _state.value = _state.value.copy(
                isRecording = true,
                elapsedSec = 0,
                width = encW,
                height = encH,
                lastError = null,
            )
            mainHandler.postDelayed(tickerRunnable, 500L)
        } catch (e: Exception) {
            releaseAfterFailure(e.message ?: "Unable to start UI screen recording")
        }
    }

    private fun stopAndFinalize(reason: String) {
        if (!activeRecording && mediaRecorder == null && mediaProjection == null) {
            stopSelfCleanly()
            return
        }
        val wasRecording = activeRecording
        activeRecording = false
        mainHandler.removeCallbacks(tickerRunnable)

        val elapsedSec = if (startWallMs > 0L) {
            ((System.currentTimeMillis() - startWallMs) / 1000L).toInt().coerceAtLeast(1)
        } else 0

        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        var stopOk = wasRecording
        try {
            if (wasRecording) {
                mediaRecorder?.stop()
            }
        } catch (_: Exception) {
            stopOk = false
        }
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {
        }
        mediaRecorder = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null

        var savedSize = 0L
        try {
            savedSize = pfd?.statSize ?: 0L
            pfd?.close()
        } catch (_: Exception) {
        }
        pfd = null

        val uri = outputUri
        val file = fallbackFile
        outputUri = null
        fallbackFile = null

        var result: ProxyRecordingResult? = null
        if (stopOk && (uri != null || file != null)) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri != null) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    contentResolver.update(uri, values, null, null)
                    if (savedSize <= 0L) {
                        contentResolver.openFileDescriptor(uri, "r")?.use { savedSize = it.statSize }
                    }
                } else if (file != null) {
                    savedSize = file.length()
                }
                result = ProxyRecordingResult(
                    filename = activeFilename,
                    outputUri = uri?.toString() ?: Uri.fromFile(file).toString(),
                    durationSec = elapsedSec,
                    frameCount = elapsedSec * ProxyVideoMath.TARGET_CFR_FPS,
                    avgFps = ProxyVideoMath.TARGET_CFR_FPS.toFloat(),
                    width = activeWidth,
                    height = activeHeight,
                    sizeBytes = savedSize.coerceAtLeast(0L),
                    lutLabel = "Full UI",
                )
            } catch (_: Exception) {
            }
        } else if (uri != null) {
            try {
                contentResolver.delete(uri, null, null)
            } catch (_: Exception) {
            }
        } else if (file != null) {
            try {
                file.delete()
            } catch (_: Exception) {
            }
        }

        _state.value = _state.value.copy(
            isRecording = false,
            elapsedSec = 0,
            lastResult = result ?: _state.value.lastResult,
            lastError = if (result == null && wasRecording) "UI recording could not be saved ($reason)" else null,
            resultTick = _state.value.resultTick + 1,
        )
        stopSelfCleanly()
    }

    private fun releaseAfterFailure(message: String) {
        activeRecording = false
        mainHandler.removeCallbacks(tickerRunnable)
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {
        }
        mediaRecorder = null
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
        try {
            pfd?.close()
        } catch (_: Exception) {
        }
        pfd = null
        outputUri?.let {
            try {
                contentResolver.delete(it, null, null)
            } catch (_: Exception) {
            }
        }
        fallbackFile?.let {
            try {
                it.delete()
            } catch (_: Exception) {
            }
        }
        outputUri = null
        fallbackFile = null
        publishError(message)
        stopSelfCleanly()
    }

    private fun publishError(message: String) {
        _state.value = _state.value.copy(
            isRecording = false,
            elapsedSec = 0,
            lastError = message,
            resultTick = _state.value.resultTick + 1,
        )
    }

    private fun stopSelfCleanly() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    companion object {
        private const val CHANNEL_ID = "rp_tether_ui_record_channel"
        private const val NOTIFICATION_ID = 4401

        const val ACTION_START = "com.example.action.UI_RECORD_START"
        const val ACTION_STOP = "com.example.action.UI_RECORD_STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_BITRATE_MBPS = "bitrate_mbps"
        const val EXTRA_FPS = "fps"

        private val _state = MutableStateFlow(UiRecordServiceState())
        val state: StateFlow<UiRecordServiceState> = _state.asStateFlow()

        fun start(context: Context, resultCode: Int, data: Intent, bitrateMbps: Int, fps: Int = ProxyVideoMath.TARGET_CFR_FPS) {
            val intent = Intent(context, UiScreenRecordService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
                putExtra(EXTRA_BITRATE_MBPS, bitrateMbps)
                putExtra(EXTRA_FPS, fps)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            if (!_state.value.isRecording) return
            val intent = Intent(context, UiScreenRecordService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
