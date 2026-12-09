package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AetherLightColorScheme = lightColorScheme(
    primary = AetherPalette.PurplePrimary,
    onPrimary = AetherPalette.PillActiveText,
    primaryContainer = AetherPalette.PurpleTint,
    onPrimaryContainer = AetherPalette.PurplePrimary,
    secondary = AetherPalette.TextSecondary,
    onSecondary = AetherPalette.SurfaceCard,
    secondaryContainer = AetherPalette.SurfaceRaised,
    onSecondaryContainer = AetherPalette.TextPrimary,
    tertiary = AetherPalette.RunningGreen,
    onTertiary = AetherPalette.SurfaceCard,
    background = AetherPalette.Background,
    onBackground = AetherPalette.TextPrimary,
    surface = AetherPalette.SurfaceCard,
    onSurface = AetherPalette.TextPrimary,
    surfaceVariant = AetherPalette.SurfaceRaised,
    onSurfaceVariant = AetherPalette.TextSecondary,
    outline = AetherPalette.HairlineBorder,
    outlineVariant = AetherPalette.HairlineSubtle,
    error = AetherPalette.AlarmP1Critical,
    onError = AetherPalette.SurfaceCard,
    errorContainer = AetherPalette.AlarmP1Tint,
    onErrorContainer = AetherPalette.AlarmP1Text
)

val AetherShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun AetherBmsTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AetherLightColorScheme,
        typography = AetherTypography,
        shapes = AetherShapes,
        content = content
    )
}
