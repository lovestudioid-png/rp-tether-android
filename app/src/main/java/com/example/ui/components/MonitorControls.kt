package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MonitorPreferences
import com.example.model.ActiveDial
import com.example.model.CameraUiState
import com.example.model.QuickSettingsTab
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
import com.example.usb.CanonEosConstants
import com.example.usb.EosRpCapabilities
import com.example.usb.EosRpDialMode

/**
 * Minimal monospace exposure readout cell for the thin 48dp external monitor bottom bar.
 */
@Composable
fun MonitorBarReadout(
    label: String,
    value: String,
    selected: Boolean,
    enabled: Boolean,
    locked: Boolean = false,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxHeight()
            .minimumInteractiveComponentSize()
            .alpha(if (locked) 0.42f else 1f)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = if (selected) ExposureAmber.copy(alpha = 0.16f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, if (locked) HairlineBorder else ExposureAmber) else null,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (locked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "$label locked in current mode",
                        tint = EtchedSilver.copy(alpha = 0.8f),
                        modifier = Modifier.size(8.dp),
                    )
                }
                Text(
                    text = label,
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (selected && !locked) ExposureAmber else EtchedSilver.copy(alpha = 0.72f),
                    maxLines = 1,
                )
            }
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp,
                lineHeight = 13.sp,
                color = when {
                    locked -> EtchedSilver.copy(alpha = 0.75f)
                    selected -> ExposureAmber
                    enabled -> OpticalWhite
                    else -> EtchedSilver.copy(alpha = 0.6f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Ultra-minimal icon/label chip for the horizontally scrollable right side of the 48dp bottom bar.
 */
@Composable
fun MonitorBarToolPill(
    label: String,
    active: Boolean,
    activeColor: Color,
    testTag: String,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize()
            .height(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = if (active) activeColor.copy(alpha = 0.2f) else ControlHousing.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, if (active) activeColor else HairlineBorder.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(13.dp),
                    tint = if (active) activeColor else EtchedSilver,
                )
            }
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                fontSize = 10.sp,
                color = if (active) activeColor else OpticalWhite.copy(alpha = 0.9f),
                maxLines = 1,
            )
        }
    }
}

/**
 * Minimal round tactile button for the slim right-hand camera trigger rail.
 */
@Composable
fun RightRailActionButton(
    label: String,
    active: Boolean,
    activeColor: Color,
    testTag: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Surface(
            modifier = Modifier
                .testTag(testTag)
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = onClick),
            shape = CircleShape,
            color = if (active) activeColor.copy(alpha = 0.22f) else ControlHousing.copy(alpha = 0.85f),
            border = BorderStroke(if (active) 1.8.dp else 1.dp, if (active) activeColor else HairlineBorder),
        ) {
            Box(contentAlignment = Alignment.Center) {
                content()
            }
        }
        Text(
            text = label,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) activeColor else EtchedSilver,
            maxLines = 1,
        )
    }
}

/**
 * Compact floating parameter dial tray & tabbed EOS RP camera settings drawer
 * rendered over the bottom of the fixed viewfinder.
 */
@Composable
fun FloatingParameterDialTray(
    uiState: CameraUiState,
    preferences: MonitorPreferences,
    onSelectQuickTab: (QuickSettingsTab) -> Unit,
    onSelectDialMode: (EosRpDialMode) -> Unit,
    onCalibrateDialAsManual: () -> Unit,
    onToggleDialDirection: () -> Unit,
    onSwitchCameraMode: (Boolean) -> Unit,
    onSetProxyEnabled: (Boolean) -> Unit,
    onSetProxyIncludeUi: (Boolean) -> Unit,
    onSetProxyBitrateMbps: (Int) -> Unit,
    onSetProxyBakeLut: (Boolean) -> Unit,
    onSetGyroLogEnabled: (Boolean) -> Unit,
    onSetAperture: (Int) -> Unit,
    onSetShutter: (Int) -> Unit,
    onSetIso: (Int) -> Unit,
    onSetEv: (Int) -> Unit,
    onSetWb: (Int) -> Unit,
    onSetColorTemp: (Int) -> Unit,
    onSetWbShiftAb: (Int) -> Unit,
    onSetWbShiftGm: (Int) -> Unit,
    onSetPictureStyle: (Int) -> Unit,
    onSetColorSpace: (Int) -> Unit,
    onSetImageFormat: (Int) -> Unit,
    onSetMovieParam: (Int) -> Unit,
    onSetMovieSound: (Int) -> Unit,
    onSetAspectRatio: (Int) -> Unit,
    onSetHighIsoNr: (Int) -> Unit,
    onSetAutoPowerOff: (Int) -> Unit,
    onSetDofPreview: (Boolean) -> Unit,
    onSetDrive: (Int) -> Unit,
    onSetMetering: (Int) -> Unit,
    onSetAfMode: (Int) -> Unit,
    onSetEvfAfMode: (Int) -> Unit,
    onDriveLens: (Int) -> Unit,
    onFocusWheelDelta: (Int) -> Unit = {},
    onSetFocusWheelSpeed: (com.example.usb.FocusWheelSpeed) -> Unit = {},
    onToggleManualFocusLock: () -> Unit = {},
    focusPeakingActive: Boolean = false,
    onTogglePeaking: () -> Unit = {},
    onCycleZoom: () -> Unit = {},
    onResyncSettings: () -> Unit,
    onUnlockCameraControls: () -> Unit,
    onSetMovieServoAf: (Boolean) -> Unit = {},
    onSetContinuousAf: (Boolean) -> Unit = {},
    onOpenFocusWheel: () -> Unit = {},
    onSetFocusNearLimit: () -> Unit = {},
    onSetFocusFarLimit: () -> Unit = {},
    onClearFocusLimits: () -> Unit = {},
) {
    val caps = EosRpCapabilities.forParamsAndCaps(uiState.params, uiState.runtimeCapabilities)
    val rCaps = uiState.runtimeCapabilities
    when (uiState.activeDial) {
        ActiveDial.APERTURE -> MinimalDialRow(
            title = "APERTURE (${uiState.params.shootingModeLabel})",
            options = mergeOptions(CanonEosConstants.APERTURE_OPTIONS, uiState.params.availableApertures) {
                CanonEosConstants.formatAperture(it)
            },
            selectedCode = uiState.params.apertureCode,
            lockedReason = caps.aperture.lockReason,
            onSelect = onSetAperture,
        )
        ActiveDial.SHUTTER -> MinimalDialRow(
            title = "SHUTTER SPEED (${uiState.params.shootingModeLabel})",
            options = EosRpCapabilities.filterShuttersForModeAndCaps(
                mode = caps.dialMode,
                options = mergeOptions(CanonEosConstants.SHUTTER_OPTIONS, uiState.params.availableShutters) {
                    CanonEosConstants.formatShutter(it)
                },
                runtimeCaps = rCaps,
            ),
            selectedCode = uiState.params.shutterCode,
            lockedReason = caps.shutter.lockReason,
            onSelect = onSetShutter,
        )
        ActiveDial.ISO -> MinimalDialRow(
            title = "ISO SENSITIVITY (${uiState.params.shootingModeLabel})",
            options = EosRpCapabilities.filterIsosForCaps(
                options = mergeOptions(CanonEosConstants.ISO_OPTIONS, uiState.params.availableIsos) {
                    CanonEosConstants.formatIso(it)
                },
                runtimeCaps = rCaps,
            ),
            selectedCode = uiState.params.isoCode,
            lockedReason = caps.iso.lockReason,
            onSelect = onSetIso,
        )
        ActiveDial.EV -> MinimalDialRow(
            title = "EXPOSURE COMP (${uiState.params.shootingModeLabel})",
            options = CanonEosConstants.EXPOSURE_COMP_OPTIONS,
            selectedCode = uiState.params.evCode and 0xFF,
            lockedReason = caps.exposureComp.lockReason,
            onSelect = onSetEv,
        )
        ActiveDial.WB -> Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MinimalDialRow(
                title = "WHITE BALANCE",
                options = mergeOptions(CanonEosConstants.WHITE_BALANCE_OPTIONS, uiState.params.availableWhiteBalances) {
                    CanonEosConstants.formatWhiteBalance(it)
                },
                selectedCode = uiState.params.whiteBalanceCode,
                lockedReason = caps.whiteBalance.lockReason,
                onSelect = onSetWb,
                padded = false,
            )
            if (caps.colorTempKelvin.enabled) {
                MinimalDialRow(
                    title = "KELVIN COLOR TEMP",
                    options = CanonEosConstants.COLOR_TEMP_OPTIONS,
                    selectedCode = uiState.params.colorTempKelvin,
                    onSelect = onSetColorTemp,
                    padded = false,
                )
            }
        }
        ActiveDial.FOCUS -> Unit // Handled by dual vertical MF rails (assist left + wheel right)
        ActiveDial.QUICK -> {
            val isVideo = uiState.params.isVideoMode
            val modeAccent = if (isVideo) TallyCrimson else OpticalCyan
            val availableTabs = QuickSettingsTab.tabsFor(isVideo)
            val activeTab = if (uiState.quickSettingsTab in availableTabs) {
                uiState.quickSettingsTab
            } else {
                availableTabs.first()
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Header: Clear Photo / Video mode pill + mode-specific tabs + quick switch button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = modeAccent.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, modeAccent),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.PhotoCamera,
                                contentDescription = if (isVideo) "Video Mode" else "Photo Mode",
                                tint = modeAccent,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = if (isVideo) "VIDEO • ${uiState.params.shootingModeLabel}" else "PHOTO • ${uiState.params.shootingModeLabel}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = modeAccent,
                                maxLines = 1,
                            )
                        }
                    }

                    availableTabs.forEach { tab ->
                        val selected = activeTab == tab
                        Surface(
                            modifier = Modifier
                                .testTag("tab_q_${tab.name.lowercase()}")
                                .minimumInteractiveComponentSize()
                                .height(34.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onSelectQuickTab(tab) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) ExposureAmber.copy(alpha = 0.2f) else ControlHousing,
                            border = BorderStroke(1.dp, if (selected) ExposureAmber else HairlineBorder),
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = tab.label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.sp,
                                    color = if (selected) ExposureAmber else OpticalWhite,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    // Show remote Photo/Video toggle when connected camera supports OC_EOS_MOVIE_SELECT_SW,
                    // or offer a menu preview toggle while disconnected.
                    if (!uiState.isConnected || caps.supportsRemoteModeSwitch) {
                        Surface(
                            modifier = Modifier
                                .testTag("btn_switch_photo_video_mode")
                                .minimumInteractiveComponentSize()
                                .height(34.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onSwitchCameraMode(!isVideo) },
                            shape = RoundedCornerShape(6.dp),
                            color = ControlHousing,
                            border = BorderStroke(1.dp, HairlineBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = if (uiState.isConnected) "Switch Photo/Video Mode" else "Preview Photo/Video Menu",
                                    tint = OpticalWhite,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = when {
                                        uiState.isConnected && isVideo -> "To Photo"
                                        uiState.isConnected -> "To Video"
                                        isVideo -> "Preview Photo"
                                        else -> "Preview Video"
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 10.sp,
                                    color = OpticalWhite,
                                )
                            }
                        }
                    }
                }

                when (activeTab) {
                    QuickSettingsTab.PHOTO -> {
                        MinimalDialRow(
                            title = "PHOTO RESOLUTION & QUALITY",
                            options = EosRpCapabilities.filterImageFormatsForCaps(
                                options = mergeOptions(CanonEosConstants.IMAGE_FORMAT_OPTIONS, uiState.params.availableImageFormats) {
                                    CanonEosConstants.formatImageFormat(it)
                                },
                                runtimeCaps = rCaps,
                            ),
                            selectedCode = uiState.params.imageFormatCode,
                            onSelect = onSetImageFormat,
                            padded = false,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                MinimalDialRow(
                                    title = "ASPECT RATIO",
                                    options = mergeOptions(CanonEosConstants.ASPECT_RATIO_OPTIONS, uiState.params.availableAspectRatios) {
                                        CanonEosConstants.formatAspectRatio(it)
                                    },
                                    selectedCode = uiState.params.aspectRatioCode,
                                    onSelect = onSetAspectRatio,
                                    padded = false,
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                MinimalDialRow(
                                    title = "DRIVE MODE",
                                    options = mergeOptions(CanonEosConstants.DRIVE_MODE_OPTIONS, uiState.params.availableDriveModes) {
                                        CanonEosConstants.formatDriveMode(it)
                                    },
                                    selectedCode = uiState.params.driveModeCode,
                                    onSelect = onSetDrive,
                                    padded = false,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                MinimalDialRow(
                                    title = "METERING",
                                    options = mergeOptions(CanonEosConstants.METERING_MODE_OPTIONS, uiState.params.availableMeteringModes) {
                                        CanonEosConstants.formatMeteringMode(it)
                                    },
                                    selectedCode = uiState.params.meteringModeCode,
                                    lockedReason = caps.meteringMode.lockReason,
                                    onSelect = onSetMetering,
                                    padded = false,
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                MinimalDialRow(
                                    title = "HIGH ISO NR",
                                    options = mergeOptions(CanonEosConstants.HIGH_ISO_NR_OPTIONS, uiState.params.availableHighIsoNrs) {
                                        CanonEosConstants.formatHighIsoNr(it)
                                    },
                                    selectedCode = uiState.params.highIsoNrCode,
                                    lockedReason = caps.highIsoNr.lockReason,
                                    onSelect = onSetHighIsoNr,
                                    padded = false,
                                )
                            }
                        }
                    }

                    QuickSettingsTab.VIDEO -> {
                        val videoOptions = if (uiState.params.movieParam4Options.isNotEmpty()) {
                            uiState.params.movieParam4Options.map {
                                CanonEosConstants.EnumOption(it.optionCode, it.label)
                            }
                        } else {
                            mergeOptions(CanonEosConstants.MOVIE_PARAM_OPTIONS, uiState.params.availableMovieParams) {
                                CanonEosConstants.formatMovieParam(it)
                            }
                        }
                        MinimalDialRow(
                            title = "VIDEO RESOLUTION & FPS",
                            options = videoOptions,
                            selectedCode = uiState.params.movieParamCode,
                            lockedReason = if (uiState.isRecordingVideo) "Stop REC to change" else caps.movieParam.lockReason,
                            onSelect = onSetMovieParam,
                            padded = false,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                MinimalDialRow(
                                    title = "MOVIE SOUND",
                                    options = CanonEosConstants.MOVIE_SOUND_OPTIONS,
                                    selectedCode = uiState.params.movieSoundCode,
                                    lockedReason = caps.movieSound.lockReason,
                                    onSelect = onSetMovieSound,
                                    padded = false,
                                )
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                MinimalDialRow(
                                    title = "HIGH ISO NR",
                                    options = mergeOptions(CanonEosConstants.HIGH_ISO_NR_OPTIONS, uiState.params.availableHighIsoNrs) {
                                        CanonEosConstants.formatHighIsoNr(it)
                                    },
                                    selectedCode = uiState.params.highIsoNrCode,
                                    lockedReason = caps.highIsoNr.lockReason,
                                    onSelect = onSetHighIsoNr,
                                    padded = false,
                                )
                            }
                        }
                        // Mobile 24fps CFR Proxy recording quick settings right inside the Video tab
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("PHONE PROXY MP4 (LOCKED 24 FPS)", style = MaterialTheme.typography.labelSmall, color = EtchedSilver)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DrawerActionButton(
                                    label = if (preferences.proxyEnabled) "Proxy ON" else "Proxy OFF",
                                    icon = Icons.Rounded.Videocam,
                                    active = preferences.proxyEnabled,
                                    activeColor = ExposureAmber,
                                    testTag = "btn_video_tab_proxy_toggle",
                                    onClick = { onSetProxyEnabled(!preferences.proxyEnabled) },
                                )
                                DrawerActionButton(
                                    label = if (preferences.proxyIncludeUi) "Full UI" else "Feed Only",
                                    icon = Icons.Rounded.Visibility,
                                    active = preferences.proxyIncludeUi,
                                    activeColor = OpticalCyan,
                                    testTag = "btn_video_proxy_ui_mode",
                                    onClick = { onSetProxyIncludeUi(!preferences.proxyIncludeUi) },
                                )
                                listOf(1, 2, 3, 4).forEach { mbps ->
                                    val selected = preferences.proxyBitrateMbps == mbps
                                    Surface(
                                        modifier = Modifier
                                            .testTag("btn_video_proxy_${mbps}m")
                                            .minimumInteractiveComponentSize()
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onSetProxyBitrateMbps(mbps) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (selected) ExposureAmber.copy(alpha = 0.22f) else MatteObsidian,
                                        border = BorderStroke(1.dp, if (selected) ExposureAmber else HairlineBorder),
                                    ) {
                                        Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${mbps}M",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = 11.sp,
                                                color = if (selected) ExposureAmber else OpticalWhite,
                                            )
                                        }
                                    }
                                }
                                DrawerActionButton(
                                    label = if (preferences.proxyBakeLut) "LUT Bake" else "Clean Log",
                                    icon = Icons.Rounded.Visibility,
                                    active = preferences.proxyBakeLut,
                                    activeColor = FocusGreen,
                                    testTag = "btn_video_proxy_lut_bake",
                                    onClick = { onSetProxyBakeLut(!preferences.proxyBakeLut) },
                                )
                                DrawerActionButton(
                                    label = if (preferences.gyroLogEnabled) "Gyro ON" else "Gyro OFF",
                                    icon = Icons.Rounded.RotateRight,
                                    active = preferences.gyroLogEnabled,
                                    activeColor = OpticalCyan,
                                    testTag = "btn_video_tab_gyro_toggle",
                                    onClick = { onSetGyroLogEnabled(!preferences.gyroLogEnabled) },
                                )
                            }
                        }
                    }

                    QuickSettingsTab.COLOR -> {
                        MinimalDialRow(
                            title = "PICTURE STYLE / PROFILE",
                            options = mergeOptions(CanonEosConstants.PICTURE_STYLE_OPTIONS, uiState.params.availablePictureStyles) {
                                CanonEosConstants.formatPictureStyle(it)
                            },
                            selectedCode = uiState.params.pictureStyleCode,
                            lockedReason = caps.pictureStyle.lockReason,
                            onSelect = onSetPictureStyle,
                            padded = false,
                        )
                        MinimalDialRow(
                            title = "WHITE BALANCE",
                            options = mergeOptions(CanonEosConstants.WHITE_BALANCE_OPTIONS, uiState.params.availableWhiteBalances) {
                                CanonEosConstants.formatWhiteBalance(it)
                            },
                            selectedCode = uiState.params.whiteBalanceCode,
                            lockedReason = caps.whiteBalance.lockReason,
                            onSelect = onSetWb,
                            padded = false,
                        )
                        if (caps.colorTempKelvin.enabled) {
                            MinimalDialRow(
                                title = "COLOR TEMP (KELVIN)",
                                options = CanonEosConstants.COLOR_TEMP_OPTIONS,
                                selectedCode = uiState.params.colorTempKelvin,
                                onSelect = onSetColorTemp,
                                padded = false,
                            )
                        }
                        if (caps.colorSpace.enabled || caps.wbShift.enabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                if (caps.colorSpace.enabled) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        MinimalDialRow(
                                            title = "COLOR SPACE",
                                            options = CanonEosConstants.COLOR_SPACE_OPTIONS,
                                            selectedCode = uiState.params.colorSpaceCode,
                                            onSelect = onSetColorSpace,
                                            padded = false,
                                        )
                                    }
                                }
                                if (caps.wbShift.enabled) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        MinimalDialRow(
                                            title = "WB SHIFT A/B",
                                            options = CanonEosConstants.WB_SHIFT_OPTIONS,
                                            selectedCode = uiState.params.wbShiftAb,
                                            onSelect = onSetWbShiftAb,
                                            padded = false,
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        MinimalDialRow(
                                            title = "WB SHIFT G/M",
                                            options = CanonEosConstants.WB_SHIFT_OPTIONS,
                                            selectedCode = uiState.params.wbShiftGm,
                                            onSelect = onSetWbShiftGm,
                                            padded = false,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    QuickSettingsTab.FOCUS -> {
                        val range = uiState.focusRange
                        val servoOn = uiState.params.movieServoAfOn != false && !uiState.manualFocusLock && !uiState.params.isManualFocus
                        val contAfOn = uiState.params.continuousAfOn == true && !uiState.manualFocusLock && !uiState.params.isManualFocus
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (isVideo) {
                                    // On Canon EOS RP / R bodies, 0xD108 returns Camera Busy in Movie mode;
                                    // Movie Servo AF (0xD179) is the real writable video AF/MF control.
                                    MinimalDialRow(
                                        title = "MOVIE SERVO AF (0xD179)",
                                        options = listOf(
                                            CanonEosConstants.EnumOption(1, "Servo ON"),
                                            CanonEosConstants.EnumOption(0, "OFF (MF)"),
                                        ),
                                        selectedCode = if (servoOn) 1 else 0,
                                        lockedReason = null,
                                        onSelect = { code -> onSetMovieServoAf(code == 1) },
                                        padded = false,
                                    )
                                } else {
                                    MinimalDialRow(
                                        title = "AF MODE (0xD108)",
                                        options = EosRpCapabilities.filterAfModesForMode(
                                            mode = caps.dialMode,
                                            options = mergeOptions(CanonEosConstants.AF_MODE_OPTIONS, uiState.params.availableAfModes) {
                                                CanonEosConstants.formatAfMode(it)
                                            },
                                        ),
                                        selectedCode = uiState.params.afModeCode,
                                        lockedReason = caps.afMode.lockReason,
                                        onSelect = onSetAfMode,
                                        padded = false,
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                MinimalDialRow(
                                    title = "LIVE VIEW AF METHOD",
                                    options = mergeOptions(CanonEosConstants.EVF_AF_MODE_OPTIONS, uiState.params.availableEvfAfModes) {
                                        CanonEosConstants.formatEvfAfMode(it)
                                    },
                                    selectedCode = uiState.params.evfAfModeCode,
                                    lockedReason = caps.evfAfMode.lockReason,
                                    onSelect = onSetEvfAfMode,
                                    padded = false,
                                )
                            }
                        }

                        // Row 2: Quick Focus Assist & MF Tools
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FocusMenuPill(
                                label = "Open MF Wheel",
                                active = uiState.activeDial == ActiveDial.FOCUS,
                                activeColor = ExposureAmber,
                                testTag = "btn_focus_menu_open_wheel",
                                onClick = onOpenFocusWheel,
                            )
                            FocusMenuPill(
                                label = if (uiState.manualFocusLock) "MF LOCKED" else if (uiState.params.isManualFocus) "Body in MF" else "MF Lock",
                                active = uiState.manualFocusLock || uiState.params.isManualFocus,
                                activeColor = ExposureAmber,
                                enabled = !uiState.params.isManualFocus,
                                testTag = "btn_focus_menu_mf_lock",
                                onClick = onToggleManualFocusLock,
                            )
                            if (!isVideo) {
                                FocusMenuPill(
                                    label = if (contAfOn) "Cont AF: ON" else "Cont AF: OFF",
                                    active = contAfOn,
                                    activeColor = OpticalCyan,
                                    testTag = "btn_focus_menu_cont_af",
                                    onClick = { onSetContinuousAf(!contAfOn) },
                                )
                            }
                            FocusMenuPill(
                                label = if (focusPeakingActive) "Peaking ON" else "Peaking",
                                active = focusPeakingActive,
                                activeColor = FocusGreen,
                                testTag = "btn_focus_menu_peaking",
                                onClick = onTogglePeaking,
                            )
                            FocusMenuPill(
                                label = "Zoom ${uiState.liveViewZoom}x",
                                active = uiState.liveViewZoom > 1,
                                activeColor = ExposureAmber,
                                testTag = "btn_focus_menu_zoom",
                                onClick = onCycleZoom,
                            )
                        }

                        // Row 3: Focus Limits readout + 1-tap calibration
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val posText = if (range.hasCalibratedSpan) {
                                val rel = (range.positionSteps - range.nearLimitSteps!!).coerceAtLeast(0)
                                val span = range.farLimitSteps!! - range.nearLimitSteps!!
                                "LIMITS: $rel / $span steps"
                            } else {
                                val nearTag = if (range.hasNearLimit) "N=${range.nearLimitSteps ?: "STOP"}" else "N=--"
                                val farTag = if (range.hasFarLimit) "∞=${range.farLimitSteps ?: "STOP"}" else "∞=--"
                                "POS ${range.positionSteps} • $nearTag • $farTag"
                            }
                            Text(
                                text = posText,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = if (range.hasCalibratedSpan) FocusGreen else EtchedSilver,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                            FocusMenuPill(
                                label = if (range.hasNearLimit) "N OK" else "SET N",
                                active = range.hasNearLimit,
                                activeColor = FocusGreen,
                                testTag = "btn_focus_menu_set_near",
                                onClick = onSetFocusNearLimit,
                            )
                            FocusMenuPill(
                                label = if (range.hasFarLimit) "∞ OK" else "SET ∞",
                                active = range.hasFarLimit,
                                activeColor = FocusGreen,
                                testTag = "btn_focus_menu_set_far",
                                onClick = onSetFocusFarLimit,
                            )
                            if (range.hasAnyLimit) {
                                FocusMenuPill(
                                    label = "CLR",
                                    active = false,
                                    activeColor = TallyCrimson,
                                    testTag = "btn_focus_menu_clear_limits",
                                    onClick = onClearFocusLimits,
                                )
                            }
                        }

                        if (caps.dofPreview.enabled) {
                            DrawerActionButton(
                                label = if (uiState.params.dofPreviewOn) "Depth of Field Preview ON" else "Depth of Field Preview",
                                icon = Icons.Rounded.Visibility,
                                active = uiState.params.dofPreviewOn,
                                activeColor = ExposureAmber,
                                testTag = "btn_dof_preview",
                                onClick = { onSetDofPreview(!uiState.params.dofPreviewOn) },
                            )
                        }
                    }

                    QuickSettingsTab.CAMERA -> {
                        // Detected Canon model's physical mode dial strip (clockwise from M)
                        val dialSequence = uiState.activeProfile.dialSequence
                        val dialListState = rememberLazyListState()
                        LaunchedEffect(uiState.params.dialMode, dialSequence) {
                            val idx = dialSequence.indexOf(uiState.params.dialMode)
                            if (idx >= 0) dialListState.scrollToItem((idx - 2).coerceAtLeast(0))
                        }
                        val rawCodeTag = uiState.params.lastModeRawCode?.let { "0x${it.toString(16).uppercase()}" } ?: "waiting"
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${uiState.activeProfileBadge} DIAL (0xD105: $rawCodeTag)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EtchedSilver,
                                    maxLines = 1,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        modifier = Modifier
                                            .testTag("btn_dial_direction")
                                            .minimumInteractiveComponentSize()
                                            .height(28.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(onClick = onToggleDialDirection),
                                        shape = RoundedCornerShape(6.dp),
                                        color = MatteObsidian,
                                        border = BorderStroke(1.dp, HairlineBorder),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (uiState.params.dialDirectionCw) Icons.Rounded.RotateRight else Icons.Rounded.RotateLeft,
                                                contentDescription = "Rotation Direction",
                                                tint = OpticalCyan,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Text(
                                                text = if (uiState.params.dialDirectionCw) "CW" else "CCW",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = OpticalCyan,
                                            )
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .testTag("btn_dial_reset_m")
                                            .minimumInteractiveComponentSize()
                                            .height(28.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(onClick = onCalibrateDialAsManual),
                                        shape = RoundedCornerShape(6.dp),
                                        color = ExposureAmber.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, ExposureAmber),
                                    ) {
                                        Box(modifier = Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "Set = M",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = ExposureAmber,
                                            )
                                        }
                                    }
                                }
                            }
                            LazyRow(state = dialListState, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                items(dialSequence, key = { it.name }) { mode ->
                                    val selected = uiState.params.dialMode == mode
                                    val accent = if (mode.isVideo) TallyCrimson else OpticalCyan
                                    Surface(
                                        modifier = Modifier
                                            .testTag("btn_dial_${mode.name.lowercase()}")
                                            .minimumInteractiveComponentSize()
                                            .height(36.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { onSelectDialMode(mode) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (selected) accent.copy(alpha = 0.24f) else MatteObsidian,
                                        border = BorderStroke(1.dp, if (selected) accent else HairlineBorder),
                                    ) {
                                        Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                text = mode.shortLabel,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = 11.sp,
                                                color = if (selected) accent else OpticalWhite,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        MinimalDialRow(
                            title = "AUTO POWER OFF",
                            options = CanonEosConstants.AUTO_POWER_OFF_OPTIONS,
                            selectedCode = uiState.params.autoPowerOffSec,
                            onSelect = onSetAutoPowerOff,
                            padded = false,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DrawerActionButton(
                                label = "Sync Settings",
                                icon = Icons.Rounded.Sync,
                                active = false,
                                activeColor = FocusGreen,
                                testTag = "btn_resync_camera_settings",
                                modifier = Modifier.weight(1f),
                                onClick = onResyncSettings,
                            )
                            DrawerActionButton(
                                label = "Unlock Buttons",
                                icon = Icons.Rounded.LockOpen,
                                active = false,
                                activeColor = OpticalCyan,
                                testTag = "btn_unlock_camera_ui",
                                modifier = Modifier.weight(1f),
                                onClick = onUnlockCameraControls,
                            )
                            if (!uiState.isConnected) {
                                DrawerActionButton(
                                    label = if (isVideo) "Preview Photo" else "Preview Video",
                                    icon = if (isVideo) Icons.Rounded.PhotoCamera else Icons.Rounded.Videocam,
                                    active = false,
                                    activeColor = modeAccent,
                                    testTag = "btn_camera_tab_switch_mode",
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSwitchCameraMode(!isVideo) },
                                )
                            }
                        }
                    }
                }
            }
        }
        else -> Unit
    }
}

internal fun mergeOptions(
    defaults: List<CanonEosConstants.EnumOption>,
    cameraReported: List<Int>,
    formatter: (Int) -> String,
): List<CanonEosConstants.EnumOption> {
    if (cameraReported.isEmpty()) return defaults
    val byCode = defaults.associateBy { it.code }
    return cameraReported.distinct().map { code ->
        byCode[code] ?: CanonEosConstants.EnumOption(code, formatter(code))
    }
}

@Composable
private fun DrawerActionButton(
    label: String,
    icon: ImageVector,
    active: Boolean,
    activeColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .testTag(testTag)
            .height(42.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (active) activeColor.copy(alpha = 0.22f) else ControlHousing,
        border = BorderStroke(1.dp, if (active) activeColor else HairlineBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) activeColor else OpticalWhite,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                color = if (active) activeColor else OpticalWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MinimalDialRow(
    title: String,
    options: List<CanonEosConstants.EnumOption>,
    selectedCode: Int,
    onSelect: (Int) -> Unit,
    lockedReason: String? = null,
    padded: Boolean = true,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(selectedCode, options) {
        val idx = options.indexOfFirst { it.code == selectedCode }
        if (idx >= 0) listState.scrollToItem((idx - 2).coerceAtLeast(0))
    }
    Column(
        modifier = if (padded) Modifier.padding(horizontal = 10.dp, vertical = 8.dp) else Modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = EtchedSilver, maxLines = 1)
        if (lockedReason != null) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MatteObsidian.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.6f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = EtchedSilver.copy(alpha = 0.8f),
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = lockedReason,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = EtchedSilver,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                items(options, key = { it.code }) { option ->
                    val selected = option.code == selectedCode
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .height(38.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSelect(option.code) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) ExposureAmber.copy(alpha = 0.22f) else MatteObsidian,
                        border = BorderStroke(1.dp, if (selected) ExposureAmber else HairlineBorder),
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = option.label,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 11.5.sp,
                                color = if (selected) ExposureAmber else OpticalWhite,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusMenuPill(
    label: String,
    active: Boolean,
    activeColor: Color,
    testTag: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize()
            .height(32.dp)
            .alpha(if (enabled) 1f else 0.65f)
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = if (active) activeColor.copy(alpha = 0.2f) else MatteObsidian,
        border = BorderStroke(1.dp, if (active) activeColor else HairlineBorder),
    ) {
        Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                fontSize = 10.5.sp,
                color = if (active) activeColor else OpticalWhite,
                maxLines = 1,
            )
        }
    }
}

