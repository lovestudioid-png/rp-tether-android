package com.example.cinema

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.view.Surface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

data class ProxyRecordingConfig(
    val width: Int,
    val height: Int,
    val bitrateMbps: Int = 2,
    val fpsHint: Int = ProxyVideoMath.TARGET_CFR_FPS,
    val bakeLut: Boolean = true,
    val bakeDesqueeze: Boolean = true,
    val lutLabel: String? = null,
)

data class ProxyRecordingResult(
    val filename: String,
    val outputUri: String,
    val durationSec: Int,
    val frameCount: Int,
    val avgFps: Float,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val lutLabel: String?,
) {
    val sizeLabel: String
        get() = when {
            sizeBytes >= 1024 * 1024 -> String.format("%.1f MB", sizeBytes / (1024f * 1024f))
            sizeBytes >= 1024 -> "${sizeBytes / 1024} KB"
            else -> "$sizeBytes B"
        }
}

/**
 * Pure math helpers for normalizing H.264 encoder dimensions safely across
 * hardware codecs and computing exact constant-frame-rate (24fps CFR) timestamps.
 */
object ProxyVideoMath {
    const val TARGET_CFR_FPS = 24
    const val MAX_PROXY_LONG_EDGE = 960

    fun computeEncoderDimensions(
        srcWidth: Int,
        srcHeight: Int,
        desqueezeFactor: Float = 1.0f,
        maxLongEdge: Int = MAX_PROXY_LONG_EDGE,
    ): Pair<Int, Int> {
        val safeW = srcWidth.coerceAtLeast(16)
        val safeH = srcHeight.coerceAtLeast(16)
        val stretchedW = (safeW * desqueezeFactor.coerceIn(1.0f, 2.5f))
        val ratio = stretchedW / safeH.toFloat()

        var outW = stretchedW
        var outH = safeH.toFloat()
        if (outW > maxLongEdge) {
            outW = maxLongEdge.toFloat()
            outH = outW / ratio
        }
        // Align to multiples of 16 for universal H.264 encoder compatibility
        val alignedW = (((outW / 16f).toInt()) * 16).coerceIn(128, maxLongEdge)
        val alignedH = (((outH / 16f).toInt()) * 16).coerceIn(128, maxLongEdge)
        return alignedW to alignedH
    }

    /**
     * Computes exact monotonic microsecond presentation timestamp for CFR encoding.
     * At 24fps, frame spacing is strictly ~41,667 us (41.6667 ms).
     */
    fun computeCfrTimestampUs(frameIndex: Long, fps: Int = TARGET_CFR_FPS): Long {
        val safeFps = fps.coerceIn(1, 60).toLong()
        return (frameIndex.coerceAtLeast(0L) * 1_000_000L) / safeFps
    }

    /**
     * Clamps proxy bitrate aggressively so low-power encoders sustain rock-solid 24fps CFR.
     */
    fun clampAdaptiveBitrateMbps(requestedMbps: Int): Int = requestedMbps.coerceIn(1, 6)
}

/**
 * Hardware-assisted H.264 MP4 proxy recorder with a dedicated drift-compensated
 * 24.000 fps CFR pacing loop. Incoming USB live-view frames update an atomic slot
 * without blocking the preview loop; the pacer ticks every 41.667ms, repeating the
 * last available frame if USB momentarily dips below 24fps so output playback is
 * locked at a smooth constant 24fps.
 */
class ProxyMp4Recorder(
    private val context: Context,
    private val onLog: (String) -> Unit,
) {
    private data class FrameSnapshot(
        val bitmap: Bitmap,
        val flipScaleX: Float,
        val flipScaleY: Float,
    )

    private val mutex = Mutex()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pacerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val latestFrame = AtomicReference<FrameSnapshot?>(null)
    private val encodedFrameCounter = AtomicInteger(0)

    private var codec: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var muxer: MediaMuxer? = null
    private var pfd: ParcelFileDescriptor? = null
    private var mediaUri: Uri? = null
    private var fallbackFile: File? = null
    private var trackIndex: Int = -1
    private var muxerStarted: Boolean = false
    @Volatile
    private var recordingActive: Boolean = false
    private var pacerJob: Job? = null

    private var currentConfig: ProxyRecordingConfig? = null
    private var currentFilename: String = ""
    private var startTimeMs: Long = 0L
    private var outputSampleIndex: Long = 0L
    private var lastPtsUs: Long = -1L
    private var bytesWritten: Long = 0L
    @Volatile
    private var measuredFps: Float = ProxyVideoMath.TARGET_CFR_FPS.toFloat()

    val isRecording: Boolean
        get() = recordingActive

    val currentFrameCount: Int
        get() = encodedFrameCounter.get()

    val currentFps: Float
        get() = measuredFps

    /**
     * Lock-free frame submission from Live View loop. Never stalls USB reads on H.264 encode.
     */
    fun submitFrame(
        bitmap: Bitmap,
        flipScaleX: Float = 1f,
        flipScaleY: Float = 1f,
    ) {
        if (!recordingActive || bitmap.isRecycled) return
        latestFrame.set(FrameSnapshot(bitmap, flipScaleX, flipScaleY))
    }

    suspend fun start(
        config: ProxyRecordingConfig,
        initialBitmap: Bitmap? = null,
        initialFlipX: Float = 1f,
        initialFlipY: Float = 1f,
    ): Result<String> = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (recordingActive) {
                return@withContext Result.success(currentFilename)
            }
            try {
                val targetFps = ProxyVideoMath.TARGET_CFR_FPS
                val safeBitrateMbps = ProxyVideoMath.clampAdaptiveBitrateMbps(config.bitrateMbps)
                val effectiveConfig = config.copy(fpsHint = targetFps, bitrateMbps = safeBitrateMbps)

                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val suffix = effectiveConfig.lutLabel?.replace(Regex("[^a-zA-Z0-9]"), "")?.take(10)?.ifBlank { null }
                val filename = if (suffix != null) "EOSRP_PROXY_${suffix}_$stamp.mp4" else "EOSRP_PROXY_$stamp.mp4"

                val mediaCodec = configureCodec(effectiveConfig, safeBitrateMbps, targetFps)
                val surface = mediaCodec.createInputSurface()
                mediaCodec.start()

                val createdMuxer = createOutputMuxer(filename)
                codec = mediaCodec
                inputSurface = surface
                muxer = createdMuxer
                currentConfig = effectiveConfig
                currentFilename = filename
                trackIndex = -1
                muxerStarted = false
                startTimeMs = System.currentTimeMillis()
                outputSampleIndex = 0L
                lastPtsUs = -1L
                bytesWritten = 0L
                encodedFrameCounter.set(0)
                measuredFps = targetFps.toFloat()

                if (initialBitmap != null && !initialBitmap.isRecycled) {
                    latestFrame.set(FrameSnapshot(initialBitmap, initialFlipX, initialFlipY))
                } else {
                    latestFrame.set(null)
                }

                recordingActive = true
                startPacerLoop(effectiveConfig)

                onLog("Proxy 24fps CFR started: $filename (${effectiveConfig.width}x${effectiveConfig.height} @ ${safeBitrateMbps}Mbps)")
                Result.success(filename)
            } catch (e: Exception) {
                releaseInternal(deleteIncomplete = true)
                val msg = e.message ?: "Failed to start MP4 encoder"
                onLog("Proxy MP4 start failed: $msg")
                Result.failure(e)
            }
        }
    }

    private fun configureCodec(config: ProxyRecordingConfig, bitrateMbps: Int, targetFps: Int): MediaCodec {
        val baseFormat = { withTuning: Boolean ->
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, config.width, config.height).apply {
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
                )
                setInteger(MediaFormat.KEY_BIT_RATE, bitrateMbps * 1_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, targetFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                if (withTuning) {
                    setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
                    setInteger(MediaFormat.KEY_PRIORITY, 0) // real-time encoding priority
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        setInteger(MediaFormat.KEY_OPERATING_RATE, targetFps)
                    }
                }
            }
        }

        val mediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        return try {
            mediaCodec.configure(baseFormat(true), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            mediaCodec
        } catch (_: Exception) {
            mediaCodec.reset()
            mediaCodec.configure(baseFormat(false), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            mediaCodec
        }
    }

    private fun startPacerLoop(config: ProxyRecordingConfig) {
        pacerJob?.cancel()
        val targetFps = ProxyVideoMath.TARGET_CFR_FPS
        val frameIntervalNs = 1_000_000_000L / targetFps.toLong()
        pacerJob = pacerScope.launch {
            var nextTickNs = System.nanoTime()
            var windowStartNs = nextTickNs
            var windowFrames = 0

            while (isActive && recordingActive) {
                val snapshot = latestFrame.get()
                if (snapshot != null && !snapshot.bitmap.isRecycled) {
                    drawAndDrainFrame(config, snapshot)
                    windowFrames++
                }

                val nowNs = System.nanoTime()
                val windowElapsedNs = nowNs - windowStartNs
                if (windowElapsedNs >= 1_000_000_000L) {
                    measuredFps = (windowFrames * 1_000_000_000f) / windowElapsedNs.toFloat()
                    windowFrames = 0
                    windowStartNs = nowNs
                }

                nextTickNs += frameIntervalNs
                val sleepMs = (nextTickNs - System.nanoTime()) / 1_000_000L
                when {
                    sleepMs > 1L -> delay(sleepMs)
                    sleepMs < -frameIntervalNs / 500_000L -> {
                        // Reset anchor if system GC/OS paused severely so we don't burst frames
                        nextTickNs = System.nanoTime()
                    }
                }
            }
        }
    }

    private fun drawAndDrainFrame(config: ProxyRecordingConfig, snapshot: FrameSnapshot) {
        val surface = inputSurface ?: return
        try {
            val canvas: Canvas = surface.lockCanvas(null)
            try {
                canvas.drawColor(Color.BLACK)
                val bmp = snapshot.bitmap
                if (!bmp.isRecycled) {
                    if (snapshot.flipScaleX != 1f || snapshot.flipScaleY != 1f) {
                        canvas.save()
                        canvas.scale(snapshot.flipScaleX, snapshot.flipScaleY, config.width / 2f, config.height / 2f)
                        canvas.drawBitmap(bmp, null, Rect(0, 0, config.width, config.height), paint)
                        canvas.restore()
                    } else {
                        canvas.drawBitmap(bmp, null, Rect(0, 0, config.width, config.height), paint)
                    }
                }
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
            encodedFrameCounter.incrementAndGet()
            drainEncoder(endOfStream = false, targetFps = config.fpsHint)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
        }
    }

    suspend fun stop(): ProxyRecordingResult? = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!recordingActive) return@withContext null
            recordingActive = false
            val job = pacerJob
            pacerJob = null
            job?.cancel()
            try {
                job?.join()
            } catch (_: Exception) {
            }

            val cfg = currentConfig
            val filename = currentFilename
            val frames = encodedFrameCounter.get()
            val durationMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(1L)
            val durationSec = (durationMs / 1000L).toInt().coerceAtLeast(1)
            val avgFps = (frames * 1000f / durationMs).coerceIn(0f, 30f)

            try {
                codec?.signalEndOfInputStream()
                drainEncoder(endOfStream = true, targetFps = cfg?.fpsHint ?: ProxyVideoMath.TARGET_CFR_FPS)
            } catch (e: Exception) {
                onLog("Proxy drain warning: ${e.message}")
            }

            val savedUri = mediaUri
            val savedFallback = fallbackFile
            val hadValidData = muxerStarted && frames > 0

            releaseInternal(deleteIncomplete = !hadValidData)

            if (!hadValidData || cfg == null) {
                onLog("Proxy MP4 discarded (no frames encoded)")
                return@withContext null
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && savedUri != null) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.IS_PENDING, 0)
                    }
                    context.contentResolver.update(savedUri, values, null, null)
                } catch (_: Exception) {
                }
            }

            val finalUriStr = savedUri?.toString() ?: savedFallback?.absolutePath ?: ""
            val actualSize = savedFallback?.length()?.takeIf { it > 0L } ?: bytesWritten
            val result = ProxyRecordingResult(
                filename = filename,
                outputUri = finalUriStr,
                durationSec = durationSec,
                frameCount = frames,
                avgFps = avgFps,
                width = cfg.width,
                height = cfg.height,
                sizeBytes = actualSize,
                lutLabel = cfg.lutLabel,
            )
            onLog("Proxy MP4 saved: $filename ($frames frames, ${String.format("%.1f", avgFps)}fps, ${result.sizeLabel})")
            result
        }
    }

    private fun createOutputMuxer(filename: String): MediaMuxer {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/RP Tether")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore refused to create proxy MP4")
            val descriptor = context.contentResolver.openFileDescriptor(uri, "rw")
                ?: error("Unable to open proxy MP4 descriptor")
            mediaUri = uri
            pfd = descriptor
            return MediaMuxer(descriptor.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
            val folder = File(dir, "RP Tether").apply { mkdirs() }
            val file = File(folder, filename)
            fallbackFile = file
            return MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        }
    }

    private fun drainEncoder(endOfStream: Boolean, targetFps: Int) {
        val encoder = codec ?: return
        val m = muxer ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        val timeoutUs = if (endOfStream) 10_000L else 0L

        var attempts = 0
        while (attempts < 48) {
            attempts++
            val status = encoder.dequeueOutputBuffer(bufferInfo, timeoutUs)
            when {
                status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        trackIndex = m.addTrack(encoder.outputFormat)
                        m.start()
                        muxerStarted = true
                    }
                }
                status >= 0 -> {
                    val encodedData = encoder.getOutputBuffer(status)
                    if (encodedData != null && bufferInfo.size > 0 &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                        muxerStarted
                    ) {
                        encodedData.position(bufferInfo.offset)
                        encodedData.limit(bufferInfo.offset + bufferInfo.size)
                        // Strictly enforce exact 24fps CFR monotonic presentation timestamps
                        val cfrPts = ProxyVideoMath.computeCfrTimestampUs(outputSampleIndex, targetFps)
                        val safePts = if (cfrPts <= lastPtsUs) {
                            lastPtsUs + (1_000_000L / targetFps.coerceIn(1, 60).toLong())
                        } else {
                            cfrPts
                        }
                        bufferInfo.presentationTimeUs = safePts
                        lastPtsUs = safePts
                        outputSampleIndex++
                        m.writeSampleData(trackIndex, encodedData, bufferInfo)
                        bytesWritten += bufferInfo.size
                    }
                    encoder.releaseOutputBuffer(status, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    private fun releaseInternal(deleteIncomplete: Boolean) {
        try {
            inputSurface?.release()
        } catch (_: Exception) {
        }
        try {
            codec?.stop()
        } catch (_: Exception) {
        }
        try {
            codec?.release()
        } catch (_: Exception) {
        }
        try {
            if (muxerStarted) muxer?.stop()
        } catch (_: Exception) {
        }
        try {
            muxer?.release()
        } catch (_: Exception) {
        }
        try {
            pfd?.close()
        } catch (_: Exception) {
        }

        if (deleteIncomplete) {
            mediaUri?.let { uri ->
                try {
                    context.contentResolver.delete(uri, null, null)
                } catch (_: Exception) {
                }
            }
            fallbackFile?.let { file ->
                try {
                    file.delete()
                } catch (_: Exception) {
                }
            }
        }

        latestFrame.set(null)
        codec = null
        inputSurface = null
        muxer = null
        pfd = null
        mediaUri = null
        fallbackFile = null
        trackIndex = -1
        muxerStarted = false
        currentConfig = null
    }
}
