// Defines the shared light and dark color palettes for the application.
package com.example.lambda_aaa.ui.theme

import androidx.compose.material3.ButtonColors
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable

// Raw palette: only Theme.kt should use these
internal object Palette {
    val ForestGreen = Color(0xFF246B45)
    val DarkForestGreen = Color(0xFF103D29)
    val LightGreen = Color(0xFF9BD3AE)
    val WarmBackground = Color(0xFFF8FAF7)
    val DarkBackground = Color(0xFF101512)
}

// The names screens already use, now following the theme
internal val ForestGreen: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary

internal val DarkForestGreen: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onPrimaryContainer

internal val LightGreen: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primaryContainer

internal val WarmBackground: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background

internal val DarkBackground: Color = Palette.DarkBackground
