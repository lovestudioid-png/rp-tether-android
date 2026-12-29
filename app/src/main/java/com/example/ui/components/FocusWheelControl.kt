package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.usb.CanonEosConstants
import com.example.usb.FocusWheelSpeed
import kotlin.math.abs

/**
 * Slim vertical right-side cinema follow-focus wheel rail (56dp wide) that keeps
 * the live preview almost 100% unobstructed while pulling manual focus.
 * Drag UP -> ∞ FAR; drag DOWN -> NEAR.
 * Immediately flushes pending lens steps on finger lift to eliminate overshoot/breathing.
 */
@Composable
fun VerticalFocusWheelRail(
    uiState: CameraUiState,
    focusPeakingActive: Boolean,
    onFocusWheelDelta: (Int) -> Unit,
    onFocusWheelRelease: () -> Unit,
    onSetFocusWheelSpeed: (FocusWheelSpeed) -> Unit,
    onToggleManualFocusLock: () -> Unit,
    onDriveLens: (Int) -> Unit,
    onTogglePeaking: () -> Unit,
    onCycleZoom: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val currentSpeed by rememberUpdatedState(uiState.focusWheelSpeed)
    val currentOnDelta by rememberUpdatedState(onFocusWheelDelta)
    val currentOnRelease by rememberUpdatedState(onFocusWheelRelease)

    var wheelVisualPx by remember { mutableFloatStateOf(0f) }
    var remainderPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val needleColor by animateColorAsState(
        targetValue = if (isDragging) ExposureAmber else FocusGreen.copy(alpha = 0.9f),
        label = "vert_focus_needle",
    )

    val mfLockLabel = when {
        uiState.params.isManualFocus -> "MF"
        uiState.manualFocusLock -> "LCK"
        else -> "AF0"
    }

    Surface(
        modifier = modifier
            .width(56.dp)
            .fillMaxHeight()
            .testTag("vertical_focus_wheel_rail"),
        shape = RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp),
        color = Color(0xD90A0C0F),
        border = BorderStroke(1.dp, if (isDragging) ExposureAmber else HairlineBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            // Top close + MF Lock pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier
                        .size(22.dp)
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
                            contentDescription = "Close MF Wheel",
                            tint = EtchedSilver,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !uiState.params.isManualFocus) { onToggleManualFocusLock() }
                        .testTag("btn_mf_lock_toggle"),
                    shape = RoundedCornerShape(6.dp),
                    color = ExposureAmber.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, ExposureAmber),
                ) {
                    Icon(
                        imageVector = if (uiState.manualFocusLock || uiState.params.isManualFocus) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = mfLockLabel,
                        tint = ExposureAmber,
                        modifier = Modifier
                            .padding(4.dp)
                            .size(12.dp),
                    )
                }
            }

            // ∞ FAR micro-nudge button
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        wheelVisualPx -= 10f
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDriveLens(CanonEosConstants.LENS_FAR_1)
                    }
                    .testTag("btn_mf_nudge_far"),
                shape = RoundedCornerShape(6.dp),
                color = ControlHousing,
                border = BorderStroke(1.dp, HairlineBorder),
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Focus Far",
                        tint = if (uiState.isConnected) OpticalWhite else EtchedSilver,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "∞",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (uiState.isConnected) OpticalWhite else EtchedSilver,
                    )
                }
            }

            // Tall Vertical Knurled Follow-Focus Drum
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
                                wheelVisualPx += dragAmount
                                // Drag UP (negative dragAmount) = focus FAR (positive notches)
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
                    color = if (isDragging) ExposureAmber else HairlineBorder.copy(alpha = 0.85f),
                ),
            ) {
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
                        val tickWidth = if (isMajor) w * 0.68f else w * 0.36f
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

                    // Top/bottom recessed drum vignette
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.72f),
                            0.18f to Color.Transparent,
                            0.82f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.72f),
                        ),
                    )

                    // Glowing horizontal center index needle
                    drawLine(
                        color = needleColor,
                        start = Offset(3.dp.toPx(), centerY),
                        end = Offset(w - 3.dp.toPx(), centerY),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }

            // NEAR micro-nudge button
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        wheelVisualPx += 10f
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDriveLens(CanonEosConstants.LENS_NEAR_1)
                    }
                    .testTag("btn_mf_nudge_near"),
                shape = RoundedCornerShape(6.dp),
                color = ControlHousing,
                border = BorderStroke(1.dp, HairlineBorder),
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Focus Near",
                        tint = if (uiState.isConnected) OpticalWhite else EtchedSilver,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "N",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (uiState.isConnected) OpticalWhite else EtchedSilver,
                    )
                }
            }

            // Bottom quick pills: Speed cycle, Peaking, Zoom
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        val next = FocusWheelSpeed.entries[(uiState.focusWheelSpeed.ordinal + 1) % FocusWheelSpeed.entries.size]
                        onSetFocusWheelSpeed(next)
                    }
                    .testTag("btn_focus_speed_cycle"),
                shape = RoundedCornerShape(6.dp),
                color = OpticalWhite.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, ExposureAmber),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = uiState.focusWheelSpeed.label,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = ExposureAmber,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onTogglePeaking)
                        .testTag("btn_mf_wheel_peak"),
                    shape = RoundedCornerShape(6.dp),
                    color = if (focusPeakingActive) FocusGreen.copy(alpha = 0.22f) else MatteObsidian,
                    border = BorderStroke(1.dp, if (focusPeakingActive) FocusGreen else HairlineBorder),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "PK",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = if (focusPeakingActive) FocusGreen else EtchedSilver,
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onCycleZoom)
                        .testTag("btn_mf_wheel_zoom"),
                    shape = RoundedCornerShape(6.dp),
                    color = if (uiState.liveViewZoom > 1) ExposureAmber.copy(alpha = 0.22f) else MatteObsidian,
                    border = BorderStroke(1.dp, if (uiState.liveViewZoom > 1) ExposureAmber else HairlineBorder),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${uiState.liveViewZoom}x",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = if (uiState.liveViewZoom > 1) ExposureAmber else EtchedSilver,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Legacy horizontal FocusWheelDeck kept available for compact wide layouts if needed.
 */
@Composable
fun FocusWheelDeck(
    uiState: CameraUiState,
    focusPeakingActive: Boolean,
    onFocusWheelDelta: (Int) -> Unit,
    onFocusWheelRelease: () -> Unit = {},
    onSetFocusWheelSpeed: (FocusWheelSpeed) -> Unit,
    onToggleManualFocusLock: () -> Unit,
    onDriveLens: (Int) -> Unit,
    onTogglePeaking: () -> Unit,
    onCycleZoom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val currentSpeed by rememberUpdatedState(uiState.focusWheelSpeed)
    val currentOnDelta by rememberUpdatedState(onFocusWheelDelta)
    val currentOnRelease by rememberUpdatedState(onFocusWheelRelease)

    var wheelVisualPx by remember { mutableFloatStateOf(0f) }
    var remainderPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("MF WHEEL", style = MaterialTheme.typography.labelSmall, color = OpticalWhite)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .pointerInput(uiState.isConnected) {
                    detectHorizontalDragGestures(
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
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            wheelVisualPx += dragAmount
                            remainderPx += dragAmount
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
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFF0A0C0F),
            border = BorderStroke(1.dp, if (isDragging) ExposureAmber else HairlineBorder),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = if (isDragging) "PULLING FOCUS" else "DRAG TO FOCUS",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = EtchedSilver,
                )
            }
        }
    }
}
