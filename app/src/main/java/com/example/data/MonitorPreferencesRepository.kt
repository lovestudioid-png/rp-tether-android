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
    val proxyBakeLut: Boolean = true,
    val proxyBakeDesqueeze: Boolean = true,
    val proxyBitrateMbps: Int = 5,
    // v2 HDMI/UVC Capture Card & USB-C Control-Only settings
    val videoSourceMode: VideoSourceMode = VideoSourceMode.USB_EVF,
    val hdmiCameraId: String = "",
    val hdmiCodec: AndroidExternalCodec = AndroidExternalCodec.HEVC_MASTER,
    val hdmiRecordAudio: Boolean = true,
    val hdmiSyncCameraSdRec: Boolean = false,
    val usbControlOnlyMode: Boolean = true,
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
        val PROXY_BAKE_LUT = booleanPreferencesKey("proxy_bake_lut")
        val PROXY_BAKE_DESQUEEZE = booleanPreferencesKey("proxy_bake_desqueeze")
        val PROXY_BITRATE_MBPS = intPreferencesKey("proxy_bitrate_mbps")
        val VIDEO_SOURCE_MODE = intPreferencesKey("video_source_mode")
        val HDMI_CAMERA_ID = stringPreferencesKey("hdmi_camera_id")
        val HDMI_CODEC = intPreferencesKey("hdmi_codec")
        val HDMI_RECORD_AUDIO = booleanPreferencesKey("hdmi_record_audio")
        val HDMI_SYNC_SD_REC = booleanPreferencesKey("hdmi_sync_sd_rec")
        val USB_CONTROL_ONLY = booleanPreferencesKey("usb_control_only")
    }

    val preferences: Flow<MonitorPreferences> = context.monitorDataStore.data.map { prefs ->
        val gridIndex = (prefs[Keys.GRID_MODE] ?: GridOverlayMode.THIRDS.ordinal)
            .coerceIn(0, GridOverlayMode.entries.lastIndex)
        val scopeIndex = (prefs[Keys.SCOPE_MODE] ?: ScopeMode.HISTOGRAM.ordinal)
            .coerceIn(0, ScopeMode.entries.lastIndex)
        val matteIndex = (prefs[Keys.ASPECT_MATTE] ?: AspectMatte.NONE.ordinal)
            .coerceIn(0, AspectMatte.entries.lastIndex)
        val anaIndex = (prefs[Keys.ANAMORPHIC] ?: AnamorphicDesqueeze.OFF.ordinal)
            .coerceIn(0, AnamorphicDesqueeze.entries.lastIndex)
        val flipIndex = (prefs[Keys.FLIP_MODE] ?: ImageFlipMode.NORMAL.ordinal)
            .coerceIn(0, ImageFlipMode.entries.lastIndex)
        val sourceIndex = (prefs[Keys.VIDEO_SOURCE_MODE] ?: VideoSourceMode.USB_EVF.ordinal)
            .coerceIn(0, VideoSourceMode.entries.lastIndex)
        val hdmiCodecIndex = (prefs[Keys.HDMI_CODEC] ?: AndroidExternalCodec.HEVC_MASTER.ordinal)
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
            selectedLutId = prefs[Keys.LUT_ID] ?: LutEngine.LUT_NONE_ID,
            lutIntensity = (prefs[Keys.LUT_INTENSITY] ?: 1.0f).coerceIn(0f, 1f),
            lutSplitCompare = prefs[Keys.LUT_SPLIT] ?: false,
            showFalseColor = prefs[Keys.FALSE_COLOR] ?: false,
            showBlueOnly = prefs[Keys.BLUE_ONLY] ?: false,
            aspectMatte = AspectMatte.entries[matteIndex],
            matteOpacity = (prefs[Keys.MATTE_OPACITY] ?: 0.72f).coerceIn(0.25f, 1f),
            showSafeZones = prefs[Keys.SAFE_ZONES] ?: false,
            anamorphicDesqueeze = AnamorphicDesqueeze.entries[anaIndex],
            flipMode = ImageFlipMode.entries[flipIndex],
            proxyBakeLut = prefs[Keys.PROXY_BAKE_LUT] ?: true,
            proxyBakeDesqueeze = prefs[Keys.PROXY_BAKE_DESQUEEZE] ?: true,
            proxyBitrateMbps = (prefs[Keys.PROXY_BITRATE_MBPS] ?: 5).coerceIn(2, 12),
            videoSourceMode = VideoSourceMode.entries[sourceIndex],
            hdmiCameraId = prefs[Keys.HDMI_CAMERA_ID] ?: "",
            hdmiCodec = AndroidExternalCodec.entries[hdmiCodecIndex],
            hdmiRecordAudio = prefs[Keys.HDMI_RECORD_AUDIO] ?: true,
            hdmiSyncCameraSdRec = prefs[Keys.HDMI_SYNC_SD_REC] ?: false,
            usbControlOnlyMode = prefs[Keys.USB_CONTROL_ONLY] ?: true,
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

    suspend fun setSelectedLutId(id: String) {
        context.monitorDataStore.edit { it[Keys.LUT_ID] = id }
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
        context.monitorDataStore.edit { it[Keys.MATTE_OPACITY] = opacity.coerceIn(0.25f, 1f) }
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

    suspend fun setProxyBakeLut(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.PROXY_BAKE_LUT] = enabled }
    }

    suspend fun setProxyBakeDesqueeze(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.PROXY_BAKE_DESQUEEZE] = enabled }
    }

    suspend fun setProxyBitrateMbps(mbps: Int) {
        context.monitorDataStore.edit { it[Keys.PROXY_BITRATE_MBPS] = mbps.coerceIn(2, 12) }
    }

    suspend fun setVideoSourceMode(mode: VideoSourceMode) {
        context.monitorDataStore.edit { it[Keys.VIDEO_SOURCE_MODE] = mode.ordinal }
    }

    suspend fun setHdmiCameraId(id: String) {
        context.monitorDataStore.edit { it[Keys.HDMI_CAMERA_ID] = id }
    }

    suspend fun setHdmiCodec(codec: AndroidExternalCodec) {
        context.monitorDataStore.edit { it[Keys.HDMI_CODEC] = codec.ordinal }
    }

    suspend fun setHdmiRecordAudio(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.HDMI_RECORD_AUDIO] = enabled }
    }

    suspend fun setHdmiSyncCameraSdRec(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.HDMI_SYNC_SD_REC] = enabled }
    }

    suspend fun setUsbControlOnlyMode(enabled: Boolean) {
        context.monitorDataStore.edit { it[Keys.USB_CONTROL_ONLY] = enabled }
    }
}
