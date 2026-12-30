package com.example.model

import android.graphics.Bitmap
import com.example.usb.CanonCameraProfile
import com.example.usb.CanonCameraProfiles
import com.example.usb.CanonEosConstants
import com.example.usb.CanonRuntimeCapabilities
import com.example.usb.DetectedUsbDevice
import com.example.usb.EosRpDialMode
import com.example.usb.HistogramData

enum class AppDestination(val label: String) {
    MONITOR("Monitor"),
    GALLERY("Gallery"),
    TIMER("Timer"),
    LINK("USB Link"),
}

sealed interface ConnectionStatus {
    data object Disconnected : ConnectionStatus
    data class PermissionPending(val deviceName: String) : ConnectionStatus
    data class Connecting(val deviceName: String) : ConnectionStatus
    data class Connected(
        val model: String,
        val manufacturer: String,
        val firmware: String,
        val serialNumber: String,
        val profile: CanonCameraProfile = CanonCameraProfiles.GENERIC_CANON,
        val runtimeCaps: CanonRuntimeCapabilities = CanonRuntimeCapabilities(profile),
    ) : ConnectionStatus
    data class Error(val message: String) : ConnectionStatus
}

enum class ActiveDial {
    NONE,
    APERTURE,
    SHUTTER,
    ISO,
    EV,
    WB,
    FOCUS,
    QUICK,
    LUT,
    CINEMA,
}

enum class MediaKind(val label: String) {
    JPEG("JPEG"),
    RAW("RAW"),
    VIDEO("Video"),
}

enum class GalleryFilter(val label: String) {
    ALL("All"),
    JPEG("JPEG"),
    RAW("RAW"),
    VIDEO("Video"),
}

enum class GallerySource(val label: String) {
    SD_CARD("SD Card"),
    RECORDED("Clips & Saved"),
}

enum class QuickSettingsTab(val label: String) {
    PHOTO("Photo"),
    VIDEO("Video"),
    COLOR("Color"),
    FOCUS("Focus"),
    CAMERA("Camera");

    companion object {
        fun tabsFor(isVideoMode: Boolean): List<QuickSettingsTab> = if (isVideoMode) {
            listOf(VIDEO, COLOR, FOCUS, CAMERA)
        } else {
            listOf(PHOTO, COLOR, FOCUS, CAMERA)
        }
    }
}

data class CameraGalleryItem(
    val objectHandle: Int,
    val filename: String,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val captureDate: String,
    val mediaKind: MediaKind,
    val thumbnail: Bitmap? = null,
    val fullPreview: Bitmap? = null,
    val isLoadingPreview: Boolean = false,
    val localVideoUri: String? = null,
    val isDownloading: Boolean = false,
    val downloadProgress: Int = 0,
    val savedToDevice: Boolean = false,
) {
    val fileSizeLabel: String
        get() = when {
            fileSizeBytes >= 1024 * 1024 -> String.format("%.1f MB", fileSizeBytes / (1024f * 1024f))
            fileSizeBytes >= 1024 -> "${fileSizeBytes / 1024} KB"
            else -> "$fileSizeBytes B"
        }
}

data class LocalMediaItem(
    val uriString: String,
    val filename: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val thumbnail: Bitmap? = null,
) {
    val sizeLabel: String
        get() = when {
            sizeBytes >= 1024 * 1024 -> String.format("%.1f MB", sizeBytes / (1024f * 1024f))
            sizeBytes >= 1024 -> "${sizeBytes / 1024} KB"
            else -> "$sizeBytes B"
        }

    val durationLabel: String
        get() {
            val totalSec = (durationMs / 1000L).toInt().coerceAtLeast(0)
            val m = totalSec / 60
            val s = totalSec % 60
            return String.format("%02d:%02d", m, s)
        }
}

data class CameraParameters(
    val apertureCode: Int = 0x20,      // f/2.8
    val shutterCode: Int = 0x70,       // 1/125
    val isoCode: Int = 0x58,           // ISO 400
    val evCode: Int = 0x00,            // 0.0
    val whiteBalanceCode: Int = 0x00,  // AWB
    val colorTempKelvin: Int = 5200,   // 5200K
    val wbShiftAb: Int = 0,            // -9..+9
    val wbShiftGm: Int = 0,            // -9..+9
    val pictureStyleCode: Int = 0x81,  // Standard
    val colorSpaceCode: Int = 0x01,    // sRGB
    val imageFormatCode: Int = 0x03FF, // L Fine (libgphoto2 EOS ImageFormat)
    val movieParamCode: Int = 0x0201,  // 1080 24p (legacy fallback)
    val movieSoundCode: Int = 0x00,    // Auto
    val aspectRatioCode: Int = 0x00,   // 3:2
    val highIsoNrCode: Int = 0x00,     // Standard (Canon 0xD178)
    val autoPowerOffSec: Int = 240,    // 4m
    val dofPreviewOn: Boolean = false,
    val driveModeCode: Int = 0x00,     // Single
    val meteringModeCode: Int = 0x03,  // Evaluative
    val afModeCode: Int = 0x00,        // One-Shot
    val evfAfModeCode: Int = 0x00,     // Face+Track
    val movieServoAfOn: Boolean? = null, // Canon 0xD179 (Movie mode writable AF toggle)
    val continuousAfOn: Boolean? = null, // Canon 0xD1C9 (Photo LV Continuous AF)
    val shootingModeCode: Int = 0x03,  // M
    val dialMode: EosRpDialMode = EosRpDialMode.M,
    val dialDirectionCw: Boolean = true,
    val lastModeRawCode: Int? = null,
    val isMovieStandby: Boolean = false,
    val batteryPercent: Int? = null,
    val availableShots: Int? = null,
    val availableApertures: List<Int> = emptyList(),
    val availableShutters: List<Int> = emptyList(),
    val availableIsos: List<Int> = emptyList(),
    val availablePictureStyles: List<Int> = emptyList(),
    val availableImageFormats: List<Int> = emptyList(),
    val availableMovieParams: List<Int> = emptyList(),
    val movieParam4Options: List<com.example.usb.PtpProtocol.MovieParam4Entry> = emptyList(),
    val movieParam4Current: com.example.usb.PtpProtocol.MovieParam4Entry? = null,
    val movieParam4Tail0: Int = 0,
    val movieParam4Tail1: Int = 0,
    val availableWhiteBalances: List<Int> = emptyList(),
    val availableDriveModes: List<Int> = emptyList(),
    val availableMeteringModes: List<Int> = emptyList(),
    val availableAfModes: List<Int> = emptyList(),
    val availableEvfAfModes: List<Int> = emptyList(),
    val availableAspectRatios: List<Int> = emptyList(),
    val availableHighIsoNrs: List<Int> = emptyList(),
) {
    val apertureLabel: String get() = CanonEosConstants.formatAperture(apertureCode)
    val shutterLabel: String get() = CanonEosConstants.formatShutter(shutterCode)
    val isoLabel: String get() = CanonEosConstants.formatIso(isoCode)
    val evLabel: String get() = CanonEosConstants.formatExposureComp(evCode)
    val wbLabel: String get() = if (whiteBalanceCode == 0x09) "${colorTempKelvin}K" else CanonEosConstants.formatWhiteBalance(whiteBalanceCode)
    val colorTempLabel: String get() = CanonEosConstants.formatColorTemp(colorTempKelvin)
    val pictureStyleLabel: String get() = CanonEosConstants.formatPictureStyle(pictureStyleCode)
    val pictureStyleShortLabel: String get() = CanonEosConstants.formatPictureStyleShort(pictureStyleCode)
    val colorSpaceLabel: String get() = CanonEosConstants.formatColorSpace(colorSpaceCode)
    val imageFormatLabel: String get() = CanonEosConstants.formatImageFormat(imageFormatCode)
    val movieParamLabel: String get() =
        movieParam4Current?.label
            ?: movieParam4Options.find { it.optionCode == movieParamCode }?.label
            ?: CanonEosConstants.formatMovieParam(movieParamCode)
    val movieSoundLabel: String get() = CanonEosConstants.formatMovieSound(movieSoundCode)
    val aspectRatioLabel: String get() = CanonEosConstants.formatAspectRatio(aspectRatioCode)
    val highIsoNrLabel: String get() = CanonEosConstants.formatHighIsoNr(highIsoNrCode)
    val autoPowerOffLabel: String get() = CanonEosConstants.formatAutoPowerOff(autoPowerOffSec)
    val driveLabel: String get() = CanonEosConstants.formatDriveMode(driveModeCode)
    val meteringLabel: String get() = CanonEosConstants.formatMeteringMode(meteringModeCode)
    val afLabel: String get() = CanonEosConstants.formatAfMode(afModeCode)
    val evfAfLabel: String get() = CanonEosConstants.formatEvfAfMode(evfAfModeCode)
    val shootingModeLabel: String get() = dialMode.shortLabel
    val isVideoMode: Boolean get() = dialMode.isVideo || isMovieStandby
    val isManualFocus: Boolean get() = afModeCode == 0x03
}

data class IntervalometerState(
    val initialDelaySec: Int = 2,
    val intervalSec: Int = 5,
    val totalShots: Int = 12,
    val bulbEnabled: Boolean = false,
    val bulbDurationSec: Int = 4,
    val bracketingEnabled: Boolean = false,
    val bracketStepEv: Float = 1.0f,
    val isRunning: Boolean = false,
    val currentShot: Int = 0,
    val countdownSec: Int = 0,
    val phaseLabel: String = "Standby",
)

data class LogEntry(
    val id: Long,
    val timestamp: String,
    val message: String,
)

data class CameraUiState(
    val connectionStatus: ConnectionStatus = ConnectionStatus.Disconnected,
    val detectedDevices: List<DetectedUsbDevice> = emptyList(),
    val params: CameraParameters = CameraParameters(),
    val liveViewActive: Boolean = false,
    val liveViewBitmap: Bitmap? = null,
    val displayBitmap: Bitmap? = null,
    val overlayMaskBitmap: Bitmap? = null,
    val scopeBitmap: Bitmap? = null,
    val histogram: HistogramData = HistogramData(),
    val availableLuts: List<com.example.cinema.CinemaLut> = com.example.cinema.LutEngine.BUILT_IN_LUTS,
    val lutSplitPosition: Float = 0.5f,
    val cleanHudMode: Boolean = false,
    val settingsLocked: Boolean = false,
    val recordingElapsedSec: Int = 0,
    val liveViewFps: Float = 0f,
    val liveViewFrameSizeKb: Int = 0,
    val liveViewZoom: Int = 1,
    val hardwareZoomActive: Boolean = false,
    val previewPanX: Float = 0f,
    val previewPanY: Float = 0f,
    val afReticleX: Float = 0.5f,
    val afReticleY: Float = 0.5f,
    val afConfirmed: Boolean? = null,
    val isHalfPressed: Boolean = false,
    val isRecordingVideo: Boolean = false,
    val isRecordingProxy: Boolean = false,
    val isRecordingUiProxy: Boolean = false,
    val uiRecordPromptTick: Int = 0,
    val proxyElapsedSec: Int = 0,
    val proxyFrameCount: Int = 0,
    val proxyActualFps: Float = 0f,
    val lastProxyRecording: com.example.cinema.ProxyRecordingResult? = null,
    val isLoggingGyro: Boolean = false,
    val gyroSampleCount: Int = 0,
    val gyroCurrentHz: Float = 0f,
    val gyroSensorAvailable: Boolean = true,
    val lastGyroLog: com.example.cinema.GyroLogResult? = null,
    // v2 HDMI / UVC capture card external recording state
    val availableExternalCameras: List<com.example.cinema.ExternalCameraInfo> = emptyList(),
    val hdmiPreviewActive: Boolean = false,
    val isRecordingHdmi: Boolean = false,
    val isStartingHdmiRec: Boolean = false,
    val hdmiElapsedSec: Int = 0,
    val hdmiFps: Float = 0f,
    val hdmiWidth: Int = 0,
    val hdmiHeight: Int = 0,
    val hdmiNegotiatedBitrateMbps: Int = 0,
    val hasUsbAudioInput: Boolean = false,
    val usbAudioLabel: String = "",
    val storageStatus: com.example.cinema.StorageStatus = com.example.cinema.StorageStatus(),
    val hdmiPermissionPromptTick: Int = 0,
    val lastHdmiRecording: com.example.cinema.HdmiRecordingResult? = null,
    val isCapturing: Boolean = false,
    val shutterFlashTick: Int = 0,
    val activeDial: ActiveDial = ActiveDial.NONE,
    val manualFocusLock: Boolean = false,
    val focusWheelSpeed: com.example.usb.FocusWheelSpeed = com.example.usb.FocusWheelSpeed.NORMAL,
    val focusRange: com.example.usb.FocusRangeState = com.example.usb.FocusRangeState(),
    val focusLimitHitTick: Int = 0,
    val quickSettingsTab: QuickSettingsTab = QuickSettingsTab.PHOTO,
    val gallerySource: GallerySource = GallerySource.SD_CARD,
    val galleryItems: List<CameraGalleryItem> = emptyList(),
    val galleryLoading: Boolean = false,
    val galleryFilter: GalleryFilter = GalleryFilter.ALL,
    val selectedGalleryItem: CameraGalleryItem? = null,
    val localMediaItems: List<LocalMediaItem> = emptyList(),
    val localMediaLoading: Boolean = false,
    val selectedLocalMedia: LocalMediaItem? = null,
    val intervalometer: IntervalometerState = IntervalometerState(),
    val protocolLogs: List<LogEntry> = emptyList(),
    val statusBanner: String? = null,
    val activeProfile: CanonCameraProfile = CanonCameraProfiles.GENERIC_CANON,
    val runtimeCapabilities: CanonRuntimeCapabilities = CanonRuntimeCapabilities(CanonCameraProfiles.GENERIC_CANON),
) {
    val isConnected: Boolean
        get() = connectionStatus is ConnectionStatus.Connected

    /** True whenever all autofocus triggers (Touch AF, half-press AF, AF reticle) must be disabled. */
    val isAfDisabled: Boolean
        get() = params.isManualFocus || manualFocusLock || activeDial == ActiveDial.FOCUS

    val displayCameraName: String
        get() = when (val s = connectionStatus) {
            is ConnectionStatus.Connected -> s.model.ifBlank { activeProfile.displayName }
            else -> activeProfile.displayName
        }

    val activeProfileBadge: String
        get() = activeProfile.shortBadge
}

