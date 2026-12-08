package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

@Immutable
data class PrismColorTokens(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceContainer: Color,
    val surfaceSubtle: Color,
    val border: Color,
    val borderSubtle: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val scrim: Color
)

val DarkPrismColors = PrismColorTokens(
    isDark = true,
    background = Color(0xFF0A0D12),
    surface = Color(0xFF121720),
    surfaceElevated = Color(0xFF1A212E),
    surfaceContainer = Color(0xFF1F2837),
    surfaceSubtle = Color(0xFF151B25),
    border = Color(0xFF2B3548),
    borderSubtle = Color(0xFF1E2634),
    accent = Color(0xFF38BDF8),
    accentSoft = Color(0xFF102A3E),
    onAccent = Color(0xFF04131E),
    success = Color(0xFF34D399),
    successSoft = Color(0xFF0E2C22),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF33260C),
    danger = Color(0xFFFB7185),
    dangerSoft = Color(0xFF34141D),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFF94A3B8),
    textMuted = Color(0xFF64748B),
    scrim = Color(0xB8000000)
)

val LightPrismColors = PrismColorTokens(
    isDark = false,
    background = Color(0xFFF5F7FB),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEDF1F7),
    surfaceSubtle = Color(0xFFF0F4F9),
    border = Color(0xFFCBD5E1),
    borderSubtle = Color(0xFFE2E8F0),
    accent = Color(0xFF0284C7),
    accentSoft = Color(0xFFE0F2FE),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF059669),
    successSoft = Color(0xFFD1FAE5),
    warning = Color(0xFFD97706),
    warningSoft = Color(0xFFFEF3C7),
    danger = Color(0xFFE11D48),
    dangerSoft = Color(0xFFFFE4E6),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    scrim = Color(0x8809111E)
)

// Cinema-dark tokens used strictly over video playback surfaces regardless of app theme
object PlayerPalette {
    val background = Color(0xFF07090D)
    val surface = Color(0xFF131822)
    val surfaceElevated = Color(0xFF1B2331)
    val surfaceSubtle = Color(0xFF171E2A)
    val overlayPill = Color(0xD9111620)
    val border = Color(0x28FFFFFF)
    val borderStrong = Color(0x40FFFFFF)
    val textPrimary = Color(0xFFF8FAFC)
    val textSecondary = Color(0xB8F8FAFC)
    val textMuted = Color(0x80F8FAFC)
    val accent = Color(0xFF38BDF8)
    val accentSoft = Color(0xFF123149)
    val onAccent = Color(0xFF04131E)
    val success = Color(0xFF34D399)
    val warning = Color(0xFFFBBF24)
    val danger = Color(0xFFFB7185)
    val trackInactive = Color(0x3DFFFFFF)
    val trackBuffered = Color(0x66FFFFFF)
}

val LocalPrismColors = staticCompositionLocalOf { DarkPrismColors }
