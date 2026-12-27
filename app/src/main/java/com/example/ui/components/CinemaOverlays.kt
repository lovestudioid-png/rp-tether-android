package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.cinema.AspectMatte
import com.example.cinema.ScopeMode
import com.example.ui.theme.DeepGlassScrim
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.ExposureAmber
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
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
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val containerAspect = if (h > 0f) w / h else 1.5f
        val targetRatio = aspectMatte.ratio

        var activeLeft = 0f
        var activeTop = 0f
        var activeRight = w
        var activeBottom = h

        if (targetRatio != null && targetRatio > 0f) {
            val matteColor = Color.Black.copy(alpha = matteOpacity.coerceIn(0.2f, 1f))
            val guideLine = OpticalWhite.copy(alpha = 0.55f)
            if (targetRatio > containerAspect) {
                // Letterbox top & bottom
                val innerH = w / targetRatio
                val barH = ((h - innerH) / 2f).coerceAtLeast(0f)
                activeTop = barH
                activeBottom = h - barH
                drawRect(matteColor, Offset(0f, 0f), Size(w, barH))
                drawRect(matteColor, Offset(0f, h - barH), Size(w, barH))
                drawLine(guideLine, Offset(0f, barH), Offset(w, barH), strokeWidth = 1.2f)
                drawLine(guideLine, Offset(0f, h - barH), Offset(w, h - barH), strokeWidth = 1.2f)
            } else if (targetRatio < containerAspect) {
                // Pillarbox left & right
                val innerW = h * targetRatio
                val barW = ((w - innerW) / 2f).coerceAtLeast(0f)
                activeLeft = barW
                activeRight = w - barW
                drawRect(matteColor, Offset(0f, 0f), Size(barW, h))
                drawRect(matteColor, Offset(w - barW, 0f), Size(barW, h))
                drawLine(guideLine, Offset(barW, 0f), Offset(barW, h), strokeWidth = 1.2f)
                drawLine(guideLine, Offset(w - barW, 0f), Offset(w - barW, h), strokeWidth = 1.2f)
            }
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
}

/**
 * Floating real-time cinema scope card rendering Luma Waveform, RGB Parade, or Vectorscope.
 */
@Composable
fun CinemaScopeCard(
    scopeMode: ScopeMode,
    scopeBitmap: Bitmap?,
    modifier: Modifier = Modifier,
) {
    if (scopeMode == ScopeMode.NONE || scopeMode == ScopeMode.HISTOGRAM || scopeBitmap == null) return

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = DeepGlassScrim,
        border = BorderStroke(1.dp, HairlineBorder),
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = scopeMode.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = FocusGreen,
                )
                Text(
                    text = when (scopeMode) {
                        ScopeMode.WAVEFORM -> "0–100 IRE"
                        ScopeMode.PARADE -> "R / G / B"
                        ScopeMode.VECTORSCOPE -> "Cb/Cr"
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = EtchedSilver,
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = scopeBitmap.asImageBitmap(),
                    contentDescription = "${scopeMode.label} Scope",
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
