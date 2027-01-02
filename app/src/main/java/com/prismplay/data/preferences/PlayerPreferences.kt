package com.prismplay.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.prismplay.cast.CastDisconnectBehavior
import com.prismplay.cast.CastProtocolPreference
import com.prismplay.cast.CastSettingsConfig
import com.prismplay.player.AudioEqualizerMath
import com.prismplay.player.CustomizationCategory
import com.prismplay.player.DecoderPreference
import com.prismplay.player.DefaultAudioTrackMode
import com.prismplay.player.DefaultOrientationMode
import com.prismplay.player.EqualizerPreset
import com.prismplay.player.GestureAction
import com.prismplay.player.GestureSlot
import com.prismplay.player.HudControlId
import com.prismplay.player.HudPreset
import com.prismplay.player.LockUnlockMode
import com.prismplay.player.LockedAllowedControl
import com.prismplay.player.PlayerCustomizationCodecs
import com.prismplay.player.PreferredZoomMode
import com.prismplay.player.QuickMenuControlId
import com.prismplay.player.StatsOverlayField
import com.prismplay.player.VideoEnhancementConfig
import com.prismplay.player.VideoEnhancementPreset
import com.prismplay.ui.theme.AppThemeMode
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.theme.SubtitleFontOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "player_preferences")

enum class NavigationStyle(val label: String, val description: String) {
    FLOATING_PILL("Floating Pill", "Elevated pill bar with active highlight"),
    FLOATING_DOCK("Spotlight Dock", "Sculpted bottom dock with sliding spotlight & expanding active tab"),
    GLASS_CAPSULE("Sliding Capsule", "Rounded stadium rail with a spring-gliding filled active capsule"),
    NEON_HORIZON("Neon Horizon", "Sleek floating bar with a glowing bottom laser bar and radiant wash"),
    DETACHED_ISLANDS("Floating Islands", "Detached individual glass pods with spring-expanding active chip"),
    ELEVATED_ORBIT("Elevated Orbit", "Architectural bar with a raised circular orb that lifts the active icon"),
    MINIMAL_LINE("Minimal Line", "Ultra-clean low-profile bar with a crisp top accent bar and dot"),
    CYBER_BRACKET("Cyber Framing", "Futuristic tech bar with glowing corner brackets around the active tab"),
    HALO_RING("Halo Ring", "Frosted bar with a luminous dual-ring halo around the active icon"),
    SPLIT_DOCK("Split Twin Dock", "Symmetrical twin floating wing pods joined by an accent bridge"),
    CURVED_WAVE("Curved Wave", "Sculpted bar with a smooth rising wave arch under the active tab"),
    EXPANDABLE_BAR("Compact Switcher", "Collapsible capsule that expands on tap"),
    ANIMATED_GLASS_CAPSULE("Animated Glass Capsule", "Frosted glassmorphism rail with a luminous sliding prism capsule"),
    MINIMAL_UNDERLINE("Minimal Underline", "Clean floating bar with a precision sliding bottom underline & active glow"),
    EXPANDING_PILL("Expanding Active Pill", "Dynamic pill where the selected tab expands into an icon + label badge"),
    FLOATING_ROUNDED("Floating Rounded", "Sculpted soft-cornered bar with a smooth radial backdrop highlight"),
    COMPACT_ICON("Compact Icon Focus", "High-density icon-centric rail with crisp active ring & micro-dot"),
    MODERN_FROST("Modern Frosted Glass", "Layered translucent frosted bar with dual specular borders & sliding lens"),
    LIQUID_NAVIGATION("Liquid Navigation", "Gooey metaball accent bridge that stretches and flows across tabs"),
    MAGNETIC_UNDERLINE("Magnetic Underline", "Clean bar with an elastic stretching underline that snaps to the active tab"),
    MACOS_FLOATING_DOCK("Floating Dock", "Raised dock tiles with an elevated active icon & floating tooltip badge")
}

enum class NavigationPosition(val label: String) {
    BOTTOM("Bottom"),
    TOP("Top")
}

enum class SwipeScreenStyle(val label: String, val description: String) {
    DEPTH_ZOOM("Depth Zoom", "Subtle scale-down and smooth alpha crossfade"),
    SMOOTH_SLIDE("Clean Slide", "Crisp 1:1 edge-to-edge slide with zero distortion"),
    CUBE_3D("3D Cube", "Perspective 3D cube rotation along the shared screen edge"),
    CARD_STACK("Card Stack", "Incoming screen glides over a gently dimmed receding card"),
    PARALLAX_FADE("Cinema Parallax", "Soft horizontal parallax drift with deep focus fade"),
    TILT_CAROUSEL("Tilt Carousel", "Curved cover-flow tilt with radial perspective depth"),
    VERTICAL_LIFT("Vertical Lift", "Graceful upward lift arc as you swipe across tabs"),
    ACCORDION_FOLD("Accordion Fold", "Hinged horizontal fold compressing along the border"),
    FLIP_3D("3D Flip", "Dynamic mid-axis perspective flip with clean fade"),
    ROTATING_WHEEL("Dial Wheel", "Curved rotary wheel arc with smooth radial tilt"),
    BOOK_PAGE_CURL("Page Turn", "Book-like edge-hinged page flip with ambient depth"),
    GLIDE_CROSSFADE("Cinema Dissolve", "Seamless optical dissolve with subtle zoom focus"),
    ZOOM_OUT_DECK("Gallery Deck", "Pull-back gallery card framing during horizontal drag"),
    TAP_ONLY("Tap Only (Locked)", "Disable horizontal swiping; switch tabs via navigation bar");

    companion object {
        val default: SwipeScreenStyle = DEPTH_ZOOM

        fun fromNameOrNull(name: String?): SwipeScreenStyle? {
            val normalized = name?.trim()
            if (normalized.isNullOrEmpty()) return null
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) }
        }

        fun fromName(name: String?): SwipeScreenStyle = fromNameOrNull(name) ?: default
    }
}

enum class StreamBufferMode(
    val label: String,
    val shortLabel: String,
    val description: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val playbackBufferMs: Int,
    val rebufferMs: Int,
    val backBufferMs: Int,
    val maxAutoBitrateBps: Int?,
    val maxAutoHeight: Int?
) {
    BALANCED(
        label = "Balanced Anti-Buffer",
        shortLabel = "Balanced",
        description = "20s–75s ahead buffer & 30s back-buffer for smooth streaming",
        minBufferMs = 20_000,
        maxBufferMs = 75_000,
        playbackBufferMs = 1_500,
        rebufferMs = 3_500,
        backBufferMs = 30_000,
        maxAutoBitrateBps = null,
        maxAutoHeight = null
    ),
    LOW_INTERNET(
        label = "Low Internet Mode",
        shortLabel = "Low Net",
        description = "Deep 30s–100s buffer + adaptive 480p cap to prevent stalls on slow connections",
        minBufferMs = 30_000,
        maxBufferMs = 100_000,
        playbackBufferMs = 2_500,
        rebufferMs = 5_000,
        backBufferMs = 30_000,
        maxAutoBitrateBps = 1_200_000,
        maxAutoHeight = 480
    ),
    FAST_START(
        label = "Instant Start",
        shortLabel = "Fast Start",
        description = "8s–45s buffer with ultra-fast 0.8s launch on strong Wi-Fi",
        minBufferMs = 8_000,
        maxBufferMs = 45_000,
        playbackBufferMs = 800,
        rebufferMs = 1_500,
        backBufferMs = 15_000,
        maxAutoBitrateBps = null,
        maxAutoHeight = null
    )
}

enum class StreamingQualityLimit(
    val label: String,
    val shortLabel: String,
    val description: String,
    val maxHeight: Int?,
    val maxBitrateBps: Int?
) {
    AUTO(
        label = "Auto (Unlimited)",
        shortLabel = "Auto",
        description = "Adapts freely to available bandwidth",
        maxHeight = null,
        maxBitrateBps = null
    ),
    CAP_480P(
        label = "480p Cap (Low Data & Stable)",
        shortLabel = "480p Cap",
        description = "Caps adaptive streaming at <=480p for stability & low RAM/data",
        maxHeight = 480,
        maxBitrateBps = 1_200_000
    ),
    CAP_720P(
        label = "720p HD Cap",
        shortLabel = "720p Cap",
        description = "Caps adaptive streaming at <=720p HD",
        maxHeight = 720,
        maxBitrateBps = 2_800_000
    ),
    CAP_1080P(
        label = "1080p Full HD Cap",
        shortLabel = "1080p Cap",
        description = "Caps adaptive streaming at <=1080p",
        maxHeight = 1080,
        maxBitrateBps = 6_000_000
    )
}

val DEFAULT_NAV_ORDER = listOf("HOME", "DISCOVER", "LIBRARY", "PLAYLISTS", "ONLINE", "IPTV")

data class PlayerSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val colorTheme: PrismColorTheme = PrismColorTheme.default,
    val visualStyle: PrismVisualStyle = PrismVisualStyle.default,
    val userStoreTheme: PrismColorTheme? = null,
    val streamBufferMode: StreamBufferMode = StreamBufferMode.BALANCED,
    val streamingQualityLimit: StreamingQualityLimit = StreamingQualityLimit.CAP_480P,
    val defaultSpeed: Float = 1.0f,
    val temporarySpeed: Float = 2.0f,
    val seekDurationSec: Int = 10,
    val gestureBrightness: Boolean = true,
    val gestureVolume: Boolean = true,
    val gestureSeek: Boolean = true,
    val keepScreenAwake: Boolean = true,
    val resumePlayback: Boolean = true,
    val controlsTimeoutSec: Int = 4,
    val defaultAspectRatio: String = "BEST_FIT",
    val videoUnderNotch: Boolean = true,
    val subtitleFontSize: Int = 18,
    val subtitleTextColor: String = "#FFFFFF",
    val subtitleBackgroundColor: String = "#80000000",
    val subtitlePosition: String = "BOTTOM",
    val subtitleEdgeType: String = "OUTLINE",
    val subtitleFont: String = SubtitleFontOption.ARCHIVO_BLACK.id,
    val subtitleFontWeight: String = "DEFAULT",
    val subtitleBackgroundOpacity: Int = -1,
    // Customizable Floating Navigation Preferences
    val navStyle: NavigationStyle = NavigationStyle.FLOATING_PILL,
    val swipeScreenStyle: SwipeScreenStyle = SwipeScreenStyle.DEPTH_ZOOM,
    val navPosition: NavigationPosition = NavigationPosition.BOTTOM,
    val navCompactMode: Boolean = false,
    val navShowLabels: Boolean = true,
    val navOrder: List<String> = DEFAULT_NAV_ORDER,
    val navHiddenItems: Set<String> = emptySet(),
    // 10-Band Audio Equalizer & Bass Booster Persistence
    val eqEnabled: Boolean = false,
    val eqPreset: String = EqualizerPreset.NORMAL.id,
    val eqBandLevelsDb: List<Float> = EqualizerPreset.NORMAL.defaultBandsDb,
    val eqCustomBandLevelsDb: List<Float> = EqualizerPreset.NORMAL.defaultBandsDb,
    val eqBassBoostPercent: Int = 0,
    // Independent Picture-in-Picture (PiP) Subtitle Customization (preserves classic compact white-on-black defaults)
    val pipSubtitleFont: String = SubtitleFontOption.ROBOTO.id,
    val pipSubtitleFontSize: Int = 11,
    val pipSubtitleTextColor: String = "#FFFFFF",
    val pipSubtitleBackgroundColor: String = "#000000",
    val pipSubtitleBackgroundOpacity: Int = 80,
    val pipSubtitleEdgeType: String = "NONE",
    val pipSubtitlePosition: String = "BOTTOM",
    val pipSubtitleFontWeight: String = "NORMAL",
    // Playback Statistics Overlay Preferences
    val statsVisibleFields: Set<String> = StatsOverlayField.DEFAULT_VISIBLE_IDS,
    val statsOverlayCompact: Boolean = false,
    // Real-Time Video Enhancement Preferences
    val videoEnhancementPreset: String = VideoEnhancementPreset.NORMAL.id,
    val videoBrightness: Float = 0f,
    val videoContrast: Float = 1.0f,
    val videoSaturation: Float = 1.0f,
    val videoGamma: Float = 1.0f,
    val videoTemperature: Float = 0f,
    val videoSharpening: Float = 0f,
    val videoNightModeEnabled: Boolean = false,
    val videoNightModeIntensity: Float = com.prismplay.player.NightModePreset.NIGHT.intensity,
    val rememberVideoAdjustments: Boolean = true,
    // Screen & Control Lock Preferences
    val lockUnlockMode: String = LockUnlockMode.TAP_BUTTON.id,
    val lockRequireConfirmation: Boolean = false,
    val lockAllowedControls: Set<String> = LockedAllowedControl.DEFAULT_ALLOWED_IDS,
    // Player HUD & Quick Menu Customization
    val hudPreset: String = HudPreset.EASY.id,
    val hudDockOrder: List<String> = HudControlId.DEFAULT_DOCK_ORDER,
    val hudHiddenControls: Set<String> = HudPreset.EASY.hiddenControls,
    val hudVisibleOptionalDockControls: Set<String> = emptySet(),
    val quickMenuHiddenControls: Set<String> = emptySet(),
    // Gesture Customization
    val gestureActionMap: Map<String, String> = GestureSlot.DEFAULT_ACTION_MAP,
    val gestureSensitivity: Float = 1.0f,
    val gesturePinchZoom: Boolean = true,
    val gestureLongPress: Boolean = true,
    val gestureDoubleTap: Boolean = true,
    // Audio, Subtitle, Video & Playback Customization Defaults
    val defaultAudioTrackMode: String = DefaultAudioTrackMode.AUTO.id,
    val preferredAudioLanguage: String = "",
    val lastSelectedAudioLanguage: String = "",
    val defaultSubtitlesEnabled: Boolean = true,
    val preferredSubtitleLanguage: String = "",
    val defaultSubtitleDelayMs: Long = 0L,
    val defaultPlayerBrightness: Float = -1f,
    val preferredZoomMode: String = PreferredZoomMode.DEFAULT_1X.id,
    val lastVideoZoomScale: Float = 1.0f,
    val defaultOrientationMode: String = DefaultOrientationMode.AUTO.id,
    val autoResumeOnReopen: Boolean = true,
    val autoPlayNextEnabled: Boolean = true,
    val decoderPreference: String = DecoderPreference.AUTO.id,
    val enableScrubThumbnails: Boolean = true,
    // In-Player IPTV Channel Zapper & Overlay Preferences
    val iptvSwipeChannelSwitch: Boolean = true,
    val iptvChannelInfoDurationSec: Int = 4,
    // TV Casting (Chromecast & DLNA) Preferences
    val castDiscoveryEnabled: Boolean = true,
    val castAutoDiscoverOnOpen: Boolean = true,
    val castStopDiscoveryOnClose: Boolean = true,
    val castPreferredProtocol: String = CastProtocolPreference.AUTO.id,
    val castDisconnectBehavior: String = CastDisconnectBehavior.STOP_AND_RESUME_LOCAL.id
) {
    fun effectiveMainSubtitleFontWeight(): androidx.compose.ui.text.font.FontWeight? =
        when {
            subtitleFontWeight.equals("BOLD", ignoreCase = true) -> androidx.compose.ui.text.font.FontWeight.Bold
            subtitleFontWeight.equals("NORMAL", ignoreCase = true) -> androidx.compose.ui.text.font.FontWeight.Normal
            else -> null
        }

    fun effectiveMainBackgroundOpacityPercent(): Int? =
        if (subtitleBackgroundOpacity in 0..100) subtitleBackgroundOpacity else null

    fun resolvedMainBackgroundOpacitySliderValue(): Int {
        if (subtitleBackgroundOpacity in 0..100) return subtitleBackgroundOpacity
        return try {
            val alpha = android.graphics.Color.alpha(android.graphics.Color.parseColor(subtitleBackgroundColor))
            ((alpha / 255f) * 100f).toInt().coerceIn(0, 100)
        } catch (_: Exception) {
            50
        }
    }

    fun toPipSubtitleStyle(): PipSubtitleStyle = PipSubtitleStyle(
        fontSizeSp = pipSubtitleFontSize.coerceIn(9, 20),
        textColorHex = pipSubtitleTextColor,
        backgroundColorHex = pipSubtitleBackgroundColor,
        backgroundOpacityPercent = pipSubtitleBackgroundOpacity.coerceIn(0, 100),
        edgeType = pipSubtitleEdgeType,
        position = pipSubtitlePosition,
        subtitleFontId = pipSubtitleFont,
        fontWeightMode = pipSubtitleFontWeight
    )

    fun toVideoEnhancementConfig(): VideoEnhancementConfig = VideoEnhancementConfig(
        preset = VideoEnhancementPreset.fromId(videoEnhancementPreset),
        brightness = videoBrightness,
        contrast = videoContrast,
        saturation = videoSaturation,
        gamma = videoGamma,
        temperature = videoTemperature,
        sharpening = videoSharpening,
        nightModeEnabled = videoNightModeEnabled,
        nightModeIntensity = videoNightModeIntensity
    ).clamped()

    fun resolvedLockUnlockMode(): LockUnlockMode = LockUnlockMode.fromId(lockUnlockMode)

    fun isLockedControlAllowed(control: LockedAllowedControl): Boolean = control.id in lockAllowedControls

    fun isHudControlVisible(control: HudControlId): Boolean =
        if (control.defaultVisible) {
            control.id !in hudHiddenControls
        } else {
            control.id in hudVisibleOptionalDockControls
        }

    fun isQuickMenuControlVisible(control: QuickMenuControlId): Boolean = control.id !in quickMenuHiddenControls

    fun resolvedHudPreset(): HudPreset = HudPreset.fromId(hudPreset)

    fun resolvedHudDockControls(): List<HudControlId> {
        val ordered = HudControlId.sanitizeDockOrder(hudDockOrder)
            .mapNotNull { HudControlId.fromId(it) }
            .filter { it.isDockControl && isHudControlVisible(it) }
        return if (ordered.isEmpty()) listOf(HudControlId.TOOLS) else ordered
    }

    fun resolvedGestureAction(slot: GestureSlot): GestureAction {
        val mapped = GestureAction.fromId(gestureActionMap[slot.id] ?: slot.defaultAction.id)
        val safeMapped = if (mapped in slot.supportedActions) mapped else slot.defaultAction
        return when (slot) {
            GestureSlot.DOUBLE_TAP_LEFT,
            GestureSlot.DOUBLE_TAP_CENTER,
            GestureSlot.DOUBLE_TAP_RIGHT -> if (!gestureDoubleTap) GestureAction.NONE else safeMapped
            GestureSlot.VERTICAL_SWIPE_LEFT -> when (safeMapped) {
                GestureAction.BRIGHTNESS -> if (gestureBrightness) safeMapped else GestureAction.NONE
                GestureAction.VOLUME -> if (gestureVolume) safeMapped else GestureAction.NONE
                else -> safeMapped
            }
            GestureSlot.VERTICAL_SWIPE_RIGHT -> when (safeMapped) {
                GestureAction.VOLUME -> if (gestureVolume) safeMapped else GestureAction.NONE
                GestureAction.BRIGHTNESS -> if (gestureBrightness) safeMapped else GestureAction.NONE
                else -> safeMapped
            }
            GestureSlot.HORIZONTAL_SWIPE -> if (!gestureSeek) GestureAction.NONE else safeMapped
            GestureSlot.PINCH_ZOOM -> if (!gesturePinchZoom) GestureAction.NONE else safeMapped
            GestureSlot.LONG_PRESS -> if (!gestureLongPress) GestureAction.NONE else safeMapped
        }
    }

    fun resolvedDecoderPreference(): DecoderPreference = DecoderPreference.fromId(decoderPreference)

    fun resolvedDefaultOrientation(): DefaultOrientationMode = DefaultOrientationMode.fromId(defaultOrientationMode)

    fun resolvedPreferredZoomMode(): PreferredZoomMode = PreferredZoomMode.fromId(preferredZoomMode)

    fun resolvedDefaultAudioTrackMode(): DefaultAudioTrackMode = DefaultAudioTrackMode.fromId(defaultAudioTrackMode)

    fun resolvedCastProtocolPreference(): CastProtocolPreference = CastProtocolPreference.fromId(castPreferredProtocol)

    fun resolvedCastDisconnectBehavior(): CastDisconnectBehavior = CastDisconnectBehavior.fromId(castDisconnectBehavior)

    fun toCastSettingsConfig(): CastSettingsConfig = CastSettingsConfig(
        discoveryEnabled = castDiscoveryEnabled,
        autoDiscoverOnOpen = castAutoDiscoverOnOpen,
        stopDiscoveryOnClose = castStopDiscoveryOnClose,
        preferredProtocol = resolvedCastProtocolPreference(),
        disconnectBehavior = resolvedCastDisconnectBehavior()
    )
}

data class PipSubtitleStyle(
    val fontSizeSp: Int = 11,
    val textColorHex: String = "#FFFFFF",
    val backgroundColorHex: String = "#000000",
    val backgroundOpacityPercent: Int = 80,
    val edgeType: String = "NONE",
    val position: String = "BOTTOM",
    val subtitleFontId: String = SubtitleFontOption.ROBOTO.id,
    val fontWeightMode: String = "NORMAL"
) {
    val isBoldWeight: Boolean get() = fontWeightMode.equals("BOLD", ignoreCase = true)

    fun effectiveComposeFontWeight(): androidx.compose.ui.text.font.FontWeight =
        if (isBoldWeight) androidx.compose.ui.text.font.FontWeight.Bold
        else androidx.compose.ui.text.font.FontWeight.Normal

    fun resolvedBackgroundColorInt(): Int {
        val baseColor = try {
            android.graphics.Color.parseColor(backgroundColorHex)
        } catch (_: Exception) {
            android.graphics.Color.BLACK
        }
        val alpha = ((backgroundOpacityPercent.coerceIn(0, 100) / 100f) * 255f).toInt().coerceIn(0, 255)
        return android.graphics.Color.argb(
            alpha,
            android.graphics.Color.red(baseColor),
            android.graphics.Color.green(baseColor),
            android.graphics.Color.blue(baseColor)
        )
    }

    fun resolvedTextColorInt(): Int {
        return try {
            android.graphics.Color.parseColor(textColorHex)
        } catch (_: Exception) {
            android.graphics.Color.WHITE
        }
    }

    companion object {
        val DEFAULT = PipSubtitleStyle()
    }
}

data class StartupUiHints(
    val continueWatchingCount: Int = 0,
    val historyCount: Int = 0,
    val favoritesCount: Int = 0,
    val bookmarksCount: Int = 0,
    val playlistsCount: Int = 0,
    val localVideoCount: Int = 0,
    val localAudioCount: Int = 0,
    val iptvPlaylistsCount: Int = 0,
    val iptvChannelsCount: Int = 0
)

class PlayerPreferences(private val context: Context) {
    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_COLOR_THEME = stringPreferencesKey("color_theme")
        private val KEY_USER_STORE_THEME = stringPreferencesKey("user_store_color_theme")
        private val KEY_VISUAL_STYLE = stringPreferencesKey("visual_style")
        private val KEY_STREAM_BUFFER_MODE = stringPreferencesKey("stream_buffer_mode")
        private val KEY_STREAMING_QUALITY_LIMIT = stringPreferencesKey("streaming_quality_limit")
        private val KEY_DEFAULT_SPEED = floatPreferencesKey("default_speed")
        private val KEY_TEMP_SPEED = floatPreferencesKey("temporary_speed")
        private val KEY_SEEK_DURATION = intPreferencesKey("seek_duration_sec")
        private val KEY_GESTURE_BRIGHTNESS = booleanPreferencesKey("gesture_brightness")
        private val KEY_GESTURE_VOLUME = booleanPreferencesKey("gesture_volume")
        private val KEY_GESTURE_SEEK = booleanPreferencesKey("gesture_seek")
        private val KEY_KEEP_AWAKE = booleanPreferencesKey("keep_awake")
        private val KEY_RESUME_PLAYBACK = booleanPreferencesKey("resume_playback")
        private val KEY_CONTROLS_TIMEOUT = intPreferencesKey("controls_timeout_sec")
        private val KEY_ASPECT_RATIO = stringPreferencesKey("default_aspect_ratio")
        private val KEY_VIDEO_UNDER_NOTCH = booleanPreferencesKey("video_under_notch")
        private val KEY_SUB_FONT_SIZE = intPreferencesKey("subtitle_font_size")
        private val KEY_SUB_COLOR = stringPreferencesKey("subtitle_text_color")
        private val KEY_SUB_BG = stringPreferencesKey("subtitle_bg_color")
        private val KEY_SUB_POS = stringPreferencesKey("subtitle_position")
        private val KEY_SUB_EDGE = stringPreferencesKey("subtitle_edge_type")
        private val KEY_SUB_FONT = stringPreferencesKey("subtitle_font_family")
        private val KEY_SUB_WEIGHT = stringPreferencesKey("subtitle_font_weight")
        private val KEY_SUB_BG_OPACITY = intPreferencesKey("subtitle_bg_opacity")

        private val KEY_NAV_STYLE = stringPreferencesKey("nav_style")
        private val KEY_SWIPE_SCREEN_STYLE = stringPreferencesKey("swipe_screen_style")
        private val KEY_NAV_POSITION = stringPreferencesKey("nav_position")
        private val KEY_NAV_COMPACT = booleanPreferencesKey("nav_compact_mode")
        private val KEY_NAV_SHOW_LABELS = booleanPreferencesKey("nav_show_labels")
        private val KEY_NAV_ORDER = stringPreferencesKey("nav_order")
        private val KEY_NAV_HIDDEN = stringPreferencesKey("nav_hidden")

        private val KEY_EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        private val KEY_EQ_PRESET = stringPreferencesKey("eq_preset")
        private val KEY_EQ_BANDS = stringPreferencesKey("eq_bands_db")
        private val KEY_EQ_CUSTOM_BANDS = stringPreferencesKey("eq_custom_bands_db")
        private val KEY_EQ_BASS_BOOST = intPreferencesKey("eq_bass_boost_percent")

        private val KEY_PIP_SUB_FONT = stringPreferencesKey("pip_subtitle_font_family")
        private val KEY_PIP_SUB_SIZE = intPreferencesKey("pip_subtitle_font_size")
        private val KEY_PIP_SUB_COLOR = stringPreferencesKey("pip_subtitle_text_color")
        private val KEY_PIP_SUB_BG = stringPreferencesKey("pip_subtitle_bg_color")
        private val KEY_PIP_SUB_BG_OPACITY = intPreferencesKey("pip_subtitle_bg_opacity")
        private val KEY_PIP_SUB_EDGE = stringPreferencesKey("pip_subtitle_edge_type")
        private val KEY_PIP_SUB_POS = stringPreferencesKey("pip_subtitle_position")
        private val KEY_PIP_SUB_WEIGHT = stringPreferencesKey("pip_subtitle_font_weight")

        private val KEY_STATS_VISIBLE_FIELDS = stringPreferencesKey("stats_visible_fields")
        private val KEY_STATS_COMPACT = booleanPreferencesKey("stats_overlay_compact")
        private val KEY_VIDEO_ENH_PRESET = stringPreferencesKey("video_enhancement_preset")
        private val KEY_VIDEO_BRIGHTNESS = floatPreferencesKey("video_brightness")
        private val KEY_VIDEO_CONTRAST = floatPreferencesKey("video_contrast")
        private val KEY_VIDEO_SATURATION = floatPreferencesKey("video_saturation")
        private val KEY_VIDEO_GAMMA = floatPreferencesKey("video_gamma")
        private val KEY_VIDEO_TEMPERATURE = floatPreferencesKey("video_temperature")
        private val KEY_VIDEO_SHARPENING = floatPreferencesKey("video_sharpening")
        private val KEY_VIDEO_NIGHT_MODE_ENABLED = booleanPreferencesKey("video_night_mode_enabled")
        private val KEY_VIDEO_NIGHT_MODE_INTENSITY = floatPreferencesKey("video_night_mode_intensity")
        private val KEY_REMEMBER_VIDEO_ADJ = booleanPreferencesKey("remember_video_adjustments")
        private val KEY_LOCK_UNLOCK_MODE = stringPreferencesKey("lock_unlock_mode")
        private val KEY_LOCK_CONFIRM = booleanPreferencesKey("lock_require_confirmation")
        private val KEY_LOCK_ALLOWED_CONTROLS = stringPreferencesKey("lock_allowed_controls")
        private val KEY_HUD_PRESET = stringPreferencesKey("hud_preset")
        private val KEY_HUD_DOCK_ORDER = stringPreferencesKey("hud_dock_order")
        private val KEY_HUD_HIDDEN_CONTROLS = stringPreferencesKey("hud_hidden_controls")
        private val KEY_HUD_VISIBLE_OPTIONAL_DOCK = stringPreferencesKey("hud_visible_optional_dock_controls")
        private val KEY_QUICK_MENU_HIDDEN = stringPreferencesKey("quick_menu_hidden_controls")
        private val KEY_GESTURE_ACTION_MAP = stringPreferencesKey("gesture_action_map")
        private val KEY_GESTURE_SENSITIVITY = floatPreferencesKey("gesture_sensitivity")
        private val KEY_GESTURE_PINCH_ZOOM = booleanPreferencesKey("gesture_pinch_zoom")
        private val KEY_GESTURE_LONG_PRESS = booleanPreferencesKey("gesture_long_press")
        private val KEY_GESTURE_DOUBLE_TAP = booleanPreferencesKey("gesture_double_tap")
        private val KEY_DEFAULT_AUDIO_MODE = stringPreferencesKey("default_audio_track_mode")
        private val KEY_PREFERRED_AUDIO_LANG = stringPreferencesKey("preferred_audio_language")
        private val KEY_LAST_AUDIO_LANG = stringPreferencesKey("last_selected_audio_language")
        private val KEY_DEFAULT_SUBS_ENABLED = booleanPreferencesKey("default_subtitles_enabled")
        private val KEY_PREFERRED_SUB_LANG = stringPreferencesKey("preferred_subtitle_language")
        private val KEY_DEFAULT_SUB_DELAY_MS = longPreferencesKey("default_subtitle_delay_ms")
        private val KEY_DEFAULT_PLAYER_BRIGHTNESS = floatPreferencesKey("default_player_brightness")
        private val KEY_PREFERRED_ZOOM_MODE = stringPreferencesKey("preferred_zoom_mode")
        private val KEY_LAST_ZOOM_SCALE = floatPreferencesKey("last_video_zoom_scale")
        private val KEY_DEFAULT_ORIENTATION = stringPreferencesKey("default_orientation_mode")
        private val KEY_AUTO_RESUME = booleanPreferencesKey("auto_resume_on_reopen")
        private val KEY_AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next_enabled")
        private val KEY_DECODER_PREF = stringPreferencesKey("decoder_preference")
        private val KEY_ENABLE_SCRUB_THUMBNAILS = booleanPreferencesKey("enable_scrub_thumbnails")
        private val KEY_IPTV_SWIPE_CHANNEL_SWITCH = booleanPreferencesKey("iptv_swipe_channel_switch")
        private val KEY_IPTV_CHANNEL_INFO_DURATION = intPreferencesKey("iptv_channel_info_duration_sec")
        private val KEY_CAST_DISCOVERY_ENABLED = booleanPreferencesKey("cast_discovery_enabled")
        private val KEY_CAST_AUTO_DISCOVER_ON_OPEN = booleanPreferencesKey("cast_auto_discover_on_open")
        private val KEY_CAST_STOP_DISCOVERY_ON_CLOSE = booleanPreferencesKey("cast_stop_discovery_on_close")
        private val KEY_CAST_PREFERRED_PROTOCOL = stringPreferencesKey("cast_preferred_protocol")
        private val KEY_CAST_DISCONNECT_BEHAVIOR = stringPreferencesKey("cast_disconnect_behavior")

        private const val STARTUP_SNAPSHOT_PREFS = "prism_startup_ui_snapshot"
        private const val SNAP_HAS_SNAPSHOT = "has_snapshot"
        private const val SNAP_THEME_MODE = "theme_mode"
        private const val SNAP_COLOR_THEME = "color_theme"
        private const val SNAP_USER_STORE_THEME = "user_store_color_theme"
        private const val SNAP_VISUAL_STYLE = "visual_style"
        private const val SNAP_STREAM_BUFFER_MODE = "stream_buffer_mode"
        private const val SNAP_STREAMING_QUALITY_LIMIT = "streaming_quality_limit"
        private const val SNAP_DEFAULT_SPEED = "default_speed"
        private const val SNAP_TEMP_SPEED = "temporary_speed"
        private const val SNAP_SEEK_DURATION = "seek_duration_sec"
        private const val SNAP_GESTURE_BRIGHTNESS = "gesture_brightness"
        private const val SNAP_GESTURE_VOLUME = "gesture_volume"
        private const val SNAP_GESTURE_SEEK = "gesture_seek"
        private const val SNAP_KEEP_AWAKE = "keep_awake"
        private const val SNAP_RESUME_PLAYBACK = "resume_playback"
        private const val SNAP_CONTROLS_TIMEOUT = "controls_timeout_sec"
        private const val SNAP_ASPECT_RATIO = "default_aspect_ratio"
        private const val SNAP_VIDEO_UNDER_NOTCH = "video_under_notch"
        private const val SNAP_SUB_FONT_SIZE = "subtitle_font_size"
        private const val SNAP_SUB_COLOR = "subtitle_text_color"
        private const val SNAP_SUB_BG = "subtitle_bg_color"
        private const val SNAP_SUB_POS = "subtitle_position"
        private const val SNAP_SUB_EDGE = "subtitle_edge_type"
        private const val SNAP_SUB_FONT = "subtitle_font_family"
        private const val SNAP_SUB_WEIGHT = "subtitle_font_weight"
        private const val SNAP_SUB_BG_OPACITY = "subtitle_bg_opacity"
        private const val SNAP_NAV_STYLE = "nav_style"
        private const val SNAP_SWIPE_SCREEN_STYLE = "swipe_screen_style"
        private const val SNAP_NAV_POSITION = "nav_position"
        private const val SNAP_NAV_COMPACT = "nav_compact_mode"
        private const val SNAP_NAV_SHOW_LABELS = "nav_show_labels"
        private const val SNAP_NAV_ORDER = "nav_order"
        private const val SNAP_NAV_HIDDEN = "nav_hidden"
        private const val SNAP_EQ_ENABLED = "eq_enabled"
        private const val SNAP_EQ_PRESET = "eq_preset"
        private const val SNAP_EQ_BANDS = "eq_bands_db"
        private const val SNAP_EQ_CUSTOM_BANDS = "eq_custom_bands_db"
        private const val SNAP_EQ_BASS_BOOST = "eq_bass_boost_percent"
        private const val SNAP_PIP_SUB_FONT = "pip_subtitle_font_family"
        private const val SNAP_PIP_SUB_SIZE = "pip_subtitle_font_size"
        private const val SNAP_PIP_SUB_COLOR = "pip_subtitle_text_color"
        private const val SNAP_PIP_SUB_BG = "pip_subtitle_bg_color"
        private const val SNAP_PIP_SUB_BG_OPACITY = "pip_subtitle_bg_opacity"
        private const val SNAP_PIP_SUB_EDGE = "pip_subtitle_edge_type"
        private const val SNAP_PIP_SUB_POS = "pip_subtitle_position"
        private const val SNAP_PIP_SUB_WEIGHT = "pip_subtitle_font_weight"

        private const val SNAP_STATS_VISIBLE_FIELDS = "stats_visible_fields"
        private const val SNAP_STATS_COMPACT = "stats_overlay_compact"
        private const val SNAP_VIDEO_ENH_PRESET = "video_enhancement_preset"
        private const val SNAP_VIDEO_BRIGHTNESS = "video_brightness"
        private const val SNAP_VIDEO_CONTRAST = "video_contrast"
        private const val SNAP_VIDEO_SATURATION = "video_saturation"
        private const val SNAP_VIDEO_GAMMA = "video_gamma"
        private const val SNAP_VIDEO_TEMPERATURE = "video_temperature"
        private const val SNAP_VIDEO_SHARPENING = "video_sharpening"
        private const val SNAP_VIDEO_NIGHT_MODE_ENABLED = "video_night_mode_enabled"
        private const val SNAP_VIDEO_NIGHT_MODE_INTENSITY = "video_night_mode_intensity"
        private const val SNAP_REMEMBER_VIDEO_ADJ = "remember_video_adjustments"
        private const val SNAP_LOCK_UNLOCK_MODE = "lock_unlock_mode"
        private const val SNAP_LOCK_CONFIRM = "lock_require_confirmation"
        private const val SNAP_LOCK_ALLOWED_CONTROLS = "lock_allowed_controls"
        private const val SNAP_HUD_PRESET = "hud_preset"
        private const val SNAP_HUD_DOCK_ORDER = "hud_dock_order"
        private const val SNAP_HUD_HIDDEN_CONTROLS = "hud_hidden_controls"
        private const val SNAP_HUD_VISIBLE_OPTIONAL_DOCK = "hud_visible_optional_dock_controls"
        private const val SNAP_QUICK_MENU_HIDDEN = "quick_menu_hidden_controls"
        private const val SNAP_GESTURE_ACTION_MAP = "gesture_action_map"
        private const val SNAP_GESTURE_SENSITIVITY = "gesture_sensitivity"
        private const val SNAP_GESTURE_PINCH_ZOOM = "gesture_pinch_zoom"
        private const val SNAP_GESTURE_LONG_PRESS = "gesture_long_press"
        private const val SNAP_GESTURE_DOUBLE_TAP = "gesture_double_tap"
        private const val SNAP_DEFAULT_AUDIO_MODE = "default_audio_track_mode"
        private const val SNAP_PREFERRED_AUDIO_LANG = "preferred_audio_language"
        private const val SNAP_LAST_AUDIO_LANG = "last_selected_audio_language"
        private const val SNAP_DEFAULT_SUBS_ENABLED = "default_subtitles_enabled"
        private const val SNAP_PREFERRED_SUB_LANG = "preferred_subtitle_language"
        private const val SNAP_DEFAULT_SUB_DELAY_MS = "default_subtitle_delay_ms"
        private const val SNAP_DEFAULT_PLAYER_BRIGHTNESS = "default_player_brightness"
        private const val SNAP_PREFERRED_ZOOM_MODE = "preferred_zoom_mode"
        private const val SNAP_LAST_ZOOM_SCALE = "last_video_zoom_scale"
        private const val SNAP_DEFAULT_ORIENTATION = "default_orientation_mode"
        private const val SNAP_AUTO_RESUME = "auto_resume_on_reopen"
        private const val SNAP_AUTO_PLAY_NEXT = "auto_play_next_enabled"
        private const val SNAP_DECODER_PREF = "decoder_preference"
        private const val SNAP_ENABLE_SCRUB_THUMBNAILS = "enable_scrub_thumbnails"
        private const val SNAP_IPTV_SWIPE_CHANNEL_SWITCH = "iptv_swipe_channel_switch"
        private const val SNAP_IPTV_CHANNEL_INFO_DURATION = "iptv_channel_info_duration_sec"
        private const val SNAP_CAST_DISCOVERY_ENABLED = "cast_discovery_enabled"
        private const val SNAP_CAST_AUTO_DISCOVER_ON_OPEN = "cast_auto_discover_on_open"
        private const val SNAP_CAST_STOP_DISCOVERY_ON_CLOSE = "cast_stop_discovery_on_close"
        private const val SNAP_CAST_PREFERRED_PROTOCOL = "cast_preferred_protocol"
        private const val SNAP_CAST_DISCONNECT_BEHAVIOR = "cast_disconnect_behavior"

        private const val HINT_CONTINUE_WATCHING_COUNT = "hint_continue_watching_count"
        private const val HINT_HISTORY_COUNT = "hint_history_count"
        private const val HINT_FAVORITES_COUNT = "hint_favorites_count"
        private const val HINT_BOOKMARKS_COUNT = "hint_bookmarks_count"
        private const val HINT_PLAYLISTS_COUNT = "hint_playlists_count"
        private const val HINT_LOCAL_VIDEO_COUNT = "hint_local_video_count"
        private const val HINT_LOCAL_AUDIO_COUNT = "hint_local_audio_count"
        private const val HINT_IPTV_PLAYLISTS_COUNT = "hint_iptv_playlists_count"
        private const val HINT_IPTV_CHANNELS_COUNT = "hint_iptv_channels_count"
    }

    private val appContext: Context = context.applicationContext ?: context
    private val startupSnapshotPrefs = appContext.getSharedPreferences(
        STARTUP_SNAPSHOT_PREFS,
        Context.MODE_PRIVATE
    )

    private fun parseNavOrder(rawOrder: String?): List<String> {
        return if (rawOrder.isNullOrBlank()) {
            DEFAULT_NAV_ORDER
        } else {
            val items = rawOrder.split(",").filter { it in DEFAULT_NAV_ORDER }.distinct()
            val missing = DEFAULT_NAV_ORDER.filter { it !in items }
            items + missing
        }
    }

    private fun parseNavHidden(rawHidden: String?): Set<String> {
        return if (rawHidden.isNullOrBlank()) {
            emptySet()
        } else {
            rawHidden.split(",").filter { it.isNotBlank() && it != "HOME" && it != "SETTINGS" }.toSet()
        }
    }

    private fun writeStartupSnapshot(settings: PlayerSettings) {
        val editor = startupSnapshotPrefs.edit()
            .putBoolean(SNAP_HAS_SNAPSHOT, true)
            .putString(SNAP_THEME_MODE, settings.themeMode.name)
            .putString(SNAP_COLOR_THEME, settings.colorTheme.id)
            .putString(SNAP_VISUAL_STYLE, settings.visualStyle.id)
        val persistedStoreTheme = settings.userStoreTheme
            ?.takeIf { it != PrismColorTheme.MinimalWhite && it != PrismColorTheme.ClassicDark }
            ?: settings.colorTheme.takeIf { it != PrismColorTheme.MinimalWhite && it != PrismColorTheme.ClassicDark }
        if (persistedStoreTheme != null) {
            editor.putString(SNAP_USER_STORE_THEME, persistedStoreTheme.id)
        }
        editor
            .putString(SNAP_STREAM_BUFFER_MODE, settings.streamBufferMode.name)
            .putString(SNAP_STREAMING_QUALITY_LIMIT, settings.streamingQualityLimit.name)
            .putFloat(SNAP_DEFAULT_SPEED, settings.defaultSpeed)
            .putFloat(SNAP_TEMP_SPEED, settings.temporarySpeed)
            .putInt(SNAP_SEEK_DURATION, settings.seekDurationSec)
            .putBoolean(SNAP_GESTURE_BRIGHTNESS, settings.gestureBrightness)
            .putBoolean(SNAP_GESTURE_VOLUME, settings.gestureVolume)
            .putBoolean(SNAP_GESTURE_SEEK, settings.gestureSeek)
            .putBoolean(SNAP_KEEP_AWAKE, settings.keepScreenAwake)
            .putBoolean(SNAP_RESUME_PLAYBACK, settings.resumePlayback)
            .putInt(SNAP_CONTROLS_TIMEOUT, settings.controlsTimeoutSec)
            .putString(SNAP_ASPECT_RATIO, settings.defaultAspectRatio)
            .putBoolean(SNAP_VIDEO_UNDER_NOTCH, settings.videoUnderNotch)
            .putInt(SNAP_SUB_FONT_SIZE, settings.subtitleFontSize)
            .putString(SNAP_SUB_COLOR, settings.subtitleTextColor)
            .putString(SNAP_SUB_BG, settings.subtitleBackgroundColor)
            .putString(SNAP_SUB_POS, settings.subtitlePosition)
            .putString(SNAP_SUB_EDGE, settings.subtitleEdgeType)
            .putString(SNAP_SUB_FONT, settings.subtitleFont)
            .putString(SNAP_SUB_WEIGHT, settings.subtitleFontWeight)
            .putInt(SNAP_SUB_BG_OPACITY, settings.subtitleBackgroundOpacity)
            .putString(SNAP_NAV_STYLE, settings.navStyle.name)
            .putString(SNAP_SWIPE_SCREEN_STYLE, settings.swipeScreenStyle.name)
            .putString(SNAP_NAV_POSITION, settings.navPosition.name)
            .putBoolean(SNAP_NAV_COMPACT, settings.navCompactMode)
            .putBoolean(SNAP_NAV_SHOW_LABELS, settings.navShowLabels)
            .putString(SNAP_NAV_ORDER, settings.navOrder.joinToString(","))
            .putString(SNAP_NAV_HIDDEN, settings.navHiddenItems.joinToString(","))
            .putBoolean(SNAP_EQ_ENABLED, settings.eqEnabled)
            .putString(SNAP_EQ_PRESET, EqualizerPreset.fromId(settings.eqPreset).id)
            .putString(SNAP_EQ_BANDS, AudioEqualizerMath.serializeBandLevels(settings.eqBandLevelsDb))
            .putString(SNAP_EQ_CUSTOM_BANDS, AudioEqualizerMath.serializeBandLevels(settings.eqCustomBandLevelsDb))
            .putInt(SNAP_EQ_BASS_BOOST, settings.eqBassBoostPercent.coerceIn(0, 100))
            .putString(SNAP_PIP_SUB_FONT, SubtitleFontOption.fromId(settings.pipSubtitleFont).id)
            .putInt(SNAP_PIP_SUB_SIZE, settings.pipSubtitleFontSize.coerceIn(9, 20))
            .putString(SNAP_PIP_SUB_COLOR, settings.pipSubtitleTextColor)
            .putString(SNAP_PIP_SUB_BG, settings.pipSubtitleBackgroundColor)
            .putInt(SNAP_PIP_SUB_BG_OPACITY, settings.pipSubtitleBackgroundOpacity.coerceIn(0, 100))
            .putString(SNAP_PIP_SUB_EDGE, settings.pipSubtitleEdgeType)
            .putString(SNAP_PIP_SUB_POS, settings.pipSubtitlePosition)
            .putString(SNAP_PIP_SUB_WEIGHT, settings.pipSubtitleFontWeight)
            .putString(SNAP_STATS_VISIBLE_FIELDS, PlayerCustomizationCodecs.encodeCsvSet(settings.statsVisibleFields))
            .putBoolean(SNAP_STATS_COMPACT, settings.statsOverlayCompact)
            .putString(SNAP_VIDEO_ENH_PRESET, VideoEnhancementPreset.fromId(settings.videoEnhancementPreset).id)
            .putFloat(SNAP_VIDEO_BRIGHTNESS, settings.videoBrightness)
            .putFloat(SNAP_VIDEO_CONTRAST, settings.videoContrast)
            .putFloat(SNAP_VIDEO_SATURATION, settings.videoSaturation)
            .putFloat(SNAP_VIDEO_GAMMA, settings.videoGamma)
            .putFloat(SNAP_VIDEO_TEMPERATURE, settings.videoTemperature)
            .putFloat(SNAP_VIDEO_SHARPENING, settings.videoSharpening)
            .putBoolean(SNAP_VIDEO_NIGHT_MODE_ENABLED, settings.videoNightModeEnabled)
            .putFloat(SNAP_VIDEO_NIGHT_MODE_INTENSITY, settings.videoNightModeIntensity.coerceIn(0f, 1f))
            .putBoolean(SNAP_REMEMBER_VIDEO_ADJ, settings.rememberVideoAdjustments)
            .putString(SNAP_LOCK_UNLOCK_MODE, LockUnlockMode.fromId(settings.lockUnlockMode).id)
            .putBoolean(SNAP_LOCK_CONFIRM, settings.lockRequireConfirmation)
            .putString(SNAP_LOCK_ALLOWED_CONTROLS, PlayerCustomizationCodecs.encodeCsvSet(settings.lockAllowedControls))
            .putString(SNAP_HUD_PRESET, settings.resolvedHudPreset().id)
            .putString(SNAP_HUD_DOCK_ORDER, PlayerCustomizationCodecs.encodeCsvList(HudControlId.sanitizeDockOrder(settings.hudDockOrder)))
            .putString(SNAP_HUD_HIDDEN_CONTROLS, PlayerCustomizationCodecs.encodeCsvSet(settings.hudHiddenControls))
            .putString(SNAP_HUD_VISIBLE_OPTIONAL_DOCK, PlayerCustomizationCodecs.encodeCsvSet(settings.hudVisibleOptionalDockControls))
            .putString(SNAP_QUICK_MENU_HIDDEN, PlayerCustomizationCodecs.encodeCsvSet(settings.quickMenuHiddenControls))
            .putString(SNAP_GESTURE_ACTION_MAP, PlayerCustomizationCodecs.encodeGestureMap(settings.gestureActionMap))
            .putFloat(SNAP_GESTURE_SENSITIVITY, settings.gestureSensitivity.coerceIn(0.5f, 2.0f))
            .putBoolean(SNAP_GESTURE_PINCH_ZOOM, settings.gesturePinchZoom)
            .putBoolean(SNAP_GESTURE_LONG_PRESS, settings.gestureLongPress)
            .putBoolean(SNAP_GESTURE_DOUBLE_TAP, settings.gestureDoubleTap)
            .putString(SNAP_DEFAULT_AUDIO_MODE, DefaultAudioTrackMode.fromId(settings.defaultAudioTrackMode).id)
            .putString(SNAP_PREFERRED_AUDIO_LANG, settings.preferredAudioLanguage)
            .putString(SNAP_LAST_AUDIO_LANG, settings.lastSelectedAudioLanguage)
            .putBoolean(SNAP_DEFAULT_SUBS_ENABLED, settings.defaultSubtitlesEnabled)
            .putString(SNAP_PREFERRED_SUB_LANG, settings.preferredSubtitleLanguage)
            .putLong(SNAP_DEFAULT_SUB_DELAY_MS, settings.defaultSubtitleDelayMs)
            .putFloat(SNAP_DEFAULT_PLAYER_BRIGHTNESS, settings.defaultPlayerBrightness)
            .putString(SNAP_PREFERRED_ZOOM_MODE, PreferredZoomMode.fromId(settings.preferredZoomMode).id)
            .putFloat(SNAP_LAST_ZOOM_SCALE, settings.lastVideoZoomScale.coerceIn(1f, 3f))
            .putString(SNAP_DEFAULT_ORIENTATION, DefaultOrientationMode.fromId(settings.defaultOrientationMode).id)
            .putBoolean(SNAP_AUTO_RESUME, settings.autoResumeOnReopen)
            .putBoolean(SNAP_AUTO_PLAY_NEXT, settings.autoPlayNextEnabled)
            .putString(SNAP_DECODER_PREF, DecoderPreference.fromId(settings.decoderPreference).id)
            .putBoolean(SNAP_ENABLE_SCRUB_THUMBNAILS, settings.enableScrubThumbnails)
            .putBoolean(SNAP_IPTV_SWIPE_CHANNEL_SWITCH, settings.iptvSwipeChannelSwitch)
            .putInt(SNAP_IPTV_CHANNEL_INFO_DURATION, settings.iptvChannelInfoDurationSec.coerceIn(2, 10))
            .putBoolean(SNAP_CAST_DISCOVERY_ENABLED, settings.castDiscoveryEnabled)
            .putBoolean(SNAP_CAST_AUTO_DISCOVER_ON_OPEN, settings.castAutoDiscoverOnOpen)
            .putBoolean(SNAP_CAST_STOP_DISCOVERY_ON_CLOSE, settings.castStopDiscoveryOnClose)
            .putString(SNAP_CAST_PREFERRED_PROTOCOL, CastProtocolPreference.fromId(settings.castPreferredProtocol).id)
            .putString(SNAP_CAST_DISCONNECT_BEHAVIOR, CastDisconnectBehavior.fromId(settings.castDisconnectBehavior).id)
            .apply()
    }

    fun readStartupColorThemeSync(): PrismColorTheme {
        return PrismColorTheme.fromIdOrNull(startupSnapshotPrefs.getString(SNAP_COLOR_THEME, null))
            ?: PrismColorTheme.default
    }

    fun readStartupUserStoreThemeSync(fallbackFromCurrent: PrismColorTheme = readStartupColorThemeSync()): PrismColorTheme {
        val raw = startupSnapshotPrefs.getString(SNAP_USER_STORE_THEME, null)
        val candidate = PrismColorTheme.fromIdOrNull(raw) ?: fallbackFromCurrent
        return if (candidate == PrismColorTheme.MinimalWhite || candidate == PrismColorTheme.ClassicDark) {
            PrismColorTheme.default
        } else {
            candidate
        }
    }

    fun readStartupVisualStyleSync(): PrismVisualStyle {
        return PrismVisualStyle.fromIdOrNull(startupSnapshotPrefs.getString(SNAP_VISUAL_STYLE, null))
            ?: PrismVisualStyle.default
    }

    fun readStartupUiHintsSync(): StartupUiHints {
        return StartupUiHints(
            continueWatchingCount = startupSnapshotPrefs.getInt(HINT_CONTINUE_WATCHING_COUNT, 0),
            historyCount = startupSnapshotPrefs.getInt(HINT_HISTORY_COUNT, 0),
            favoritesCount = startupSnapshotPrefs.getInt(HINT_FAVORITES_COUNT, 0),
            bookmarksCount = startupSnapshotPrefs.getInt(HINT_BOOKMARKS_COUNT, 0),
            playlistsCount = startupSnapshotPrefs.getInt(HINT_PLAYLISTS_COUNT, 0),
            localVideoCount = startupSnapshotPrefs.getInt(HINT_LOCAL_VIDEO_COUNT, 0),
            localAudioCount = startupSnapshotPrefs.getInt(HINT_LOCAL_AUDIO_COUNT, 0),
            iptvPlaylistsCount = startupSnapshotPrefs.getInt(HINT_IPTV_PLAYLISTS_COUNT, 0),
            iptvChannelsCount = startupSnapshotPrefs.getInt(HINT_IPTV_CHANNELS_COUNT, 0)
        )
    }

    fun updateStartupUiHints(
        continueWatchingCount: Int? = null,
        historyCount: Int? = null,
        favoritesCount: Int? = null,
        bookmarksCount: Int? = null,
        playlistsCount: Int? = null,
        localVideoCount: Int? = null,
        localAudioCount: Int? = null,
        iptvPlaylistsCount: Int? = null,
        iptvChannelsCount: Int? = null
    ) {
        val current = readStartupUiHintsSync()
        val next = current.copy(
            continueWatchingCount = continueWatchingCount?.coerceAtLeast(0) ?: current.continueWatchingCount,
            historyCount = historyCount?.coerceAtLeast(0) ?: current.historyCount,
            favoritesCount = favoritesCount?.coerceAtLeast(0) ?: current.favoritesCount,
            bookmarksCount = bookmarksCount?.coerceAtLeast(0) ?: current.bookmarksCount,
            playlistsCount = playlistsCount?.coerceAtLeast(0) ?: current.playlistsCount,
            localVideoCount = localVideoCount?.coerceAtLeast(0) ?: current.localVideoCount,
            localAudioCount = localAudioCount?.coerceAtLeast(0) ?: current.localAudioCount,
            iptvPlaylistsCount = iptvPlaylistsCount?.coerceAtLeast(0) ?: current.iptvPlaylistsCount,
            iptvChannelsCount = iptvChannelsCount?.coerceAtLeast(0) ?: current.iptvChannelsCount
        )
        if (next == current) return
        startupSnapshotPrefs.edit()
            .putInt(HINT_CONTINUE_WATCHING_COUNT, next.continueWatchingCount)
            .putInt(HINT_HISTORY_COUNT, next.historyCount)
            .putInt(HINT_FAVORITES_COUNT, next.favoritesCount)
            .putInt(HINT_BOOKMARKS_COUNT, next.bookmarksCount)
            .putInt(HINT_PLAYLISTS_COUNT, next.playlistsCount)
            .putInt(HINT_LOCAL_VIDEO_COUNT, next.localVideoCount)
            .putInt(HINT_LOCAL_AUDIO_COUNT, next.localAudioCount)
            .putInt(HINT_IPTV_PLAYLISTS_COUNT, next.iptvPlaylistsCount)
            .putInt(HINT_IPTV_CHANNELS_COUNT, next.iptvChannelsCount)
            .apply()
    }

    fun readStartupSettingsSync(): PlayerSettings {
        if (!startupSnapshotPrefs.getBoolean(SNAP_HAS_SNAPSHOT, false)) {
            return PlayerSettings()
        }
        val themeName = startupSnapshotPrefs.getString(SNAP_THEME_MODE, null)
        val themeMode = AppThemeMode.entries.firstOrNull { it.name == themeName } ?: AppThemeMode.SYSTEM
        val colorTheme = PrismColorTheme.fromId(startupSnapshotPrefs.getString(SNAP_COLOR_THEME, null))
        val visualStyle = PrismVisualStyle.fromId(startupSnapshotPrefs.getString(SNAP_VISUAL_STYLE, null))
        val userStoreTheme = PrismColorTheme.fromIdOrNull(startupSnapshotPrefs.getString(SNAP_USER_STORE_THEME, null))
            ?.takeIf { it != PrismColorTheme.MinimalWhite && it != PrismColorTheme.ClassicDark }
        val bufferName = startupSnapshotPrefs.getString(SNAP_STREAM_BUFFER_MODE, null)
        val streamBufferMode = StreamBufferMode.entries.firstOrNull { it.name == bufferName } ?: StreamBufferMode.BALANCED
        val qualityLimitName = startupSnapshotPrefs.getString(SNAP_STREAMING_QUALITY_LIMIT, null)
        val streamingQualityLimit = StreamingQualityLimit.entries.firstOrNull { it.name == qualityLimitName }
            ?: StreamingQualityLimit.CAP_480P
        val styleName = startupSnapshotPrefs.getString(SNAP_NAV_STYLE, null)
        val navStyle = NavigationStyle.entries.firstOrNull { it.name == styleName } ?: NavigationStyle.FLOATING_PILL
        val swipeScreenStyle = SwipeScreenStyle.fromName(startupSnapshotPrefs.getString(SNAP_SWIPE_SCREEN_STYLE, null))
        val posName = startupSnapshotPrefs.getString(SNAP_NAV_POSITION, null)
        val navPos = NavigationPosition.entries.firstOrNull { it.name == posName } ?: NavigationPosition.BOTTOM

        return PlayerSettings(
            themeMode = themeMode,
            colorTheme = colorTheme,
            visualStyle = visualStyle,
            userStoreTheme = userStoreTheme,
            streamBufferMode = streamBufferMode,
            streamingQualityLimit = streamingQualityLimit,
            defaultSpeed = startupSnapshotPrefs.getFloat(SNAP_DEFAULT_SPEED, 1.0f),
            temporarySpeed = startupSnapshotPrefs.getFloat(SNAP_TEMP_SPEED, 2.0f),
            seekDurationSec = startupSnapshotPrefs.getInt(SNAP_SEEK_DURATION, 10),
            gestureBrightness = startupSnapshotPrefs.getBoolean(SNAP_GESTURE_BRIGHTNESS, true),
            gestureVolume = startupSnapshotPrefs.getBoolean(SNAP_GESTURE_VOLUME, true),
            gestureSeek = startupSnapshotPrefs.getBoolean(SNAP_GESTURE_SEEK, true),
            keepScreenAwake = startupSnapshotPrefs.getBoolean(SNAP_KEEP_AWAKE, true),
            resumePlayback = startupSnapshotPrefs.getBoolean(SNAP_RESUME_PLAYBACK, true),
            controlsTimeoutSec = startupSnapshotPrefs.getInt(SNAP_CONTROLS_TIMEOUT, 4),
            defaultAspectRatio = startupSnapshotPrefs.getString(SNAP_ASPECT_RATIO, null) ?: "BEST_FIT",
            videoUnderNotch = startupSnapshotPrefs.getBoolean(SNAP_VIDEO_UNDER_NOTCH, true),
            subtitleFontSize = startupSnapshotPrefs.getInt(SNAP_SUB_FONT_SIZE, 18),
            subtitleTextColor = startupSnapshotPrefs.getString(SNAP_SUB_COLOR, null) ?: "#FFFFFF",
            subtitleBackgroundColor = startupSnapshotPrefs.getString(SNAP_SUB_BG, null) ?: "#80000000",
            subtitlePosition = startupSnapshotPrefs.getString(SNAP_SUB_POS, null) ?: "BOTTOM",
            subtitleEdgeType = startupSnapshotPrefs.getString(SNAP_SUB_EDGE, null) ?: "OUTLINE",
            subtitleFont = startupSnapshotPrefs.getString(SNAP_SUB_FONT, null) ?: SubtitleFontOption.ARCHIVO_BLACK.id,
            subtitleFontWeight = startupSnapshotPrefs.getString(SNAP_SUB_WEIGHT, null) ?: "DEFAULT",
            subtitleBackgroundOpacity = startupSnapshotPrefs.getInt(SNAP_SUB_BG_OPACITY, -1),
            navStyle = navStyle,
            swipeScreenStyle = swipeScreenStyle,
            navPosition = navPos,
            navCompactMode = startupSnapshotPrefs.getBoolean(SNAP_NAV_COMPACT, false),
            navShowLabels = startupSnapshotPrefs.getBoolean(SNAP_NAV_SHOW_LABELS, true),
            navOrder = parseNavOrder(startupSnapshotPrefs.getString(SNAP_NAV_ORDER, null)),
            navHiddenItems = parseNavHidden(startupSnapshotPrefs.getString(SNAP_NAV_HIDDEN, null)),
            eqEnabled = startupSnapshotPrefs.getBoolean(SNAP_EQ_ENABLED, false),
            eqPreset = EqualizerPreset.fromId(startupSnapshotPrefs.getString(SNAP_EQ_PRESET, null)).id,
            eqBandLevelsDb = AudioEqualizerMath.parseBandLevelsString(startupSnapshotPrefs.getString(SNAP_EQ_BANDS, null)),
            eqCustomBandLevelsDb = AudioEqualizerMath.parseBandLevelsString(startupSnapshotPrefs.getString(SNAP_EQ_CUSTOM_BANDS, null)),
            eqBassBoostPercent = startupSnapshotPrefs.getInt(SNAP_EQ_BASS_BOOST, 0).coerceIn(0, 100),
            pipSubtitleFont = startupSnapshotPrefs.getString(SNAP_PIP_SUB_FONT, null) ?: SubtitleFontOption.ROBOTO.id,
            pipSubtitleFontSize = startupSnapshotPrefs.getInt(SNAP_PIP_SUB_SIZE, 11).coerceIn(9, 20),
            pipSubtitleTextColor = startupSnapshotPrefs.getString(SNAP_PIP_SUB_COLOR, null) ?: "#FFFFFF",
            pipSubtitleBackgroundColor = startupSnapshotPrefs.getString(SNAP_PIP_SUB_BG, null) ?: "#000000",
            pipSubtitleBackgroundOpacity = startupSnapshotPrefs.getInt(SNAP_PIP_SUB_BG_OPACITY, 80).coerceIn(0, 100),
            pipSubtitleEdgeType = startupSnapshotPrefs.getString(SNAP_PIP_SUB_EDGE, null) ?: "NONE",
            pipSubtitlePosition = startupSnapshotPrefs.getString(SNAP_PIP_SUB_POS, null) ?: "BOTTOM",
            pipSubtitleFontWeight = startupSnapshotPrefs.getString(SNAP_PIP_SUB_WEIGHT, null) ?: "NORMAL",
            statsVisibleFields = PlayerCustomizationCodecs.decodeCsvSet(
                startupSnapshotPrefs.getString(SNAP_STATS_VISIBLE_FIELDS, null),
                StatsOverlayField.DEFAULT_VISIBLE_IDS,
                StatsOverlayField.ALL_IDS
            ),
            statsOverlayCompact = startupSnapshotPrefs.getBoolean(SNAP_STATS_COMPACT, false),
            videoEnhancementPreset = VideoEnhancementPreset.fromId(startupSnapshotPrefs.getString(SNAP_VIDEO_ENH_PRESET, null)).id,
            videoBrightness = startupSnapshotPrefs.getFloat(SNAP_VIDEO_BRIGHTNESS, 0f).coerceIn(-0.5f, 0.5f),
            videoContrast = startupSnapshotPrefs.getFloat(SNAP_VIDEO_CONTRAST, 1f).coerceIn(0.5f, 1.75f),
            videoSaturation = startupSnapshotPrefs.getFloat(SNAP_VIDEO_SATURATION, 1f).coerceIn(0f, 2f),
            videoGamma = startupSnapshotPrefs.getFloat(SNAP_VIDEO_GAMMA, 1f).coerceIn(0.5f, 2f),
            videoTemperature = startupSnapshotPrefs.getFloat(SNAP_VIDEO_TEMPERATURE, 0f).coerceIn(-1f, 1f),
            videoSharpening = startupSnapshotPrefs.getFloat(SNAP_VIDEO_SHARPENING, 0f).coerceIn(0f, 1f),
            videoNightModeEnabled = startupSnapshotPrefs.getBoolean(SNAP_VIDEO_NIGHT_MODE_ENABLED, false),
            videoNightModeIntensity = startupSnapshotPrefs.getFloat(SNAP_VIDEO_NIGHT_MODE_INTENSITY, com.prismplay.player.NightModePreset.NIGHT.intensity).coerceIn(0f, 1f),
            rememberVideoAdjustments = startupSnapshotPrefs.getBoolean(SNAP_REMEMBER_VIDEO_ADJ, true),
            lockUnlockMode = LockUnlockMode.fromId(startupSnapshotPrefs.getString(SNAP_LOCK_UNLOCK_MODE, null)).id,
            lockRequireConfirmation = startupSnapshotPrefs.getBoolean(SNAP_LOCK_CONFIRM, false),
            lockAllowedControls = PlayerCustomizationCodecs.decodeCsvSet(
                startupSnapshotPrefs.getString(SNAP_LOCK_ALLOWED_CONTROLS, null),
                LockedAllowedControl.DEFAULT_ALLOWED_IDS,
                LockedAllowedControl.ALL_IDS
            ),
            hudDockOrder = HudControlId.sanitizeDockOrder(
                PlayerCustomizationCodecs.decodeCsvList(
                    startupSnapshotPrefs.getString(SNAP_HUD_DOCK_ORDER, null),
                    HudControlId.DEFAULT_DOCK_ORDER
                )
            ),
            hudHiddenControls = PlayerCustomizationCodecs.decodeCsvSet(
                startupSnapshotPrefs.getString(SNAP_HUD_HIDDEN_CONTROLS, null),
                HudPreset.EASY.hiddenControls,
                HudControlId.ALL_IDS
            ),
            hudVisibleOptionalDockControls = PlayerCustomizationCodecs.decodeCsvSet(
                startupSnapshotPrefs.getString(SNAP_HUD_VISIBLE_OPTIONAL_DOCK, null),
                emptySet(),
                HudControlId.OPTIONAL_DOCK_IDS
            ),
            hudPreset = startupSnapshotPrefs.getString(SNAP_HUD_PRESET, null)?.let { HudPreset.fromId(it).id }
                ?: HudPreset.detect(
                    PlayerCustomizationCodecs.decodeCsvSet(
                        startupSnapshotPrefs.getString(SNAP_HUD_HIDDEN_CONTROLS, null),
                        HudPreset.EASY.hiddenControls,
                        HudControlId.ALL_IDS
                    ),
                    PlayerCustomizationCodecs.decodeCsvSet(
                        startupSnapshotPrefs.getString(SNAP_HUD_VISIBLE_OPTIONAL_DOCK, null),
                        emptySet(),
                        HudControlId.OPTIONAL_DOCK_IDS
                    )
                ).id,
            quickMenuHiddenControls = PlayerCustomizationCodecs.decodeCsvSet(
                startupSnapshotPrefs.getString(SNAP_QUICK_MENU_HIDDEN, null),
                emptySet(),
                QuickMenuControlId.ALL_IDS
            ),
            gestureActionMap = PlayerCustomizationCodecs.decodeGestureMap(
                startupSnapshotPrefs.getString(SNAP_GESTURE_ACTION_MAP, null)
            ),
            gestureSensitivity = startupSnapshotPrefs.getFloat(SNAP_GESTURE_SENSITIVITY, 1f).coerceIn(0.5f, 2f),
            gesturePinchZoom = startupSnapshotPrefs.getBoolean(SNAP_GESTURE_PINCH_ZOOM, true),
            gestureLongPress = startupSnapshotPrefs.getBoolean(SNAP_GESTURE_LONG_PRESS, true),
            gestureDoubleTap = startupSnapshotPrefs.getBoolean(SNAP_GESTURE_DOUBLE_TAP, true),
            defaultAudioTrackMode = DefaultAudioTrackMode.fromId(startupSnapshotPrefs.getString(SNAP_DEFAULT_AUDIO_MODE, null)).id,
            preferredAudioLanguage = startupSnapshotPrefs.getString(SNAP_PREFERRED_AUDIO_LANG, null) ?: "",
            lastSelectedAudioLanguage = startupSnapshotPrefs.getString(SNAP_LAST_AUDIO_LANG, null) ?: "",
            defaultSubtitlesEnabled = startupSnapshotPrefs.getBoolean(SNAP_DEFAULT_SUBS_ENABLED, true),
            preferredSubtitleLanguage = startupSnapshotPrefs.getString(SNAP_PREFERRED_SUB_LANG, null) ?: "",
            defaultSubtitleDelayMs = startupSnapshotPrefs.getLong(SNAP_DEFAULT_SUB_DELAY_MS, 0L),
            defaultPlayerBrightness = startupSnapshotPrefs.getFloat(SNAP_DEFAULT_PLAYER_BRIGHTNESS, -1f),
            preferredZoomMode = PreferredZoomMode.fromId(startupSnapshotPrefs.getString(SNAP_PREFERRED_ZOOM_MODE, null)).id,
            lastVideoZoomScale = startupSnapshotPrefs.getFloat(SNAP_LAST_ZOOM_SCALE, 1f).coerceIn(1f, 3f),
            defaultOrientationMode = DefaultOrientationMode.fromId(startupSnapshotPrefs.getString(SNAP_DEFAULT_ORIENTATION, null)).id,
            autoResumeOnReopen = startupSnapshotPrefs.getBoolean(SNAP_AUTO_RESUME, true),
            autoPlayNextEnabled = startupSnapshotPrefs.getBoolean(SNAP_AUTO_PLAY_NEXT, true),
            decoderPreference = DecoderPreference.fromId(startupSnapshotPrefs.getString(SNAP_DECODER_PREF, null)).id,
            enableScrubThumbnails = startupSnapshotPrefs.getBoolean(SNAP_ENABLE_SCRUB_THUMBNAILS, true),
            iptvSwipeChannelSwitch = startupSnapshotPrefs.getBoolean(SNAP_IPTV_SWIPE_CHANNEL_SWITCH, true),
            iptvChannelInfoDurationSec = startupSnapshotPrefs.getInt(SNAP_IPTV_CHANNEL_INFO_DURATION, 4).coerceIn(2, 10),
            castDiscoveryEnabled = startupSnapshotPrefs.getBoolean(SNAP_CAST_DISCOVERY_ENABLED, true),
            castAutoDiscoverOnOpen = startupSnapshotPrefs.getBoolean(SNAP_CAST_AUTO_DISCOVER_ON_OPEN, true),
            castStopDiscoveryOnClose = startupSnapshotPrefs.getBoolean(SNAP_CAST_STOP_DISCOVERY_ON_CLOSE, true),
            castPreferredProtocol = CastProtocolPreference.fromId(startupSnapshotPrefs.getString(SNAP_CAST_PREFERRED_PROTOCOL, null)).id,
            castDisconnectBehavior = CastDisconnectBehavior.fromId(startupSnapshotPrefs.getString(SNAP_CAST_DISCONNECT_BEHAVIOR, null)).id
        )
    }

    val settings: Flow<PlayerSettings> = appContext.dataStore.data.map { prefs ->
        val parsedOrder = parseNavOrder(prefs[KEY_NAV_ORDER])
        val parsedHidden = parseNavHidden(prefs[KEY_NAV_HIDDEN])

        val styleName = prefs[KEY_NAV_STYLE]
        val navStyle = NavigationStyle.entries.firstOrNull { it.name == styleName } ?: NavigationStyle.FLOATING_PILL
        val swipeScreenStyle = SwipeScreenStyle.fromName(prefs[KEY_SWIPE_SCREEN_STYLE])

        val posName = prefs[KEY_NAV_POSITION]
        val navPos = NavigationPosition.entries.firstOrNull { it.name == posName } ?: NavigationPosition.BOTTOM

        val themeName = prefs[KEY_THEME_MODE]
        val themeMode = AppThemeMode.entries.firstOrNull { it.name == themeName } ?: AppThemeMode.SYSTEM

        val colorTheme = PrismColorTheme.fromId(prefs[KEY_COLOR_THEME])
        val visualStyle = PrismVisualStyle.fromId(prefs[KEY_VISUAL_STYLE])
        val userStoreTheme = PrismColorTheme.fromIdOrNull(prefs[KEY_USER_STORE_THEME])
            ?.takeIf { it != PrismColorTheme.MinimalWhite && it != PrismColorTheme.ClassicDark }

        val bufferName = prefs[KEY_STREAM_BUFFER_MODE]
        val streamBufferMode = StreamBufferMode.entries.firstOrNull { it.name == bufferName } ?: StreamBufferMode.BALANCED

        val qualityLimitName = prefs[KEY_STREAMING_QUALITY_LIMIT]
        val streamingQualityLimit = StreamingQualityLimit.entries.firstOrNull { it.name == qualityLimitName }
            ?: StreamingQualityLimit.CAP_480P

        val eqPreset = EqualizerPreset.fromId(prefs[KEY_EQ_PRESET]).id
        val eqBands = AudioEqualizerMath.parseBandLevelsString(prefs[KEY_EQ_BANDS])
        val eqCustomBands = AudioEqualizerMath.parseBandLevelsString(prefs[KEY_EQ_CUSTOM_BANDS])

        val resolved = PlayerSettings(
            themeMode = themeMode,
            colorTheme = colorTheme,
            visualStyle = visualStyle,
            userStoreTheme = userStoreTheme,
            streamBufferMode = streamBufferMode,
            streamingQualityLimit = streamingQualityLimit,
            defaultSpeed = prefs[KEY_DEFAULT_SPEED] ?: 1.0f,
            temporarySpeed = prefs[KEY_TEMP_SPEED] ?: 2.0f,
            seekDurationSec = prefs[KEY_SEEK_DURATION] ?: 10,
            gestureBrightness = prefs[KEY_GESTURE_BRIGHTNESS] ?: true,
            gestureVolume = prefs[KEY_GESTURE_VOLUME] ?: true,
            gestureSeek = prefs[KEY_GESTURE_SEEK] ?: true,
            keepScreenAwake = prefs[KEY_KEEP_AWAKE] ?: true,
            resumePlayback = prefs[KEY_RESUME_PLAYBACK] ?: true,
            controlsTimeoutSec = prefs[KEY_CONTROLS_TIMEOUT] ?: 4,
            defaultAspectRatio = prefs[KEY_ASPECT_RATIO] ?: "BEST_FIT",
            videoUnderNotch = prefs[KEY_VIDEO_UNDER_NOTCH] ?: true,
            subtitleFontSize = prefs[KEY_SUB_FONT_SIZE] ?: 18,
            subtitleTextColor = prefs[KEY_SUB_COLOR] ?: "#FFFFFF",
            subtitleBackgroundColor = prefs[KEY_SUB_BG] ?: "#80000000",
            subtitlePosition = prefs[KEY_SUB_POS] ?: "BOTTOM",
            subtitleEdgeType = prefs[KEY_SUB_EDGE] ?: "OUTLINE",
            subtitleFont = prefs[KEY_SUB_FONT] ?: SubtitleFontOption.ARCHIVO_BLACK.id,
            subtitleFontWeight = prefs[KEY_SUB_WEIGHT] ?: "DEFAULT",
            subtitleBackgroundOpacity = prefs[KEY_SUB_BG_OPACITY] ?: -1,
            navStyle = navStyle,
            swipeScreenStyle = swipeScreenStyle,
            navPosition = navPos,
            navCompactMode = prefs[KEY_NAV_COMPACT] ?: false,
            navShowLabels = prefs[KEY_NAV_SHOW_LABELS] ?: true,
            navOrder = parsedOrder,
            navHiddenItems = parsedHidden,
            eqEnabled = prefs[KEY_EQ_ENABLED] ?: false,
            eqPreset = eqPreset,
            eqBandLevelsDb = eqBands,
            eqCustomBandLevelsDb = eqCustomBands,
            eqBassBoostPercent = (prefs[KEY_EQ_BASS_BOOST] ?: 0).coerceIn(0, 100),
            pipSubtitleFont = prefs[KEY_PIP_SUB_FONT] ?: SubtitleFontOption.ROBOTO.id,
            pipSubtitleFontSize = (prefs[KEY_PIP_SUB_SIZE] ?: 11).coerceIn(9, 20),
            pipSubtitleTextColor = prefs[KEY_PIP_SUB_COLOR] ?: "#FFFFFF",
            pipSubtitleBackgroundColor = prefs[KEY_PIP_SUB_BG] ?: "#000000",
            pipSubtitleBackgroundOpacity = (prefs[KEY_PIP_SUB_BG_OPACITY] ?: 80).coerceIn(0, 100),
            pipSubtitleEdgeType = prefs[KEY_PIP_SUB_EDGE] ?: "NONE",
            pipSubtitlePosition = prefs[KEY_PIP_SUB_POS] ?: "BOTTOM",
            pipSubtitleFontWeight = prefs[KEY_PIP_SUB_WEIGHT] ?: "NORMAL",
            statsVisibleFields = PlayerCustomizationCodecs.decodeCsvSet(
                prefs[KEY_STATS_VISIBLE_FIELDS],
                StatsOverlayField.DEFAULT_VISIBLE_IDS,
                StatsOverlayField.ALL_IDS
            ),
            statsOverlayCompact = prefs[KEY_STATS_COMPACT] ?: false,
            videoEnhancementPreset = VideoEnhancementPreset.fromId(prefs[KEY_VIDEO_ENH_PRESET]).id,
            videoBrightness = (prefs[KEY_VIDEO_BRIGHTNESS] ?: 0f).coerceIn(-0.5f, 0.5f),
            videoContrast = (prefs[KEY_VIDEO_CONTRAST] ?: 1f).coerceIn(0.5f, 1.75f),
            videoSaturation = (prefs[KEY_VIDEO_SATURATION] ?: 1f).coerceIn(0f, 2f),
            videoGamma = (prefs[KEY_VIDEO_GAMMA] ?: 1f).coerceIn(0.5f, 2f),
            videoTemperature = (prefs[KEY_VIDEO_TEMPERATURE] ?: 0f).coerceIn(-1f, 1f),
            videoSharpening = (prefs[KEY_VIDEO_SHARPENING] ?: 0f).coerceIn(0f, 1f),
            videoNightModeEnabled = prefs[KEY_VIDEO_NIGHT_MODE_ENABLED] ?: false,
            videoNightModeIntensity = (prefs[KEY_VIDEO_NIGHT_MODE_INTENSITY] ?: com.prismplay.player.NightModePreset.NIGHT.intensity).coerceIn(0f, 1f),
            rememberVideoAdjustments = prefs[KEY_REMEMBER_VIDEO_ADJ] ?: true,
            lockUnlockMode = LockUnlockMode.fromId(prefs[KEY_LOCK_UNLOCK_MODE]).id,
            lockRequireConfirmation = prefs[KEY_LOCK_CONFIRM] ?: false,
            lockAllowedControls = PlayerCustomizationCodecs.decodeCsvSet(
                prefs[KEY_LOCK_ALLOWED_CONTROLS],
                LockedAllowedControl.DEFAULT_ALLOWED_IDS,
                LockedAllowedControl.ALL_IDS
            ),
            hudDockOrder = HudControlId.sanitizeDockOrder(
                PlayerCustomizationCodecs.decodeCsvList(
                    prefs[KEY_HUD_DOCK_ORDER],
                    HudControlId.DEFAULT_DOCK_ORDER
                )
            ),
            hudHiddenControls = PlayerCustomizationCodecs.decodeCsvSet(
                prefs[KEY_HUD_HIDDEN_CONTROLS],
                HudPreset.EASY.hiddenControls,
                HudControlId.ALL_IDS
            ),
            hudVisibleOptionalDockControls = PlayerCustomizationCodecs.decodeCsvSet(
                prefs[KEY_HUD_VISIBLE_OPTIONAL_DOCK],
                emptySet(),
                HudControlId.OPTIONAL_DOCK_IDS
            ),
            hudPreset = prefs[KEY_HUD_PRESET]?.let { HudPreset.fromId(it).id }
                ?: HudPreset.detect(
                    PlayerCustomizationCodecs.decodeCsvSet(
                        prefs[KEY_HUD_HIDDEN_CONTROLS],
                        HudPreset.EASY.hiddenControls,
                        HudControlId.ALL_IDS
                    ),
                    PlayerCustomizationCodecs.decodeCsvSet(
                        prefs[KEY_HUD_VISIBLE_OPTIONAL_DOCK],
                        emptySet(),
                        HudControlId.OPTIONAL_DOCK_IDS
                    )
                ).id,
            quickMenuHiddenControls = PlayerCustomizationCodecs.decodeCsvSet(
                prefs[KEY_QUICK_MENU_HIDDEN],
                emptySet(),
                QuickMenuControlId.ALL_IDS
            ),
            gestureActionMap = PlayerCustomizationCodecs.decodeGestureMap(prefs[KEY_GESTURE_ACTION_MAP]),
            gestureSensitivity = (prefs[KEY_GESTURE_SENSITIVITY] ?: 1f).coerceIn(0.5f, 2f),
            gesturePinchZoom = prefs[KEY_GESTURE_PINCH_ZOOM] ?: true,
            gestureLongPress = prefs[KEY_GESTURE_LONG_PRESS] ?: true,
            gestureDoubleTap = prefs[KEY_GESTURE_DOUBLE_TAP] ?: true,
            defaultAudioTrackMode = DefaultAudioTrackMode.fromId(prefs[KEY_DEFAULT_AUDIO_MODE]).id,
            preferredAudioLanguage = prefs[KEY_PREFERRED_AUDIO_LANG] ?: "",
            lastSelectedAudioLanguage = prefs[KEY_LAST_AUDIO_LANG] ?: "",
            defaultSubtitlesEnabled = prefs[KEY_DEFAULT_SUBS_ENABLED] ?: true,
            preferredSubtitleLanguage = prefs[KEY_PREFERRED_SUB_LANG] ?: "",
            defaultSubtitleDelayMs = prefs[KEY_DEFAULT_SUB_DELAY_MS] ?: 0L,
            defaultPlayerBrightness = prefs[KEY_DEFAULT_PLAYER_BRIGHTNESS] ?: -1f,
            preferredZoomMode = PreferredZoomMode.fromId(prefs[KEY_PREFERRED_ZOOM_MODE]).id,
            lastVideoZoomScale = (prefs[KEY_LAST_ZOOM_SCALE] ?: 1f).coerceIn(1f, 3f),
            defaultOrientationMode = DefaultOrientationMode.fromId(prefs[KEY_DEFAULT_ORIENTATION]).id,
            autoResumeOnReopen = prefs[KEY_AUTO_RESUME] ?: true,
            autoPlayNextEnabled = prefs[KEY_AUTO_PLAY_NEXT] ?: true,
            decoderPreference = DecoderPreference.fromId(prefs[KEY_DECODER_PREF]).id,
            enableScrubThumbnails = prefs[KEY_ENABLE_SCRUB_THUMBNAILS] ?: true,
            iptvSwipeChannelSwitch = prefs[KEY_IPTV_SWIPE_CHANNEL_SWITCH] ?: true,
            iptvChannelInfoDurationSec = (prefs[KEY_IPTV_CHANNEL_INFO_DURATION] ?: 4).coerceIn(2, 10),
            castDiscoveryEnabled = prefs[KEY_CAST_DISCOVERY_ENABLED] ?: true,
            castAutoDiscoverOnOpen = prefs[KEY_CAST_AUTO_DISCOVER_ON_OPEN] ?: true,
            castStopDiscoveryOnClose = prefs[KEY_CAST_STOP_DISCOVERY_ON_CLOSE] ?: true,
            castPreferredProtocol = CastProtocolPreference.fromId(prefs[KEY_CAST_PREFERRED_PROTOCOL]).id,
            castDisconnectBehavior = CastDisconnectBehavior.fromId(prefs[KEY_CAST_DISCONNECT_BEHAVIOR]).id
        )

        // Backfill startup snapshot automatically for upgrades or out-of-band DataStore writes
        if (!startupSnapshotPrefs.getBoolean(SNAP_HAS_SNAPSHOT, false)) {
            writeStartupSnapshot(resolved)
        }
        resolved
    }

    val selectedColorTheme: Flow<PrismColorTheme> = appContext.dataStore.data.map { prefs ->
        val resolved = PrismColorTheme.fromId(prefs[KEY_COLOR_THEME])
        val existingSnap = PrismColorTheme.fromIdOrNull(startupSnapshotPrefs.getString(SNAP_COLOR_THEME, null))
        if (!startupSnapshotPrefs.getBoolean(SNAP_HAS_SNAPSHOT, false) || existingSnap == null) {
            startupSnapshotPrefs.edit().putString(SNAP_COLOR_THEME, resolved.id).apply()
        }
        resolved
    }

    val userStoreTheme: Flow<PrismColorTheme> = appContext.dataStore.data.map { prefs ->
        val candidate = PrismColorTheme.fromIdOrNull(prefs[KEY_USER_STORE_THEME])
            ?: PrismColorTheme.fromId(prefs[KEY_COLOR_THEME])
        val resolved = if (candidate == PrismColorTheme.MinimalWhite || candidate == PrismColorTheme.ClassicDark) {
            PrismColorTheme.default
        } else {
            candidate
        }
        val existingSnap = PrismColorTheme.fromIdOrNull(startupSnapshotPrefs.getString(SNAP_USER_STORE_THEME, null))
            ?.takeIf { it != PrismColorTheme.MinimalWhite && it != PrismColorTheme.ClassicDark }
        if (!startupSnapshotPrefs.getBoolean(SNAP_HAS_SNAPSHOT, false) || existingSnap == null) {
            startupSnapshotPrefs.edit().putString(SNAP_USER_STORE_THEME, resolved.id).apply()
        }
        resolved
    }

    val selectedVisualStyle: Flow<PrismVisualStyle> = appContext.dataStore.data.map { prefs ->
        val resolved = PrismVisualStyle.fromId(prefs[KEY_VISUAL_STYLE])
        val existingSnap = PrismVisualStyle.fromIdOrNull(startupSnapshotPrefs.getString(SNAP_VISUAL_STYLE, null))
        if (!startupSnapshotPrefs.getBoolean(SNAP_HAS_SNAPSHOT, false) || existingSnap == null) {
            startupSnapshotPrefs.edit().putString(SNAP_VISUAL_STYLE, resolved.id).apply()
        }
        resolved
    }

    suspend fun updateThemeMode(mode: AppThemeMode) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_THEME_MODE, mode.name).apply()
        appContext.dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    fun writeColorThemeSnapshotSync(theme: PrismColorTheme, persistAsStoreTheme: Boolean = false) {
        val shouldPersistStore = persistAsStoreTheme &&
            theme != PrismColorTheme.MinimalWhite &&
            theme != PrismColorTheme.ClassicDark
        val snapEditor = startupSnapshotPrefs.edit()
            .putBoolean(SNAP_HAS_SNAPSHOT, true)
            .putString(SNAP_COLOR_THEME, theme.id)
        if (shouldPersistStore) {
            snapEditor.putString(SNAP_USER_STORE_THEME, theme.id)
        }
        snapEditor.apply()
    }

    fun writeVisualStyleSnapshotSync(style: PrismVisualStyle) {
        startupSnapshotPrefs.edit()
            .putBoolean(SNAP_HAS_SNAPSHOT, true)
            .putString(SNAP_VISUAL_STYLE, style.id)
            .apply()
    }

    suspend fun updateThemeState(
        colorTheme: PrismColorTheme,
        userStoreTheme: PrismColorTheme
    ) {
        val safeStoreTheme = if (
            userStoreTheme == PrismColorTheme.MinimalWhite ||
            userStoreTheme == PrismColorTheme.ClassicDark
        ) {
            PrismColorTheme.default
        } else {
            userStoreTheme
        }
        startupSnapshotPrefs.edit()
            .putBoolean(SNAP_HAS_SNAPSHOT, true)
            .putString(SNAP_COLOR_THEME, colorTheme.id)
            .putString(SNAP_USER_STORE_THEME, safeStoreTheme.id)
            .apply()
        appContext.dataStore.edit { prefs ->
            prefs[KEY_COLOR_THEME] = colorTheme.id
            prefs[KEY_USER_STORE_THEME] = safeStoreTheme.id
        }
    }

    suspend fun updateColorTheme(theme: PrismColorTheme, persistAsStoreTheme: Boolean = false) {
        val shouldPersistStore = persistAsStoreTheme &&
            theme != PrismColorTheme.MinimalWhite &&
            theme != PrismColorTheme.ClassicDark
        writeColorThemeSnapshotSync(theme, persistAsStoreTheme = shouldPersistStore)
        appContext.dataStore.edit { prefs ->
            prefs[KEY_COLOR_THEME] = theme.id
            if (shouldPersistStore) {
                prefs[KEY_USER_STORE_THEME] = theme.id
            }
        }
    }

    suspend fun updateUserStoreTheme(theme: PrismColorTheme) {
        if (theme == PrismColorTheme.MinimalWhite || theme == PrismColorTheme.ClassicDark) return
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_USER_STORE_THEME, theme.id).apply()
        appContext.dataStore.edit { it[KEY_USER_STORE_THEME] = theme.id }
    }

    suspend fun updateVisualStyle(style: PrismVisualStyle) {
        writeVisualStyleSnapshotSync(style)
        appContext.dataStore.edit { it[KEY_VISUAL_STYLE] = style.id }
    }

    suspend fun updateStreamBufferMode(mode: StreamBufferMode) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_STREAM_BUFFER_MODE, mode.name).apply()
        appContext.dataStore.edit { it[KEY_STREAM_BUFFER_MODE] = mode.name }
    }

    suspend fun updateStreamingQualityLimit(limit: StreamingQualityLimit) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_STREAMING_QUALITY_LIMIT, limit.name).apply()
        appContext.dataStore.edit { it[KEY_STREAMING_QUALITY_LIMIT] = limit.name }
    }

    suspend fun updateDefaultSpeed(speed: Float) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putFloat(SNAP_DEFAULT_SPEED, speed).apply()
        appContext.dataStore.edit { it[KEY_DEFAULT_SPEED] = speed }
    }

    suspend fun updateTemporarySpeed(speed: Float) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putFloat(SNAP_TEMP_SPEED, speed).apply()
        appContext.dataStore.edit { it[KEY_TEMP_SPEED] = speed }
    }

    suspend fun updateSeekDuration(durationSec: Int) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putInt(SNAP_SEEK_DURATION, durationSec).apply()
        appContext.dataStore.edit { it[KEY_SEEK_DURATION] = durationSec }
    }

    suspend fun updateGestureBrightness(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_GESTURE_BRIGHTNESS, enabled).apply()
        appContext.dataStore.edit { it[KEY_GESTURE_BRIGHTNESS] = enabled }
    }

    suspend fun updateGestureVolume(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_GESTURE_VOLUME, enabled).apply()
        appContext.dataStore.edit { it[KEY_GESTURE_VOLUME] = enabled }
    }

    suspend fun updateGestureSeek(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_GESTURE_SEEK, enabled).apply()
        appContext.dataStore.edit { it[KEY_GESTURE_SEEK] = enabled }
    }

    suspend fun updateKeepAwake(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_KEEP_AWAKE, enabled).apply()
        appContext.dataStore.edit { it[KEY_KEEP_AWAKE] = enabled }
    }

    suspend fun updateResumePlayback(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_RESUME_PLAYBACK, enabled).apply()
        appContext.dataStore.edit { it[KEY_RESUME_PLAYBACK] = enabled }
    }

    suspend fun updateControlsTimeout(sec: Int) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putInt(SNAP_CONTROLS_TIMEOUT, sec).apply()
        appContext.dataStore.edit { it[KEY_CONTROLS_TIMEOUT] = sec }
    }

    suspend fun updateAspectRatio(ratio: String) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_ASPECT_RATIO, ratio).apply()
        appContext.dataStore.edit { it[KEY_ASPECT_RATIO] = ratio }
    }

    suspend fun updateVideoUnderNotch(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_VIDEO_UNDER_NOTCH, enabled).apply()
        appContext.dataStore.edit { it[KEY_VIDEO_UNDER_NOTCH] = enabled }
    }

    suspend fun updateSubtitleFontSize(size: Int) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putInt(SNAP_SUB_FONT_SIZE, size).apply()
        appContext.dataStore.edit { it[KEY_SUB_FONT_SIZE] = size }
    }

    suspend fun updateSubtitleTextColor(color: String) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_SUB_COLOR, color).apply()
        appContext.dataStore.edit { it[KEY_SUB_COLOR] = color }
    }

    suspend fun updateSubtitleBackgroundColor(bgColor: String) {
        val resetOpacity = bgColor.length == 9
        startupSnapshotPrefs.edit().apply {
            putBoolean(SNAP_HAS_SNAPSHOT, true)
            putString(SNAP_SUB_BG, bgColor)
            if (resetOpacity) putInt(SNAP_SUB_BG_OPACITY, -1)
        }.apply()
        appContext.dataStore.edit { prefs ->
            prefs[KEY_SUB_BG] = bgColor
            if (resetOpacity) prefs[KEY_SUB_BG_OPACITY] = -1
        }
    }

    suspend fun updateSubtitlePosition(position: String) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_SUB_POS, position).apply()
        appContext.dataStore.edit { it[KEY_SUB_POS] = position }
    }

    suspend fun updateSubtitleEdgeType(edgeType: String) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_SUB_EDGE, edgeType).apply()
        appContext.dataStore.edit { it[KEY_SUB_EDGE] = edgeType }
    }

    suspend fun updateSubtitleFont(fontId: String) {
        val safeFontId = SubtitleFontOption.fromId(fontId).id
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_SUB_FONT, safeFontId).apply()
        appContext.dataStore.edit { it[KEY_SUB_FONT] = safeFontId }
    }

    suspend fun updateSubtitleFontWeight(weightMode: String) {
        val safeWeight = when {
            weightMode.equals("BOLD", ignoreCase = true) -> "BOLD"
            weightMode.equals("NORMAL", ignoreCase = true) -> "NORMAL"
            else -> "DEFAULT"
        }
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_SUB_WEIGHT, safeWeight).apply()
        appContext.dataStore.edit { it[KEY_SUB_WEIGHT] = safeWeight }
    }

    suspend fun updateSubtitleBackgroundOpacity(opacityPercent: Int) {
        val clamped = opacityPercent.coerceIn(0, 100)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putInt(SNAP_SUB_BG_OPACITY, clamped).apply()
        appContext.dataStore.edit { prefs ->
            prefs[KEY_SUB_BG_OPACITY] = clamped
            if (clamped > 0 && prefs[KEY_SUB_BG].equals("#00000000", ignoreCase = true)) {
                prefs[KEY_SUB_BG] = "#000000"
                startupSnapshotPrefs.edit().putString(SNAP_SUB_BG, "#000000").apply()
            }
        }
    }

    suspend fun resetMainSubtitleDefaults() {
        val defaults = PlayerSettings()
        startupSnapshotPrefs.edit()
            .putBoolean(SNAP_HAS_SNAPSHOT, true)
            .putInt(SNAP_SUB_FONT_SIZE, defaults.subtitleFontSize)
            .putString(SNAP_SUB_COLOR, defaults.subtitleTextColor)
            .putString(SNAP_SUB_BG, defaults.subtitleBackgroundColor)
            .putString(SNAP_SUB_POS, defaults.subtitlePosition)
            .putString(SNAP_SUB_EDGE, defaults.subtitleEdgeType)
            .putString(SNAP_SUB_FONT, defaults.subtitleFont)
            .putString(SNAP_SUB_WEIGHT, defaults.subtitleFontWeight)
            .putInt(SNAP_SUB_BG_OPACITY, defaults.subtitleBackgroundOpacity)
            .apply()
        appContext.dataStore.edit { prefs ->
            prefs[KEY_SUB_FONT_SIZE] = defaults.subtitleFontSize
            prefs[KEY_SUB_COLOR] = defaults.subtitleTextColor
            prefs[KEY_SUB_BG] = defaults.subtitleBackgroundColor
            prefs[KEY_SUB_POS] = defaults.subtitlePosition
            prefs[KEY_SUB_EDGE] = defaults.subtitleEdgeType
            prefs[KEY_SUB_FONT] = defaults.subtitleFont
            prefs[KEY_SUB_WEIGHT] = defaults.subtitleFontWeight
            prefs[KEY_SUB_BG_OPACITY] = defaults.subtitleBackgroundOpacity
        }
    }

    suspend fun updatePipSubtitleFont(fontId: String) {
        val safeFontId = SubtitleFontOption.fromId(fontId).id
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_PIP_SUB_FONT, safeFontId).apply()
        appContext.dataStore.edit { it[KEY_PIP_SUB_FONT] = safeFontId }
    }

    suspend fun updatePipSubtitleFontSize(sizeSp: Int) {
        val clamped = sizeSp.coerceIn(9, 20)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putInt(SNAP_PIP_SUB_SIZE, clamped).apply()
        appContext.dataStore.edit { it[KEY_PIP_SUB_SIZE] = clamped }
    }

    suspend fun updatePipSubtitleTextColor(color: String) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_PIP_SUB_COLOR, color).apply()
        appContext.dataStore.edit { it[KEY_PIP_SUB_COLOR] = color }
    }

    suspend fun updatePipSubtitleBackgroundColor(bgColor: String) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_PIP_SUB_BG, bgColor).apply()
        appContext.dataStore.edit { it[KEY_PIP_SUB_BG] = bgColor }
    }

    suspend fun updatePipSubtitleBackgroundOpacity(opacityPercent: Int) {
        val clamped = opacityPercent.coerceIn(0, 100)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putInt(SNAP_PIP_SUB_BG_OPACITY, clamped).apply()
        appContext.dataStore.edit { it[KEY_PIP_SUB_BG_OPACITY] = clamped }
    }

    suspend fun updatePipSubtitleEdgeType(edgeType: String) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_PIP_SUB_EDGE, edgeType).apply()
        appContext.dataStore.edit { it[KEY_PIP_SUB_EDGE] = edgeType }
    }

    suspend fun updatePipSubtitlePosition(position: String) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_PIP_SUB_POS, position).apply()
        appContext.dataStore.edit { it[KEY_PIP_SUB_POS] = position }
    }

    suspend fun updatePipSubtitleFontWeight(weightMode: String) {
        val safeWeight = if (weightMode.equals("BOLD", ignoreCase = true)) "BOLD" else "NORMAL"
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_PIP_SUB_WEIGHT, safeWeight).apply()
        appContext.dataStore.edit { it[KEY_PIP_SUB_WEIGHT] = safeWeight }
    }

    suspend fun resetPipSubtitleDefaults() {
        val defaults = PipSubtitleStyle.DEFAULT
        startupSnapshotPrefs.edit()
            .putBoolean(SNAP_HAS_SNAPSHOT, true)
            .putString(SNAP_PIP_SUB_FONT, defaults.subtitleFontId)
            .putInt(SNAP_PIP_SUB_SIZE, defaults.fontSizeSp)
            .putString(SNAP_PIP_SUB_COLOR, defaults.textColorHex)
            .putString(SNAP_PIP_SUB_BG, defaults.backgroundColorHex)
            .putInt(SNAP_PIP_SUB_BG_OPACITY, defaults.backgroundOpacityPercent)
            .putString(SNAP_PIP_SUB_EDGE, defaults.edgeType)
            .putString(SNAP_PIP_SUB_POS, defaults.position)
            .putString(SNAP_PIP_SUB_WEIGHT, defaults.fontWeightMode)
            .apply()
        appContext.dataStore.edit { prefs ->
            prefs[KEY_PIP_SUB_FONT] = defaults.subtitleFontId
            prefs[KEY_PIP_SUB_SIZE] = defaults.fontSizeSp
            prefs[KEY_PIP_SUB_COLOR] = defaults.textColorHex
            prefs[KEY_PIP_SUB_BG] = defaults.backgroundColorHex
            prefs[KEY_PIP_SUB_BG_OPACITY] = defaults.backgroundOpacityPercent
            prefs[KEY_PIP_SUB_EDGE] = defaults.edgeType
            prefs[KEY_PIP_SUB_POS] = defaults.position
            prefs[KEY_PIP_SUB_WEIGHT] = defaults.fontWeightMode
        }
    }

    suspend fun updateNavStyle(style: NavigationStyle) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_NAV_STYLE, style.name).apply()
        appContext.dataStore.edit { it[KEY_NAV_STYLE] = style.name }
    }

    suspend fun updateSwipeScreenStyle(style: SwipeScreenStyle) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_SWIPE_SCREEN_STYLE, style.name).apply()
        appContext.dataStore.edit { it[KEY_SWIPE_SCREEN_STYLE] = style.name }
    }

    suspend fun updateNavPosition(position: NavigationPosition) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_NAV_POSITION, position.name).apply()
        appContext.dataStore.edit { it[KEY_NAV_POSITION] = position.name }
    }

    suspend fun updateNavCompactMode(compact: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_NAV_COMPACT, compact).apply()
        appContext.dataStore.edit { it[KEY_NAV_COMPACT] = compact }
    }

    suspend fun updateNavShowLabels(showLabels: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_NAV_SHOW_LABELS, showLabels).apply()
        appContext.dataStore.edit { it[KEY_NAV_SHOW_LABELS] = showLabels }
    }

    suspend fun updateNavOrder(order: List<String>) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_NAV_ORDER, order.joinToString(",")).apply()
        appContext.dataStore.edit { it[KEY_NAV_ORDER] = order.joinToString(",") }
    }

    suspend fun updateNavHiddenItems(hidden: Set<String>) {
        val safeHidden = hidden.filter { it != "HOME" && it != "SETTINGS" }
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_NAV_HIDDEN, safeHidden.joinToString(",")).apply()
        appContext.dataStore.edit { it[KEY_NAV_HIDDEN] = safeHidden.joinToString(",") }
    }

    suspend fun updateEqualizerConfig(
        enabled: Boolean,
        presetId: String,
        bandLevelsDb: List<Float>,
        customBandLevelsDb: List<Float>,
        bassBoostPercent: Int
    ) {
        val safePresetId = EqualizerPreset.fromId(presetId).id
        val bandsStr = AudioEqualizerMath.serializeBandLevels(bandLevelsDb)
        val customBandsStr = AudioEqualizerMath.serializeBandLevels(customBandLevelsDb)
        val clampedBass = bassBoostPercent.coerceIn(0, 100)
        startupSnapshotPrefs.edit()
            .putBoolean(SNAP_HAS_SNAPSHOT, true)
            .putBoolean(SNAP_EQ_ENABLED, enabled)
            .putString(SNAP_EQ_PRESET, safePresetId)
            .putString(SNAP_EQ_BANDS, bandsStr)
            .putString(SNAP_EQ_CUSTOM_BANDS, customBandsStr)
            .putInt(SNAP_EQ_BASS_BOOST, clampedBass)
            .apply()
        appContext.dataStore.edit { prefs ->
            prefs[KEY_EQ_ENABLED] = enabled
            prefs[KEY_EQ_PRESET] = safePresetId
            prefs[KEY_EQ_BANDS] = bandsStr
            prefs[KEY_EQ_CUSTOM_BANDS] = customBandsStr
            prefs[KEY_EQ_BASS_BOOST] = clampedBass
        }
    }

    suspend fun applySettings(imported: PlayerSettings) {
        val safeOrder = imported.navOrder.filter { it in DEFAULT_NAV_ORDER }.distinct().let { items ->
            if (items.isEmpty()) DEFAULT_NAV_ORDER else items + DEFAULT_NAV_ORDER.filter { it !in items }
        }
        val safeHidden = imported.navHiddenItems.filter { it != "HOME" && it != "SETTINGS" }.toSet()
        val safePresetId = EqualizerPreset.fromId(imported.eqPreset).id
        val safeEqBands = AudioEqualizerMath.sanitizeBandLevels(imported.eqBandLevelsDb)
        val safeCustomEqBands = AudioEqualizerMath.sanitizeBandLevels(imported.eqCustomBandLevelsDb)
        val safeBassBoost = imported.eqBassBoostPercent.coerceIn(0, 100)
        val safePipFont = SubtitleFontOption.fromId(imported.pipSubtitleFont).id
        val safePipSize = imported.pipSubtitleFontSize.coerceIn(9, 20)
        val safePipOpacity = imported.pipSubtitleBackgroundOpacity.coerceIn(0, 100)
        val safePipWeight = if (imported.pipSubtitleFontWeight.equals("BOLD", ignoreCase = true)) "BOLD" else "NORMAL"
        val safeSubFont = SubtitleFontOption.fromId(imported.subtitleFont).id
        val safeSubWeight = when {
            imported.subtitleFontWeight.equals("BOLD", ignoreCase = true) -> "BOLD"
            imported.subtitleFontWeight.equals("NORMAL", ignoreCase = true) -> "NORMAL"
            else -> "DEFAULT"
        }
        val safeSubOpacity = if (imported.subtitleBackgroundOpacity in 0..100) imported.subtitleBackgroundOpacity else -1
        writeStartupSnapshot(
            imported.copy(
                navOrder = safeOrder,
                navHiddenItems = safeHidden,
                eqPreset = safePresetId,
                eqBandLevelsDb = safeEqBands,
                eqCustomBandLevelsDb = safeCustomEqBands,
                eqBassBoostPercent = safeBassBoost,
                subtitleFont = safeSubFont,
                subtitleFontWeight = safeSubWeight,
                subtitleBackgroundOpacity = safeSubOpacity,
                pipSubtitleFont = safePipFont,
                pipSubtitleFontSize = safePipSize,
                pipSubtitleBackgroundOpacity = safePipOpacity,
                pipSubtitleFontWeight = safePipWeight
            )
        )

        appContext.dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = imported.themeMode.name
            prefs[KEY_COLOR_THEME] = imported.colorTheme.id
            val importedStoreTheme = imported.userStoreTheme
                ?.takeIf { it != PrismColorTheme.MinimalWhite && it != PrismColorTheme.ClassicDark }
                ?: imported.colorTheme.takeIf { it != PrismColorTheme.MinimalWhite && it != PrismColorTheme.ClassicDark }
            if (importedStoreTheme != null) {
                prefs[KEY_USER_STORE_THEME] = importedStoreTheme.id
            }
            prefs[KEY_VISUAL_STYLE] = imported.visualStyle.id
            prefs[KEY_STREAM_BUFFER_MODE] = imported.streamBufferMode.name
            prefs[KEY_STREAMING_QUALITY_LIMIT] = imported.streamingQualityLimit.name
            prefs[KEY_DEFAULT_SPEED] = imported.defaultSpeed
            prefs[KEY_TEMP_SPEED] = imported.temporarySpeed
            prefs[KEY_SEEK_DURATION] = imported.seekDurationSec
            prefs[KEY_GESTURE_BRIGHTNESS] = imported.gestureBrightness
            prefs[KEY_GESTURE_VOLUME] = imported.gestureVolume
            prefs[KEY_GESTURE_SEEK] = imported.gestureSeek
            prefs[KEY_KEEP_AWAKE] = imported.keepScreenAwake
            prefs[KEY_RESUME_PLAYBACK] = imported.resumePlayback
            prefs[KEY_CONTROLS_TIMEOUT] = imported.controlsTimeoutSec
            prefs[KEY_ASPECT_RATIO] = imported.defaultAspectRatio
            prefs[KEY_VIDEO_UNDER_NOTCH] = imported.videoUnderNotch
            prefs[KEY_SUB_FONT_SIZE] = imported.subtitleFontSize
            prefs[KEY_SUB_COLOR] = imported.subtitleTextColor
            prefs[KEY_SUB_BG] = imported.subtitleBackgroundColor
            prefs[KEY_SUB_POS] = imported.subtitlePosition
            prefs[KEY_SUB_EDGE] = imported.subtitleEdgeType
            prefs[KEY_SUB_FONT] = safeSubFont
            prefs[KEY_SUB_WEIGHT] = safeSubWeight
            prefs[KEY_SUB_BG_OPACITY] = safeSubOpacity
            prefs[KEY_NAV_STYLE] = imported.navStyle.name
            prefs[KEY_SWIPE_SCREEN_STYLE] = imported.swipeScreenStyle.name
            prefs[KEY_NAV_POSITION] = imported.navPosition.name
            prefs[KEY_NAV_COMPACT] = imported.navCompactMode
            prefs[KEY_NAV_SHOW_LABELS] = imported.navShowLabels
            prefs[KEY_NAV_ORDER] = safeOrder.joinToString(",")
            prefs[KEY_NAV_HIDDEN] = safeHidden.joinToString(",")
            prefs[KEY_EQ_ENABLED] = imported.eqEnabled
            prefs[KEY_EQ_PRESET] = safePresetId
            prefs[KEY_EQ_BANDS] = AudioEqualizerMath.serializeBandLevels(safeEqBands)
            prefs[KEY_EQ_CUSTOM_BANDS] = AudioEqualizerMath.serializeBandLevels(safeCustomEqBands)
            prefs[KEY_EQ_BASS_BOOST] = safeBassBoost
            prefs[KEY_PIP_SUB_FONT] = safePipFont
            prefs[KEY_PIP_SUB_SIZE] = safePipSize
            prefs[KEY_PIP_SUB_COLOR] = imported.pipSubtitleTextColor
            prefs[KEY_PIP_SUB_BG] = imported.pipSubtitleBackgroundColor
            prefs[KEY_PIP_SUB_BG_OPACITY] = safePipOpacity
            prefs[KEY_PIP_SUB_EDGE] = imported.pipSubtitleEdgeType
            prefs[KEY_PIP_SUB_POS] = imported.pipSubtitlePosition
            prefs[KEY_PIP_SUB_WEIGHT] = safePipWeight
            prefs[KEY_STATS_VISIBLE_FIELDS] = PlayerCustomizationCodecs.encodeCsvSet(
                imported.statsVisibleFields.filter { it in StatsOverlayField.ALL_IDS }.toSet()
            )
            prefs[KEY_STATS_COMPACT] = imported.statsOverlayCompact
            prefs[KEY_VIDEO_ENH_PRESET] = VideoEnhancementPreset.fromId(imported.videoEnhancementPreset).id
            prefs[KEY_VIDEO_BRIGHTNESS] = imported.videoBrightness.coerceIn(-0.5f, 0.5f)
            prefs[KEY_VIDEO_CONTRAST] = imported.videoContrast.coerceIn(0.5f, 1.75f)
            prefs[KEY_VIDEO_SATURATION] = imported.videoSaturation.coerceIn(0f, 2f)
            prefs[KEY_VIDEO_GAMMA] = imported.videoGamma.coerceIn(0.5f, 2f)
            prefs[KEY_VIDEO_TEMPERATURE] = imported.videoTemperature.coerceIn(-1f, 1f)
            prefs[KEY_VIDEO_SHARPENING] = imported.videoSharpening.coerceIn(0f, 1f)
            prefs[KEY_VIDEO_NIGHT_MODE_ENABLED] = imported.videoNightModeEnabled
            prefs[KEY_VIDEO_NIGHT_MODE_INTENSITY] = imported.videoNightModeIntensity.coerceIn(0f, 1f)
            prefs[KEY_REMEMBER_VIDEO_ADJ] = imported.rememberVideoAdjustments
            prefs[KEY_LOCK_UNLOCK_MODE] = LockUnlockMode.fromId(imported.lockUnlockMode).id
            prefs[KEY_LOCK_CONFIRM] = imported.lockRequireConfirmation
            prefs[KEY_LOCK_ALLOWED_CONTROLS] = PlayerCustomizationCodecs.encodeCsvSet(
                imported.lockAllowedControls.filter { it in LockedAllowedControl.ALL_IDS }.toSet()
            )
            val safeHudHidden = imported.hudHiddenControls.filter { it in HudControlId.ALL_IDS }.toSet()
            val safeHudOptional = imported.hudVisibleOptionalDockControls.filter { it in HudControlId.OPTIONAL_DOCK_IDS }.toSet()
            val resolvedPresetId = HudPreset.detect(safeHudHidden, safeHudOptional).id
            prefs[KEY_HUD_PRESET] = resolvedPresetId
            prefs[KEY_HUD_DOCK_ORDER] = PlayerCustomizationCodecs.encodeCsvList(HudControlId.sanitizeDockOrder(imported.hudDockOrder))
            prefs[KEY_HUD_HIDDEN_CONTROLS] = PlayerCustomizationCodecs.encodeCsvSet(safeHudHidden)
            prefs[KEY_HUD_VISIBLE_OPTIONAL_DOCK] = PlayerCustomizationCodecs.encodeCsvSet(safeHudOptional)
            prefs[KEY_QUICK_MENU_HIDDEN] = PlayerCustomizationCodecs.encodeCsvSet(
                imported.quickMenuHiddenControls.filter { it in QuickMenuControlId.ALL_IDS }.toSet()
            )
            prefs[KEY_GESTURE_ACTION_MAP] = PlayerCustomizationCodecs.encodeGestureMap(imported.gestureActionMap)
            prefs[KEY_GESTURE_SENSITIVITY] = imported.gestureSensitivity.coerceIn(0.5f, 2f)
            prefs[KEY_GESTURE_PINCH_ZOOM] = imported.gesturePinchZoom
            prefs[KEY_GESTURE_LONG_PRESS] = imported.gestureLongPress
            prefs[KEY_GESTURE_DOUBLE_TAP] = imported.gestureDoubleTap
            prefs[KEY_DEFAULT_AUDIO_MODE] = DefaultAudioTrackMode.fromId(imported.defaultAudioTrackMode).id
            prefs[KEY_PREFERRED_AUDIO_LANG] = imported.preferredAudioLanguage
            prefs[KEY_LAST_AUDIO_LANG] = imported.lastSelectedAudioLanguage
            prefs[KEY_DEFAULT_SUBS_ENABLED] = imported.defaultSubtitlesEnabled
            prefs[KEY_PREFERRED_SUB_LANG] = imported.preferredSubtitleLanguage
            prefs[KEY_DEFAULT_SUB_DELAY_MS] = imported.defaultSubtitleDelayMs.coerceIn(-10_000L, 10_000L)
            prefs[KEY_DEFAULT_PLAYER_BRIGHTNESS] = if (imported.defaultPlayerBrightness < 0f) -1f else imported.defaultPlayerBrightness.coerceIn(0.05f, 1f)
            prefs[KEY_PREFERRED_ZOOM_MODE] = PreferredZoomMode.fromId(imported.preferredZoomMode).id
            prefs[KEY_LAST_ZOOM_SCALE] = imported.lastVideoZoomScale.coerceIn(1f, 3f)
            prefs[KEY_DEFAULT_ORIENTATION] = DefaultOrientationMode.fromId(imported.defaultOrientationMode).id
            prefs[KEY_AUTO_RESUME] = imported.autoResumeOnReopen
            prefs[KEY_AUTO_PLAY_NEXT] = imported.autoPlayNextEnabled
            prefs[KEY_DECODER_PREF] = DecoderPreference.fromId(imported.decoderPreference).id
            prefs[KEY_ENABLE_SCRUB_THUMBNAILS] = imported.enableScrubThumbnails
            prefs[KEY_IPTV_SWIPE_CHANNEL_SWITCH] = imported.iptvSwipeChannelSwitch
            prefs[KEY_IPTV_CHANNEL_INFO_DURATION] = imported.iptvChannelInfoDurationSec.coerceIn(2, 10)
            prefs[KEY_CAST_DISCOVERY_ENABLED] = imported.castDiscoveryEnabled
            prefs[KEY_CAST_AUTO_DISCOVER_ON_OPEN] = imported.castAutoDiscoverOnOpen
            prefs[KEY_CAST_STOP_DISCOVERY_ON_CLOSE] = imported.castStopDiscoveryOnClose
            prefs[KEY_CAST_PREFERRED_PROTOCOL] = CastProtocolPreference.fromId(imported.castPreferredProtocol).id
            prefs[KEY_CAST_DISCONNECT_BEHAVIOR] = CastDisconnectBehavior.fromId(imported.castDisconnectBehavior).id
        }
    }

    // --- Playback Statistics Overlay ---

    suspend fun updateStatsVisibleFields(fields: Set<String>) {
        val safe = fields.filter { it in StatsOverlayField.ALL_IDS }.toSet()
        val encoded = PlayerCustomizationCodecs.encodeCsvSet(safe)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_STATS_VISIBLE_FIELDS, encoded).apply()
        appContext.dataStore.edit { it[KEY_STATS_VISIBLE_FIELDS] = encoded }
    }

    suspend fun updateStatsOverlayCompact(compact: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_STATS_COMPACT, compact).apply()
        appContext.dataStore.edit { it[KEY_STATS_COMPACT] = compact }
    }

    // --- Real-Time Video Enhancement ---

    suspend fun updateVideoEnhancement(config: VideoEnhancementConfig) {
        val safe = config.clamped()
        startupSnapshotPrefs.edit()
            .putBoolean(SNAP_HAS_SNAPSHOT, true)
            .putString(SNAP_VIDEO_ENH_PRESET, safe.preset.id)
            .putFloat(SNAP_VIDEO_BRIGHTNESS, safe.brightness)
            .putFloat(SNAP_VIDEO_CONTRAST, safe.contrast)
            .putFloat(SNAP_VIDEO_SATURATION, safe.saturation)
            .putFloat(SNAP_VIDEO_GAMMA, safe.gamma)
            .putFloat(SNAP_VIDEO_TEMPERATURE, safe.temperature)
            .putFloat(SNAP_VIDEO_SHARPENING, safe.sharpening)
            .putBoolean(SNAP_VIDEO_NIGHT_MODE_ENABLED, safe.nightModeEnabled)
            .putFloat(SNAP_VIDEO_NIGHT_MODE_INTENSITY, safe.nightModeIntensity)
            .apply()
        appContext.dataStore.edit { prefs ->
            prefs[KEY_VIDEO_ENH_PRESET] = safe.preset.id
            prefs[KEY_VIDEO_BRIGHTNESS] = safe.brightness
            prefs[KEY_VIDEO_CONTRAST] = safe.contrast
            prefs[KEY_VIDEO_SATURATION] = safe.saturation
            prefs[KEY_VIDEO_GAMMA] = safe.gamma
            prefs[KEY_VIDEO_TEMPERATURE] = safe.temperature
            prefs[KEY_VIDEO_SHARPENING] = safe.sharpening
            prefs[KEY_VIDEO_NIGHT_MODE_ENABLED] = safe.nightModeEnabled
            prefs[KEY_VIDEO_NIGHT_MODE_INTENSITY] = safe.nightModeIntensity
        }
    }

    suspend fun updateRememberVideoAdjustments(remember: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_REMEMBER_VIDEO_ADJ, remember).apply()
        appContext.dataStore.edit { it[KEY_REMEMBER_VIDEO_ADJ] = remember }
    }

    // --- Screen & Control Lock ---

    suspend fun updateLockUnlockMode(mode: LockUnlockMode) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_LOCK_UNLOCK_MODE, mode.id).apply()
        appContext.dataStore.edit { it[KEY_LOCK_UNLOCK_MODE] = mode.id }
    }

    suspend fun updateLockRequireConfirmation(requireConfirmation: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_LOCK_CONFIRM, requireConfirmation).apply()
        appContext.dataStore.edit { it[KEY_LOCK_CONFIRM] = requireConfirmation }
    }

    suspend fun updateLockAllowedControls(allowed: Set<String>) {
        val safe = allowed.filter { it in LockedAllowedControl.ALL_IDS }.toSet()
        val encoded = PlayerCustomizationCodecs.encodeCsvSet(safe)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_LOCK_ALLOWED_CONTROLS, encoded).apply()
        appContext.dataStore.edit { it[KEY_LOCK_ALLOWED_CONTROLS] = encoded }
    }

    // --- Player HUD & Quick Menu Customization ---

    suspend fun updateHudDockOrder(order: List<String>) {
        val safe = HudControlId.sanitizeDockOrder(order)
        val encoded = PlayerCustomizationCodecs.encodeCsvList(safe)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_HUD_DOCK_ORDER, encoded).apply()
        appContext.dataStore.edit { it[KEY_HUD_DOCK_ORDER] = encoded }
    }

    suspend fun updateHudPreset(preset: HudPreset) {
        if (preset == HudPreset.CUSTOM) {
            startupSnapshotPrefs.edit()
                .putBoolean(SNAP_HAS_SNAPSHOT, true)
                .putString(SNAP_HUD_PRESET, preset.id)
                .apply()
            appContext.dataStore.edit { it[KEY_HUD_PRESET] = preset.id }
            return
        }
        val hiddenEncoded = PlayerCustomizationCodecs.encodeCsvSet(preset.hiddenControls)
        val optionalEncoded = PlayerCustomizationCodecs.encodeCsvSet(preset.visibleOptionalDockControls)
        startupSnapshotPrefs.edit()
            .putBoolean(SNAP_HAS_SNAPSHOT, true)
            .putString(SNAP_HUD_PRESET, preset.id)
            .putString(SNAP_HUD_HIDDEN_CONTROLS, hiddenEncoded)
            .putString(SNAP_HUD_VISIBLE_OPTIONAL_DOCK, optionalEncoded)
            .apply()
        appContext.dataStore.edit { prefs ->
            prefs[KEY_HUD_PRESET] = preset.id
            prefs[KEY_HUD_HIDDEN_CONTROLS] = hiddenEncoded
            prefs[KEY_HUD_VISIBLE_OPTIONAL_DOCK] = optionalEncoded
        }
    }

    suspend fun updateHudHiddenControls(hidden: Set<String>) {
        val safe = hidden.filter { it in HudControlId.ALL_IDS }.toSet()
        val encoded = PlayerCustomizationCodecs.encodeCsvSet(safe)
        var detectedPreset = HudPreset.CUSTOM.id
        appContext.dataStore.edit { prefs ->
            val currentOptional = PlayerCustomizationCodecs.decodeCsvSet(
                prefs[KEY_HUD_VISIBLE_OPTIONAL_DOCK],
                emptySet(),
                HudControlId.OPTIONAL_DOCK_IDS
            )
            detectedPreset = HudPreset.detect(safe, currentOptional).id
            prefs[KEY_HUD_HIDDEN_CONTROLS] = encoded
            prefs[KEY_HUD_PRESET] = detectedPreset
        }
        startupSnapshotPrefs.edit()
            .putBoolean(SNAP_HAS_SNAPSHOT, true)
            .putString(SNAP_HUD_HIDDEN_CONTROLS, encoded)
            .putString(SNAP_HUD_PRESET, detectedPreset)
            .apply()
    }

    suspend fun updateHudVisibleOptionalDockControls(visible: Set<String>) {
        val safe = visible.filter { it in HudControlId.OPTIONAL_DOCK_IDS }.toSet()
        val encoded = PlayerCustomizationCodecs.encodeCsvSet(safe)
        var detectedPreset = HudPreset.CUSTOM.id
        appContext.dataStore.edit { prefs ->
            val currentHidden = PlayerCustomizationCodecs.decodeCsvSet(
                prefs[KEY_HUD_HIDDEN_CONTROLS],
                HudPreset.EASY.hiddenControls,
                HudControlId.ALL_IDS
            )
            detectedPreset = HudPreset.detect(currentHidden, safe).id
            prefs[KEY_HUD_VISIBLE_OPTIONAL_DOCK] = encoded
            prefs[KEY_HUD_PRESET] = detectedPreset
        }
        startupSnapshotPrefs.edit()
            .putBoolean(SNAP_HAS_SNAPSHOT, true)
            .putString(SNAP_HUD_VISIBLE_OPTIONAL_DOCK, encoded)
            .putString(SNAP_HUD_PRESET, detectedPreset)
            .apply()
    }

    suspend fun updateQuickMenuHiddenControls(hidden: Set<String>) {
        val safe = hidden.filter { it in QuickMenuControlId.ALL_IDS }.toSet()
        val encoded = PlayerCustomizationCodecs.encodeCsvSet(safe)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_QUICK_MENU_HIDDEN, encoded).apply()
        appContext.dataStore.edit { it[KEY_QUICK_MENU_HIDDEN] = encoded }
    }

    // --- Gesture Customization ---

    suspend fun updateGestureActionMap(map: Map<String, String>) {
        val encoded = PlayerCustomizationCodecs.encodeGestureMap(map)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_GESTURE_ACTION_MAP, encoded).apply()
        appContext.dataStore.edit { it[KEY_GESTURE_ACTION_MAP] = encoded }
    }

    suspend fun updateGestureSensitivity(sensitivity: Float) {
        val clamped = sensitivity.coerceIn(0.5f, 2.0f)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putFloat(SNAP_GESTURE_SENSITIVITY, clamped).apply()
        appContext.dataStore.edit { it[KEY_GESTURE_SENSITIVITY] = clamped }
    }

    suspend fun updateGesturePinchZoom(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_GESTURE_PINCH_ZOOM, enabled).apply()
        appContext.dataStore.edit { it[KEY_GESTURE_PINCH_ZOOM] = enabled }
    }

    suspend fun updateGestureLongPress(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_GESTURE_LONG_PRESS, enabled).apply()
        appContext.dataStore.edit { it[KEY_GESTURE_LONG_PRESS] = enabled }
    }

    suspend fun updateGestureDoubleTap(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_GESTURE_DOUBLE_TAP, enabled).apply()
        appContext.dataStore.edit { it[KEY_GESTURE_DOUBLE_TAP] = enabled }
    }

    // --- Audio, Subtitle, Video & Playback Customization Defaults ---

    suspend fun updateDefaultAudioTrackMode(mode: DefaultAudioTrackMode) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_DEFAULT_AUDIO_MODE, mode.id).apply()
        appContext.dataStore.edit { it[KEY_DEFAULT_AUDIO_MODE] = mode.id }
    }

    suspend fun updatePreferredAudioLanguage(languageCode: String) {
        val clean = languageCode.trim().lowercase()
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_PREFERRED_AUDIO_LANG, clean).apply()
        appContext.dataStore.edit { it[KEY_PREFERRED_AUDIO_LANG] = clean }
    }

    suspend fun updateLastSelectedAudioLanguage(languageCode: String) {
        val clean = languageCode.trim().lowercase()
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_LAST_AUDIO_LANG, clean).apply()
        appContext.dataStore.edit { it[KEY_LAST_AUDIO_LANG] = clean }
    }

    suspend fun updateDefaultSubtitlesEnabled(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_DEFAULT_SUBS_ENABLED, enabled).apply()
        appContext.dataStore.edit { it[KEY_DEFAULT_SUBS_ENABLED] = enabled }
    }

    suspend fun updatePreferredSubtitleLanguage(languageCode: String) {
        val clean = languageCode.trim().lowercase()
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_PREFERRED_SUB_LANG, clean).apply()
        appContext.dataStore.edit { it[KEY_PREFERRED_SUB_LANG] = clean }
    }

    suspend fun updateDefaultSubtitleDelayMs(delayMs: Long) {
        val clamped = delayMs.coerceIn(-10_000L, 10_000L)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putLong(SNAP_DEFAULT_SUB_DELAY_MS, clamped).apply()
        appContext.dataStore.edit { it[KEY_DEFAULT_SUB_DELAY_MS] = clamped }
    }

    suspend fun updateDefaultPlayerBrightness(brightnessFraction: Float) {
        val safe = if (brightnessFraction < 0f) -1f else brightnessFraction.coerceIn(0.05f, 1f)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putFloat(SNAP_DEFAULT_PLAYER_BRIGHTNESS, safe).apply()
        appContext.dataStore.edit { it[KEY_DEFAULT_PLAYER_BRIGHTNESS] = safe }
    }

    suspend fun updatePreferredZoomMode(mode: PreferredZoomMode) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_PREFERRED_ZOOM_MODE, mode.id).apply()
        appContext.dataStore.edit { it[KEY_PREFERRED_ZOOM_MODE] = mode.id }
    }

    suspend fun updateLastVideoZoomScale(scale: Float) {
        val safe = scale.coerceIn(1f, 3f)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putFloat(SNAP_LAST_ZOOM_SCALE, safe).apply()
        appContext.dataStore.edit { it[KEY_LAST_ZOOM_SCALE] = safe }
    }

    suspend fun updateDefaultOrientationMode(mode: DefaultOrientationMode) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_DEFAULT_ORIENTATION, mode.id).apply()
        appContext.dataStore.edit { it[KEY_DEFAULT_ORIENTATION] = mode.id }
    }

    suspend fun updateAutoResumeOnReopen(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_AUTO_RESUME, enabled).apply()
        appContext.dataStore.edit { it[KEY_AUTO_RESUME] = enabled }
    }

    suspend fun updateAutoPlayNextEnabled(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_AUTO_PLAY_NEXT, enabled).apply()
        appContext.dataStore.edit { it[KEY_AUTO_PLAY_NEXT] = enabled }
    }

    suspend fun updateDecoderPreference(preference: DecoderPreference) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_DECODER_PREF, preference.id).apply()
        appContext.dataStore.edit { it[KEY_DECODER_PREF] = preference.id }
    }

    suspend fun updateEnableScrubThumbnails(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_ENABLE_SCRUB_THUMBNAILS, enabled).apply()
        appContext.dataStore.edit { it[KEY_ENABLE_SCRUB_THUMBNAILS] = enabled }
    }

    suspend fun updateIptvSwipeChannelSwitch(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_IPTV_SWIPE_CHANNEL_SWITCH, enabled).apply()
        appContext.dataStore.edit { it[KEY_IPTV_SWIPE_CHANNEL_SWITCH] = enabled }
    }

    suspend fun updateIptvChannelInfoDurationSec(durationSec: Int) {
        val clamped = durationSec.coerceIn(2, 10)
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putInt(SNAP_IPTV_CHANNEL_INFO_DURATION, clamped).apply()
        appContext.dataStore.edit { it[KEY_IPTV_CHANNEL_INFO_DURATION] = clamped }
    }

    // --- TV Casting (Chromecast & DLNA) ---

    suspend fun updateCastDiscoveryEnabled(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_CAST_DISCOVERY_ENABLED, enabled).apply()
        appContext.dataStore.edit { it[KEY_CAST_DISCOVERY_ENABLED] = enabled }
    }

    suspend fun updateCastAutoDiscoverOnOpen(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_CAST_AUTO_DISCOVER_ON_OPEN, enabled).apply()
        appContext.dataStore.edit { it[KEY_CAST_AUTO_DISCOVER_ON_OPEN] = enabled }
    }

    suspend fun updateCastStopDiscoveryOnClose(enabled: Boolean) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putBoolean(SNAP_CAST_STOP_DISCOVERY_ON_CLOSE, enabled).apply()
        appContext.dataStore.edit { it[KEY_CAST_STOP_DISCOVERY_ON_CLOSE] = enabled }
    }

    suspend fun updateCastPreferredProtocol(pref: CastProtocolPreference) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_CAST_PREFERRED_PROTOCOL, pref.id).apply()
        appContext.dataStore.edit { it[KEY_CAST_PREFERRED_PROTOCOL] = pref.id }
    }

    suspend fun updateCastDisconnectBehavior(behavior: CastDisconnectBehavior) {
        startupSnapshotPrefs.edit().putBoolean(SNAP_HAS_SNAPSHOT, true).putString(SNAP_CAST_DISCONNECT_BEHAVIOR, behavior.id).apply()
        appContext.dataStore.edit { it[KEY_CAST_DISCONNECT_BEHAVIOR] = behavior.id }
    }

    suspend fun resetCustomizationCategory(category: CustomizationCategory, current: PlayerSettings) {
        val defaults = PlayerSettings()
        val next = when (category) {
            CustomizationCategory.HUD -> current.copy(
                hudPreset = defaults.hudPreset,
                hudDockOrder = defaults.hudDockOrder,
                hudHiddenControls = defaults.hudHiddenControls,
                hudVisibleOptionalDockControls = defaults.hudVisibleOptionalDockControls,
                quickMenuHiddenControls = defaults.quickMenuHiddenControls,
                statsVisibleFields = defaults.statsVisibleFields,
                statsOverlayCompact = defaults.statsOverlayCompact,
                controlsTimeoutSec = defaults.controlsTimeoutSec,
                iptvChannelInfoDurationSec = defaults.iptvChannelInfoDurationSec
            )
            CustomizationCategory.GESTURES -> current.copy(
                gestureBrightness = defaults.gestureBrightness,
                gestureVolume = defaults.gestureVolume,
                gestureSeek = defaults.gestureSeek,
                gestureActionMap = defaults.gestureActionMap,
                gestureSensitivity = defaults.gestureSensitivity,
                gesturePinchZoom = defaults.gesturePinchZoom,
                gestureLongPress = defaults.gestureLongPress,
                gestureDoubleTap = defaults.gestureDoubleTap,
                seekDurationSec = defaults.seekDurationSec,
                temporarySpeed = defaults.temporarySpeed,
                iptvSwipeChannelSwitch = defaults.iptvSwipeChannelSwitch
            )
            CustomizationCategory.LOCK -> current.copy(
                lockUnlockMode = defaults.lockUnlockMode,
                lockRequireConfirmation = defaults.lockRequireConfirmation,
                lockAllowedControls = defaults.lockAllowedControls
            )
            CustomizationCategory.VIDEO -> current.copy(
                defaultPlayerBrightness = defaults.defaultPlayerBrightness,
                defaultAspectRatio = defaults.defaultAspectRatio,
                preferredZoomMode = defaults.preferredZoomMode,
                lastVideoZoomScale = defaults.lastVideoZoomScale,
                videoEnhancementPreset = defaults.videoEnhancementPreset,
                videoBrightness = defaults.videoBrightness,
                videoContrast = defaults.videoContrast,
                videoSaturation = defaults.videoSaturation,
                videoGamma = defaults.videoGamma,
                videoTemperature = defaults.videoTemperature,
                videoSharpening = defaults.videoSharpening,
                videoNightModeEnabled = defaults.videoNightModeEnabled,
                videoNightModeIntensity = defaults.videoNightModeIntensity,
                defaultOrientationMode = defaults.defaultOrientationMode,
                rememberVideoAdjustments = defaults.rememberVideoAdjustments,
                videoUnderNotch = defaults.videoUnderNotch
            )
            CustomizationCategory.AUDIO -> current.copy(
                eqEnabled = defaults.eqEnabled,
                eqPreset = defaults.eqPreset,
                eqBandLevelsDb = defaults.eqBandLevelsDb,
                eqCustomBandLevelsDb = defaults.eqCustomBandLevelsDb,
                eqBassBoostPercent = defaults.eqBassBoostPercent,
                defaultAudioTrackMode = defaults.defaultAudioTrackMode,
                preferredAudioLanguage = defaults.preferredAudioLanguage,
                lastSelectedAudioLanguage = defaults.lastSelectedAudioLanguage
            )
            CustomizationCategory.SUBTITLES -> current.copy(
                defaultSubtitlesEnabled = defaults.defaultSubtitlesEnabled,
                preferredSubtitleLanguage = defaults.preferredSubtitleLanguage,
                defaultSubtitleDelayMs = defaults.defaultSubtitleDelayMs,
                subtitleFontSize = defaults.subtitleFontSize,
                subtitleTextColor = defaults.subtitleTextColor,
                subtitleBackgroundColor = defaults.subtitleBackgroundColor,
                subtitlePosition = defaults.subtitlePosition,
                subtitleEdgeType = defaults.subtitleEdgeType,
                subtitleFont = defaults.subtitleFont,
                subtitleFontWeight = defaults.subtitleFontWeight,
                subtitleBackgroundOpacity = defaults.subtitleBackgroundOpacity
            )
            CustomizationCategory.PLAYBACK -> current.copy(
                defaultSpeed = defaults.defaultSpeed,
                seekDurationSec = defaults.seekDurationSec,
                resumePlayback = defaults.resumePlayback,
                autoResumeOnReopen = defaults.autoResumeOnReopen,
                autoPlayNextEnabled = defaults.autoPlayNextEnabled,
                keepScreenAwake = defaults.keepScreenAwake,
                decoderPreference = defaults.decoderPreference,
                streamBufferMode = defaults.streamBufferMode,
                streamingQualityLimit = defaults.streamingQualityLimit,
                enableScrubThumbnails = defaults.enableScrubThumbnails
            )
            CustomizationCategory.BACKUP -> defaults.copy(
                themeMode = current.themeMode,
                colorTheme = current.colorTheme,
                visualStyle = current.visualStyle,
                navStyle = current.navStyle,
                swipeScreenStyle = current.swipeScreenStyle,
                navPosition = current.navPosition,
                navCompactMode = current.navCompactMode,
                navShowLabels = current.navShowLabels,
                navOrder = current.navOrder,
                navHiddenItems = current.navHiddenItems
            )
        }
        applySettings(next)
    }

    suspend fun resetAllCustomizationDefaults(current: PlayerSettings) {
        resetCustomizationCategory(CustomizationCategory.BACKUP, current)
    }
}
