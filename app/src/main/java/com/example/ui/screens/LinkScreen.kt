package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cinema.AndroidExternalCodec
import com.example.cinema.VideoSourceMode
import com.example.data.MonitorPreferences
import com.example.model.CameraUiState
import com.example.model.ConnectionStatus
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TactileDeckCard
import com.example.ui.theme.ControlHousing
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.ExposureAmber
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MatteObsidian
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson
import com.example.usb.DetectedUsbDevice
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkScreen(
    uiState: CameraUiState,
    preferences: MonitorPreferences,
    onScanUsb: () -> Unit,
    onConnectDevice: (DetectedUsbDevice) -> Unit,
    onDisconnect: () -> Unit,
    onSetAutoSave: (Boolean) -> Unit,
    onSetKeepAwake: (Boolean) -> Unit,
    onSetLevelLine: (Boolean) -> Unit,
    onSetFpsCap: (Int) -> Unit,
    onSetProxyEnabled: (Boolean) -> Unit,
    onSetProxyIncludeUi: (Boolean) -> Unit,
    onSetProxyBakeLut: (Boolean) -> Unit,
    onSetProxyBakeDesqueeze: (Boolean) -> Unit,
    onSetProxyBitrateMbps: (Int) -> Unit,
    onSetGyroLogEnabled: (Boolean) -> Unit,
    onSetHighBrightnessBoost: (Boolean) -> Unit,
    onSetVolumeShutterEnabled: (Boolean) -> Unit,
    onSetVideoSourceMode: (VideoSourceMode) -> Unit,
    onScanExternalCameras: () -> Unit,
    onSelectHdmiCamera: (String) -> Unit,
    onSetHdmiCodec: (AndroidExternalCodec) -> Unit,
    onSetHdmiTargetFps: (Int) -> Unit,
    onSetHdmiRecordAudio: (Boolean) -> Unit,
    onToggleHdmiPreview: () -> Unit,
    onSetUsbControlOnlyMode: (Boolean) -> Unit,
    onSetSyncCameraSdRec: (Boolean) -> Unit,
    onClearLogs: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MatteObsidian)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionHeaderRow(
                title = "USB-C Link & Setup",
                subtitle = "Direct PTP / EOS remote control diagnostics",
                trailing = {
                    IconButton(
                        onClick = onScanUsb,
                        modifier = Modifier.testTag("btn_link_scan"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Scan USB Bus", tint = OpticalWhite)
                    }
                },
            )

            // Active Session Card
            TactileDeckCard {
                when (val s = uiState.connectionStatus) {
                    is ConnectionStatus.Connected -> {
                        val profile = s.profile
                        val rCaps = s.runtimeCaps
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.model, style = MaterialTheme.typography.titleMedium, color = OpticalWhite)
                                    Text(
                                        "${s.manufacturer} • ${profile.family.label} • FW ${s.firmware}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = EtchedSilver,
                                    )
                                }
                                StatusPill(label = profile.shortBadge, dotColor = FocusGreen)
                            }
                            if (s.serialNumber.isNotBlank()) {
                                Text("Serial: ${s.serialNumber}", style = MaterialTheme.typography.labelMedium, color = EtchedSilver)
                            }
                            Text(
                                text = "AF Map: ${rCaps.sensorWidthUnits}×${rCaps.sensorHeightUnits} • Target ${rCaps.recommendedLiveViewFps} FPS • Live: ${uiState.liveViewFrameSizeKb} KB @ ${uiState.liveViewFps.toInt()} FPS",
                                style = MaterialTheme.typography.labelMedium,
                                color = ExposureAmber,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                profile.capabilityTags().forEach { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MatteObsidian,
                                        border = BorderStroke(1.dp, HairlineBorder),
                                    ) {
                                        Text(
                                            text = tag,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            color = OpticalWhite.copy(alpha = 0.9f),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                            if (profile.limitationNote.isNotBlank()) {
                                Text(
                                    text = profile.limitationNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EtchedSilver,
                                )
                            }
                            OutlinedButton(
                                onClick = onDisconnect,
                                border = BorderStroke(1.dp, TallyCrimson),
                                modifier = Modifier.testTag("btn_disconnect"),
                            ) {
                                Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = TallyCrimson, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Disconnect Safely", color = TallyCrimson)
                            }
                        }
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("No Active PTP Session", style = MaterialTheme.typography.titleMedium, color = OpticalWhite)
                                StatusPill(label = "Auto-Detect", dotColor = ExposureAmber)
                            }
                            Text(
                                text = "Supports compatible Canon EOS R, RP, M, DSLR & Rebel models (VID 0x04A9). Auto-detects camera specs and optimizes settings on connect.",
                                style = MaterialTheme.typography.bodySmall,
                                color = EtchedSilver,
                            )
                        }
                    }
                }
            }

            // Detected USB Devices List
            TactileDeckCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Detected USB Devices (${uiState.detectedDevices.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = OpticalWhite,
                        )
                        Button(
                            onClick = onScanUsb,
                            colors = ButtonDefaults.buttonColors(containerColor = ControlHousing),
                            modifier = Modifier.testTag("btn_refresh_devices"),
                        ) {
                            Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan")
                        }
                    }

                    if (uiState.detectedDevices.isEmpty()) {
                        Text(
                            text = "No USB devices currently enumerated on the Android host bus. Connect your camera via an OTG/data USB-C cable and turn the camera ON.",
                            style = MaterialTheme.typography.bodySmall,
                            color = EtchedSilver,
                        )
                    } else {
                        uiState.detectedDevices.forEach { dev ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onConnectDevice(dev) },
                                shape = RoundedCornerShape(10.dp),
                                color = MatteObsidian,
                                border = BorderStroke(
                                    1.dp,
                                    if (dev.isEosRp || dev.isCanon) FocusGreen.copy(alpha = 0.7f) else HairlineBorder,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dev.productName, style = MaterialTheme.typography.titleSmall, color = OpticalWhite)
                                        Text(
                                            text = "${dev.vidHex}:${dev.pidHex} • ${dev.manufacturerName} • ${dev.interfaceCount} iface",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = EtchedSilver,
                                        )
                                    }
                                    Text(
                                        text = when {
                                            dev.isKnownCanonModel -> dev.detectedProfile.shortBadge.uppercase()
                                            dev.isCanon -> "CANON EOS"
                                            dev.isPtpCompatible -> "PTP"
                                            else -> "USB"
                                        },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = if (dev.isCanon || dev.isPtpCompatible) FocusGreen else EtchedSilver,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // v2 HDMI / UVC Capture Card External Recording
            TactileDeckCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("HDMI Capture Card (External REC)", style = MaterialTheme.typography.titleSmall, color = OpticalWhite)
                            Text(
                                text = "Capture clean full-res video via USB-C HDMI/UVC card while using USB-C PTP for camera control",
                                style = MaterialTheme.typography.bodySmall,
                                color = EtchedSilver,
                            )
                        }
                        StatusPill(
                            label = when {
                                uiState.isRecordingHdmi -> "REC ${uiState.hdmiElapsedSec}s"
                                uiState.hdmiPreviewActive -> "LIVE ${uiState.hdmiFps.toInt()}p"
                                preferences.videoSourceMode == VideoSourceMode.HDMI_CAPTURE -> "HDMI"
                                else -> "USB EVF"
                            },
                            dotColor = when {
                                uiState.isRecordingHdmi -> TallyCrimson
                                uiState.hdmiPreviewActive -> FocusGreen
                                preferences.videoSourceMode == VideoSourceMode.HDMI_CAPTURE -> ExposureAmber
                                else -> EtchedSilver
                            },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VideoSourceMode.entries.forEach { mode ->
                            val selected = preferences.videoSourceMode == mode
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSetVideoSourceMode(mode) }
                                    .testTag("btn_source_${mode.name.lowercase()}"),
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) OpticalCyan.copy(alpha = 0.2f) else MatteObsidian,
                                border = BorderStroke(1.dp, if (selected) OpticalCyan else HairlineBorder),
                            ) {
                                Text(
                                    text = mode.label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.sp,
                                    color = if (selected) OpticalCyan else OpticalWhite,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Capture Devices (${uiState.availableExternalCameras.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = OpticalWhite,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onScanExternalCameras,
                                border = BorderStroke(1.dp, HairlineBorder),
                                modifier = Modifier.testTag("btn_scan_hdmi"),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = OpticalWhite, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Scan", color = OpticalWhite, fontSize = 11.sp)
                            }
                            Button(
                                onClick = onToggleHdmiPreview,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (uiState.hdmiPreviewActive) TallyCrimson else FocusGreen,
                                ),
                                modifier = Modifier.testTag("btn_toggle_hdmi_preview"),
                            ) {
                                Text(
                                    text = if (uiState.hdmiPreviewActive) "Stop HDMI" else "Start HDMI",
                                    color = MatteObsidian,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }

                    if (uiState.availableExternalCameras.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            uiState.availableExternalCameras.forEach { cam ->
                                val selected = preferences.hdmiCameraId == cam.id ||
                                    (preferences.hdmiCameraId.isBlank() && cam == uiState.availableExternalCameras.first())
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectHdmiCamera(cam.id) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) FocusGreen.copy(alpha = 0.14f) else MatteObsidian,
                                    border = BorderStroke(1.dp, if (selected) FocusGreen else HairlineBorder),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(cam.label, style = MaterialTheme.typography.bodySmall, color = OpticalWhite, modifier = Modifier.weight(1f))
                                        Text(
                                            text = "${cam.maxWidth}x${cam.maxHeight}" + if (cam.isExternal) " • UVC" else "",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            color = if (cam.isExternal) FocusGreen else EtchedSilver,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AndroidExternalCodec.entries.forEach { codec ->
                            val selected = preferences.hdmiCodec == codec
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSetHdmiCodec(codec) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) ExposureAmber.copy(alpha = 0.2f) else MatteObsidian,
                                border = BorderStroke(1.dp, if (selected) ExposureAmber else HairlineBorder),
                            ) {
                                Text(
                                    text = codec.shortLabel,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.sp,
                                    color = if (selected) ExposureAmber else OpticalWhite,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Target FPS", style = MaterialTheme.typography.bodySmall, color = EtchedSilver, modifier = Modifier.weight(1f))
                        com.example.cinema.HdmiCaptureHelpers.SUPPORTED_FPS_OPTIONS.forEach { fps ->
                            val selected = preferences.hdmiTargetFps == fps
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSetHdmiTargetFps(fps) }
                                    .testTag("btn_hdmi_fps_$fps"),
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) OpticalCyan.copy(alpha = 0.2f) else MatteObsidian,
                                border = BorderStroke(1.dp, if (selected) OpticalCyan else HairlineBorder),
                            ) {
                                Text(
                                    text = "${fps}p",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.sp,
                                    color = if (selected) OpticalCyan else OpticalWhite,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }

                    val st = uiState.storageStatus
                    if (st.freeBytes > 0L) {
                        val stColor = when (st.health) {
                            com.example.cinema.StorageHealth.OK -> FocusGreen
                            com.example.cinema.StorageHealth.WARN -> ExposureAmber
                            com.example.cinema.StorageHealth.CRITICAL -> TallyCrimson
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Free Storage: ${String.format("%.1f GB", st.freeGb)} • ~${st.estimatedMinutesLeft}m left",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = stColor,
                            )
                            if (uiState.hdmiNegotiatedBitrateMbps > 0) {
                                Text(
                                    text = "Actual ${uiState.hdmiNegotiatedBitrateMbps}M",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = EtchedSilver,
                                )
                            }
                        }
                    }

                    Text(
                        text = if (uiState.hasUsbAudioInput) {
                            "USB Audio Input ready: ${uiState.usbAudioLabel}"
                        } else {
                            "No USB audio device detected — audio will fall back to phone mic"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.hasUsbAudioInput) FocusGreen else ExposureAmber,
                    )

                    PreferenceSwitchRow(
                        title = "USB-C Control-Only Mode",
                        subtitle = "Pauses USB Live View polling so USB-C stays dedicated to camera control while HDMI carries video",
                        checked = preferences.usbControlOnlyMode,
                        testTag = "switch_usb_control_only",
                        onCheckedChange = onSetUsbControlOnlyMode,
                    )
                    PreferenceSwitchRow(
                        title = "Sync Camera SD Card REC",
                        subtitle = "Off by default (external HDMI recording only). Turn on to also trigger camera SD card recording.",
                        checked = preferences.syncCameraSdRec,
                        testTag = "switch_sync_camera_sd_rec",
                        onCheckedChange = onSetSyncCameraSdRec,
                    )
                    PreferenceSwitchRow(
                        title = "Record HDMI / Audio Track",
                        subtitle = "Prefers USB capture card audio when detected; otherwise falls back to phone mic (48kHz AAC)",
                        checked = preferences.hdmiRecordAudio,
                        testTag = "switch_hdmi_record_audio",
                        onCheckedChange = onSetHdmiRecordAudio,
                    )

                    val lastHdmi = uiState.lastHdmiRecording
                    if (lastHdmi != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MatteObsidian,
                            border = BorderStroke(1.dp, HairlineBorder),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Last HDMI: ${lastHdmi.filename}", style = MaterialTheme.typography.labelMedium, color = FocusGreen)
                                Text(
                                    text = "${lastHdmi.width}x${lastHdmi.height} • ${lastHdmi.bitrateMbps}M/${lastHdmi.fps}p • ${lastHdmi.durationSec}s" +
                                        when {
                                            lastHdmi.usedUsbAudio -> " • USB Audio"
                                            lastHdmi.hasAudio -> " • Phone Mic"
                                            else -> " • Video"
                                        },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EtchedSilver,
                                )
                            }
                        }
                    }
                }
            }

            // Mobile Proxy MP4 Recording Settings
            TactileDeckCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mobile Proxy MP4 (24fps CFR)", style = MaterialTheme.typography.titleSmall, color = OpticalWhite)
                            Text(
                                text = "Locks constant 24fps (prioritizing smooth FPS over bitrate) in Movies/RP Tether",
                                style = MaterialTheme.typography.bodySmall,
                                color = EtchedSilver,
                            )
                        }
                        StatusPill(label = "24p • ${preferences.proxyBitrateMbps}M", dotColor = ExposureAmber)
                    }
                    PreferenceSwitchRow(
                        title = "Enable Proxy with REC",
                        subtitle = "Automatically records a 24fps phone MP4 whenever you tap REC",
                        checked = preferences.proxyEnabled,
                        testTag = "switch_link_proxy_enable",
                        onCheckedChange = onSetProxyEnabled,
                    )
                    PreferenceSwitchRow(
                        title = "Include Entire App UI (Tutorial Mode)",
                        subtitle = "Records full screen with scopes, dials, LUTs & menus into Movies/RP Tether (works even offline)",
                        checked = preferences.proxyIncludeUi,
                        testTag = "switch_proxy_include_ui",
                        onCheckedChange = onSetProxyIncludeUi,
                    )
                    PreferenceSwitchRow(
                        title = "Bake Active 3D LUT",
                        subtitle = "Embeds your selected film look into saved proxy clips",
                        checked = preferences.proxyBakeLut,
                        testTag = "switch_proxy_bake_lut",
                        onCheckedChange = onSetProxyBakeLut,
                    )
                    PreferenceSwitchRow(
                        title = "Bake Anamorphic De-Squeeze",
                        subtitle = "Writes wide aspect ratio pixels directly into the MP4",
                        checked = preferences.proxyBakeDesqueeze,
                        testTag = "switch_proxy_bake_desqueeze",
                        onCheckedChange = onSetProxyBakeDesqueeze,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Bitrate (24fps priority)", style = MaterialTheme.typography.bodyMedium, color = OpticalWhite, modifier = Modifier.weight(1f))
                        listOf(1, 2, 3, 4).forEach { mbps ->
                            val selected = preferences.proxyBitrateMbps == mbps
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSetProxyBitrateMbps(mbps) }
                                    .testTag("btn_proxy_bitrate_$mbps"),
                                shape = RoundedCornerShape(8.dp),
                                color = if (selected) ExposureAmber.copy(alpha = 0.2f) else MatteObsidian,
                                border = BorderStroke(1.dp, if (selected) ExposureAmber else HairlineBorder),
                            ) {
                                Text(
                                    text = "${mbps}M",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = if (selected) ExposureAmber else OpticalWhite,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                    val last = uiState.lastProxyRecording
                    if (last != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MatteObsidian,
                            border = BorderStroke(1.dp, HairlineBorder),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Last Proxy: ${last.filename}", style = MaterialTheme.typography.labelMedium, color = FocusGreen)
                                Text(
                                    text = "${last.width}x${last.height} • ${String.format("%.1f", last.avgFps)}fps • ${last.durationSec}s • ${last.sizeLabel}" +
                                        (if (last.lutLabel != null) " • ${last.lutLabel}" else ""),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EtchedSilver,
                                )
                            }
                        }
                    }
                }
            }

            // Gyroflow Phone IMU Logger (.gcsv)
            TactileDeckCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Gyroflow IMU Log (.gcsv)", style = MaterialTheme.typography.titleSmall, color = OpticalWhite)
                            Text(
                                text = "Records 200Hz phone gyro + accel synced with REC into Download/RP Tether",
                                style = MaterialTheme.typography.bodySmall,
                                color = EtchedSilver,
                            )
                        }
                        StatusPill(
                            label = when {
                                !uiState.gyroSensorAvailable -> "No Gyro"
                                uiState.isLoggingGyro -> "LOG ${uiState.gyroCurrentHz.toInt()}Hz"
                                preferences.gyroLogEnabled -> "Ready"
                                else -> "Off"
                            },
                            dotColor = when {
                                !uiState.gyroSensorAvailable -> TallyCrimson
                                uiState.isLoggingGyro -> FocusGreen
                                preferences.gyroLogEnabled -> ExposureAmber
                                else -> EtchedSilver
                            },
                        )
                    }
                    PreferenceSwitchRow(
                        title = "Log Phone Gyro with REC",
                        subtitle = "Mount phone on hot shoe for accurate Gyroflow stabilization on EOS bodies without internal gyro data",
                        checked = preferences.gyroLogEnabled,
                        testTag = "switch_link_gyro_log",
                        onCheckedChange = onSetGyroLogEnabled,
                    )
                    val lastGyro = uiState.lastGyroLog
                    if (lastGyro != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MatteObsidian,
                            border = BorderStroke(1.dp, HairlineBorder),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Last Gyro Log: ${lastGyro.filename}", style = MaterialTheme.typography.labelMedium, color = FocusGreen)
                                Text(
                                    text = "${lastGyro.sampleCount} samples • ${String.format("%.0f", lastGyro.avgHz)}Hz • ${lastGyro.durationSec}s • ${lastGyro.sizeLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EtchedSilver,
                                )
                            }
                        }
                    }
                }
            }

            // Monitor Preferences
            TactileDeckCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Monitor & Tether Preferences", style = MaterialTheme.typography.titleSmall, color = OpticalWhite)
                    PreferenceSwitchRow(
                        title = "Auto-Save JPEG Captures",
                        subtitle = "Copies new shots to Pictures/RP Tether automatically",
                        checked = preferences.autoSaveCaptures,
                        testTag = "switch_auto_save",
                        onCheckedChange = onSetAutoSave,
                    )
                    PreferenceSwitchRow(
                        title = "Keep Screen Awake",
                        subtitle = "Prevents phone display sleep while tethering",
                        checked = preferences.keepScreenAwake,
                        testTag = "switch_keep_awake",
                        onCheckedChange = onSetKeepAwake,
                    )
                    PreferenceSwitchRow(
                        title = "Live IMU Horizon Level",
                        subtitle = "Uses phone tilt sensors to show roll & pitch level inside viewfinder",
                        checked = preferences.showLevelLine,
                        testTag = "switch_level_line",
                        onCheckedChange = onSetLevelLine,
                    )
                    PreferenceSwitchRow(
                        title = "Outdoor Max Brightness",
                        subtitle = "Overrides screen brightness to 100% for bright daylight shooting",
                        checked = preferences.highBrightnessBoost,
                        testTag = "switch_brightness_boost",
                        onCheckedChange = onSetHighBrightnessBoost,
                    )
                    PreferenceSwitchRow(
                        title = "Volume Key Shutter / REC",
                        subtitle = "Use phone volume up/down to capture photo or toggle REC on Monitor",
                        checked = preferences.volumeShutterEnabled,
                        testTag = "switch_volume_shutter",
                        onCheckedChange = onSetVolumeShutterEnabled,
                    )
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Live View Target FPS", style = MaterialTheme.typography.bodyMedium, color = OpticalWhite)
                            Text(
                                text = "${preferences.liveViewFpsCap} fps",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                color = ExposureAmber,
                            )
                        }
                        Slider(
                            value = preferences.liveViewFpsCap.toFloat(),
                            onValueChange = { onSetFpsCap(it.roundToInt()) },
                            valueRange = 10f..30f,
                            steps = 3,
                            colors = SliderDefaults.colors(
                                thumbColor = ExposureAmber,
                                activeTrackColor = ExposureAmber,
                                inactiveTrackColor = HairlineBorder,
                            ),
                        )
                    }
                }
            }

            // Model-Specific Setup Guide
            TactileDeckCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${uiState.activeProfile.displayName} USB Checklist",
                        style = MaterialTheme.typography.titleSmall,
                        color = OpticalWhite,
                    )
                    uiState.activeProfile.setupChecklist.forEachIndexed { idx, line ->
                        ChecklistLine("${idx + 1}", line)
                    }
                }
            }

            // Live PTP Protocol Log
            val context = LocalContext.current
            TactileDeckCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "PTP Protocol Log (${uiState.protocolLogs.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = OpticalWhite,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val text = if (uiState.protocolLogs.isEmpty()) {
                                        "Log empty"
                                    } else {
                                        buildString {
                                            appendLine("RP Tether v2.2.10 PTP Log (${uiState.protocolLogs.size} lines)")
                                            uiState.protocolLogs.asReversed().forEach { entry ->
                                                appendLine("[${entry.timestamp}] ${entry.message}")
                                            }
                                        }.trimEnd()
                                    }
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("RP Tether PTP Log", text))
                                    Toast.makeText(context, "Copied ${uiState.protocolLogs.size} log lines", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("btn_copy_logs"),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Log", tint = ExposureAmber)
                            }
                            IconButton(
                                onClick = onClearLogs,
                                modifier = Modifier.testTag("btn_clear_logs"),
                            ) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear Log", tint = EtchedSilver)
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MatteObsidian,
                        border = BorderStroke(1.dp, HairlineBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            if (uiState.protocolLogs.isEmpty()) {
                                Text("Log empty", style = MaterialTheme.typography.labelMedium, color = EtchedSilver)
                            } else {
                                uiState.protocolLogs.take(80).forEach { entry ->
                                    Text(
                                        text = "[${entry.timestamp}] ${entry.message}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = OpticalWhite.copy(alpha = 0.88f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = OpticalWhite)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = EtchedSilver)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = FocusGreen),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun ChecklistLine(step: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = step,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = ExposureAmber,
        )
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = EtchedSilver)
    }
}
