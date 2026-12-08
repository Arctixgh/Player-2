package com.example.ui.theme

import android.app.Activity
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

private fun buildMaterialColorScheme(palette: ThemeColorPalette): ColorScheme {
    return if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accent,
            secondary = palette.secondaryAccent,
            onSecondary = palette.onAccent,
            secondaryContainer = palette.successSoft,
            onSecondaryContainer = palette.success,
            tertiary = palette.warning,
            onTertiary = palette.onAccent,
            tertiaryContainer = palette.warningSoft,
            onTertiaryContainer = palette.warning,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceSubtle,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.background,
            surfaceContainerLow = palette.secondaryBackground,
            surfaceContainer = palette.surface,
            surfaceContainerHigh = palette.surfaceElevated,
            surfaceContainerHighest = palette.surfaceContainer,
            outline = palette.border,
            outlineVariant = palette.borderSubtle,
            error = palette.danger,
            onError = palette.onAccent,
            errorContainer = palette.dangerSoft,
            onErrorContainer = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accent,
            secondary = palette.secondaryAccent,
            onSecondary = palette.onAccent,
            secondaryContainer = palette.successSoft,
            onSecondaryContainer = palette.success,
            tertiary = palette.warning,
            onTertiary = palette.onAccent,
            tertiaryContainer = palette.warningSoft,
            onTertiaryContainer = palette.warning,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceSubtle,
            onSurfaceVariant = palette.textSecondary,
            surfaceContainerLowest = palette.surface,
            surfaceContainerLow = palette.secondaryBackground,
            surfaceContainer = palette.surfaceSubtle,
            surfaceContainerHigh = palette.surfaceContainer,
            surfaceContainerHighest = palette.borderSubtle,
            outline = palette.border,
            outlineVariant = palette.borderSubtle,
            error = palette.danger,
            onError = palette.onAccent,
            errorContainer = palette.dangerSoft,
            onErrorContainer = palette.danger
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
    val colors: ThemeColorPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalPrismColors.current

    val playerColors: PlayerColorTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalPlayerColors.current

    val visualStyle: PrismVisualStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalVisualStyle.current
}

@Composable
fun ApexPlayerTheme(
    colorTheme: PrismColorTheme = PrismColorTheme.default,
    visualStyle: PrismVisualStyle = PrismVisualStyle.default,
    themeProvider: ThemeProvider? = null,
    forceDarkSystemBars: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = colorTheme.palette
    val playerTokens = derivePlayerColors(palette)
    val colorScheme = buildMaterialColorScheme(palette)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                val useLightBars = !palette.isDark && !forceDarkSystemBars
                controller.isAppearanceLightStatusBars = useLightBars
                controller.isAppearanceLightNavigationBars = useLightBars
            }
        }
    }

    CompositionLocalProvider(
        LocalPrismColors provides palette,
        LocalPlayerColors provides playerTokens,
        LocalVisualStyle provides visualStyle,
        LocalThemeProvider provides themeProvider
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = PrismShapes,
            content = content
        )
    }
}
