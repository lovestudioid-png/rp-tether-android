package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.cinema.AnamorphicDesqueeze
import com.example.cinema.AndroidExternalCodec
import com.example.cinema.AspectMatte
import com.example.cinema.ImageFlipMode
import com.example.cinema.LutEngine
import com.example.cinema.ScopeMode
import com.example.cinema.ScopeSize
import com.example.cinema.VideoSourceMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.monitorDataStore by preferencesDataStore(name = "rp_tether_settings")

enum class GridOverlayMode(val label: String) {
    NONE("Off"),
    THIRDS("3x3"),
    GOLDEN("Golden"),
    CROSSHAIR("Center"),
}

data class MonitorPreferences(
    val gridMode: GridOverlayMode = GridOverlayMode.THIRDS,
    val showHistogram: Boolean = true,
    val showFocusPeaking: Boolean = false,
    val showZebra: Boolean = false,
    val zebraIreThreshold: Int = 95,
    val showLevelLine: Boolean = true,
    val autoSaveCaptures: Boolean = true,
    val keepScreenAwake: Boolean = true,
    val liveViewFpsCap: Int = 24,
    // Cinema standard monitor facilities
    val scopeMode: ScopeMode = ScopeMode.HISTOGRAM,
    val scopeSize: ScopeSize = ScopeSize.MEDIUM,
    val selectedLutId: String = LutEngine.LUT_NONE_ID,
    val lutIntensity: Float = 1.0f,
    val lutSplitCompare: Boolean = false,
    val showFalseColor: Boolean = false,
    val showBlueOnly: Boolean = false,
    val aspectMatte: AspectMatte = AspectMatte.NONE,
    val matteOpacity: Float = 0.72f,
    val showSafeZones: Boolean = false,
    val anamorphicDesqueeze: AnamorphicDesqueeze = AnamorphicDesqueeze.OFF,
    val flipMode: ImageFlipMode = ImageFlipMode.NORMAL,
    val cleanHudMode: Boolean = false,
    // In-app USB-C proxy MP4 recording settings
    val proxyEnabled: Boolean = false,
    val proxyBakeLut: Boolean = true,
    val proxyBakeDesqueeze: Boolean = true,
    val proxyBitrateMbps: Int = 2,
    // Record full app UI (scopes, dials, menus) via MediaProjection for tutorials
    val proxyIncludeUi: Boolean = false,
    // Persisted raw 0xD105 -> EosRpDialMode mappings learned from rotating the physical dial (legacy EOS RP)
    val dialCodeMapEncoded: String = "",
    // Per-model persisted dial maps encoded as "profileId|code=MODE,code=MODE;profileId2|..."
    val dialCodeMapsEncoded: String = "",
    // Synced phone gyroscope + accelerometer (.gcsv) logging for Gyroflow
    val gyroLogEnabled: Boolean = true,
    // Dedicated 9:16 vertical filming UI transformation
    val verticalMode: Boolean = false,
    // Preview rotation for vertical L-bracket rigs: 0, 90, or 270 degrees
    val verticalPreviewRotation: Int = 0,
    // Field-shooting ergonomics: outdoor max screen brightness & hardware volume key shutter/REC
    val highBrightnessBoost: Boolean = false,
    val volumeShutterEnabled: Boolean = false,
    // v2 HDMI / UVC capture card external recording settings
    val videoSourceMode: VideoSourceMode = VideoSourceMode.USB_EVF,
    val hdmiCameraId: String = "",
    val hdmiCodec: AndroidExternalCodec = AndroidExternalCodec.HEVC_MASTER,
    val hdmiRecordAudio: Boolean = true,
    val hdmiTargetFps: Int = 30,
    val usbControlOnlyMode: Boolean = false,
    val syncCameraSdRec: Boolean = false,
)

class MonitorPreferencesRepository(private val context: Context) {
    private object Keys {
        val GRID_MODE = intPreferencesKey("grid_mode")
        val SHOW_HISTOGRAM = booleanPreferencesKey("show_histogram")
        val SHOW_PEAKING = booleanPreferencesKey("show_peaking")
        val SHOW_ZEBRA = booleanPreferencesKey("show_zebra")
        val ZEBRA_IRE = intPreferencesKey("zebra_ire")
        val SHOW_LEVEL = booleanPreferencesKey("show_level")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
        val KEEP_AWAKE = booleanPreferencesKey("keep_awake")
        val FPS_CAP = intPreferencesKey("fps_cap")
        val SCOPE_MODE = intPreferencesKey("scope_mode")
        val SCOPE_SIZE = intPreferencesKey("scope_size")
        val LUT_ID = stringPreferencesKey("lut_id")
        val LUT_INTENSITY = floatPreferencesKey("lut_intensity")
        val LUT_SPLIT = booleanPreferencesKey("lut_split")
        val FALSE_COLOR = booleanPreferencesKey("false_color")
        val BLUE_ONLY = booleanPreferencesKey("blue_only")
        val ASPECT_MATTE = intPreferencesKey("aspect_matte")
        val MATTE_OPACITY = floatPreferencesKey("matte_opacity")
        val SAFE_ZONES = booleanPreferencesKey("safe_zones")
        val ANAMORPHIC = intPreferencesKey("anamorphic")
        val FLIP_MODE = intPreferencesKey("flip_mode")
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val PROXY_BAKE_LUT = booleanPreferencesKey("proxy_bake_lut")
        val PROXY_BAKE_DESQUEEZE = booleanPreferencesKey("proxy_bake_desqueeze")
        val PROXY_BITRATE_MBPS = intPreferencesKey("proxy_bitrate_mbps")
        val PROXY_INCLUDE_UI = booleanPreferencesKey("proxy_include_ui")
        val DIAL_CODE_MAP = stringPreferencesKey("dial_code_map")
        val DIAL_CODE_MAPS_BY_MODEL = stringPreferencesKey("dial_code_maps_by_model")
        val GYRO_LOG_ENABLED = booleanPreferencesKey("gyro_log_enabled")
        val VERTICAL_MODE = booleanPreferencesKey("vertical_mode")
        val VERTICAL_PREVIEW_ROTATION = intPreferencesKey("vertical_preview_rotation")
        val HIGH_BRIGHTNESS_BOOST = booleanPreferencesKey("high_brightness_boost")
        val VOLUME_SHUTTER_ENABLED = booleanPreferencesKey("volume_shutter_enabled")
        val VIDEO_SOURCE_MODE = intPreferencesKey("video_source_mode")
        val HDMI_CAMERA_ID = stringPreferencesKey("hdmi_camera_id")
        val HDMI_CODEC = intPreferencesKey("hdmi_codec")
        val HDMI_RECORD_AUDIO = booleanPreferencesKey("hdmi_record_audio")
        val HDMI_TARGET_FPS = intPreferencesKey("hdmi_target_fps")
        val USB_CONTROL_ONLY = booleanPreferencesKey("usb_control_only_mode")
        val SYNC_CAMERA_SD_REC = booleanPreferencesKey("sync_camera_sd_rec")
    }

    val preferences: Flow<MonitorPreferences> = context.monitorDataStore.data.map { prefs ->
        val gridIndex = (prefs[Keys.GRID_MODE] ?: GridOverlayMode.THIRDS.ordinal)
            .coerceIn(0, GridOverlayMode.entries.lastIndex)
        val scopeIndex = (prefs[Keys.SCOPE_MODE] ?: ScopeMode.HISTOGRAM.ordinal)
            .coerceIn(0, ScopeMode.entries.lastIndex)
        val scopeSizeIndex = (prefs[Keys.SCOPE_SIZE] ?: ScopeSize.MEDIUM.ordinal)
            .coerceIn(0, ScopeSize.entries.lastIndex)
        val matteIndex = (prefs[Keys.ASPECT_MATTE] ?: AspectMatte.NONE.ordinal)
            .coerceIn(0, AspectMatte.entries.lastIndex)
        val anaIndex = (prefs[Keys.ANAMORPHIC] ?: AnamorphicDesqueeze.OFF.ordinal)
            .coerceIn(0, AnamorphicDesqueeze.entries.lastIndex)
        val flipIndex = (prefs[Keys.FLIP_MODE] ?: ImageFlipMode.NORMAL.ordinal)
            .coerceIn(0, ImageFlipMode.entries.lastIndex)
        val sourceIndex = (prefs[Keys.VIDEO_SOURCE_MODE] ?: VideoSourceMode.USB_EVF.ordinal)
            .coerceIn(0, VideoSourceMode.entries.lastIndex)
        val codecIndex = (prefs[Keys.HDMI_CODEC] ?: AndroidExternalCodec.HEVC_MASTER.ordinal)
            .coerceIn(0, AndroidExternalCodec.entries.lastIndex)

        MonitorPreferences(
            gridMode = GridOverlayMode.entries[gridIndex],
            showHistogram = prefs[Keys.SHOW_HISTOGRAM] ?: true,
            showFocusPeaking = prefs[Keys.SHOW_PEAKING] ?: false,
            showZebra = prefs[Keys.SHOW_ZEBRA] ?: false,
            zebraIreThreshold = prefs[Keys.ZEBRA_IRE] ?: 95,
            showLevelLine = prefs[Keys.SHOW_LEVEL] ?: true,
            autoSaveCaptures = prefs[Keys.AUTO_SAVE] ?: true,
            keepScreenAwake = prefs[Keys.KEEP_AWAKE] ?: true,
            liveViewFpsCap = prefs[Keys.FPS_CAP] ?: 24,
            scopeMode = ScopeMode.entries[scopeIndex],
            scopeSize = ScopeSize.entries[scopeSizeIndex],
            selectedLutId = prefs[Keys.LUT_ID] ?: LutEngine.LUT_NONE_ID,
            lutIntensity = (prefs[Keys.LUT_INTENSITY] ?: 1.0f).coerceIn(0f, 1f),
            lutSplitCompare = prefs[Keys.LUT_SPLIT] ?: false,
            showFalseColor = prefs[Keys.FALSE_COLOR] ?: false,
            showBlueOnly = prefs[Keys.BLUE_ONLY] ?: false,
            aspectMatte = AspectMatte.entries[matteIndex],
            matteOpacity = (prefs[Keys.MATTE_OPACITY] ?: 0.72f).coerceIn(0f, 1f),
            showSafeZones = prefs[Keys.SAFE_ZONES] ?: false,
            anamorphicDesqueeze = AnamorphicDesqueeze.entries[anaIndex],
            flipMode = ImageFlipMode.entries[flipIndex],
            proxyEnabled = prefs[Keys.PROXY_ENABLED] ?: false,
            proxyBakeLut = prefs[Keys.PROXY_BAKE_LUT] ?: true,
            proxyBakeDesqueeze = prefs[Keys.PROXY_BAKE_DESQUEEZE] ?: true,
            proxyBitrateMbps = (prefs[Keys.PROXY_BITRATE_MBPS] ?: 2).coerceIn(1, 6),
            proxyIncludeUi = prefs[Keys.PROXY_INCLUDE_UI] ?: false,
            dialCodeMapEncoded = prefs[Keys.DIAL_CODE_MAP] ?: "",
            dialCodeMapsEncoded = prefs[Keys.DIAL_CODE_MAPS_BY_MODEL] ?: "",
            gyroLogEnabled = prefs[Keys.GYRO_LOG_ENABLED] ?: true,
            verticalMode = prefs[Keys.VERTICAL_MODE] ?: false,
            verticalPreviewRotation = when (prefs[Keys.VERTICAL_PREVIEW_ROTATION] ?: 0) {
                90 -> 90
                270 -> 270
                else -> 0
            },
            highBrightnessBoost = prefs[Keys.HIGH_BRIGHTNESS_BOOST] ?: false,
            volumeShutterEnabled = prefs[Keys.VOLUME_SHUTTER_ENABLED] ?: false,
            videoSourceMode = VideoSourceMode.entries[sourceIndex],
            hdmiCameraId = prefs[Keys.HDMI_CAMERA_ID] ?: "",
            hdmiCodec = AndroidExternalCodec.entries[codecIndex],
            hdmiRecordAudio = prefs[Keys.HDMI_RECORD_AUDIO] ?: true,
            hdmiTargetFps = (prefs[Keys.HDMI_TARGET_FPS] ?: 30).coerceIn(24, 60),
            usbControlOnlyMode = prefs[Keys.USB_CONTROL_ONLY] ?: false,
            syncCameraSdRec = prefs[Keys.SYNC_CAMERA_SD_REC] ?: false,
        )
    }

    suspend fun setGridMode(mode: GridOverlayMode) {
        context.monitorDataStore.edit { it[Keys.GRID_MODE] = mode.ordinal }
    }

    suspend fun setShowHistogram(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.SHOW_HISTOGRAM] = enabled }
    }

    suspend fun setShowFocusPeaking(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.SHOW_PEAKING] = enabled }
    }

    suspend fun setShowZebra(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.SHOW_ZEBRA] = enabled }
    }

    suspend fun setZebraIreThreshold(ire: Int) {
        context.monitorDataStore.edit { it[Keys.ZEBRA_IRE] = ire.coerceIn(60, 100) }
    }

    suspend fun setShowLevelLine(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.SHOW_LEVEL] = enabled }
    }

    suspend fun setAutoSaveCaptures(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun setKeepScreenAwake(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.KEEP_AWAKE] = enabled }
    }

    suspend fun setLiveViewFpsCap(fps: Int) {
        context.monitorDataStore.edit { it[Keys.FPS_CAP] = fps.coerceIn(10, 30) }
    }

    suspend fun setScopeMode(mode: ScopeMode) {
        context.monitorDataStore.edit {
            it[Keys.SCOPE_MODE] = mode.ordinal
            it[Keys.SHOW_HISTOGRAM] = mode == ScopeMode.HISTOGRAM
        }
    }

    suspend fun setScopeSize(size: ScopeSize) {
        context.monitorDataStore.edit { it[Keys.SCOPE_SIZE] = size.ordinal }
    }

    suspend fun setSelectedLutId(id: String) {
        context.monitorDataStore.edit {
            it[Keys.LUT_ID] = id
            if (id != LutEngine.LUT_NONE_ID) {
                it[Keys.FALSE_COLOR] = false
                it[Keys.BLUE_ONLY] = false
            }
        }
    }

    suspend fun setLutIntensity(intensity: Float) {
        context.monitorDataStore.edit { it[Keys.LUT_INTENSITY] = intensity.coerceIn(0f, 1f) }
    }

    suspend fun setLutSplitCompare(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.LUT_SPLIT] = enabled }
    }

    suspend fun setShowFalseColor(enabled: Boolean) {
        context.monitorDataStore.edit {
            it[Keys.FALSE_COLOR] = enabled
            if (enabled) it[Keys.BLUE_ONLY] = false
        }
    }

    suspend fun setShowBlueOnly(enabled: Boolean) {
        context.monitorDataStore.edit {
            it[Keys.BLUE_ONLY] = enabled
            if (enabled) it[Keys.FALSE_COLOR] = false
        }
    }

    suspend fun setAspectMatte(matte: AspectMatte) {
        context.monitorDataStore.edit { it[Keys.ASPECT_MATTE] = matte.ordinal }
    }

    suspend fun setMatteOpacity(opacity: Float) {
        context.monitorDataStore.edit { it[Keys.MATTE_OPACITY] = opacity.coerceIn(0f, 1f) }
    }

    suspend fun setShowSafeZones(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.SAFE_ZONES] = enabled }
    }

    suspend fun setAnamorphicDesqueeze(mode: AnamorphicDesqueeze) {
        context.monitorDataStore.edit { it[Keys.ANAMORPHIC] = mode.ordinal }
    }

    suspend fun setFlipMode(mode: ImageFlipMode) {
        context.monitorDataStore.edit { it[Keys.FLIP_MODE] = mode.ordinal }
    }

    suspend fun setProxyEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.PROXY_ENABLED] = enabled }
    }

    suspend fun setProxyBakeLut(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.PROXY_BAKE_LUT] = enabled }
    }

    suspend fun setProxyBakeDesqueeze(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.PROXY_BAKE_DESQUEEZE] = enabled }
    }

    suspend fun setProxyBitrateMbps(mbps: Int) {
        context.monitorDataStore.edit { it[Keys.PROXY_BITRATE_MBPS] = mbps.coerceIn(1, 6) }
    }

    suspend fun setProxyIncludeUi(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.PROXY_INCLUDE_UI] = enabled }
    }

    suspend fun setDialCodeMapEncoded(encoded: String) {
        context.monitorDataStore.edit { it[Keys.DIAL_CODE_MAP] = encoded }
    }

    suspend fun setDialCodeMapForProfile(profileId: String, encoded: String) {
        context.monitorDataStore.edit { prefs ->
            val map = decodeDialMaps(prefs[Keys.DIAL_CODE_MAPS_BY_MODEL].orEmpty()).toMutableMap()
            if (encoded.isBlank()) {
                map.remove(profileId)
            } else {
                map[profileId] = encoded
            }
            prefs[Keys.DIAL_CODE_MAPS_BY_MODEL] = encodeDialMaps(map)
            if (profileId == "eos_rp") {
                prefs[Keys.DIAL_CODE_MAP] = encoded
            }
        }
    }

    companion object {
        fun decodeDialMaps(raw: String): Map<String, String> {
            if (raw.isBlank()) return emptyMap()
            val out = linkedMapOf<String, String>()
            raw.split(";").forEach { segment ->
                val idx = segment.indexOf('|')
                if (idx > 0 && idx < segment.length) {
                    val key = segment.substring(0, idx).trim()
                    val value = segment.substring(idx + 1).trim()
                    if (key.isNotEmpty() && value.isNotEmpty()) {
                        out[key] = value
                    }
                }
            }
            return out
        }

        fun encodeDialMaps(map: Map<String, String>): String =
            map.entries
                .filter { it.key.isNotBlank() && it.value.isNotBlank() }
                .joinToString(";") { (k, v) -> "$k|$v" }
    }

    suspend fun setGyroLogEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.GYRO_LOG_ENABLED] = enabled }
    }

    suspend fun setVerticalMode(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.VERTICAL_MODE] = enabled }
    }

    suspend fun setVerticalPreviewRotation(degrees: Int) {
        val normalized = when (degrees) {
            90 -> 90
            270 -> 270
            else -> 0
        }
        context.monitorDataStore.edit { it[Keys.VERTICAL_PREVIEW_ROTATION] = normalized }
    }

    suspend fun setHighBrightnessBoost(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.HIGH_BRIGHTNESS_BOOST] = enabled }
    }

    suspend fun setVolumeShutterEnabled(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.VOLUME_SHUTTER_ENABLED] = enabled }
    }

    suspend fun setVideoSourceMode(mode: VideoSourceMode) {
        context.monitorDataStore.edit { it[Keys.VIDEO_SOURCE_MODE] = mode.ordinal }
    }

    suspend fun setHdmiCameraId(cameraId: String) {
        context.monitorDataStore.edit { it[Keys.HDMI_CAMERA_ID] = cameraId }
    }

    suspend fun setHdmiCodec(codec: AndroidExternalCodec) {
        context.monitorDataStore.edit { it[Keys.HDMI_CODEC] = codec.ordinal }
    }

    suspend fun setHdmiRecordAudio(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.HDMI_RECORD_AUDIO] = enabled }
    }

    suspend fun setHdmiTargetFps(fps: Int) {
        context.monitorDataStore.edit { it[Keys.HDMI_TARGET_FPS] = fps.coerceIn(24, 60) }
    }

    suspend fun setUsbControlOnlyMode(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.USB_CONTROL_ONLY] = enabled }
    }

    suspend fun setSyncCameraSdRec(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.SYNC_CAMERA_SD_REC] = enabled }
    }
}
