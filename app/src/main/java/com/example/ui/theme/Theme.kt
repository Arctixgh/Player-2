package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

private val PrismGlassDarkColorScheme = darkColorScheme(
    primary = DarkPrismPalette.accent,
    onPrimary = DarkPrismPalette.onAccent,
    primaryContainer = DarkPrismPalette.accentSoft,
    onPrimaryContainer = DarkPrismPalette.accentBright,
    secondary = DarkPrismPalette.mint,
    onSecondary = Color(0xFF031810),
    secondaryContainer = DarkPrismPalette.bgElevated,
    onSecondaryContainer = DarkPrismPalette.textPrimary,
    tertiary = DarkPrismPalette.magenta,
    onTertiary = Color.White,
    background = DarkPrismPalette.bgPrimary,
    onBackground = DarkPrismPalette.textPrimary,
    surface = DarkPrismPalette.bgSecondary,
    onSurface = DarkPrismPalette.textPrimary,
    surfaceVariant = DarkPrismPalette.bgElevated,
    onSurfaceVariant = DarkPrismPalette.textSecondary,
    outline = DarkPrismPalette.glassBorderTop,
    outlineVariant = DarkPrismPalette.glassBorderBottom
)

private val PrismGlassLightColorScheme = lightColorScheme(
    primary = LightPrismPalette.accent,
    onPrimary = LightPrismPalette.onAccent,
    primaryContainer = LightPrismPalette.accentSoft,
    onPrimaryContainer = LightPrismPalette.accentBright,
    secondary = LightPrismPalette.mint,
    onSecondary = Color.White,
    secondaryContainer = LightPrismPalette.bgElevated,
    onSecondaryContainer = LightPrismPalette.textPrimary,
    tertiary = LightPrismPalette.magenta,
    onTertiary = Color.White,
    background = LightPrismPalette.bgPrimary,
    onBackground = LightPrismPalette.textPrimary,
    surface = LightPrismPalette.bgSecondary,
    onSurface = LightPrismPalette.textPrimary,
    surfaceVariant = LightPrismPalette.bgElevated,
    onSurfaceVariant = LightPrismPalette.textSecondary,
    outline = LightPrismPalette.glassBorderTop,
    outlineVariant = LightPrismPalette.glassBorderBottom
)

@Composable
fun isPrismDarkTheme(themeMode: AppThemeMode): Boolean {
    return when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
}

@Composable
fun ApexPlayerTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = isPrismDarkTheme(themeMode)
    val palette = if (isDark) DarkPrismPalette else LightPrismPalette
    val colorScheme = if (isDark) PrismGlassDarkColorScheme else PrismGlassLightColorScheme

    CompositionLocalProvider(LocalPrismColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    ApexPlayerTheme(
        themeMode = if (darkTheme) AppThemeMode.DARK else AppThemeMode.LIGHT,
        content = content
    )
}
