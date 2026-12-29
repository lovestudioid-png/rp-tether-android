package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cinema.AspectMatte
import com.example.cinema.ScopeMode
import com.example.ui.theme.DeepGlassScrim
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.ExposureAmber
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson

/**
 * Draws cinema letterbox/pillarbox aspect ratio mattes (e.g., 2.39:1, 1.85:1, 16:9, 9:16)
 * and optional broadcast Action (90%) / Title (80%) safe zone guides.
 */
@Composable
fun CinemaFrameGuidesOverlay(
    aspectMatte: AspectMatte,
    matteOpacity: Float,
    showSafeZones: Boolean,
    splitCompareActive: Boolean,
    splitPosition: Float,
    modifier: Modifier = Modifier,
    showGuideLabel: Boolean = true,
) {
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val containerAspect = if (hPx > 0f) wPx / hPx else 1.5f
        val targetRatio = aspectMatte.ratio

        val (barWPx, barHPx) = if (targetRatio != null && targetRatio > 0f) {
            if (targetRatio > containerAspect + 0.005f) {
                val innerH = wPx / targetRatio
                0f to ((hPx - innerH) / 2f).coerceAtLeast(0f)
            } else if (targetRatio < containerAspect - 0.005f) {
                val innerW = hPx * targetRatio
                ((wPx - innerW) / 2f).coerceAtLeast(0f) to 0f
            } else {
                0f to 0f
            }
        } else {
            0f to 0f
        }

        val activeLeftDp = with(density) { barWPx.toDp() }
        val activeTopDp = with(density) { barHPx.toDp() }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cAspect = if (h > 0f) w / h else 1.5f

            var activeLeft = 0f
            var activeTop = 0f
            var activeRight = w
            var activeBottom = h

            if (targetRatio != null && targetRatio > 0f) {
                val clampedAlpha = matteOpacity.coerceIn(0f, 1f)
                val outlineOnly = clampedAlpha <= 0.01f
                val guideLine = if (outlineOnly) {
                    OpticalCyan.copy(alpha = 0.85f)
                } else {
                    OpticalWhite.copy(alpha = 0.62f)
                }
                val bracketColor = OpticalCyan.copy(alpha = 0.9f)

                if (targetRatio > cAspect + 0.005f) {
                    // Letterbox top & bottom
                    val innerH = w / targetRatio
                    val barH = ((h - innerH) / 2f).coerceAtLeast(0f)
                    activeTop = barH
                    activeBottom = h - barH
                    if (!outlineOnly) {
                        val matteColor = Color.Black.copy(alpha = clampedAlpha)
                        drawRect(matteColor, Offset(0f, 0f), Size(w, barH))
                        drawRect(matteColor, Offset(0f, h - barH), Size(w, barH))
                    }
                    drawLine(guideLine, Offset(0f, barH), Offset(w, barH), strokeWidth = 1.6f)
                    drawLine(guideLine, Offset(0f, h - barH), Offset(w, h - barH), strokeWidth = 1.6f)
                } else if (targetRatio < cAspect - 0.005f) {
                    // Pillarbox left & right
                    val innerW = h * targetRatio
                    val barW = ((w - innerW) / 2f).coerceAtLeast(0f)
                    activeLeft = barW
                    activeRight = w - barW
                    if (!outlineOnly) {
                        val matteColor = Color.Black.copy(alpha = clampedAlpha)
                        drawRect(matteColor, Offset(0f, 0f), Size(barW, h))
                        drawRect(matteColor, Offset(w - barW, 0f), Size(barW, h))
                    }
                    drawLine(guideLine, Offset(barW, 0f), Offset(barW, h), strokeWidth = 1.6f)
                    drawLine(guideLine, Offset(w - barW, 0f), Offset(w - barW, h), strokeWidth = 1.6f)
                } else {
                    // Feed already matches target aspect ratio — draw crisp perimeter guide
                    drawRect(
                        color = guideLine,
                        topLeft = Offset(1f, 1f),
                        size = Size((w - 2f).coerceAtLeast(0f), (h - 2f).coerceAtLeast(0f)),
                        style = Stroke(width = 1.8f),
                    )
                }

                // Cinema corner L-brackets anchored to the active aspect frame
                val aw = activeRight - activeLeft
                val ah = activeBottom - activeTop
                val tick = (minOf(aw, ah) * 0.06f).coerceIn(10f, 24f)
                val sw = 2.6f
                // Top-left
                drawLine(bracketColor, Offset(activeLeft, activeTop), Offset(activeLeft + tick, activeTop), strokeWidth = sw)
                drawLine(bracketColor, Offset(activeLeft, activeTop), Offset(activeLeft, activeTop + tick), strokeWidth = sw)
                // Top-right
                drawLine(bracketColor, Offset(activeRight - tick, activeTop), Offset(activeRight, activeTop), strokeWidth = sw)
                drawLine(bracketColor, Offset(activeRight, activeTop), Offset(activeRight, activeTop + tick), strokeWidth = sw)
                // Bottom-left
                drawLine(bracketColor, Offset(activeLeft, activeBottom - tick), Offset(activeLeft, activeBottom), strokeWidth = sw)
                drawLine(bracketColor, Offset(activeLeft, activeBottom), Offset(activeLeft + tick, activeBottom), strokeWidth = sw)
                // Bottom-right
                drawLine(bracketColor, Offset(activeRight - tick, activeBottom), Offset(activeRight, activeBottom), strokeWidth = sw)
                drawLine(bracketColor, Offset(activeRight, activeBottom - tick), Offset(activeRight, activeBottom), strokeWidth = sw)
            }

            if (showSafeZones) {
                val aw = activeRight - activeLeft
                val ah = activeBottom - activeTop
                // 90% Action Safe
                drawRect(
                    color = OpticalCyan.copy(alpha = 0.45f),
                    topLeft = Offset(activeLeft + aw * 0.05f, activeTop + ah * 0.05f),
                    size = Size(aw * 0.9f, ah * 0.9f),
                    style = Stroke(width = 1.3f),
                )
                // 80% Title Safe
                drawRect(
                    color = ExposureAmber.copy(alpha = 0.45f),
                    topLeft = Offset(activeLeft + aw * 0.1f, activeTop + ah * 0.1f),
                    size = Size(aw * 0.8f, ah * 0.8f),
                    style = Stroke(width = 1.2f),
                )
            }

            if (splitCompareActive) {
                val sx = w * splitPosition.coerceIn(0.05f, 0.95f)
                drawLine(
                    color = OpticalWhite.copy(alpha = 0.9f),
                    start = Offset(sx, 0f),
                    end = Offset(sx, h),
                    strokeWidth = 2.5f,
                )
                drawCircle(
                    color = OpticalWhite,
                    radius = 7f,
                    center = Offset(sx, h * 0.5f),
                )
            }
        }

        if (showGuideLabel && aspectMatte != AspectMatte.NONE) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = activeLeftDp + 8.dp, top = activeTopDp + 8.dp),
                shape = RoundedCornerShape(4.dp),
                color = Color.Black.copy(alpha = 0.62f),
                border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.6f)),
            ) {
                Text(
                    text = aspectMatte.label,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    color = OpticalCyan,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
    }
}

/**
 * Floating real-time cinema scope card rendering Luma Waveform, RGB Parade, or Vectorscope.
 */
@Composable
fun CinemaScopeCard(
    scopeMode: ScopeMode,
    scopeSize: com.example.cinema.ScopeSize,
    scopeBitmap: Bitmap?,
    modifier: Modifier = Modifier,
    onCycleSize: (() -> Unit)? = null,
) {
    if (scopeMode == ScopeMode.NONE || scopeMode == ScopeMode.HISTOGRAM || scopeBitmap == null) return
    val chartHeight = if (scopeMode == ScopeMode.VECTORSCOPE) {
        (scopeSize.vectorDp - 24).coerceAtLeast(80).dp
    } else {
        scopeSize.waveHeightDp.dp
    }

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
                        text = scopeMode.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = FocusGreen,
                    )
                    Text(
                        text = when (scopeMode) {
                            ScopeMode.WAVEFORM -> "0–100 IRE"
                            ScopeMode.PARADE -> "R/G/B"
                            ScopeMode.VECTORSCOPE -> "Cb/Cr"
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = EtchedSilver,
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(chartHeight)
                    .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = scopeBitmap.asImageBitmap(),
                    contentDescription = "${scopeMode.label} Scope (${scopeSize.label})",
                    contentScale = if (scopeMode == ScopeMode.VECTORSCOPE) ContentScale.Fit else ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * Compact False Color IRE color legend displayed inside the viewfinder when False Color is enabled.
 */
@Composable
fun FalseColorLegendBar(modifier: Modifier = Modifier) {
    val swatches = listOf(
        Color(120, 0, 190) to "<5",
        Color(30, 80, 220) to "18",
        Color(34, 197, 94) to "42",
        Color(244, 114, 182) to "58",
        Color(245, 158, 11) to "85",
        Color(230, 57, 70) to "95+",
    )
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = DeepGlassScrim,
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("IRE", style = MaterialTheme.typography.labelSmall, color = EtchedSilver)
            swatches.forEach { (color, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 8.dp, height = 8.dp)
                            .background(color, RoundedCornerShape(2.dp))
                    )
                    Text(label, style = MaterialTheme.typography.labelSmall, color = OpticalWhite)
                }
            }
        }
    }
}

@Composable
fun SplitCompareBadge(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(DeepGlassScrim, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("RAW", style = MaterialTheme.typography.labelSmall, color = EtchedSilver)
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(10.dp)
                .background(HairlineBorder)
        )
        Text("LUT", style = MaterialTheme.typography.labelSmall, color = TallyCrimson)
    }
}
