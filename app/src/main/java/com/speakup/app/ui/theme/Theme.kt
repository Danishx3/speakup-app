package com.speakup.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = CalmBlue40,
    onPrimary = Color.White,
    primaryContainer = CalmBlueContainerLight,
    onPrimaryContainer = CalmBlueDark,
    secondary = WarmOrange40,
    onSecondary = Color.White,
    secondaryContainer = WarmOrangeContainerLight,
    onSecondaryContainer = Color(0xFF7C2D12),
    tertiary = Color(0xFF0D9488),
    onTertiary = Color.White,
    background = SurfaceLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceCardLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceMutedLight,
    error = GentleAmberOnLight,
    errorContainer = GentleAmberLight,
    onErrorContainer = GentleAmberOnLight
)

private val DarkColorScheme = darkColorScheme(
    primary = CalmBlue80,
    onPrimary = CalmBlueDark,
    primaryContainer = CalmBlueContainerDark,
    onPrimaryContainer = CalmBlueContainerLight,
    secondary = WarmOrange80,
    onSecondary = Color(0xFF431407),
    secondaryContainer = WarmOrangeContainerDark,
    onSecondaryContainer = WarmOrangeContainerLight,
    tertiary = Color(0xFF5EEAD4),
    onTertiary = Color(0xFF042F2E),
    background = SurfaceDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceCardDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceMutedDark,
    error = GentleAmberOnDark,
    errorContainer = GentleAmberDark,
    onErrorContainer = GentleAmberOnDark
)

@Composable
fun SpeakUpTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SpeakUpTypography,
        content = content
    )
}
