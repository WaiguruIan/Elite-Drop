package com.example.filedrop.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val LocalIsDarkMode = staticCompositionLocalOf { true }

private val EliteDropDarkColorScheme = darkColorScheme(
    primary = Color(0xFF00C6FF),
    onPrimary = Color(0xFF001F2E),
    primaryContainer = Color(0xFF003547),
    onPrimaryContainer = Color(0xFFB3E9FF),
    secondary = Color(0xFF00E5A0),
    onSecondary = Color(0xFF00201A),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1A1A1A),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2D0000)
)

private val EliteDropLightColorScheme = lightColorScheme(
    primary = Color(0xFF008080),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2F1),
    onPrimaryContainer = Color(0xFF004D40),
    secondary = Color(0xFF005F5F),
    onSecondary = Color.White,
    background = Color(0xFFF5F5F5),
    onBackground = Color(0xFF212121),
    surface = Color.White,
    onSurface = Color(0xFF212121),
    surfaceVariant = Color(0xFFEEEEEE),
    error = Color(0xFFB00020),
    onError = Color.White
)

@Composable
fun EliteDropTheme(
    isDarkMode: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (isDarkMode) EliteDropDarkColorScheme else EliteDropLightColorScheme
    
    // Smoothly animate the status bar and navigation bar colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (context as? android.app.Activity)?.window
            window?.let {
                val controller = androidx.core.view.WindowCompat.getInsetsController(it, view)
                it.statusBarColor = android.graphics.Color.TRANSPARENT
                it.navigationBarColor = android.graphics.Color.TRANSPARENT
                controller.isAppearanceLightStatusBars = !isDarkMode
                controller.isAppearanceLightNavigationBars = !isDarkMode
            }
        }
    }

    CompositionLocalProvider(LocalIsDarkMode provides isDarkMode) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
