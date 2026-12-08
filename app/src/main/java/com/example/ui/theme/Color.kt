package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

@Immutable
data class PrismPalette(
    val isDark: Boolean,
    val bgPrimary: Color,
    val bgTop: Color,
    val bgBottom: Color,
    val bgSecondary: Color,
    val bgElevated: Color,
    val glassFillLight: Color,
    val glassFillMedium: Color,
    val glassFillSubtle: Color,
    val glassFillDark: Color,
    val glassFillSheet: Color,
    val glassFillNav: Color,
    val glassFillMenu: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val glassBorderAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentBright: Color,
    val onAccent: Color,
    val mint: Color,
    val magenta: Color,
    val amber: Color,
    val green: Color,
    val coral: Color
)

val DarkPrismPalette = PrismPalette(
    isDark = true,
    bgPrimary = Color(0xFF040A12),
    bgTop = Color(0xFF040B14),
    bgBottom = Color(0xFF050E1A),
    bgSecondary = Color(0xFF0A1624),
    bgElevated = Color(0xFF102236),
    glassFillLight = Color(0x22DFF6FF),
    glassFillMedium = Color(0x32D4F1FF),
    glassFillSubtle = Color(0x14D4F1FF),
    glassFillDark = Color(0xC205101B),
    glassFillSheet = Color(0xEE081523),
    glassFillNav = Color(0xD8071321),
    glassFillMenu = Color(0xF2081624),
    glassBorderTop = Color(0x5EE6FAFF),
    glassBorderBottom = Color(0x2000D4FF),
    glassBorderAccent = Color(0x9900D4FF),
    textPrimary = Color(0xFFF6FBFF),
    textSecondary = Color(0xFFA7C0D6),
    textMuted = Color(0xFF65819A),
    accent = Color(0xFF00D4FF),
    accentSoft = Color(0x2E00D4FF),
    accentBright = Color(0xFF7BF2FF),
    onAccent = Color(0xFF031520),
    mint = Color(0xFF14F195),
    magenta = Color(0xFFFF4D8D),
    amber = Color(0xFFFFB84D),
    green = Color(0xFF14F195),
    coral = Color(0xFFFF5E7E)
)

val LightPrismPalette = PrismPalette(
    isDark = false,
    bgPrimary = Color(0xFFEBF4FC),
    bgTop = Color(0xFFF4F9FE),
    bgBottom = Color(0xFFE0EEF9),
    bgSecondary = Color(0xFFDCEBF8),
    bgElevated = Color(0xFFFFFFFF),
    glassFillLight = Color(0xC4FFFFFF),
    glassFillMedium = Color(0xE0F6FBFF),
    glassFillSubtle = Color(0x99FFFFFF),
    glassFillDark = Color(0xC205101B),
    glassFillSheet = Color(0xF7F5FAFF),
    glassFillNav = Color(0xE6FFFFFF),
    glassFillMenu = Color(0xFAF8FCFF),
    glassBorderTop = Color(0xF2FFFFFF),
    glassBorderBottom = Color(0x3D008BBF),
    glassBorderAccent = Color(0xAA0096C7),
    textPrimary = Color(0xFF091B2C),
    textSecondary = Color(0xFF3E5F7A),
    textMuted = Color(0xFF6B89A3),
    accent = Color(0xFF008DC4),
    accentSoft = Color(0x24008DC4),
    accentBright = Color(0xFF0076A8),
    onAccent = Color(0xFFFFFFFF),
    mint = Color(0xFF059669),
    magenta = Color(0xFFD81B60),
    amber = Color(0xFFD97706),
    green = Color(0xFF059669),
    coral = Color(0xFFDC2646)
)

val LocalPrismColors = staticCompositionLocalOf { DarkPrismPalette }

val LiquidBgPrimary: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.bgPrimary

val LiquidBgSecondary: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.bgSecondary

val LiquidBgElevated: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.bgElevated

val GlassFillLight: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.glassFillLight

val GlassFillMedium: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.glassFillMedium

val GlassFillSubtle: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.glassFillSubtle

val GlassFillDark: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.glassFillDark

val GlassFillSheet: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.glassFillSheet

val GlassFillNav: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.glassFillNav

val GlassFillMenu: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.glassFillMenu

val GlassBorderTop: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.glassBorderTop

val GlassBorderBottom: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.glassBorderBottom

val GlassBorderAccent: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.glassBorderAccent

val LiquidTextPrimary: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.textPrimary

val LiquidTextSecondary: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.textSecondary

val LiquidTextMuted: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.textMuted

val LiquidAccent: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.accent

val LiquidAccentSoft: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.accentSoft

val LiquidAccentBright: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.accentBright

val LiquidOnAccent: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.onAccent

val PrismMint: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.mint

val PrismMagenta: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.magenta

val LiquidAmber: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.amber

val LiquidGreen: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.green

val LiquidCoral: Color
    @Composable @ReadOnlyComposable
    get() = LocalPrismColors.current.coral
