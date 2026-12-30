package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SkyDiveDarkColorScheme = darkColorScheme(
    primary = SkyCyan,
    onPrimary = SkyVoid,
    primaryContainer = SkyCyanContainer,
    onPrimaryContainer = SkyCyan,
    secondary = SkyIris,
    onSecondary = SkyVoid,
    secondaryContainer = SkySurfaceHigh,
    onSecondaryContainer = SkyTextPrimary,
    tertiary = SkyAurora,
    onTertiary = SkyVoid,
    background = SkyVoid,
    onBackground = SkyTextPrimary,
    surface = SkyNight,
    onSurface = SkyTextPrimary,
    surfaceVariant = SkySurfaceVariant,
    onSurfaceVariant = SkyTextSecondary,
    surfaceContainerLowest = SkyVoid,
    surfaceContainerLow = SkyNight,
    surfaceContainer = SkySurface,
    surfaceContainerHigh = SkySurfaceVariant,
    surfaceContainerHighest = SkySurfaceHigh,
    outline = SkyOutline,
    outlineVariant = SkyOutlineSubtle,
    error = SkyError,
    onError = SkyVoid,
    errorContainer = SkyErrorContainer,
    onErrorContainer = SkyError,
)

private val SkyDiveShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun SkyDiveTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = SkyDiveDarkColorScheme,
        typography = AppTypography,
        shapes = SkyDiveShapes,
        content = content,
    )
}
