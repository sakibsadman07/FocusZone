package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val FocusZoneDarkScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = TextPrimary,
    primaryContainer = ElectricBlueDeep,
    onPrimaryContainer = TextPrimary,
    secondary = CyanAccent,
    onSecondary = ObsidianDeep,
    secondaryContainer = ElevatedSurface,
    onSecondaryContainer = TextPrimary,
    tertiary = EmeraldSuccess,
    onTertiary = ObsidianDeep,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CardSurface,
    onSurface = TextPrimary,
    surfaceVariant = ElevatedSurface,
    onSurfaceVariant = TextSecondary,
    outline = SurfaceStroke,
    error = CrimsonViolation,
    onError = TextPrimary
)

private val FocusZoneShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun FocusZoneTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FocusZoneDarkScheme,
        typography = Typography,
        shapes = FocusZoneShapes,
        content = content
    )
}
