package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BoothDarkColorScheme = darkColorScheme(
    primary = DeckACyan,
    onPrimary = InkOnAccent,
    primaryContainer = DeckACyanDim,
    onPrimaryContainer = DeckACyanBright,
    secondary = DeckBAmber,
    onSecondary = InkOnAccent,
    secondaryContainer = DeckBAmberDim,
    onSecondaryContainer = DeckBAmberBright,
    tertiary = LedGreen,
    onTertiary = InkOnAccent,
    tertiaryContainer = LedGreenDim,
    onTertiaryContainer = LedGreen,
    background = VoidBase,
    onBackground = InkPrimary,
    surface = SurfaceDeck,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceStrip,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = VoidBase,
    surfaceContainerLow = SurfaceDeck,
    surfaceContainer = SurfaceStrip,
    surfaceContainerHigh = SurfaceControl,
    surfaceContainerHighest = SurfaceElevated,
    outline = BorderHairline,
    outlineVariant = BorderSubtle,
    error = LedRed,
    onError = InkPrimary,
    errorContainer = LedRedDim,
    onErrorContainer = LedRed,
)

private val ConsoleShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun InpulseDeckTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = BoothDarkColorScheme,
        typography = AppTypography,
        shapes = ConsoleShapes,
        content = content,
    )
}
