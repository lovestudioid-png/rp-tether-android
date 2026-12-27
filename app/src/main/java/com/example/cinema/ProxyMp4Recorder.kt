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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ProxyRecordingConfig(
    val width: Int,
    val height: Int,
    val bitrateMbps: Int = 5,
    val fpsHint: Int = 24,
    val bakeLut: Boolean = true,
    val bakeDesqueeze: Boolean = true,
    val lutLabel: String? = null,
)

data class ProxyRecordingResult(
    val filename: String,
    val outputUri: String,
    val durationSec: Int,
    val frameCount: Int,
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
 * hardware codecs (even / 16-aligned dimensions capped for mobile encoders).
 */
object ProxyVideoMath {
    fun computeEncoderDimensions(
        srcWidth: Int,
        srcHeight: Int,
        desqueezeFactor: Float = 1.0f,
        maxLongEdge: Int = 1280,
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
}

/**
 * Real hardware-assisted H.264 MP4 proxy recorder using MediaCodec Surface input
 * and MediaMuxer. Writes directly to scoped MediaStore Movies/RP Tether (zero storage
 * permissions required on Android 10+).
 */
class ProxyMp4Recorder(
    private val context: Context,
    private val onLog: (String) -> Unit,
) {
    private val mutex = Mutex()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private var codec: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var muxer: MediaMuxer? = null
    private var pfd: ParcelFileDescriptor? = null
    private var mediaUri: Uri? = null
    private var fallbackFile: File? = null
    private var trackIndex: Int = -1
    private var muxerStarted: Boolean = false
    private var recordingActive: Boolean = false

    private var currentConfig: ProxyRecordingConfig? = null
    private var currentFilename: String = ""
    private var startTimeMs: Long = 0L
    private var lastPtsUs: Long = -1L
    private var encodedFrameCount: Int = 0
    private var bytesWritten: Long = 0L

    val isRecording: Boolean
        get() = recordingActive

    suspend fun start(config: ProxyRecordingConfig): Result<String> = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (recordingActive) {
                return@withContext Result.success(currentFilename)
            }
            try {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                val suffix = config.lutLabel?.replace(Regex("[^a-zA-Z0-9]"), "")?.take(10)?.ifBlank { null }
                val filename = if (suffix != null) "EOSRP_PROXY_${suffix}_$stamp.mp4" else "EOSRP_PROXY_$stamp.mp4"

                val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, config.width, config.height).apply {
                    setInteger(
                        MediaFormat.KEY_COLOR_FORMAT,
                        MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface,
                    )
                    setInteger(MediaFormat.KEY_BIT_RATE, config.bitrateMbps.coerceIn(1, 16) * 1_000_000)
                    setInteger(MediaFormat.KEY_FRAME_RATE, config.fpsHint.coerceIn(10, 30))
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                }

                val mediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                mediaCodec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                val surface = mediaCodec.createInputSurface()
                mediaCodec.start()

                val createdMuxer = createOutputMuxer(filename)
                codec = mediaCodec
                inputSurface = surface
                muxer = createdMuxer
                currentConfig = config
                currentFilename = filename
                trackIndex = -1
                muxerStarted = false
                recordingActive = true
                startTimeMs = System.currentTimeMillis()
                lastPtsUs = -1L
                encodedFrameCount = 0
                bytesWritten = 0L

                onLog("Proxy MP4 started: $filename (${config.width}x${config.height} @ ${config.bitrateMbps}Mbps)")
                Result.success(filename)
            } catch (e: Exception) {
                releaseInternal(deleteIncomplete = true)
                val msg = e.message ?: "Failed to start MP4 encoder"
                onLog("Proxy MP4 start failed: $msg")
                Result.failure(e)
            }
        }
    }

    /**
     * Submits a single live preview frame (already LUT-graded if bakeLut is enabled)
     * onto the H.264 encoder surface with optional flip mirroring.
     */
    suspend fun encodeFrame(
        bitmap: Bitmap,
        flipScaleX: Float = 1f,
        flipScaleY: Float = 1f,
    ): Int = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!recordingActive) return@withContext encodedFrameCount
            val surface = inputSurface ?: return@withContext encodedFrameCount
            val cfg = currentConfig ?: return@withContext encodedFrameCount
            try {
                val canvas: Canvas = surface.lockCanvas(null)
                try {
                    canvas.drawColor(Color.BLACK)
                    if (flipScaleX != 1f || flipScaleY != 1f) {
                        canvas.save()
                        canvas.scale(flipScaleX, flipScaleY, cfg.width / 2f, cfg.height / 2f)
                        canvas.drawBitmap(bitmap, null, Rect(0, 0, cfg.width, cfg.height), paint)
                        canvas.restore()
                    } else {
                        canvas.drawBitmap(bitmap, null, Rect(0, 0, cfg.width, cfg.height), paint)
                    }
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                encodedFrameCount++
                drainEncoder(endOfStream = false)
            } catch (e: Exception) {
                onLog("Proxy frame encode warning: ${e.message}")
            }
            encodedFrameCount
        }
    }

    suspend fun stop(): ProxyRecordingResult? = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!recordingActive) return@withContext null
            recordingActive = false
            val cfg = currentConfig
            val filename = currentFilename
            val frames = encodedFrameCount
            val durationSec = ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt().coerceAtLeast(1)

            try {
                codec?.signalEndOfInputStream()
                drainEncoder(endOfStream = true)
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
                width = cfg.width,
                height = cfg.height,
                sizeBytes = actualSize,
                lutLabel = cfg.lutLabel,
            )
            onLog("Proxy MP4 saved: $filename ($frames frames, ${result.sizeLabel})")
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

    private fun drainEncoder(endOfStream: Boolean) {
        val encoder = codec ?: return
        val m = muxer ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        val timeoutUs = if (endOfStream) 10_000L else 0L

        var attempts = 0
        while (attempts < 40) {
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
                        // Enforce strictly monotonic timestamps for reliable MP4 playback
                        val safePts = if (bufferInfo.presentationTimeUs <= lastPtsUs) {
                            lastPtsUs + 33_333L
                        } else {
                            bufferInfo.presentationTimeUs
                        }
                        bufferInfo.presentationTimeUs = safePts
                        lastPtsUs = safePts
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
