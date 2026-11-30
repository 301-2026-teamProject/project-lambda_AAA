package com.example.lambda_aaa.ui.theme   // keep your existing package line

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * True when the current theme is dark. Worked out from the theme's own background,
 * so it follows the dark mode toggle without needing the controller.
 */
private val isDarkTheme: Boolean
    @Composable @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
@ReadOnlyComposable
private fun themed(light: Color, dark: Color): Color = if (isDarkTheme) dark else light

/** Page background and the campsite icon. Bone-white in light mode. */
internal val Background: Color
    @Composable @ReadOnlyComposable
    get() = themed(light = Color(0xFFF3F0E9), dark = Color(0xFF151A17))

/** Headers. Muted black in light mode, soft white in dark mode. */
internal val HeaderColor: Color
    @Composable @ReadOnlyComposable
    get() = themed(light = Color(0xFF242823), dark = Color(0xFFE8EAE6))

/** Smaller text and icons. */
internal val SubText: Color
    @Composable @ReadOnlyComposable
    get() = themed(light = Color(0xFF6E716C), dark = Color(0xFFA3A8A2))

/** Borders. A muted version of the background. */
internal val BorderColor: Color
    @Composable @ReadOnlyComposable
    get() = themed(light = Color(0xFFDEDCD4), dark = Color(0xFF2E3530))

/** Filter boxes. A slightly greener version of the background. */
internal val FilterSelectColor: Color
    @Composable @ReadOnlyComposable
    get() = themed(light = Color(0xFFE1EADF), dark = Color(0xFF243329))

/** Other selected elements. Lighter in dark mode so it stays readable. */
internal val SelectColor: Color
    @Composable @ReadOnlyComposable
    get() = themed(light = Color(0xFF526B5A), dark = Color(0xFF8DB59A))

/** The big green add button. */
val AddGreen: Color
    @Composable @ReadOnlyComposable
    get() = themed(light = Color(0xFF315E43), dark = Color(0xFF3E7A56))