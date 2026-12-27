package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FieldMonitorColorScheme = darkColorScheme(
    primary = TallyCrimson,
    onPrimary = OpticalWhite,
    primaryContainer = TallyCrimsonDark,
    onPrimaryContainer = OpticalWhite,
    secondary = ExposureAmber,
    onSecondary = MatteObsidian,
    secondaryContainer = ExposureAmberSoft,
    onSecondaryContainer = ExposureAmber,
    tertiary = FocusGreen,
    onTertiary = MatteObsidian,
    tertiaryContainer = FocusGreenSoft,
    onTertiaryContainer = FocusGreen,
    background = MatteObsidian,
    onBackground = OpticalWhite,
    surface = AnodizedSurface,
    onSurface = OpticalWhite,
    surfaceVariant = MachinedDeck,
    onSurfaceVariant = EtchedSilver,
    surfaceContainerLowest = MatteObsidian,
    surfaceContainerLow = AnodizedSurface,
    surfaceContainer = MachinedDeck,
    surfaceContainerHigh = ControlHousing,
    surfaceContainerHighest = HairlineBorder,
    outline = HairlineBorder,
    outlineVariant = ColorTokens.SubtleDivider,
)

private object ColorTokens {
    val SubtleDivider = androidx.compose.ui.graphics.Color(0xFF23272E)
}

private val MonitorShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun RpTetherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FieldMonitorColorScheme,
        typography = MonitorTypography,
        shapes = MonitorShapes,
        content = content,
    )
}
