package com.prismplay.ui.theme

import android.app.Activity
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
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

/**
 * Strict 8-point layout spacing grid with 4-point micro-increments.
 * Use multiples of 8.dp for major layout rhythm, margins, and card padding;
 * reserve 4.dp and 12.dp for fine intra-component alignment.
 */
object PrismSpacing {
    val Space1 = 4.dp
    val Space2 = 8.dp
    val Space3 = 12.dp
    val Space4 = 16.dp
    val Space5 = 20.dp
    val Space6 = 24.dp
    val Space8 = 32.dp
    val Space10 = 40.dp
    val Space12 = 48.dp
}

/**
 * 4-point component sizing, iconography, border, and corner-radius tokens.
 * Avoids arbitrary off-grid dimensions (such as 10.dp, 14.dp, or 18.dp).
 */
object PrismSizing {
    val IconXs = 12.dp
    val IconSm = 16.dp
    val IconMd = 20.dp
    val IconLg = 24.dp
    val IconXl = 32.dp
    val IconBox = 40.dp
    val TouchTarget = 48.dp

    val RadiusSm = 8.dp
    val RadiusMd = 12.dp
    val RadiusLg = 16.dp
    val RadiusXl = 20.dp
    val Radius2xl = 24.dp

    val BorderHairline = 1.dp
    val BorderEmphasis = 2.dp
}

val PrismShapes = Shapes(
    extraSmall = RoundedCornerShape(PrismSizing.RadiusSm),
    small = RoundedCornerShape(PrismSizing.RadiusMd),
    medium = RoundedCornerShape(PrismSizing.RadiusLg),
    large = RoundedCornerShape(PrismSizing.RadiusXl),
    extraLarge = RoundedCornerShape(PrismSizing.Radius2xl)
)

/**
 * Purposeful interaction motion tokens kept in the 100–250ms range,
 * collapsing to 0ms when the user enables system reduced motion.
 */
object PrismMotion {
    const val FastMs = 120
    const val StandardMs = 180
    const val EmphasizedMs = 240

    fun duration(targetMs: Int, prefersReducedMotion: Boolean): Int {
        return if (prefersReducedMotion) 0 else targetMs
    }
}

val LocalPrefersReducedMotion = staticCompositionLocalOf { false }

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

    val prefersReducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalPrefersReducedMotion.current

    val spacing: PrismSpacing = PrismSpacing
    val sizing: PrismSizing = PrismSizing
    val typeScale: PrismTypeScale = PrismTypeScale
    val motion: PrismMotion = PrismMotion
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
    val context = LocalContext.current
    fun readPrefersReducedMotion(): Boolean = try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    } catch (_: Throwable) {
        false
    }
    var prefersReducedMotion by remember(context) { mutableStateOf(readPrefersReducedMotion()) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                prefersReducedMotion = readPrefersReducedMotion()
            }
        }
        val registered = try {
            val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
            if (uri != null) {
                resolver.registerContentObserver(uri, false, observer)
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
        onDispose {
            if (registered) {
                try {
                    resolver.unregisterContentObserver(observer)
                } catch (_: Throwable) {
                }
            }
        }
    }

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
        LocalThemeProvider provides themeProvider,
        LocalPrefersReducedMotion provides prefersReducedMotion
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = PrismShapes,
            content = content
        )
    }
}
