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
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.Image
import android.media.ImageReader
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.provider.MediaStore
import android.util.Range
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
    val mimeType: String,
    val description: String,
) {
    HEVC_MASTER(
        label = "HEVC High-Bitrate (60M .mp4)",
        shortLabel = "HEVC-60M",
        bitrateBps = 60_000_000,
        encoder = MediaRecorder.VideoEncoder.HEVC,
        mimeType = MediaFormat.MIMETYPE_VIDEO_HEVC,
        description = "High-efficiency near-lossless master (auto-caps to phone encoder limit)",
    ),
    H264_MASTER(
        label = "H.264 Ultra (80M .mp4)",
        shortLabel = "H264-80M",
        bitrateBps = 80_000_000,
        encoder = MediaRecorder.VideoEncoder.H264,
        mimeType = MediaFormat.MIMETYPE_VIDEO_AVC,
        description = "Ultra-high bitrate editing master (auto-caps to phone encoder limit)",
    ),
}

enum class StorageHealth { OK, WARN, CRITICAL }

data class ExternalCameraInfo(
    val id: String,
    val label: String,
    val maxWidth: Int,
    val maxHeight: Int,
    val isExternal: Boolean,
)

data class UsbAudioInputInfo(
    val available: Boolean = false,
    val label: String = "",
    val deviceId: Int = -1,
)

data class StorageStatus(
    val freeBytes: Long = 0L,
    val freeGb: Float = 0f,
    val estimatedMinutesLeft: Int = 0,
    val health: StorageHealth = StorageHealth.OK,
)

data class HdmiRecordingResult(
    val filename: String,
    val uriString: String,
    val codec: AndroidExternalCodec,
    val durationSec: Int,
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrateMbps: Int,
    val hasAudio: Boolean,
    val usedUsbAudio: Boolean,
)

data class HdmiCaptureStatus(
    val isPreviewing: Boolean = false,
    val isRecording: Boolean = false,
    val isStartingRecording: Boolean = false,
    val activeCameraId: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val targetFps: Int = 30,
    val negotiatedBitrateMbps: Int = 0,
    val previewFps: Float = 0f,
    val hasUsbAudioInput: Boolean = false,
    val usbAudioLabel: String = "",
    val lastError: String? = null,
    val errorTick: Int = 0,
)

/**
 * Pure-JVM helpers for safe bitrate fallback, FPS matching, and storage math.
 */
object HdmiCaptureHelpers {
    val SUPPORTED_FPS_OPTIONS = listOf(24, 25, 30, 60)

    private val FALLBACK_TIERS_BPS = listOf(
        80_000_000,
        60_000_000,
        50_000_000,
        40_000_000,
        35_000_000,
        25_000_000,
        20_000_000,
        15_000_000,
        10_000_000,
    )

    fun pickBitrateBps(requestedBps: Int, supportedMaxBps: Int?): Int {
        val safeReq = requestedBps.coerceAtLeast(10_000_000)
        if (supportedMaxBps == null || supportedMaxBps <= 0) return safeReq
        if (safeReq <= supportedMaxBps) return safeReq
        val capped = FALLBACK_TIERS_BPS.firstOrNull { it <= supportedMaxBps && it <= safeReq }
        return capped ?: supportedMaxBps.coerceAtLeast(2_000_000)
    }

    fun pickClosestFpsPair(targetFps: Int, availablePairs: List<Pair<Int, Int>>): Pair<Int, Int>? {
        if (availablePairs.isEmpty()) return null
        // Prefer exact fixed range (target, target)
        availablePairs.firstOrNull { it.first == targetFps && it.second == targetFps }?.let { return it }
        // Next prefer range whose max matches target exactly with highest min
        val exactMax = availablePairs.filter { it.second == targetFps }
        if (exactMax.isNotEmpty()) {
            return exactMax.maxByOrNull { it.first }
        }
        // Otherwise pick closest upper bound to targetFps, preferring narrower range
        return availablePairs.minByOrNull { (lo, hi) ->
            kotlin.math.abs(hi - targetFps) * 100 + kotlin.math.abs(hi - lo)
        }
    }

    fun estimateRemainingMinutes(
        freeBytes: Long,
        videoBitrateBps: Int,
        hasAudio: Boolean,
        safetyMarginBytes: Long = 512L * 1024L * 1024L,
    ): Int {
        val usableBytes = (freeBytes - safetyMarginBytes).coerceAtLeast(0L)
        if (usableBytes == 0L || videoBitrateBps <= 0) return 0
        val totalBps = videoBitrateBps.toLong() + if (hasAudio) 192_000L else 0L
        val bytesPerSecond = totalBps / 8.0
        if (bytesPerSecond <= 0.0) return 0
        return (usableBytes / (bytesPerSecond * 60.0)).toInt().coerceAtLeast(0)
    }

    fun storageHealthFor(minutesLeft: Int): StorageHealth = when {
        minutesLeft < 5 -> StorageHealth.CRITICAL
        minutesLeft < 15 -> StorageHealth.WARN
        else -> StorageHealth.OK
    }
}

/**
 * Android Camera2 external UVC / HDMI capture card service.
 * - Hotplug detection via CameraManager.AvailabilityCallback
 * - Independent Y/U/V stride handling for broad phone/card compatibility
 * - USB audio input detection + setPreferredDevice (API 28+)
 * - Safe hardware encoder bitrate capping & target FPS matching
 * - Accurate isRecording state reported only after MediaRecorder.start() succeeds
 */
class HdmiUvcCaptureService(
    private val context: Context,
    private val onLog: (String) -> Unit,
) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val _status = MutableStateFlow(HdmiCaptureStatus())
    val status: StateFlow<HdmiCaptureStatus> = _status.asStateFlow()

    private var handlerThread: HandlerThread? = null
    private var bgHandler: Handler? = null
    private var availabilityCallback: CameraManager.AvailabilityCallback? = null
    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var imageReader: ImageReader? = null
    private var mediaRecorder: MediaRecorder? = null
    private var activePfd: ParcelFileDescriptor? = null
    private var activeUri: Uri? = null
    private var activeFilename: String = ""
    private var activeCodec: AndroidExternalCodec = AndroidExternalCodec.HEVC_MASTER
    private var activeHasAudio: Boolean = false
    private var activeUsedUsbAudio: Boolean = false
    private var activeTargetFps: Int = 30
    private var activeNegotiatedBitrateMbps: Int = 0
    private var activeFpsRange: Range<Int>? = null
    private var recordStartMs: Long = 0L
    private var previewWidth: Int = 1280
    private var previewHeight: Int = 720
    private var activeCameraId: String? = null
    private var lastFrameDispatchMs: Long = 0L
    private var frameCount = 0
    private var fpsWindowStartMs = 0L
    private var currentFps = 0f
    private var previewCallback: ((Bitmap, Float) -> Unit)? = null
    private var errorSeq = 0

    val isPreviewing: Boolean get() = _status.value.isPreviewing
    val isRecording: Boolean get() = _status.value.isRecording

    fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun registerHotplugCallback(onChanged: (List<ExternalCameraInfo>) -> Unit) {
        if (availabilityCallback != null) return
        ensureThread()
        val cb = object : CameraManager.AvailabilityCallback() {
            override fun onCameraAvailable(cameraId: String) {
                refreshAudioInfo()
                onChanged(discoverExternalCameras())
            }

            override fun onCameraUnavailable(cameraId: String) {
                refreshAudioInfo()
                onChanged(discoverExternalCameras())
            }
        }
        availabilityCallback = cb
        runCatching { cameraManager.registerAvailabilityCallback(cb, bgHandler) }
            .onFailure { onLog("Hotplug callback unavailable: ${it.message}") }
        refreshAudioInfo()
    }

    fun detectUsbAudioInput(): UsbAudioInputInfo {
        val am = audioManager ?: return UsbAudioInputInfo()
        return runCatching {
            val inputs = am.getDevices(AudioManager.GET_DEVICES_INPUTS)
            val usb = inputs.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
            }
            if (usb != null) {
                UsbAudioInputInfo(
                    available = true,
                    label = usb.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB Audio Input",
                    deviceId = usb.id,
                )
            } else {
                UsbAudioInputInfo()
            }
        }.getOrDefault(UsbAudioInputInfo())
    }

    private fun findUsbAudioDevice(): AudioDeviceInfo? {
        val am = audioManager ?: return null
        return runCatching {
            am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull {
                it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
            }
        }.getOrNull()
    }

    private fun refreshAudioInfo() {
        val usb = detectUsbAudioInput()
        _status.value = _status.value.copy(
            hasUsbAudioInput = usb.available,
            usbAudioLabel = usb.label,
        )
    }

    fun queryStorageStatus(codec: AndroidExternalCodec, hasAudio: Boolean): StorageStatus {
        return runCatching {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                ?: context.filesDir
            val stat = StatFs(dir.absolutePath)
            val freeBytes = stat.availableBytes
            val freeGb = freeBytes / (1024f * 1024f * 1024f)
            val effectiveBps = resolveBitrateBps(codec)
            val mins = HdmiCaptureHelpers.estimateRemainingMinutes(freeBytes, effectiveBps, hasAudio)
            StorageStatus(
                freeBytes = freeBytes,
                freeGb = freeGb,
                estimatedMinutesLeft = mins,
                health = HdmiCaptureHelpers.storageHealthFor(mins),
            )
        }.getOrDefault(StorageStatus())
    }

    fun resolveBitrateBps(codec: AndroidExternalCodec): Int {
        val maxBps = runCatching {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos
                .filter { it.isEncoder && it.supportedTypes.any { t -> t.equals(codec.mimeType, ignoreCase = true) } }
                .mapNotNull { info ->
                    runCatching {
                        info.getCapabilitiesForType(codec.mimeType)
                            ?.videoCapabilities
                            ?.bitrateRange
                            ?.upper
                    }.getOrNull()
                }
                .maxOrNull()
        }.getOrNull()
        return HdmiCaptureHelpers.pickBitrateBps(codec.bitrateBps, maxBps)
    }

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
                    "HDMI/UVC Card ($id)"
                } else {
                    val side = if (facing == CameraCharacteristics.LENS_FACING_BACK) "Back" else "Front"
                    "Camera $id ($side • Test only)"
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
        targetFps: Int,
        onFrame: (Bitmap, Float) -> Unit,
    ): Boolean {
        if (!hasCameraPermission()) {
            emitError("Camera permission required to open HDMI/UVC capture card.")
            return false
        }
        stopAll()
        ensureThread()
        refreshAudioInfo()
        previewCallback = onFrame
        activeCameraId = cameraId
        activeTargetFps = targetFps.coerceIn(24, 60)

        val chars = runCatching { cameraManager.getCameraCharacteristics(cameraId) }.getOrNull()
        val map = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val yuvSizes = map?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
        val chosen = yuvSizes
            .filter { it.width <= 1920 && it.height <= 1080 }
            .maxByOrNull { it.width * it.height }
            ?: yuvSizes.maxByOrNull { it.width * it.height }
        previewWidth = chosen?.width ?: 1280
        previewHeight = chosen?.height ?: 720

        val ranges = chars?.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty()
        val bestPair = HdmiCaptureHelpers.pickClosestFpsPair(
            activeTargetFps,
            ranges.map { it.lower to it.upper },
        )
        activeFpsRange = bestPair?.let { Range(it.first, it.second) }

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
                        emitError("HDMI/UVC capture card disconnected")
                        stopAll()
                    }

                    override fun onError(camera: CameraDevice, error: Int) {
                        emitError("HDMI/UVC camera error ($error)")
                        stopAll()
                    }
                },
                bgHandler,
            )
            true
        } catch (e: Exception) {
            emitError("Failed to open HDMI/UVC device: ${e.message}")
            false
        }
    }

    fun startRecording(
        codec: AndroidExternalCodec,
        recordAudio: Boolean,
        targetFps: Int,
    ): Boolean {
        val camera = cameraDevice ?: run {
            emitError("Start HDMI preview before recording")
            return false
        }
        if (isRecording || _status.value.isStartingRecording) return true

        val wantAudio = recordAudio && hasAudioPermission()
        val usbAudioDev = if (wantAudio) findUsbAudioDevice() else null
        val negotiatedBps = resolveBitrateBps(codec)
        val negotiatedMbps = (negotiatedBps / 1_000_000).coerceAtLeast(1)
        val fps = targetFps.coerceIn(24, 60)

        if (negotiatedBps < codec.bitrateBps) {
            onLog("Encoder capped ${codec.shortLabel} to ${negotiatedMbps}M on this device")
        }
        if (wantAudio) {
            onLog(
                if (usbAudioDev != null) "HDMI audio routed from USB input: ${usbAudioDev.productName}"
                else "No USB audio input detected — falling back to phone microphone"
            )
        }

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
            emitError("Failed to create MediaStore entry for $filename")
            return false
        }
        val pfd = resolver.openFileDescriptor(uri, "w") ?: run {
            resolver.delete(uri, null, null)
            emitError("Failed to open output descriptor for $filename")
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
                    setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
                }
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(pfd.fileDescriptor)
                setVideoEncoder(codec.encoder)
                setVideoSize(previewWidth, previewHeight)
                setVideoFrameRate(fps)
                setVideoEncodingBitRate(negotiatedBps)
                if (wantAudio) {
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioSamplingRate(48_000)
                    setAudioEncodingBitRate(192_000)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && usbAudioDev != null) {
                        setPreferredDevice(usbAudioDev)
                    }
                }
                prepare()
            }
            mediaRecorder = recorder
            activePfd = pfd
            activeUri = uri
            activeFilename = filename
            activeCodec = codec
            activeHasAudio = wantAudio
            activeUsedUsbAudio = usbAudioDev != null
            activeTargetFps = fps
            activeNegotiatedBitrateMbps = negotiatedMbps
            _status.value = _status.value.copy(
                isStartingRecording = true,
                negotiatedBitrateMbps = negotiatedMbps,
                targetFps = fps,
                lastError = null,
            )

            createPreviewSession(
                camera = camera,
                recorderSurface = recorder.surface,
                onConfigured = {
                    runCatching {
                        recorder.start()
                        recordStartMs = System.currentTimeMillis()
                        _status.value = _status.value.copy(
                            isStartingRecording = false,
                            isRecording = true,
                            lastError = null,
                        )
                        onLog(
                            "HDMI external REC started [${codec.shortLabel} @ ${negotiatedMbps}M/${fps}p" +
                                (if (activeUsedUsbAudio) " • USB Audio" else if (wantAudio) " • Phone Mic" else "") +
                                "] → $filename"
                        )
                    }.onFailure { e ->
                        cleanupRecorder(deleteEntry = true)
                        emitError("MediaRecorder start failed: ${e.message}")
                        cameraDevice?.let { createPreviewSession(it, recorderSurface = null) }
                    }
                },
                onFailed = { msg ->
                    cleanupRecorder(deleteEntry = true)
                    emitError(msg)
                    cameraDevice?.let { createPreviewSession(it, recorderSurface = null) }
                },
            )
            true
        } catch (e: Exception) {
            runCatching { pfd.close() }
            runCatching { resolver.delete(uri, null, null) }
            _status.value = _status.value.copy(isStartingRecording = false, isRecording = false)
            emitError("HDMI recorder setup failed: ${e.message}")
            false
        }
    }

    fun stopRecording(): HdmiRecordingResult? {
        val recorder = mediaRecorder ?: run {
            _status.value = _status.value.copy(isRecording = false, isStartingRecording = false)
            return null
        }
        val wasRecording = _status.value.isRecording
        val elapsedSec = if (recordStartMs > 0L) {
            ((System.currentTimeMillis() - recordStartMs) / 1000L).toInt().coerceAtLeast(1)
        } else 0
        val uri = activeUri
        val filename = activeFilename
        val codec = activeCodec
        val hasAudio = activeHasAudio
        val usedUsbAudio = activeUsedUsbAudio
        val fps = activeTargetFps
        val mbps = activeNegotiatedBitrateMbps

        val stoppedOk = if (wasRecording) {
            runCatching {
                recorder.stop()
                true
            }.getOrElse { e ->
                onLog("HDMI recorder stop warning: ${e.message}")
                false
            }
        } else {
            false
        }
        cleanupRecorder(deleteEntry = !stoppedOk)
        recordStartMs = 0L
        _status.value = _status.value.copy(isRecording = false, isStartingRecording = false)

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
                fps = fps,
                bitrateMbps = mbps,
                hasAudio = hasAudio,
                usedUsbAudio = usedUsbAudio,
            )
            onLog("HDMI master saved: $filename (${codec.shortLabel} @ ${mbps}M/${fps}p, ${elapsedSec}s)")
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
        val usb = detectUsbAudioInput()
        _status.value = HdmiCaptureStatus(
            hasUsbAudioInput = usb.available,
            usbAudioLabel = usb.label,
        )
    }

    fun release() {
        availabilityCallback?.let { cb ->
            runCatching { cameraManager.unregisterAvailabilityCallback(cb) }
        }
        availabilityCallback = null
        stopAll()
        handlerThread?.quitSafely()
        handlerThread = null
        bgHandler = null
    }

    private fun emitError(msg: String) {
        errorSeq++
        onLog(msg)
        _status.value = _status.value.copy(
            isStartingRecording = false,
            lastError = msg,
            errorTick = errorSeq,
        )
    }

    private fun createPreviewSession(
        camera: CameraDevice,
        recorderSurface: android.view.Surface?,
        onConfigured: (() -> Unit)? = null,
        onFailed: ((String) -> Unit)? = null,
    ) {
        val readerSurface = imageReader?.surface ?: run {
            onFailed?.invoke("Preview surface unavailable")
            return
        }
        val targets = buildList {
            add(readerSurface)
            if (recorderSurface != null) add(recorderSurface)
        }
        runCatching {
            val template = if (recorderSurface != null) CameraDevice.TEMPLATE_RECORD else CameraDevice.TEMPLATE_PREVIEW
            val builder = camera.createCaptureRequest(template).apply {
                targets.forEach { addTarget(it) }
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                activeFpsRange?.let { set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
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
                                targetFps = activeTargetFps,
                                lastError = null,
                            )
                            onConfigured?.invoke()
                        }.onFailure { e ->
                            val msg = "Capture repeating request error: ${e.message}"
                            onFailed?.invoke(msg) ?: emitError(msg)
                        }
                    }

                    override fun onConfigureFailed(session: CameraCaptureSession) {
                        val msg = "HDMI/UVC session configuration failed"
                        onFailed?.invoke(msg) ?: emitError(msg)
                    }
                },
                bgHandler,
            )
        }.onFailure { e ->
            val msg = "createCaptureSession error: ${e.message}"
            onFailed?.invoke(msg) ?: emitError(msg)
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

    /**
     * Converts YUV_420_888 to tightly-packed NV21 respecting independent Y, U, and V
     * rowStride/pixelStride values and buffer limits.
     */
    private fun yuv420ToNv21(image: Image): ByteArray? {
        if (image.planes.size < 3) return null
        val w = image.width
        val h = image.height
        val nv21 = ByteArray(w * h + 2 * ((w + 1) / 2) * ((h + 1) / 2))

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuf = yPlane.buffer
        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val yLimit = yBuf.limit()
        var pos = 0
        for (row in 0 until h) {
            val rowStart = row * yRowStride
            if (yPixelStride == 1 && rowStart + w <= yLimit) {
                yBuf.position(rowStart)
                yBuf.get(nv21, pos, w)
                pos += w
            } else {
                for (col in 0 until w) {
                    val idx = rowStart + col * yPixelStride
                    nv21[pos++] = if (idx < yLimit) yBuf.get(idx) else 0
                }
            }
        }

        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val uLimit = uBuf.limit()
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride
        val vLimit = vBuf.limit()

        val chromaH = h / 2
        val chromaW = w / 2
        for (row in 0 until chromaH) {
            val uRowOff = row * uRowStride
            val vRowOff = row * vRowStride
            for (col in 0 until chromaW) {
                val vIdx = vRowOff + col * vPixelStride
                val uIdx = uRowOff + col * uPixelStride
                if (pos + 1 < nv21.size) {
                    nv21[pos++] = if (vIdx < vLimit) vBuf.get(vIdx) else 128.toByte()
                    nv21[pos++] = if (uIdx < uLimit) uBuf.get(uIdx) else 128.toByte()
                }
            }
        }
        return nv21
    }
}
