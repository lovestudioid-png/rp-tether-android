package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.EtchedSilver
import com.example.ui.theme.FocusGreen
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.OpticalWhite
import com.example.ui.theme.TallyCrimson
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * Cinema field-monitor boot screen with an animated 8-blade optical aperture iris,
 * rotating lens calibration ring, viewfinder corner brackets, and staggered wordmark reveal.
 * Tap anywhere to skip immediately.
 */
@Composable
fun LaunchSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ringRotation = remember { Animatable(-48f) }
    val apertureOpen = remember { Animatable(0.18f) }
    val bracketsLock = remember { Animatable(0f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val wordmarkOffsetY = remember { Animatable(18f) }
    val ruleProgress = remember { Animatable(0f) }
    val bootProgress = remember { Animatable(0f) }

    val pulseTransition = rememberInfiniteTransition(label = "tally_pulse")
    val tallyAlpha by pulseTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "tally_alpha",
    )

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        val ringJob = launch {
            ringRotation.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
            )
        }
        val apertureJob = launch {
            apertureOpen.animateTo(
                targetValue = 0.88f,
                animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            )
            apertureOpen.animateTo(
                targetValue = 0.62f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            )
        }
        val bracketJob = launch {
            delay(140L)
            bracketsLock.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
            )
        }
        val titleJob = launch {
            delay(260L)
            launch {
                wordmarkAlpha.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
            }
            launch {
                wordmarkOffsetY.animateTo(0f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
            }
            delay(180L)
            ruleProgress.animateTo(1f, tween(durationMillis = 450, easing = FastOutSlowInEasing))
        }
        val barJob = launch {
            bootProgress.animateTo(1f, tween(durationMillis = 1480, easing = LinearEasing))
        }
        ringJob.join()
        apertureJob.join()
        bracketJob.join()
        titleJob.join()
        barJob.join()
        delay(180L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(tween(durationMillis = 360, easing = FastOutSlowInEasing)) +
            scaleOut(targetScale = 1.04f, animationSpec = tween(360, easing = FastOutSlowInEasing)),
        modifier = modifier,
    ) {
        val statusText = when {
            bootProgress.value < 0.30f -> "OPTICS INIT"
            bootProgress.value < 0.62f -> "USB-C PTP BUS"
            bootProgress.value < 0.88f -> "SCOPES • LUT • IMU"
            else -> "READY"
        }
        val statusColor = if (bootProgress.value >= 0.88f) FocusGreen else OpticalCyan

        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("launch_splash_overlay")
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF171B22), Color(0xFF0A0C10), Color(0xFF050608)),
                        radius = 900f,
                    ),
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onFinished,
                ),
            contentAlignment = Alignment.Center,
        ) {
            // Subtle outer cinema frame registration brackets around the full viewport
            Canvas(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                val lock = bracketsLock.value
                val inset = (1f - lock) * 34f
                val corner = 24.dp.toPx()
                val stroke = 1.6.dp.toPx()
                val c = HairlineBorder.copy(alpha = 0.25f + 0.5f * lock)

                // Top-left
                drawLine(c, Offset(inset, inset), Offset(inset + corner, inset), strokeWidth = stroke)
                drawLine(c, Offset(inset, inset), Offset(inset, inset + corner), strokeWidth = stroke)
                // Top-right
                drawLine(c, Offset(size.width - inset - corner, inset), Offset(size.width - inset, inset), strokeWidth = stroke)
                drawLine(c, Offset(size.width - inset, inset), Offset(size.width - inset, inset + corner), strokeWidth = stroke)
                // Bottom-left
                drawLine(c, Offset(inset, size.height - inset - corner), Offset(inset, size.height - inset), strokeWidth = stroke)
                drawLine(c, Offset(inset, size.height - inset), Offset(inset + corner, size.height - inset), strokeWidth = stroke)
                // Bottom-right
                drawLine(c, Offset(size.width - inset - corner, size.height - inset), Offset(size.width - inset, size.height - inset), strokeWidth = stroke)
                drawLine(c, Offset(size.width - inset, size.height - inset - corner), Offset(size.width - inset, size.height - inset), strokeWidth = stroke)
            }

            // Landscape hero lockup: Optical iris emblem + crisp field-monitor wordmark side-by-side
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                modifier = Modifier.padding(horizontal = 32.dp),
            ) {
                OpticalApertureEmblem(
                    ringRotationDeg = ringRotation.value,
                    apertureOpen = apertureOpen.value,
                    bracketLock = bracketsLock.value,
                    tallyAlpha = tallyAlpha,
                    modifier = Modifier.size(124.dp),
                )

                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier.graphicsLayer {
                        alpha = wordmarkAlpha.value
                        translationY = wordmarkOffsetY.value
                    },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .graphicsLayer { alpha = tallyAlpha }
                                .background(TallyCrimson, RoundedCornerShape(50)),
                        )
                        Text(
                            text = "FIELD MONITOR",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 2.4.sp,
                            color = EtchedSilver,
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "RP TETHER",
                        fontFamily = InterFontFamily,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 4.sp,
                        color = OpticalWhite,
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Sweeping crimson rule
                    Box(
                        modifier = Modifier
                            .width(236.dp)
                            .height(2.dp)
                            .background(HairlineBorder.copy(alpha = 0.45f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(ruleProgress.value.coerceIn(0f, 1f))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(TallyCrimson, OpticalCyan),
                                    ),
                                ),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "CANON EOS  •  USB-C LIVE VIEW",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 1.6.sp,
                        color = EtchedSilver.copy(alpha = 0.8f),
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Calibrated boot progress strip
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .width(236.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xFF1E222A)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(bootProgress.value.coerceIn(0f, 1f))
                                    .clip(RoundedCornerShape(50))
                                    .background(statusColor),
                            )
                        }
                        Row(
                            modifier = Modifier.width(236.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = statusText,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                letterSpacing = 1.2.sp,
                                color = statusColor,
                            )
                            Text(
                                text = "${(bootProgress.value * 100).toInt()}%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                color = EtchedSilver,
                            )
                        }
                    }
                }
            }

            Text(
                text = "TAP TO SKIP",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                letterSpacing = 1.6.sp,
                color = EtchedSilver.copy(alpha = 0.42f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .alpha(wordmarkAlpha.value),
            )
        }
    }
}

@Composable
private fun OpticalApertureEmblem(
    ringRotationDeg: Float,
    apertureOpen: Float,
    bracketLock: Float,
    tallyAlpha: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val center = Offset(cx, cy)
        val outerR = size.minDimension * 0.47f
        val midR = size.minDimension * 0.37f
        val irisR = size.minDimension * (0.11f + 0.14f * apertureOpen.coerceIn(0f, 1f))

        // Subtle optical lens coating halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    OpticalCyan.copy(alpha = 0.22f),
                    TallyCrimson.copy(alpha = 0.08f),
                    Color.Transparent,
                ),
                center = center,
                radius = outerR * 1.15f,
            ),
            radius = outerR * 1.15f,
            center = center,
        )

        // Outer machined housing ring
        drawCircle(
            color = Color(0xFF0E1116),
            radius = outerR,
            center = center,
        )
        drawCircle(
            color = HairlineBorder,
            radius = outerR,
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )

        // Rotating lens degree tick ring
        rotate(degrees = ringRotationDeg, pivot = center) {
            val tickCount = 24
            for (i in 0 until tickCount) {
                val angleRad = Math.toRadians(i * (360.0 / tickCount))
                val isMajor = i % 6 == 0
                val inner = if (isMajor) midR + 2f else midR + 6f
                val outer = outerR - 5f
                val start = Offset(
                    x = cx + (cos(angleRad) * inner).toFloat(),
                    y = cy + (sin(angleRad) * inner).toFloat(),
                )
                val end = Offset(
                    x = cx + (cos(angleRad) * outer).toFloat(),
                    y = cy + (sin(angleRad) * outer).toFloat(),
                )
                drawLine(
                    color = if (i == 0) TallyCrimson else if (isMajor) OpticalWhite.copy(alpha = 0.85f) else EtchedSilver.copy(alpha = 0.35f),
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            // Top cyan arc accent
            drawArc(
                color = OpticalCyan.copy(alpha = 0.8f),
                startAngle = -55f,
                sweepAngle = 42f,
                useCenter = false,
                topLeft = Offset(cx - outerR + 1.dp.toPx(), cy - outerR + 1.dp.toPx()),
                size = Size((outerR - 1.dp.toPx()) * 2f, (outerR - 1.dp.toPx()) * 2f),
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        // Inner glass rim
        drawCircle(
            color = Color(0xFF090B0E),
            radius = midR,
            center = center,
        )

        // 8-blade stylized aperture diaphragm
        val blades = 8
        val bladeSpin = -ringRotationDeg * 0.65f + (1f - apertureOpen) * 28f
        rotate(degrees = bladeSpin, pivot = center) {
            for (i in 0 until blades) {
                val a0 = Math.toRadians(i * (360.0 / blades))
                val a1 = Math.toRadians((i + 1.15) * (360.0 / blades))
                val aInner = Math.toRadians((i + 0.55) * (360.0 / blades))
                val path = Path().apply {
                    moveTo(cx + (cos(a0) * midR).toFloat(), cy + (sin(a0) * midR).toFloat())
                    lineTo(cx + (cos(a1) * midR).toFloat(), cy + (sin(a1) * midR).toFloat())
                    lineTo(cx + (cos(aInner) * irisR).toFloat(), cy + (sin(aInner) * irisR).toFloat())
                    close()
                }
                drawPath(
                    path = path,
                    color = if (i % 2 == 0) Color(0xFF1F242D) else Color(0xFF171B22),
                )
                drawPath(
                    path = path,
                    color = EtchedSilver.copy(alpha = 0.28f),
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }

        // Center optical glass reflection + crimson tally dot
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF1B3A46), Color(0xFF0B1116)),
                center = Offset(cx - irisR * 0.25f, cy - irisR * 0.25f),
                radius = irisR * 1.4f,
            ),
            radius = irisR * 0.85f,
            center = center,
        )
        drawCircle(
            color = TallyCrimson.copy(alpha = tallyAlpha),
            radius = (4.5.dp.toPx()) * (0.75f + 0.25f * bracketLock),
            center = center,
        )

        // Subtle focus-target corner ticks around center element
        val lockOffset = (1f - bracketLock) * 14f
        val r = outerR + 6.dp.toPx() + lockOffset
        drawRoundRect(
            color = OpticalWhite.copy(alpha = 0.16f * bracketLock),
            topLeft = Offset(cx - r * 0.28f, cy - r * 0.28f),
            size = Size(r * 0.56f, r * 0.56f),
            cornerRadius = CornerRadius(4f, 4f),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}
