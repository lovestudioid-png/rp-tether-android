package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
 * Cinema-style Manual Focus deck combining:
 *  - Explicit AF OFF / MF Lock indicator & toggle
 *  - Speed presets (FINE / NORM / FAST)
 *  - Knurled horizontal drag wheel with haptic notch detents
 *  - Compact single-tap micro/macro step buttons plus PEAK & MAG quick pills
 */
@Composable
fun FocusWheelDeck(
    uiState: CameraUiState,
    focusPeakingActive: Boolean,
    onFocusWheelDelta: (Int) -> Unit,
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

    var wheelVisualPx by remember { mutableFloatStateOf(0f) }
    var remainderPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val needleColor by animateColorAsState(
        targetValue = if (isDragging) ExposureAmber else FocusGreen.copy(alpha = 0.9f),
        label = "focus_needle",
    )

    val afOffLabel = when {
        uiState.params.isManualFocus -> "BODY MF"
        uiState.manualFocusLock -> "MF LOCK"
        else -> "AF OFF"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        // Header: MF status pill + Speed selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "MF WHEEL",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = OpticalWhite,
            )

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !uiState.params.isManualFocus) { onToggleManualFocusLock() }
                    .testTag("btn_mf_lock_toggle"),
                shape = RoundedCornerShape(6.dp),
                color = if (uiState.isAfDisabled) ExposureAmber.copy(alpha = 0.18f) else ControlHousing,
                border = BorderStroke(1.dp, if (uiState.isAfDisabled) ExposureAmber else HairlineBorder),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = if (uiState.isAfDisabled) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = afOffLabel,
                        tint = ExposureAmber,
                        modifier = Modifier.size(11.dp),
                    )
                    Text(
                        text = afOffLabel,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = ExposureAmber,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FocusWheelSpeed.entries.forEach { speed ->
                    val selected = uiState.focusWheelSpeed == speed
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSetFocusWheelSpeed(speed) }
                            .testTag("btn_focus_speed_${speed.name.lowercase()}"),
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) OpticalWhite.copy(alpha = 0.16f) else MatteObsidian,
                        border = BorderStroke(1.dp, if (selected) ExposureAmber else HairlineBorder),
                    ) {
                        Text(
                            text = speed.label,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 9.sp,
                            color = if (selected) ExposureAmber else EtchedSilver,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        // Knurled Follow-Focus Drag Drum
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .testTag("focus_wheel_drum")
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
                        },
                        onDragCancel = {
                            isDragging = false
                            remainderPx = 0f
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            wheelVisualPx += dragAmount
                            remainderPx += dragAmount
                            val stepPx = currentSpeed.pxPerNotch.coerceAtLeast(8f)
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
            border = BorderStroke(
                width = if (isDragging) 1.5.dp else 1.dp,
                color = if (isDragging) ExposureAmber else HairlineBorder,
            ),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val centerX = w / 2f
                    val tickSpacing = 12.dp.toPx()
                    val scrollOffset = ((wheelVisualPx % tickSpacing) + tickSpacing) % tickSpacing
                    val indexShift = kotlin.math.floor(wheelVisualPx / tickSpacing).toInt()

                    var x = scrollOffset - tickSpacing
                    var slot = 0
                    while (x <= w + tickSpacing) {
                        val tickIndex = slot - indexShift
                        val isMajor = ((tickIndex % 5) + 5) % 5 == 0
                        val distFromCenter = abs(x - centerX) / (w / 2f)
                        val edgeFade = (1f - distFromCenter * distFromCenter).coerceIn(0.12f, 1f)
                        val tickHeight = if (isMajor) h * 0.56f else h * 0.28f
                        val tickTop = (h - tickHeight) / 2f
                        val color = if (isMajor) {
                            OpticalWhite.copy(alpha = 0.72f * edgeFade)
                        } else {
                            EtchedSilver.copy(alpha = 0.42f * edgeFade)
                        }
                        drawLine(
                            color = color,
                            start = Offset(x, tickTop),
                            end = Offset(x, tickTop + tickHeight),
                            strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        x += tickSpacing
                        slot++
                    }

                    // Subtle recessed edge vignette for drum depth illusion
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.65f),
                            0.18f to Color.Transparent,
                            0.82f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.65f),
                        ),
                    )

                    // Center index needle
                    drawLine(
                        color = needleColor,
                        start = Offset(centerX, 3.dp.toPx()),
                        end = Offset(centerX, h - 3.dp.toPx()),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // NEAR & Infinity labels
                Text(
                    text = "NEAR",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = EtchedSilver.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 10.dp),
                )
                Text(
                    text = "∞ FAR",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = EtchedSilver.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp),
                )
                if (!isDragging) {
                    Text(
                        text = if (uiState.isConnected) "DRAG TO FOCUS" else "CONNECT CAMERA",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        color = OpticalWhite.copy(alpha = 0.45f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 3.dp),
                    )
                }
            }
        }

        // Bottom row: precision single-step buttons + PEAK / MAG quick helpers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                "<<<" to CanonEosConstants.LENS_NEAR_3,
                "<<" to CanonEosConstants.LENS_NEAR_2,
                "<" to CanonEosConstants.LENS_NEAR_1,
            ).forEach { (label, code) ->
                FocusStepButton(
                    label = label,
                    enabled = uiState.isConnected,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        wheelVisualPx -= when (code) {
                            CanonEosConstants.LENS_NEAR_3 -> 36f
                            CanonEosConstants.LENS_NEAR_2 -> 20f
                            else -> 10f
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDriveLens(code)
                    },
                )
            }

            // Quick Focus Assist pills (PEAK & MAG) right in the center
            Surface(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(onClick = onTogglePeaking)
                    .testTag("btn_mf_wheel_peak"),
                shape = RoundedCornerShape(7.dp),
                color = if (focusPeakingActive) FocusGreen.copy(alpha = 0.2f) else MatteObsidian,
                border = BorderStroke(1.dp, if (focusPeakingActive) FocusGreen else HairlineBorder),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "PK",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (focusPeakingActive) FocusGreen else EtchedSilver,
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(onClick = onCycleZoom)
                    .testTag("btn_mf_wheel_zoom"),
                shape = RoundedCornerShape(7.dp),
                color = if (uiState.liveViewZoom > 1) ExposureAmber.copy(alpha = 0.2f) else MatteObsidian,
                border = BorderStroke(1.dp, if (uiState.liveViewZoom > 1) ExposureAmber else HairlineBorder),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${uiState.liveViewZoom}x",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (uiState.liveViewZoom > 1) ExposureAmber else EtchedSilver,
                    )
                }
            }

            listOf(
                ">" to CanonEosConstants.LENS_FAR_1,
                ">>" to CanonEosConstants.LENS_FAR_2,
                ">>>" to CanonEosConstants.LENS_FAR_3,
            ).forEach { (label, code) ->
                FocusStepButton(
                    label = label,
                    enabled = uiState.isConnected,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        wheelVisualPx += when (code) {
                            CanonEosConstants.LENS_FAR_3 -> 36f
                            CanonEosConstants.LENS_FAR_2 -> 20f
                            else -> 10f
                        }
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDriveLens(code)
                    },
                )
            }
        }
    }
}

@Composable
private fun FocusStepButton(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(7.dp),
        color = ControlHousing,
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = if (enabled) OpticalWhite else EtchedSilver,
            )
        }
    }
}
