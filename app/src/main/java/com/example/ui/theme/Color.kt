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

enum class PrismColorTheme(
    val label: String,
    val subtitle: String,
    val followsSystemMode: Boolean = false
) {
    MIDNIGHT_BLUE("Midnight Blue", "Deep navy & electric blue"),
    AMOLED_BLACK("AMOLED Black", "Pure black & crisp blue"),
    EMERALD("Emerald", "Deep forest & emerald"),
    VIOLET("Violet", "Dark purple & violet"),
    CRIMSON("Crimson", "Charcoal & crimson red"),
    OCEAN("Ocean", "Deep blue & turquoise"),
    SUNSET("Sunset", "Warm dark & amber"),
    MINIMAL_LIGHT("Minimal Light", "Clean white & cobalt"),
    PRISM_CLASSIC("Prism Classic", "Adaptive slate & sky", followsSystemMode = true)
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
    val secondaryAccent: Color,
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

@Immutable
data class PlayerColorTokens(
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color,
    val overlayPill: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val secondaryAccent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val trackInactive: Color,
    val trackBuffered: Color,
    val scrimTop: Color,
    val scrimBottom: Color
)

// ==========================================
// Built-in PrismPlay Color Palettes
// ==========================================

// 1. Prism Classic (Dark & Light — preserves original PrismPlay look)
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
    secondaryAccent = Color(0xFF818CF8),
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
    secondaryAccent = Color(0xFF0EA5E9),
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

// 2. Midnight Blue — Deep navy backgrounds with electric blue accents
val MidnightBlueColors = PrismColorTokens(
    isDark = true,
    background = Color(0xFF060B18),
    surface = Color(0xFF0C1428),
    surfaceElevated = Color(0xFF13203C),
    surfaceContainer = Color(0xFF19294B),
    surfaceSubtle = Color(0xFF0F1930),
    border = Color(0xFF243B6B),
    borderSubtle = Color(0xFF18294D),
    accent = Color(0xFF3B82F6),
    secondaryAccent = Color(0xFF60A5FA),
    accentSoft = Color(0xFF122854),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF34D399),
    successSoft = Color(0xFF0C2B23),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF33260D),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0xFF36151B),
    textPrimary = Color(0xFFF1F5FF),
    textSecondary = Color(0xFF9BB0D6),
    textMuted = Color(0xFF667CA8),
    scrim = Color(0xC202050D)
)

// 3. AMOLED Black — Pure black backgrounds with subtle white and blue accents
val AmoledBlackColors = PrismColorTokens(
    isDark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF0A0C10),
    surfaceElevated = Color(0xFF131720),
    surfaceContainer = Color(0xFF1B202C),
    surfaceSubtle = Color(0xFF0E1117),
    border = Color(0xFF2A3140),
    borderSubtle = Color(0xFF1A1F2A),
    accent = Color(0xFF38BDF8),
    secondaryAccent = Color(0xFFE2E8F0),
    accentSoft = Color(0xFF0E2436),
    onAccent = Color(0xFF020C14),
    success = Color(0xFF4ADE80),
    successSoft = Color(0xFF0A2416),
    warning = Color(0xFFFACC15),
    warningSoft = Color(0xFF2B2206),
    danger = Color(0xFFFB7185),
    dangerSoft = Color(0xFF2E1018),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB4BECE),
    textMuted = Color(0xFF778296),
    scrim = Color(0xCC000000)
)

// 4. Emerald — Deep green backgrounds with emerald accents
val EmeraldColors = PrismColorTokens(
    isDark = true,
    background = Color(0xFF05120D),
    surface = Color(0xFF0B1F17),
    surfaceElevated = Color(0xFF122E23),
    surfaceContainer = Color(0xFF183A2C),
    surfaceSubtle = Color(0xFF0E261D),
    border = Color(0xFF22513E),
    borderSubtle = Color(0xFF16372A),
    accent = Color(0xFF10B981),
    secondaryAccent = Color(0xFF34D399),
    accentSoft = Color(0xFF0C3627),
    onAccent = Color(0xFF031911),
    success = Color(0xFF4ADE80),
    successSoft = Color(0xFF0E321D),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF32270B),
    danger = Color(0xFFFB7185),
    dangerSoft = Color(0xFF34141D),
    textPrimary = Color(0xFFECFDF5),
    textSecondary = Color(0xFF9AC5B3),
    textMuted = Color(0xFF628F7D),
    scrim = Color(0xC2020A07)
)

// 5. Violet — Dark purple backgrounds with violet accents
val VioletColors = PrismColorTokens(
    isDark = true,
    background = Color(0xFF0C0817),
    surface = Color(0xFF161028),
    surfaceElevated = Color(0xFF21183B),
    surfaceContainer = Color(0xFF2A2049),
    surfaceSubtle = Color(0xFF1B1430),
    border = Color(0xFF3E2F6B),
    borderSubtle = Color(0xFF2B204A),
    accent = Color(0xFFA855F7),
    secondaryAccent = Color(0xFFC084FC),
    accentSoft = Color(0xFF2C174A),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF34D399),
    successSoft = Color(0xFF0F2D25),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF35270F),
    danger = Color(0xFFFB7185),
    dangerSoft = Color(0xFF391422),
    textPrimary = Color(0xFFF5F3FF),
    textSecondary = Color(0xFFB7A8D6),
    textMuted = Color(0xFF8170A6),
    scrim = Color(0xC206030D)
)

// 6. Crimson — Dark charcoal backgrounds with crimson red accents
val CrimsonColors = PrismColorTokens(
    isDark = true,
    background = Color(0xFF0E0A0C),
    surface = Color(0xFF191215),
    surfaceElevated = Color(0xFF251A1F),
    surfaceContainer = Color(0xFF302228),
    surfaceSubtle = Color(0xFF1E161A),
    border = Color(0xFF4B2E38),
    borderSubtle = Color(0xFF332027),
    accent = Color(0xFFF43F5E),
    secondaryAccent = Color(0xFFFB7185),
    accentSoft = Color(0xFF3E1320),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF34D399),
    successSoft = Color(0xFF112C22),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF36270D),
    danger = Color(0xFFFF6B81),
    dangerSoft = Color(0xFF42141E),
    textPrimary = Color(0xFFFFF1F3),
    textSecondary = Color(0xFFC7AAB2),
    textMuted = Color(0xFF8E727B),
    scrim = Color(0xC2080406)
)

// 7. Ocean — Deep blue backgrounds with turquoise accents
val OceanColors = PrismColorTokens(
    isDark = true,
    background = Color(0xFF04111A),
    surface = Color(0xFF091D2B),
    surfaceElevated = Color(0xFF102C3F),
    surfaceContainer = Color(0xFF16384F),
    surfaceSubtle = Color(0xFF0C2334),
    border = Color(0xFF1F4E6B),
    borderSubtle = Color(0xFF14364B),
    accent = Color(0xFF06B6D4),
    secondaryAccent = Color(0xFF22D3EE),
    accentSoft = Color(0xFF0B3545),
    onAccent = Color(0xFF03171D),
    success = Color(0xFF2DD4BF),
    successSoft = Color(0xFF0B3231),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF32270D),
    danger = Color(0xFFFB7185),
    dangerSoft = Color(0xFF35151E),
    textPrimary = Color(0xFFECFEFF),
    textSecondary = Color(0xFF93BCCB),
    textMuted = Color(0xFF5D899B),
    scrim = Color(0xC202090E)
)

// 8. Sunset — Warm dark backgrounds with orange and amber accents
val SunsetColors = PrismColorTokens(
    isDark = true,
    background = Color(0xFF140B07),
    surface = Color(0xFF21140E),
    surfaceElevated = Color(0xFF2F1D14),
    surfaceContainer = Color(0xFF3B251A),
    surfaceSubtle = Color(0xFF271811),
    border = Color(0xFF573827),
    borderSubtle = Color(0xFF3D271B),
    accent = Color(0xFFF97316),
    secondaryAccent = Color(0xFFFBBF24),
    accentSoft = Color(0xFF42200D),
    onAccent = Color(0xFF1A0902),
    success = Color(0xFF34D399),
    successSoft = Color(0xFF132D22),
    warning = Color(0xFFFCD34D),
    warningSoft = Color(0xFF3B2B0B),
    danger = Color(0xFFFB7185),
    dangerSoft = Color(0xFF3B151D),
    textPrimary = Color(0xFFFFF7ED),
    textSecondary = Color(0xFFD1B3A1),
    textMuted = Color(0xFF997B6A),
    scrim = Color(0xC20B0503)
)

// 9. Minimal Light — Clean white and light grey backgrounds with blue accents
val MinimalLightColors = PrismColorTokens(
    isDark = false,
    background = Color(0xFFF6F8FA),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFECEFF4),
    surfaceSubtle = Color(0xFFF1F4F8),
    border = Color(0xFFD0D7DE),
    borderSubtle = Color(0xFFE5E9F0),
    accent = Color(0xFF2563EB),
    secondaryAccent = Color(0xFF3B82F6),
    accentSoft = Color(0xFFDBEAFE),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF059669),
    successSoft = Color(0xFFD1FAE5),
    warning = Color(0xFFD97706),
    warningSoft = Color(0xFFFEF3C7),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0xFFFEE2E2),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    textMuted = Color(0xFF64748B),
    scrim = Color(0x880B1220)
)

fun resolvePrismColors(
    colorTheme: PrismColorTheme,
    systemDark: Boolean,
    themeMode: AppThemeMode
): PrismColorTokens {
    return when (colorTheme) {
        PrismColorTheme.MIDNIGHT_BLUE -> MidnightBlueColors
        PrismColorTheme.AMOLED_BLACK -> AmoledBlackColors
        PrismColorTheme.EMERALD -> EmeraldColors
        PrismColorTheme.VIOLET -> VioletColors
        PrismColorTheme.CRIMSON -> CrimsonColors
        PrismColorTheme.OCEAN -> OceanColors
        PrismColorTheme.SUNSET -> SunsetColors
        PrismColorTheme.MINIMAL_LIGHT -> MinimalLightColors
        PrismColorTheme.PRISM_CLASSIC -> {
            val useDark = when (themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> systemDark
            }
            if (useDark) DarkPrismColors else LightPrismColors
        }
    }
}

/**
 * Preview palette used by Settings theme selector cards so each theme renders its
 * signature background, surface, and accent samples directly.
 */
fun previewTokensForTheme(
    colorTheme: PrismColorTheme,
    systemDark: Boolean,
    themeMode: AppThemeMode
): PrismColorTokens = resolvePrismColors(colorTheme, systemDark, themeMode)

/**
 * Derives high-contrast cinema-legible player overlay & sheet colors from the active theme.
 * Dark themes preserve their exact tinted surfaces and accents; light themes keep translucent
 * dark video overlays for readability over bright video while adopting the theme's accent.
 */
fun derivePlayerColors(tokens: PrismColorTokens): PlayerColorTokens {
    return if (tokens.isDark) {
        PlayerColorTokens(
            background = tokens.background,
            surface = tokens.surface,
            surfaceElevated = tokens.surfaceElevated,
            surfaceSubtle = tokens.surfaceSubtle,
            overlayPill = tokens.surface.copy(alpha = 0.88f),
            border = tokens.border.copy(alpha = 0.65f),
            borderStrong = tokens.border,
            textPrimary = tokens.textPrimary,
            textSecondary = tokens.textSecondary,
            textMuted = tokens.textMuted,
            accent = tokens.accent,
            secondaryAccent = tokens.secondaryAccent,
            accentSoft = tokens.accentSoft,
            onAccent = tokens.onAccent,
            success = tokens.success,
            warning = tokens.warning,
            danger = tokens.danger,
            trackInactive = Color(0x3DFFFFFF),
            trackBuffered = Color(0x66FFFFFF),
            scrimTop = tokens.background.copy(alpha = 0.82f),
            scrimBottom = tokens.background.copy(alpha = 0.90f)
        )
    } else {
        PlayerColorTokens(
            background = Color(0xFF0A0F1A),
            surface = Color(0xFF141B29),
            surfaceElevated = Color(0xFF1D2638),
            surfaceSubtle = Color(0xFF182030),
            overlayPill = Color(0xDE121926),
            border = Color(0x2EFFFFFF),
            borderStrong = Color(0x4AFFFFFF),
            textPrimary = Color(0xFFF8FAFC),
            textSecondary = Color(0xC4F8FAFC),
            textMuted = Color(0x88F8FAFC),
            accent = tokens.secondaryAccent,
            secondaryAccent = tokens.accent,
            accentSoft = tokens.accent.copy(alpha = 0.24f),
            onAccent = Color(0xFFFFFFFF),
            success = Color(0xFF34D399),
            warning = Color(0xFFFBBF24),
            danger = Color(0xFFFB7185),
            trackInactive = Color(0x3DFFFFFF),
            trackBuffered = Color(0x66FFFFFF),
            scrimTop = Color(0xCC0A0F1A),
            scrimBottom = Color(0xE00A0F1A)
        )
    }
}

val DefaultPlayerColors = derivePlayerColors(DarkPrismColors)

val LocalPrismColors = staticCompositionLocalOf { DarkPrismColors }
val LocalPlayerColors = staticCompositionLocalOf { DefaultPlayerColors }

/**
 * Theme-aware player palette accessed across player controls, gesture HUDs, and player sheets.
 * Automatically updates whenever the user switches the active [PrismColorTheme].
 */
object PlayerPalette {
    val background: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.background
    val surface: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.surface
    val surfaceElevated: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.surfaceElevated
    val surfaceSubtle: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.surfaceSubtle
    val overlayPill: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.overlayPill
    val border: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.border
    val borderStrong: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.borderStrong
    val textPrimary: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.textPrimary
    val textSecondary: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.textSecondary
    val textMuted: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.textMuted
    val accent: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.accent
    val secondaryAccent: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.secondaryAccent
    val accentSoft: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.accentSoft
    val onAccent: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.onAccent
    val success: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.success
    val warning: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.warning
    val danger: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.danger
    val trackInactive: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.trackInactive
    val trackBuffered: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.trackBuffered
    val scrimTop: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.scrimTop
    val scrimBottom: Color
        @Composable @ReadOnlyComposable get() = LocalPlayerColors.current.scrimBottom
}
