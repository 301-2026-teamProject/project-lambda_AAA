// Provides the Material 3 theme used by every Compose screen.
package com.example.lambda_aaa.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = Palette.ForestGreen,
    onPrimary = Color.White,
    primaryContainer = Palette.LightGreen,
    onPrimaryContainer = Palette.DarkForestGreen,
    secondary = Palette.DarkForestGreen,
    background = Palette.WarmBackground,
    surface = Color.White,              // cards stand out from the page
)

private val DarkColorScheme = darkColorScheme(
    primary = Palette.LightGreen,
    onPrimary = Palette.DarkForestGreen,
    primaryContainer = Palette.DarkForestGreen,
    onPrimaryContainer = Palette.LightGreen,
    secondary = Palette.LightGreen,
    background = DarkBackground,
    surface = Color(0xFF1A221D),        // slightly lighter than the background
)

/** Applies the application's Material 3 colors and typography. */
@Composable
fun CampsiteReservationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography(),
        content = content,
    )
}
