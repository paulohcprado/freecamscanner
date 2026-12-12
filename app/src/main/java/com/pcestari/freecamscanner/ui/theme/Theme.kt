package com.pcestari.freecamscanner.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = CobaltOnPrimary,
    primaryContainer = CobaltContainer,
    onPrimaryContainer = CobaltOnContainer,
    secondary = EmeraldSecondary,
    onSecondary = EmeraldOnSecondary,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldOnContainer,
    tertiary = EmeraldSecondary,
    background = PaperBackground,
    onBackground = InkPrimary,
    surface = PureSurface,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = PureSurface,
    surfaceContainerLow = PureSurface,
    surfaceContainer = SurfaceVariantLight,
    surfaceContainerHigh = SurfaceVariantLight,
    surfaceContainerHighest = SubtleOutline,
    outline = OutlineStrongLight,
    outlineVariant = SubtleOutline,
    error = ErrorRed,
)

private val DarkColors = darkColorScheme(
    primary = ElectricPrimary,
    onPrimary = ElectricOnPrimary,
    primaryContainer = ElectricContainer,
    onPrimaryContainer = ElectricOnContainer,
    secondary = EmeraldLight,
    onSecondary = EmeraldLightOn,
    secondaryContainer = EmeraldDarkContainer,
    onSecondaryContainer = EmeraldDarkOnContainer,
    tertiary = EmeraldLight,
    background = GraphiteBackground,
    onBackground = InkOnDark,
    surface = CardSurface,
    onSurface = InkOnDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = InkOnDarkSecondary,
    surfaceContainerLowest = GraphiteBackground,
    surfaceContainerLow = CardSurface,
    surfaceContainer = CardSurface,
    surfaceContainerHigh = SurfaceVariantDark,
    surfaceContainerHighest = SurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineDark,
    error = ErrorRedDark,
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FreeCamScannerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
