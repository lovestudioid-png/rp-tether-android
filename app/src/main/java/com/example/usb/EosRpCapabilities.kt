package com.example.usb

import com.example.model.CameraParameters

/**
 * Availability state for a single Canon EOS RP camera control in the active mode.
 */
data class PropertyRule(
    val enabled: Boolean,
    val lockReason: String? = null,
) {
    companion object {
        val ENABLED = PropertyRule(true, null)
        fun locked(reason: String) = PropertyRule(false, reason)
    }
}

/**
 * Exact Canon EOS RP (DIGIC 8, firmware PTP) control capabilities derived from
 * the active physical dial mode and any live available-value lists reported by the body.
 *
 * Used by BOTH the ViewModel (to prevent sending unwanted/rejected USB commands)
 * and the UI (to disable/dim unchangeable controls and hide impossible options).
 */
data class EosRpModeCapabilities(
    val dialMode: EosRpDialMode,
    val aperture: PropertyRule,
    val shutter: PropertyRule,
    val iso: PropertyRule,
    val exposureComp: PropertyRule,
    val whiteBalance: PropertyRule,
    val colorTempKelvin: PropertyRule,
    val wbShift: PropertyRule,
    val pictureStyle: PropertyRule,
    val colorSpace: PropertyRule,
    val imageFormat: PropertyRule,
    val aspectRatio: PropertyRule,
    val driveMode: PropertyRule,
    val meteringMode: PropertyRule,
    val highIsoNr: PropertyRule,
    val afMode: PropertyRule,
    val evfAfMode: PropertyRule,
    val dofPreview: PropertyRule,
    val movieParam: PropertyRule,
    val movieSound: PropertyRule,
    val canCaptureStill: Boolean,
    val canRecordCameraMovie: Boolean,
    val canUseHardwareEvfZoom: Boolean,
    val supportsRemoteModeSwitch: Boolean = false, // EOS RP uses a physical top mode dial (no SW lever)
) {
    fun ruleForProperty(propCode: Int): PropertyRule = when (propCode) {
        CanonEosConstants.DPC_EOS_APERTURE -> aperture
        CanonEosConstants.DPC_EOS_SHUTTER_SPEED -> shutter
        CanonEosConstants.DPC_EOS_ISO -> iso
        CanonEosConstants.DPC_EOS_EXPOSURE_COMP -> exposureComp
        CanonEosConstants.DPC_EOS_WHITE_BALANCE -> whiteBalance
        CanonEosConstants.DPC_EOS_COLOR_TEMP,
        CanonEosConstants.DPC_EOS_EVF_COLOR_TEMP -> colorTempKelvin
        CanonEosConstants.DPC_EOS_WB_SHIFT_AB,
        CanonEosConstants.DPC_EOS_WB_SHIFT_GM -> wbShift
        CanonEosConstants.DPC_EOS_PICTURE_STYLE -> pictureStyle
        CanonEosConstants.DPC_EOS_COLOR_SPACE -> colorSpace
        CanonEosConstants.DPC_EOS_IMAGE_FORMAT -> imageFormat
        CanonEosConstants.DPC_EOS_ASPECT_RATIO -> aspectRatio
        CanonEosConstants.DPC_EOS_DRIVE_MODE -> driveMode
        CanonEosConstants.DPC_EOS_METERING_MODE -> meteringMode
        CanonEosConstants.DPC_EOS_HIGH_ISO_NR -> highIsoNr
        CanonEosConstants.DPC_EOS_AF_MODE -> afMode
        CanonEosConstants.DPC_EOS_EVF_AF_MODE -> evfAfMode
        CanonEosConstants.DPC_EOS_EVF_DOF_PREVIEW -> dofPreview
        CanonEosConstants.DPC_EOS_MOVIE_PARAM -> movieParam
        CanonEosConstants.DPC_EOS_MOVIE_SOUND -> movieSound
        CanonEosConstants.DPC_EOS_AUTO_POWER_OFF -> PropertyRule.ENABLED
        else -> PropertyRule.ENABLED
    }
}

object EosRpCapabilities {
    // Canon EOS RP shutter code for 1/30s (minimum usable shutter in Movie mode)
    private const val SHUTTER_CODE_1_30 = 0x60
    private const val SHUTTER_CODE_BULB = 0x0C
    private const val AF_CODE_ONE_SHOT = 0x00

    fun forParams(params: CameraParameters): EosRpModeCapabilities {
        val mode = if (params.isVideoMode) EosRpDialMode.MOVIE else params.dialMode
        val label = mode.shortLabel
        val autoIsoActive = params.isoCode == 0x00

        // Check whether live camera firmware explicitly marked a list as restricted/empty
        val hasShutterLock = params.availableShutters.size == 1
        val hasApertureLock = params.availableApertures.size == 1

        val base = when (mode) {
            EosRpDialMode.M -> EosRpModeCapabilities(
                dialMode = mode,
                aperture = if (hasApertureLock) PropertyRule.locked("Fixed by lens") else PropertyRule.ENABLED,
                shutter = if (hasShutterLock) PropertyRule.locked("Fixed by camera") else PropertyRule.ENABLED,
                iso = PropertyRule.ENABLED,
                exposureComp = if (autoIsoActive) PropertyRule.ENABLED else PropertyRule.locked("Requires Auto ISO in M"),
                whiteBalance = PropertyRule.ENABLED,
                colorTempKelvin = PropertyRule.ENABLED,
                wbShift = PropertyRule.ENABLED,
                pictureStyle = PropertyRule.ENABLED,
                colorSpace = PropertyRule.ENABLED,
                imageFormat = PropertyRule.ENABLED,
                aspectRatio = PropertyRule.ENABLED,
                driveMode = PropertyRule.ENABLED,
                meteringMode = PropertyRule.ENABLED,
                highIsoNr = PropertyRule.ENABLED,
                afMode = PropertyRule.ENABLED,
                evfAfMode = PropertyRule.ENABLED,
                dofPreview = PropertyRule.ENABLED,
                movieParam = PropertyRule.locked("Switch dial to Movie"),
                movieSound = PropertyRule.locked("Switch dial to Movie"),
                canCaptureStill = true,
                canRecordCameraMovie = false,
                canUseHardwareEvfZoom = true,
            )

            EosRpDialMode.B -> EosRpModeCapabilities(
                dialMode = mode,
                aperture = if (hasApertureLock) PropertyRule.locked("Fixed by lens") else PropertyRule.ENABLED,
                shutter = PropertyRule.locked("Fixed to Bulb"),
                iso = PropertyRule.ENABLED,
                exposureComp = PropertyRule.locked("Not used in Bulb"),
                whiteBalance = PropertyRule.ENABLED,
                colorTempKelvin = PropertyRule.ENABLED,
                wbShift = PropertyRule.ENABLED,
                pictureStyle = PropertyRule.ENABLED,
                colorSpace = PropertyRule.ENABLED,
                imageFormat = PropertyRule.ENABLED,
                aspectRatio = PropertyRule.ENABLED,
                driveMode = PropertyRule.ENABLED,
                meteringMode = PropertyRule.locked("Not used in Bulb"),
                highIsoNr = PropertyRule.ENABLED,
                afMode = PropertyRule.ENABLED,
                evfAfMode = PropertyRule.ENABLED,
                dofPreview = PropertyRule.ENABLED,
                movieParam = PropertyRule.locked("Switch dial to Movie"),
                movieSound = PropertyRule.locked("Switch dial to Movie"),
                canCaptureStill = true,
                canRecordCameraMovie = false,
                canUseHardwareEvfZoom = true,
            )

            EosRpDialMode.AV -> EosRpModeCapabilities(
                dialMode = mode,
                aperture = if (hasApertureLock) PropertyRule.locked("Fixed by lens") else PropertyRule.ENABLED,
                shutter = PropertyRule.locked("Auto in Av mode"),
                iso = PropertyRule.ENABLED,
                exposureComp = PropertyRule.ENABLED,
                whiteBalance = PropertyRule.ENABLED,
                colorTempKelvin = PropertyRule.ENABLED,
                wbShift = PropertyRule.ENABLED,
                pictureStyle = PropertyRule.ENABLED,
                colorSpace = PropertyRule.ENABLED,
                imageFormat = PropertyRule.ENABLED,
                aspectRatio = PropertyRule.ENABLED,
                driveMode = PropertyRule.ENABLED,
                meteringMode = PropertyRule.ENABLED,
                highIsoNr = PropertyRule.ENABLED,
                afMode = PropertyRule.ENABLED,
                evfAfMode = PropertyRule.ENABLED,
                dofPreview = PropertyRule.ENABLED,
                movieParam = PropertyRule.locked("Switch dial to Movie"),
                movieSound = PropertyRule.locked("Switch dial to Movie"),
                canCaptureStill = true,
                canRecordCameraMovie = false,
                canUseHardwareEvfZoom = true,
            )

            EosRpDialMode.TV -> EosRpModeCapabilities(
                dialMode = mode,
                aperture = PropertyRule.locked("Auto in Tv mode"),
                shutter = if (hasShutterLock) PropertyRule.locked("Fixed by camera") else PropertyRule.ENABLED,
                iso = PropertyRule.ENABLED,
                exposureComp = PropertyRule.ENABLED,
                whiteBalance = PropertyRule.ENABLED,
                colorTempKelvin = PropertyRule.ENABLED,
                wbShift = PropertyRule.ENABLED,
                pictureStyle = PropertyRule.ENABLED,
                colorSpace = PropertyRule.ENABLED,
                imageFormat = PropertyRule.ENABLED,
                aspectRatio = PropertyRule.ENABLED,
                driveMode = PropertyRule.ENABLED,
                meteringMode = PropertyRule.ENABLED,
                highIsoNr = PropertyRule.ENABLED,
                afMode = PropertyRule.ENABLED,
                evfAfMode = PropertyRule.ENABLED,
                dofPreview = PropertyRule.ENABLED,
                movieParam = PropertyRule.locked("Switch dial to Movie"),
                movieSound = PropertyRule.locked("Switch dial to Movie"),
                canCaptureStill = true,
                canRecordCameraMovie = false,
                canUseHardwareEvfZoom = true,
            )

            EosRpDialMode.P -> EosRpModeCapabilities(
                dialMode = mode,
                aperture = PropertyRule.locked("Auto in P mode"),
                shutter = PropertyRule.locked("Auto in P mode"),
                iso = PropertyRule.ENABLED,
                exposureComp = PropertyRule.ENABLED,
                whiteBalance = PropertyRule.ENABLED,
                colorTempKelvin = PropertyRule.ENABLED,
                wbShift = PropertyRule.ENABLED,
                pictureStyle = PropertyRule.ENABLED,
                colorSpace = PropertyRule.ENABLED,
                imageFormat = PropertyRule.ENABLED,
                aspectRatio = PropertyRule.ENABLED,
                driveMode = PropertyRule.ENABLED,
                meteringMode = PropertyRule.ENABLED,
                highIsoNr = PropertyRule.ENABLED,
                afMode = PropertyRule.ENABLED,
                evfAfMode = PropertyRule.ENABLED,
                dofPreview = PropertyRule.ENABLED,
                movieParam = PropertyRule.locked("Switch dial to Movie"),
                movieSound = PropertyRule.locked("Switch dial to Movie"),
                canCaptureStill = true,
                canRecordCameraMovie = false,
                canUseHardwareEvfZoom = true,
            )

            EosRpDialMode.FV -> EosRpModeCapabilities(
                dialMode = mode,
                aperture = if (hasApertureLock) PropertyRule.locked("Fixed by lens") else PropertyRule.ENABLED,
                shutter = if (hasShutterLock) PropertyRule.locked("Fixed by camera") else PropertyRule.ENABLED,
                iso = PropertyRule.ENABLED,
                exposureComp = PropertyRule.ENABLED,
                whiteBalance = PropertyRule.ENABLED,
                colorTempKelvin = PropertyRule.ENABLED,
                wbShift = PropertyRule.ENABLED,
                pictureStyle = PropertyRule.ENABLED,
                colorSpace = PropertyRule.ENABLED,
                imageFormat = PropertyRule.ENABLED,
                aspectRatio = PropertyRule.ENABLED,
                driveMode = PropertyRule.ENABLED,
                meteringMode = PropertyRule.ENABLED,
                highIsoNr = PropertyRule.ENABLED,
                afMode = PropertyRule.ENABLED,
                evfAfMode = PropertyRule.ENABLED,
                dofPreview = PropertyRule.ENABLED,
                movieParam = PropertyRule.locked("Switch dial to Movie"),
                movieSound = PropertyRule.locked("Switch dial to Movie"),
                canCaptureStill = true,
                canRecordCameraMovie = false,
                canUseHardwareEvfZoom = true,
            )

            EosRpDialMode.A_PLUS -> EosRpModeCapabilities(
                dialMode = mode,
                aperture = PropertyRule.locked("Auto in A+"),
                shutter = PropertyRule.locked("Auto in A+"),
                iso = PropertyRule.locked("Auto in A+"),
                exposureComp = PropertyRule.locked("Auto in A+"),
                whiteBalance = PropertyRule.locked("Auto in A+"),
                colorTempKelvin = PropertyRule.locked("Auto in A+"),
                wbShift = PropertyRule.locked("Auto in A+"),
                pictureStyle = PropertyRule.locked("Auto in A+"),
                colorSpace = PropertyRule.locked("Fixed to sRGB in A+"),
                imageFormat = PropertyRule.ENABLED,
                aspectRatio = PropertyRule.ENABLED,
                driveMode = PropertyRule.ENABLED,
                meteringMode = PropertyRule.locked("Auto in A+"),
                highIsoNr = PropertyRule.locked("Auto in A+"),
                afMode = PropertyRule.locked("Auto in A+"),
                evfAfMode = PropertyRule.locked("Auto in A+"),
                dofPreview = PropertyRule.locked("Not available in A+"),
                movieParam = PropertyRule.locked("Switch dial to Movie"),
                movieSound = PropertyRule.locked("Switch dial to Movie"),
                canCaptureStill = true,
                canRecordCameraMovie = false,
                canUseHardwareEvfZoom = true,
            )

            EosRpDialMode.SCN -> EosRpModeCapabilities(
                dialMode = mode,
                aperture = PropertyRule.locked("Auto in SCN"),
                shutter = PropertyRule.locked("Auto in SCN"),
                iso = PropertyRule.locked("Auto in SCN"),
                exposureComp = PropertyRule.locked("Auto in SCN"),
                whiteBalance = PropertyRule.locked("Auto in SCN"),
                colorTempKelvin = PropertyRule.locked("Auto in SCN"),
                wbShift = PropertyRule.locked("Auto in SCN"),
                pictureStyle = PropertyRule.locked("Auto in SCN"),
                colorSpace = PropertyRule.locked("Fixed to sRGB in SCN"),
                imageFormat = PropertyRule.ENABLED,
                aspectRatio = PropertyRule.ENABLED,
                driveMode = PropertyRule.ENABLED,
                meteringMode = PropertyRule.locked("Auto in SCN"),
                highIsoNr = PropertyRule.locked("Auto in SCN"),
                afMode = PropertyRule.ENABLED,
                evfAfMode = PropertyRule.ENABLED,
                dofPreview = PropertyRule.locked("Not available in SCN"),
                movieParam = PropertyRule.locked("Switch dial to Movie"),
                movieSound = PropertyRule.locked("Switch dial to Movie"),
                canCaptureStill = true,
                canRecordCameraMovie = false,
                canUseHardwareEvfZoom = true,
            )

            EosRpDialMode.C1, EosRpDialMode.C2, EosRpDialMode.C3 -> EosRpModeCapabilities(
                dialMode = mode,
                aperture = if (hasApertureLock) PropertyRule.locked("Fixed in $label") else PropertyRule.ENABLED,
                shutter = if (hasShutterLock) PropertyRule.locked("Fixed in $label") else PropertyRule.ENABLED,
                iso = PropertyRule.ENABLED,
                exposureComp = PropertyRule.ENABLED,
                whiteBalance = PropertyRule.ENABLED,
                colorTempKelvin = PropertyRule.ENABLED,
                wbShift = PropertyRule.ENABLED,
                pictureStyle = PropertyRule.ENABLED,
                colorSpace = PropertyRule.ENABLED,
                imageFormat = PropertyRule.ENABLED,
                aspectRatio = PropertyRule.ENABLED,
                driveMode = PropertyRule.ENABLED,
                meteringMode = PropertyRule.ENABLED,
                highIsoNr = PropertyRule.ENABLED,
                afMode = PropertyRule.ENABLED,
                evfAfMode = PropertyRule.ENABLED,
                dofPreview = PropertyRule.ENABLED,
                movieParam = PropertyRule.locked("Switch dial to Movie"),
                movieSound = PropertyRule.locked("Switch dial to Movie"),
                canCaptureStill = true,
                canRecordCameraMovie = false,
                canUseHardwareEvfZoom = true,
            )

            EosRpDialMode.MOVIE -> EosRpModeCapabilities(
                dialMode = mode,
                aperture = if (hasApertureLock) PropertyRule.locked("Fixed by lens") else PropertyRule.ENABLED,
                shutter = if (hasShutterLock) PropertyRule.locked("Auto in Movie") else PropertyRule.ENABLED,
                iso = PropertyRule.ENABLED,
                exposureComp = PropertyRule.ENABLED,
                whiteBalance = PropertyRule.ENABLED,
                colorTempKelvin = PropertyRule.ENABLED,
                wbShift = PropertyRule.ENABLED,
                pictureStyle = PropertyRule.ENABLED,
                colorSpace = PropertyRule.locked("Not used in Movie"),
                imageFormat = PropertyRule.locked("Photo only"),
                aspectRatio = PropertyRule.locked("Fixed 16:9 in Movie"),
                driveMode = PropertyRule.locked("Photo only"),
                meteringMode = PropertyRule.locked("Photo only"),
                highIsoNr = PropertyRule.ENABLED,
                afMode = PropertyRule.ENABLED,
                evfAfMode = PropertyRule.ENABLED,
                dofPreview = PropertyRule.locked("Photo only"),
                movieParam = PropertyRule.ENABLED,
                movieSound = PropertyRule.ENABLED,
                canCaptureStill = false,
                canRecordCameraMovie = true,
                canUseHardwareEvfZoom = false, // EOS RP disables EVF hardware zoom reliably in Movie
            )
        }
        return base
    }

    /**
     * Combines the active shooting mode rules with the detected Canon camera's
     * hardware profile & live PTP DeviceInfo runtime capabilities.
     */
    fun forParamsAndCaps(
        params: CameraParameters,
        runtimeCaps: CanonRuntimeCapabilities?,
    ): EosRpModeCapabilities {
        val base = forParams(params)
        if (runtimeCaps == null) return base
        val shortName = runtimeCaps.profile.shortBadge
        val kelvinRule = if (base.colorTempKelvin.enabled && !runtimeCaps.supportsKelvinWb) {
            PropertyRule.locked("Not supported on $shortName")
        } else {
            base.colorTempKelvin
        }
        val wbShiftRule = if (base.wbShift.enabled && !runtimeCaps.supportsWbShift) {
            PropertyRule.locked("Not supported on $shortName")
        } else {
            base.wbShift
        }
        val colorSpaceRule = if (base.colorSpace.enabled && !runtimeCaps.supportsColorSpace) {
            PropertyRule.locked("Not supported on $shortName")
        } else {
            base.colorSpace
        }
        val canMovieEvfZoom = runtimeCaps.supportsHardwareEvfZoom && runtimeCaps.supportsMovieHardwareEvfZoom
        val hwEvfZoom = if (base.dialMode.isVideo) {
            canMovieEvfZoom
        } else {
            runtimeCaps.supportsHardwareEvfZoom
        }
        return base.copy(
            colorTempKelvin = kelvinRule,
            wbShift = wbShiftRule,
            colorSpace = colorSpaceRule,
            canUseHardwareEvfZoom = hwEvfZoom,
            supportsRemoteModeSwitch = runtimeCaps.supportsRemoteMovieSwitch,
        )
    }

    /**
     * Filters shutter options to what the EOS RP physically supports in the active mode:
     *  - Movie mode: removes Bulb and speeds slower than 1/30s (0x60).
     *  - Bulb mode: only Bulb (0x0C).
     */
    fun filterShuttersForMode(
        mode: EosRpDialMode,
        options: List<CanonEosConstants.EnumOption>,
    ): List<CanonEosConstants.EnumOption> = when (mode) {
        EosRpDialMode.MOVIE -> options.filter { it.code != SHUTTER_CODE_BULB && it.code >= SHUTTER_CODE_1_30 }
        EosRpDialMode.B -> options.filter { it.code == SHUTTER_CODE_BULB }
            .ifEmpty { listOf(CanonEosConstants.EnumOption(SHUTTER_CODE_BULB, "Bulb")) }
        else -> options.filter { it.code != SHUTTER_CODE_BULB } // Bulb has its own dial notch
    }

    /**
     * Filters shutter options for BOTH the active mode AND the detected camera's max shutter speed.
     */
    fun filterShuttersForModeAndCaps(
        mode: EosRpDialMode,
        options: List<CanonEosConstants.EnumOption>,
        runtimeCaps: CanonRuntimeCapabilities?,
    ): List<CanonEosConstants.EnumOption> {
        val modeFiltered = filterShuttersForMode(mode, options)
        if (runtimeCaps == null || mode == EosRpDialMode.B) return modeFiltered
        return CanonCameraProfiles.filterShuttersForProfile(modeFiltered, runtimeCaps.maxShutterCode)
            .ifEmpty { modeFiltered }
    }

    /**
     * Filters ISO options to the detected camera's supported range (always keeping Auto).
     */
    fun filterIsosForCaps(
        options: List<CanonEosConstants.EnumOption>,
        runtimeCaps: CanonRuntimeCapabilities?,
    ): List<CanonEosConstants.EnumOption> {
        if (runtimeCaps == null) return options
        return CanonCameraProfiles.filterIsosForProfile(
            options = options,
            minIsoCode = runtimeCaps.minIsoCode,
            maxIsoCode = runtimeCaps.maxIsoCode,
        ).ifEmpty { options }
    }

    /**
     * Hides C-RAW formats on bodies that only support uncompressed CR2/CR3 RAW.
     */
    fun filterImageFormatsForCaps(
        options: List<CanonEosConstants.EnumOption>,
        runtimeCaps: CanonRuntimeCapabilities?,
    ): List<CanonEosConstants.EnumOption> {
        if (runtimeCaps == null) return options
        return CanonCameraProfiles.filterImageFormatsForProfile(
            options = options,
            supportsCompressedRaw = runtimeCaps.supportsCompressedRaw,
        ).ifEmpty { options }
    }

    /**
     * Filters AF modes to what the camera supports in the active mode:
     *  - Movie mode: removes One-Shot AF (video uses Movie Servo AF or Manual Focus).
     */
    fun filterAfModesForMode(
        mode: EosRpDialMode,
        options: List<CanonEosConstants.EnumOption>,
    ): List<CanonEosConstants.EnumOption> = when (mode) {
        EosRpDialMode.MOVIE -> options.filter { it.code != AF_CODE_ONE_SHOT }
        else -> options
    }
}
