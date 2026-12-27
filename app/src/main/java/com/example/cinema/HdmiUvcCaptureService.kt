package com.example.cinema

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class VideoSourceMode(val label: String, val shortLabel: String) {
    USB_EVF("USB Live View", "USB EVF"),
    HDMI_CAPTURE("HDMI Capture Card", "HDMI"),
}

enum class AndroidExternalCodec(
    val label: String,
    val shortLabel: String,
    val bitrateBps: Int,
    val encoder: Int,
    val description: String,
) {
    HEVC_MASTER(
        label = "HEVC High-Bitrate (60M .mp4)",
        shortLabel = "HEVC-60M",
        bitrateBps = 60_000_000,
        encoder = MediaRecorder.VideoEncoder.HEVC,
        description = "High-efficiency near-lossless master (hardware HEVC)",
    ),
    H264_MASTER(
        label = "H.264 Ultra (80M .mp4)",
        shortLabel = "H264-80M",
        bitrateBps = 80_000_000,
        encoder = MediaRecorder.VideoEncoder.H264,
        description = "Ultra-high bitrate editing master (broad compatibility)",
    ),
}

data class ExternalCameraInfo(
    val id: String,
    val label: String,
    val maxWidth: Int,
    val maxHeight: Int,
    val isExternal: Boolean,
)

data class HdmiRecordingResult(
    val filename: String,
    val uriString: String,
    val codec: AndroidExternalCodec,
    val durationSec: Int,
    val width: Int,
    val height: Int,
    val hasAudio: Boolean,
)

data class HdmiCaptureStatus(
    val isPreviewing: Boolean = false,
    val isRecording: Boolean = false,
    val activeCameraId: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val previewFps: Float = 0f,
    val lastError: String? = null,
)

/**
 * Android Camera2 external UVC / HDMI capture card service.
 * Streams live frames for Monitor LUTs/Scopes while recording clean full-resolution video
 * directly to `Movies/RP Tether/` via MediaRecorder + MediaStore.
 */
class HdmiUvcCaptureService(
    private val context: Context,
    private val onLog: (String) -> Unit,
) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val _status = MutableStateFlow(HdmiCaptureStatus())
    val status: StateFlow<HdmiCaptureStatus> = _status.asStateFlow()

    private var handlerThread: HandlerThread? = null
    private var bgHandler: Handler? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var mediaRecorder: MediaRecorder? = null
    private var activePfd: ParcelFileDescriptor? = null
    private var activeUri: Uri? = null
    private var activeFilename: String = ""
    private var activeCodec: AndroidExternalCodec = AndroidExternalCodec.HEVC_MASTER
    private var activeHasAudio: Boolean = false
    private var recordStartMs: Long = 0L
    private var previewWidth: Int = 1280
    private var previewHeight: Int = 720
    private var activeCameraId: String? = null
    private var activeRecordAudio: Boolean = true
    private var lastFrameDispatchMs: Long = 0L
    private var frameCount = 0
    private var fpsWindowStartMs = 0L
    private var currentFps = 0f
    private var previewCallback: ((Bitmap, Float) -> Unit)? = null

    val isPreviewing: Boolean get() = _status.value.isPreviewing
    val isRecording: Boolean get() = _status.value.isRecording

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun discoverExternalCameras(): List<ExternalCameraInfo> {
        val result = mutableListOf<ExternalCameraInfo>()
        runCatching {
            cameraManager.cameraIdList.forEach { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                val isExternal = facing == CameraCharacteristics.LENS_FACING_EXTERNAL
                val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                val sizes = map?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
                val best = sizes.maxByOrNull { it.width * it.height }
                val label = if (isExternal) {
                    "USB/HDMI Capture ($id)"
                } else {
                    val side = if (facing == CameraCharacteristics.LENS_FACING_BACK) "Back" else "Front"
                    "Camera $id ($side)"
                }
                result.add(
                    ExternalCameraInfo(
                        id = id,
                        label = label,
                        maxWidth = best?.width ?: 1280,
                        maxHeight = best?.height ?: 720,
                        isExternal = isExternal,
                    ),
                )
            }
        }.onFailure { e ->
            onLog("Camera2 UVC scan warning: ${e.message}")
        }
        return result.sortedByDescending { it.isExternal }
    }

    @SuppressLint("MissingPermission")
    fun startPreview(
        cameraId: String,
        recordAudio: Boolean,
        onFrame: (Bitmap, Float) -> Unit,
    ): Boolean {
        if (!hasCameraPermission()) {
            val msg = "Camera permission required to open HDMI/UVC capture card."
            onLog(msg)
            _status.value = _status.value.copy(lastError = msg)
            return false
        }
        stopAll()
        ensureThread()
        previewCallback = onFrame
        activeCameraId = cameraId
        activeRecordAudio = recordAudio

        val chars = runCatching { cameraManager.getCameraCharacteristics(cameraId) }.getOrNull()
        val map = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val yuvSizes = map?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
        val chosen = yuvSizes
            .filter { it.width <= 1920 && it.height <= 1080 }
            .maxByOrNull { it.width * it.height }
            ?: yuvSizes.maxByOrNull { it.width * it.height }
        previewWidth = chosen?.width ?: 1280
        previewHeight = chosen?.height ?: 720

        imageReader = ImageReader.newInstance(previewWidth, previewHeight, ImageFormat.YUV_420_888, 2).apply {
            setOnImageAvailableListener({ reader ->
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                try {
                    processPreviewImage(image)
                } finally {
                    image.close()
                }
            }, bgHandler)
        }

        return try {
            cameraManager.openCamera(
                cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(camera: CameraDevice) {
                        cameraDevice = camera
                        createPreviewSession(camera, recorderSurface = null)
                    }

                    override fun onDisconnected(camera: CameraDevice) {
                        onLog("HDMI/UVC capture card disconnected")
                        stopAll()
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        val msg = "HDMI/UVC camera error ($error)"
                        onLog(msg)
                        _status.value = HdmiCaptureStatus(lastError = msg)
                        stopAll()
                    }
                },
                bgHandler,
            )
            true
        } catch (e: Exception) {
            val msg = "Failed to open HDMI/UVC device: ${e.message}"
            onLog(msg)
            _status.value = HdmiCaptureStatus(lastError = msg)
            false
        }
    }

    fun startRecording(
        codec: AndroidExternalCodec,
        recordAudio: Boolean,
    ): Boolean {
        val camera = cameraDevice ?: run {
            onLog("Start HDMI preview before recording")
            return false
        }
        if (isRecording) return true

        val wantAudio = recordAudio && hasAudioPermission()
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val filename = "RP_HDMI_$timestamp.mp4"

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, filename)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/RP Tether")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: run {
            onLog("Failed to create MediaStore entry for $filename")
            return false
        }
        val pfd = resolver.openFileDescriptor(uri, "w") ?: run {
            resolver.delete(uri, null, null)
            onLog("Failed to open output descriptor for $filename")
            return false
        }

        return try {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                if (wantAudio) {
                    setAudioSource(MediaRecorder.AudioSource.DEFAULT)
                }
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(pfd.fileDescriptor)
                setVideoEncoder(codec.encoder)
                setVideoSize(previewWidth, previewHeight)
                setVideoFrameRate(30)
                setVideoEncodingBitRate(codec.bitrateBps)
                if (wantAudio) {
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioSamplingRate(48_000)
                    setAudioEncodingBitRate(192_000)
                }
                prepare()
            }
            mediaRecorder = recorder
            activePfd = pfd
            activeUri = uri
            activeFilename = filename
            activeCodec = codec
            activeHasAudio = wantAudio
            recordStartMs = System.currentTimeMillis()

            createPreviewSession(camera, recorderSurface = recorder.surface) {
                runCatching {
                    recorder.start()
                    _status.value = _status.value.copy(isRecording = true, lastError = null)
                    onLog("HDMI external REC started [${codec.shortLabel}] → $filename")
                }.onFailure { e ->
                    onLog("MediaRecorder start failed: ${e.message}")
                    cleanupRecorder(deleteEntry = true)
                }
            }
            true
        } catch (e: Exception) {
            onLog("HDMI recorder setup failed: ${e.message}")
            runCatching { pfd.close() }
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }

    fun stopRecording(): HdmiRecordingResult? {
        val recorder = mediaRecorder ?: return null
        val elapsedSec = ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt().coerceAtLeast(1)
        val uri = activeUri
        val filename = activeFilename
        val codec = activeCodec
        val hasAudio = activeHasAudio

        val stoppedOk = runCatching {
            recorder.stop()
            true
        }.getOrElse { e ->
            onLog("HDMI recorder stop warning: ${e.message}")
            false
        }
        cleanupRecorder(deleteEntry = !stoppedOk)
        _status.value = _status.value.copy(isRecording = false)

        // Restore preview-only capture session
        cameraDevice?.let { cam ->
            createPreviewSession(cam, recorderSurface = null)
        }

        return if (stoppedOk && uri != null) {
            val res = HdmiRecordingResult(
                filename = filename,
                uriString = uri.toString(),
                codec = codec,
                durationSec = elapsedSec,
                width = previewWidth,
                height = previewHeight,
                hasAudio = hasAudio,
            )
            onLog("HDMI master saved: $filename (${codec.shortLabel}, ${elapsedSec}s)")
            res
        } else {
            null
        }
    }

    fun stopAll() {
        if (mediaRecorder != null) {
            stopRecording()
        }
        runCatching { captureSession?.close() }
        captureSession = null
        runCatching { cameraDevice?.close() }
        cameraDevice = null
        runCatching { imageReader?.close() }
        imageReader = null
        previewCallback = null
        _status.value = HdmiCaptureStatus()
    }

    fun release() {
        stopAll()
        handlerThread?.quitSafely()
        handlerThread = null
        bgHandler = null
    }

    private fun createPreviewSession(
        camera: CameraDevice,
        recorderSurface: android.view.Surface?,
        onConfigured: (() -> Unit)? = null,
    ) {
        val readerSurface = imageReader?.surface ?: return
        val targets = buildList {
            add(readerSurface)
            if (recorderSurface != null) add(recorderSurface)
        }
        runCatching {
            val template = if (recorderSurface != null) CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW
            val builder = camera.createCaptureRequest(template).apply {
                targets.forEach { addTarget(it) }
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            }
            @Suppress("DEPRECATION")
            camera.createCaptureSession(
                targets,
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(session: CameraCaptureSession) {
                        captureSession = session
                        runCatching {
                            session.setRepeatingRequest(builder.build(), null, bgHandler)
                            _status.value = _status.value.copy(
                                isPreviewing = true,
                                activeCameraId = activeCameraId,
                                width = previewWidth,
                                height = previewHeight,
                                lastError = null,
                            )
                            onConfigured?.invoke()
                        }.onFailure { e ->
                            onLog("Capture repeating request error: ${e.message}")
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        val msg = "HDMI/UVC session configuration failed"
                        onLog(msg)
                        _status.value = _status.value.copy(lastError = msg)
                    }
                },
                bgHandler,
            )
        }.onFailure { e ->
            onLog("createCaptureSession error: ${e.message}")
        }
    }

    private fun cleanupRecorder(deleteEntry: Boolean) {
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { activePfd?.close() }
        activePfd = null
        val uri = activeUri
        activeUri = null
        if (uri != null) {
            if (deleteEntry) {
                runCatching { context.contentResolver.delete(uri, null, null) }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply {
                    put(MediaStore.Video.Media.IS_PENDING, 0)
                }
                runCatching { context.contentResolver.update(uri, done, null, null) }
            }
        }
    }

    private fun ensureThread() {
        if (handlerThread == null) {
            val t = HandlerThread("hdmi-uvc-capture").apply { start() }
            handlerThread = t
            bgHandler = Handler(t.looper)
        }
    }

    private fun processPreviewImage(image: Image) {
        val now = System.currentTimeMillis()
        if (now - lastFrameDispatchMs < 38L) return
        lastFrameDispatchMs = now

        if (fpsWindowStartMs == 0L) fpsWindowStartMs = now
        frameCount++
        val elapsed = now - fpsWindowStartMs
        if (elapsed >= 1000L) {
            currentFps = (frameCount * 1000f) / elapsed
            frameCount = 0
            fpsWindowStartMs = now
        }

        val nv21 = yuv420ToNv21(image) ?: return
        val out = ByteArrayOutputStream()
        val yuv = YuvImage(nv21, ImageFormat.NV21, image.width, image.height, null)
        yuv.compressToJpeg(Rect(0, 0, image.width, image.height), 72, out)
        val jpeg = out.toByteArray()
        val opts = BitmapFactory.Options().apply {
            inSampleSize = if (image.width > 1280) 2 else 1
        }
        val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, opts) ?: return
        _status.value = _status.value.copy(previewFps = currentFps)
        previewCallback?.invoke(bmp, currentFps)
    }

    private fun yuv420ToNv21(image: Image): ByteArray? {
        if (image.planes.size < 3) return null
        val w = image.width
        val h = image.height
        val nv21 = ByteArray(w * h * 3 / 2)
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        var pos = 0
        for (row in 0 until h) {
            yBuf.position(row * yPlane.rowStride)
            yBuf.get(nv21, pos, w)
            pos += w
        }

        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val chromaH = h / 2
        val chromaW = w / 2
        val uvRowStride = vPlane.rowStride
        val uvPixelStride = vPlane.pixelStride
        for (row in 0 until chromaH) {
            val rowOff = row * uvRowStride
            for (col in 0 until chromaW) {
                val idx = rowOff + col * uvPixelStride
                nv21[pos++] = vBuf.get(idx)
                nv21[pos++] = uBuf.get(idx)
            }
        }
        return nv21
    }
}
