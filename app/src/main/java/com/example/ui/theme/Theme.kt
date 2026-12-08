package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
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

private fun buildMaterialColorScheme(tokens: PrismColorTokens): ColorScheme {
    return if (tokens.isDark) {
        darkColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.onAccent,
            primaryContainer = tokens.accentSoft,
            onPrimaryContainer = tokens.accent,
            secondary = tokens.secondaryAccent,
            onSecondary = tokens.onAccent,
            secondaryContainer = tokens.successSoft,
            onSecondaryContainer = tokens.success,
            tertiary = tokens.warning,
            onTertiary = tokens.onAccent,
            tertiaryContainer = tokens.warningSoft,
            onTertiaryContainer = tokens.warning,
            background = tokens.background,
            onBackground = tokens.textPrimary,
            surface = tokens.surface,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.surfaceSubtle,
            onSurfaceVariant = tokens.textSecondary,
            surfaceContainerLowest = tokens.background,
            surfaceContainerLow = tokens.surfaceSubtle,
            surfaceContainer = tokens.surface,
            surfaceContainerHigh = tokens.surfaceElevated,
            surfaceContainerHighest = tokens.surfaceContainer,
            outline = tokens.border,
            outlineVariant = tokens.borderSubtle,
            error = tokens.danger,
            onError = tokens.onAccent,
            errorContainer = tokens.dangerSoft,
            onErrorContainer = tokens.danger
        )
    } else {
        lightColorScheme(
            primary = tokens.accent,
            onPrimary = tokens.onAccent,
            primaryContainer = tokens.accentSoft,
            onPrimaryContainer = tokens.accent,
            secondary = tokens.secondaryAccent,
            onSecondary = tokens.onAccent,
            secondaryContainer = tokens.successSoft,
            onSecondaryContainer = tokens.success,
            tertiary = tokens.warning,
            onTertiary = tokens.onAccent,
            tertiaryContainer = tokens.warningSoft,
            onTertiaryContainer = tokens.warning,
            background = tokens.background,
            onBackground = tokens.textPrimary,
            surface = tokens.surface,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.surfaceSubtle,
            onSurfaceVariant = tokens.textSecondary,
            surfaceContainerLowest = tokens.surface,
            surfaceContainerLow = tokens.background,
            surfaceContainer = tokens.surfaceSubtle,
            surfaceContainerHigh = tokens.surfaceContainer,
            surfaceContainerHighest = tokens.borderSubtle,
            outline = tokens.border,
            outlineVariant = tokens.borderSubtle,
            error = tokens.danger,
            onError = tokens.onAccent,
            errorContainer = tokens.dangerSoft,
            onErrorContainer = tokens.danger
        )
    }
}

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

    val playerColors: PlayerColorTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalPlayerColors.current
}

@Composable
fun isPrismDarkTheme(
    themeMode: AppThemeMode,
    colorTheme: PrismColorTheme = PrismColorTheme.PRISM_CLASSIC
): Boolean {
    val systemDark = isSystemInDarkTheme()
    return resolvePrismColors(colorTheme, systemDark, themeMode).isDark
}

@Composable
fun ApexPlayerTheme(
    colorTheme: PrismColorTheme = PrismColorTheme.PRISM_CLASSIC,
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    forceDarkSystemBars: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val tokens = resolvePrismColors(colorTheme, systemDark, themeMode)
    val playerTokens = derivePlayerColors(tokens)
    val colorScheme = buildMaterialColorScheme(tokens)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                val useLightBars = !tokens.isDark && !forceDarkSystemBars
                controller.isAppearanceLightStatusBars = useLightBars
                controller.isAppearanceLightNavigationBars = useLightBars
            }
        }
    }

    CompositionLocalProvider(
        LocalPrismColors provides tokens,
        LocalPlayerColors provides playerTokens
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = PrismShapes,
            content = content
        )
    }
}
