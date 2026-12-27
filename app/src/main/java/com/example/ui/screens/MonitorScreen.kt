package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FilterTiltShift
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.cinema.AnamorphicDesqueeze
import com.example.cinema.AspectMatte
import com.example.cinema.CinemaScopes
import com.example.cinema.ImageFlipMode
import com.example.cinema.LutEngine
import com.example.cinema.ScopeMode
import com.example.data.GridOverlayMode
import com.example.data.MonitorPreferences
import com.example.model.ActiveDial
import com.example.model.CameraUiState
import com.example.model.ConnectionStatus
import com.example.ui.components.CinemaFrameGuidesOverlay
import com.example.ui.components.CinemaScopeCard
import com.example.ui.components.CinemaToolsTray
import com.example.ui.components.CompactToolChip
import com.example.ui.components.ExposureReadoutButton
import com.example.ui.components.FalseColorLegendBar
import com.example.ui.components.LiveHistogramOverlay
import com.example.ui.components.LutControlTray
import com.example.ui.components.SplitCompareBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.ViewfinderGuidesOverlay
import com.example.ui.theme.AnodizedSurface
import com.example.ui.theme.ControlHousing
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.ExposureAmber
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MachinedDeck
import com.example.ui.theme.MatteObsidian
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson
import com.example.usb.CanonEosConstants
import kotlinx.coroutines.delay

@Composable
fun MonitorScreen(
    uiState: CameraUiState,
    preferences: MonitorPreferences,
    onScanUsb: () -> Unit,
    onConnectFirst: () -> Unit,
    onOpenLinkScreen: () -> Unit,
    onToggleLiveView: () -> Unit,
    onSelectDial: (ActiveDial) -> Unit,
    onSetAperture: (Int) -> Unit,
    onSetShutter: (Int) -> Unit,
    onSetIso: (Int) -> Unit,
    onSetEv: (Int) -> Unit,
    onSetWb: (Int) -> Unit,
    onSetDrive: (Int) -> Unit,
    onSetMetering: (Int) -> Unit,
    onSetAfMode: (Int) -> Unit,
    onDriveLens: (Int) -> Unit,
    onLiveViewTap: (Float, Float) -> Unit,
    onCycleZoom: () -> Unit,
    onToggleHalfPress: () -> Unit,
    onCaptureShutter: () -> Unit,
    onToggleVideoRecord: () -> Unit,
    onToggleProxyRecord: () -> Unit,
    onCycleGrid: () -> Unit,
    onCycleScope: () -> Unit,
    onSetScopeMode: (ScopeMode) -> Unit,
    onTogglePeaking: () -> Unit,
    onToggleZebra: () -> Unit,
    onSetZebraIre: (Int) -> Unit,
    onSelectLut: (String) -> Unit,
    onSetLutIntensity: (Float) -> Unit,
    onToggleLutSplit: () -> Unit,
    onSetLutSplitPos: (Float) -> Unit,
    onImportLutUri: (android.net.Uri) -> Unit,
    onDeleteCustomLut: (String) -> Unit,
    onToggleFalseColor: () -> Unit,
    onToggleBlueOnly: () -> Unit,
    onToggleSafeZones: () -> Unit,
    onSetAspectMatte: (AspectMatte) -> Unit,
    onSetMatteOpacity: (Float) -> Unit,
    onSetDesqueeze: (AnamorphicDesqueeze) -> Unit,
    onCycleDesqueeze: () -> Unit,
    onSetFlipMode: (ImageFlipMode) -> Unit,
    onToggleCleanHud: () -> Unit,
) {
    val cubePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportLutUri(uri)
    }

    var flashAlpha by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(uiState.shutterFlashTick) {
        if (uiState.shutterFlashTick > 0) {
            flashAlpha = 0.72f
            delay(110L)
            flashAlpha = 0f
        }
    }
    val animatedFlash by animateFloatAsState(
        targetValue = flashAlpha,
        animationSpec = spring(stiffness = 900f),
        label = "shutter_flash",
    )

    val lutActive = preferences.selectedLutId != LutEngine.LUT_NONE_ID
    val activeLutName = uiState.availableLuts.find { it.id == preferences.selectedLutId }?.name
    val splitActive = lutActive && preferences.lutSplitCompare && !preferences.showFalseColor && !preferences.showBlueOnly

    val sourceAspect = remember(uiState.liveViewBitmap, uiState.params.shootingModeCode) {
        val bmp = uiState.liveViewBitmap
        if (bmp != null && bmp.height > 0) {
            (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(1.33f, 1.85f)
        } else if (uiState.params.shootingModeCode == 0x14) {
            16f / 9f
        } else {
            1.5f
        }
    }
    val effectiveAspect = remember(preferences.anamorphicDesqueeze, sourceAspect) {
        preferences.anamorphicDesqueeze.outputAspect(sourceAspect)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MatteObsidian)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopTelemetryBar(
            uiState = uiState,
            preferences = preferences,
            activeLutName = if (lutActive) activeLutName else null,
            onOpenLink = onOpenLinkScreen,
            onToggleLiveView = onToggleLiveView,
        )

        // Viewfinder Canvas Container (dynamically scales for Anamorphic De-Squeeze)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .padding(horizontal = 12.dp)
                .aspectRatio(effectiveAspect)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .border(
                    width = if (uiState.isRecordingVideo || uiState.hdmiRecordingActive) 2.5.dp else 1.dp,
                    color = if (uiState.isRecordingVideo || uiState.hdmiRecordingActive) TallyCrimson else HairlineBorder,
                    shape = RoundedCornerShape(14.dp),
                ),
        ) {
            val frame = uiState.displayBitmap ?: uiState.liveViewBitmap
            if (uiState.isConnected && frame != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = preferences.flipMode.scaleX
                            scaleY = preferences.flipMode.scaleY
                        }
                        .pointerInput(splitActive, preferences.flipMode) {
                            detectTapGestures { offset ->
                                if (size.width > 0 && size.height > 0) {
                                    var nx = (offset.x / size.width).coerceIn(0f, 1f)
                                    var ny = (offset.y / size.height).coerceIn(0f, 1f)
                                    if (preferences.flipMode.scaleX < 0f) nx = 1f - nx
                                    if (preferences.flipMode.scaleY < 0f) ny = 1f - ny
                                    onLiveViewTap(nx, ny)
                                }
                            }
                        }
                        .then(
                            if (splitActive) {
                                Modifier.pointerInput(Unit) {
                                    detectHorizontalDragGestures { change, _ ->
                                        change.consume()
                                        if (size.width > 0) {
                                            onSetLutSplitPos(change.position.x / size.width)
                                        }
                                    }
                                }
                            } else Modifier
                        ),
                ) {
                    Image(
                        bitmap = frame.asImageBitmap(),
                        contentDescription = "Canon EOS RP Live View Feed",
                        contentScale = if (preferences.anamorphicDesqueeze == AnamorphicDesqueeze.OFF) ContentScale.Crop else ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize(),
                    )

                    val overlayMask = uiState.overlayMaskBitmap
                    if (overlayMask != null && (preferences.showFocusPeaking || preferences.showZebra) && !preferences.showFalseColor) {
                        Image(
                            bitmap = overlayMask.asImageBitmap(),
                            contentDescription = null,
                            contentScale = if (preferences.anamorphicDesqueeze == AnamorphicDesqueeze.OFF) ContentScale.Crop else ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                // Cinema Frame Mattes, Safe Zones & Split Compare Wipe
                CinemaFrameGuidesOverlay(
                    aspectMatte = preferences.aspectMatte,
                    matteOpacity = preferences.matteOpacity,
                    showSafeZones = preferences.showSafeZones && !uiState.cleanHudMode,
                    splitCompareActive = splitActive,
                    splitPosition = uiState.lutSplitPosition,
                    modifier = Modifier.fillMaxSize(),
                )

                if (!uiState.cleanHudMode) {
                    ViewfinderGuidesOverlay(
                        gridMode = preferences.gridMode,
                        showLevelLine = preferences.showLevelLine,
                        afX = uiState.afReticleX,
                        afY = uiState.afReticleY,
                        afConfirmed = uiState.afConfirmed,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Top-left live indicator + Timecode + LUT badge
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPill(
                            label = if (uiState.isRecordingVideo) {
                                "REC ${CinemaScopes.formatTimecode(uiState.recordingElapsedSec)}"
                            } else {
                                "LV ${uiState.liveViewFps.toInt()} FPS"
                            },
                            dotColor = if (uiState.isRecordingVideo) TallyCrimson else FocusGreen,
                        )
                        if (preferences.showFalseColor) {
                            StatusPill(label = "FALSE COLOR", dotColor = TallyCrimson)
                        } else if (preferences.showBlueOnly) {
                            StatusPill(label = "BLUE-ONLY", dotColor = OpticalCyan)
                        } else if (lutActive && activeLutName != null) {
                            StatusPill(label = "LUT $activeLutName", dotColor = ExposureAmber)
                        }
                        if (preferences.anamorphicDesqueeze != AnamorphicDesqueeze.OFF) {
                            StatusPill(
                                label = "DESQ ${preferences.anamorphicDesqueeze.label} • ${preferences.anamorphicDesqueeze.aspectLabel(sourceAspect)}",
                                dotColor = ExposureAmber,
                            )
                        }
                        if (preferences.videoSourceMode == com.example.cinema.VideoSourceMode.HDMI_CAPTURE) {
                            StatusPill(
                                label = if (preferences.usbControlOnlyMode) "HDMI • USB CTL" else "HDMI",
                                dotColor = if (uiState.hdmiCaptureActive) FocusGreen else OpticalCyan,
                            )
                        }
                        if (uiState.hdmiRecordingActive) {
                            StatusPill(
                                label = "HDMI REC ${CinemaScopes.formatTimecode(uiState.hdmiRecordingElapsedSec)}",
                                dotColor = TallyCrimson,
                            )
                        }
                        if (uiState.isRecordingProxy) {
                            StatusPill(
                                label = "PROXY ${CinemaScopes.formatTimecode(uiState.proxyElapsedSec)} • ${uiState.proxyFrameCount}f",
                                dotColor = ExposureAmber,
                            )
                        }
                        if (uiState.liveViewZoom > 1) {
                            StatusPill(label = "${uiState.liveViewZoom}x", dotColor = ExposureAmber)
                        }
                    }

                    if (splitActive) {
                        SplitCompareBadge(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp),
                        )
                    }

                    // Bottom-left False Color IRE Legend
                    if (preferences.showFalseColor) {
                        FalseColorLegendBar(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp),
                        )
                    }

                    // Bottom-right Scopes (Histogram / Waveform / RGB Parade / Vectorscope)
                    when (preferences.scopeMode) {
                        ScopeMode.HISTOGRAM -> LiveHistogramOverlay(
                            data = uiState.histogram,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .width(126.dp)
                                .padding(10.dp),
                        )
                        ScopeMode.WAVEFORM, ScopeMode.PARADE, ScopeMode.VECTORSCOPE -> CinemaScopeCard(
                            scopeMode = preferences.scopeMode,
                            scopeBitmap = uiState.scopeBitmap,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .width(if (preferences.scopeMode == ScopeMode.VECTORSCOPE) 104.dp else 148.dp)
                                .padding(10.dp),
                        )
                        ScopeMode.NONE -> Unit
                    }
                }
            } else {
                DisconnectedViewfinderHub(
                    status = uiState.connectionStatus,
                    deviceCount = uiState.detectedDevices.size,
                    hasCompatibleDevice = uiState.detectedDevices.any { it.isPtpCompatible || it.isCanon },
                    liveViewActive = uiState.liveViewActive,
                    onScanUsb = onScanUsb,
                    onConnectFirst = onConnectFirst,
                    onToggleLiveView = onToggleLiveView,
                )
            }

            if (animatedFlash > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(animatedFlash)
                        .background(Color.White)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Cinema Assist & Overlay Tool Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CompactToolChip(
                label = if (lutActive && activeLutName != null) activeLutName else "LUT",
                icon = Icons.Rounded.ColorLens,
                active = lutActive || uiState.activeDial == ActiveDial.LUT,
                activeColor = TallyCrimson,
                testTag = "chip_lut",
                onClick = { onSelectDial(ActiveDial.LUT) },
            )
            CompactToolChip(
                label = "Cinema",
                icon = Icons.Rounded.MovieFilter,
                active = uiState.activeDial == ActiveDial.CINEMA ||
                    preferences.aspectMatte != AspectMatte.NONE ||
                    preferences.anamorphicDesqueeze != AnamorphicDesqueeze.OFF ||
                    preferences.showSafeZones,
                activeColor = OpticalCyan,
                testTag = "chip_cinema_tools",
                onClick = { onSelectDial(ActiveDial.CINEMA) },
            )
            CompactToolChip(
                label = if (preferences.anamorphicDesqueeze == AnamorphicDesqueeze.OFF) {
                    "De-Sqz"
                } else {
                    "Ana ${preferences.anamorphicDesqueeze.label}"
                },
                icon = Icons.Rounded.AspectRatio,
                active = preferences.anamorphicDesqueeze != AnamorphicDesqueeze.OFF,
                activeColor = ExposureAmber,
                testTag = "chip_desqueeze",
                onClick = onCycleDesqueeze,
            )
            CompactToolChip(
                label = if (uiState.isRecordingProxy) "Stop Proxy" else "Proxy MP4",
                icon = if (uiState.isRecordingProxy) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                active = uiState.isRecordingProxy,
                activeColor = ExposureAmber,
                testTag = "chip_proxy_rec",
                onClick = onToggleProxyRecord,
            )
            CompactToolChip(
                label = "Scope: ${preferences.scopeMode.label}",
                icon = Icons.Rounded.AutoGraph,
                active = preferences.scopeMode != ScopeMode.NONE,
                activeColor = FocusGreen,
                testTag = "chip_scope_cycle",
                onClick = onCycleScope,
            )
            CompactToolChip(
                label = "FC",
                icon = Icons.Rounded.Thermostat,
                active = preferences.showFalseColor,
                activeColor = TallyCrimson,
                testTag = "chip_false_color",
                onClick = onToggleFalseColor,
            )
            CompactToolChip(
                label = "Peak",
                icon = Icons.Rounded.FilterTiltShift,
                active = preferences.showFocusPeaking,
                activeColor = TallyCrimson,
                testTag = "chip_peaking",
                onClick = onTogglePeaking,
            )
            CompactToolChip(
                label = "Zebra ${preferences.zebraIreThreshold}%",
                icon = Icons.Rounded.WbSunny,
                active = preferences.showZebra,
                testTag = "chip_zebra",
                onClick = onToggleZebra,
            )
            CompactToolChip(
                label = preferences.gridMode.label,
                icon = Icons.Rounded.GridOn,
                active = preferences.gridMode != GridOverlayMode.NONE,
                testTag = "chip_grid",
                onClick = onCycleGrid,
            )
            CompactToolChip(
                label = "${uiState.liveViewZoom}x",
                icon = Icons.Rounded.ZoomIn,
                active = uiState.liveViewZoom > 1,
                testTag = "chip_zoom",
                onClick = onCycleZoom,
            )
            CompactToolChip(
                label = if (uiState.cleanHudMode) "HUD Off" else "Clean",
                icon = if (uiState.cleanHudMode) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                active = uiState.cleanHudMode,
                activeColor = OpticalCyan,
                testTag = "chip_clean_hud",
                onClick = onToggleCleanHud,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Precision Exposure & Cinema Control Deck
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .padding(horizontal = 12.dp),
            shape = RoundedCornerShape(16.dp),
            color = AnodizedSurface,
            border = BorderStroke(1.dp, HairlineBorder),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ExposureReadoutButton(
                        caption = "Tv",
                        value = uiState.params.shutterLabel,
                        selected = uiState.activeDial == ActiveDial.SHUTTER,
                        enabled = uiState.isConnected,
                        testTag = "dial_shutter",
                        modifier = Modifier.weight(1.15f),
                        onClick = { onSelectDial(ActiveDial.SHUTTER) },
                    )
                    ExposureReadoutButton(
                        caption = "Av",
                        value = uiState.params.apertureLabel,
                        selected = uiState.activeDial == ActiveDial.APERTURE,
                        enabled = uiState.isConnected,
                        testTag = "dial_aperture",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectDial(ActiveDial.APERTURE) },
                    )
                    ExposureReadoutButton(
                        caption = "ISO",
                        value = uiState.params.isoLabel,
                        selected = uiState.activeDial == ActiveDial.ISO,
                        enabled = uiState.isConnected,
                        testTag = "dial_iso",
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectDial(ActiveDial.ISO) },
                    )
                    ExposureReadoutButton(
                        caption = "EV",
                        value = uiState.params.evLabel,
                        selected = uiState.activeDial == ActiveDial.EV,
                        enabled = uiState.isConnected,
                        testTag = "dial_ev",
                        modifier = Modifier.weight(0.95f),
                        onClick = { onSelectDial(ActiveDial.EV) },
                    )
                    ExposureReadoutButton(
                        caption = "WB",
                        value = uiState.params.wbLabel.take(4),
                        selected = uiState.activeDial == ActiveDial.WB,
                        enabled = uiState.isConnected,
                        testTag = "dial_wb",
                        modifier = Modifier.weight(0.9f),
                        onClick = { onSelectDial(ActiveDial.WB) },
                    )
                }

                // Expandable Tactile Dial / LUT / Cinema Drawer
                AnimatedVisibility(
                    visible = uiState.activeDial != ActiveDial.NONE,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MatteObsidian,
                        border = BorderStroke(1.dp, HairlineBorder),
                    ) {
                        when (uiState.activeDial) {
                            ActiveDial.LUT -> LutControlTray(
                                availableLuts = uiState.availableLuts,
                                preferences = preferences,
                                onSelectLut = onSelectLut,
                                onSetIntensity = onSetLutIntensity,
                                onToggleSplitCompare = onToggleLutSplit,
                                onImportCube = { cubePickerLauncher.launch(arrayOf("*/*")) },
                                onDeleteCustomLut = onDeleteCustomLut,
                            )
                            ActiveDial.CINEMA -> CinemaToolsTray(
                                preferences = preferences,
                                onSetScopeMode = onSetScopeMode,
                                onToggleFalseColor = onToggleFalseColor,
                                onToggleBlueOnly = onToggleBlueOnly,
                                onToggleSafeZones = onToggleSafeZones,
                                onSetAspectMatte = onSetAspectMatte,
                                onSetMatteOpacity = onSetMatteOpacity,
                                onSetDesqueeze = onSetDesqueeze,
                                onSetFlipMode = onSetFlipMode,
                                onSetZebraIre = onSetZebraIre,
                            )
                            else -> ParameterDialTray(
                                uiState = uiState,
                                onSetAperture = onSetAperture,
                                onSetShutter = onSetShutter,
                                onSetIso = onSetIso,
                                onSetEv = onSetEv,
                                onSetWb = onSetWb,
                                onSetDrive = onSetDrive,
                                onSetMetering = onSetMetering,
                                onSetAfMode = onSetAfMode,
                                onDriveLens = onDriveLens,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_focus_drive")
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectDial(ActiveDial.FOCUS) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (uiState.activeDial == ActiveDial.FOCUS) ExposureAmber.copy(alpha = 0.16f) else MachinedDeck,
                        border = BorderStroke(1.dp, if (uiState.activeDial == ActiveDial.FOCUS) ExposureAmber else HairlineBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = "Manual Focus Drive",
                                modifier = Modifier.size(16.dp),
                                tint = if (uiState.activeDial == ActiveDial.FOCUS) ExposureAmber else EtchedSilver,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "MF Drive",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.activeDial == ActiveDial.FOCUS) ExposureAmber else OpticalWhite,
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_quick_menu")
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectDial(ActiveDial.QUICK) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (uiState.activeDial == ActiveDial.QUICK) ExposureAmber.copy(alpha = 0.16f) else MachinedDeck,
                        border = BorderStroke(1.dp, if (uiState.activeDial == ActiveDial.QUICK) ExposureAmber else HairlineBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Drive, AF and Metering",
                                modifier = Modifier.size(16.dp),
                                tint = if (uiState.activeDial == ActiveDial.QUICK) ExposureAmber else EtchedSilver,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${uiState.params.afLabel} • ${uiState.params.driveLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.activeDial == ActiveDial.QUICK) ExposureAmber else OpticalWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Shutter, Half-Press AF, and Movie Record Trigger Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .testTag("btn_half_press_af")
                                .size(54.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onToggleHalfPress),
                            shape = CircleShape,
                            color = if (uiState.isHalfPressed) FocusGreen.copy(alpha = 0.22f) else ControlHousing,
                            border = BorderStroke(
                                width = if (uiState.isHalfPressed) 2.dp else 1.dp,
                                color = if (uiState.isHalfPressed) FocusGreen else HairlineBorder,
                            ),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "AF",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (uiState.isHalfPressed) FocusGreen else OpticalWhite,
                                )
                            }
                        }
                        Text(
                            text = if (uiState.isHalfPressed) "Locked" else "Half-Press",
                            style = MaterialTheme.typography.labelSmall,
                            color = EtchedSilver,
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .testTag("btn_shutter")
                                .size(78.dp)
                                .clip(CircleShape)
                                .border(
                                    width = 3.dp,
                                    color = if (uiState.isConnected) OpticalWhite else HairlineBorder,
                                    shape = CircleShape,
                                )
                                .clickable(onClick = onCaptureShutter)
                                .padding(6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        color = if (uiState.isConnected) TallyCrimson else ControlHousing,
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (uiState.isCapturing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        color = OpticalWhite,
                                        strokeWidth = 2.5.dp,
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Camera,
                                        contentDescription = "Capture Shutter",
                                        tint = if (uiState.isConnected) OpticalWhite else EtchedSilver,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = "SHUTTER",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.isConnected) OpticalWhite else EtchedSilver,
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .testTag("btn_proxy_record")
                                .size(54.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onToggleProxyRecord),
                            shape = CircleShape,
                            color = if (uiState.isRecordingProxy) ExposureAmber.copy(alpha = 0.24f) else ControlHousing,
                            border = BorderStroke(
                                width = if (uiState.isRecordingProxy) 2.dp else 1.dp,
                                color = if (uiState.isRecordingProxy) ExposureAmber else HairlineBorder,
                            ),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (uiState.isRecordingProxy) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                                    contentDescription = if (uiState.isRecordingProxy) "Stop Proxy MP4" else "Record Proxy MP4 to Phone",
                                    tint = if (uiState.isRecordingProxy) ExposureAmber else OpticalWhite,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Text(
                            text = if (uiState.isRecordingProxy) "Stop" else "Proxy",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.isRecordingProxy) ExposureAmber else EtchedSilver,
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .testTag("btn_movie_record")
                                .size(54.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onToggleVideoRecord),
                            shape = CircleShape,
                            color = if (uiState.isRecordingVideo) TallyCrimson.copy(alpha = 0.25f) else ControlHousing,
                            border = BorderStroke(
                                width = if (uiState.isRecordingVideo) 2.dp else 1.dp,
                                color = if (uiState.isRecordingVideo) TallyCrimson else HairlineBorder,
                            ),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (uiState.isRecordingVideo) Icons.Rounded.Stop else Icons.Rounded.Videocam,
                                    contentDescription = if (uiState.isRecordingVideo) "Stop Recording" else "Start Video Recording",
                                    tint = if (uiState.isRecordingVideo) TallyCrimson else OpticalWhite,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Text(
                            text = if (uiState.isRecordingVideo) "Stop" else "SD Rec",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.isRecordingVideo) TallyCrimson else EtchedSilver,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopTelemetryBar(
    uiState: CameraUiState,
    preferences: MonitorPreferences,
    activeLutName: String?,
    onOpenLink: () -> Unit,
    onToggleLiveView: () -> Unit,
) {
    val (statusLabel, dotColor) = when (val s = uiState.connectionStatus) {
        is ConnectionStatus.Connected -> s.model.ifBlank { "EOS RP" } to FocusGreen
        is ConnectionStatus.Connecting -> "Linking..." to ExposureAmber
        is ConnectionStatus.PermissionPending -> "Allow USB" to ExposureAmber
        is ConnectionStatus.Error -> "USB Error" to TallyCrimson
        ConnectionStatus.Disconnected -> "No Camera" to TallyCrimson
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 760.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusPill(
                label = statusLabel,
                dotColor = dotColor,
                modifier = Modifier.testTag("pill_usb_status"),
                onClick = onOpenLink,
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = ControlHousing,
                border = BorderStroke(1.dp, HairlineBorder),
            ) {
                Text(
                    text = uiState.params.shootingModeLabel,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = ExposureAmber,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }
            if (activeLutName != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = TallyCrimson.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, TallyCrimson.copy(alpha = 0.6f)),
                ) {
                    Text(
                        text = activeLutName,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = OpticalWhite,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (preferences.aspectMatte != AspectMatte.NONE) {
                Text(
                    text = preferences.aspectMatte.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = OpticalCyan,
                )
            }
            if (uiState.params.availableShots != null) {
                Text(
                    text = "[${uiState.params.availableShots}]",
                    style = MaterialTheme.typography.labelMedium,
                    color = EtchedSilver,
                )
            }
            if (uiState.params.batteryPercent != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BatteryChargingFull,
                        contentDescription = "Battery",
                        tint = if (uiState.params.batteryPercent <= 15) TallyCrimson else FocusGreen,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "${uiState.params.batteryPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = OpticalWhite,
                    )
                }
            }
            if (uiState.isConnected) {
                Surface(
                    modifier = Modifier
                        .testTag("btn_toggle_lv")
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleLiveView),
                    shape = RoundedCornerShape(8.dp),
                    color = if (uiState.liveViewActive) FocusGreen.copy(alpha = 0.16f) else ControlHousing,
                    border = BorderStroke(1.dp, if (uiState.liveViewActive) FocusGreen else HairlineBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (uiState.liveViewActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = "Toggle Live View",
                            tint = if (uiState.liveViewActive) FocusGreen else OpticalWhite,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (uiState.liveViewActive) "LV ON" else "LV OFF",
                            style = MaterialTheme.typography.labelSmall,
                            color = OpticalWhite,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DisconnectedViewfinderHub(
    status: ConnectionStatus,
    deviceCount: Int,
    hasCompatibleDevice: Boolean,
    liveViewActive: Boolean,
    onScanUsb: () -> Unit,
    onConnectFirst: () -> Unit,
    onToggleLiveView: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_usb_connect_hero_1797875129862),
            contentDescription = "Canon EOS RP USB-C Tether Illustration",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.55f),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x660B0C0E), Color(0xCC0B0C0E), Color(0xEE0B0C0E))
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    label = "USB-C PTP • 0x04A9:0x32DA",
                    dotColor = if (hasCompatibleDevice) FocusGreen else ExposureAmber,
                )
                if (deviceCount > 0) {
                    StatusPill(label = "$deviceCount USB", dotColor = FocusGreen)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (status) {
                    is ConnectionStatus.Connecting -> {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), color = ExposureAmber, strokeWidth = 2.5.dp)
                        Text("Opening PTP Session with ${status.deviceName}...", style = MaterialTheme.typography.titleSmall, color = OpticalWhite)
                    }
                    is ConnectionStatus.PermissionPending -> {
                        Text("Approve USB Access Prompt", style = MaterialTheme.typography.titleMedium, color = ExposureAmber)
                        Text("Tap OK on Android's system dialog for ${status.deviceName}.", style = MaterialTheme.typography.bodySmall, color = EtchedSilver)
                    }
                    is ConnectionStatus.Connected -> {
                        Text(if (liveViewActive) "Waiting for EVF frame..." else "Live View Paused", style = MaterialTheme.typography.titleMedium, color = OpticalWhite)
                        Button(
                            onClick = onToggleLiveView,
                            colors = ButtonDefaults.buttonColors(containerColor = TallyCrimson),
                            modifier = Modifier.testTag("btn_resume_lv"),
                        ) {
                            Text(if (liveViewActive) "Restart Live View" else "Start Live View")
                        }
                    }
                    is ConnectionStatus.Error -> {
                        Text(status.message, style = MaterialTheme.typography.titleSmall, color = TallyCrimson)
                        Button(
                            onClick = onScanUsb,
                            colors = ButtonDefaults.buttonColors(containerColor = TallyCrimson),
                            modifier = Modifier.testTag("btn_retry_scan"),
                        ) { Text("Scan USB-C") }
                    }
                    ConnectionStatus.Disconnected -> {
                        Text("Connect Canon EOS RP via USB-C", style = MaterialTheme.typography.titleMedium, color = OpticalWhite)
                        Text("Use a data-capable USB-C cable with Wi-Fi disabled on the camera.", style = MaterialTheme.typography.bodySmall, color = EtchedSilver)
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onConnectFirst,
                                enabled = hasCompatibleDevice,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TallyCrimson,
                                    disabledContainerColor = ControlHousing,
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("btn_connect_camera"),
                            ) {
                                Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Connect")
                            }
                            OutlinedButton(
                                onClick = onScanUsb,
                                border = BorderStroke(1.dp, HairlineBorder),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("btn_scan_usb"),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = OpticalWhite)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Scan Bus", color = OpticalWhite)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParameterDialTray(
    uiState: CameraUiState,
    onSetAperture: (Int) -> Unit,
    onSetShutter: (Int) -> Unit,
    onSetIso: (Int) -> Unit,
    onSetEv: (Int) -> Unit,
    onSetWb: (Int) -> Unit,
    onSetDrive: (Int) -> Unit,
    onSetMetering: (Int) -> Unit,
    onSetAfMode: (Int) -> Unit,
    onDriveLens: (Int) -> Unit,
) {
    when (uiState.activeDial) {
        ActiveDial.APERTURE -> DialOptionsRow(
            title = "Aperture",
            options = CanonEosConstants.APERTURE_OPTIONS.let { all ->
                val allowed = uiState.params.availableApertures
                if (allowed.isNotEmpty()) all.filter { it.code in allowed }.ifEmpty { all } else all
            },
            selectedCode = uiState.params.apertureCode,
            onSelect = onSetAperture,
        )
        ActiveDial.SHUTTER -> DialOptionsRow(
            title = "Shutter Speed",
            options = CanonEosConstants.SHUTTER_OPTIONS.let { all ->
                val allowed = uiState.params.availableShutters
                if (allowed.isNotEmpty()) all.filter { it.code in allowed }.ifEmpty { all } else all
            },
            selectedCode = uiState.params.shutterCode,
            onSelect = onSetShutter,
        )
        ActiveDial.ISO -> DialOptionsRow(
            title = "ISO Sensitivity",
            options = CanonEosConstants.ISO_OPTIONS.let { all ->
                val allowed = uiState.params.availableIsos
                if (allowed.isNotEmpty()) all.filter { it.code in allowed }.ifEmpty { all } else all
            },
            selectedCode = uiState.params.isoCode,
            onSelect = onSetIso,
        )
        ActiveDial.EV -> DialOptionsRow(
            title = "Exposure Compensation",
            options = CanonEosConstants.EXPOSURE_COMP_OPTIONS,
            selectedCode = uiState.params.evCode and 0xFF,
            onSelect = onSetEv,
        )
        ActiveDial.WB -> DialOptionsRow(
            title = "White Balance",
            options = CanonEosConstants.WHITE_BALANCE_OPTIONS,
            selectedCode = uiState.params.whiteBalanceCode,
            onSelect = onSetWb,
        )
        ActiveDial.FOCUS -> {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Electronic Focus Drive (Near / Far Steps)", style = MaterialTheme.typography.labelMedium, color = EtchedSilver)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val steps = listOf(
                        "<<<" to CanonEosConstants.LENS_NEAR_3,
                        "<<" to CanonEosConstants.LENS_NEAR_2,
                        "<" to CanonEosConstants.LENS_NEAR_1,
                        ">" to CanonEosConstants.LENS_FAR_1,
                        ">>" to CanonEosConstants.LENS_FAR_2,
                        ">>>" to CanonEosConstants.LENS_FAR_3,
                    )
                    steps.forEach { (label, code) ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onDriveLens(code) },
                            shape = RoundedCornerShape(8.dp),
                            color = ControlHousing,
                            border = BorderStroke(1.dp, HairlineBorder),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = if (uiState.isConnected) OpticalWhite else EtchedSilver,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
        ActiveDial.QUICK -> {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DialOptionsRow("AF Mode", CanonEosConstants.AF_MODE_OPTIONS, uiState.params.afModeCode, onSetAfMode, padded = false)
                DialOptionsRow("Drive Mode", CanonEosConstants.DRIVE_MODE_OPTIONS, uiState.params.driveModeCode, onSetDrive, padded = false)
                DialOptionsRow("Metering", CanonEosConstants.METERING_MODE_OPTIONS, uiState.params.meteringModeCode, onSetMetering, padded = false)
            }
        }
        else -> Unit
    }
}

@Composable
private fun DialOptionsRow(
    title: String,
    options: List<CanonEosConstants.EnumOption>,
    selectedCode: Int,
    onSelect: (Int) -> Unit,
    padded: Boolean = true,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(selectedCode, options) {
        val idx = options.indexOfFirst { it.code == selectedCode }
        if (idx >= 0) listState.scrollToItem((idx - 2).coerceAtLeast(0))
    }
    Column(
        modifier = if (padded) Modifier.padding(10.dp) else Modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = EtchedSilver)
        LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(options, key = { it.code }) { option ->
                val selected = option.code == selectedCode
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelect(option.code) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) ExposureAmber.copy(alpha = 0.2f) else ControlHousing,
                    border = BorderStroke(1.dp, if (selected) ExposureAmber else HairlineBorder),
                ) {
                    Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = option.label,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp,
                            color = if (selected) ExposureAmber else OpticalWhite,
                        )
                    }
                }
            }
        }
    }
}
