package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.FilterTiltShift
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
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
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.cinema.AnamorphicDesqueeze
import com.example.cinema.AspectMatte
import com.example.cinema.CinemaScopes
import com.example.cinema.ImageFlipMode
import com.example.cinema.LutEngine
import com.example.cinema.ScopeMode
import com.example.cinema.ScopeSize
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.BoxWithConstraints
import com.example.cinema.rememberHorizonLevelState
import com.example.data.GridOverlayMode
import com.example.data.MonitorPreferences
import com.example.model.ActiveDial
import com.example.model.CameraUiState
import com.example.model.ConnectionStatus
import com.example.model.QuickSettingsTab
import com.example.ui.components.BatteryStatusPill
import com.example.ui.components.BrightnessBoostPill
import com.example.ui.components.CinemaFrameGuidesOverlay
import com.example.ui.components.CinemaScopeCard
import com.example.ui.components.CinemaToolsTray
import com.example.ui.components.FalseColorLegendBar
import com.example.ui.components.FloatingParameterDialTray
import com.example.ui.components.LiveHistogramOverlay
import com.example.ui.components.RotaryWheelPanel
import com.example.ui.components.VerticalModeTogglePill
import com.example.ui.components.VerticalMonitorLayout
import com.example.ui.components.detectTwoFingerPinch
import com.example.ui.components.mergeOptions
import com.example.ui.components.LutControlTray
import com.example.ui.components.MonitorBarReadout
import com.example.ui.components.MonitorBarToolPill
import com.example.ui.components.RightRailActionButton
import com.example.ui.components.SplitCompareBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.ViewfinderGuidesOverlay
import com.example.ui.theme.ControlHousing
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeepGlassScrim
import com.example.ui.theme.DrawerGlass
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.ExposureAmber
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MatteObsidian
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson
import kotlinx.coroutines.delay

/**
 * Professional zero-scroll, landscape-locked external field monitor.
 * Keeps ~80% of the screen dedicated to the fixed live preview with
 * razor-thin floating telemetry, a 48dp bottom exposure/tool strip,
 * a 60dp right-hand camera trigger rail, and floating glass drawers.
 */
@Composable
fun MonitorScreen(
    uiState: CameraUiState,
    preferences: MonitorPreferences,
    onScanUsb: () -> Unit,
    onConnectFirst: () -> Unit,
    onOpenLinkScreen: () -> Unit,
    onToggleLiveView: () -> Unit,
    onRestartLiveView: () -> Unit,
    onSelectDial: (ActiveDial) -> Unit,
    onSelectQuickTab: (QuickSettingsTab) -> Unit,
    onSelectDialMode: (com.example.usb.EosRpDialMode) -> Unit,
    onCalibrateDialAsManual: () -> Unit,
    onToggleDialDirection: () -> Unit,
    onSwitchCameraMode: (Boolean) -> Unit,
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
    onSetMovieServoAf: (Boolean) -> Unit = {},
    onSetContinuousAf: (Boolean) -> Unit = {},
    onDriveLens: (Int) -> Unit,
    onFocusWheelDelta: (Int) -> Unit = {},
    onFocusWheelRelease: () -> Unit = {},
    onFocusHoldStart: (Int) -> Unit = {},
    onFocusHoldStop: () -> Unit = {},
    onSetFocusNearLimit: () -> Unit = {},
    onSetFocusFarLimit: () -> Unit = {},
    onClearFocusLimits: () -> Unit = {},
    onSetFocusWheelSpeed: (com.example.usb.FocusWheelSpeed) -> Unit = {},
    onToggleManualFocusLock: () -> Unit = {},
    onResyncSettings: () -> Unit,
    onUnlockCameraControls: () -> Unit,
    onOpenRecordedClips: () -> Unit,
    onLiveViewTap: (Float, Float) -> Unit,
    onCycleZoom: () -> Unit,
    onPreviewPan: (Float, Float) -> Unit,
    onToggleHalfPress: () -> Unit,
    onCaptureShutter: () -> Unit,
    onToggleVideoRecord: () -> Unit,
    onSetProxyEnabled: (Boolean) -> Unit,
    onSetProxyIncludeUi: (Boolean) -> Unit,
    onCycleGrid: () -> Unit,
    onCycleScope: () -> Unit,
    onSetScopeMode: (ScopeMode) -> Unit,
    onCycleScopeSize: () -> Unit,
    onSetScopeSize: (ScopeSize) -> Unit,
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
    onCycleAspectMatte: () -> Unit,
    onSetMatteOpacity: (Float) -> Unit,
    onSetDesqueeze: (AnamorphicDesqueeze) -> Unit,
    onCycleDesqueeze: () -> Unit,
    onSetFlipMode: (ImageFlipMode) -> Unit,
    onToggleCleanHud: () -> Unit,
    onToggleSettingsLock: () -> Unit,
    onToggleVerticalMode: () -> Unit,
    onCycleVerticalRotation: () -> Unit,
    onToggleBrightnessBoost: () -> Unit,
    onQuickToggleVideoSource: () -> Unit,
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
            delay(100L)
            flashAlpha = 0f
        }
    }
    val animatedFlash by animateFloatAsState(
        targetValue = flashAlpha,
        animationSpec = spring(stiffness = 950f),
        label = "shutter_flash",
    )

    val lutActive = preferences.selectedLutId != LutEngine.LUT_NONE_ID
    val activeLutName = uiState.availableLuts.find { it.id == preferences.selectedLutId }?.name
    val splitActive = lutActive && preferences.lutSplitCompare && !preferences.showFalseColor && !preferences.showBlueOnly

    val sourceAspect = remember(uiState.liveViewBitmap, uiState.params.isVideoMode) {
        val bmp = uiState.liveViewBitmap
        if (bmp != null && bmp.height > 0) {
            (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(1.33f, 1.85f)
        } else if (uiState.params.isVideoMode) {
            16f / 9f
        } else {
            1.5f
        }
    }
    val effectiveAspect = remember(preferences.anamorphicDesqueeze, sourceAspect) {
        preferences.anamorphicDesqueeze.outputAspect(sourceAspect)
    }

    val tallyColor = when {
        uiState.isRecordingVideo || uiState.isRecordingHdmi -> TallyCrimson
        uiState.isRecordingProxy -> ExposureAmber
        else -> Color.Transparent
    }

    if (preferences.verticalMode) {
        VerticalMonitorLayout(
            uiState = uiState,
            preferences = preferences,
            activeLutName = activeLutName,
            lutActive = lutActive,
            splitActive = splitActive,
            sourceAspect = sourceAspect,
            effectiveAspect = effectiveAspect,
            animatedFlash = animatedFlash,
            onOpenCubePicker = { cubePickerLauncher.launch(arrayOf("*/*")) },
            onScanUsb = onScanUsb,
            onConnectFirst = onConnectFirst,
            onOpenLinkScreen = onOpenLinkScreen,
            onToggleLiveView = onToggleLiveView,
            onRestartLiveView = onRestartLiveView,
            onSelectDial = onSelectDial,
            onSelectQuickTab = onSelectQuickTab,
            onSelectDialMode = onSelectDialMode,
            onCalibrateDialAsManual = onCalibrateDialAsManual,
            onToggleDialDirection = onToggleDialDirection,
            onSwitchCameraMode = onSwitchCameraMode,
            onSetProxyBitrateMbps = onSetProxyBitrateMbps,
            onSetProxyBakeLut = onSetProxyBakeLut,
            onSetGyroLogEnabled = onSetGyroLogEnabled,
            onSetAperture = onSetAperture,
            onSetShutter = onSetShutter,
            onSetIso = onSetIso,
            onSetEv = onSetEv,
            onSetWb = onSetWb,
            onSetColorTemp = onSetColorTemp,
            onSetWbShiftAb = onSetWbShiftAb,
            onSetWbShiftGm = onSetWbShiftGm,
            onSetPictureStyle = onSetPictureStyle,
            onSetColorSpace = onSetColorSpace,
            onSetImageFormat = onSetImageFormat,
            onSetMovieParam = onSetMovieParam,
            onSetMovieSound = onSetMovieSound,
            onSetAspectRatio = onSetAspectRatio,
            onSetHighIsoNr = onSetHighIsoNr,
            onSetAutoPowerOff = onSetAutoPowerOff,
            onSetDofPreview = onSetDofPreview,
            onSetDrive = onSetDrive,
            onSetMetering = onSetMetering,
            onSetAfMode = onSetAfMode,
            onSetEvfAfMode = onSetEvfAfMode,
            onSetMovieServoAf = onSetMovieServoAf,
            onSetContinuousAf = onSetContinuousAf,
            onDriveLens = onDriveLens,
            onFocusWheelDelta = onFocusWheelDelta,
            onFocusWheelRelease = onFocusWheelRelease,
            onFocusHoldStart = onFocusHoldStart,
            onFocusHoldStop = onFocusHoldStop,
            onSetFocusNearLimit = onSetFocusNearLimit,
            onSetFocusFarLimit = onSetFocusFarLimit,
            onClearFocusLimits = onClearFocusLimits,
            onSetFocusWheelSpeed = onSetFocusWheelSpeed,
            onToggleManualFocusLock = onToggleManualFocusLock,
            onResyncSettings = onResyncSettings,
            onUnlockCameraControls = onUnlockCameraControls,
            onOpenRecordedClips = onOpenRecordedClips,
            onLiveViewTap = onLiveViewTap,
            onCycleZoom = onCycleZoom,
            onPreviewPan = onPreviewPan,
            onToggleHalfPress = onToggleHalfPress,
            onCaptureShutter = onCaptureShutter,
            onToggleVideoRecord = onToggleVideoRecord,
            onSetProxyEnabled = onSetProxyEnabled,
            onSetProxyIncludeUi = onSetProxyIncludeUi,
            onCycleGrid = onCycleGrid,
            onCycleScope = onCycleScope,
            onSetScopeMode = onSetScopeMode,
            onCycleScopeSize = onCycleScopeSize,
            onSetScopeSize = onSetScopeSize,
            onTogglePeaking = onTogglePeaking,
            onToggleZebra = onToggleZebra,
            onSetZebraIre = onSetZebraIre,
            onSelectLut = onSelectLut,
            onSetLutIntensity = onSetLutIntensity,
            onToggleLutSplit = onToggleLutSplit,
            onSetLutSplitPos = onSetLutSplitPos,
            onDeleteCustomLut = onDeleteCustomLut,
            onToggleFalseColor = onToggleFalseColor,
            onToggleBlueOnly = onToggleBlueOnly,
            onToggleSafeZones = onToggleSafeZones,
            onSetAspectMatte = onSetAspectMatte,
            onCycleAspectMatte = onCycleAspectMatte,
            onSetMatteOpacity = onSetMatteOpacity,
            onSetDesqueeze = onSetDesqueeze,
            onCycleDesqueeze = onCycleDesqueeze,
            onSetFlipMode = onSetFlipMode,
            onToggleCleanHud = onToggleCleanHud,
            onToggleSettingsLock = onToggleSettingsLock,
            onToggleVerticalMode = onToggleVerticalMode,
            onCycleVerticalRotation = onCycleVerticalRotation,
            onToggleBrightnessBoost = onToggleBrightnessBoost,
            onQuickToggleVideoSource = onQuickToggleVideoSource,
            renderDisconnectedStage = {
                FixedDisconnectedStage(
                    status = uiState.connectionStatus,
                    deviceCount = uiState.detectedDevices.size,
                    hasCompatibleDevice = uiState.detectedDevices.any { it.isPtpCompatible || it.isCanon },
                    liveViewActive = uiState.liveViewActive,
                    cleanHud = true, // VerticalTopBar already renders chrome above
                    settingsLocked = uiState.settingsLocked,
                    onScanUsb = onScanUsb,
                    onConnectFirst = onConnectFirst,
                    onToggleLiveView = if (uiState.liveViewActive) onRestartLiveView else onToggleLiveView,
                    onOpenLink = onOpenLinkScreen,
                    onToggleCleanHud = onToggleCleanHud,
                    onToggleSettingsLock = onToggleSettingsLock,
                    onToggleVerticalMode = onToggleVerticalMode,
                )
            },
            renderSettingsLockPill = {
                SettingsLockPill(
                    locked = uiState.settingsLocked,
                    onToggle = onToggleSettingsLock,
                )
            },
        )
        return
    }

    val horizontalCaps = remember(uiState.params, uiState.runtimeCapabilities) {
        com.example.usb.EosRpCapabilities.forParamsAndCaps(uiState.params, uiState.runtimeCapabilities)
    }
    val isHorizontalWheelDial = uiState.activeDial in setOf(
        ActiveDial.SHUTTER,
        ActiveDial.APERTURE,
        ActiveDial.ISO,
        ActiveDial.EV,
        ActiveDial.WB,
    )
    val isMultiControlDrawer = uiState.activeDial in setOf(
        ActiveDial.LUT,
        ActiveDial.CINEMA,
        ActiveDial.QUICK,
    )

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // MAIN STAGE: Edge Rotary Wheels + Unobstructed Preview + Slim 48dp Bottom Bar
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black),
            ) {
                // LEFT OUTER END: WB Preset Mode wheel (only when WB dial is active)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !uiState.cleanHudMode && uiState.activeDial == ActiveDial.WB,
                    enter = fadeIn() + slideInHorizontally { -it },
                    exit = fadeOut() + slideOutHorizontally { -it },
                ) {
                    val isKelvinActive = uiState.params.whiteBalanceCode == 0x09
                    RotaryWheelPanel(
                        title = if (isKelvinActive) "WB · K" else "WB MODE",
                        options = mergeOptions(
                            com.example.usb.CanonEosConstants.WHITE_BALANCE_OPTIONS,
                            uiState.params.availableWhiteBalances,
                        ) { com.example.usb.CanonEosConstants.formatWhiteBalance(it) },
                        selectedCode = uiState.params.whiteBalanceCode,
                        lockedReason = horizontalCaps.whiteBalance.lockReason,
                        onSelect = onSetWb,
                        onClose = { onSelectDial(ActiveDial.WB) },
                        accentColor = if (isKelvinActive) OpticalCyan else ExposureAmber,
                        testTag = "horiz_wb_mode_wheel",
                    )
                }

                // LEFT OUTER END: MF Assist Rail (outside preview Box — 0px covering live view!)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !uiState.cleanHudMode && uiState.activeDial == ActiveDial.FOCUS,
                    enter = fadeIn() + slideInHorizontally { -it },
                    exit = fadeOut() + slideOutHorizontally { -it },
                ) {
                    com.example.ui.components.VerticalFocusAssistRail(
                        uiState = uiState,
                        focusPeakingActive = preferences.showFocusPeaking,
                        onToggleManualFocusLock = onToggleManualFocusLock,
                        onSetFocusWheelSpeed = onSetFocusWheelSpeed,
                        onTogglePeaking = onTogglePeaking,
                        onCycleZoom = onCycleZoom,
                        onSetNearLimit = onSetFocusNearLimit,
                        onSetFarLimit = onSetFocusFarLimit,
                        onClearLimits = onClearFocusLimits,
                        onClose = { onSelectDial(ActiveDial.FOCUS) },
                    )
                }

                // Fixed Preview Viewport (never covered by exposure, WB, or MF rails)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color.Black)
                        .then(
                            if (tallyColor != Color.Transparent) {
                                Modifier.border(2.5.dp, tallyColor)
                            } else {
                                Modifier
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                val frame = uiState.displayBitmap ?: uiState.liveViewBitmap
                if (uiState.isConnected && frame != null) {
                    val horizonState by rememberHorizonLevelState(
                        enabled = preferences.showLevelLine && !uiState.cleanHudMode,
                    )
                    var pinchZoom by remember { mutableFloatStateOf(1f) }
                    var pinchPanX by remember { mutableFloatStateOf(0f) }
                    var pinchPanY by remember { mutableFloatStateOf(0f) }
                    LaunchedEffect(uiState.liveViewZoom) {
                        pinchZoom = 1f
                        pinchPanX = 0f
                        pinchPanY = 0f
                    }
                    val baseDigitalZoom = if (!uiState.hardwareZoomActive && uiState.liveViewZoom > 1) {
                        uiState.liveViewZoom.toFloat()
                    } else {
                        1f
                    }
                    val targetDigitalZoom = (baseDigitalZoom * pinchZoom).coerceIn(1f, 10f)
                    // Exact de-squeezed aspect container centered cleanly inside fixed viewport
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val digitalZoomScale by animateFloatAsState(
                            targetValue = targetDigitalZoom,
                            animationSpec = spring(dampingRatio = 0.92f, stiffness = 460f),
                            label = "preview_digital_zoom",
                        )
                        val isDigitallyZoomed = targetDigitalZoom > 1.02f
                        val effectivePanX = (uiState.previewPanX + pinchPanX).coerceIn(-1f, 1f)
                        val effectivePanY = (uiState.previewPanY + pinchPanY).coerceIn(-1f, 1f)
                        val latestZoomScale by rememberUpdatedState(digitalZoomScale)
                        val latestPanX by rememberUpdatedState(effectivePanX)
                        val latestPanY by rememberUpdatedState(effectivePanY)
                        val latestFlip by rememberUpdatedState(preferences.flipMode)
                        val latestTap by rememberUpdatedState(onLiveViewTap)
                        val latestPan by rememberUpdatedState(onPreviewPan)
                        val latestSplitPos by rememberUpdatedState(onSetLutSplitPos)
                        val latestCycleZoom by rememberUpdatedState(onCycleZoom)

                        BoxWithConstraints(
                            modifier = Modifier
                                .aspectRatio(effectiveAspect, matchHeightConstraintsFirst = true)
                                .fillMaxSize()
                                .clipToBounds()
                                .detectTwoFingerPinch { zoomChange, panDx, panDy, vw, vh ->
                                    val nextZ = (pinchZoom * zoomChange).coerceIn(1f, 8f)
                                    pinchZoom = nextZ
                                    if (nextZ <= 1.02f) {
                                        pinchZoom = 1f
                                        pinchPanX = 0f
                                        pinchPanY = 0f
                                    } else {
                                        val maxPx = (vw * (nextZ - 1f)) / 2f
                                        val maxPy = (vh * (nextZ - 1f)) / 2f
                                        if (maxPx > 1f) pinchPanX = (pinchPanX + panDx / maxPx).coerceIn(-1f, 1f)
                                        if (maxPy > 1f) pinchPanY = (pinchPanY + panDy / maxPy).coerceIn(-1f, 1f)
                                    }
                                }
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onDoubleTap = {
                                            if (pinchZoom > 1.05f) {
                                                pinchZoom = 1f
                                                pinchPanX = 0f
                                                pinchPanY = 0f
                                            } else if (uiState.liveViewZoom > 1) {
                                                latestCycleZoom()
                                            } else {
                                                pinchZoom = 2.5f
                                            }
                                        },
                                        onTap = { offset ->
                                            if (size.width > 0 && size.height > 0) {
                                                val rawX = (offset.x / size.width).coerceIn(0f, 1f)
                                                val rawY = (offset.y / size.height).coerceIn(0f, 1f)
                                                val z = latestZoomScale
                                                val sx = if (z > 1.01f) {
                                                    ((rawX - 0.5f - latestPanX * (z - 1f) / 2f) / z + 0.5f).coerceIn(0.05f, 0.95f)
                                                } else rawX
                                                val sy = if (z > 1.01f) {
                                                    ((rawY - 0.5f - latestPanY * (z - 1f) / 2f) / z + 0.5f).coerceIn(0.05f, 0.95f)
                                                } else rawY
                                                latestTap(sx, sy)
                                            }
                                        },
                                    )
                                }
                                .then(
                                    if (splitActive) {
                                        Modifier.pointerInput(Unit) {
                                            detectHorizontalDragGestures { change, _ ->
                                                change.consume()
                                                if (size.width > 0) {
                                                    val raw = (change.position.x / size.width).coerceIn(0.05f, 0.95f)
                                                    val mapped = if (latestFlip.scaleX < 0f) 1f - raw else raw
                                                    latestSplitPos(mapped)
                                                }
                                            }
                                        }
                                    } else if (isDigitallyZoomed) {
                                        // Stable key so dragging never restarts mid-gesture
                                        Modifier.pointerInput(isDigitallyZoomed) {
                                            detectDragGestures { change, dragAmount ->
                                                change.consume()
                                                val z = latestZoomScale
                                                val maxPanX = (size.width * (z - 1f)) / 2f
                                                val maxPanY = (size.height * (z - 1f)) / 2f
                                                if (maxPanX > 1f && maxPanY > 1f) {
                                                    val dx = dragAmount.x / maxPanX
                                                    val dy = dragAmount.y / maxPanY
                                                    if (pinchZoom > 1.02f) {
                                                        pinchPanX = (pinchPanX + dx).coerceIn(-1f, 1f)
                                                        pinchPanY = (pinchPanY + dy).coerceIn(-1f, 1f)
                                                    } else {
                                                        latestPan(dx, dy)
                                                    }
                                                }
                                            }
                                        }
                                    } else Modifier
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val z = digitalZoomScale
                                        val maxPanX = (size.width * (z - 1f)) / 2f
                                        val maxPanY = (size.height * (z - 1f)) / 2f
                                        scaleX = preferences.flipMode.scaleX * z
                                        scaleY = preferences.flipMode.scaleY * z
                                        translationX = if (z > 1.01f) effectivePanX * maxPanX else 0f
                                        translationY = if (z > 1.01f) effectivePanY * maxPanY else 0f
                                    },
                            ) {
                                Image(
                                    bitmap = frame.asImageBitmap(),
                                    contentDescription = "${uiState.displayCameraName} Live View Feed",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                val overlayMask = uiState.overlayMaskBitmap
                                if (overlayMask != null && (preferences.showFocusPeaking || preferences.showZebra) && !preferences.showFalseColor) {
                                    Image(
                                        bitmap = overlayMask.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.FillBounds,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }

                            CinemaFrameGuidesOverlay(
                                aspectMatte = preferences.aspectMatte,
                                matteOpacity = preferences.matteOpacity,
                                showSafeZones = preferences.showSafeZones && !uiState.cleanHudMode,
                                splitCompareActive = splitActive,
                                splitPosition = if (preferences.flipMode.scaleX < 0f) 1f - uiState.lutSplitPosition else uiState.lutSplitPosition,
                                showGuideLabel = !uiState.cleanHudMode,
                                modifier = Modifier.fillMaxSize(),
                            )

                            if (!uiState.cleanHudMode) {
                                // Map AF reticle into zoomed viewfinder coordinates so it stays locked onto the subject
                                val mappedAfX = if (digitalZoomScale > 1.01f) {
                                    0.5f + (uiState.afReticleX - 0.5f) * digitalZoomScale + effectivePanX * (digitalZoomScale - 1f) / 2f
                                } else {
                                    uiState.afReticleX
                                }
                                val mappedAfY = if (digitalZoomScale > 1.01f) {
                                    0.5f + (uiState.afReticleY - 0.5f) * digitalZoomScale + effectivePanY * (digitalZoomScale - 1f) / 2f
                                } else {
                                    uiState.afReticleY
                                }
                                ViewfinderGuidesOverlay(
                                    gridMode = preferences.gridMode,
                                    showLevelLine = preferences.showLevelLine,
                                    afX = mappedAfX,
                                    afY = mappedAfY,
                                    afConfirmed = uiState.afConfirmed,
                                    horizonState = horizonState,
                                    showAfReticle = !uiState.isAfDisabled,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }

                    // Compact pinch-zoom reset pill
                    if (!uiState.cleanHudMode && pinchZoom > 1.05f) {
                        StatusPill(
                            label = String.format("%.1fx · 2× tap", targetDigitalZoom),
                            dotColor = ExposureAmber,
                            onClick = {
                                pinchZoom = 1f
                                pinchPanX = 0f
                                pinchPanY = 0f
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp),
                        )
                    }

                    // Minimal Floating Top Telemetry HUD
                    if (!uiState.cleanHudMode) {
                        FloatingTopHud(
                            uiState = uiState,
                            preferences = preferences,
                            activeLutName = if (lutActive) activeLutName else null,
                            sourceAspect = sourceAspect,
                            onOpenLink = onOpenLinkScreen,
                            onOpenSettings = { onSelectDial(ActiveDial.QUICK) },
                            onOpenClips = onOpenRecordedClips,
                            onCycleZoom = onCycleZoom,
                            onCycleAspectMatte = onCycleAspectMatte,
                            onToggleLiveView = onToggleLiveView,
                            onToggleCleanHud = onToggleCleanHud,
                            onToggleSettingsLock = onToggleSettingsLock,
                            onToggleVerticalMode = onToggleVerticalMode,
                            onToggleBrightnessBoost = onToggleBrightnessBoost,
                            onQuickToggleVideoSource = onQuickToggleVideoSource,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )

                        if (splitActive) {
                            SplitCompareBadge(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 42.dp, end = 8.dp),
                            )
                        }

                        if (preferences.showFalseColor) {
                            FalseColorLegendBar(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp),
                            )
                        }

                        when (preferences.scopeMode) {
                            ScopeMode.HISTOGRAM -> LiveHistogramOverlay(
                                data = uiState.histogram,
                                scopeSize = preferences.scopeSize,
                                onCycleSize = onCycleScopeSize,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .width(preferences.scopeSize.histWidthDp.dp)
                                    .padding(8.dp),
                            )
                            ScopeMode.WAVEFORM, ScopeMode.PARADE, ScopeMode.VECTORSCOPE -> CinemaScopeCard(
                                scopeMode = preferences.scopeMode,
                                scopeSize = preferences.scopeSize,
                                scopeBitmap = uiState.scopeBitmap,
                                onCycleSize = onCycleScopeSize,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .width(
                                        if (preferences.scopeMode == ScopeMode.VECTORSCOPE) {
                                            preferences.scopeSize.vectorDp.dp
                                        } else {
                                            preferences.scopeSize.waveWidthDp.dp
                                        }
                                    )
                                    .padding(8.dp),
                            )
                            ScopeMode.NONE -> Unit
                        }
                    }
                } else {
                    FixedDisconnectedStage(
                        status = uiState.connectionStatus,
                        deviceCount = uiState.detectedDevices.size,
                        hasCompatibleDevice = uiState.detectedDevices.any { it.isPtpCompatible || it.isCanon },
                        liveViewActive = uiState.liveViewActive,
                        cleanHud = uiState.cleanHudMode,
                        settingsLocked = uiState.settingsLocked,
                        onScanUsb = onScanUsb,
                        onConnectFirst = onConnectFirst,
                        onToggleLiveView = if (uiState.liveViewActive) onRestartLiveView else onToggleLiveView,
                        onOpenLink = onOpenLinkScreen,
                        onToggleCleanHud = onToggleCleanHud,
                        onToggleSettingsLock = onToggleSettingsLock,
                        onToggleVerticalMode = onToggleVerticalMode,
                    )
                }

                // Clean HUD Restore Pill (pure monitor tap-to-restore)
                if (uiState.cleanHudMode) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onToggleCleanHud)
                            .testTag("btn_restore_hud"),
                        shape = RoundedCornerShape(50),
                        color = DeepGlassScrim,
                        border = BorderStroke(1.dp, HairlineBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.Visibility, contentDescription = "Show HUD", tint = OpticalWhite, modifier = Modifier.size(14.dp))
                            Text("HUD", style = MaterialTheme.typography.labelSmall, color = OpticalWhite)
                        }
                    }
                }

                // Floating Glass Drawer (only multi-control panels: LUT / Cine / MF / SET)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !uiState.cleanHudMode && isMultiControlDrawer,
                    enter = slideInVertically { it / 2 } + fadeIn(),
                    exit = slideOutVertically { it / 2 } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 248.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = DrawerGlass,
                        border = BorderStroke(1.dp, HairlineBorder),
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 36.dp)
                                    .verticalScroll(rememberScrollState()),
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
                                        onSetScopeSize = onSetScopeSize,
                                        onToggleFalseColor = onToggleFalseColor,
                                        onToggleBlueOnly = onToggleBlueOnly,
                                        onToggleSafeZones = onToggleSafeZones,
                                        onSetAspectMatte = onSetAspectMatte,
                                        onSetMatteOpacity = onSetMatteOpacity,
                                        onSetDesqueeze = onSetDesqueeze,
                                        onSetFlipMode = onSetFlipMode,
                                        onSetZebraIre = onSetZebraIre,
                                    )
                                    else -> FloatingParameterDialTray(
                                        uiState = uiState,
                                        preferences = preferences,
                                        onSelectQuickTab = onSelectQuickTab,
                                        onSelectDialMode = onSelectDialMode,
                                        onCalibrateDialAsManual = onCalibrateDialAsManual,
                                        onToggleDialDirection = onToggleDialDirection,
                                        onSwitchCameraMode = onSwitchCameraMode,
                                        onSetProxyEnabled = onSetProxyEnabled,
                                        onSetProxyIncludeUi = onSetProxyIncludeUi,
                                        onSetProxyBitrateMbps = onSetProxyBitrateMbps,
                                        onSetProxyBakeLut = onSetProxyBakeLut,
                                        onSetGyroLogEnabled = onSetGyroLogEnabled,
                                        onSetAperture = onSetAperture,
                                        onSetShutter = onSetShutter,
                                        onSetIso = onSetIso,
                                        onSetEv = onSetEv,
                                        onSetWb = onSetWb,
                                        onSetColorTemp = onSetColorTemp,
                                        onSetWbShiftAb = onSetWbShiftAb,
                                        onSetWbShiftGm = onSetWbShiftGm,
                                        onSetPictureStyle = onSetPictureStyle,
                                        onSetColorSpace = onSetColorSpace,
                                        onSetImageFormat = onSetImageFormat,
                                        onSetMovieParam = onSetMovieParam,
                                        onSetMovieSound = onSetMovieSound,
                                        onSetAspectRatio = onSetAspectRatio,
                                        onSetHighIsoNr = onSetHighIsoNr,
                                        onSetAutoPowerOff = onSetAutoPowerOff,
                                        onSetDofPreview = onSetDofPreview,
                                        onSetDrive = onSetDrive,
                                        onSetMetering = onSetMetering,
                                        onSetAfMode = onSetAfMode,
                                        onSetEvfAfMode = onSetEvfAfMode,
                                        onDriveLens = onDriveLens,
                                        onFocusWheelDelta = onFocusWheelDelta,
                                        onSetFocusWheelSpeed = onSetFocusWheelSpeed,
                                        onToggleManualFocusLock = onToggleManualFocusLock,
                                        focusPeakingActive = preferences.showFocusPeaking,
                                        onTogglePeaking = onTogglePeaking,
                                        onCycleZoom = onCycleZoom,
                                        onResyncSettings = onResyncSettings,
                                        onUnlockCameraControls = onUnlockCameraControls,
                                        onSetMovieServoAf = onSetMovieServoAf,
                                        onSetContinuousAf = onSetContinuousAf,
                                        onOpenFocusWheel = { onSelectDial(ActiveDial.FOCUS) },
                                        onSetFocusNearLimit = onSetFocusNearLimit,
                                        onSetFocusFarLimit = onSetFocusFarLimit,
                                        onClearFocusLimits = onClearFocusLimits,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onSelectDial(uiState.activeDial) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .testTag("btn_close_drawer"),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close Panel", tint = EtchedSilver, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Mechanical shutter blackout flash
                if (animatedFlash > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(animatedFlash)
                            .background(Color.White)
                    )
                }
                } // End Preview Viewport Box

                // RIGHT OUTER END: Pure vertical Follow-Focus Wheel Rail (0px covering live view!)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !uiState.cleanHudMode && uiState.activeDial == ActiveDial.FOCUS,
                    enter = fadeIn() + slideInHorizontally { it },
                    exit = fadeOut() + slideOutHorizontally { it },
                ) {
                    com.example.ui.components.VerticalFocusWheelRail(
                        uiState = uiState,
                        onFocusWheelDelta = onFocusWheelDelta,
                        onFocusWheelRelease = onFocusWheelRelease,
                        onFocusHoldStart = onFocusHoldStart,
                        onFocusHoldStop = onFocusHoldStop,
                    )
                }

                // RIGHT OUTER END: Tv / Av / ISO / EV wheel, or KELVIN wheel when WB is active
                androidx.compose.animation.AnimatedVisibility(
                    visible = !uiState.cleanHudMode && isHorizontalWheelDial,
                    enter = fadeIn() + slideInHorizontally { it },
                    exit = fadeOut() + slideOutHorizontally { it },
                ) {
                    when (uiState.activeDial) {
                        ActiveDial.SHUTTER -> RotaryWheelPanel(
                            title = "Tv",
                            options = com.example.usb.EosRpCapabilities.filterShuttersForModeAndCaps(
                                mode = horizontalCaps.dialMode,
                                options = mergeOptions(
                                    com.example.usb.CanonEosConstants.SHUTTER_OPTIONS,
                                    uiState.params.availableShutters,
                                ) { com.example.usb.CanonEosConstants.formatShutter(it) },
                                runtimeCaps = uiState.runtimeCapabilities,
                            ),
                            selectedCode = uiState.params.shutterCode,
                            lockedReason = horizontalCaps.shutter.lockReason,
                            onSelect = onSetShutter,
                            onClose = { onSelectDial(ActiveDial.SHUTTER) },
                            testTag = "horiz_shutter_wheel",
                        )
                        ActiveDial.APERTURE -> RotaryWheelPanel(
                            title = "Av",
                            options = mergeOptions(
                                com.example.usb.CanonEosConstants.APERTURE_OPTIONS,
                                uiState.params.availableApertures,
                            ) { com.example.usb.CanonEosConstants.formatAperture(it) },
                            selectedCode = uiState.params.apertureCode,
                            lockedReason = horizontalCaps.aperture.lockReason,
                            onSelect = onSetAperture,
                            onClose = { onSelectDial(ActiveDial.APERTURE) },
                            testTag = "horiz_aperture_wheel",
                        )
                        ActiveDial.ISO -> RotaryWheelPanel(
                            title = "ISO",
                            options = com.example.usb.EosRpCapabilities.filterIsosForCaps(
                                options = mergeOptions(
                                    com.example.usb.CanonEosConstants.ISO_OPTIONS,
                                    uiState.params.availableIsos,
                                ) { com.example.usb.CanonEosConstants.formatIso(it) },
                                runtimeCaps = uiState.runtimeCapabilities,
                            ),
                            selectedCode = uiState.params.isoCode,
                            lockedReason = horizontalCaps.iso.lockReason,
                            onSelect = onSetIso,
                            onClose = { onSelectDial(ActiveDial.ISO) },
                            testTag = "horiz_iso_wheel",
                        )
                        ActiveDial.EV -> RotaryWheelPanel(
                            title = "EV",
                            options = com.example.usb.CanonEosConstants.EXPOSURE_COMP_OPTIONS,
                            selectedCode = uiState.params.evCode and 0xFF,
                            lockedReason = horizontalCaps.exposureComp.lockReason,
                            onSelect = onSetEv,
                            onClose = { onSelectDial(ActiveDial.EV) },
                            testTag = "horiz_ev_wheel",
                        )
                        ActiveDial.WB -> RotaryWheelPanel(
                            title = "KELVIN",
                            options = com.example.usb.CanonEosConstants.COLOR_TEMP_OPTIONS,
                            selectedCode = uiState.params.colorTempKelvin,
                            lockedReason = horizontalCaps.colorTempKelvin.lockReason,
                            onSelect = onSetColorTemp,
                            onClose = { onSelectDial(ActiveDial.WB) },
                            accentColor = OpticalCyan,
                            testTag = "horiz_kelvin_wheel",
                        )
                        else -> Unit
                    }
                }
            } // End Edge Wheels + Preview Row

            // Razor-Thin 48dp Bottom Exposure & Cinema Tool Strip
            if (!uiState.cleanHudMode) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    color = Color(0xFF0E1013),
                    border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.5f)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val modeCaps = remember(uiState.params, uiState.runtimeCapabilities) {
                            com.example.usb.EosRpCapabilities.forParamsAndCaps(uiState.params, uiState.runtimeCapabilities)
                        }
                        val isGlobalLocked = uiState.settingsLocked
                        // Primary exposure readouts (dimmed with lock badge when camera mode or HOLD lock prevents adjustment)
                        MonitorBarReadout("Tv", uiState.params.shutterLabel, uiState.activeDial == ActiveDial.SHUTTER, uiState.isConnected, locked = isGlobalLocked || !modeCaps.shutter.enabled, testTag = "dial_shutter") { onSelectDial(ActiveDial.SHUTTER) }
                        MonitorBarReadout("Av", uiState.params.apertureLabel, uiState.activeDial == ActiveDial.APERTURE, uiState.isConnected, locked = isGlobalLocked || !modeCaps.aperture.enabled, testTag = "dial_aperture") { onSelectDial(ActiveDial.APERTURE) }
                        MonitorBarReadout("ISO", uiState.params.isoLabel, uiState.activeDial == ActiveDial.ISO, uiState.isConnected, locked = isGlobalLocked || !modeCaps.iso.enabled, testTag = "dial_iso") { onSelectDial(ActiveDial.ISO) }
                        MonitorBarReadout("EV", uiState.params.evLabel, uiState.activeDial == ActiveDial.EV, uiState.isConnected, locked = isGlobalLocked || !modeCaps.exposureComp.enabled, testTag = "dial_ev") { onSelectDial(ActiveDial.EV) }
                        MonitorBarReadout("WB", uiState.params.wbLabel.take(4), uiState.activeDial == ActiveDial.WB, uiState.isConnected, locked = isGlobalLocked || !modeCaps.whiteBalance.enabled, testTag = "dial_wb") { onSelectDial(ActiveDial.WB) }

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 5.dp)
                                .width(1.dp)
                                .height(24.dp)
                                .background(HairlineBorder)
                        )

                        // Minimal cinema tool pills (only this strip scrolls if narrow)
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MonitorBarToolPill(
                                label = if (lutActive && activeLutName != null) activeLutName.take(8) else "LUT",
                                active = lutActive || uiState.activeDial == ActiveDial.LUT,
                                activeColor = TallyCrimson,
                                testTag = "chip_lut",
                                icon = Icons.Rounded.ColorLens,
                                onClick = { onSelectDial(ActiveDial.LUT) },
                            )
                            MonitorBarToolPill(
                                label = "Cine",
                                active = uiState.activeDial == ActiveDial.CINEMA || preferences.aspectMatte != AspectMatte.NONE || preferences.showSafeZones,
                                activeColor = OpticalCyan,
                                testTag = "chip_cinema_tools",
                                icon = Icons.Rounded.MovieFilter,
                                onClick = { onSelectDial(ActiveDial.CINEMA) },
                            )
                            MonitorBarToolPill(
                                label = if (preferences.aspectMatte == AspectMatte.NONE) "Ratio" else preferences.aspectMatte.label,
                                active = preferences.aspectMatte != AspectMatte.NONE,
                                activeColor = OpticalCyan,
                                testTag = "chip_aspect_guide",
                                icon = Icons.Rounded.CropFree,
                                onClick = onCycleAspectMatte,
                            )
                            MonitorBarToolPill(
                                label = if (preferences.anamorphicDesqueeze == AnamorphicDesqueeze.OFF) "Ana" else preferences.anamorphicDesqueeze.label,
                                active = preferences.anamorphicDesqueeze != AnamorphicDesqueeze.OFF,
                                activeColor = ExposureAmber,
                                testTag = "chip_desqueeze",
                                icon = Icons.Rounded.AspectRatio,
                                onClick = onCycleDesqueeze,
                            )
                            MonitorBarToolPill(
                                label = preferences.scopeMode.label,
                                active = preferences.scopeMode != ScopeMode.NONE,
                                activeColor = FocusGreen,
                                testTag = "chip_scope_cycle",
                                icon = Icons.Rounded.AutoGraph,
                                onClick = onCycleScope,
                            )
                            MonitorBarToolPill(
                                label = "FC",
                                active = preferences.showFalseColor,
                                activeColor = TallyCrimson,
                                testTag = "chip_false_color",
                                icon = Icons.Rounded.Thermostat,
                                onClick = onToggleFalseColor,
                            )
                            MonitorBarToolPill(
                                label = "Peak",
                                active = preferences.showFocusPeaking,
                                activeColor = TallyCrimson,
                                testTag = "chip_peaking",
                                icon = Icons.Rounded.FilterTiltShift,
                                onClick = onTogglePeaking,
                            )
                            MonitorBarToolPill(
                                label = "Z${preferences.zebraIreThreshold}",
                                active = preferences.showZebra,
                                activeColor = ExposureAmber,
                                testTag = "chip_zebra",
                                icon = Icons.Rounded.WbSunny,
                                onClick = onToggleZebra,
                            )
                            MonitorBarToolPill(
                                label = preferences.gridMode.label,
                                active = preferences.gridMode != GridOverlayMode.NONE,
                                activeColor = ExposureAmber,
                                testTag = "chip_grid",
                                icon = Icons.Rounded.GridOn,
                                onClick = onCycleGrid,
                            )
                            MonitorBarToolPill(
                                label = "MF",
                                active = uiState.activeDial == ActiveDial.FOCUS || uiState.isAfDisabled,
                                activeColor = ExposureAmber,
                                testTag = "btn_focus_drive",
                                icon = if (uiState.settingsLocked || uiState.manualFocusLock) Icons.Rounded.Lock else Icons.Rounded.CenterFocusStrong,
                                onClick = { onSelectDial(ActiveDial.FOCUS) },
                            )
                            MonitorBarToolPill(
                                label = "${uiState.liveViewZoom}x",
                                active = uiState.liveViewZoom > 1,
                                activeColor = ExposureAmber,
                                testTag = "chip_zoom",
                                icon = Icons.Rounded.ZoomIn,
                                onClick = onCycleZoom,
                            )
                            MonitorBarToolPill(
                                label = if (uiState.settingsLocked) "LOCK" else "SET",
                                active = uiState.settingsLocked || uiState.activeDial == ActiveDial.QUICK,
                                activeColor = ExposureAmber,
                                testTag = "btn_quick_menu",
                                icon = if (uiState.settingsLocked) Icons.Rounded.Lock else Icons.Rounded.Tune,
                                onClick = { onSelectDial(ActiveDial.QUICK) },
                            )
                        }
                    }
                }
            }
        }

        // FAR-RIGHT SLIM 62dp CAMERA TRIGGER RAIL (Fixed tactile vertical deck)
        if (!uiState.cleanHudMode) {
            Surface(
                modifier = Modifier
                    .width(62.dp)
                    .fillMaxHeight(),
                color = Color(0xFF0E1013),
                border = BorderStroke(1.dp, HairlineBorder.copy(alpha = 0.5f)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    val afOff = uiState.isAfDisabled
                    Box(modifier = Modifier.alpha(if (afOff) 0.45f else 1f)) {
                        RightRailActionButton(
                            label = when {
                                afOff -> "OFF"
                                uiState.isHalfPressed -> "LOCK"
                                else -> "AF"
                            },
                            active = afOff || uiState.isHalfPressed,
                            activeColor = if (afOff) ExposureAmber else FocusGreen,
                            testTag = "btn_half_press_af",
                            onClick = onToggleHalfPress,
                        ) {
                            Text(
                                text = if (afOff) "MF" else "AF",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = when {
                                    afOff -> ExposureAmber
                                    uiState.isHalfPressed -> FocusGreen
                                    else -> OpticalWhite
                                },
                            )
                        }
                    }

                    val railCaps = remember(uiState.params, uiState.runtimeCapabilities) {
                        com.example.usb.EosRpCapabilities.forParamsAndCaps(uiState.params, uiState.runtimeCapabilities)
                    }
                    // Tactile Primary Shutter Button (disabled in Movie mode — cameras cannot capture stills there)
                    Column(
                        modifier = Modifier.alpha(if (railCaps.canCaptureStill) 1f else 0.35f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .testTag("btn_shutter")
                                .size(52.dp)
                                .clip(CircleShape)
                                .border(2.dp, if (uiState.isConnected && railCaps.canCaptureStill) OpticalWhite else HairlineBorder, CircleShape)
                                .clickable(onClick = onCaptureShutter)
                                .padding(4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(if (uiState.isConnected && railCaps.canCaptureStill) TallyCrimson else ControlHousing, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (uiState.isCapturing) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = OpticalWhite, strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Camera,
                                        contentDescription = if (railCaps.canCaptureStill) "Capture Shutter" else "Still shutter disabled in Movie mode",
                                        tint = if (uiState.isConnected && railCaps.canCaptureStill) OpticalWhite else EtchedSilver,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (railCaps.canCaptureStill) "SHOT" else "N/A",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = EtchedSilver,
                        )
                    }

                    val anyRec = uiState.isRecordingVideo || uiState.isRecordingProxy || uiState.isRecordingHdmi
                    val hdmiReady = preferences.videoSourceMode == com.example.cinema.VideoSourceMode.HDMI_CAPTURE && uiState.hdmiPreviewActive
                    val recCanRun = anyRec || hdmiReady || railCaps.canRecordCameraMovie || preferences.proxyEnabled
                    val recLabel = when {
                        anyRec -> "STOP"
                        hdmiReady && preferences.syncCameraSdRec && railCaps.canRecordCameraMovie -> "HDMI+SD"
                        hdmiReady -> "HDMI"
                        railCaps.canRecordCameraMovie && preferences.proxyEnabled && preferences.proxyIncludeUi -> "REC+UI"
                        railCaps.canRecordCameraMovie && preferences.proxyEnabled -> "REC+P"
                        railCaps.canRecordCameraMovie -> "REC"
                        preferences.proxyEnabled && preferences.proxyIncludeUi -> "UI REC"
                        preferences.proxyEnabled -> "PRX"
                        else -> "MOVIE"
                    }
                    Box(modifier = Modifier.alpha(if (recCanRun) 1f else 0.35f)) {
                        RightRailActionButton(
                            label = recLabel,
                            active = anyRec,
                            activeColor = if (uiState.isRecordingVideo || uiState.isRecordingHdmi) TallyCrimson else ExposureAmber,
                            testTag = "btn_movie_record",
                            onClick = onToggleVideoRecord,
                        ) {
                            Icon(
                                imageVector = if (anyRec) Icons.Rounded.Stop else Icons.Rounded.Videocam,
                                contentDescription = if (anyRec) "Stop Recording" else "Start Recording",
                                tint = when {
                                    uiState.isRecordingVideo || uiState.isRecordingHdmi -> TallyCrimson
                                    uiState.isRecordingProxy -> ExposureAmber
                                    hdmiReady -> TallyCrimson
                                    !railCaps.canRecordCameraMovie && preferences.proxyEnabled -> ExposureAmber
                                    !recCanRun -> EtchedSilver
                                    preferences.proxyEnabled -> ExposureAmber
                                    else -> OpticalWhite
                                },
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }

                    // Compact Proxy enable toggle switch (starts/stops with REC)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .testTag("switch_proxy_enable")
                                .minimumInteractiveComponentSize()
                                .height(26.dp)
                                .width(46.dp)
                                .clip(RoundedCornerShape(50))
                                .clickable { onSetProxyEnabled(!preferences.proxyEnabled) },
                            shape = RoundedCornerShape(50),
                            color = if (preferences.proxyEnabled) ExposureAmber.copy(alpha = 0.25f) else ControlHousing,
                            border = BorderStroke(
                                1.2.dp,
                                if (preferences.proxyEnabled) ExposureAmber else HairlineBorder,
                            ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 3.dp),
                                contentAlignment = if (preferences.proxyEnabled) Alignment.CenterEnd else Alignment.CenterStart,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .background(
                                            color = if (preferences.proxyEnabled) ExposureAmber else EtchedSilver.copy(alpha = 0.65f),
                                            shape = CircleShape,
                                        ),
                                )
                            }
                        }
                        Text(
                            text = if (preferences.proxyEnabled) "PRX ON" else "PRX",
                            fontSize = 8.5.sp,
                            fontWeight = if (preferences.proxyEnabled) FontWeight.Bold else FontWeight.Medium,
                            color = if (preferences.proxyEnabled) ExposureAmber else EtchedSilver,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingTopHud(
    uiState: CameraUiState,
    preferences: MonitorPreferences,
    activeLutName: String?,
    sourceAspect: Float,
    onOpenLink: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenClips: () -> Unit,
    onCycleZoom: () -> Unit,
    onCycleAspectMatte: () -> Unit,
    onToggleLiveView: () -> Unit,
    onToggleCleanHud: () -> Unit,
    onToggleSettingsLock: () -> Unit,
    onToggleVerticalMode: () -> Unit,
    onToggleBrightnessBoost: () -> Unit,
    onQuickToggleVideoSource: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (statusLabel, dotColor) = when (val s = uiState.connectionStatus) {
        is ConnectionStatus.Connected -> s.profile.shortBadge.ifBlank { s.model } to FocusGreen
        is ConnectionStatus.Connecting -> "LINKING" to ExposureAmber
        is ConnectionStatus.PermissionPending -> "ALLOW USB" to ExposureAmber
        is ConnectionStatus.Error -> "ERROR" to TallyCrimson
        ConnectionStatus.Disconnected -> "NO LINK" to TallyCrimson
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusPill(
                label = statusLabel,
                dotColor = dotColor,
                modifier = Modifier.testTag("pill_usb_status"),
                onClick = onOpenLink,
            )
            StatusPill(
                label = if (uiState.params.isVideoMode) "VID ${uiState.params.shootingModeLabel}" else "PHO ${uiState.params.shootingModeLabel}",
                dotColor = if (uiState.params.isVideoMode) TallyCrimson else OpticalCyan,
                onClick = onOpenSettings,
            )
            StatusPill(
                label = if (uiState.params.isVideoMode) {
                    uiState.params.movieParamLabel
                } else {
                    "PS ${uiState.params.pictureStyleShortLabel}"
                },
                dotColor = OpticalCyan,
                onClick = onOpenSettings,
            )
            if (uiState.isRecordingVideo) {
                StatusPill(
                    label = "REC ${CinemaScopes.formatTimecode(uiState.recordingElapsedSec)}",
                    dotColor = TallyCrimson,
                )
            }
            if (uiState.isRecordingHdmi) {
                StatusPill(
                    label = "HDMI REC ${CinemaScopes.formatTimecode(uiState.hdmiElapsedSec)}",
                    dotColor = TallyCrimson,
                )
            } else if (uiState.isStartingHdmiRec) {
                StatusPill(
                    label = "HDMI...",
                    dotColor = ExposureAmber,
                )
            } else {
                val hasExt = uiState.availableExternalCameras.any { it.isExternal }
                val isHdmi = preferences.videoSourceMode == com.example.cinema.VideoSourceMode.HDMI_CAPTURE
                StatusPill(
                    label = when {
                        isHdmi && uiState.hdmiPreviewActive -> "HDMI ${uiState.hdmiFps.toInt()}p"
                        isHdmi && hasExt -> "HDMI TAP"
                        isHdmi -> "NO HDMI"
                        hasExt -> "HDMI RDY"
                        else -> "SRC USB"
                    },
                    dotColor = when {
                        isHdmi && uiState.hdmiPreviewActive -> FocusGreen
                        hasExt -> ExposureAmber
                        isHdmi -> TallyCrimson
                        else -> OpticalCyan
                    },
                    modifier = Modifier.testTag("pill_quick_source"),
                    onClick = onQuickToggleVideoSource,
                )
            }
            if (preferences.videoSourceMode == com.example.cinema.VideoSourceMode.HDMI_CAPTURE && uiState.storageStatus.freeBytes > 0L) {
                val st = uiState.storageStatus
                StatusPill(
                    label = "${String.format("%.1fG", st.freeGb)} • ${st.estimatedMinutesLeft}m",
                    dotColor = when (st.health) {
                        com.example.cinema.StorageHealth.OK -> FocusGreen
                        com.example.cinema.StorageHealth.WARN -> ExposureAmber
                        com.example.cinema.StorageHealth.CRITICAL -> TallyCrimson
                    },
                    onClick = onOpenLink,
                )
            }
            if (preferences.usbControlOnlyMode && uiState.isConnected) {
                StatusPill(
                    label = "CTRL ONLY",
                    dotColor = OpticalCyan,
                    onClick = onOpenLink,
                )
            }
            if (uiState.isRecordingProxy) {
                val fpsInt = if (uiState.proxyActualFps > 0f) uiState.proxyActualFps.toInt() else 24
                val prefix = if (uiState.isRecordingUiProxy) "UI REC" else "PRX"
                StatusPill(
                    label = "$prefix ${CinemaScopes.formatTimecode(uiState.proxyElapsedSec)} • ${fpsInt}fps",
                    dotColor = if (uiState.isRecordingUiProxy) OpticalCyan else ExposureAmber,
                )
            } else if (preferences.proxyEnabled) {
                StatusPill(
                    label = if (preferences.proxyIncludeUi) "UI PRX 24p" else "PRX 24p",
                    dotColor = if (preferences.proxyIncludeUi) OpticalCyan else ExposureAmber,
                )
            }
            if (uiState.isLoggingGyro) {
                val hzInt = uiState.gyroCurrentHz.toInt()
                StatusPill(
                    label = if (hzInt > 0) "GYRO ${hzInt}Hz" else "GYRO ON",
                    dotColor = OpticalCyan,
                )
            }
            if (!uiState.isRecordingProxy && uiState.lastProxyRecording != null) {
                StatusPill(
                    label = "PLAY",
                    dotColor = FocusGreen,
                    modifier = Modifier.testTag("pill_play_last_clip"),
                    onClick = onOpenClips,
                )
            }
            if (preferences.showFalseColor) {
                StatusPill(label = "FC", dotColor = TallyCrimson)
            } else if (preferences.showBlueOnly) {
                StatusPill(label = "BLUE", dotColor = OpticalCyan)
            } else if (activeLutName != null) {
                StatusPill(label = activeLutName, dotColor = TallyCrimson)
            }
            if (preferences.aspectMatte != AspectMatte.NONE) {
                StatusPill(
                    label = preferences.aspectMatte.label,
                    dotColor = OpticalCyan,
                    modifier = Modifier.testTag("pill_aspect_guide"),
                    onClick = onCycleAspectMatte,
                )
            }
            if (preferences.anamorphicDesqueeze != AnamorphicDesqueeze.OFF) {
                StatusPill(
                    label = "${preferences.anamorphicDesqueeze.label} ${preferences.anamorphicDesqueeze.aspectLabel(sourceAspect)}",
                    dotColor = ExposureAmber,
                )
            }
            if (uiState.liveViewZoom > 1) {
                StatusPill(
                    label = if (uiState.hardwareZoomActive) "${uiState.liveViewZoom}x HD" else "${uiState.liveViewZoom}x MAG",
                    dotColor = ExposureAmber,
                    onClick = onCycleZoom,
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (uiState.liveViewActive && uiState.isConnected) {
                StatusPill(
                    label = "${uiState.liveViewFps.toInt()}fps",
                    dotColor = FocusGreen,
                    onClick = onToggleLiveView,
                )
            } else if (uiState.isConnected) {
                StatusPill(label = "LV OFF", dotColor = EtchedSilver, onClick = onToggleLiveView)
            }
            if (uiState.params.availableShots != null) {
                StatusPill(label = "${uiState.params.availableShots}", dotColor = EtchedSilver)
            }
            if (uiState.params.batteryPercent != null) {
                BatteryStatusPill(percent = uiState.params.batteryPercent)
            }
            VerticalModeTogglePill(
                isVertical = false,
                onToggle = onToggleVerticalMode,
            )
            BrightnessBoostPill(
                active = preferences.highBrightnessBoost,
                onToggle = onToggleBrightnessBoost,
            )
            SettingsLockPill(
                locked = uiState.settingsLocked,
                onToggle = onToggleSettingsLock,
            )
            Surface(
                modifier = Modifier
                    .testTag("chip_clean_hud")
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onToggleCleanHud),
                shape = RoundedCornerShape(50),
                color = DeepGlassScrim,
                border = BorderStroke(1.dp, HairlineBorder),
            ) {
                Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.VisibilityOff, contentDescription = "Clean Monitor Mode", tint = OpticalWhite, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
internal fun SettingsLockPill(
    locked: Boolean,
    onToggle: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = Modifier
            .testTag("btn_settings_lock")
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle()
            },
        shape = RoundedCornerShape(50),
        color = if (locked) ExposureAmber.copy(alpha = 0.24f) else DeepGlassScrim,
        border = BorderStroke(1.dp, if (locked) ExposureAmber else HairlineBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = if (locked) "Unlock camera settings" else "Lock camera settings",
                tint = if (locked) ExposureAmber else EtchedSilver,
                modifier = Modifier.size(13.dp),
            )
            if (locked) {
                Text(
                    text = "LOCK",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = ExposureAmber,
                )
            }
        }
    }
}

@Composable
internal fun FixedDisconnectedStage(
    status: ConnectionStatus,
    deviceCount: Int,
    hasCompatibleDevice: Boolean,
    liveViewActive: Boolean,
    cleanHud: Boolean,
    settingsLocked: Boolean,
    onScanUsb: () -> Unit,
    onConnectFirst: () -> Unit,
    onToggleLiveView: () -> Unit,
    onOpenLink: () -> Unit,
    onToggleCleanHud: () -> Unit,
    onToggleSettingsLock: () -> Unit,
    onToggleVerticalMode: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = painterResource(id = R.drawable.img_usb_connect_hero_1797875129862),
            contentDescription = "Canon EOS USB Tether Illustration",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.5f),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x55000000), Color(0x880B0C0E), Color(0xCC0B0C0E))
                    )
                )
        )

        if (!cleanHud) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    label = "NO CAMERA • USB-C PTP",
                    dotColor = if (hasCompatibleDevice) FocusGreen else TallyCrimson,
                    onClick = onOpenLink,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (deviceCount > 0) {
                        StatusPill(label = "$deviceCount USB", dotColor = FocusGreen)
                    }
                    VerticalModeTogglePill(
                        isVertical = false,
                        onToggle = onToggleVerticalMode,
                    )
                    SettingsLockPill(
                        locked = settingsLocked,
                        onToggle = onToggleSettingsLock,
                    )
                    Surface(
                        modifier = Modifier
                            .testTag("chip_clean_hud")
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onToggleCleanHud),
                        shape = RoundedCornerShape(50),
                        color = DeepGlassScrim,
                        border = BorderStroke(1.dp, HairlineBorder),
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.VisibilityOff, contentDescription = "Clean Monitor Mode", tint = OpticalWhite, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (status) {
                is ConnectionStatus.Connecting -> {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), color = ExposureAmber, strokeWidth = 2.5.dp)
                    Text("Connecting ${status.deviceName}...", style = MaterialTheme.typography.titleSmall, color = OpticalWhite)
                }
                is ConnectionStatus.PermissionPending -> {
                    Text("Approve Android USB Dialog", style = MaterialTheme.typography.titleMedium, color = ExposureAmber)
                    Text("Tap OK for ${status.deviceName}", style = MaterialTheme.typography.bodySmall, color = EtchedSilver)
                }
                is ConnectionStatus.Connected -> {
                    Text(if (liveViewActive) "Awaiting EVF stream..." else "Live View Paused", style = MaterialTheme.typography.titleMedium, color = OpticalWhite)
                    Button(
                        onClick = onToggleLiveView,
                        colors = ButtonDefaults.buttonColors(containerColor = TallyCrimson),
                        modifier = Modifier.testTag("btn_resume_lv"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (liveViewActive) "Restart LV" else "Start LV")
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
                    Text("Canon EOS • Ready for USB", style = MaterialTheme.typography.titleMedium, color = OpticalWhite)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onConnectFirst,
                            enabled = hasCompatibleDevice,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = TallyCrimson,
                                disabledContainerColor = ControlHousing,
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("btn_connect_camera"),
                        ) {
                            Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Connect")
                        }
                        OutlinedButton(
                            onClick = onScanUsb,
                            border = BorderStroke(1.dp, HairlineBorder),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("btn_scan_usb"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = OpticalWhite)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Scan", color = OpticalWhite)
                        }
                    }
                }
            }
        }
    }
}
