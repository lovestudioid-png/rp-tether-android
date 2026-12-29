package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.cinema.HorizonLevelState
import com.example.data.GridOverlayMode
import com.example.ui.theme.ControlHousing
import com.example.ui.theme.DeepGlassScrim
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.ExposureAmber
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MachinedDeck
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson
import com.example.usb.HistogramData

@Composable
fun StatusPill(
    label: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val clickableMod = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    } else {
        Modifier
    }
    Surface(
        modifier = modifier
            .then(clickableMod)
            .clip(RoundedCornerShape(50)),
        shape = RoundedCornerShape(50),
        color = DeepGlassScrim,
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor, CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = OpticalWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun ExposureReadoutButton(
    caption: String,
    value: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    accentColor: Color = ExposureAmber,
    onClick: () -> Unit,
) {
    val bg = when {
        selected -> accentColor.copy(alpha = 0.16f)
        else -> MachinedDeck
    }
    val border = when {
        selected -> accentColor
        else -> HairlineBorder
    }
    val textColor = when {
        selected -> accentColor
        enabled -> OpticalWhite
        else -> EtchedSilver.copy(alpha = 0.55f)
    }
    Surface(
        modifier = modifier
            .testTag(testTag)
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) accentColor else EtchedSilver,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun CompactToolChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    testTag: String,
    activeColor: Color = ExposureAmber,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (active) activeColor.copy(alpha = 0.18f) else DeepGlassScrim,
        border = BorderStroke(1.dp, if (active) activeColor else HairlineBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(15.dp),
                tint = if (active) activeColor else EtchedSilver,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) activeColor else OpticalWhite,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun LiveHistogramOverlay(
    data: HistogramData,
    modifier: Modifier = Modifier,
    scopeSize: com.example.cinema.ScopeSize = com.example.cinema.ScopeSize.MEDIUM,
    onCycleSize: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = DeepGlassScrim,
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = "HIST",
                        style = MaterialTheme.typography.labelSmall,
                        color = EtchedSilver,
                    )
                    Text(
                        text = String.format("%.0f%%", data.highlightClipPercent),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (data.highlightClipPercent > 5f) TallyCrimson else EtchedSilver,
                    )
                }
                if (onCycleSize != null) {
                    Box(
                        modifier = Modifier
                            .testTag("btn_resize_scope")
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onCycleSize),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color.Black.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, FocusGreen.copy(alpha = 0.65f)),
                        ) {
                            Text(
                                text = "${scopeSize.shortLabel} ⤢",
                                style = MaterialTheme.typography.labelSmall,
                                color = OpticalWhite,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(scopeSize.histHeightDp.dp)
            ) {
                val w = size.width
                val h = size.height
                val bins = data.luminance.size
                if (bins < 2) return@Canvas
                val step = w / (bins - 1)

                // Subtle vertical quartile grid
                for (q in 1..3) {
                    val qx = w * (q / 4f)
                    drawLine(
                        color = HairlineBorder.copy(alpha = 0.65f),
                        start = Offset(qx, 0f),
                        end = Offset(qx, h),
                        strokeWidth = 1f,
                    )
                }

                // Luminance fill
                val lumaPath = Path().apply {
                    moveTo(0f, h)
                    for (i in 0 until bins) {
                        lineTo(i * step, h - data.luminance[i] * h)
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(lumaPath, color = OpticalWhite.copy(alpha = 0.24f))

                // RGB channel lines
                fun drawCurve(values: FloatArray, color: Color) {
                    val path = Path().apply {
                        moveTo(0f, h - values[0] * h)
                        for (i in 1 until bins) {
                            lineTo(i * step, h - values[i] * h)
                        }
                    }
                    drawPath(path, color = color, style = Stroke(width = 1.6f))
                }
                drawCurve(data.red, TallyCrimson.copy(alpha = 0.75f))
                drawCurve(data.green, FocusGreen.copy(alpha = 0.75f))
                drawCurve(data.blue, OpticalCyan.copy(alpha = 0.75f))
            }
        }
    }
}

@Composable
fun ViewfinderGuidesOverlay(
    gridMode: GridOverlayMode,
    showLevelLine: Boolean,
    afX: Float,
    afY: Float,
    afConfirmed: Boolean?,
    modifier: Modifier = Modifier,
    horizonState: HorizonLevelState? = null,
    showAfReticle: Boolean = true,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val guideColor = OpticalWhite.copy(alpha = 0.28f)

        when (gridMode) {
            GridOverlayMode.NONE -> Unit
            GridOverlayMode.THIRDS -> {
                for (i in 1..2) {
                    val x = w * (i / 3f)
                    val y = h * (i / 3f)
                    drawLine(guideColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1.2f)
                    drawLine(guideColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.2f)
                }
            }
            GridOverlayMode.GOLDEN -> {
                val r1 = 0.382f
                val r2 = 0.618f
                drawLine(guideColor, Offset(w * r1, 0f), Offset(w * r1, h), strokeWidth = 1.2f)
                drawLine(guideColor, Offset(w * r2, 0f), Offset(w * r2, h), strokeWidth = 1.2f)
                drawLine(guideColor, Offset(0f, h * r1), Offset(w, h * r1), strokeWidth = 1.2f)
                drawLine(guideColor, Offset(0f, h * r2), Offset(w, h * r2), strokeWidth = 1.2f)
            }
            GridOverlayMode.CROSSHAIR -> {
                val cx = w / 2f
                val cy = h / 2f
                drawLine(guideColor, Offset(cx - 24f, cy), Offset(cx + 24f, cy), strokeWidth = 1.5f)
                drawLine(guideColor, Offset(cx, cy - 24f), Offset(cx, cy + 24f), strokeWidth = 1.5f)
            }
        }

        if (showLevelLine) {
            val cy = h / 2f
            val cx = w / 2f
            val span = minOf(w, h) * 0.24f
            val gap = 22.dp.toPx()
            val live = horizonState?.takeIf { it.hasSensor }
            if (live != null) {
                val barColor = if (live.isLevel) FocusGreen else OpticalWhite.copy(alpha = 0.78f)
                val refColor = if (live.isLevel) FocusGreen.copy(alpha = 0.55f) else OpticalWhite.copy(alpha = 0.3f)
                val barStroke = if (live.isLevel) 2.5.dp.toPx() else 1.8.dp.toPx()

                // Fixed outer reference horizon wings
                drawLine(
                    color = refColor,
                    start = Offset(cx - span - 14.dp.toPx(), cy),
                    end = Offset(cx - span - 2.dp.toPx(), cy),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = refColor,
                    start = Offset(cx + span + 2.dp.toPx(), cy),
                    end = Offset(cx + span + 14.dp.toPx(), cy),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                )

                // Subtle vertical pitch offset marker (clamped +/- 30 deg -> +/- 28dp)
                val pitchOffsetPx = (live.pitchDeg.coerceIn(-30f, 30f) / 30f) * 24.dp.toPx()
                val pitchColor = if (kotlin.math.abs(live.pitchDeg) <= 1.5f) FocusGreen else ExposureAmber.copy(alpha = 0.75f)
                drawCircle(
                    color = pitchColor,
                    radius = 2.5.dp.toPx(),
                    center = Offset(cx, cy + pitchOffsetPx),
                )

                // Rotating live horizon bar matching real-world tilt
                rotate(degrees = live.rollDeg, pivot = Offset(cx, cy)) {
                    drawLine(
                        color = barColor,
                        start = Offset(cx - span, cy),
                        end = Offset(cx - gap, cy),
                        strokeWidth = barStroke,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = barColor,
                        start = Offset(cx + gap, cy),
                        end = Offset(cx + span, cy),
                        strokeWidth = barStroke,
                        cap = StrokeCap.Round,
                    )
                    // Small perpendicular center ticks on inner wing tips
                    val tick = 4.dp.toPx()
                    drawLine(barColor, Offset(cx - gap, cy - tick), Offset(cx - gap, cy + tick), strokeWidth = barStroke * 0.7f)
                    drawLine(barColor, Offset(cx + gap, cy - tick), Offset(cx + gap, cy + tick), strokeWidth = barStroke * 0.7f)
                }
            } else {
                // Static reference fallback when device has no gravity/accelerometer sensor
                drawLine(
                    color = OpticalWhite.copy(alpha = 0.4f),
                    start = Offset(cx - span, cy),
                    end = Offset(cx - gap, cy),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = OpticalWhite.copy(alpha = 0.4f),
                    start = Offset(cx + gap, cy),
                    end = Offset(cx + span, cy),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Corner-bracket AF reticle (hidden in Manual Focus / AF OFF mode)
        if (showAfReticle) {
            val rx = afX * w
            val ry = afY * h
            val boxHalf = 28.dp.toPx() * 0.65f
            val arm = 8.dp.toPx()
            val afColor = when (afConfirmed) {
                true -> FocusGreen
                false -> TallyCrimson
                null -> OpticalWhite.copy(alpha = 0.85f)
            }
            val strokeW = 2.dp.toPx()
            val left = rx - boxHalf
            val right = rx + boxHalf
            val top = ry - boxHalf
            val bottom = ry + boxHalf

            drawLine(afColor, Offset(left, top), Offset(left + arm, top), strokeW, StrokeCap.Square)
            drawLine(afColor, Offset(left, top), Offset(left, top + arm), strokeW, StrokeCap.Square)

            drawLine(afColor, Offset(right, top), Offset(right - arm, top), strokeW, StrokeCap.Square)
            drawLine(afColor, Offset(right, top), Offset(right, top + arm), strokeW, StrokeCap.Square)

            drawLine(afColor, Offset(left, bottom), Offset(left + arm, bottom), strokeW, StrokeCap.Square)
            drawLine(afColor, Offset(left, bottom), Offset(left, bottom - arm), strokeW, StrokeCap.Square)

            drawLine(afColor, Offset(right, bottom), Offset(right - arm, bottom), strokeW, StrokeCap.Square)
            drawLine(afColor, Offset(right, bottom), Offset(right, bottom - arm), strokeW, StrokeCap.Square)
        }
    }
}

@Composable
fun SectionHeaderRow(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = OpticalWhite,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = EtchedSilver,
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun TactileDeckCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ControlHousing.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Box(modifier = Modifier.padding(14.dp)) {
            content()
        }
    }
}

/**
 * Compact EOS RP battery pill with a subtle pulsing crimson alert when <= 15%.
 */
@Composable
fun BatteryStatusPill(
    percent: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val isLow = percent <= 15
    val pulseAlpha = if (isLow) {
        val transition = rememberInfiniteTransition(label = "battery_low_pulse")
        val anim by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "battery_low_alpha",
        )
        anim
    } else {
        1f
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (isLow) TallyCrimson.copy(alpha = 0.16f * pulseAlpha) else DeepGlassScrim,
        border = BorderStroke(
            width = 1.dp,
            color = if (isLow) TallyCrimson.copy(alpha = 0.55f + 0.45f * pulseAlpha) else HairlineBorder,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (compact) 6.dp else 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = if (isLow) Icons.Rounded.BatteryAlert else Icons.Rounded.BatteryChargingFull,
                contentDescription = if (isLow) "Low camera battery" else "Camera battery",
                tint = if (isLow) TallyCrimson else FocusGreen,
                modifier = Modifier.size(if (compact) 12.dp else 13.dp),
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isLow) FontWeight.Bold else FontWeight.Medium,
                color = if (isLow) TallyCrimson else OpticalWhite,
            )
        }
    }
}

