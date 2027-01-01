package com.prismplay.ui.theme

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

enum class ThemeCategory(val label: String, val subtitle: String) {
    DARK_AMOLED("Dark / AMOLED", "Deep obsidian & pure-black contrast"),
    DEEP_SOFT_DARK("Deep / Soft Dark", "Low-glare rich atmospheric tones"),
    LIGHT_SOFT_LIGHT("Light / Soft Light", "Clean daylight & gentle tinted surfaces")
}

enum class PrismVisualStyle(val id: String, val label: String, val description: String) {
    DEFAULT("DEFAULT", "Default", "Clean matte surfaces and subtle borders"),
    GLASSY("GLASSY", "Glassy", "Frosted translucent layers with luminous edges"),
    NEO_BRUTALISM("NEO_BRUTALISM", "Neo Brutalism", "Bold ink outlines with crisp offset shadows");

    companion object {
        val default: PrismVisualStyle = DEFAULT

        fun fromIdOrNull(id: String?): PrismVisualStyle? {
            val normalized = id?.trim()
            if (normalized.isNullOrEmpty()) return null
            return entries.firstOrNull {
                it.id.equals(normalized, ignoreCase = true) ||
                    it.name.equals(normalized, ignoreCase = true)
            }
        }

        fun fromId(id: String?): PrismVisualStyle = fromIdOrNull(id) ?: default
    }
}

@Immutable
data class ThemeColorPalette(
    val isDark: Boolean,
    val background: Color,
    val secondaryBackground: Color,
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

/**
 * Type-safe sealed class representing all 55 built-in PrismPlay color themes,
 * grouped into Dark / AMOLED, Deep / Soft Dark, and Light / Soft Light categories.
 */
sealed class PrismColorTheme(
    val id: String,
    val label: String,
    val subtitle: String,
    val category: ThemeCategory,
    val palette: ThemeColorPalette
) {
    // 1. Dark / AMOLED (18)
    data object PrismPlayBrand : PrismColorTheme(
        id = "PRISM_BRAND",
        label = "PrismPlay Brand",
        subtitle = "Midnight navy, electric cyan & prism violet",
        category = ThemeCategory.DARK_AMOLED,
        palette = PrismPlayBrandPalette
    )

    data object ClassicDark : PrismColorTheme(
        id = "CLASSIC_DARK",
        label = "Classic Dark",
        subtitle = "Clean neutral dark & cobalt blue",
        category = ThemeCategory.DARK_AMOLED,
        palette = ClassicDarkPalette
    )

    data object GraphiteAmber : PrismColorTheme(
        id = "GRAPHITE_AMBER",
        label = "Graphite Amber",
        subtitle = "Matte graphite & warm amber",
        category = ThemeCategory.DARK_AMOLED,
        palette = GraphiteAmberPalette
    )

    data object AmoledMidnight : PrismColorTheme(
        id = "AMOLED_MIDNIGHT",
        label = "AMOLED Midnight",
        subtitle = "Pure black & electric cobalt",
        category = ThemeCategory.DARK_AMOLED,
        palette = AmoledMidnightPalette
    )

    data object ObsidianEmerald : PrismColorTheme(
        id = "OBSIDIAN_EMERALD",
        label = "Obsidian Emerald",
        subtitle = "Obsidian dark & bright emerald",
        category = ThemeCategory.DARK_AMOLED,
        palette = ObsidianEmeraldPalette
    )

    data object RoyalViolet : PrismColorTheme(
        id = "ROYAL_VIOLET",
        label = "Royal Violet",
        subtitle = "Nocturnal indigo & amethyst",
        category = ThemeCategory.DARK_AMOLED,
        palette = RoyalVioletPalette
    )

    data object SlateOcean : PrismColorTheme(
        id = "SLATE_OCEAN",
        label = "Slate Ocean",
        subtitle = "Deep marine slate & cyan",
        category = ThemeCategory.DARK_AMOLED,
        palette = SlateOceanPalette
    )

    data object TiffanyNoir : PrismColorTheme(
        id = "TIFFANY_NOIR",
        label = "Tiffany Noir",
        subtitle = "Jet noir & robin-egg aqua",
        category = ThemeCategory.DARK_AMOLED,
        palette = TiffanyNoirPalette
    )

    data object CarbonCrimson : PrismColorTheme(
        id = "CARBON_CRIMSON",
        label = "Carbon Crimson",
        subtitle = "Smoked carbon & crimson red",
        category = ThemeCategory.DARK_AMOLED,
        palette = CarbonCrimsonPalette
    )

    data object PhantomBlue : PrismColorTheme(
        id = "PHANTOM_BLUE",
        label = "Phantom Blue",
        subtitle = "Abyssal navy & sapphire glow",
        category = ThemeCategory.DARK_AMOLED,
        palette = PhantomBluePalette
    )

    data object OnyxCopper : PrismColorTheme(
        id = "ONYX_COPPER",
        label = "Onyx Copper",
        subtitle = "Deep onyx & burnished copper",
        category = ThemeCategory.DARK_AMOLED,
        palette = OnyxCopperPalette
    )

    data object MidnightPlum : PrismColorTheme(
        id = "MIDNIGHT_PLUM",
        label = "Midnight Plum",
        subtitle = "Aubergine dark & orchid plum",
        category = ThemeCategory.DARK_AMOLED,
        palette = MidnightPlumPalette
    )

    data object HighContrast : PrismColorTheme(
        id = "HIGH_CONTRAST",
        label = "High Contrast",
        subtitle = "Pure black, crisp borders & bright blue",
        category = ThemeCategory.DARK_AMOLED,
        palette = HighContrastPalette
    )

    data object AmberTerminal : PrismColorTheme(
        id = "AMBER_TERMINAL",
        label = "Amber Terminal",
        subtitle = "Retro CRT noir & phosphor amber",
        category = ThemeCategory.DARK_AMOLED,
        palette = AmberTerminalPalette
    )

    data object Synthwave : PrismColorTheme(
        id = "SYNTHWAVE",
        label = "Synthwave",
        subtitle = "Neon violet night & hot magenta",
        category = ThemeCategory.DARK_AMOLED,
        palette = SynthwavePalette
    )

    data object SolarizedDark : PrismColorTheme(
        id = "SOLARIZED_DARK",
        label = "Solarized (dark)",
        subtitle = "Deep teal-black & solar cyan-blue",
        category = ThemeCategory.DARK_AMOLED,
        palette = SolarizedDarkPalette
    )

    data object OceanDeep : PrismColorTheme(
        id = "OCEAN_DEEP",
        label = "Ocean",
        subtitle = "Abyssal ocean teal & bright aqua",
        category = ThemeCategory.DARK_AMOLED,
        palette = OceanDeepPalette
    )

    data object ForestPine : PrismColorTheme(
        id = "FOREST_PINE",
        label = "Forest",
        subtitle = "Deep woodland pine & vibrant emerald",
        category = ThemeCategory.DARK_AMOLED,
        palette = ForestPinePalette
    )

    // 2. Deep / Soft Dark (22)
    data object FreshCanopy : PrismColorTheme(
        id = "FRESH_CANOPY",
        label = "Fresh Canopy",
        subtitle = "Rainforest pine & spring leaf",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = FreshCanopyPalette
    )

    data object ForestMoss : PrismColorTheme(
        id = "FOREST_MOSS",
        label = "Forest Moss",
        subtitle = "Woodland olive & bright moss",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = ForestMossPalette
    )

    data object MochaRoast : PrismColorTheme(
        id = "MOCHA_ROAST",
        label = "Mocha Roast",
        subtitle = "Espresso cocoa & caramel",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = MochaRoastPalette
    )

    data object Sandstone : PrismColorTheme(
        id = "SANDSTONE",
        label = "Sandstone",
        subtitle = "Warm stone & desert ochre",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = SandstonePalette
    )

    data object SlateGraphite : PrismColorTheme(
        id = "SLATE_GRAPHITE",
        label = "Slate Graphite",
        subtitle = "Brushed steel & cool silver",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = SlateGraphitePalette
    )

    data object BurgundyVelvet : PrismColorTheme(
        id = "BURGUNDY_VELVET",
        label = "Burgundy Velvet",
        subtitle = "Plush merlot & ruby rose",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = BurgundyVelvetPalette
    )

    data object ArcticDusk : PrismColorTheme(
        id = "ARCTIC_DUSK",
        label = "Arctic Dusk",
        subtitle = "Nordic twilight & glacial sky",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = ArcticDuskPalette
    )

    data object DeepTeal : PrismColorTheme(
        id = "DEEP_TEAL",
        label = "Deep Teal",
        subtitle = "Petrol lagoon & seafoam teal",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = DeepTealPalette
    )

    data object CharcoalViolet : PrismColorTheme(
        id = "CHARCOAL_VIOLET",
        label = "Charcoal Violet",
        subtitle = "Smoky charcoal & soft lilac",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = CharcoalVioletPalette
    )

    data object EmberGlow : PrismColorTheme(
        id = "EMBER_GLOW",
        label = "Ember Glow",
        subtitle = "Volcanic hearth & ember flame",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = EmberGlowPalette
    )

    data object Nord : PrismColorTheme(
        id = "NORD",
        label = "Nord",
        subtitle = "Polar night slate & frost cyan",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = NordPalette
    )

    data object Dracula : PrismColorTheme(
        id = "DRACULA",
        label = "Dracula",
        subtitle = "Classic vampire charcoal & orchid purple",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = DraculaPalette
    )

    data object GruvboxDark : PrismColorTheme(
        id = "GRUVBOX_DARK",
        label = "Gruvbox (dark)",
        subtitle = "Retro groove charcoal & warm orange",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = GruvboxDarkPalette
    )

    data object CatppuccinMocha : PrismColorTheme(
        id = "CATPPUCCIN_MOCHA",
        label = "Catppuccin (mocha)",
        subtitle = "Soothing pastel mocha & soft mauve",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = CatppuccinMochaPalette
    )

    data object TokyoNight : PrismColorTheme(
        id = "TOKYO_NIGHT",
        label = "Tokyo Night",
        subtitle = "Downtown neon dusk & electric sky blue",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = TokyoNightPalette
    )

    data object RosePine : PrismColorTheme(
        id = "ROSE_PINE",
        label = "Rosé Pine",
        subtitle = "Soho pine dusk & muted iris",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = RosePinePalette
    )

    data object OneDark : PrismColorTheme(
        id = "ONE_DARK",
        label = "One Dark",
        subtitle = "Iconic studio slate & crystal blue",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = OneDarkPalette
    )

    data object Everforest : PrismColorTheme(
        id = "EVERFOREST",
        label = "Everforest",
        subtitle = "Misty woodland green & sage leaf",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = EverforestPalette
    )

    data object Kanagawa : PrismColorTheme(
        id = "KANAGAWA",
        label = "Kanagawa",
        subtitle = "Sumi ink charcoal & wave blue",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = KanagawaPalette
    )

    data object Aurora : PrismColorTheme(
        id = "AURORA",
        label = "Aurora",
        subtitle = "Indigo night sky & aurora rose",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = AuroraPalette
    )

    data object Bordeaux : PrismColorTheme(
        id = "BORDEAUX",
        label = "Bordeaux",
        subtitle = "Vintage wine reserve & burnished copper",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = BordeauxPalette
    )

    data object Espresso : PrismColorTheme(
        id = "ESPRESSO",
        label = "Espresso",
        subtitle = "Dark roasted bean & warm crema bronze",
        category = ThemeCategory.DEEP_SOFT_DARK,
        palette = EspressoPalette
    )

    // 3. Light / Soft Light (15)
    data object MinimalWhite : PrismColorTheme(
        id = "MINIMAL_WHITE",
        label = "Minimal White",
        subtitle = "Crisp white & cobalt blue",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = MinimalWhitePalette
    )

    data object RoseQuartz : PrismColorTheme(
        id = "ROSE_QUARTZ",
        label = "Rose Quartz",
        subtitle = "Soft blush & rose berry",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = RoseQuartzPalette
    )

    data object DaylightSky : PrismColorTheme(
        id = "DAYLIGHT_SKY",
        label = "Daylight Sky",
        subtitle = "Airy pale blue & cerulean",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = DaylightSkyPalette
    )

    data object SageLinen : PrismColorTheme(
        id = "SAGE_LINEN",
        label = "Sage Linen",
        subtitle = "Botanical linen & eucalyptus",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = SageLinenPalette
    )

    data object GoldenHour : PrismColorTheme(
        id = "GOLDEN_HOUR",
        label = "Golden Hour",
        subtitle = "Sunlit honey & warm amber",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = GoldenHourPalette
    )

    data object LavenderHaze : PrismColorTheme(
        id = "LAVENDER_HAZE",
        label = "Lavender Haze",
        subtitle = "Pastel mist & vibrant iris",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = LavenderHazePalette
    )

    data object ArcticMist : PrismColorTheme(
        id = "ARCTIC_MIST",
        label = "Arctic Mist",
        subtitle = "Glacial frost & Nordic teal",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = ArcticMistPalette
    )

    data object PeachBlossom : PrismColorTheme(
        id = "PEACH_BLOSSOM",
        label = "Peach Blossom",
        subtitle = "Warm apricot & coral bloom",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = PeachBlossomPalette
    )

    data object OceanBreeze : PrismColorTheme(
        id = "OCEAN_BREEZE",
        label = "Ocean Breeze",
        subtitle = "Sea-foam tint & marine cyan",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = OceanBreezePalette
    )

    data object WarmIvory : PrismColorTheme(
        id = "WARM_IVORY",
        label = "Warm Ivory",
        subtitle = "Parchment cream & bronze",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = WarmIvoryPalette
    )

    data object CatppuccinLatte : PrismColorTheme(
        id = "CATPPUCCIN_LATTE",
        label = "Catppuccin (latte)",
        subtitle = "Soothing daylight latte & lavender violet",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = CatppuccinLattePalette
    )

    data object SolarizedLight : PrismColorTheme(
        id = "SOLARIZED_LIGHT",
        label = "Solarized (light)",
        subtitle = "Warm solar parchment & classic cyan-blue",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = SolarizedLightPalette
    )

    data object Dawn : PrismColorTheme(
        id = "DAWN",
        label = "Dawn",
        subtitle = "Rose morning light & crimson berry",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = DawnPalette
    )

    data object SandDune : PrismColorTheme(
        id = "SAND_DUNE",
        label = "Sand",
        subtitle = "Warm desert sand & terracotta",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = SandDunePalette
    )

    data object SkyBreeze : PrismColorTheme(
        id = "SKY_BREEZE",
        label = "Sky",
        subtitle = "Crisp sky blue & bright azure",
        category = ThemeCategory.LIGHT_SOFT_LIGHT,
        palette = SkyBreezePalette
    )

    companion object {
        val default: PrismColorTheme
            get() = AmoledMidnight

        val all: List<PrismColorTheme> by lazy {
            listOf(
                // Dark / AMOLED (18)
                PrismPlayBrand,
                ClassicDark,
                GraphiteAmber,
                AmoledMidnight,
                ObsidianEmerald,
                RoyalViolet,
                SlateOcean,
                TiffanyNoir,
                CarbonCrimson,
                PhantomBlue,
                OnyxCopper,
                MidnightPlum,
                HighContrast,
                AmberTerminal,
                Synthwave,
                SolarizedDark,
                OceanDeep,
                ForestPine,
                // Deep / Soft Dark (22)
                FreshCanopy,
                ForestMoss,
                MochaRoast,
                Sandstone,
                SlateGraphite,
                BurgundyVelvet,
                ArcticDusk,
                DeepTeal,
                CharcoalViolet,
                EmberGlow,
                Nord,
                Dracula,
                GruvboxDark,
                CatppuccinMocha,
                TokyoNight,
                RosePine,
                OneDark,
                Everforest,
                Kanagawa,
                Aurora,
                Bordeaux,
                Espresso,
                // Light / Soft Light (15)
                MinimalWhite,
                RoseQuartz,
                DaylightSky,
                SageLinen,
                GoldenHour,
                LavenderHaze,
                ArcticMist,
                PeachBlossom,
                OceanBreeze,
                WarmIvory,
                CatppuccinLatte,
                SolarizedLight,
                Dawn,
                SandDune,
                SkyBreeze
            )
        }

        fun byCategory(category: ThemeCategory): List<PrismColorTheme> =
            all.filter { it.category == category }

        fun fromIdOrNull(id: String?): PrismColorTheme? {
            val normalized = id?.trim()
            if (normalized.isNullOrEmpty()) return null
            all.firstOrNull { it.id.equals(normalized, ignoreCase = true) }?.let { return it }
            // Graceful migration for legacy theme IDs and dictionary keys
            return when (normalized.uppercase()) {
                "GRAPHITE" -> GraphiteAmber
                "MIDNIGHT", "MIDNIGHT_BLUE", "AMOLED_BLACK", "OLED" -> AmoledMidnight
                "EMERALD" -> ObsidianEmerald
                "VIOLET" -> RoyalViolet
                "CRIMSON" -> CarbonCrimson
                "OCEAN" -> OceanDeep
                "FOREST" -> ForestPine
                "SUNSET" -> EmberGlow
                "LIGHT", "MINIMAL_LIGHT" -> MinimalWhite
                "DARK", "MINIMAL_DARK", "TRUE_DARK" -> ClassicDark
                "GRUVBOX" -> GruvboxDark
                "SOLARIZED" -> SolarizedDark
                "CATPPUCCIN" -> CatppuccinMocha
                "TOKYONIGHT" -> TokyoNight
                "ROSEPINE" -> RosePine
                "ONEDARK" -> OneDark
                "CONTRAST" -> HighContrast
                "LATTE" -> CatppuccinLatte
                "AMBER" -> AmberTerminal
                "SAND" -> SandDune
                "SKY" -> SkyBreeze
                "PRISM", "PRISMPLAY", "BRAND", "PRISM_PLAY_BRAND" -> PrismPlayBrand
                else -> null
            }
        }

        fun fromId(id: String?): PrismColorTheme = fromIdOrNull(id) ?: default
    }
}

/**
 * Derives high-contrast cinema-legible player overlay & sheet colors from the active [ThemeColorPalette].
 */
fun derivePlayerColors(palette: ThemeColorPalette): PlayerColorTokens {
    return if (palette.isDark) {
        PlayerColorTokens(
            background = palette.background,
            surface = palette.surface,
            surfaceElevated = palette.surfaceElevated,
            surfaceSubtle = palette.surfaceSubtle,
            overlayPill = palette.surface.copy(alpha = 0.88f),
            border = palette.border.copy(alpha = 0.65f),
            borderStrong = palette.border,
            textPrimary = palette.textPrimary,
            textSecondary = palette.textSecondary,
            textMuted = palette.textMuted,
            accent = palette.accent,
            secondaryAccent = palette.secondaryAccent,
            accentSoft = palette.accentSoft,
            onAccent = palette.onAccent,
            success = palette.success,
            warning = palette.warning,
            danger = palette.danger,
            trackInactive = Color(0x3DFFFFFF),
            trackBuffered = Color(0x66FFFFFF),
            scrimTop = palette.background.copy(alpha = 0.82f),
            scrimBottom = palette.background.copy(alpha = 0.90f)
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
            accent = palette.secondaryAccent,
            secondaryAccent = palette.accent,
            accentSoft = palette.accent.copy(alpha = 0.24f),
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

val DefaultPlayerColors = derivePlayerColors(AmoledMidnightPalette)

val LocalPrismColors = staticCompositionLocalOf<ThemeColorPalette> { AmoledMidnightPalette }
val LocalPlayerColors = staticCompositionLocalOf { DefaultPlayerColors }
val LocalVisualStyle = staticCompositionLocalOf { PrismVisualStyle.default }

/**
 * Theme-aware player palette accessed across player controls, gesture HUDs, and player sheets.
 * Automatically updates whenever the active [PrismColorTheme] changes.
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
