package com.masu.campus.ui.theme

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

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0F172A),
    secondary = Color(0xFF34D399),
    tertiary = Color(0xFFA78BFA),
    background = AppPalette.Dark.containerBg,
    surface = AppPalette.Dark.cardBg,
    surfaceVariant = AppPalette.Dark.elevatedBg,
    onBackground = AppPalette.Dark.titleText,
    onSurface = AppPalette.Dark.titleText,
    onSurfaceVariant = AppPalette.Dark.descText,
    outline = AppPalette.Dark.divider
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color.White,
    secondary = Color(0xFF10B981),
    tertiary = Color(0xFF8B5CF6),
    background = AppPalette.Light.containerBg,
    surface = AppPalette.Light.cardBg,
    surfaceVariant = AppPalette.Light.elevatedBg,
    onBackground = AppPalette.Light.titleText,
    onSurface = AppPalette.Light.titleText,
    onSurfaceVariant = AppPalette.Light.descText,
    outline = AppPalette.Light.divider
)

@Composable
fun AppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
