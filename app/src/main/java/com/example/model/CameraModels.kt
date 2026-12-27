package com.example.model

import android.graphics.Bitmap
import com.example.usb.CanonEosConstants
import com.example.usb.DetectedUsbDevice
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

data class CameraGalleryItem(
    val objectHandle: Int,
    val filename: String,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val captureDate: String,
    val mediaKind: MediaKind,
    val thumbnail: Bitmap? = null,
    val isDownloading: Boolean = false,
    val savedToDevice: Boolean = false,
) {
    val fileSizeLabel: String
        get() = when {
            fileSizeBytes >= 1024 * 1024 -> String.format("%.1f MB", fileSizeBytes / (1024f * 1024f))
            fileSizeBytes >= 1024 -> "${fileSizeBytes / 1024} KB"
            else -> "$fileSizeBytes B"
        }
}

data class CameraParameters(
    val apertureCode: Int = 0x20,      // f/2.8
    val shutterCode: Int = 0x70,       // 1/125
    val isoCode: Int = 0x58,           // ISO 400
    val evCode: Int = 0x00,            // 0.0
    val whiteBalanceCode: Int = 0x00,  // AWB
    val driveModeCode: Int = 0x00,     // Single
    val meteringModeCode: Int = 0x03,  // Evaluative
    val afModeCode: Int = 0x00,        // One-Shot
    val shootingModeCode: Int = 0x03,  // M
    val batteryPercent: Int? = null,
    val availableShots: Int? = null,
    val availableApertures: List<Int> = emptyList(),
    val availableShutters: List<Int> = emptyList(),
    val availableIsos: List<Int> = emptyList(),
) {
    val apertureLabel: String get() = CanonEosConstants.formatAperture(apertureCode)
    val shutterLabel: String get() = CanonEosConstants.formatShutter(shutterCode)
    val isoLabel: String get() = CanonEosConstants.formatIso(isoCode)
    val evLabel: String get() = CanonEosConstants.formatExposureComp(evCode)
    val wbLabel: String get() = CanonEosConstants.formatWhiteBalance(whiteBalanceCode)
    val driveLabel: String get() = CanonEosConstants.formatDriveMode(driveModeCode)
    val meteringLabel: String get() = CanonEosConstants.formatMeteringMode(meteringModeCode)
    val afLabel: String get() = CanonEosConstants.formatAfMode(afModeCode)
    val shootingModeLabel: String get() = CanonEosConstants.formatShootingMode(shootingModeCode)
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
    val recordingElapsedSec: Int = 0,
    val liveViewFps: Float = 0f,
    val liveViewFrameSizeKb: Int = 0,
    val liveViewZoom: Int = 1,
    val afReticleX: Float = 0.5f,
    val afReticleY: Float = 0.5f,
    val afConfirmed: Boolean? = null,
    val isHalfPressed: Boolean = false,
    val isRecordingVideo: Boolean = false,
    val isRecordingProxy: Boolean = false,
    val proxyElapsedSec: Int = 0,
    val proxyFrameCount: Int = 0,
    val lastProxyRecording: com.example.cinema.ProxyRecordingResult? = null,
    val isCapturing: Boolean = false,
    val shutterFlashTick: Int = 0,
    val activeDial: ActiveDial = ActiveDial.NONE,
    val galleryItems: List<CameraGalleryItem> = emptyList(),
    val galleryLoading: Boolean = false,
    val galleryFilter: GalleryFilter = GalleryFilter.ALL,
    val selectedGalleryItem: CameraGalleryItem? = null,
    val intervalometer: IntervalometerState = IntervalometerState(),
    val protocolLogs: List<LogEntry> = emptyList(),
    val statusBanner: String? = null,
    val hdmiDevices: List<com.example.cinema.ExternalCameraInfo> = emptyList(),
    val hdmiCaptureActive: Boolean = false,
    val hdmiRecordingActive: Boolean = false,
    val hdmiRecordingElapsedSec: Int = 0,
    val hdmiLastRecording: com.example.cinema.HdmiRecordingResult? = null,
    val hdmiError: String? = null,
) {
    val isConnected: Boolean
        get() = connectionStatus is ConnectionStatus.Connected
}
