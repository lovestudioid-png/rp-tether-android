package com.example.ui.components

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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.FilterTiltShift
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.StayCurrentLandscape
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import com.example.cinema.AnamorphicDesqueeze
import com.example.cinema.AspectMatte
import com.example.cinema.CinemaScopes
import com.example.cinema.ImageFlipMode
import com.example.cinema.ScopeMode
import com.example.cinema.ScopeSize
import com.example.cinema.rememberHorizonLevelState
import com.example.data.GridOverlayMode
import com.example.data.MonitorPreferences
import com.example.model.ActiveDial
import com.example.model.CameraUiState
import com.example.model.ConnectionStatus
import com.example.model.QuickSettingsTab
import com.example.ui.theme.ControlHousing
import com.example.ui.theme.DeckSurface
import com.example.ui.theme.DeepGlassScrim
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.ExposureAmber
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MatteObsidian
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson
import com.example.ui.theme.WheelGlass
import com.example.usb.CanonEosConstants
import com.example.usb.EosRpCapabilities
import com.example.usb.EosRpDialMode
import com.example.usb.EosRpModeCapabilities
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Compact pill button to flip between Horizontal and Vertical (9:16) filming modes.
 */
@Composable
internal fun VerticalModeTogglePill(
    isVertical: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier
            .testTag("chip_vertical_mode")
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle()
            },
        shape = RoundedCornerShape(50),
        color = if (isVertical) OpticalCyan.copy(alpha = 0.22f) else DeepGlassScrim,
        border = BorderStroke(1.dp, if (isVertical) OpticalCyan else HairlineBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = if (isVertical) Icons.Rounded.StayCurrentLandscape else Icons.Rounded.StayCurrentPortrait,
                contentDescription = if (isVertical) "Switch to Horizontal filming" else "Switch to Vertical filming",
                tint = if (isVertical) OpticalCyan else EtchedSilver,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = if (isVertical) "HORIZ" else "VERT",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isVertical) OpticalCyan else OpticalWhite,
            )
        }
    }
}

/**
 * Compact outdoor max-brightness boost icon pill shared by horizontal and vertical top bars.
 */
@Composable
internal fun BrightnessBoostPill(
    active: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier
            .testTag("chip_brightness_boost")
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle()
            },
        shape = RoundedCornerShape(50),
        color = if (active) ExposureAmber.copy(alpha = 0.22f) else DeepGlassScrim,
        border = BorderStroke(1.dp, if (active) ExposureAmber else HairlineBorder),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (active) Icons.Rounded.BrightnessHigh else Icons.Rounded.BrightnessLow,
                contentDescription = if (active) "Disable outdoor max brightness" else "Enable outdoor max brightness",
                tint = if (active) ExposureAmber else EtchedSilver,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

/**
 * Two-finger-only pinch zoom & pan gesture modifier. Ignores single-finger events
 * so tap-to-AF, double-tap zoom reset, and LUT split-compare drags work without conflict.
 */
internal fun Modifier.detectTwoFingerPinch(
    onPinchChange: (zoomChange: Float, panX: Float, panY: Float, width: Int, height: Int) -> Unit,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        do {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            if (pressedCount >= 2) {
                val zoomChange = event.calculateZoom()
                val pan = event.calculatePan()
                if (zoomChange != 1f || pan.x != 0f || pan.y != 0f) {
                    onPinchChange(zoomChange, pan.x, pan.y, size.width, size.height)
                    event.changes.forEach { if (it.position != it.previousPosition) it.consume() }
                }
            }
        } while (event.changes.any { it.pressed })
    }
}

/**
 * Dedicated portrait/vertical filming layout with full feature parity to horizontal mode:
 * - Unobstructed vertical preview stage with optional 0°/90°/270° L-bracket rotation
 * - Right-edge vertical exposure dial rail (Tv, Av, ISO, EV, WB) that never covers the frame
 * - Slide-out vertical rotary scroll wheel for tactile one-thumb adjustments
 * - Dual bottom deck: scrollable cinema tools strip + ergonomic AF / SHOT / REC / PRX trigger bar
 */
@Composable
internal fun VerticalMonitorLayout(
    uiState: CameraUiState,
    preferences: MonitorPreferences,
    activeLutName: String?,
    lutActive: Boolean,
    splitActive: Boolean,
    sourceAspect: Float,
    effectiveAspect: Float,
    animatedFlash: Float,
    onOpenCubePicker: () -> Unit,
    onScanUsb: () -> Unit,
    onConnectFirst: () -> Unit,
    onOpenLinkScreen: () -> Unit,
    onToggleLiveView: () -> Unit,
    onRestartLiveView: () -> Unit,
    onSelectDial: (ActiveDial) -> Unit,
    onSelectQuickTab: (QuickSettingsTab) -> Unit,
    onSelectDialMode: (EosRpDialMode) -> Unit,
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
    renderDisconnectedStage: @Composable () -> Unit,
    renderSettingsLockPill: @Composable () -> Unit,
) {
    val modeCaps = remember(uiState.params, uiState.runtimeCapabilities) {
        EosRpCapabilities.forParamsAndCaps(uiState.params, uiState.runtimeCapabilities)
    }
    val isGlobalLocked = uiState.settingsLocked
    val isExposureWheelDial = uiState.activeDial in setOf(
        ActiveDial.SHUTTER,
        ActiveDial.APERTURE,
        ActiveDial.ISO,
        ActiveDial.EV,
        ActiveDial.WB,
    )
    val isBottomToolDrawerOpen = uiState.activeDial in setOf(
        ActiveDial.LUT,
        ActiveDial.CINEMA,
        ActiveDial.QUICK,
    )

    val tallyColor = when {
        uiState.isRecordingVideo || uiState.isRecordingHdmi -> TallyCrimson
        uiState.isRecordingProxy -> ExposureAmber
        else -> Color.Transparent
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // 1. Compact Portrait Top Telemetry & Mode Bar
        if (!uiState.cleanHudMode) {
            VerticalTopBar(
                uiState = uiState,
                preferences = preferences,
                activeLutName = if (lutActive) activeLutName else null,
                sourceAspect = sourceAspect,
                onOpenLink = onOpenLinkScreen,
                onOpenSettings = { onSelectDial(ActiveDial.QUICK) },
                onOpenClips = onOpenRecordedClips,
                onCycleAspectMatte = onCycleAspectMatte,
                onCycleVerticalRotation = onCycleVerticalRotation,
                onToggleVerticalMode = onToggleVerticalMode,
                onToggleBrightnessBoost = onToggleBrightnessBoost,
                onQuickToggleVideoSource = onQuickToggleVideoSource,
                onToggleCleanHud = onToggleCleanHud,
                renderSettingsLockPill = renderSettingsLockPill,
            )
        }

        // 2. Main Middle Stage: Unobstructed Preview + Right-Edge Vertical Wheel & Exposure Rail
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            // Unobstructed Preview Viewport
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
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                val frame = uiState.displayBitmap ?: uiState.liveViewBitmap
                val rotDeg = preferences.verticalPreviewRotation
                val rotatedDisplayAspect = if (rotDeg == 90 || rotDeg == 270) {
                    (1f / effectiveAspect).coerceIn(0.42f, 1.0f)
                } else {
                    effectiveAspect
                }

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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val digitalZoomScale by animateFloatAsState(
                            targetValue = targetDigitalZoom,
                            animationSpec = spring(dampingRatio = 0.92f, stiffness = 460f),
                            label = "vert_digital_zoom",
                        )
                        val isDigitallyZoomed = targetDigitalZoom > 1.02f
                        val effectivePanX = (uiState.previewPanX + pinchPanX).coerceIn(-1f, 1f)
                        val effectivePanY = (uiState.previewPanY + pinchPanY).coerceIn(-1f, 1f)
                        val latestZoomScale by rememberUpdatedState(digitalZoomScale)
                        val latestPanX by rememberUpdatedState(effectivePanX)
                        val latestPanY by rememberUpdatedState(effectivePanY)
                        val latestFlip by rememberUpdatedState(preferences.flipMode)
                        val latestRot by rememberUpdatedState(rotDeg)
                        val latestTap by rememberUpdatedState(onLiveViewTap)
                        val latestPan by rememberUpdatedState(onPreviewPan)
                        val latestSplitPos by rememberUpdatedState(onSetLutSplitPos)
                        val latestCycleZoom by rememberUpdatedState(onCycleZoom)

                        BoxWithConstraints(
                            modifier = Modifier
                                .aspectRatio(rotatedDisplayAspect, matchHeightConstraintsFirst = false)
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
                                                val zx = if (z > 1.01f) {
                                                    ((rawX - 0.5f - latestPanX * (z - 1f) / 2f) / z + 0.5f).coerceIn(0.02f, 0.98f)
                                                } else rawX
                                                val zy = if (z > 1.01f) {
                                                    ((rawY - 0.5f - latestPanY * (z - 1f) / 2f) / z + 0.5f).coerceIn(0.02f, 0.98f)
                                                } else rawY
                                                // Inverse-map screen tap into Canon sensor coordinates when rotated 90/270 deg
                                                val (sx, sy) = when (latestRot) {
                                                    90 -> zy to (1f - zx)
                                                    270 -> (1f - zy) to zx
                                                    else -> zx to zy
                                                }
                                                latestTap(sx.coerceIn(0.05f, 0.95f), sy.coerceIn(0.05f, 0.95f))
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
                                    } else Modifier,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            val isQuarterTurn = rotDeg == 90 || rotDeg == 270
                            Box(
                                modifier = Modifier
                                    .then(
                                        if (isQuarterTurn) {
                                            Modifier.requiredSize(maxHeight, maxWidth)
                                        } else {
                                            Modifier.fillMaxSize()
                                        },
                                    )
                                    .graphicsLayer {
                                        val z = digitalZoomScale
                                        val maxPanX = (maxWidth.toPx() * (z - 1f)) / 2f
                                        val maxPanY = (maxHeight.toPx() * (z - 1f)) / 2f
                                        rotationZ = rotDeg.toFloat()
                                        scaleX = preferences.flipMode.scaleX * z
                                        scaleY = preferences.flipMode.scaleY * z
                                        translationX = if (z > 1.01f) {
                                            when (rotDeg) {
                                                90 -> effectivePanY * maxPanY
                                                270 -> -effectivePanY * maxPanY
                                                else -> effectivePanX * maxPanX
                                            }
                                        } else 0f
                                        translationY = if (z > 1.01f) {
                                            when (rotDeg) {
                                                90 -> -effectivePanX * maxPanX
                                                270 -> effectivePanX * maxPanX
                                                else -> effectivePanY * maxPanY
                                            }
                                        } else 0f
                                    },
                            ) {
                                Image(
                                    bitmap = frame.asImageBitmap(),
                                    contentDescription = "${uiState.displayCameraName} Vertical Live View Feed",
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
                                // Map AF reticle from sensor coords into upright screen coords
                                val (scrAfX, scrAfY) = when (rotDeg) {
                                    90 -> (1f - uiState.afReticleY) to uiState.afReticleX
                                    270 -> uiState.afReticleY to (1f - uiState.afReticleX)
                                    else -> uiState.afReticleX to uiState.afReticleY
                                }
                                val mappedAfX = if (digitalZoomScale > 1.01f) {
                                    0.5f + (scrAfX - 0.5f) * digitalZoomScale + effectivePanX * (digitalZoomScale - 1f) / 2f
                                } else scrAfX
                                val mappedAfY = if (digitalZoomScale > 1.01f) {
                                    0.5f + (scrAfY - 0.5f) * digitalZoomScale + effectivePanY * (digitalZoomScale - 1f) / 2f
                                } else scrAfY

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

                    // Compact pinch-zoom pill when zoomed via gesture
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
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp),
                        )
                    }

                    // Compact telemetry scopes inside preview corner (leaves subject center clear)
                    if (!uiState.cleanHudMode) {
                        if (splitActive) {
                            SplitCompareBadge(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 8.dp),
                            )
                        }
                        if (preferences.showFalseColor) {
                            FalseColorLegendBar(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 8.dp, start = 8.dp, end = 8.dp),
                            )
                        }
                        when (preferences.scopeMode) {
                            ScopeMode.HISTOGRAM -> LiveHistogramOverlay(
                                data = uiState.histogram,
                                scopeSize = ScopeSize.SMALL,
                                onCycleSize = onCycleScopeSize,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .width(ScopeSize.SMALL.histWidthDp.dp)
                                    .padding(8.dp),
                            )
                            ScopeMode.WAVEFORM, ScopeMode.PARADE, ScopeMode.VECTORSCOPE -> CinemaScopeCard(
                                scopeMode = preferences.scopeMode,
                                scopeSize = ScopeSize.SMALL,
                                scopeBitmap = uiState.scopeBitmap,
                                onCycleSize = onCycleScopeSize,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .width(
                                        if (preferences.scopeMode == ScopeMode.VECTORSCOPE) {
                                            ScopeSize.SMALL.vectorDp.dp
                                        } else {
                                            ScopeSize.SMALL.waveWidthDp.dp
                                        },
                                    )
                                    .padding(8.dp),
                            )
                            ScopeMode.NONE -> Unit
                        }
                    }
                } else {
                    renderDisconnectedStage()
                }

                // Clean HUD restore pill
                if (uiState.cleanHudMode) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .testTag("btn_restore_hud")
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onToggleCleanHud),
                        shape = RoundedCornerShape(50),
                        color = DeepGlassScrim,
                        border = BorderStroke(1.dp, OpticalWhite.copy(alpha = 0.45f)),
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

                // Compact bottom tool drawer for LUT / Cine / MF / SET
                androidx.compose.animation.AnimatedVisibility(
                    visible = !uiState.cleanHudMode && isBottomToolDrawerOpen,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xEC101216),
                        border = BorderStroke(1.dp, HairlineBorder),
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(end = 40.dp),
                            ) {
                                when (uiState.activeDial) {
                                    ActiveDial.LUT -> LutControlTray(
                                        availableLuts = uiState.availableLuts,
                                        preferences = preferences,
                                        onSelectLut = onSelectLut,
                                        onSetIntensity = onSetLutIntensity,
                                        onToggleSplitCompare = onToggleLutSplit,
                                        onImportCube = onOpenCubePicker,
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
                                    .testTag("btn_close_vert_drawer"),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close Panel", tint = EtchedSilver, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Slim vertical LEFT-side MF Assist Rail (keeps preview center unobstructed)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !uiState.cleanHudMode && uiState.activeDial == ActiveDial.FOCUS,
                    enter = androidx.compose.animation.slideInHorizontally { -it } + fadeIn(),
                    exit = androidx.compose.animation.slideOutHorizontally { -it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .padding(top = 42.dp, bottom = 6.dp),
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

                // Slim vertical RIGHT-side pure Follow-Focus Wheel Rail (with press-and-hold arrows)
                androidx.compose.animation.AnimatedVisibility(
                    visible = !uiState.cleanHudMode && uiState.activeDial == ActiveDial.FOCUS,
                    enter = androidx.compose.animation.slideInHorizontally { it } + fadeIn(),
                    exit = androidx.compose.animation.slideOutHorizontally { it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(top = 42.dp, bottom = 6.dp),
                ) {
                    com.example.ui.components.VerticalFocusWheelRail(
                        uiState = uiState,
                        onFocusWheelDelta = onFocusWheelDelta,
                        onFocusWheelRelease = onFocusWheelRelease,
                        onFocusHoldStart = onFocusHoldStart,
                        onFocusHoldStop = onFocusHoldStop,
                    )
                }

                // Mechanical shutter blackout flash
                if (animatedFlash > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(animatedFlash)
                            .background(Color.White),
                    )
                }
            }

            // Expandable Vertical Rotary Parameter Wheel docked right beside the end rail
            AnimatedVisibility(
                visible = !uiState.cleanHudMode && isExposureWheelDial,
                enter = fadeIn() + slideInHorizontally { it },
                exit = fadeOut() + slideOutHorizontally { it },
            ) {
                VerticalParameterWheelDrawer(
                    uiState = uiState,
                    modeCaps = modeCaps,
                    onClose = { onSelectDial(uiState.activeDial) },
                    onSetShutter = onSetShutter,
                    onSetAperture = onSetAperture,
                    onSetIso = onSetIso,
                    onSetEv = onSetEv,
                    onSetWb = onSetWb,
                    onSetColorTemp = onSetColorTemp,
                )
            }

            // Right-Edge Vertical Exposure Dial Rail (Tv, Av, ISO, EV, WB)
            if (!uiState.cleanHudMode) {
                VerticalExposureDialRail(
                    uiState = uiState,
                    modeCaps = modeCaps,
                    isGlobalLocked = isGlobalLocked,
                    onSelectDial = onSelectDial,
                )
            }
        }

        // 3. Bottom Control Deck: Cinema Tool Strip + Ergonomic Thumb Trigger Row
        if (!uiState.cleanHudMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0E1013)),
            ) {
                // Scrollable cinema tool pills (same feature set as horizontal bottom bar)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .border(BorderStroke(0.5.dp, HairlineBorder.copy(alpha = 0.5f)))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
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

                // Ergonomic one-thumb vertical filming trigger deck
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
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

                    // Primary tactile Shutter button
                    Column(
                        modifier = Modifier.alpha(if (modeCaps.canCaptureStill) 1f else 0.35f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .testTag("btn_shutter")
                                .size(54.dp)
                                .clip(CircleShape)
                                .border(2.dp, if (uiState.isConnected && modeCaps.canCaptureStill) OpticalWhite else HairlineBorder, CircleShape)
                                .clickable(onClick = onCaptureShutter)
                                .padding(4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(if (uiState.isConnected && modeCaps.canCaptureStill) TallyCrimson else ControlHousing, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (uiState.isCapturing) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = OpticalWhite, strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Camera,
                                        contentDescription = if (modeCaps.canCaptureStill) "Capture Shutter" else "Still shutter disabled in Movie mode",
                                        tint = if (uiState.isConnected && modeCaps.canCaptureStill) OpticalWhite else EtchedSilver,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (modeCaps.canCaptureStill) "SHOT" else "N/A",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = EtchedSilver,
                        )
                    }

                    val anyRec = uiState.isRecordingVideo || uiState.isRecordingProxy || uiState.isRecordingHdmi
                    val hdmiReady = preferences.videoSourceMode == com.example.cinema.VideoSourceMode.HDMI_CAPTURE && uiState.hdmiPreviewActive
                    val recCanRun = anyRec || hdmiReady || modeCaps.canRecordCameraMovie || preferences.proxyEnabled
                    val recLabel = when {
                        anyRec -> "STOP"
                        hdmiReady && preferences.syncCameraSdRec && modeCaps.canRecordCameraMovie -> "HDMI+SD"
                        hdmiReady -> "HDMI"
                        modeCaps.canRecordCameraMovie && preferences.proxyEnabled && preferences.proxyIncludeUi -> "REC+UI"
                        modeCaps.canRecordCameraMovie && preferences.proxyEnabled -> "REC+P"
                        modeCaps.canRecordCameraMovie -> "REC"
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
                                    !modeCaps.canRecordCameraMovie && preferences.proxyEnabled -> ExposureAmber
                                    !recCanRun -> EtchedSilver
                                    preferences.proxyEnabled -> ExposureAmber
                                    else -> OpticalWhite
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Proxy toggle switch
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
                            border = BorderStroke(1.2.dp, if (preferences.proxyEnabled) ExposureAmber else HairlineBorder),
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
private fun VerticalTopBar(
    uiState: CameraUiState,
    preferences: MonitorPreferences,
    activeLutName: String?,
    sourceAspect: Float,
    onOpenLink: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenClips: () -> Unit,
    onCycleAspectMatte: () -> Unit,
    onCycleVerticalRotation: () -> Unit,
    onToggleVerticalMode: () -> Unit,
    onToggleBrightnessBoost: () -> Unit,
    onQuickToggleVideoSource: () -> Unit,
    onToggleCleanHud: () -> Unit,
    renderSettingsLockPill: @Composable () -> Unit,
) {
    val (statusLabel, dotColor) = when (val s = uiState.connectionStatus) {
        is ConnectionStatus.Connected -> s.profile.shortBadge.ifBlank { s.model } to FocusGreen
        is ConnectionStatus.Connecting -> "LINKING" to ExposureAmber
        is ConnectionStatus.PermissionPending -> "ALLOW USB" to ExposureAmber
        is ConnectionStatus.Error -> "ERROR" to TallyCrimson
        ConnectionStatus.Disconnected -> "NO LINK" to TallyCrimson
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0E1013))
            .border(BorderStroke(0.5.dp, HairlineBorder.copy(alpha = 0.45f)))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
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
            if (uiState.isRecordingVideo) {
                StatusPill(label = "REC ${CinemaScopes.formatTimecode(uiState.recordingElapsedSec)}", dotColor = TallyCrimson)
            }
            if (uiState.isRecordingHdmi) {
                StatusPill(label = "HDMI ${CinemaScopes.formatTimecode(uiState.hdmiElapsedSec)}", dotColor = TallyCrimson)
            } else if (uiState.isStartingHdmiRec) {
                StatusPill(label = "HDMI...", dotColor = ExposureAmber)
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
                    label = "${st.estimatedMinutesLeft}m",
                    dotColor = when (st.health) {
                        com.example.cinema.StorageHealth.OK -> FocusGreen
                        com.example.cinema.StorageHealth.WARN -> ExposureAmber
                        com.example.cinema.StorageHealth.CRITICAL -> TallyCrimson
                    },
                    onClick = onOpenLink,
                )
            }
            if (preferences.usbControlOnlyMode && uiState.isConnected) {
                StatusPill(label = "CTRL", dotColor = OpticalCyan, onClick = onOpenLink)
            }
            if (uiState.isRecordingProxy) {
                val fpsInt = if (uiState.proxyActualFps > 0f) uiState.proxyActualFps.toInt() else 24
                val prefix = if (uiState.isRecordingUiProxy) "UI REC" else "PRX"
                StatusPill(
                    label = "$prefix ${CinemaScopes.formatTimecode(uiState.proxyElapsedSec)} • ${fpsInt}p",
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
                StatusPill(label = if (hzInt > 0) "GYRO ${hzInt}Hz" else "GYRO ON", dotColor = OpticalCyan)
            }
            if (preferences.aspectMatte != AspectMatte.NONE) {
                StatusPill(label = preferences.aspectMatte.label, dotColor = OpticalCyan, onClick = onCycleAspectMatte)
            }
            if (activeLutName != null && !preferences.showFalseColor && !preferences.showBlueOnly) {
                StatusPill(label = activeLutName.take(8), dotColor = TallyCrimson)
            }
            if (uiState.params.batteryPercent != null) {
                BatteryStatusPill(
                    percent = uiState.params.batteryPercent,
                    compact = true,
                )
            }
            if (!uiState.isRecordingProxy && uiState.lastProxyRecording != null) {
                StatusPill(label = "PLAY", dotColor = FocusGreen, onClick = onOpenClips)
            }
            if (preferences.anamorphicDesqueeze != AnamorphicDesqueeze.OFF) {
                StatusPill(
                    label = "${preferences.anamorphicDesqueeze.label} ${preferences.anamorphicDesqueeze.aspectLabel(sourceAspect)}",
                    dotColor = ExposureAmber,
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 4.dp),
        ) {
            // 90°/270° L-bracket preview rotation toggle
            Surface(
                modifier = Modifier
                    .testTag("btn_vertical_rotate_preview")
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onCycleVerticalRotation),
                shape = RoundedCornerShape(50),
                color = if (preferences.verticalPreviewRotation != 0) ExposureAmber.copy(alpha = 0.22f) else DeepGlassScrim,
                border = BorderStroke(1.dp, if (preferences.verticalPreviewRotation != 0) ExposureAmber else HairlineBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Rotate90DegreesCw,
                        contentDescription = "Rotate preview for vertical L-bracket camera",
                        tint = if (preferences.verticalPreviewRotation != 0) ExposureAmber else EtchedSilver,
                        modifier = Modifier.size(13.dp),
                    )
                    if (preferences.verticalPreviewRotation != 0) {
                        Text(
                            text = "${preferences.verticalPreviewRotation}°",
                            style = MaterialTheme.typography.labelSmall,
                            color = ExposureAmber,
                        )
                    }
                }
            }

            VerticalModeTogglePill(
                isVertical = true,
                onToggle = onToggleVerticalMode,
            )

            BrightnessBoostPill(
                active = preferences.highBrightnessBoost,
                onToggle = onToggleBrightnessBoost,
            )

            renderSettingsLockPill()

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
                Box(modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.VisibilityOff, contentDescription = "Clean Monitor Mode", tint = OpticalWhite, modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}

/**
 * Right-edge machined vertical camera dial rail for unobstructed vertical filming.
 */
@Composable
private fun VerticalExposureDialRail(
    uiState: CameraUiState,
    modeCaps: EosRpModeCapabilities,
    isGlobalLocked: Boolean,
    onSelectDial: (ActiveDial) -> Unit,
) {
    Surface(
        modifier = Modifier
            .width(64.dp)
            .fillMaxHeight(),
        color = Color(0xFF0E1013),
        border = BorderStroke(0.5.dp, HairlineBorder.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            VerticalDialRailDrum(
                label = "Tv",
                value = uiState.params.shutterLabel,
                selected = uiState.activeDial == ActiveDial.SHUTTER,
                enabled = uiState.isConnected,
                locked = isGlobalLocked || !modeCaps.shutter.enabled,
                testTag = "dial_shutter",
                onClick = { onSelectDial(ActiveDial.SHUTTER) },
            )
            VerticalDialRailDrum(
                label = "Av",
                value = uiState.params.apertureLabel,
                selected = uiState.activeDial == ActiveDial.APERTURE,
                enabled = uiState.isConnected,
                locked = isGlobalLocked || !modeCaps.aperture.enabled,
                testTag = "dial_aperture",
                onClick = { onSelectDial(ActiveDial.APERTURE) },
            )
            VerticalDialRailDrum(
                label = "ISO",
                value = uiState.params.isoLabel,
                selected = uiState.activeDial == ActiveDial.ISO,
                enabled = uiState.isConnected,
                locked = isGlobalLocked || !modeCaps.iso.enabled,
                testTag = "dial_iso",
                onClick = { onSelectDial(ActiveDial.ISO) },
            )
            VerticalDialRailDrum(
                label = "EV",
                value = uiState.params.evLabel,
                selected = uiState.activeDial == ActiveDial.EV,
                enabled = uiState.isConnected,
                locked = isGlobalLocked || !modeCaps.exposureComp.enabled,
                testTag = "dial_ev",
                onClick = { onSelectDial(ActiveDial.EV) },
            )
            VerticalDialRailDrum(
                label = "WB",
                value = if (uiState.params.whiteBalanceCode == 0x09) {
                    "${uiState.params.colorTempKelvin / 100 * 100}K"
                } else {
                    uiState.params.wbLabel.take(5)
                },
                selected = uiState.activeDial == ActiveDial.WB,
                enabled = uiState.isConnected,
                locked = isGlobalLocked || !modeCaps.whiteBalance.enabled,
                testTag = "dial_wb",
                onClick = { onSelectDial(ActiveDial.WB) },
            )
        }
    }
}

@Composable
private fun VerticalDialRailDrum(
    label: String,
    value: String,
    selected: Boolean,
    enabled: Boolean,
    locked: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .testTag(testTag)
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .height(58.dp)
            .alpha(if (locked) 0.42f else 1f)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) ExposureAmber.copy(alpha = 0.20f) else MatteObsidian,
        border = BorderStroke(
            width = if (selected) 1.4.dp else 1.dp,
            color = when {
                selected && !locked -> ExposureAmber
                else -> HairlineBorder.copy(alpha = 0.8f)
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top subtle machined wheel tick
            Box(
                modifier = Modifier
                    .width(20.dp)
                    .height(1.5.dp)
                    .background(if (selected && !locked) ExposureAmber else HairlineBorder),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (locked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "$label locked",
                        tint = EtchedSilver,
                        modifier = Modifier.size(8.dp),
                    )
                }
                Text(
                    text = label,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (selected && !locked) ExposureAmber else EtchedSilver,
                    maxLines = 1,
                )
            }
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                color = when {
                    locked -> EtchedSilver
                    selected -> ExposureAmber
                    enabled -> OpticalWhite
                    else -> EtchedSilver.copy(alpha = 0.7f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            // Bottom subtle machined wheel tick
            Box(
                modifier = Modifier
                    .width(20.dp)
                    .height(1.5.dp)
                    .background(if (selected && !locked) ExposureAmber else HairlineBorder),
            )
        }
    }
}

/**
 * Reusable machined vertical rotary scroll wheel panel for unobstructed edge control
 * in both Horizontal (side-docked & split WB/Kelvin) and Vertical filming modes.
 */
@Composable
internal fun RotaryWheelPanel(
    title: String,
    options: List<CanonEosConstants.EnumOption>,
    selectedCode: Int,
    lockedReason: String?,
    onSelect: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = ExposureAmber,
    testTag: String = "rotary_wheel_panel",
    headerExtra: (@Composable () -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    val selectedIndex = remember(options, selectedCode) {
        options.indexOfFirst { it.code == selectedCode }.coerceAtLeast(0)
    }

    // Track whether the most recent scroll was initiated by the user (vs programmatic sync)
    var userTouchedWheel by remember { mutableStateOf(false) }
    var lastHapticIndex by remember { mutableStateOf(selectedIndex) }
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOptions by rememberUpdatedState(options)
    val latestSelectedCode by rememberUpdatedState(selectedCode)

    // Find the option index currently closest to the vertical center selection reticle
    val centeredIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val items = layoutInfo.visibleItemsInfo
            if (items.isEmpty()) return@derivedStateOf selectedIndex
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
            items.minByOrNull { abs((it.offset + it.size / 2) - viewportCenter) }?.index ?: selectedIndex
        }
    }

    LaunchedEffect(isDragged) {
        if (isDragged) {
            userTouchedWheel = true
        }
    }

    // Fire subtle haptic tick each time a new value clicks past the center window during user scrolling
    LaunchedEffect(Unit) {
        snapshotFlow { centeredIndex }
            .distinctUntilChanged()
            .collect { idx ->
                if (userTouchedWheel && listState.isScrollInProgress && idx != lastHapticIndex && lockedReason == null) {
                    lastHapticIndex = idx
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
    }

    // Commit the snapped detent value when user scroll settles (never on programmatic open/sync)
    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress && userTouchedWheel) {
            userTouchedWheel = false
            val opts = latestOptions
            val idx = centeredIndex.coerceIn(0, (opts.size - 1).coerceAtLeast(0))
            if (opts.isNotEmpty() && lockedReason == null) {
                val targetCode = opts[idx].code
                if (targetCode != latestSelectedCode) {
                    latestOnSelect(targetCode)
                }
            }
        }
    }

    LaunchedEffect(title, selectedIndex, options.size) {
        if (options.isNotEmpty() && !listState.isScrollInProgress && !userTouchedWheel) {
            lastHapticIndex = selectedIndex
            listState.scrollToItem(selectedIndex)
        }
    }

    Surface(
        modifier = modifier
            .width(86.dp)
            .fillMaxHeight()
            .testTag(testTag),
        color = WheelGlass,
        border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DeckSurface)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.5.sp,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp),
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("btn_close_$testTag"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close $title wheel",
                        tint = EtchedSilver,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            headerExtra?.invoke()

            if (lockedReason != null) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = EtchedSilver, modifier = Modifier.size(18.dp))
                        Text(
                            text = lockedReason,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 9.5.sp,
                            color = EtchedSilver,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val itemHeight = 46.dp
                    val verticalPad = ((maxHeight - itemHeight) / 2f).coerceAtLeast(0.dp)
                    val activeHighlightIndex = if (listState.isScrollInProgress) centeredIndex else selectedIndex

                    LazyColumn(
                        state = listState,
                        flingBehavior = snapFling,
                        contentPadding = PaddingValues(vertical = verticalPad),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(options, key = { idx, opt -> "${opt.code}_$idx" }) { idx, opt ->
                            val isSelected = idx == activeHighlightIndex
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(itemHeight)
                                    .clickable {
                                        userTouchedWheel = false
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        lastHapticIndex = idx
                                        onSelect(opt.code)
                                        scope.launch { listState.animateScrollToItem(idx) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(if (isSelected) 7.dp else 4.dp)
                                            .height(1.5.dp)
                                            .background(if (isSelected) accentColor else HairlineBorder.copy(alpha = 0.7f)),
                                    )
                                    Text(
                                        text = opt.label,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = if (isSelected) 12.sp else 10.sp,
                                        color = if (isSelected) accentColor else OpticalWhite.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(if (isSelected) 7.dp else 4.dp)
                                            .height(1.5.dp)
                                            .background(if (isSelected) accentColor else HairlineBorder.copy(alpha = 0.7f)),
                                    )
                                }
                            }
                        }
                    }

                    // Engraved center selection window
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(itemHeight)
                            .border(
                                width = 1.2.dp,
                                color = accentColor.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(6.dp),
                            )
                            .background(accentColor.copy(alpha = 0.08f)),
                    )

                    // Top & bottom subtle cylindrical wheel fade vignette
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(44.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(DeckSurface.copy(alpha = 0.90f), Color.Transparent),
                                ),
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(44.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, DeckSurface.copy(alpha = 0.90f)),
                                ),
                            ),
                    )
                }
            }
        }
    }
}

/**
 * Tactile vertical rotary scroll wheel docked beside the right-edge dial rail in vertical mode.
 * Supports smooth snapping, direct tap selection, haptics, and WB / Kelvin sub-toggle.
 */
@Composable
private fun VerticalParameterWheelDrawer(
    uiState: CameraUiState,
    modeCaps: EosRpModeCapabilities,
    onClose: () -> Unit,
    onSetShutter: (Int) -> Unit,
    onSetAperture: (Int) -> Unit,
    onSetIso: (Int) -> Unit,
    onSetEv: (Int) -> Unit,
    onSetWb: (Int) -> Unit,
    onSetColorTemp: (Int) -> Unit,
) {
    var wbKelvinMode by remember { mutableStateOf(false) }

    val (title, options, selectedCode, lockedReason, onSelect) = when (uiState.activeDial) {
        ActiveDial.SHUTTER -> Quintuple(
            "Tv",
            EosRpCapabilities.filterShuttersForModeAndCaps(
                mode = modeCaps.dialMode,
                options = mergeOptions(CanonEosConstants.SHUTTER_OPTIONS, uiState.params.availableShutters) {
                    CanonEosConstants.formatShutter(it)
                },
                runtimeCaps = uiState.runtimeCapabilities,
            ),
            uiState.params.shutterCode,
            modeCaps.shutter.lockReason,
            onSetShutter,
        )
        ActiveDial.APERTURE -> Quintuple(
            "Av",
            mergeOptions(CanonEosConstants.APERTURE_OPTIONS, uiState.params.availableApertures) {
                CanonEosConstants.formatAperture(it)
            },
            uiState.params.apertureCode,
            modeCaps.aperture.lockReason,
            onSetAperture,
        )
        ActiveDial.ISO -> Quintuple(
            "ISO",
            EosRpCapabilities.filterIsosForCaps(
                options = mergeOptions(CanonEosConstants.ISO_OPTIONS, uiState.params.availableIsos) {
                    CanonEosConstants.formatIso(it)
                },
                runtimeCaps = uiState.runtimeCapabilities,
            ),
            uiState.params.isoCode,
            modeCaps.iso.lockReason,
            onSetIso,
        )
        ActiveDial.EV -> Quintuple(
            "EV",
            CanonEosConstants.EXPOSURE_COMP_OPTIONS,
            uiState.params.evCode and 0xFF,
            modeCaps.exposureComp.lockReason,
            onSetEv,
        )
        ActiveDial.WB -> if (wbKelvinMode && modeCaps.colorTempKelvin.enabled) {
            Quintuple(
                "KELVIN",
                CanonEosConstants.COLOR_TEMP_OPTIONS,
                uiState.params.colorTempKelvin,
                null,
                onSetColorTemp,
            )
        } else {
            Quintuple(
                "WB",
                mergeOptions(CanonEosConstants.WHITE_BALANCE_OPTIONS, uiState.params.availableWhiteBalances) {
                    CanonEosConstants.formatWhiteBalance(it)
                },
                uiState.params.whiteBalanceCode,
                modeCaps.whiteBalance.lockReason,
                onSetWb,
            )
        }
        else -> return
    }

    RotaryWheelPanel(
        title = title,
        options = options,
        selectedCode = selectedCode,
        lockedReason = lockedReason,
        onSelect = onSelect,
        onClose = onClose,
        accentColor = if (uiState.activeDial == ActiveDial.WB && wbKelvinMode) OpticalCyan else ExposureAmber,
        testTag = "vertical_wheel_drawer",
        headerExtra = if (uiState.activeDial == ActiveDial.WB && modeCaps.colorTempKelvin.enabled) {
            {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { wbKelvinMode = false },
                        shape = RoundedCornerShape(4.dp),
                        color = if (!wbKelvinMode) ExposureAmber.copy(alpha = 0.22f) else MatteObsidian,
                        border = BorderStroke(1.dp, if (!wbKelvinMode) ExposureAmber else HairlineBorder),
                    ) {
                        Box(modifier = Modifier.padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                            Text("PRE", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (!wbKelvinMode) ExposureAmber else EtchedSilver)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { wbKelvinMode = true },
                        shape = RoundedCornerShape(4.dp),
                        color = if (wbKelvinMode) OpticalCyan.copy(alpha = 0.22f) else MatteObsidian,
                        border = BorderStroke(1.dp, if (wbKelvinMode) OpticalCyan else HairlineBorder),
                    ) {
                        Box(modifier = Modifier.padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                            Text("K", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (wbKelvinMode) OpticalCyan else EtchedSilver)
                        }
                    }
                }
            }
        } else null,
    )
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E,
)
