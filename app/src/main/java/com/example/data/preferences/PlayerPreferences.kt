package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.PrismColorTheme
import com.example.ui.theme.PrismVisualStyle
import com.example.ui.theme.SubtitleFontOption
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
    MODERN_FROST("Modern Frosted Glass", "Layered translucent frosted bar with dual specular borders & sliding lens")
}

enum class NavigationPosition(val label: String) {
    BOTTOM("Bottom"),
    TOP("Top")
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

val DEFAULT_NAV_ORDER = listOf("HOME", "LIBRARY", "ONLINE", "IPTV")

data class PlayerSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val colorTheme: PrismColorTheme = PrismColorTheme.default,
    val visualStyle: PrismVisualStyle = PrismVisualStyle.default,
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
    // Customizable Floating Navigation Preferences
    val navStyle: NavigationStyle = NavigationStyle.FLOATING_PILL,
    val navPosition: NavigationPosition = NavigationPosition.BOTTOM,
    val navCompactMode: Boolean = false,
    val navShowLabels: Boolean = true,
    val navOrder: List<String> = DEFAULT_NAV_ORDER,
    val navHiddenItems: Set<String> = emptySet()
)

class PlayerPreferences(private val context: Context) {
    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_COLOR_THEME = stringPreferencesKey("color_theme")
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

        private val KEY_NAV_STYLE = stringPreferencesKey("nav_style")
        private val KEY_NAV_POSITION = stringPreferencesKey("nav_position")
        private val KEY_NAV_COMPACT = booleanPreferencesKey("nav_compact_mode")
        private val KEY_NAV_SHOW_LABELS = booleanPreferencesKey("nav_show_labels")
        private val KEY_NAV_ORDER = stringPreferencesKey("nav_order")
        private val KEY_NAV_HIDDEN = stringPreferencesKey("nav_hidden")
    }

    val settings: Flow<PlayerSettings> = context.dataStore.data.map { prefs ->
        val rawOrder = prefs[KEY_NAV_ORDER]
        val parsedOrder = if (rawOrder.isNullOrBlank()) {
            DEFAULT_NAV_ORDER
        } else {
            val items = rawOrder.split(",").filter { it in DEFAULT_NAV_ORDER }.distinct()
            val missing = DEFAULT_NAV_ORDER.filter { it !in items }
            items + missing
        }

        val rawHidden = prefs[KEY_NAV_HIDDEN]
        val parsedHidden = if (rawHidden.isNullOrBlank()) {
            emptySet()
        } else {
            rawHidden.split(",").filter { it.isNotBlank() && it != "HOME" }.toSet()
        }

        val styleName = prefs[KEY_NAV_STYLE]
        val navStyle = NavigationStyle.entries.firstOrNull { it.name == styleName } ?: NavigationStyle.FLOATING_PILL

        val posName = prefs[KEY_NAV_POSITION]
        val navPos = NavigationPosition.entries.firstOrNull { it.name == posName } ?: NavigationPosition.BOTTOM

        val themeName = prefs[KEY_THEME_MODE]
        val themeMode = AppThemeMode.entries.firstOrNull { it.name == themeName } ?: AppThemeMode.SYSTEM

        val colorTheme = PrismColorTheme.fromId(prefs[KEY_COLOR_THEME])
        val visualStyle = PrismVisualStyle.fromId(prefs[KEY_VISUAL_STYLE])

        val bufferName = prefs[KEY_STREAM_BUFFER_MODE]
        val streamBufferMode = StreamBufferMode.entries.firstOrNull { it.name == bufferName } ?: StreamBufferMode.BALANCED

        val qualityLimitName = prefs[KEY_STREAMING_QUALITY_LIMIT]
        val streamingQualityLimit = StreamingQualityLimit.entries.firstOrNull { it.name == qualityLimitName }
            ?: StreamingQualityLimit.CAP_480P

        PlayerSettings(
            themeMode = themeMode,
            colorTheme = colorTheme,
            visualStyle = visualStyle,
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
            navStyle = navStyle,
            navPosition = navPos,
            navCompactMode = prefs[KEY_NAV_COMPACT] ?: false,
            navShowLabels = prefs[KEY_NAV_SHOW_LABELS] ?: true,
            navOrder = parsedOrder,
            navHiddenItems = parsedHidden
        )
    }

    val selectedColorTheme: Flow<PrismColorTheme> = context.dataStore.data.map { prefs ->
        PrismColorTheme.fromId(prefs[KEY_COLOR_THEME])
    }

    val selectedVisualStyle: Flow<PrismVisualStyle> = context.dataStore.data.map { prefs ->
        PrismVisualStyle.fromId(prefs[KEY_VISUAL_STYLE])
    }

    suspend fun updateThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun updateColorTheme(theme: PrismColorTheme) {
        context.dataStore.edit { it[KEY_COLOR_THEME] = theme.id }
    }

    suspend fun updateVisualStyle(style: PrismVisualStyle) {
        context.dataStore.edit { it[KEY_VISUAL_STYLE] = style.id }
    }

    suspend fun updateStreamBufferMode(mode: StreamBufferMode) {
        context.dataStore.edit { it[KEY_STREAM_BUFFER_MODE] = mode.name }
    }

    suspend fun updateStreamingQualityLimit(limit: StreamingQualityLimit) {
        context.dataStore.edit { it[KEY_STREAMING_QUALITY_LIMIT] = limit.name }
    }

    suspend fun updateDefaultSpeed(speed: Float) {
        context.dataStore.edit { it[KEY_DEFAULT_SPEED] = speed }
    }

    suspend fun updateTemporarySpeed(speed: Float) {
        context.dataStore.edit { it[KEY_TEMP_SPEED] = speed }
    }

    suspend fun updateSeekDuration(durationSec: Int) {
        context.dataStore.edit { it[KEY_SEEK_DURATION] = durationSec }
    }

    suspend fun updateGestureBrightness(enabled: Boolean) {
        context.dataStore.edit { it[KEY_GESTURE_BRIGHTNESS] = enabled }
    }

    suspend fun updateGestureVolume(enabled: Boolean) {
        context.dataStore.edit { it[KEY_GESTURE_VOLUME] = enabled }
    }

    suspend fun updateGestureSeek(enabled: Boolean) {
        context.dataStore.edit { it[KEY_GESTURE_SEEK] = enabled }
    }

    suspend fun updateKeepAwake(enabled: Boolean) {
        context.dataStore.edit { it[KEY_KEEP_AWAKE] = enabled }
    }

    suspend fun updateResumePlayback(enabled: Boolean) {
        context.dataStore.edit { it[KEY_RESUME_PLAYBACK] = enabled }
    }

    suspend fun updateControlsTimeout(sec: Int) {
        context.dataStore.edit { it[KEY_CONTROLS_TIMEOUT] = sec }
    }

    suspend fun updateAspectRatio(ratio: String) {
        context.dataStore.edit { it[KEY_ASPECT_RATIO] = ratio }
    }

    suspend fun updateVideoUnderNotch(enabled: Boolean) {
        context.dataStore.edit { it[KEY_VIDEO_UNDER_NOTCH] = enabled }
    }

    suspend fun updateSubtitleFontSize(size: Int) {
        context.dataStore.edit { it[KEY_SUB_FONT_SIZE] = size }
    }

    suspend fun updateSubtitleTextColor(color: String) {
        context.dataStore.edit { it[KEY_SUB_COLOR] = color }
    }

    suspend fun updateSubtitleBackgroundColor(bgColor: String) {
        context.dataStore.edit { it[KEY_SUB_BG] = bgColor }
    }

    suspend fun updateSubtitlePosition(position: String) {
        context.dataStore.edit { it[KEY_SUB_POS] = position }
    }

    suspend fun updateSubtitleEdgeType(edgeType: String) {
        context.dataStore.edit { it[KEY_SUB_EDGE] = edgeType }
    }

    suspend fun updateSubtitleFont(fontId: String) {
        context.dataStore.edit { it[KEY_SUB_FONT] = fontId }
    }

    suspend fun updateNavStyle(style: NavigationStyle) {
        context.dataStore.edit { it[KEY_NAV_STYLE] = style.name }
    }

    suspend fun updateNavPosition(position: NavigationPosition) {
        context.dataStore.edit { it[KEY_NAV_POSITION] = position.name }
    }

    suspend fun updateNavCompactMode(compact: Boolean) {
        context.dataStore.edit { it[KEY_NAV_COMPACT] = compact }
    }

    suspend fun updateNavShowLabels(showLabels: Boolean) {
        context.dataStore.edit { it[KEY_NAV_SHOW_LABELS] = showLabels }
    }

    suspend fun updateNavOrder(order: List<String>) {
        context.dataStore.edit { it[KEY_NAV_ORDER] = order.joinToString(",") }
    }

    suspend fun updateNavHiddenItems(hidden: Set<String>) {
        val safeHidden = hidden.filter { it != "HOME" && it != "SETTINGS" }
        context.dataStore.edit { it[KEY_NAV_HIDDEN] = safeHidden.joinToString(",") }
    }

    suspend fun applySettings(imported: PlayerSettings) {
        val safeOrder = imported.navOrder.filter { it in DEFAULT_NAV_ORDER }.distinct().let { items ->
            if (items.isEmpty()) DEFAULT_NAV_ORDER else items + DEFAULT_NAV_ORDER.filter { it !in items }
        }
        val safeHidden = imported.navHiddenItems.filter { it != "HOME" && it != "SETTINGS" }

        context.dataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = imported.themeMode.name
            prefs[KEY_COLOR_THEME] = imported.colorTheme.id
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
            prefs[KEY_SUB_FONT] = imported.subtitleFont
            prefs[KEY_NAV_STYLE] = imported.navStyle.name
            prefs[KEY_NAV_POSITION] = imported.navPosition.name
            prefs[KEY_NAV_COMPACT] = imported.navCompactMode
            prefs[KEY_NAV_SHOW_LABELS] = imported.navShowLabels
            prefs[KEY_NAV_ORDER] = safeOrder.joinToString(",")
            prefs[KEY_NAV_HIDDEN] = safeHidden.joinToString(",")
        }
    }
}
