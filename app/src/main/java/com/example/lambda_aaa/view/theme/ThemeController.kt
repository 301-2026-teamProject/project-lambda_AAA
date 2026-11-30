package com.example.lambda_aaa.view.theme

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

class ThemeController(initialDark: Boolean = false) {
    var isDarkMode by mutableStateOf(initialDark)
        private set

    fun toggle() {
        isDarkMode = !isDarkMode
    }
}

// Lets any screen reach the controller without passing it through every function
val LocalThemeController = staticCompositionLocalOf<ThemeController> {
    error("ThemeController not provided")
}

@Composable
fun DarkModeToggle() {
    val controller = LocalThemeController.current
    IconButton(onClick = controller::toggle) {
        Icon(
            imageVector = if (controller.isDarkMode) Icons.Default.LightMode else Icons.Default.DarkMode,
            contentDescription = if (controller.isDarkMode) "Switch to light mode" else "Switch to dark mode"
        )
    }
}