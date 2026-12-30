package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CameraUiState
import com.example.ui.theme.ControlHousing
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.ExposureAmber
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MatteObsidian
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson
import com.example.usb.FocusWheelSpeed
import kotlin.math.abs

/**
 * Slim vertical LEFT-side MF Assist Rail (52dp wide) holding all supporting controls
 * (Close, MF/Servo-AF Lock, Speed, Peaking, Zoom, and Near/Far Limit Calibration)
 * so the RIGHT rail stays a pure, uncluttered follow-focus wheel and preview stays clear.
 */
@Composable
fun VerticalFocusAssistRail(
    uiState: CameraUiState,
    focusPeakingActive: Boolean,
    onToggleManualFocusLock: () -> Unit,
    onSetFocusWheelSpeed: (FocusWheelSpeed) -> Unit,
    onTogglePeaking: () -> Unit,
    onCycleZoom: () -> Unit,
    onSetNearLimit: () -> Unit,
    onSetFarLimit: () -> Unit,
    onClearLimits: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val range = uiState.focusRange
    val haptics = LocalHapticFeedback.current
    val mfLocked = uiState.manualFocusLock || uiState.params.isManualFocus

    Surface(
        modifier = modifier
            .width(52.dp)
            .fillMaxHeight()
            .testTag("vertical_focus_assist_rail"),
        shape = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp),
        color = Color(0xDC0A0C0F),
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Close MF rails button
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onClose)
                    .testTag("btn_close_mf_rail"),
                shape = RoundedCornerShape(6.dp),
                color = MatteObsidian,
                border = BorderStroke(1.dp, HairlineBorder),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close MF Controls",
                        tint = EtchedSilver,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            // MF / Servo-AF Lock toggle (clearly distinguishes latched MF Lock vs unlocked AF)
            val bodyInMf = uiState.params.isManualFocus
            val lockColor = when {
                bodyInMf || uiState.manualFocusLock -> ExposureAmber
                else -> FocusGreen
            }
            val lockLabel = when {
                bodyInMf -> "MF"
                uiState.manualFocusLock -> "LOCK"
                else -> "AF ON"
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !bodyInMf) { onToggleManualFocusLock() }
                    .testTag("btn_mf_lock_toggle"),
                shape = RoundedCornerShape(6.dp),
                color = if (mfLocked) ExposureAmber.copy(alpha = 0.22f) else MatteObsidian,
                border = BorderStroke(1.dp, if (mfLocked) ExposureAmber else HairlineBorder),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (mfLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = "MF Lock",
                        tint = lockColor,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = lockLabel,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 7.5.sp,
                        color = lockColor,
                        maxLines = 1,
                    )
                }
            }

            // Speed cycle pill (FINE / NORM / FAST)
            RailPillButton(
                label = uiState.focusWheelSpeed.label,
                active = true,
                activeColor = ExposureAmber,
                testTag = "btn_focus_speed_cycle",
                onClick = {
                    val next = FocusWheelSpeed.entries[(uiState.focusWheelSpeed.ordinal + 1) % FocusWheelSpeed.entries.size]
                    onSetFocusWheelSpeed(next)
                },
            )

            // Focus Peaking toggle
            RailPillButton(
                label = "PK",
                active = focusPeakingActive,
                activeColor = FocusGreen,
                testTag = "btn_mf_wheel_peak",
                onClick = onTogglePeaking,
            )

            // Live View Zoom toggle
            RailPillButton(
                label = "${uiState.liveViewZoom}x",
                active = uiState.liveViewZoom > 1,
                activeColor = ExposureAmber,
                testTag = "btn_mf_wheel_zoom",
                onClick = onCycleZoom,
            )

            // Live relative step readout (or calibrated position / span)
            val stepText = if (range.hasCalibratedSpan) {
                val rel = (range.positionSteps - range.nearLimitSteps!!).coerceAtLeast(0)
                val span = range.farLimitSteps!! - range.nearLimitSteps!!
                "$rel/$span"
            } else {
                val sign = if (range.positionSteps > 0) "+" else ""
                "$sign${range.positionSteps}"
            }
            Text(
                text = stepText,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 8.sp,
                color = if (range.hasCalibratedSpan) FocusGreen else EtchedSilver.copy(alpha = 0.8f),
                maxLines = 1,
            )

            Spacer(modifier = Modifier.weight(1f))

            // Near / Far Focus Limit Calibration
            RailPillButton(
                label = if (range.hasFarLimit) "∞ OK" else "SET ∞",
                active = range.hasFarLimit,
                activeColor = FocusGreen,
                testTag = "btn_mf_set_far_limit",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSetFarLimit()
                },
            )
            RailPillButton(
                label = if (range.hasNearLimit) "N OK" else "SET N",
                active = range.hasNearLimit,
                activeColor = FocusGreen,
                testTag = "btn_mf_set_near_limit",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSetNearLimit()
                },
            )
            if (range.hasAnyLimit) {
                RailPillButton(
                    label = "CLR",
                    active = false,
                    activeColor = TallyCrimson,
                    testTag = "btn_mf_clear_limits",
                    onClick = onClearLimits,
                )
            }
        }
    }
}

@Composable
private fun RailPillButton(
    label: String,
    active: Boolean,
    activeColor: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(6.dp),
        color = if (active) activeColor.copy(alpha = 0.2f) else MatteObsidian,
        border = BorderStroke(1.dp, if (active) activeColor else HairlineBorder),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.5.sp,
                color = if (active) activeColor else EtchedSilver,
            )
        }
    }
}

/**
 * Slim vertical RIGHT-side pure Follow-Focus Wheel Rail (54dp wide):
 *  - Top ▲ ∞ continuous press-and-hold push button
 *  - Tall knurled vertical drag drum with limit progress indicator & hard-stop clamping
 *  - Bottom ▼ N continuous press-and-hold push button
 */
@Composable
fun VerticalFocusWheelRail(
    uiState: CameraUiState,
    onFocusWheelDelta: (Int) -> Unit,
    onFocusWheelRelease: () -> Unit,
    onFocusHoldStart: (Int) -> Unit,
    onFocusHoldStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val range = uiState.focusRange
    val currentSpeed by rememberUpdatedState(uiState.focusWheelSpeed)
    val currentRange by rememberUpdatedState(range)
    val currentOnDelta by rememberUpdatedState(onFocusWheelDelta)
    val currentOnRelease by rememberUpdatedState(onFocusWheelRelease)
    val currentOnHoldStart by rememberUpdatedState(onFocusHoldStart)
    val currentOnHoldStop by rememberUpdatedState(onFocusHoldStop)

    var wheelVisualPx by remember { mutableFloatStateOf(0f) }
    var remainderPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var holdDir by remember { mutableIntStateOf(0) }

    // Scroll drum smoothly as focus steps execute from press-and-hold arrows
    LaunchedEffect(range.positionSteps) {
        if (!isDragging) {
            wheelVisualPx = -range.positionSteps * 10f
        }
    }

    // Ensure hold-to-focus never keeps running if the rail closes or loses composition
    DisposableEffect(Unit) {
        onDispose {
            currentOnHoldStop()
            currentOnRelease()
        }
    }

    // Crisp haptic thump whenever a near/far focus limit is hit
    LaunchedEffect(uiState.focusLimitHitTick) {
        if (uiState.focusLimitHitTick > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    val atFar = range.isAtFarLimit
    val atNear = range.isAtNearLimit
    val progress = range.normalizedProgress
    val limitHit = (isDragging || holdDir != 0) && ((holdDir > 0 && atFar) || (holdDir < 0 && atNear))

    val needleColor by animateColorAsState(
        targetValue = when {
            limitHit || atFar || atNear -> TallyCrimson
            isDragging || holdDir != 0 -> ExposureAmber
            else -> FocusGreen.copy(alpha = 0.9f)
        },
        label = "vert_focus_needle",
    )

    val borderColor = when {
        limitHit -> TallyCrimson
        isDragging || holdDir != 0 -> ExposureAmber
        else -> HairlineBorder
    }

    Surface(
        modifier = modifier
            .width(54.dp)
            .fillMaxHeight()
            .testTag("vertical_focus_wheel_rail"),
        shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp),
        color = Color(0xDC0A0C0F),
        border = BorderStroke(if (isDragging || holdDir != 0 || limitHit) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Top ▲ ∞ continuous press-and-hold button
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .alpha(if (atFar) 0.45f else 1f)
                    .clip(RoundedCornerShape(8.dp))
                    .pointerInput(uiState.isConnected) {
                        detectTapGestures(
                            onPress = {
                                if (!currentRange.canDrive(1)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    currentOnHoldStart(1)
                                    return@detectTapGestures
                                }
                                holdDir = 1
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnHoldStart(1)
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    holdDir = 0
                                    currentOnHoldStop()
                                }
                            },
                        )
                    }
                    .testTag("btn_mf_hold_far"),
                shape = RoundedCornerShape(8.dp),
                color = when {
                    atFar -> TallyCrimson.copy(alpha = 0.2f)
                    holdDir > 0 -> ExposureAmber.copy(alpha = 0.28f)
                    else -> ControlHousing
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        atFar -> TallyCrimson
                        holdDir > 0 -> ExposureAmber
                        else -> HairlineBorder
                    },
                ),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Hold to Focus Far",
                        tint = if (atFar) TallyCrimson else if (holdDir > 0) ExposureAmber else if (uiState.isConnected) OpticalWhite else EtchedSilver,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (atFar) "LIM" else "∞",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (atFar) TallyCrimson else if (holdDir > 0) ExposureAmber else EtchedSilver,
                    )
                }
            }

            // Pure Tall Vertical Knurled Follow-Focus Drum
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("focus_wheel_drum")
                    .clip(RoundedCornerShape(9.dp))
                    .pointerInput(uiState.isConnected) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                isDragging = true
                                remainderPx = 0f
                            },
                            onDragEnd = {
                                isDragging = false
                                remainderPx = 0f
                                currentOnRelease()
                            },
                            onDragCancel = {
                                isDragging = false
                                remainderPx = 0f
                                currentOnRelease()
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                // Drag UP (negative dragAmount) = focus FAR (+1)
                                val dragDir = if (dragAmount < 0f) 1 else if (dragAmount > 0f) -1 else 0
                                if (dragDir != 0 && !currentRange.canDrive(dragDir)) {
                                    remainderPx = 0f
                                    currentOnDelta(dragDir) // Triggers limit-hit haptic/feedback safely without moving lens
                                    return@detectVerticalDragGestures
                                }
                                wheelVisualPx += dragAmount
                                remainderPx -= dragAmount
                                val stepPx = currentSpeed.pxPerNotch.coerceAtLeast(10f)
                                val notches = (remainderPx / stepPx).toInt()
                                if (notches != 0) {
                                    remainderPx -= notches * stepPx
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnDelta(notches)
                                }
                            },
                        )
                    },
                shape = RoundedCornerShape(9.dp),
                color = Color(0xFF07090C),
                border = BorderStroke(
                    width = if (isDragging) 1.5.dp else 1.dp,
                    color = if (isDragging) needleColor else HairlineBorder.copy(alpha = 0.85f),
                ),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val centerY = h / 2f
                        val tickSpacing = 11.dp.toPx()
                        val scrollOffset = ((wheelVisualPx % tickSpacing) + tickSpacing) % tickSpacing
                        val indexShift = kotlin.math.floor(wheelVisualPx / tickSpacing).toInt()

                        var y = scrollOffset - tickSpacing
                        var slot = 0
                        while (y <= h + tickSpacing) {
                            val tickIndex = slot - indexShift
                            val isMajor = ((tickIndex % 5) + 5) % 5 == 0
                            val distFromCenter = abs(y - centerY) / (h / 2f)
                            val edgeFade = (1f - distFromCenter * distFromCenter).coerceIn(0.14f, 1f)
                            val tickWidth = if (isMajor) w * 0.62f else w * 0.34f
                            val tickLeft = (w - tickWidth) / 2f
                            val color = if (isMajor) {
                                OpticalWhite.copy(alpha = 0.78f * edgeFade)
                            } else {
                                EtchedSilver.copy(alpha = 0.44f * edgeFade)
                            }
                            drawLine(
                                color = color,
                                start = Offset(tickLeft, y),
                                end = Offset(tickLeft + tickWidth, y),
                                strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            y += tickSpacing
                            slot++
                        }

                        // Calibrated Near-to-Far limit progress bar on inner left edge
                        if (progress != null) {
                            val barX = 3.dp.toPx()
                            val barTop = 10.dp.toPx()
                            val barBottom = h - 10.dp.toPx()
                            drawLine(
                                color = OpticalWhite.copy(alpha = 0.16f),
                                start = Offset(barX, barTop),
                                end = Offset(barX, barBottom),
                                strokeWidth = 2.5.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                            val markerY = barBottom - (barBottom - barTop) * progress
                            drawLine(
                                color = if (progress <= 0.001f || progress >= 0.999f) TallyCrimson else FocusGreen,
                                start = Offset(barX, barBottom),
                                end = Offset(barX, markerY),
                                strokeWidth = 2.5.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }

                        // Top/bottom recessed drum vignette
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.72f),
                                0.18f to Color.Transparent,
                                0.82f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.72f),
                            ),
                        )

                        // Center index needle
                        drawLine(
                            color = needleColor,
                            start = Offset(5.dp.toPx(), centerY),
                            end = Offset(w - 3.dp.toPx(), centerY),
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Compact % / limit indicator when calibrated
                    if (progress != null) {
                        val pctText = when {
                            atNear -> "MIN"
                            atFar -> "MAX"
                            else -> "${(progress * 100f).toInt()}%"
                        }
                        Text(
                            text = pctText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = if (atNear || atFar) TallyCrimson else FocusGreen,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 4.dp),
                        )
                    }
                }
            }

            // Bottom ▼ N continuous press-and-hold button
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .alpha(if (atNear) 0.45f else 1f)
                    .clip(RoundedCornerShape(8.dp))
                    .pointerInput(uiState.isConnected) {
                        detectTapGestures(
                            onPress = {
                                if (!currentRange.canDrive(-1)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    currentOnHoldStart(-1)
                                    return@detectTapGestures
                                }
                                holdDir = -1
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnHoldStart(-1)
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    holdDir = 0
                                    currentOnHoldStop()
                                }
                            },
                        )
                    }
                    .testTag("btn_mf_hold_near"),
                shape = RoundedCornerShape(8.dp),
                color = when {
                    atNear -> TallyCrimson.copy(alpha = 0.2f)
                    holdDir < 0 -> ExposureAmber.copy(alpha = 0.28f)
                    else -> ControlHousing
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        atNear -> TallyCrimson
                        holdDir < 0 -> ExposureAmber
                        else -> HairlineBorder
                    },
                ),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = if (atNear) "LIM" else "N",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (atNear) TallyCrimson else if (holdDir < 0) ExposureAmber else EtchedSilver,
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Hold to Focus Near",
                        tint = if (atNear) TallyCrimson else if (holdDir < 0) ExposureAmber else if (uiState.isConnected) OpticalWhite else EtchedSilver,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
