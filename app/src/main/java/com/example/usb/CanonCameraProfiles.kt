package com.example.usb

/**
 * Broad hardware & PTP protocol generation for Canon EOS cameras.
 * Used to apply sensible defaults and safe fallbacks even for unlisted models.
 */
enum class CanonCameraFamily(val label: String) {
    EOS_R_PRO("EOS R Pro"),
    EOS_R_MODERN("EOS R Series"),
    EOS_RP("EOS RP"),
    EOS_M("EOS M Series"),
    EOS_DSLR_PRO("EOS DSLR Pro"),
    EOS_DSLR_ENTHUSIAST("EOS DSLR Mid"),
    EOS_DSLR_ENTRY("EOS Rebel / Entry"),
    GENERIC_CANON("Canon EOS"),
    GENERIC_PTP("Generic PTP"),
}

/**
 * Static capability profile for a specific Canon EOS camera model (or family fallback).
 * Combined at runtime with live PTP [PtpProtocol.DeviceInfoSummary] and
 * EC_EOS_AVAIL_LIST_CHANGED events to accurately reflect each camera's real
 * limitations and extra features.
 */
data class CanonCameraProfile(
    val id: String,
    val displayName: String,
    val shortBadge: String,
    val family: CanonCameraFamily,
    val knownPids: Set<Int> = emptySet(),
    val modelMatchKeywords: List<String> = emptyList(),
    // Sensor reference coordinate space used for Live View Touch AF & HW zoom position
    val sensorWidthUnits: Int = 6000,
    val sensorHeightUnits: Int = 4000,
    // Exposure envelope (Canon EOS PTP codes)
    val maxShutterCode: Int = 0x98,          // 0x98 = 1/4000, 0xA0 = 1/8000, 0xA8 = 1/16000
    val minNativeIsoCode: Int = 0x48,        // 0x48 = ISO 100
    val maxIsoCode: Int = 0x88,              // 0x88 = 25600, 0x90 = 40000, 0x98 = 51200, 0xA0 = 102400, 0xA8 = 204800
    // Feature & protocol capabilities
    val supportsKelvinWb: Boolean = true,
    val supportsWbShift: Boolean = true,
    val supportsColorSpace: Boolean = true,
    val supportsCompressedRaw: Boolean = false,
    val supportsElectronicShutter: Boolean = false,
    val supportsRemoteMovieSwitch: Boolean = false,
    val supportsMovieHardwareEvfZoom: Boolean = false,
    val supportsTouchAfOpcode: Boolean = true,
    val supportsCLog: Boolean = false,
    val supportsDualPixelAf: Boolean = true,
    val hasIbis: Boolean = false,
    val dualCardSlots: Boolean = false,
    val hasPhysicalFvMode: Boolean = false,
    val preferPcOnlyEvfOutput: Boolean = false,
    // USB / Live View tuning
    val recommendedLiveViewFps: Int = 24,
    val evfPollDelayMs: Long = 12L,
    val propertyWriteBackoffMs: Long = 90L,
    // Physical mode dial sequence (clockwise from Manual M)
    val dialSequence: List<EosRpDialMode> = CanonDialRings.EOS_R_STANDARD,
    // Human-readable UI guidance & badges
    val setupChecklist: List<String> = CanonChecklists.MIRRORLESS_USB,
    val movieDialHint: String = "Switch camera mode to Movie to record video to the SD card",
    val photoDialHint: String = "Switch camera mode to M / Av / Tv / P to shoot stills",
    val limitationNote: String = "",
) {
    /**
     * Builds concise feature/limitation tags for display in the Link screen & Monitor badge.
     */
    fun capabilityTags(): List<String> = buildList {
        add(
            when {
                maxShutterCode >= 0xA8 -> "1/16000s"
                maxShutterCode >= 0xA0 -> "1/8000s"
                else -> "1/4000s"
            }
        )
        add("ISO ${CanonEosConstants.formatIso(maxIsoCode)}")
        if (supportsCompressedRaw) add("C-RAW")
        if (supportsKelvinWb) add("Kelvin WB") else add("No Kelvin")
        if (supportsCLog) add("C-Log")
        if (hasIbis) add("IBIS")
        if (dualCardSlots) add("Dual Card")
        if (supportsRemoteMovieSwitch) add("Remote Movie SW")
        if (supportsMovieHardwareEvfZoom) add("Movie EVF Zoom")
        if (!supportsTouchAfOpcode) add("AF Frame Fallback")
    }
}

/**
 * Runtime-refined capability set combining the static [CanonCameraProfile] with
 * live opcodes/properties advertised by the connected camera's PTP DeviceInfo.
 */
data class CanonRuntimeCapabilities(
    val profile: CanonCameraProfile,
    val detectedFromDeviceInfo: Boolean = false,
    val supportsTouchAfOpcode: Boolean = profile.supportsTouchAfOpcode,
    val supportsLiveAfFrameOpcode: Boolean = true,
    val supportsHardwareEvfZoom: Boolean = true,
    val supportsMovieHardwareEvfZoom: Boolean = profile.supportsMovieHardwareEvfZoom,
    val supportsDriveLens: Boolean = true,
    val supportsRemoteMovieSwitch: Boolean = profile.supportsRemoteMovieSwitch,
    val supportsUiLock: Boolean = true,
    val supportsKeepAlive: Boolean = true,
    val supportsKelvinWb: Boolean = profile.supportsKelvinWb,
    val supportsWbShift: Boolean = profile.supportsWbShift,
    val supportsColorSpace: Boolean = profile.supportsColorSpace,
    val supportsCompressedRaw: Boolean = profile.supportsCompressedRaw,
    val maxShutterCode: Int = profile.maxShutterCode,
    val minIsoCode: Int = profile.minNativeIsoCode,
    val maxIsoCode: Int = profile.maxIsoCode,
    val sensorWidthUnits: Int = profile.sensorWidthUnits,
    val sensorHeightUnits: Int = profile.sensorHeightUnits,
    val recommendedLiveViewFps: Int = profile.recommendedLiveViewFps,
    val optimizationSummary: String = "",
)

/**
 * Canonical physical mode dial sequences across Canon EOS camera families.
 */
object CanonDialRings {
    // EOS RP: M -> B -> C1 -> C2 -> C3 -> Movie -> SCN -> A+ -> Fv -> P -> Tv -> Av
    val EOS_RP = listOf(
        EosRpDialMode.M,
        EosRpDialMode.B,
        EosRpDialMode.C1,
        EosRpDialMode.C2,
        EosRpDialMode.C3,
        EosRpDialMode.MOVIE,
        EosRpDialMode.SCN,
        EosRpDialMode.A_PLUS,
        EosRpDialMode.FV,
        EosRpDialMode.P,
        EosRpDialMode.TV,
        EosRpDialMode.AV,
    )

    // Modern EOS R / R5 / R6 / R6 II / R7 / R8 / R10 / R50 / R100
    val EOS_R_STANDARD = listOf(
        EosRpDialMode.M,
        EosRpDialMode.B,
        EosRpDialMode.C1,
        EosRpDialMode.C2,
        EosRpDialMode.C3,
        EosRpDialMode.MOVIE,
        EosRpDialMode.A_PLUS,
        EosRpDialMode.SCN,
        EosRpDialMode.FV,
        EosRpDialMode.P,
        EosRpDialMode.TV,
        EosRpDialMode.AV,
    )

    // EOS M series (M50 / M50 II / M6 II / M200 / M5 / M6)
    val EOS_M = listOf(
        EosRpDialMode.M,
        EosRpDialMode.B,
        EosRpDialMode.C1,
        EosRpDialMode.C2,
        EosRpDialMode.MOVIE,
        EosRpDialMode.SCN,
        EosRpDialMode.A_PLUS,
        EosRpDialMode.P,
        EosRpDialMode.TV,
        EosRpDialMode.AV,
    )

    // Pro / Enthusiast DSLRs (5D, 6D, 7D, 90D, 80D, 70D, 1DX)
    val EOS_DSLR = listOf(
        EosRpDialMode.M,
        EosRpDialMode.B,
        EosRpDialMode.C1,
        EosRpDialMode.C2,
        EosRpDialMode.C3,
        EosRpDialMode.A_PLUS,
        EosRpDialMode.P,
        EosRpDialMode.TV,
        EosRpDialMode.AV,
        EosRpDialMode.MOVIE,
    )

    // Entry Rebel / Kiss / xxxD / xxxxD DSLRs
    val EOS_REBEL = listOf(
        EosRpDialMode.M,
        EosRpDialMode.AV,
        EosRpDialMode.TV,
        EosRpDialMode.P,
        EosRpDialMode.A_PLUS,
        EosRpDialMode.SCN,
        EosRpDialMode.MOVIE,
    )
}

object CanonChecklists {
    val MIRRORLESS_USB = listOf(
        "Turn off Wi-Fi / Bluetooth in the camera wireless menu (USB tethering is blocked when wireless is active).",
        "Use a USB-C data-rated cable — charge-only cables will not enumerate on Android USB Host.",
        "If prompted for USB mode on camera, choose Remote / PC Connection / Photo Import (not Webcam).",
        "Approve Android's USB permission dialog to open the Canon EOS PTP session.",
    )

    val EOS_R_USB_APP_MODE = listOf(
        "Set camera USB connection app menu to 'Photo Import / Remote Control' (disable UVC Webcam mode).",
        "Turn off Wi-Fi / Bluetooth before connecting via USB-C.",
        "Use a USB 3.x / 5Gbps+ data cable for smoother 30fps Live View and fast RAW transfers.",
        "Approve Android's USB permission dialog to start tethered control.",
    )

    val EOS_DSLR_USB = listOf(
        "Use a USB OTG adapter with a data-rated Mini-USB / Micro-USB cable (EOS DSLRs run USB 2.0/3.0).",
        "Turn off built-in Wi-Fi / NFC in the camera menu so PTP remote commands are allowed.",
        "Enable Live View on camera or let the app start EVF automatically after connecting.",
        "Switch camera dial to M, Av, Tv, or P (or flip the Live View Photo/Movie lever for video).",
    )
}

/**
 * Registry of compatible Canon EOS camera profiles with automatic detection
 * by USB VID/PID and PTP DeviceInfo model strings, plus runtime refinement from
 * live PTP DeviceInfo opcodes/properties.
 */
object CanonCameraProfiles {

    // -------------------------------------------------------------------------
    // EOS R Series (Full-Frame & APS-C Mirrorless)
    // -------------------------------------------------------------------------

    val EOS_R1 = CanonCameraProfile(
        id = "eos_r1",
        displayName = "Canon EOS R1",
        shortBadge = "EOS R1",
        family = CanonCameraFamily.EOS_R_PRO,
        knownPids = setOf(0x331B),
        modelMatchKeywords = listOf("EOS R1"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0xA8, // 1/16000+ (capped nicely in list)
        maxIsoCode = 0xA8,     // ISO 204800
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = true,
        supportsCLog = true,
        hasIbis = true,
        dualCardSlots = true,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 30,
        evfPollDelayMs = 8L,
        propertyWriteBackoffMs = 60L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        limitationNote = "Flagship DIGIC Accelerator/X: 30fps EVF, remote Movie switch, C-Log2 & dual cards enabled.",
    )

    val EOS_R3 = CanonCameraProfile(
        id = "eos_r3",
        displayName = "Canon EOS R3",
        shortBadge = "EOS R3",
        family = CanonCameraFamily.EOS_R_PRO,
        knownPids = setOf(0x32F8),
        modelMatchKeywords = listOf("EOS R3"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0xA8,
        maxIsoCode = 0xA8,
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = true,
        supportsCLog = true,
        hasIbis = true,
        dualCardSlots = true,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 30,
        evfPollDelayMs = 8L,
        propertyWriteBackoffMs = 65L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        limitationNote = "Pro stacked-sensor body: 30fps EVF, remote Photo/Movie switch & high-ISO envelope enabled.",
    )

    val EOS_R5_MARK_II = CanonCameraProfile(
        id = "eos_r5_mk2",
        displayName = "Canon EOS R5 Mark II",
        shortBadge = "EOS R5 II",
        family = CanonCameraFamily.EOS_R_PRO,
        knownPids = setOf(0x331C),
        modelMatchKeywords = listOf("EOS R5 MARK II", "EOS R5MK2", "EOS R5 II"),
        sensorWidthUnits = 8192,
        sensorHeightUnits = 5464,
        maxShutterCode = 0xA8,
        maxIsoCode = 0xA0,
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = true,
        supportsCLog = true,
        hasIbis = true,
        dualCardSlots = true,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 30,
        evfPollDelayMs = 8L,
        propertyWriteBackoffMs = 65L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        limitationNote = "45MP sensor coordinate map (8192x5464), 30fps EVF & remote Movie switch enabled.",
    )

    val EOS_R5_C = CanonCameraProfile(
        id = "eos_r5_c",
        displayName = "Canon EOS R5 C",
        shortBadge = "EOS R5 C",
        family = CanonCameraFamily.EOS_R_PRO,
        knownPids = setOf(0x32FE),
        modelMatchKeywords = listOf("EOS R5 C", "EOS R5C"),
        sensorWidthUnits = 8192,
        sensorHeightUnits = 5464,
        maxShutterCode = 0xA0,
        maxIsoCode = 0xA0,
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = false, // Physical PHOTO / OFF / VIDEO power switch
        supportsMovieHardwareEvfZoom = true,
        supportsCLog = true,
        hasIbis = false,
        dualCardSlots = true,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 30,
        evfPollDelayMs = 10L,
        propertyWriteBackoffMs = 70L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        movieDialHint = "Flip the top physical PHOTO/VIDEO switch to VIDEO",
        photoDialHint = "Flip the top physical PHOTO/VIDEO switch to PHOTO",
        limitationNote = "Cinema hybrid body: use physical PHOTO/VIDEO switch (no IBIS, C-Log3 enabled).",
    )

    val EOS_R5 = CanonCameraProfile(
        id = "eos_r5",
        displayName = "Canon EOS R5",
        shortBadge = "EOS R5",
        family = CanonCameraFamily.EOS_R_PRO,
        knownPids = setOf(0x32E9),
        modelMatchKeywords = listOf("EOS R5"),
        sensorWidthUnits = 8192,
        sensorHeightUnits = 5464,
        maxShutterCode = 0xA0,
        maxIsoCode = 0xA0,
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = true,
        supportsCLog = true,
        hasIbis = true,
        dualCardSlots = true,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 30,
        evfPollDelayMs = 8L,
        propertyWriteBackoffMs = 65L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        limitationNote = "45MP sensor map (8192x5464), 1/8000s, ISO 102400, C-Log & remote Movie switch active.",
    )

    val EOS_R6_MARK_II = CanonCameraProfile(
        id = "eos_r6_mk2",
        displayName = "Canon EOS R6 Mark II",
        shortBadge = "EOS R6 II",
        family = CanonCameraFamily.EOS_R_PRO,
        knownPids = setOf(0x3304),
        modelMatchKeywords = listOf("EOS R6 MARK II", "EOS R6MK2", "EOS R6 II", "EOS R6M2"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0xA8,
        maxIsoCode = 0xA8,
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = false, // Physical Stills/Movie switch on left shoulder
        supportsMovieHardwareEvfZoom = true,
        supportsCLog = true,
        hasIbis = true,
        dualCardSlots = true,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 30,
        evfPollDelayMs = 8L,
        propertyWriteBackoffMs = 65L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        movieDialHint = "Flip the left-shoulder Stills/Movie switch to Movie",
        photoDialHint = "Flip the left-shoulder Stills/Movie switch to Stills",
        limitationNote = "24MP DIGIC X body: 30fps EVF, IBIS, C-Log3, dual cards & physical Stills/Movie switch.",
    )

    val EOS_R6 = CanonCameraProfile(
        id = "eos_r6",
        displayName = "Canon EOS R6",
        shortBadge = "EOS R6",
        family = CanonCameraFamily.EOS_R_PRO,
        knownPids = setOf(0x32EA),
        modelMatchKeywords = listOf("EOS R6"),
        sensorWidthUnits = 5472,
        sensorHeightUnits = 3648,
        maxShutterCode = 0xA0,
        maxIsoCode = 0xA8,
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = true,
        supportsCLog = true,
        hasIbis = true,
        dualCardSlots = true,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 30,
        evfPollDelayMs = 10L,
        propertyWriteBackoffMs = 70L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        limitationNote = "20MP DIGIC X body: 5472x3648 AF map, ISO 204800, 1/8000s, IBIS & C-Log enabled.",
    )

    val EOS_R7 = CanonCameraProfile(
        id = "eos_r7",
        displayName = "Canon EOS R7",
        shortBadge = "EOS R7",
        family = CanonCameraFamily.EOS_R_MODERN,
        knownPids = setOf(0x3300),
        modelMatchKeywords = listOf("EOS R7"),
        sensorWidthUnits = 6960,
        sensorHeightUnits = 4640,
        maxShutterCode = 0xA8,
        maxIsoCode = 0x98, // 51200 exp
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = false, // Physical power/movie lever
        supportsMovieHardwareEvfZoom = true,
        supportsCLog = true,
        hasIbis = true,
        dualCardSlots = true,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 30,
        evfPollDelayMs = 10L,
        propertyWriteBackoffMs = 70L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        movieDialHint = "Move the power switch to the Movie icon",
        photoDialHint = "Move the power switch to ON (Stills)",
        limitationNote = "32.5MP APS-C DIGIC X: 6960x4640 AF map, IBIS, C-Log3, dual cards & 30fps EVF.",
    )

    val EOS_R8 = CanonCameraProfile(
        id = "eos_r8",
        displayName = "Canon EOS R8",
        shortBadge = "EOS R8",
        family = CanonCameraFamily.EOS_R_MODERN,
        knownPids = setOf(0x3305),
        modelMatchKeywords = listOf("EOS R8"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0xA8,
        maxIsoCode = 0xA8,
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = false, // Physical Stills/Movie switch
        supportsMovieHardwareEvfZoom = true,
        supportsCLog = true,
        hasIbis = false,
        dualCardSlots = false,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 30,
        evfPollDelayMs = 10L,
        propertyWriteBackoffMs = 70L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        movieDialHint = "Flip the left-shoulder Stills/Movie switch to Movie",
        photoDialHint = "Flip the left-shoulder Stills/Movie switch to Stills",
        limitationNote = "24MP full-frame DIGIC X: C-Log3, 30fps EVF & C-RAW enabled (single SD, no IBIS).",
    )

    val EOS_R10 = CanonCameraProfile(
        id = "eos_r10",
        displayName = "Canon EOS R10",
        shortBadge = "EOS R10",
        family = CanonCameraFamily.EOS_R_MODERN,
        knownPids = setOf(0x3301),
        modelMatchKeywords = listOf("EOS R10"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0xA8,
        maxIsoCode = 0x98,
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = true,
        supportsCLog = false,
        hasIbis = false,
        dualCardSlots = false,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 24,
        evfPollDelayMs = 12L,
        propertyWriteBackoffMs = 75L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        movieDialHint = "Turn the top mode dial to Movie",
        photoDialHint = "Turn the top mode dial to M / Av / Tv / P / Fv",
        limitationNote = "24MP APS-C DIGIC X: C-RAW & high-speed shutter active (no C-Log or IBIS).",
    )

    val EOS_R50_V = CanonCameraProfile(
        id = "eos_r50_v",
        displayName = "Canon EOS R50 V",
        shortBadge = "EOS R50 V",
        family = CanonCameraFamily.EOS_R_MODERN,
        knownPids = setOf(0x3320),
        modelMatchKeywords = listOf("EOS R50 V", "EOS R50V"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0xA0,
        maxIsoCode = 0x98,
        supportsKelvinWb = true,
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = true,
        supportsCLog = true,
        hasIbis = false,
        dualCardSlots = false,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 30,
        evfPollDelayMs = 10L,
        propertyWriteBackoffMs = 70L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        limitationNote = "Video-centric RF-S body: C-Log3, Kelvin WB & 30fps EVF enabled.",
    )

    val EOS_R50 = CanonCameraProfile(
        id = "eos_r50",
        displayName = "Canon EOS R50",
        shortBadge = "EOS R50",
        family = CanonCameraFamily.EOS_R_MODERN,
        knownPids = setOf(0x3308),
        modelMatchKeywords = listOf("EOS R50"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0xA0,
        maxIsoCode = 0x98,
        supportsKelvinWb = false, // EOS R50 omits Kelvin WB selection
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        supportsCLog = false,
        hasIbis = false,
        dualCardSlots = false,
        hasPhysicalFvMode = false,
        recommendedLiveViewFps = 24,
        evfPollDelayMs = 12L,
        propertyWriteBackoffMs = 80L,
        setupChecklist = CanonChecklists.EOS_R_USB_APP_MODE,
        movieDialHint = "Turn the top mode dial to the Movie icon",
        photoDialHint = "Turn the top mode dial to M / Av / Tv / P",
        limitationNote = "Compact RF-S body: C-RAW & HDR PQ supported; Kelvin WB locked out by firmware.",
    )

    val EOS_R100 = CanonCameraProfile(
        id = "eos_r100",
        displayName = "Canon EOS R100",
        shortBadge = "EOS R100",
        family = CanonCameraFamily.EOS_R_MODERN,
        knownPids = setOf(0x3309),
        modelMatchKeywords = listOf("EOS R100"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98, // 1/4000s
        maxIsoCode = 0x88,     // 25600 exp
        supportsKelvinWb = false,
        supportsCompressedRaw = true,
        supportsElectronicShutter = false,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        supportsCLog = false,
        hasIbis = false,
        dualCardSlots = false,
        hasPhysicalFvMode = false,
        recommendedLiveViewFps = 24,
        evfPollDelayMs = 16L,
        propertyWriteBackoffMs = 95L,
        setupChecklist = CanonChecklists.MIRRORLESS_USB,
        movieDialHint = "Turn the top mode dial to the Movie icon",
        photoDialHint = "Turn the top mode dial to M / Av / Tv / P",
        limitationNote = "Entry DIGIC 8 RF-S: 1/4000s max, ISO 25600, no Kelvin WB, physical Movie dial.",
    )

    val EOS_R = CanonCameraProfile(
        id = "eos_r",
        displayName = "Canon EOS R",
        shortBadge = "EOS R",
        family = CanonCameraFamily.EOS_R_MODERN,
        knownPids = setOf(0x32D4),
        modelMatchKeywords = listOf("EOS R ", "CANON EOS R$", "EOS R$"),
        sensorWidthUnits = 6720,
        sensorHeightUnits = 4480,
        maxShutterCode = 0xA0, // 1/8000s
        maxIsoCode = 0xA0,     // 102400 exp
        supportsCompressedRaw = true,
        supportsElectronicShutter = false,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = false,
        supportsCLog = true,
        hasIbis = false,
        dualCardSlots = false,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 24,
        evfPollDelayMs = 12L,
        propertyWriteBackoffMs = 85L,
        setupChecklist = CanonChecklists.MIRRORLESS_USB,
        movieDialHint = "Press MODE + INFO to enter Movie mode (or use remote Movie switch)",
        photoDialHint = "Press MODE + INFO to return to Stills (or use remote Photo switch)",
        limitationNote = "30.3MP full-frame DIGIC 8: 6720x4480 AF map, 1/8000s, C-Log & remote Movie switch.",
    )

    val EOS_RP = CanonCameraProfile(
        id = "eos_rp",
        displayName = "Canon EOS RP",
        shortBadge = "EOS RP",
        family = CanonCameraFamily.EOS_RP,
        knownPids = setOf(CanonEosConstants.CANON_EOS_RP_PRODUCT_ID, CanonEosConstants.CANON_EOS_RP_PRODUCT_ID_ALT),
        modelMatchKeywords = listOf("EOS RP"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98, // 1/4000s
        maxIsoCode = 0xA0,     // 102400 exp
        supportsCompressedRaw = true,
        supportsElectronicShutter = false,
        supportsRemoteMovieSwitch = false, // Physical Movie notch on 12-position dial
        supportsMovieHardwareEvfZoom = false,
        supportsCLog = false,
        hasIbis = false,
        dualCardSlots = false,
        hasPhysicalFvMode = true,
        recommendedLiveViewFps = 24,
        evfPollDelayMs = 12L,
        propertyWriteBackoffMs = 90L,
        dialSequence = CanonDialRings.EOS_RP,
        setupChecklist = CanonChecklists.MIRRORLESS_USB,
        movieDialHint = "Turn physical camera dial to Movie icon (between C3 and SCN)",
        photoDialHint = "Turn physical camera dial to M / Av / Tv / P / Fv",
        limitationNote = "26.2MP DIGIC 8: physical 12-notch dial, 1/4000s max, C-RAW & Kelvin WB; no HW EVF zoom in Movie.",
    )

    // -------------------------------------------------------------------------
    // EOS M Series (EF-M Mirrorless)
    // -------------------------------------------------------------------------

    val EOS_M50_MK2 = CanonCameraProfile(
        id = "eos_m50_mk2",
        displayName = "Canon EOS M50 Mark II",
        shortBadge = "EOS M50 II",
        family = CanonCameraFamily.EOS_M,
        knownPids = setOf(0x32EB),
        modelMatchKeywords = listOf("EOS M50 MARK II", "EOS M50M2", "EOS M50 II"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98,
        maxIsoCode = 0x98,
        supportsKelvinWb = false,
        supportsCompressedRaw = true,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 22,
        evfPollDelayMs = 18L,
        propertyWriteBackoffMs = 100L,
        dialSequence = CanonDialRings.EOS_M,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        movieDialHint = "Turn top dial to Movie icon",
        photoDialHint = "Turn top dial to M / Av / Tv / P",
        limitationNote = "EF-M Micro-USB 2.0 body: paced to 22fps Live View, C-RAW enabled, no Kelvin WB.",
    )

    val EOS_M50 = CanonCameraProfile(
        id = "eos_m50",
        displayName = "Canon EOS M50",
        shortBadge = "EOS M50",
        family = CanonCameraFamily.EOS_M,
        knownPids = setOf(0x32D2),
        modelMatchKeywords = listOf("EOS M50"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98,
        maxIsoCode = 0x98,
        supportsKelvinWb = false,
        supportsCompressedRaw = true,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 22,
        evfPollDelayMs = 18L,
        propertyWriteBackoffMs = 100L,
        dialSequence = CanonDialRings.EOS_M,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        movieDialHint = "Turn top dial to Movie icon",
        photoDialHint = "Turn top dial to M / Av / Tv / P",
        limitationNote = "EF-M Micro-USB 2.0 body: paced to 22fps Live View, C-RAW enabled, no Kelvin WB.",
    )

    val EOS_M6_MK2 = CanonCameraProfile(
        id = "eos_m6_mk2",
        displayName = "Canon EOS M6 Mark II",
        shortBadge = "EOS M6 II",
        family = CanonCameraFamily.EOS_M,
        knownPids = setOf(0x32E4),
        modelMatchKeywords = listOf("EOS M6 MARK II", "EOS M6M2", "EOS M6 II"),
        sensorWidthUnits = 6960,
        sensorHeightUnits = 4640,
        maxShutterCode = 0xA8,
        maxIsoCode = 0x98,
        supportsKelvinWb = true,
        supportsCompressedRaw = true,
        supportsElectronicShutter = true,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 24,
        evfPollDelayMs = 14L,
        propertyWriteBackoffMs = 90L,
        dialSequence = CanonDialRings.EOS_M,
        setupChecklist = CanonChecklists.MIRRORLESS_USB,
        limitationNote = "32.5MP DIGIC 8 EF-M: 6960x4640 AF map, Kelvin WB & C-RAW enabled.",
    )

    val EOS_M200 = CanonCameraProfile(
        id = "eos_m200",
        displayName = "Canon EOS M200",
        shortBadge = "EOS M200",
        family = CanonCameraFamily.EOS_M,
        knownPids = setOf(0x32E5),
        modelMatchKeywords = listOf("EOS M200"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98,
        maxIsoCode = 0x88,
        supportsKelvinWb = false,
        supportsCompressedRaw = true,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 20,
        evfPollDelayMs = 20L,
        propertyWriteBackoffMs = 110L,
        dialSequence = CanonDialRings.EOS_M,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "Entry EF-M body: Micro-USB 2.0 paced at 20fps, C-RAW enabled, no Kelvin WB.",
    )

    val EOS_M5_M6 = CanonCameraProfile(
        id = "eos_m_legacy",
        displayName = "Canon EOS M Series",
        shortBadge = "EOS M",
        family = CanonCameraFamily.EOS_M,
        knownPids = setOf(0x32C2, 0x32CA, 0x32D1), // M5, M6, M100
        modelMatchKeywords = listOf("EOS M5", "EOS M6", "EOS M100", "EOS M10", "EOS M3"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98,
        maxIsoCode = 0x88,
        supportsKelvinWb = false,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 20,
        evfPollDelayMs = 22L,
        propertyWriteBackoffMs = 115L,
        dialSequence = CanonDialRings.EOS_M,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "Legacy EF-M USB 2.0 profile: conservative 20fps EVF & standard RAW.",
    )

    // -------------------------------------------------------------------------
    // Pro & Enthusiast EOS DSLRs (EF Mount)
    // -------------------------------------------------------------------------

    val EOS_1DX_SERIES = CanonCameraProfile(
        id = "eos_1dx",
        displayName = "Canon EOS-1D X Series",
        shortBadge = "EOS-1D X",
        family = CanonCameraFamily.EOS_DSLR_PRO,
        knownPids = setOf(0x32C8, 0x32E7), // 1D X Mark II, III
        modelMatchKeywords = listOf("EOS-1D X", "EOS 1DX", "EOS-1DX"),
        sensorWidthUnits = 5472,
        sensorHeightUnits = 3648,
        maxShutterCode = 0xA0,
        maxIsoCode = 0xA8,
        supportsKelvinWb = true,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = false,
        dualCardSlots = true,
        recommendedLiveViewFps = 28,
        evfPollDelayMs = 10L,
        propertyWriteBackoffMs = 75L,
        dialSequence = CanonDialRings.EOS_DSLR,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "Flagship DSLR: 1/8000s, dual CFexpress/CFast, remote Live View Movie switch.",
    )

    val EOS_5D_MK4 = CanonCameraProfile(
        id = "eos_5d_mk4",
        displayName = "Canon EOS 5D Mark IV",
        shortBadge = "5D Mk IV",
        family = CanonCameraFamily.EOS_DSLR_PRO,
        knownPids = setOf(0x32B9),
        modelMatchKeywords = listOf("5D MARK IV", "5DMK4", "5D IV"),
        sensorWidthUnits = 6720,
        sensorHeightUnits = 4480,
        maxShutterCode = 0xA0,
        maxIsoCode = 0xA0,
        supportsKelvinWb = true,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = false,
        supportsCLog = false, // Optional paid upgrade; runtime caps/events adapt
        dualCardSlots = true,
        recommendedLiveViewFps = 24,
        evfPollDelayMs = 14L,
        propertyWriteBackoffMs = 95L,
        dialSequence = CanonDialRings.EOS_DSLR,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "30.4MP DSLR (6720x4480): 1/8000s, Kelvin WB, dual card slots, USB 3.0.",
    )

    val EOS_5DS_R = CanonCameraProfile(
        id = "eos_5ds",
        displayName = "Canon EOS 5DS / 5DS R",
        shortBadge = "EOS 5DS",
        family = CanonCameraFamily.EOS_DSLR_PRO,
        knownPids = setOf(0x32A6, 0x32A7),
        modelMatchKeywords = listOf("EOS 5DS"),
        sensorWidthUnits = 8688,
        sensorHeightUnits = 5792,
        maxShutterCode = 0xA0,
        maxIsoCode = 0x80, // 12800 exp
        supportsKelvinWb = true,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = false,
        supportsTouchAfOpcode = false,
        supportsDualPixelAf = false,
        dualCardSlots = true,
        recommendedLiveViewFps = 22,
        evfPollDelayMs = 16L,
        propertyWriteBackoffMs = 110L,
        dialSequence = CanonDialRings.EOS_DSLR,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "50.6MP DSLR (8688x5792): contrast AF frame fallback, ISO max 12800, 1/8000s.",
    )

    val EOS_5D_MK3 = CanonCameraProfile(
        id = "eos_5d_mk3",
        displayName = "Canon EOS 5D Mark III",
        shortBadge = "5D Mk III",
        family = CanonCameraFamily.EOS_DSLR_PRO,
        knownPids = setOf(0x323A),
        modelMatchKeywords = listOf("5D MARK III", "5DMK3", "5D III"),
        sensorWidthUnits = 5760,
        sensorHeightUnits = 3840,
        maxShutterCode = 0xA0,
        maxIsoCode = 0xA0,
        supportsKelvinWb = true,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = false,
        supportsTouchAfOpcode = false,
        supportsDualPixelAf = false,
        dualCardSlots = true,
        preferPcOnlyEvfOutput = true,
        recommendedLiveViewFps = 20,
        evfPollDelayMs = 20L,
        propertyWriteBackoffMs = 120L,
        dialSequence = CanonDialRings.EOS_DSLR,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "DIGIC 5+ DSLR: PC-only EVF fallback, AF-frame fallback, 1/8000s & Kelvin WB.",
    )

    val EOS_6D_MK2 = CanonCameraProfile(
        id = "eos_6d_mk2",
        displayName = "Canon EOS 6D Mark II",
        shortBadge = "6D Mk II",
        family = CanonCameraFamily.EOS_DSLR_PRO,
        knownPids = setOf(0x32C9),
        modelMatchKeywords = listOf("6D MARK II", "6DMK2", "6D II"),
        sensorWidthUnits = 6240,
        sensorHeightUnits = 4160,
        maxShutterCode = 0x98, // 1/4000s
        maxIsoCode = 0xA0,     // 102400 exp
        supportsKelvinWb = true,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 22,
        evfPollDelayMs = 18L,
        propertyWriteBackoffMs = 105L,
        dialSequence = CanonDialRings.EOS_DSLR,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "26.2MP DIGIC 7 FF DSLR: 6240x4160 AF map, 1/4000s max, Kelvin WB & Dual Pixel AF.",
    )

    val EOS_6D = CanonCameraProfile(
        id = "eos_6d",
        displayName = "Canon EOS 6D",
        shortBadge = "EOS 6D",
        family = CanonCameraFamily.EOS_DSLR_PRO,
        knownPids = setOf(0x3250),
        modelMatchKeywords = listOf("EOS 6D"),
        sensorWidthUnits = 5472,
        sensorHeightUnits = 3648,
        maxShutterCode = 0x98,
        maxIsoCode = 0xA0,
        supportsKelvinWb = true,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = false,
        supportsTouchAfOpcode = false,
        supportsDualPixelAf = false,
        preferPcOnlyEvfOutput = true,
        recommendedLiveViewFps = 20,
        evfPollDelayMs = 22L,
        propertyWriteBackoffMs = 120L,
        dialSequence = CanonDialRings.EOS_DSLR,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "Classic FF DSLR: USB 2.0 paced at 20fps, AF-frame fallback, PC-only EVF mode.",
    )

    val EOS_7D_MK2 = CanonCameraProfile(
        id = "eos_7d_mk2",
        displayName = "Canon EOS 7D Mark II",
        shortBadge = "7D Mk II",
        family = CanonCameraFamily.EOS_DSLR_PRO,
        knownPids = setOf(0x3292),
        modelMatchKeywords = listOf("7D MARK II", "7DMK2", "7D II"),
        sensorWidthUnits = 5472,
        sensorHeightUnits = 3648,
        maxShutterCode = 0xA0,
        maxIsoCode = 0x98,
        supportsKelvinWb = true,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = false,
        dualCardSlots = true,
        recommendedLiveViewFps = 24,
        evfPollDelayMs = 15L,
        propertyWriteBackoffMs = 100L,
        dialSequence = CanonDialRings.EOS_DSLR,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "APS-C action DSLR: 1/8000s, Dual Pixel AF, Kelvin WB & dual card slots.",
    )

    val EOS_90D = CanonCameraProfile(
        id = "eos_90d",
        displayName = "Canon EOS 90D",
        shortBadge = "EOS 90D",
        family = CanonCameraFamily.EOS_DSLR_ENTHUSIAST,
        knownPids = setOf(0x32E3),
        modelMatchKeywords = listOf("EOS 90D"),
        sensorWidthUnits = 6960,
        sensorHeightUnits = 4640,
        maxShutterCode = 0xA0,
        maxIsoCode = 0x98,
        supportsKelvinWb = true,
        supportsCompressedRaw = true,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 24,
        evfPollDelayMs = 14L,
        propertyWriteBackoffMs = 90L,
        dialSequence = CanonDialRings.EOS_DSLR,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "32.5MP DIGIC 8 DSLR: 6960x4640 AF map, 1/8000s, C-RAW & Kelvin WB enabled.",
    )

    val EOS_80D = CanonCameraProfile(
        id = "eos_80d",
        displayName = "Canon EOS 80D",
        shortBadge = "EOS 80D",
        family = CanonCameraFamily.EOS_DSLR_ENTHUSIAST,
        knownPids = setOf(0x32A9),
        modelMatchKeywords = listOf("EOS 80D"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0xA0,
        maxIsoCode = 0x88, // 25600 exp
        supportsKelvinWb = true,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 22,
        evfPollDelayMs = 18L,
        propertyWriteBackoffMs = 105L,
        dialSequence = CanonDialRings.EOS_DSLR,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "24MP DIGIC 6 DSLR: 1/8000s, Kelvin WB, Dual Pixel AF & standard CR2 RAW.",
    )

    val EOS_70D = CanonCameraProfile(
        id = "eos_70d",
        displayName = "Canon EOS 70D",
        shortBadge = "EOS 70D",
        family = CanonCameraFamily.EOS_DSLR_ENTHUSIAST,
        knownPids = setOf(0x327B),
        modelMatchKeywords = listOf("EOS 70D"),
        sensorWidthUnits = 5472,
        sensorHeightUnits = 3648,
        maxShutterCode = 0xA0,
        maxIsoCode = 0x88,
        supportsKelvinWb = true,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = true,
        supportsMovieHardwareEvfZoom = false,
        supportsTouchAfOpcode = false,
        preferPcOnlyEvfOutput = true,
        recommendedLiveViewFps = 20,
        evfPollDelayMs = 22L,
        propertyWriteBackoffMs = 120L,
        dialSequence = CanonDialRings.EOS_DSLR,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "20MP Dual Pixel DSLR: PC-only EVF fallback, AF-frame fallback & 20fps pacing.",
    )

    val EOS_77D = CanonCameraProfile(
        id = "eos_77d",
        displayName = "Canon EOS 77D",
        shortBadge = "EOS 77D",
        family = CanonCameraFamily.EOS_DSLR_ENTHUSIAST,
        knownPids = setOf(0x32C0),
        modelMatchKeywords = listOf("EOS 77D", "EOS 9000D"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98,
        maxIsoCode = 0x98,
        supportsKelvinWb = false,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 22,
        evfPollDelayMs = 18L,
        propertyWriteBackoffMs = 105L,
        dialSequence = CanonDialRings.EOS_REBEL,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        limitationNote = "DIGIC 7 DSLR: 1/4000s max, CR2 RAW, Dual Pixel AF & no Kelvin WB.",
    )

    // -------------------------------------------------------------------------
    // Entry Rebel / Kiss / xxxD / xxxxD DSLRs
    // -------------------------------------------------------------------------

    val EOS_REBEL_DIGIC8 = CanonCameraProfile(
        id = "eos_rebel_d8",
        displayName = "Canon EOS Rebel (SL3 / T8i)",
        shortBadge = "EOS SL3/T8i",
        family = CanonCameraFamily.EOS_DSLR_ENTRY,
        knownPids = setOf(0x32E8), // 850D/T8i (0x32E2 shared with EOS RP; SL3/250D match by model name)
        modelMatchKeywords = listOf("EOS 250D", "REBEL SL3", "EOS 200D II", "KISS X10", "EOS 850D", "REBEL T8I", "KISS X10I"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98,
        maxIsoCode = 0x98,
        supportsKelvinWb = false,
        supportsCompressedRaw = true,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 22,
        evfPollDelayMs = 18L,
        propertyWriteBackoffMs = 105L,
        dialSequence = CanonDialRings.EOS_REBEL,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        movieDialHint = "Move the power switch to the Movie icon",
        photoDialHint = "Move the power switch to ON (Stills)",
        limitationNote = "DIGIC 8 entry DSLR: C-RAW supported, 1/4000s max, no Kelvin WB.",
    )

    val EOS_REBEL_MID = CanonCameraProfile(
        id = "eos_rebel_mid",
        displayName = "Canon EOS Rebel (SL2 / T7i / T6i)",
        shortBadge = "EOS Rebel",
        family = CanonCameraFamily.EOS_DSLR_ENTRY,
        knownPids = setOf(0x32BF, 0x32C4, 0x32A3, 0x32A4, 0x327F), // T7i, SL2, T6i, T6s, T5i
        modelMatchKeywords = listOf("EOS 800D", "REBEL T7I", "KISS X9I", "EOS 200D", "REBEL SL2", "KISS X9", "EOS 750D", "REBEL T6I", "EOS 760D", "REBEL T6S", "EOS 700D", "REBEL T5I", "EOS 100D", "REBEL SL1"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98,
        maxIsoCode = 0x88,
        supportsKelvinWb = false,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        supportsTouchAfOpcode = false,
        preferPcOnlyEvfOutput = true,
        recommendedLiveViewFps = 18,
        evfPollDelayMs = 24L,
        propertyWriteBackoffMs = 125L,
        dialSequence = CanonDialRings.EOS_REBEL,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        movieDialHint = "Move the power switch to the Movie icon",
        photoDialHint = "Move the power switch to ON (Stills)",
        limitationNote = "Rebel USB 2.0 DSLR: paced at 18fps EVF, AF-frame fallback, no Kelvin WB or C-RAW.",
    )

    val EOS_REBEL_BASIC = CanonCameraProfile(
        id = "eos_rebel_basic",
        displayName = "Canon EOS Rebel (T7 / T6 / T100)",
        shortBadge = "EOS Entry",
        family = CanonCameraFamily.EOS_DSLR_ENTRY,
        knownPids = setOf(0x32D9, 0x32B4, 0x32B5, 0x3279, 0x3228), // 2000D/T7, 1300D/T6, 4000D/T100, 1200D/T5, 600D/T3i
        modelMatchKeywords = listOf("EOS 2000D", "REBEL T7", "EOS 1500D", "KISS X90", "EOS 1300D", "REBEL T6", "EOS 4000D", "EOS 3000D", "REBEL T100", "EOS 1200D", "REBEL T5", "EOS 600D", "REBEL T3I", "EOS 650D", "REBEL T4I"),
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98,
        maxIsoCode = 0x80, // 12800 exp
        supportsKelvinWb = false,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        supportsTouchAfOpcode = false,
        supportsDualPixelAf = false,
        preferPcOnlyEvfOutput = true,
        recommendedLiveViewFps = 16,
        evfPollDelayMs = 28L,
        propertyWriteBackoffMs = 140L,
        dialSequence = CanonDialRings.EOS_REBEL,
        setupChecklist = CanonChecklists.EOS_DSLR_USB,
        movieDialHint = "Turn the top mode dial to the Movie icon",
        photoDialHint = "Turn the top mode dial to M / Av / Tv / P",
        limitationNote = "Entry Rebel DSLR: 16fps EVF pacing, ISO 12800 max, no Kelvin WB, PC-only EVF mode.",
    )

    // -------------------------------------------------------------------------
    // Generic Fallbacks
    // -------------------------------------------------------------------------

    val GENERIC_CANON = CanonCameraProfile(
        id = "canon_generic",
        displayName = "Canon EOS Camera",
        shortBadge = "CANON EOS",
        family = CanonCameraFamily.GENERIC_CANON,
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98,
        maxIsoCode = 0x88,
        supportsKelvinWb = true,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 22,
        evfPollDelayMs = 16L,
        propertyWriteBackoffMs = 100L,
        dialSequence = CanonDialRings.EOS_R_STANDARD,
        setupChecklist = CanonChecklists.MIRRORLESS_USB,
        limitationNote = "Universal Canon EOS profile — automatically refined from live PTP capabilities on connect.",
    )

    val GENERIC_PTP = CanonCameraProfile(
        id = "generic_ptp",
        displayName = "PTP Compatible Camera",
        shortBadge = "PTP",
        family = CanonCameraFamily.GENERIC_PTP,
        sensorWidthUnits = 6000,
        sensorHeightUnits = 4000,
        maxShutterCode = 0x98,
        maxIsoCode = 0x88,
        supportsKelvinWb = true,
        supportsCompressedRaw = false,
        supportsRemoteMovieSwitch = false,
        supportsMovieHardwareEvfZoom = false,
        recommendedLiveViewFps = 20,
        evfPollDelayMs = 20L,
        propertyWriteBackoffMs = 110L,
        dialSequence = CanonDialRings.EOS_DSLR,
        setupChecklist = CanonChecklists.MIRRORLESS_USB,
        limitationNote = "Standard USB Still Image / PTP device. Vendor-specific Canon EOS features may vary.",
    )

    /**
     * Ordered from most specific to least specific so Mark II / C / S variants
     * always match before base models (e.g., "EOS R5 Mark II" before "EOS R5",
     * "EOS M50 Mark II" before "EOS M50", "EOS 6D Mark II" before "EOS 6D").
     */
    val ALL_PROFILES: List<CanonCameraProfile> = listOf(
        EOS_R100,
        EOS_R10,
        EOS_R1,
        EOS_R3,
        EOS_R5_MARK_II,
        EOS_R5_C,
        EOS_R50_V,
        EOS_R50,
        EOS_R5,
        EOS_R6_MARK_II,
        EOS_R6,
        EOS_R7,
        EOS_R8,
        EOS_RP,
        EOS_R,
        EOS_M50_MK2,
        EOS_M50,
        EOS_M6_MK2,
        EOS_M200,
        EOS_M5_M6,
        EOS_1DX_SERIES,
        EOS_5D_MK4,
        EOS_5DS_R,
        EOS_5D_MK3,
        EOS_6D_MK2,
        EOS_6D,
        EOS_7D_MK2,
        EOS_90D,
        EOS_80D,
        EOS_70D,
        EOS_77D,
        EOS_REBEL_DIGIC8,
        EOS_REBEL_MID,
        EOS_REBEL_BASIC,
    )

    /**
     * Detects the closest Canon camera profile purely from USB enumeration info
     * (before PTP OpenSession is even called).
     */
    fun detectByUsb(
        vendorId: Int,
        productId: Int,
        productName: String?,
    ): CanonCameraProfile {
        if (vendorId != CanonEosConstants.CANON_VENDOR_ID) {
            return GENERIC_PTP
        }
        // 1. USB product name match (resolves shared/regional PIDs like EOS RP vs SL3 0x32E2)
        if (!productName.isNullOrBlank()) {
            matchByModelName(productName)?.let { return it }
        }

        // 2. Exact USB Product ID match
        ALL_PROFILES.firstOrNull { productId in it.knownPids }?.let { return it }

        // 3. Unknown future Canon EOS camera
        return GENERIC_CANON
    }

    /**
     * Detects the camera profile using both PTP DeviceInfo model name and USB VID/PID.
     * PTP DeviceInfo.model is the most reliable source (especially across firmware/regional aliases).
     */
    fun detect(
        vendorId: Int,
        productId: Int,
        usbProductName: String?,
        ptpModelName: String?,
    ): CanonCameraProfile {
        if (vendorId != CanonEosConstants.CANON_VENDOR_ID) {
            return matchByModelName(ptpModelName) ?: GENERIC_PTP
        }
        matchByModelName(ptpModelName)?.let { return it }
        ALL_PROFILES.firstOrNull { productId in it.knownPids }?.let { return it }
        matchByModelName(usbProductName)?.let { return it }
        return GENERIC_CANON
    }

    private fun matchByModelName(rawName: String?): CanonCameraProfile? {
        if (rawName.isNullOrBlank()) return null
        val normalized = rawName.trim().uppercase().replace(Regex("\\s+"), " ")
        for (profile in ALL_PROFILES) {
            for (kw in profile.modelMatchKeywords) {
                if (kw.endsWith("$")) {
                    val exact = kw.dropLast(1)
                    if (normalized == exact || normalized.endsWith(" $exact")) {
                        return profile
                    }
                } else if (kw.endsWith(" ")) {
                    val prefix = kw.trimEnd()
                    if (normalized == prefix || normalized.startsWith("$prefix ") || normalized.contains(" $prefix ")) {
                        return profile
                    }
                } else if (containsWithModelBoundary(normalized, kw)) {
                    return profile
                }
            }
        }
        return null
    }

    /**
     * Prevents short numeric model prefixes from colliding with higher-digit models
     * (e.g., "EOS R1" must not match "EOS R10"/"EOS R100", "EOS R5" must not match "EOS R50",
     * and "EOS R6" must not match a future "EOS R60").
     */
    private fun containsWithModelBoundary(normalized: String, keyword: String): Boolean {
        var searchFrom = 0
        val kwEndsWithDigit = keyword.isNotEmpty() && keyword.last().isDigit()
        while (searchFrom <= normalized.length - keyword.length) {
            val idx = normalized.indexOf(keyword, startIndex = searchFrom)
            if (idx < 0) return false
            val endIdx = idx + keyword.length
            val nextIsDigit = kwEndsWithDigit && endIdx < normalized.length && normalized[endIdx].isDigit()
            if (!nextIsDigit) return true
            searchFrom = idx + 1
        }
        return false
    }

    /**
     * Refines a static [CanonCameraProfile] using live PTP `DeviceInfo` fields returned
     * by the actual connected camera firmware.
     *
     * Important Canon PTP nuance: some EOS bodies omit vendor `0x91xx` operations or
     * `0xD1xx` properties from `DeviceInfo` and expose them dynamically via `EOS_GetEvent`.
     * Therefore we only override a capability downward when the camera actually populated
     * the corresponding vendor range in `DeviceInfo`.
     */
    fun refineWithDeviceInfo(
        profile: CanonCameraProfile,
        deviceInfo: PtpProtocol.DeviceInfoSummary?,
    ): CanonRuntimeCapabilities {
        if (deviceInfo == null) {
            return CanonRuntimeCapabilities(
                profile = profile,
                detectedFromDeviceInfo = false,
                optimizationSummary = "Using ${profile.shortBadge} profile • ${profile.recommendedLiveViewFps}fps EVF",
            )
        }
        val ops = deviceInfo.operationsSupported
        val props = deviceInfo.devicePropertiesSupported
        val hasVendorOps = ops.any { it in 0x9100..0x91FF }
        val hasVendorProps = props.any { it in 0xD100..0xD1FF }

        val touchAf = if (hasVendorOps) {
            CanonEosConstants.OC_EOS_TOUCH_AF_POSITION in ops
        } else {
            profile.supportsTouchAfOpcode
        }
        val afFrame = if (hasVendorOps) {
            CanonEosConstants.OC_EOS_SET_LV_AF_FRAME in ops
        } else {
            true
        }
        val hwZoom = if (hasVendorOps) {
            CanonEosConstants.OC_EOS_SET_LV_ZOOM in ops
        } else {
            true
        }
        val driveLens = if (hasVendorOps) {
            CanonEosConstants.OC_EOS_DRIVE_LENS in ops
        } else {
            true
        }
        val remoteMovieSw = if (hasVendorOps) {
            (CanonEosConstants.OC_EOS_MOVIE_SELECT_SW_ON in ops) &&
                (CanonEosConstants.OC_EOS_MOVIE_SELECT_SW_OFF in ops)
        } else {
            profile.supportsRemoteMovieSwitch
        }
        val uiLock = if (hasVendorOps) {
            (CanonEosConstants.OC_EOS_UI_LOCK in ops) &&
                (CanonEosConstants.OC_EOS_UI_UNLOCK in ops)
        } else {
            true
        }
        val keepAlive = if (hasVendorOps) {
            CanonEosConstants.OC_EOS_KEEP_DEVICE_ON in ops
        } else {
            true
        }
        val kelvinWb = if (hasVendorProps) {
            (CanonEosConstants.DPC_EOS_COLOR_TEMP in props) ||
                (CanonEosConstants.DPC_EOS_EVF_COLOR_TEMP in props)
        } else {
            profile.supportsKelvinWb
        }

        val tunedSummary = buildString {
            append("${profile.shortBadge} • ${profile.recommendedLiveViewFps}fps EVF")
            if (remoteMovieSw) append(" • Remote Movie SW")
            if (!kelvinWb) append(" • No Kelvin")
            if (!touchAf && afFrame) append(" • AF Frame")
        }

        return CanonRuntimeCapabilities(
            profile = profile,
            detectedFromDeviceInfo = true,
            supportsTouchAfOpcode = touchAf,
            supportsLiveAfFrameOpcode = afFrame,
            supportsHardwareEvfZoom = hwZoom,
            supportsMovieHardwareEvfZoom = profile.supportsMovieHardwareEvfZoom && hwZoom,
            supportsDriveLens = driveLens,
            supportsRemoteMovieSwitch = remoteMovieSw,
            supportsUiLock = uiLock,
            supportsKeepAlive = keepAlive,
            supportsKelvinWb = kelvinWb,
            supportsWbShift = profile.supportsWbShift,
            supportsColorSpace = profile.supportsColorSpace,
            supportsCompressedRaw = profile.supportsCompressedRaw,
            maxShutterCode = profile.maxShutterCode,
            minIsoCode = profile.minNativeIsoCode,
            maxIsoCode = profile.maxIsoCode,
            sensorWidthUnits = profile.sensorWidthUnits,
            sensorHeightUnits = profile.sensorHeightUnits,
            recommendedLiveViewFps = profile.recommendedLiveViewFps,
            optimizationSummary = tunedSummary,
        )
    }

    /**
     * Filters shutter speed options down to the camera's physical max shutter speed.
     */
    fun filterShuttersForProfile(
        options: List<CanonEosConstants.EnumOption>,
        maxShutterCode: Int,
    ): List<CanonEosConstants.EnumOption> = options.filter { it.code <= maxShutterCode }

    /**
     * Filters ISO options to the camera's supported range (always keeping Auto = 0x00).
     */
    fun filterIsosForProfile(
        options: List<CanonEosConstants.EnumOption>,
        minIsoCode: Int,
        maxIsoCode: Int,
    ): List<CanonEosConstants.EnumOption> = options.filter {
        it.code == 0x00 || it.code in minIsoCode..maxIsoCode
    }

    /**
     * Hides C-RAW formats on bodies that only shoot uncompressed CR2/CR3 RAW.
     */
    fun filterImageFormatsForProfile(
        options: List<CanonEosConstants.EnumOption>,
        supportsCompressedRaw: Boolean,
    ): List<CanonEosConstants.EnumOption> = if (supportsCompressedRaw) {
        options
    } else {
        options.filter { opt ->
            !opt.label.contains("C-RAW", ignoreCase = true)
        }
    }
}
