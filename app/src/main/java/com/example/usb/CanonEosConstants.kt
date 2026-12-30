package com.example.usb

/**
 * Standard PTP and Canon EOS vendor-extended USB opcodes, event codes,
 * property codes, and value lookup tables for compatible Canon EOS cameras
 * (USB VID 0x04A9 — EOS R, RP, M, DSLR, and Rebel series).
 */
object CanonEosConstants {
    const val CANON_VENDOR_ID = 0x04A9 // 1193
    const val CANON_EOS_RP_PRODUCT_ID = 0x32DA // 13018
    const val CANON_EOS_RP_PRODUCT_ID_ALT = 0x32E2 // 13026 (regional/firmware variant)

    // USB Interface class/subclass/protocol for Still Image (PTP/MTP)
    const val USB_CLASS_STILL_IMAGE = 6
    const val USB_SUBCLASS_PTP = 1
    const val USB_PROTOCOL_PTP = 1

    // PTP USB Container Types
    const val CONTAINER_COMMAND: Short = 0x0001
    const val CONTAINER_DATA: Short = 0x0002
    const val CONTAINER_RESPONSE: Short = 0x0003
    const val CONTAINER_EVENT: Short = 0x0004
    const val PTP_HEADER_SIZE = 12

    // Standard PTP Response Codes
    const val RC_OK = 0x2001
    const val RC_GENERAL_ERROR = 0x2002
    const val RC_SESSION_NOT_OPEN = 0x2003
    const val RC_INVALID_TRANSACTION_ID = 0x2004
    const val RC_OPERATION_NOT_SUPPORTED = 0x2005
    const val RC_PARAMETER_NOT_SUPPORTED = 0x2006
    const val RC_DEVICE_PROP_NOT_SUPPORTED = 0x200A
    const val RC_STORE_FULL = 0x200C
    const val RC_ACCESS_DENIED = 0x200F
    const val RC_INVALID_CODE_FORMAT = 0x2016
    const val RC_DEVICE_BUSY = 0x2019
    const val RC_INVALID_PARAMETER = 0x201D
    const val RC_SESSION_ALREADY_OPEN = 0x201E
    const val RC_OBJECT_NOT_READY = 0xA102

    // Standard PTP Operation Codes
    const val OC_GET_DEVICE_INFO = 0x1001
    const val OC_OPEN_SESSION = 0x1002
    const val OC_CLOSE_SESSION = 0x1003
    const val OC_GET_STORAGE_IDS = 0x1004
    const val OC_GET_STORAGE_INFO = 0x1005
    const val OC_GET_OBJECT_HANDLES = 0x1007
    const val OC_GET_OBJECT_INFO = 0x1008
    const val OC_GET_OBJECT = 0x1009
    const val OC_GET_THUMB = 0x100A

    // Canon EOS Vendor Operation Codes
    const val OC_EOS_SET_DEVICE_PROP_VALUE_EX = 0x9110
    const val OC_EOS_SET_REMOTE_MODE = 0x9114
    const val OC_EOS_SET_EVENT_MODE = 0x9115
    const val OC_EOS_GET_EVENT = 0x9116
    const val OC_EOS_TRANSFER_COMPLETE = 0x9117
    const val OC_EOS_CANCEL_TRANSFER = 0x9118
    const val OC_EOS_UI_LOCK = 0x911B
    const val OC_EOS_UI_UNLOCK = 0x911C
    const val OC_EOS_KEEP_DEVICE_ON = 0x911D
    const val OC_EOS_REMOTE_RELEASE_ON = 0x9128
    const val OC_EOS_REMOTE_RELEASE_OFF = 0x9129
    const val OC_EOS_GET_VIEWFINDER_DATA = 0x9153
    const val OC_EOS_DO_AF = 0x9154
    const val OC_EOS_DRIVE_LENS = 0x9155
    const val OC_EOS_SET_LV_ZOOM = 0x9158
    const val OC_EOS_SET_LV_ZOOM_POS = 0x9159
    const val OC_EOS_SET_LV_AF_FRAME = 0x915A
    const val OC_EOS_TOUCH_AF_POSITION = 0x915B
    const val OC_EOS_AF_CANCEL = 0x9160
    const val OC_EOS_MOVIE_SELECT_SW_ON = 0x91A8
    const val OC_EOS_MOVIE_SELECT_SW_OFF = 0x91A9

    // Canon EOS Event Block Codes (inside EOS_GetEvent response data)
    const val EC_EOS_OBJECT_ADDED_EX = 0xC181
    const val EC_EOS_PROP_VALUE_CHANGED = 0xC189
    const val EC_EOS_AVAIL_LIST_CHANGED = 0xC18A
    const val EC_EOS_RECORDING_TIME = 0xC195
    const val EC_EOS_AF_RESULT = 0xC1A3

    // Canon EOS Device Property Codes
    const val DPC_EOS_APERTURE = 0xD101
    const val DPC_EOS_SHUTTER_SPEED = 0xD102
    const val DPC_EOS_ISO = 0xD103
    const val DPC_EOS_EXPOSURE_COMP = 0xD104
    const val DPC_EOS_SHOOTING_MODE = 0xD105
    const val DPC_EOS_AE_MODE_DIAL = 0xD138
    const val DPC_EOS_AE_MODE_CUSTOM = 0xD139
    const val DPC_EOS_DRIVE_MODE = 0xD106
    const val DPC_EOS_METERING_MODE = 0xD107
    const val DPC_EOS_AF_MODE = 0xD108
    const val DPC_EOS_WHITE_BALANCE = 0xD109
    const val DPC_EOS_COLOR_TEMP = 0xD10A
    const val DPC_EOS_WB_SHIFT_AB = 0xD10B
    const val DPC_EOS_WB_SHIFT_GM = 0xD10C
    const val DPC_EOS_HIGH_ISO_NR = 0xD178
    const val DPC_EOS_PICTURE_STYLE = 0xD110
    const val DPC_EOS_BATTERY_LEVEL = 0xD111
    const val DPC_EOS_COLOR_SPACE = 0xD10F
    const val DPC_EOS_AVAILABLE_SHOTS = 0xD11B
    const val DPC_EOS_IMAGE_FORMAT = 0xD120
    const val DPC_EOS_EVF_OUTPUT_DEVICE = 0xD1B0
    const val DPC_EOS_EVF_MODE = 0xD1B1
    const val DPC_EOS_EVF_DOF_PREVIEW = 0xD1B2
    const val DPC_EOS_EVF_COLOR_TEMP = 0xD1B6
    const val DPC_EOS_EVF_ZOOM = 0xD1B4
    const val DPC_EOS_EVF_AF_MODE = 0xD1BA
    const val DPC_EOS_MOVIE_SERVO_AF = 0xD179
    const val DPC_EOS_CONTINUOUS_AF = 0xD1C9
    const val DPC_EOS_RECORD_STATE = 0xD1B8
    const val DPC_EOS_AUTO_POWER_OFF = 0xD114
    const val DPC_EOS_MOV_SIZE = 0xD1BB
    const val DPC_EOS_MOVIE_PARAM = 0xD1BE
    const val DPC_EOS_MOVIE_PARAM2 = 0xD1CA
    const val DPC_EOS_MOVIE_PARAM3 = 0xD1CC
    const val DPC_EOS_MOVIE_PARAM4 = 0xD1CD
    const val DPC_EOS_MOVIE_SOUND = 0xD195
    const val DPC_EOS_ASPECT_RATIO = 0xD1D0

    // EVF Output Device bitmask
    const val EVF_OUTPUT_OFF = 0x00
    const val EVF_OUTPUT_TFT = 0x01
    const val EVF_OUTPUT_PC = 0x02
    const val EVF_OUTPUT_TFT_AND_PC = 0x03

    // Remote Release Button Stages
    const val RELEASE_HALF_PRESS = 0x01
    const val RELEASE_FULL_PRESS = 0x02

    // Drive Lens Step Values
    const val LENS_NEAR_1 = 0x0001
    const val LENS_NEAR_2 = 0x0002
    const val LENS_NEAR_3 = 0x0003
    const val LENS_FAR_1 = 0x8001
    const val LENS_FAR_2 = 0x8002
    const val LENS_FAR_3 = 0x8003

    // PTP Object Formats
    const val OF_EXIF_JPEG = 0x3801
    const val OF_CR2_OR_CR3_RAW = 0xB103
    const val OF_MP4_MOVIE = 0xB982
    const val OF_MOV_MOVIE = 0x300D

    data class EnumOption(val code: Int, val label: String)

    val APERTURE_OPTIONS = listOf(
        EnumOption(0x0D, "f/1.2"),
        EnumOption(0x10, "f/1.4"),
        EnumOption(0x13, "f/1.6"),
        EnumOption(0x15, "f/1.8"),
        EnumOption(0x18, "f/2.0"),
        EnumOption(0x1B, "f/2.2"),
        EnumOption(0x1D, "f/2.5"),
        EnumOption(0x20, "f/2.8"),
        EnumOption(0x23, "f/3.2"),
        EnumOption(0x25, "f/3.5"),
        EnumOption(0x28, "f/4.0"),
        EnumOption(0x2B, "f/4.5"),
        EnumOption(0x2D, "f/5.0"),
        EnumOption(0x30, "f/5.6"),
        EnumOption(0x33, "f/6.3"),
        EnumOption(0x35, "f/7.1"),
        EnumOption(0x38, "f/8.0"),
        EnumOption(0x3B, "f/9.0"),
        EnumOption(0x3D, "f/10"),
        EnumOption(0x40, "f/11"),
        EnumOption(0x43, "f/13"),
        EnumOption(0x45, "f/14"),
        EnumOption(0x48, "f/16"),
        EnumOption(0x4B, "f/18"),
        EnumOption(0x4D, "f/20"),
        EnumOption(0x50, "f/22"),
        EnumOption(0x55, "f/29"),
        EnumOption(0x58, "f/32"),
    )

    val SHUTTER_OPTIONS = listOf(
        EnumOption(0x0C, "Bulb"),
        EnumOption(0x10, "30\""),
        EnumOption(0x13, "25\""),
        EnumOption(0x15, "20\""),
        EnumOption(0x18, "15\""),
        EnumOption(0x1B, "13\""),
        EnumOption(0x1D, "10\""),
        EnumOption(0x20, "8\""),
        EnumOption(0x23, "6\""),
        EnumOption(0x25, "5\""),
        EnumOption(0x28, "4\""),
        EnumOption(0x2B, "3.2\""),
        EnumOption(0x2D, "2.5\""),
        EnumOption(0x30, "2\""),
        EnumOption(0x33, "1.6\""),
        EnumOption(0x35, "1.3\""),
        EnumOption(0x38, "1\""),
        EnumOption(0x3B, "0.8\""),
        EnumOption(0x3D, "0.6\""),
        EnumOption(0x40, "0.5\""),
        EnumOption(0x43, "0.4\""),
        EnumOption(0x45, "0.3\""),
        EnumOption(0x48, "1/4"),
        EnumOption(0x4B, "1/5"),
        EnumOption(0x4D, "1/6"),
        EnumOption(0x50, "1/8"),
        EnumOption(0x53, "1/10"),
        EnumOption(0x55, "1/13"),
        EnumOption(0x58, "1/15"),
        EnumOption(0x5B, "1/20"),
        EnumOption(0x5D, "1/25"),
        EnumOption(0x60, "1/30"),
        EnumOption(0x63, "1/40"),
        EnumOption(0x65, "1/50"),
        EnumOption(0x68, "1/60"),
        EnumOption(0x6B, "1/80"),
        EnumOption(0x6D, "1/100"),
        EnumOption(0x70, "1/125"),
        EnumOption(0x73, "1/160"),
        EnumOption(0x75, "1/200"),
        EnumOption(0x78, "1/250"),
        EnumOption(0x7B, "1/320"),
        EnumOption(0x7D, "1/400"),
        EnumOption(0x80, "1/500"),
        EnumOption(0x83, "1/640"),
        EnumOption(0x85, "1/800"),
        EnumOption(0x88, "1/1000"),
        EnumOption(0x8B, "1/1250"),
        EnumOption(0x8D, "1/1600"),
        EnumOption(0x90, "1/2000"),
        EnumOption(0x93, "1/2500"),
        EnumOption(0x95, "1/3200"),
        EnumOption(0x98, "1/4000"),
        EnumOption(0x9B, "1/5000"),
        EnumOption(0x9D, "1/6400"),
        EnumOption(0xA0, "1/8000"),
        EnumOption(0xA8, "1/16000"),
    )

    val ISO_OPTIONS = listOf(
        EnumOption(0x00, "Auto"),
        EnumOption(0x40, "50"),
        EnumOption(0x48, "100"),
        EnumOption(0x4B, "125"),
        EnumOption(0x4D, "160"),
        EnumOption(0x50, "200"),
        EnumOption(0x53, "250"),
        EnumOption(0x55, "320"),
        EnumOption(0x58, "400"),
        EnumOption(0x5B, "500"),
        EnumOption(0x5D, "640"),
        EnumOption(0x60, "800"),
        EnumOption(0x63, "1000"),
        EnumOption(0x65, "1250"),
        EnumOption(0x68, "1600"),
        EnumOption(0x6B, "2000"),
        EnumOption(0x6D, "2500"),
        EnumOption(0x70, "3200"),
        EnumOption(0x73, "4000"),
        EnumOption(0x75, "5000"),
        EnumOption(0x78, "6400"),
        EnumOption(0x7B, "8000"),
        EnumOption(0x7D, "10000"),
        EnumOption(0x80, "12800"),
        EnumOption(0x83, "16000"),
        EnumOption(0x85, "20000"),
        EnumOption(0x88, "25600"),
        EnumOption(0x90, "40000"),
        EnumOption(0x98, "51200"),
        EnumOption(0xA0, "102400"),
        EnumOption(0xA8, "204800"),
    )

    val EXPOSURE_COMP_OPTIONS = listOf(
        EnumOption(0xE8, "-3.0"),
        EnumOption(0xEB, "-2.7"),
        EnumOption(0xED, "-2.3"),
        EnumOption(0xF0, "-2.0"),
        EnumOption(0xF3, "-1.7"),
        EnumOption(0xF5, "-1.3"),
        EnumOption(0xF8, "-1.0"),
        EnumOption(0xFB, "-0.7"),
        EnumOption(0xFD, "-0.3"),
        EnumOption(0x00, "0.0"),
        EnumOption(0x03, "+0.3"),
        EnumOption(0x05, "+0.7"),
        EnumOption(0x08, "+1.0"),
        EnumOption(0x0B, "+1.3"),
        EnumOption(0x0D, "+1.7"),
        EnumOption(0x10, "+2.0"),
        EnumOption(0x13, "+2.3"),
        EnumOption(0x15, "+2.7"),
        EnumOption(0x18, "+3.0"),
    )

    val WHITE_BALANCE_OPTIONS = listOf(
        EnumOption(0x00, "AWB"),
        EnumOption(0x17, "AWB-W"),
        EnumOption(0x01, "Daylight"),
        EnumOption(0x08, "Shade"),
        EnumOption(0x02, "Cloudy"),
        EnumOption(0x03, "Tungsten"),
        EnumOption(0x04, "Fluorescent"),
        EnumOption(0x05, "Flash"),
        EnumOption(0x06, "Custom"),
        EnumOption(0x09, "Kelvin"),
    )

    val COLOR_TEMP_OPTIONS = listOf(
        EnumOption(2500, "2500K"),
        EnumOption(2800, "2800K"),
        EnumOption(3000, "3000K"),
        EnumOption(3200, "3200K"),
        EnumOption(3600, "3600K"),
        EnumOption(4000, "4000K"),
        EnumOption(4300, "4300K"),
        EnumOption(4800, "4800K"),
        EnumOption(5000, "5000K"),
        EnumOption(5200, "5200K"),
        EnumOption(5500, "5500K"),
        EnumOption(5600, "5600K"),
        EnumOption(6000, "6000K"),
        EnumOption(6500, "6500K"),
        EnumOption(7000, "7000K"),
        EnumOption(7500, "7500K"),
        EnumOption(8000, "8000K"),
        EnumOption(9000, "9000K"),
        EnumOption(10000, "10000K"),
    )

    val WB_SHIFT_OPTIONS = (-9..9).map { step ->
        val label = when {
            step > 0 -> "+$step"
            else -> "$step"
        }
        EnumOption(step, label)
    }

    val PICTURE_STYLE_OPTIONS = listOf(
        EnumOption(0x87, "Auto"),
        EnumOption(0x81, "Standard"),
        EnumOption(0x82, "Portrait"),
        EnumOption(0x83, "Landscape"),
        EnumOption(0x88, "Fine Detail"),
        EnumOption(0x84, "Neutral"),
        EnumOption(0x85, "Faithful"),
        EnumOption(0x86, "Monochrome"),
        EnumOption(0x21, "User 1"),
        EnumOption(0x22, "User 2"),
        EnumOption(0x23, "User 3"),
    )

    val COLOR_SPACE_OPTIONS = listOf(
        EnumOption(0x01, "sRGB"),
        EnumOption(0x02, "AdobeRGB"),
    )

    // Verified libgphoto2 Canon EOS ImageFormat (0xD120) 16-bit packed codes:
    // high byte = primary format ((size << 4) | comp, RAW flag |= 0x08), low byte = secondary (0xFF = single).
    val IMAGE_FORMAT_OPTIONS = listOf(
        EnumOption(0x03FF, "L Fine"),
        EnumOption(0x02FF, "L Norm"),
        EnumOption(0x13FF, "M Fine"),
        EnumOption(0x12FF, "M Norm"),
        EnumOption(0xD3FF, "S1 Fine"),
        EnumOption(0xD2FF, "S1 Norm"),
        EnumOption(0xE3FF, "S2"),
        EnumOption(0x0CFF, "RAW"),
        EnumOption(0x0BFF, "C-RAW"),
        EnumOption(0x0C03, "RAW+L"),
        EnumOption(0x0B03, "C-RAW+L"),
    )

    val MOVIE_PARAM_OPTIONS = listOf(
        EnumOption(0x0101, "4K 24p"),
        EnumOption(0x0102, "4K 25p"),
        EnumOption(0x0201, "1080 24p"),
        EnumOption(0x0202, "1080 25p"),
        EnumOption(0x0203, "1080 30p"),
        EnumOption(0x0204, "1080 50p"),
        EnumOption(0x0205, "1080 60p"),
        EnumOption(0x0305, "720 60p"),
    )

    val MOVIE_SOUND_OPTIONS = listOf(
        EnumOption(0x00, "Auto"),
        EnumOption(0x01, "Manual"),
        EnumOption(0x02, "Disable"),
    )

    val ASPECT_RATIO_OPTIONS = listOf(
        EnumOption(0x00, "3:2"),
        EnumOption(0x01, "4:3"),
        EnumOption(0x02, "16:9"),
        EnumOption(0x03, "1:1"),
    )

    // Verified against libgphoto2 canon-eos-r.txt (0xD178 suppval: [3, 1, 0, 2, 4])
    val HIGH_ISO_NR_OPTIONS = listOf(
        EnumOption(0x03, "Off"),
        EnumOption(0x01, "Low"),
        EnumOption(0x00, "Standard"),
        EnumOption(0x02, "High"),
        EnumOption(0x04, "Multi-Shot"),
    )

    val AUTO_POWER_OFF_OPTIONS = listOf(
        EnumOption(30, "30s"),
        EnumOption(60, "1m"),
        EnumOption(120, "2m"),
        EnumOption(240, "4m"),
        EnumOption(480, "8m"),
        EnumOption(900, "15m"),
        EnumOption(0, "Off"),
    )

    val DRIVE_MODE_OPTIONS = listOf(
        EnumOption(0x00, "Single"),
        EnumOption(0x01, "High Burst"),
        EnumOption(0x04, "Low Burst"),
        EnumOption(0x10, "Timer 10s"),
        EnumOption(0x11, "Timer 2s"),
    )

    val METERING_MODE_OPTIONS = listOf(
        EnumOption(0x03, "Evaluative"),
        EnumOption(0x04, "Partial"),
        EnumOption(0x01, "Spot"),
        EnumOption(0x05, "Center-Avg"),
    )

    val AF_MODE_OPTIONS = listOf(
        EnumOption(0x00, "One-Shot"),
        EnumOption(0x01, "Servo AF"),
        EnumOption(0x03, "Manual"),
    )

    val EVF_AF_MODE_OPTIONS = listOf(
        EnumOption(0x00, "Face+Track"),
        EnumOption(0x01, "1-Pt AF"),
        EnumOption(0x03, "Spot AF"),
        EnumOption(0x04, "Expand"),
        EnumOption(0x06, "Zone AF"),
    )

    val SHOOTING_MODE_LABELS = mapOf(
        0x00 to "P",
        0x01 to "Tv",
        0x02 to "Av",
        0x03 to "M",
        0x04 to "B",
        0x07 to "C1",
        0x07 to "C1",
        0x09 to "A+",
        0x10 to "C2",
        0x11 to "C3",
        0x14 to "Movie",
        0x16 to "A+",
        0x19 to "SCN",
        0x37 to "Fv",
    )

    val VIDEO_SHOOTING_MODES = setOf(0x14)

    fun isVideoShootingMode(code: Int): Boolean = code in VIDEO_SHOOTING_MODES

    fun formatAperture(code: Int): String =
        APERTURE_OPTIONS.find { it.code == code }?.label ?: if (code == 0) "--" else "f/?"

    fun formatShutter(code: Int): String =
        SHUTTER_OPTIONS.find { it.code == code }?.label ?: if (code == 0) "--" else "0x${code.toString(16)}"

    fun formatIso(code: Int): String =
        ISO_OPTIONS.find { it.code == code }?.label ?: if (code == 0) "Auto" else "ISO $code"

    fun formatExposureComp(code: Int): String =
        EXPOSURE_COMP_OPTIONS.find { it.code == (code and 0xFF) }?.label ?: "0.0"

    fun formatWhiteBalance(code: Int): String =
        WHITE_BALANCE_OPTIONS.find { it.code == code }?.label ?: "AWB"

    fun formatColorTemp(kelvin: Int): String =
        if (kelvin in 2000..12000) "${kelvin}K" else "5200K"

    fun formatPictureStyle(code: Int): String =
        PICTURE_STYLE_OPTIONS.find { it.code == code }?.label ?: "Standard"

    fun formatPictureStyleShort(code: Int): String = when (code) {
        0x87 -> "Auto"
        0x81 -> "Std"
        0x82 -> "Port"
        0x83 -> "Land"
        0x88 -> "Fine"
        0x84 -> "Ntl"
        0x85 -> "Fth"
        0x86 -> "Mono"
        0x21 -> "U1"
        0x22 -> "U2"
        0x23 -> "U3"
        else -> "Std"
    }

    fun formatColorSpace(code: Int): String =
        COLOR_SPACE_OPTIONS.find { it.code == code }?.label ?: "sRGB"

    fun formatImageFormat(code: Int): String =
        IMAGE_FORMAT_OPTIONS.find { it.code == code }?.label ?: "0x${code.toString(16).uppercase()}"

    fun formatMovieParam(code: Int): String =
        MOVIE_PARAM_OPTIONS.find { it.code == code }?.label ?: "0x${code.toString(16).uppercase()}"

    fun formatMovieSound(code: Int): String =
        MOVIE_SOUND_OPTIONS.find { it.code == code }?.label ?: "Auto"

    fun formatAspectRatio(code: Int): String =
        ASPECT_RATIO_OPTIONS.find { it.code == code }?.label ?: "3:2"

    fun formatHighIsoNr(code: Int): String =
        HIGH_ISO_NR_OPTIONS.find { it.code == code }?.label ?: "Standard"

    fun formatAutoPowerOff(sec: Int): String =
        AUTO_POWER_OFF_OPTIONS.find { it.code == sec }?.label ?: "${sec}s"

    fun formatDriveMode(code: Int): String =
        DRIVE_MODE_OPTIONS.find { it.code == code }?.label ?: "Single"

    fun formatMeteringMode(code: Int): String =
        METERING_MODE_OPTIONS.find { it.code == code }?.label ?: "Evaluative"

    fun formatAfMode(code: Int): String =
        AF_MODE_OPTIONS.find { it.code == code }?.label ?: "One-Shot"

    fun formatEvfAfMode(code: Int): String =
        EVF_AF_MODE_OPTIONS.find { it.code == code }?.label ?: "Face+Track"

    fun formatShootingMode(code: Int): String =
        SHOOTING_MODE_LABELS[code] ?: if (code == 0) "P" else "Mode ${code.toString(16).uppercase()}"

    fun propertyLabel(code: Int): String = when (code) {
        DPC_EOS_APERTURE -> "Aperture"
        DPC_EOS_SHUTTER_SPEED -> "Shutter speed"
        DPC_EOS_ISO -> "ISO"
        DPC_EOS_EXPOSURE_COMP -> "Exposure comp"
        DPC_EOS_WHITE_BALANCE -> "White balance"
        DPC_EOS_COLOR_TEMP -> "Color temp"
        DPC_EOS_WB_SHIFT_AB -> "WB Shift A/B"
        DPC_EOS_WB_SHIFT_GM -> "WB Shift G/M"
        DPC_EOS_PICTURE_STYLE -> "Picture Style"
        DPC_EOS_COLOR_SPACE -> "Color Space"
        DPC_EOS_IMAGE_FORMAT -> "Image Quality"
        DPC_EOS_AE_MODE_DIAL -> "Mode Dial"
        DPC_EOS_MOV_SIZE -> "Movie Size"
        DPC_EOS_MOVIE_PARAM -> "Video Res/FPS"
        DPC_EOS_MOVIE_PARAM4 -> "Video Res/FPS (R/RP)"
        DPC_EOS_MOVIE_SOUND -> "Movie Sound"
        DPC_EOS_ASPECT_RATIO -> "Aspect Ratio"
        DPC_EOS_HIGH_ISO_NR -> "High ISO NR"
        DPC_EOS_AUTO_POWER_OFF -> "Auto Power Off"
        DPC_EOS_DRIVE_MODE -> "Drive Mode"
        DPC_EOS_METERING_MODE -> "Metering"
        DPC_EOS_AF_MODE -> "AF Mode"
        DPC_EOS_EVF_AF_MODE -> "LV AF Method"
        DPC_EOS_MOVIE_SERVO_AF -> "Movie Servo AF"
        DPC_EOS_CONTINUOUS_AF -> "Continuous AF"
        DPC_EOS_EVF_DOF_PREVIEW -> "DoF Preview"
        else -> "Setting"
    }

    fun describeWriteError(propCode: Int, responseCode: Int, modeLabel: String): String {
        val name = propertyLabel(propCode)
        return when (responseCode) {
            RC_DEVICE_BUSY -> "$name: camera busy — wait a moment and retry"
            RC_OPERATION_NOT_SUPPORTED, RC_DEVICE_PROP_NOT_SUPPORTED ->
                "$name not adjustable over USB on this firmware"
            RC_PARAMETER_NOT_SUPPORTED, RC_INVALID_PARAMETER, RC_INVALID_CODE_FORMAT ->
                "$name value not allowed in $modeLabel mode"
            RC_ACCESS_DENIED -> "$name locked by camera switch/menu"
            else -> "$name rejected in $modeLabel (${responseCodeLabel(responseCode)})"
        }
    }

    fun responseCodeLabel(code: Int): String = when (code) {
        RC_OK -> "OK"
        RC_GENERAL_ERROR -> "General Error"
        RC_SESSION_NOT_OPEN -> "Session Not Open"
        RC_INVALID_TRANSACTION_ID -> "Invalid Transaction"
        RC_OPERATION_NOT_SUPPORTED -> "Not Supported"
        RC_PARAMETER_NOT_SUPPORTED -> "Value Not Supported"
        RC_DEVICE_PROP_NOT_SUPPORTED -> "Prop Not Supported"
        RC_STORE_FULL -> "Card Full"
        RC_ACCESS_DENIED -> "Access Denied"
        RC_INVALID_CODE_FORMAT -> "Invalid Format"
        RC_DEVICE_BUSY -> "Camera Busy"
        RC_INVALID_PARAMETER -> "Invalid Value"
        RC_SESSION_ALREADY_OPEN -> "Session Open"
        RC_OBJECT_NOT_READY -> "Object Not Ready"
        else -> "0x${code.toString(16).uppercase()}"
    }
}

