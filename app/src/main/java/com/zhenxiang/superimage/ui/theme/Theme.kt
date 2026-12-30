package com.zhenxiang.superimage.ui.theme

import android.app.Activity
import android.graphics.Color
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColors = lightColorScheme(
    primary = ComposeColor(0xFF7C4A2D),
    onPrimary = ComposeColor(0xFFFFFFFF),
    primaryContainer = ComposeColor(0xFFF3DFC8),
    onPrimaryContainer = ComposeColor(0xFF33291F),
    secondary = ComposeColor(0xFF6B625A),
    onSecondary = ComposeColor(0xFFFFFFFF),
    secondaryContainer = ComposeColor(0xFFF6E3D3),
    onSecondaryContainer = ComposeColor(0xFF33291F),
    tertiary = ComposeColor(0xFF625D66),
    onTertiary = ComposeColor(0xFFFFFFFF),
    tertiaryContainer = ComposeColor(0xFFE9E2F2),
    onTertiaryContainer = ComposeColor(0xFF2E2A33),
    error = md_theme_light_error,
    onError = md_theme_light_onError,
    errorContainer = md_theme_light_errorContainer,
    onErrorContainer = md_theme_light_onErrorContainer,
    outline = ComposeColor(0xFF93877D),
    background = ComposeColor(0xFFFBF4EC),
    onBackground = ComposeColor(0xFF2B2622),
    surface = ComposeColor(0xFFFFFBF5),
    onSurface = ComposeColor(0xFF2B2622),
    surfaceVariant = ComposeColor(0xFFF1E4D6),
    onSurfaceVariant = ComposeColor(0xFF5F564F),
    inverseSurface = ComposeColor(0xFF38302B),
    inverseOnSurface = ComposeColor(0xFFF3EDE7),
    inversePrimary = md_theme_light_inversePrimary,
    surfaceTint = ComposeColor(0xFF7C4A2D),
    outlineVariant = md_theme_light_outlineVariant,
    scrim = md_theme_light_scrim,
)


private val DarkColors = darkColorScheme(
    primary = ComposeColor(0xFFD9A679),
    onPrimary = ComposeColor(0xFF382A20),
    primaryContainer = ComposeColor(0xFF5A3A22),
    onPrimaryContainer = ComposeColor(0xFFF3DFC8),
    secondary = ComposeColor(0xFFCFC4BB),
    onSecondary = ComposeColor(0xFF38302B),
    secondaryContainer = ComposeColor(0xFF463E3B),
    onSecondaryContainer = ComposeColor(0xFFF6E3D3),
    tertiary = ComposeColor(0xFFC9C2D1),
    onTertiary = ComposeColor(0xFF2E2A33),
    tertiaryContainer = ComposeColor(0xFF403B47),
    onTertiaryContainer = ComposeColor(0xFFE9E2F2),
    error = md_theme_dark_error,
    onError = md_theme_dark_onError,
    errorContainer = md_theme_dark_errorContainer,
    onErrorContainer = md_theme_dark_onErrorContainer,
    outline = ComposeColor(0xFF9A8D83),
    background = ComposeColor(0xFF201612),
    onBackground = ComposeColor(0xFFEDE6DE),
    surface = ComposeColor(0xFF2C2019),
    onSurface = ComposeColor(0xFFEDE6DE),
    surfaceVariant = ComposeColor(0xFF3E2E24),
    onSurfaceVariant = ComposeColor(0xFFCFC4BB),
    inverseSurface = ComposeColor(0xFFEDE6DE),
    inverseOnSurface = ComposeColor(0xFF38302B),
    inversePrimary = md_theme_dark_inversePrimary,
    surfaceTint = ComposeColor(0xFFD9A679),
    outlineVariant = md_theme_dark_outlineVariant,
    scrim = md_theme_dark_scrim,
)

@Composable
fun MonoTheme(
    lightMode: Boolean = !isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colors = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (lightMode) dynamicLightColorScheme(context)
        else dynamicDarkColorScheme(context)
    } else if (lightMode) {
        LightColors
    } else {
        DarkColors
    }

    val view = LocalView.current
    val activity = view.context as? Activity
    activity?.let {
        val window = it.window
        if (!view.isInEditMode) {
            SideEffect {
                window.statusBarColor = Color.TRANSPARENT
                window.navigationBarColor = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && lightMode) Color.BLACK else Color.TRANSPARENT
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = lightMode
                    isAppearanceLightNavigationBars = lightMode
                }
            }
        }
    }


    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes,
        content = content,
        typography = Typography
    )
}