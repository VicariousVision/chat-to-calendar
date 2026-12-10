package com.vicariousvision.chattocalendar.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Fallback palette for Android 8–11 (no Material You). Generated from seed #1B6B4F.
private val Light = lightColorScheme(
    primary = Color(0xFF1B6B4F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA6F2CF),
    onPrimaryContainer = Color(0xFF002115),
    secondary = Color(0xFF4C6358),
    secondaryContainer = Color(0xFFCEE9DA),
    tertiary = Color(0xFF3E6374),
    tertiaryContainer = Color(0xFFC2E8FC),
    background = Color(0xFFF5FBF6),
    surface = Color(0xFFF5FBF6),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8AD6B4),
    onPrimary = Color(0xFF003826),
    primaryContainer = Color(0xFF00513A),
    onPrimaryContainer = Color(0xFFA6F2CF),
    secondary = Color(0xFFB3CCBF),
    secondaryContainer = Color(0xFF354B40),
    tertiary = Color(0xFFA6CCE0),
    tertiaryContainer = Color(0xFF254B5C),
    background = Color(0xFF0F1512),
    surface = Color(0xFF0F1512),
)

/** Material 3 with dynamic color (wallpaper-based) on Android 12+, dark mode aware. */
@Composable
fun ChatToCalendarTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        darkTheme -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = colors, content = content)
}
