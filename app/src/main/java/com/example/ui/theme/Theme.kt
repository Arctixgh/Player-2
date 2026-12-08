package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val PrismDarkColorScheme = darkColorScheme(
    primary = DarkPrismColors.accent,
    onPrimary = DarkPrismColors.onAccent,
    primaryContainer = DarkPrismColors.accentSoft,
    onPrimaryContainer = DarkPrismColors.accent,
    secondary = DarkPrismColors.success,
    onSecondary = DarkPrismColors.onAccent,
    secondaryContainer = DarkPrismColors.successSoft,
    onSecondaryContainer = DarkPrismColors.success,
    tertiary = DarkPrismColors.warning,
    onTertiary = DarkPrismColors.onAccent,
    tertiaryContainer = DarkPrismColors.warningSoft,
    onTertiaryContainer = DarkPrismColors.warning,
    background = DarkPrismColors.background,
    onBackground = DarkPrismColors.textPrimary,
    surface = DarkPrismColors.surface,
    onSurface = DarkPrismColors.textPrimary,
    surfaceVariant = DarkPrismColors.surfaceSubtle,
    onSurfaceVariant = DarkPrismColors.textSecondary,
    surfaceContainerLowest = DarkPrismColors.background,
    surfaceContainerLow = DarkPrismColors.surfaceSubtle,
    surfaceContainer = DarkPrismColors.surface,
    surfaceContainerHigh = DarkPrismColors.surfaceElevated,
    surfaceContainerHighest = DarkPrismColors.surfaceContainer,
    outline = DarkPrismColors.border,
    outlineVariant = DarkPrismColors.borderSubtle,
    error = DarkPrismColors.danger,
    onError = DarkPrismColors.onAccent,
    errorContainer = DarkPrismColors.dangerSoft,
    onErrorContainer = DarkPrismColors.danger
)

private val PrismLightColorScheme = lightColorScheme(
    primary = LightPrismColors.accent,
    onPrimary = LightPrismColors.onAccent,
    primaryContainer = LightPrismColors.accentSoft,
    onPrimaryContainer = LightPrismColors.accent,
    secondary = LightPrismColors.success,
    onSecondary = LightPrismColors.onAccent,
    secondaryContainer = LightPrismColors.successSoft,
    onSecondaryContainer = LightPrismColors.success,
    tertiary = LightPrismColors.warning,
    onTertiary = LightPrismColors.onAccent,
    tertiaryContainer = LightPrismColors.warningSoft,
    onTertiaryContainer = LightPrismColors.warning,
    background = LightPrismColors.background,
    onBackground = LightPrismColors.textPrimary,
    surface = LightPrismColors.surface,
    onSurface = LightPrismColors.textPrimary,
    surfaceVariant = LightPrismColors.surfaceSubtle,
    onSurfaceVariant = LightPrismColors.textSecondary,
    surfaceContainerLowest = LightPrismColors.surface,
    surfaceContainerLow = LightPrismColors.background,
    surfaceContainer = LightPrismColors.surfaceSubtle,
    surfaceContainerHigh = LightPrismColors.surfaceContainer,
    surfaceContainerHighest = LightPrismColors.borderSubtle,
    outline = LightPrismColors.border,
    outlineVariant = LightPrismColors.borderSubtle,
    error = LightPrismColors.danger,
    onError = LightPrismColors.onAccent,
    errorContainer = LightPrismColors.dangerSoft,
    onErrorContainer = LightPrismColors.danger
)

val PrismShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

object PrismTheme {
    val colors: PrismColorTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalPrismColors.current
}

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
    forceDarkSystemBars: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = isPrismDarkTheme(themeMode)
    val tokens = if (darkTheme) DarkPrismColors else LightPrismColors
    val colorScheme = if (darkTheme) PrismDarkColorScheme else PrismLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                val useLightBars = !darkTheme && !forceDarkSystemBars
                controller.isAppearanceLightStatusBars = useLightBars
                controller.isAppearanceLightNavigationBars = useLightBars
            }
        }
    }

    CompositionLocalProvider(LocalPrismColors provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = PrismShapes,
            content = content
        )
    }
}
