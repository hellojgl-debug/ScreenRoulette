package com.hellojgl.screenroulette.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFE53935),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF7F1D1D),
    onPrimaryContainer = Color(0xFFFFDAD8),
    secondary = Color(0xFFFF6B6B),
    onSecondary = Color(0xFF2B0808),
    background = Color(0xFF09090B),
    onBackground = Color(0xFFF7F4F4),
    surface = Color(0xFF141416),
    onSurface = Color(0xFFF7F4F4),
    surfaceVariant = Color(0xFF242428),
    onSurfaceVariant = Color(0xFFD8D2D3),
    outline = Color(0xFF8C8586),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF176344),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7EBDD),
    onPrimaryContainer = Color(0xFF103D2A),
    secondary = Color(0xFF365D48),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE9DE),
    onSecondaryContainer = Color(0xFF193C29),
    background = Color(0xFFF7F8F4),
    onBackground = Color(0xFF17291F),
    surface = Color.White,
    onSurface = Color(0xFF17291F),
    surfaceVariant = Color(0xFFE6ECE6),
    onSurfaceVariant = Color(0xFF354A3C),
    outline = Color(0xFF64776A),
    error = Color(0xFFB3261E),
    onError = Color.White
)

@Composable
fun ScreenRouletteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) {
            DarkColorScheme
        } else {
            LightColorScheme
        },
        typography = Typography,
        content = content
    )
}
