package com.prismplay.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.text.style.TextAlign
import com.prismplay.ui.components.PrismTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.BuildConfig
import com.prismplay.R
import com.prismplay.cast.CastDisconnectBehavior
import com.prismplay.cast.CastPlaybackUiState
import com.prismplay.cast.CastProtocolPreference
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.StreamBufferMode
import com.prismplay.data.preferences.StreamingQualityLimit
import com.prismplay.data.preferences.SwipeScreenStyle
import com.prismplay.diagnostics.DiagnosticsShareHelper
import com.prismplay.player.AspectRatioMode
import com.prismplay.player.CustomizationCategory
import com.prismplay.player.EqualizerPreset
import com.prismplay.player.GestureSlot
import com.prismplay.player.PlayerGuideSheet
import com.prismplay.player.PlayerUiState
import com.prismplay.ui.components.ALL_PRISM_NAV_ITEMS
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismChip
import com.prismplay.ui.components.PrismDialog
import com.prismplay.ui.components.LocalHighlightedSettingId
import com.prismplay.ui.components.PrismDivider
import com.prismplay.ui.components.PrismIconButton
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.components.settingJumpHighlight
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.theme.SubtitleFontOption
import com.prismplay.updater.AppUpdateUiState
import com.prismplay.updater.WhatsNewCallbacks
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Suppress("UNUSED_PARAMETER")
@Composable
fun SettingsScreen(
    settings: PlayerSettings,
    selectedColorTheme: PrismColorTheme,
    selectedVisualStyle: PrismVisualStyle,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    onOpenColorThemes: () -> Unit,
    onOpenNavBarStyles: () -> Unit = {},
    onOpenPlayerCustomization: () -> Unit = {},
    onUpdateNavStyle: (NavigationStyle) -> Unit,
    onUpdateSwipeScreenStyle: (SwipeScreenStyle) -> Unit = {},
    onUpdateNavCompactMode: (Boolean) -> Unit,
    onUpdateNavShowLabels: (Boolean) -> Unit,
    onMoveNavItem: (String, Int) -> Unit,
    onToggleNavItemVisibility: (String) -> Unit,
    onUpdateStreamBufferMode: (StreamBufferMode) -> Unit,
    onUpdateSpeed: (Float) -> Unit,
    onUpdateTempSpeed: (Float) -> Unit,
    onUpdateSeekDuration: (Int) -> Unit,
    onUpdateBrightnessGesture: (Boolean) -> Unit,
    onUpdateVolumeGesture: (Boolean) -> Unit,
    onUpdateSeekGesture: (Boolean) -> Unit,
    onUpdateKeepAwake: (Boolean) -> Unit,
    onUpdateResumePlayback: (Boolean) -> Unit,
    onUpdateControlsTimeout: (Int) -> Unit,
    onOpenMainSubtitleSettings: () -> Unit = {},
    onOpenPipSubtitleSettings: () -> Unit = {},
    onUpdateAspectRatio: (String) -> Unit,
    onUpdateVideoUnderNotch: (Boolean) -> Unit,
    onUpdateStreamingQualityLimit: (StreamingQualityLimit) -> Unit,
    logCount: Int,
    crashReportCount: Int,
    onOpenDiagnostics: () -> Unit,
    onOpenCrashReports: () -> Unit,
    onClearDiagnosticLogs: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onNavigateToFaq: () -> Unit = {},
    updateState: AppUpdateUiState = AppUpdateUiState(),
    onCheckForUpdates: () -> Unit = {},
    onStartUpdateDownload: () -> Unit = {},
    onOpenUpdateDialog: () -> Unit = {},
    onOpenGitHubReleasePage: () -> Unit = {},
    onToggleUpdateNotifications: (Boolean) -> Unit = {},
    onNotifyLatestVersion: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onRestartFreshUpdateDownload: () -> Unit = onStartUpdateDownload,
    onEnsureWhatsNewLoaded: () -> Unit = {},
    onRefreshWhatsNew: () -> Unit = {},
    onLoadMoreWhatsNew: () -> Unit = {},
    onOpenWhatsNewReleaseUrl: (String) -> Unit = {},
    remoteM3uPlaylistCount: Int = 0,
    libraryBackupItemCount: Int = remoteM3uPlaylistCount,
    onExportSettings: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    onImportSettings: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    onExportM3uLinks: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    onImportM3uLinks: (Uri, (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    playerState: PlayerUiState = PlayerUiState(),
    hasCompletedWalkthrough: Boolean = false,
    onPlayWalkthrough: (String?) -> Unit = {},
    castState: CastPlaybackUiState = CastPlaybackUiState(),
    onUpdateCastDiscoveryEnabled: (Boolean) -> Unit = {},
    onUpdateCastAutoDiscoverOnOpen: (Boolean) -> Unit = {},
    onUpdateCastStopDiscoveryOnClose: (Boolean) -> Unit = {},
    onUpdateCastPreferredProtocol: (CastProtocolPreference) -> Unit = {},
    onUpdateCastDisconnectBehavior: (CastDisconnectBehavior) -> Unit = {},
    onOpenCastDiagnostics: () -> Unit = {},
    onOpenCastQuickActions: () -> Unit = {},
    onOpenCastDevicePicker: () -> Unit = {},
    onOpenPlayerCustomizationCategory: (CustomizationCategory, String?) -> Unit = { _, _ -> },
    onNavigateToOnlineStream: () -> Unit = {},
    onNavigateToIptv: () -> Unit = {},
    onOpenBackgroundQueueHub: () -> Unit = {},
    onOpenGestureSpeedHub: () -> Unit = {},
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val colors = PrismTheme.colors
    var activePageName by rememberSaveable { mutableStateOf(SettingsPage.HUB.name) }
    val activePage = remember(activePageName) {
        SettingsPage.entries.firstOrNull { it.name == activePageName } ?: SettingsPage.HUB
    }
    var activeSubPageHighlightTag by rememberSaveable { mutableStateOf<String?>(null) }
    var showNavOrderEditor by rememberSaveable { mutableStateOf(false) }
    var showClearLogsConfirm by remember { mutableStateOf(false) }
    var showGuideSheet by remember { mutableStateOf(false) }
    var backupBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val openSettingsSubPage: (SettingsPage, String?, Boolean) -> Unit = { page, highlightTag, expandNavOrder ->
        activePageName = page.name
        activeSubPageHighlightTag = highlightTag
        if (expandNavOrder) {
            showNavOrderEditor = true
        }
    }

    LaunchedEffect(activeSubPageHighlightTag) {
        if (activeSubPageHighlightTag != null) {
            delay(4000L)
            activeSubPageHighlightTag = null
        }
    }

    val searchableItems = remember {
        listOf(
            // Playback & Timeline
            SearchableSettingItem(
                title = "Timeline Scrub Thumbnails",
                subtitle = "Display visual keyframe preview thumbnails when dragging the seekbar",
                categoryLabel = "Playback",
                keywords = listOf("scrub", "thumbnail", "thumbnails", "preview", "seek", "timeline", "playback", "keyframe"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, "custom_enable_scrub_thumbnails_switch") }
            ),
            SearchableSettingItem(
                title = "Default Playback Speed",
                subtitle = "Choose default video playback speed multiplier (0.5x – 2.0x)",
                categoryLabel = "Playback",
                keywords = listOf("speed", "rate", "playback", "fast", "slow"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, "custom_speed") }
            ),
            SearchableSettingItem(
                title = "Long-Press Hold Speed",
                subtitle = "Speed multiplier used when holding on the video screen",
                categoryLabel = "Playback",
                keywords = listOf("hold", "long press", "temp", "speed", "2x", "3x"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, "custom_temp_speed") }
            ),
            SearchableSettingItem(
                title = "Seek Interval",
                subtitle = "Number of seconds skipped on double-tap seek (5s – 30s)",
                categoryLabel = "Playback",
                keywords = listOf("seek", "skip", "interval", "seconds", "forward", "rewind"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, "custom_playback_seek") }
            ),
            SearchableSettingItem(
                title = "Remember Last Position",
                subtitle = "Resume videos and streams from where you left off",
                categoryLabel = "Playback",
                keywords = listOf("resume", "position", "remember", "history", "playback"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, "custom_resume_playback_switch") }
            ),
            SearchableSettingItem(
                title = "Auto-Resume on Reopen",
                subtitle = "Start playing immediately when opening media",
                categoryLabel = "Playback",
                keywords = listOf("auto", "resume", "reopen", "play", "playback"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, "custom_auto_resume_switch") }
            ),
            SearchableSettingItem(
                title = "Auto-Play Next Video",
                subtitle = "Show a 10s Up Next countdown and play next queued item",
                categoryLabel = "Playback",
                keywords = listOf("auto", "play", "next", "queue", "countdown", "playback"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, "custom_auto_play_next_switch") }
            ),
            SearchableSettingItem(
                title = "Keep Screen Awake",
                subtitle = "Prevent display timeout during active playback",
                categoryLabel = "Playback",
                keywords = listOf("screen", "awake", "timeout", "display", "sleep", "playback"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, "custom_keep_awake_switch") }
            ),
            SearchableSettingItem(
                title = "Video Decoder Preference",
                subtitle = "Choose hardware or software video decoding engine",
                categoryLabel = "Decoder",
                keywords = listOf("decoder", "hardware", "software", "codec", "ffmpeg", "stream"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, "custom_decoder") }
            ),
            SearchableSettingItem(
                title = "Stream Buffer Profile",
                subtitle = "Configure anti-buffer and buffering memory parameters",
                categoryLabel = "Decoder",
                keywords = listOf("buffer", "stream", "network", "anti-buffer", "connection"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, "custom_buffer") }
            ),
            SearchableSettingItem(
                title = "Adaptive Quality Cap",
                subtitle = "Cap maximum streaming resolution for stability",
                categoryLabel = "Decoder",
                keywords = listOf("quality", "cap", "resolution", "stream", "data", "limit", "1080p", "720p"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, "custom_quality_cap") }
            ),
            // HUD & Layout
            SearchableSettingItem(
                title = "HUD Density Preset",
                subtitle = "Switch between Minimal, Balanced, and Pro player control density",
                categoryLabel = "HUD",
                keywords = listOf("hud", "preset", "density", "controls", "overlay", "layout"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.HUD, "hud_preset_row") }
            ),
            SearchableSettingItem(
                title = "Bottom Dock Order & Visibility",
                subtitle = "Reorder or hide controls shown on the player bottom dock",
                categoryLabel = "HUD",
                keywords = listOf("dock", "bottom", "order", "hide", "show", "buttons", "hud"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.HUD, "hud_dock_section") }
            ),
            SearchableSettingItem(
                title = "Controls Auto-Hide Timeout",
                subtitle = "Choose how long player controls stay visible before fading out",
                categoryLabel = "HUD",
                keywords = listOf("timeout", "hide", "controls", "overlay", "auto-hide", "hud"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.HUD, "custom_hud_timeout") }
            ),
            SearchableSettingItem(
                title = "IPTV Channel Info Duration",
                subtitle = "Adjust how long live IPTV channel banner stays visible",
                categoryLabel = "HUD",
                keywords = listOf("iptv", "channel", "banner", "info", "duration", "hud"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.HUD, "custom_hud_iptv_info_duration") }
            ),
            SearchableSettingItem(
                title = "Quick-Access Tools Menu",
                subtitle = "Choose which tools appear inside the player options sheet",
                categoryLabel = "HUD",
                keywords = listOf("quick", "menu", "tools", "options", "hud"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.HUD, "custom_quick_menu_section") }
            ),
            SearchableSettingItem(
                title = "Playback Statistics Overlay",
                subtitle = "Select live technical metrics displayed in the stats HUD",
                categoryLabel = "HUD",
                keywords = listOf("stats", "statistics", "metrics", "bitrate", "fps", "codec", "hud"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.HUD, "custom_stats_section") }
            ),
            // Gestures & Screen Lock
            SearchableSettingItem(
                title = "Double-Tap Gestures",
                subtitle = "Enable double-tap left, center, or right video zones",
                categoryLabel = "Gestures",
                keywords = listOf("double", "tap", "gesture", "seek", "pause"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES, "custom_gesture_double_tap") }
            ),
            SearchableSettingItem(
                title = "Brightness Gesture",
                subtitle = "Swipe vertically on left side to adjust brightness",
                categoryLabel = "Gestures",
                keywords = listOf("brightness", "gesture", "swipe", "vertical", "left"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES, "custom_gesture_brightness") }
            ),
            SearchableSettingItem(
                title = "Volume Gesture",
                subtitle = "Swipe vertically on right side to adjust volume",
                categoryLabel = "Gestures",
                keywords = listOf("volume", "gesture", "swipe", "audio", "right"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES, "custom_gesture_volume") }
            ),
            SearchableSettingItem(
                title = "Seek Gesture",
                subtitle = "Swipe horizontally across video to seek through timeline",
                categoryLabel = "Gestures",
                keywords = listOf("seek", "gesture", "swipe", "horizontal", "timeline", "scrub"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES, "custom_gesture_seek") }
            ),
            SearchableSettingItem(
                title = "Pinch-to-Zoom & Pan",
                subtitle = "Two-finger zoom and pan on video canvas",
                categoryLabel = "Gestures",
                keywords = listOf("pinch", "zoom", "pan", "scale", "gesture"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES, "custom_gesture_pinch_zoom") }
            ),
            SearchableSettingItem(
                title = "Long-Press Gesture",
                subtitle = "Hold screen for fast playback speed or custom action",
                categoryLabel = "Gestures",
                keywords = listOf("long", "press", "hold", "gesture", "speed"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES, "custom_gesture_long_press") }
            ),
            SearchableSettingItem(
                title = "IPTV Channel Swipe",
                subtitle = "Swipe vertically in center zone to zap live IPTV channels",
                categoryLabel = "Gestures",
                keywords = listOf("iptv", "channel", "swipe", "zap", "gesture"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES, "custom_gesture_iptv_channel_swipe") }
            ),
            SearchableSettingItem(
                title = "Swipe Gesture Sensitivity",
                subtitle = "Fine-tune vertical and horizontal swipe gesture responsiveness",
                categoryLabel = "Gestures",
                keywords = listOf("sensitivity", "swipe", "gesture", "speed"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES, "custom_gesture_sensitivity_slider") }
            ),
            SearchableSettingItem(
                title = "Remap Gesture Actions",
                subtitle = "Customize actions assigned to tap, double-tap, and hold slots",
                categoryLabel = "Gestures",
                keywords = listOf("remap", "map", "custom", "gesture", "action"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES, "custom_gesture_remap_section") }
            ),
            SearchableSettingItem(
                title = "Screen Lock Unlock Method",
                subtitle = "Choose how to unlock player controls when screen lock is active",
                categoryLabel = "Screen Lock",
                keywords = listOf("lock", "unlock", "screen", "kids", "touch"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.LOCK, "custom_lock_mode") }
            ),
            SearchableSettingItem(
                title = "Require Unlock Confirmation",
                subtitle = "Ask for a second tap before releasing screen lock",
                categoryLabel = "Screen Lock",
                keywords = listOf("lock", "confirm", "unlock", "safety"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.LOCK, "custom_lock_require_confirm") }
            ),
            SearchableSettingItem(
                title = "Allowed Controls While Locked",
                subtitle = "Pick controls that remain usable during screen lock",
                categoryLabel = "Screen Lock",
                keywords = listOf("lock", "allowed", "controls", "screen"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.LOCK, "custom_lock_allowed_section") }
            ),
            // Video & Display
            SearchableSettingItem(
                title = "Follow System Brightness",
                subtitle = "Use device brightness or lock a custom starting brightness",
                categoryLabel = "Video",
                keywords = listOf("system", "brightness", "default", "video", "display"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.VIDEO, "custom_video_system_brightness_switch") }
            ),
            SearchableSettingItem(
                title = "Default Aspect Ratio",
                subtitle = "Set initial video scaling mode (Best Fit, Fill, 16:9, 4:3)",
                categoryLabel = "Video",
                keywords = listOf("aspect", "ratio", "fit", "fill", "stretch", "video"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.VIDEO, "custom_aspect") }
            ),
            SearchableSettingItem(
                title = "Preferred Zoom Mode",
                subtitle = "Configure default zoom framing for videos",
                categoryLabel = "Video",
                keywords = listOf("zoom", "crop", "scale", "video"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.VIDEO, "custom_zoom") }
            ),
            SearchableSettingItem(
                title = "Default Orientation",
                subtitle = "Choose landscape, portrait, or auto-sensor video rotation",
                categoryLabel = "Video",
                keywords = listOf("orientation", "rotate", "landscape", "portrait", "sensor", "video"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.VIDEO, "custom_orientation") }
            ),
            SearchableSettingItem(
                title = "Video Under Display Cutout",
                subtitle = "Extend landscape video behind display notch or punch-hole",
                categoryLabel = "Video",
                keywords = listOf("notch", "cutout", "punch", "fullscreen", "video"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.VIDEO, "custom_video_under_notch_switch") }
            ),
            SearchableSettingItem(
                title = "Video Enhancement Preset",
                subtitle = "Apply Cinema, Vivid, Night, or Custom shader enhancement presets",
                categoryLabel = "Video",
                keywords = listOf("enhance", "enhancement", "shader", "cinema", "vivid", "night", "color"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.VIDEO, "custom_enhance_preset") }
            ),
            SearchableSettingItem(
                title = "Remember Video Adjustments",
                subtitle = "Persist brightness, contrast, saturation & shader presets across videos",
                categoryLabel = "Video",
                keywords = listOf("remember", "adjustments", "contrast", "saturation", "gamma", "video"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.VIDEO, "custom_remember_video_adjustments") }
            ),
            // Audio & Equalizer
            SearchableSettingItem(
                title = "10-Band Audio Equalizer",
                subtitle = "Enable or disable real-time multi-band audio EQ",
                categoryLabel = "Audio",
                keywords = listOf("equalizer", "eq", "audio", "sound", "bands"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.AUDIO, "custom_audio_eq_switch") }
            ),
            SearchableSettingItem(
                title = "Default Equalizer Preset",
                subtitle = "Pick Flat, Bass, Vocal, Rock, Pop, or Jazz sound profile",
                categoryLabel = "Audio",
                keywords = listOf("eq", "preset", "equalizer", "sound", "audio"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.AUDIO, "custom_eq_preset") }
            ),
            SearchableSettingItem(
                title = "Bass Booster Strength",
                subtitle = "Boost low-end bass response from 0% to 100%",
                categoryLabel = "Audio",
                keywords = listOf("bass", "boost", "booster", "low", "audio", "sound"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.AUDIO, "custom_audio_bass_slider") }
            ),
            SearchableSettingItem(
                title = "Default Audio Track Selection",
                subtitle = "Prefer original, preferred language, or multi-channel audio tracks",
                categoryLabel = "Audio",
                keywords = listOf("audio", "track", "language", "stereo", "surround"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.AUDIO, "custom_audio_track_mode") }
            ),
            SearchableSettingItem(
                title = "Preferred Audio Language",
                subtitle = "Set default spoken language priority for multi-audio videos",
                categoryLabel = "Audio",
                keywords = listOf("audio", "language", "english", "dub", "japanese", "hindi"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.AUDIO, "custom_audio_lang") }
            ),
            // Appearance & Navigation
            SearchableSettingItem(
                title = "Color Themes & Palettes",
                subtitle = "Customize app color theme including PrismPlay Brand & visual style",
                categoryLabel = "Appearance",
                keywords = listOf("theme", "color", "palette", "appearance", "style", "glass", "dark", "light", "brand", "logo", "prismplay", "cyan", "violet"),
                onClick = onOpenColorThemes
            ),
            SearchableSettingItem(
                title = "Navigation Bar Style",
                subtitle = "Customize floating navigation bar design and position",
                categoryLabel = "Appearance",
                keywords = listOf("nav", "navigation", "bar", "style", "pill", "dock", "appearance"),
                onClick = onOpenNavBarStyles
            ),
            SearchableSettingItem(
                title = "Swappable Screen Transitions",
                subtitle = "Choose from 14 swipe screen views & effects: Cube, Stack, Dial Wheel, Page Turn, Dissolve, Deck, or Lock",
                categoryLabel = "Navigation",
                keywords = listOf("swipe", "swappable", "screen", "pager", "transition", "cube", "3d", "stack", "card", "parallax", "carousel", "lift", "accordion", "fold", "flip", "wheel", "dial", "curl", "page", "dissolve", "deck", "gallery", "lock", "tab", "discover", "vault"),
                onClick = { openSettingsSubPage(SettingsPage.APPEARANCE_NAV, "settings_swipe_screen_style_section", false) }
            ),
            SearchableSettingItem(
                title = "Compact Navigation Bar",
                subtitle = "Use slimmer navigation bar height without extra padding",
                categoryLabel = "Navigation",
                keywords = listOf("compact", "nav", "navigation", "bar", "slim", "height"),
                onClick = { openSettingsSubPage(SettingsPage.APPEARANCE_NAV, "settings_nav_compact_switch", false) }
            ),
            SearchableSettingItem(
                title = "Show Navigation Labels",
                subtitle = "Display destination names under navigation icons",
                categoryLabel = "Navigation",
                keywords = listOf("labels", "nav", "navigation", "icons", "text"),
                onClick = { openSettingsSubPage(SettingsPage.APPEARANCE_NAV, "settings_nav_labels_switch", false) }
            ),
            SearchableSettingItem(
                title = "Reorder & Hide Tabs",
                subtitle = "Customize bottom navigation tab order and visibility",
                categoryLabel = "Navigation",
                keywords = listOf("reorder", "tabs", "hide", "navigation", "order"),
                onClick = { openSettingsSubPage(SettingsPage.APPEARANCE_NAV, "settings_nav_reorder_toggle", true) }
            ),
            // Subtitles
            SearchableSettingItem(
                title = "Main Video Subtitles Studio",
                subtitle = "Configure full font library, size, weight, color, outline, and backdrop",
                categoryLabel = "Subtitles",
                keywords = listOf("subtitle", "subtitles", "caption", "captions", "font", "size", "color", "studio"),
                onClick = onOpenMainSubtitleSettings
            ),
            SearchableSettingItem(
                title = "PiP Subtitles Studio",
                subtitle = "Customize independent Picture-in-Picture subtitle appearance",
                categoryLabel = "Subtitles",
                keywords = listOf("pip", "picture", "subtitle", "subtitles", "caption"),
                onClick = onOpenPipSubtitleSettings
            ),
            SearchableSettingItem(
                title = "Enable Subtitles by Default",
                subtitle = "Automatically select matching captions when a video starts",
                categoryLabel = "Subtitles",
                keywords = listOf("subtitle", "subtitles", "default", "auto", "captions"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.SUBTITLES, "custom_subtitles_default_enabled") }
            ),
            SearchableSettingItem(
                title = "Preferred Subtitle Language",
                subtitle = "Set default caption language when multiple tracks exist",
                categoryLabel = "Subtitles",
                keywords = listOf("subtitle", "language", "caption", "english"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.SUBTITLES, "custom_sub_lang") }
            ),
            SearchableSettingItem(
                title = "Default Subtitle Sync Delay",
                subtitle = "Pre-offset subtitle timing in milliseconds (-5s to +5s)",
                categoryLabel = "Subtitles",
                keywords = listOf("subtitle", "delay", "sync", "offset", "timing"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.SUBTITLES, "custom_sub_delay_slider") }
            ),
            SearchableSettingItem(
                title = "Subtitle Position & Opacity",
                subtitle = "Adjust quick subtitle screen placement and backdrop opacity",
                categoryLabel = "Subtitles",
                keywords = listOf("subtitle", "position", "top", "bottom", "opacity", "background"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.SUBTITLES, "custom_sub_pos") }
            ),
            // TV Casting
            SearchableSettingItem(
                title = "TV Casting Overview & Scan",
                subtitle = "View Wi-Fi relay status, quick controls, and pick Chromecast or DLNA TVs",
                categoryLabel = "Casting",
                keywords = listOf("cast", "chromecast", "dlna", "tv", "scan", "receiver"),
                onClick = { openSettingsSubPage(SettingsPage.CASTING, "settings_cast_overview_card", false) }
            ),
            SearchableSettingItem(
                title = "Enable TV Discovery",
                subtitle = "Scan local Wi-Fi for Chromecast and DLNA / UPnP TVs",
                categoryLabel = "Casting",
                keywords = listOf("cast", "discovery", "chromecast", "dlna", "upnp", "wifi", "tv"),
                onClick = { openSettingsSubPage(SettingsPage.CASTING, "settings_cast_discovery_switch", false) }
            ),
            SearchableSettingItem(
                title = "Auto-Discover TVs on Open",
                subtitle = "Start scanning automatically when the Cast dialog opens",
                categoryLabel = "Casting",
                keywords = listOf("cast", "auto", "discover", "scan", "tv"),
                onClick = { openSettingsSubPage(SettingsPage.CASTING, "settings_cast_auto_discover_switch", false) }
            ),
            SearchableSettingItem(
                title = "Stop Discovery on Close",
                subtitle = "Shut down SSDP and Cast discovery sockets when picker closes",
                categoryLabel = "Casting",
                keywords = listOf("cast", "stop", "discovery", "ssdp", "socket", "battery"),
                onClick = { openSettingsSubPage(SettingsPage.CASTING, "settings_cast_stop_on_close_switch", false) }
            ),
            SearchableSettingItem(
                title = "Preferred Casting Protocol",
                subtitle = "Choose Auto, Chromecast, or DLNA / UPnP casting priority",
                categoryLabel = "Casting",
                keywords = listOf("cast", "protocol", "chromecast", "dlna", "upnp"),
                onClick = { openSettingsSubPage(SettingsPage.CASTING, "settings_cast_protocol_row", false) }
            ),
            SearchableSettingItem(
                title = "Cast Disconnect Behavior",
                subtitle = "Control what happens to playback when disconnecting from TV",
                categoryLabel = "Casting",
                keywords = listOf("cast", "disconnect", "handoff", "tv"),
                onClick = { openSettingsSubPage(SettingsPage.CASTING, "settings_cast_disconnect_row", false) }
            ),
            SearchableSettingItem(
                title = "Cast Diagnostics",
                subtitle = "Inspect SSDP discovery, Chromecast session & local HTTP server logs",
                categoryLabel = "Casting",
                keywords = listOf("cast", "diagnostics", "ssdp", "http", "server", "logs"),
                onClick = { openSettingsSubPage(SettingsPage.CASTING, "settings_cast_diagnostics_row", false) }
            ),
            // Backup & Diagnostics
            SearchableSettingItem(
                title = "Export Settings (JSON)",
                subtitle = "Save theme, HUD presets, playback, gestures & subtitles to JSON",
                categoryLabel = "Backup",
                keywords = listOf("export", "backup", "json", "save", "settings"),
                onClick = { openSettingsSubPage(SettingsPage.BACKUP_DIAGNOSTICS, "settings_export_settings_row", false) }
            ),
            SearchableSettingItem(
                title = "Import Settings (JSON)",
                subtitle = "Restore app preferences from a PrismPlay JSON backup",
                categoryLabel = "Backup",
                keywords = listOf("import", "restore", "json", "load", "settings", "backup"),
                onClick = { openSettingsSubPage(SettingsPage.BACKUP_DIAGNOSTICS, "settings_import_settings_row", false) }
            ),
            SearchableSettingItem(
                title = "Export M3U Playlist Links",
                subtitle = "Save remote IPTV M3U URLs, EPG links & custom headers",
                categoryLabel = "Backup",
                keywords = listOf("export", "m3u", "iptv", "playlist", "links", "backup"),
                onClick = { openSettingsSubPage(SettingsPage.BACKUP_DIAGNOSTICS, "settings_export_m3u_links_row", false) }
            ),
            SearchableSettingItem(
                title = "Import M3U Playlist Links",
                subtitle = "Load remote M3U URLs from JSON backup or plain-text list",
                categoryLabel = "Backup",
                keywords = listOf("import", "m3u", "iptv", "playlist", "links", "restore"),
                onClick = { openSettingsSubPage(SettingsPage.BACKUP_DIAGNOSTICS, "settings_import_m3u_links_row", false) }
            ),
            SearchableSettingItem(
                title = "Export Player Customizations Profile",
                subtitle = "Export HUD, gestures, lock rules, video & EQ profile to JSON",
                categoryLabel = "Player Backup",
                keywords = listOf("export", "profile", "customization", "hud", "json"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.BACKUP, "custom_export_json") }
            ),
            SearchableSettingItem(
                title = "Import Player Customizations Profile",
                subtitle = "Import saved player customization JSON profile",
                categoryLabel = "Player Backup",
                keywords = listOf("import", "profile", "customization", "hud", "json"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.BACKUP, "custom_import_json") }
            ),
            SearchableSettingItem(
                title = "Reset All Player Customizations",
                subtitle = "Restore all player HUD, gesture, video, audio & playback defaults",
                categoryLabel = "Player Backup",
                keywords = listOf("reset", "default", "restore", "factory", "player"),
                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.BACKUP, "custom_reset_all_button") }
            ),
            SearchableSettingItem(
                title = "Playback Logs",
                subtitle = "View technical logs and app diagnostics stored on device",
                categoryLabel = "Diagnostics",
                keywords = listOf("diagnostic", "diagnostics", "log", "logs", "playback", "troubleshoot"),
                onClick = { openSettingsSubPage(SettingsPage.BACKUP_DIAGNOSTICS, "view_logs_button", false) }
            ),
            SearchableSettingItem(
                title = "Crash Reports",
                subtitle = "Inspect captured crash stack traces and error reports",
                categoryLabel = "Diagnostics",
                keywords = listOf("crash", "error", "bug", "report", "reports", "diagnostics"),
                onClick = { openSettingsSubPage(SettingsPage.BACKUP_DIAGNOSTICS, "view_crash_reports_button", false) }
            ),
            SearchableSettingItem(
                title = "Export TXT Diagnostic Report",
                subtitle = "Save diagnostic report via Android file picker",
                categoryLabel = "Diagnostics",
                keywords = listOf("export", "txt", "report", "logs", "diagnostics"),
                onClick = { openSettingsSubPage(SettingsPage.BACKUP_DIAGNOSTICS, "export_logs_button", false) }
            ),
            SearchableSettingItem(
                title = "Share Diagnostic Report",
                subtitle = "Send sanitized playback & crash logs",
                categoryLabel = "Diagnostics",
                keywords = listOf("share", "report", "logs", "diagnostics"),
                onClick = { openSettingsSubPage(SettingsPage.BACKUP_DIAGNOSTICS, "share_diagnostic_report_button", false) }
            ),
            SearchableSettingItem(
                title = "Clear Local Logs",
                subtitle = "Delete all diagnostic events and crash reports",
                categoryLabel = "Diagnostics",
                keywords = listOf("clear", "delete", "logs", "crash", "diagnostics"),
                onClick = { openSettingsSubPage(SettingsPage.BACKUP_DIAGNOSTICS, "clear_logs_settings_button", false) }
            ),
            // Updates, Hubs & Info
            SearchableSettingItem(
                title = "Software Updates",
                subtitle = "Check GitHub releases, download updates & toggle update alerts",
                categoryLabel = "Updates",
                keywords = listOf("update", "updates", "version", "github", "release", "check", "download"),
                onClick = { openSettingsSubPage(SettingsPage.UPDATES, "settings_updates_card", false) }
            ),
            SearchableSettingItem(
                title = "Recent Updates & Changelog",
                subtitle = "Review What's New and recent PrismPlay version highlights",
                categoryLabel = "Updates",
                keywords = listOf("changelog", "whats new", "release notes", "updates", "history"),
                onClick = { openSettingsSubPage(SettingsPage.UPDATES, "settings_whats_new_card", false) }
            ),
            SearchableSettingItem(
                title = "PiP & Background Audio Hub",
                subtitle = "Floating PiP controls, background audio mode & Up Next queue",
                categoryLabel = "Player Hubs",
                keywords = listOf("pip", "picture in picture", "background", "audio", "queue", "floating"),
                onClick = onOpenBackgroundQueueHub
            ),
            SearchableSettingItem(
                title = "Gestures & Speed Hub",
                subtitle = "1-tap playback speed presets, seek step & touch sensitivity",
                categoryLabel = "Player Hubs",
                keywords = listOf("hub", "speed", "gesture", "quick"),
                onClick = onOpenGestureSpeedHub
            ),
            SearchableSettingItem(
                title = "Frequently Asked Questions",
                subtitle = "Find answers and troubleshoot common issues.",
                categoryLabel = "Help & Support",
                keywords = listOf("faq", "help", "support", "questions", "troubleshoot", "answers"),
                onClick = onNavigateToFaq
            ),
            SearchableSettingItem(
                title = "PrismPlay Feature Guide",
                subtitle = "Interactive walkthrough, TV casting, IPTV guide, equalizer & live HUD audit",
                categoryLabel = "Help & Support",
                keywords = listOf("guide", "help", "walkthrough", "tutorial", "audit"),
                onClick = { showGuideSheet = true }
            ),
            SearchableSettingItem(
                title = "About PrismPlay",
                subtitle = "App version, build info, and release details",
                categoryLabel = "Help & Support",
                keywords = listOf("about", "version", "build", "info", "prismplay"),
                onClick = onNavigateToAbout
            )
        )
    }
    val searchIndex = remember(searchableItems) {
        searchableItems.map { item ->
            SearchIndexEntry(
                item = item,
                haystack = buildString {
                    append(item.title.lowercase(java.util.Locale.US))
                    append(' ')
                    append(item.subtitle.lowercase(java.util.Locale.US))
                    append(' ')
                    append(item.categoryLabel.lowercase(java.util.Locale.US))
                    item.keywords.forEach { kw ->
                        append(' ')
                        append(kw)
                    }
                }
            )
        }
    }
    val filteredSettings = remember(searchQuery, searchIndex) {
        val q = searchQuery.trim().lowercase(java.util.Locale.US)
        if (q.isBlank()) emptyList()
        else searchIndex.filter { it.haystack.contains(q) }.map { it.item }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activePage) {
        listState.scrollToItem(0)
    }

    val navigateBackAction: () -> Unit = {
        activeSubPageHighlightTag = null
        if (activePage != SettingsPage.HUB) {
            activePageName = SettingsPage.HUB.name
        } else {
            onBack()
        }
    }

    BackHandler(onBack = navigateBackAction)

    val exportLogsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            DiagnosticsShareHelper.writeDiagnosticToUri(context, uri, useJson = false)
        }
    }

    val exportSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            onExportSettings(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportSettings(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportM3uLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            onExportM3uLinks(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importM3uLinksLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportM3uLinks(uri) { ok, message ->
                backupBanner = ok to message
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    CompositionLocalProvider(LocalHighlightedSettingId provides activeSubPageHighlightTag) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            val isImeVisible = WindowInsets.ime.asPaddingValues().calculateBottomPadding() > 0.dp
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .statusBarsPadding()
                    .imePadding()
                    .testTag("settings_screen"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topNavClearance + 8.dp,
                bottom = if (isImeVisible) 16.dp else bottomNavClearance + 40.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "settings_top_bar") {
                PrismTopBar(
                    title = activePage.title,
                    subtitle = activePage.subtitle,
                    applyStatusBarPadding = false,
                    horizontalPadding = 0.dp,
                    titleStyle = if (activePage == SettingsPage.HUB) {
                        MaterialTheme.typography.headlineMedium
                    } else {
                        MaterialTheme.typography.titleLarge
                    },
                    titleMaxLines = if (activePage == SettingsPage.HUB) 1 else 2,
                    subtitleMaxLines = if (activePage == SettingsPage.HUB) 1 else 2,
                    leading = {
                        PrismIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (activePage == SettingsPage.HUB) "Back" else "Back to Settings",
                            onClick = navigateBackAction,
                            modifier = Modifier.testTag("settings_back_button")
                        )
                    }
                )
            }

            item(key = "settings_search_bar") {
                if (activePage == SettingsPage.HUB) {
                    PrismTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search settings",
                        leadingIcon = Icons.Default.Search,
                        trailing = if (searchQuery.isNotBlank()) {
                            {
                                PrismIconButton(
                                    icon = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    onClick = { searchQuery = "" }
                                )
                            }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_search_input")
                    )
                }
            }
            when (activePage) {
                SettingsPage.HUB -> {
                    if (searchQuery.isNotBlank()) {
                        item(key = "search_results_header") {
                            Text(
                                text = "Search Results (${filteredSettings.size})",
                                color = colors.textMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                letterSpacing = 0.8.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                        if (filteredSettings.isEmpty()) {
                            item(key = "search_empty") {
                                PrismCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "No settings found matching \"$searchQuery\"",
                                            color = colors.textPrimary,
                                            style = MaterialTheme.typography.titleMedium,
                                            textAlign = TextAlign.Center
                                        )
                                        Text(
                                            text = "Try searching for keywords like 'scrub', 'thumbnail', 'subtitle', 'gesture', 'buffer', or 'update'",
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.bodySmall,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = filteredSettings,
                                key = { idx, item -> "search_${item.categoryLabel}_${item.title}_$idx" },
                                contentType = { _, _ -> "settings_search_row" }
                            ) { idx, item ->
                                val itemShape = when {
                                    filteredSettings.size == 1 -> RoundedCornerShape(16.dp)
                                    idx == 0 -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                                    idx == filteredSettings.lastIndex -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
                                    else -> RoundedCornerShape(4.dp)
                                }
                                PrismCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = itemShape
                                ) {
                                    SettingsActionRow(
                                        title = item.title,
                                        subtitle = "${item.categoryLabel} • ${item.subtitle}",
                                        icon = Icons.Default.Search,
                                        accent = colors.accent,
                                        accentSoft = colors.accentSoft,
                                        onClick = {
                                            focusManager.clearFocus()
                                            searchQuery = ""
                                            item.onClick()
                                        },
                                        testTag = "search_result_$idx"
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "hub_overview", contentType = "hub_overview") {
                            val hudPreset = settings.resolvedHudPreset()
                            var overviewExpanded by rememberSaveable { mutableStateOf(false) }
                            val reducedMotion = PrismTheme.prefersReducedMotion
                            val overviewChevronRotation by animateFloatAsState(
                                targetValue = if (overviewExpanded) 180f else 0f,
                                animationSpec = tween(
                                    durationMillis = PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion)
                                ),
                                label = "settingsOverviewChevron"
                            )
                            PrismCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_hub_overview_card"),
                                shape = RoundedCornerShape(16.dp),
                                onClick = { overviewExpanded = !overviewExpanded }
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(selectedColorTheme.palette.background)
                                                    .border(
                                                        1.dp,
                                                        selectedColorTheme.palette.border,
                                                        RoundedCornerShape(10.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clip(CircleShape)
                                                        .background(selectedColorTheme.palette.accent)
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = "${selectedColorTheme.label} · ${hudPreset.label} HUD",
                                                    color = colors.textPrimary,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "v${BuildConfig.VERSION_NAME} · ${if (overviewExpanded) "Tap to collapse" else "Tap for summary"}",
                                                    color = colors.textSecondary,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            PrismBadge(
                                                text = hudPreset.label.uppercase(),
                                                color = colors.accent,
                                                containerColor = colors.accentSoft
                                            )
                                            Icon(
                                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_expand_more),
                                                contentDescription = if (overviewExpanded) "Collapse summary" else "Expand summary",
                                                tint = colors.textSecondary,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .rotate(overviewChevronRotation)
                                            )
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = overviewExpanded,
                                        enter = expandVertically(
                                            tween(PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion))
                                        ) + fadeIn(
                                            tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                                        ),
                                        exit = shrinkVertically(
                                            tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                                        ) + fadeOut(
                                            tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                                        )
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("settings_hub_overview_details")
                                        ) {
                                            PrismDivider()
                                            FlowRow(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                PrismBadge(text = "Style: ${selectedVisualStyle.label}")
                                                PrismBadge(text = "Nav: ${settings.navStyle.label}")
                                                PrismBadge(text = "Speed: ${settings.defaultSpeed}x")
                                                PrismBadge(text = "Buffer: ${settings.streamBufferMode.shortLabel}")
                                                PrismBadge(
                                                    text = if (settings.eqEnabled) "EQ: ${EqualizerPreset.fromId(settings.eqPreset).label}" else "EQ: Off"
                                                )
                                                PrismBadge(
                                                    text = if (castState.isCastingActive) "Cast: Active" else "Logs: $logCount"
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                    item(key = "hub_appearance_nav") {
                        val visibleTabCount = (ALL_PRISM_NAV_ITEMS.size - settings.navHiddenItems.size)
                            .coerceAtLeast(1)
                        SettingsGroup(title = "Appearance & Navigation") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clickable(onClick = onOpenColorThemes)
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("settings_color_theme_row"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(selectedColorTheme.palette.background)
                                            .border(
                                                1.dp,
                                                selectedColorTheme.palette.border,
                                                RoundedCornerShape(10.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(selectedColorTheme.palette.accent)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "Color Theme",
                                            color = colors.textPrimary,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "${selectedColorTheme.label} · ${selectedVisualStyle.label}",
                                            color = colors.textSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Choose Color Theme",
                                    tint = colors.textSecondary
                                )
                            }

                            PrismDivider()
                            SettingsActionRow(
                                title = "Navigation Bar & Tabs",
                                subtitle = "${settings.navStyle.label} · ${settings.swipeScreenStyle.label} · $visibleTabCount tabs",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_dns),
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = { activePageName = SettingsPage.APPEARANCE_NAV.name },
                                testTag = "settings_nav_category_row"
                            )
                        }
                    }

                    item(key = "hub_player_streaming") {
                        val hudPreset = settings.resolvedHudPreset()
                        val aspectLabel = AspectRatioMode.entries
                            .firstOrNull { it.name == settings.defaultAspectRatio }
                            ?.label ?: AspectRatioMode.BEST_FIT.label
                        val enabledGestureCount = GestureSlot.entries.count { slot ->
                            val action = settings.gestureActionMap[slot.id] ?: slot.defaultAction.id
                            action != "none"
                        }
                        SettingsGroup(title = "Player & Streaming") {
                            SettingsActionRow(
                                title = "HUD & Quick Menu",
                                subtitle = "${hudPreset.label} preset · ${hudPreset.shortDescription}",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_tune),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.HUD, null) },
                                testTag = "settings_player_customization_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Playback & Streaming",
                                subtitle = "${settings.defaultSpeed}x speed · ${settings.streamBufferMode.shortLabel} · ${settings.streamingQualityLimit.shortLabel} cap",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_speed),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.PLAYBACK, null) },
                                testTag = "settings_playback_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Video & Display",
                                subtitle = "$aspectLabel · ${if (settings.videoUnderNotch) "Notch fill" else "Safe cutout"}",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_aspect_ratio),
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.VIDEO, null) },
                                testTag = "settings_video_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Gestures & Screen Lock",
                                subtitle = "${settings.seekDurationSec}s seek · $enabledGestureCount active gestures",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_touch_app),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES, null) },
                                testTag = "settings_gestures_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Audio & Equalizer",
                                subtitle = "${if (settings.eqEnabled) "EQ (${EqualizerPreset.fromId(settings.eqPreset).label})" else "EQ off"} · ${settings.resolvedDefaultAudioTrackMode().label}",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_equalizer),
                                accent = colors.success,
                                accentSoft = colors.successSoft,
                                onClick = { onOpenPlayerCustomizationCategory(CustomizationCategory.AUDIO, null) },
                                testTag = "settings_audio_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "PiP & Background Audio Hub",
                                subtitle = "Floating PiP controls, background audio mode & Up Next queue",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_picture_in_picture_alt),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = onOpenBackgroundQueueHub,
                                testTag = "settings_pip_bg_queue_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Gestures & Speed Hub",
                                subtitle = "1-tap playback speed presets, seek step & touch sensitivity",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_speed),
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = onOpenGestureSpeedHub,
                                testTag = "settings_gesture_speed_hub_row"
                            )
                        }
                    }

                    item(key = "hub_subtitles") {
                        val mainFont = SubtitleFontOption.fromId(settings.subtitleFont)
                        val mainWeightLabel = when {
                            settings.subtitleFontWeight.equals("BOLD", ignoreCase = true) -> "Bold"
                            settings.subtitleFontWeight.equals("NORMAL", ignoreCase = true) -> "Normal"
                            else -> "Default"
                        }
                        val pipStyle = settings.toPipSubtitleStyle()
                        val pipFont = SubtitleFontOption.fromId(pipStyle.subtitleFontId)
                        val pipWeightLabel = if (pipStyle.isBoldWeight) "Bold" else "Normal"

                        SettingsGroup(title = "Subtitles") {
                            SettingsActionRow(
                                title = "Main Player Subtitles",
                                subtitle = "${mainFont.label} · ${settings.subtitleFontSize}sp · $mainWeightLabel",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_subtitles),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = onOpenMainSubtitleSettings,
                                testTag = "settings_main_subtitles_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "PiP Subtitles",
                                subtitle = "${pipFont.label} · ${pipStyle.fontSizeSp}sp · $pipWeightLabel · ${pipStyle.backgroundOpacityPercent}% backdrop",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_picture_in_picture_alt),
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = onOpenPipSubtitleSettings,
                                testTag = "settings_pip_subtitles_row"
                            )
                        }
                    }

                    item(key = "hub_device_utilities") {
                        val castSummary = if (settings.castDiscoveryEnabled) {
                            "${settings.resolvedCastProtocolPreference().shortLabel} · ${
                                if (castState.isCastingActive) "Casting active" else "Ready on Wi-Fi"
                            }"
                        } else {
                            "Discovery disabled"
                        }
                        val updateSummary = if (updateState.isUpdateAvailable && !updateState.latestAvailableVersion.isNullOrBlank()) {
                            "Update available: ${updateState.latestAvailableVersion}"
                        } else {
                            "Installed: v${BuildConfig.VERSION_NAME} • What's New"
                        }
                        SettingsGroup(title = "Device & Utilities") {
                            SettingsActionRow(
                                title = "TV Casting (Chromecast & DLNA)",
                                subtitle = castSummary,
                                icon = ImageVector.vectorResource(R.drawable.ic_m_cast),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = { activePageName = SettingsPage.CASTING.name },
                                testTag = "settings_casting_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Backup & Diagnostics",
                                subtitle = "JSON settings, $remoteM3uPlaylistCount M3U links & $logCount logs",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_upload),
                                accent = colors.success,
                                accentSoft = colors.successSoft,
                                onClick = { activePageName = SettingsPage.BACKUP_DIAGNOSTICS.name },
                                testTag = "settings_backup_diag_category_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "Software Updates",
                                subtitle = updateSummary,
                                icon = ImageVector.vectorResource(R.drawable.ic_m_system_update),
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = { activePageName = SettingsPage.UPDATES.name },
                                testTag = "settings_updates_category_row"
                            )
                        }
                    }

                    item(key = "hub_help_about") {
                        SettingsGroup(title = "Help & Support") {
                            SettingsActionRow(
                                title = "Frequently Asked Questions",
                                subtitle = "Find answers and troubleshoot common issues.",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_help_outline),
                                accent = colors.accent,
                                accentSoft = colors.accentSoft,
                                onClick = onNavigateToFaq,
                                testTag = "settings_faq_row"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "PrismPlay Feature Guide",
                                subtitle = "Interactive walkthrough, TV casting, IPTV guide, equalizer & live HUD audit",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_explore_outlined),
                                accent = colors.success,
                                accentSoft = colors.successSoft,
                                onClick = { showGuideSheet = true },
                                testTag = "settings_open_guide_button"
                            )
                            PrismDivider()
                            SettingsActionRow(
                                title = "About PrismPlay",
                                subtitle = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                icon = Icons.Default.Info,
                                accent = colors.secondaryAccent,
                                accentSoft = colors.secondaryAccent.copy(alpha = 0.16f),
                                onClick = onNavigateToAbout,
                                testTag = "about_navigation_card"
                            )
                        }
                    }
                }
            }

            SettingsPage.APPEARANCE_NAV -> settingsNavigationSubPage(
                    settings = settings,
                    showNavOrderEditor = showNavOrderEditor,
                    onToggleNavOrderEditor = { showNavOrderEditor = !showNavOrderEditor },
                    onOpenNavBarStyles = onOpenNavBarStyles,
                    onUpdateNavCompactMode = onUpdateNavCompactMode,
                    onUpdateNavShowLabels = onUpdateNavShowLabels,
                    onMoveNavItem = onMoveNavItem,
                    onToggleNavItemVisibility = onToggleNavItemVisibility,
                    onUpdateSwipeScreenStyle = onUpdateSwipeScreenStyle
                )

                SettingsPage.CASTING -> settingsCastingSubPage(
                    settings = settings,
                    castState = castState,
                    onUpdateCastDiscoveryEnabled = onUpdateCastDiscoveryEnabled,
                    onUpdateCastAutoDiscoverOnOpen = onUpdateCastAutoDiscoverOnOpen,
                    onUpdateCastStopDiscoveryOnClose = onUpdateCastStopDiscoveryOnClose,
                    onUpdateCastPreferredProtocol = onUpdateCastPreferredProtocol,
                    onUpdateCastDisconnectBehavior = onUpdateCastDisconnectBehavior,
                    onOpenCastDiagnostics = onOpenCastDiagnostics,
                    onOpenCastQuickActions = onOpenCastQuickActions,
                    onOpenCastDevicePicker = onOpenCastDevicePicker
                )

                SettingsPage.BACKUP_DIAGNOSTICS -> settingsBackupDiagnosticsSubPage(
                    backupBanner = backupBanner,
                    onDismissBackupBanner = { backupBanner = null },
                    remoteM3uPlaylistCount = remoteM3uPlaylistCount,
                    libraryBackupItemCount = libraryBackupItemCount,
                    onLaunchExportSettings = { exportSettingsLauncher.launch("prismplay_settings.json") },
                    onLaunchImportSettings = {
                        importSettingsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onLaunchExportM3uLinks = { exportM3uLinksLauncher.launch("prismplay_library_backup.json") },
                    onLaunchImportM3uLinks = {
                        importM3uLinksLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onShowEmptyM3uNotice = {
                        val msg = "No playlists, IPTV channels, bookmarks, favorites, or history to export yet."
                        backupBanner = false to msg
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    logCount = logCount,
                    crashReportCount = crashReportCount,
                    onOpenDiagnostics = onOpenDiagnostics,
                    onOpenCrashReports = onOpenCrashReports,
                    onLaunchExportLogs = { exportLogsLauncher.launch("prismplay_diagnostics.txt") },
                    onShareDiagnosticReport = {
                        DiagnosticsShareHelper.shareDiagnosticReport(context, useJson = false)
                    },
                    onRequestClearLogs = { showClearLogsConfirm = true }
                )

                SettingsPage.UPDATES -> settingsUpdatesSubPage(
                    updateState = updateState,
                    onCheckForUpdates = onCheckForUpdates,
                    onStartUpdateDownload = onStartUpdateDownload,
                    onOpenUpdateDialog = onOpenUpdateDialog,
                    onOpenGitHubReleasePage = onOpenGitHubReleasePage,
                    onToggleUpdateNotifications = onToggleUpdateNotifications,
                    onNotifyLatestVersion = onNotifyLatestVersion,
                    onCancelUpdateDownload = onCancelUpdateDownload,
                    onRestartFreshUpdateDownload = onRestartFreshUpdateDownload,
                    whatsNewCallbacks = WhatsNewCallbacks(
                        onOpenFeatureGuide = { showGuideSheet = true },
                        onOpenOnlineStream = onNavigateToOnlineStream,
                        onOpenHudSettings = {
                            onOpenPlayerCustomizationCategory(CustomizationCategory.HUD, null)
                        },
                        onOpenPlayerSettings = {
                            onOpenPlayerCustomizationCategory(CustomizationCategory.GESTURES, null)
                        },
                        onOpenIptv = onNavigateToIptv,
                        onCheckForUpdates = onCheckForUpdates,
                        onOpenGitHubReleases = onOpenGitHubReleasePage,
                        onRefreshCatalog = onRefreshWhatsNew,
                        onLoadMoreReleases = onLoadMoreWhatsNew,
                        onEnsureCatalogLoaded = onEnsureWhatsNewLoaded,
                        onOpenReleaseUrl = onOpenWhatsNewReleaseUrl
                    )
                )
            }
        }
        }
    }

    if (showGuideSheet) {
        PlayerGuideSheet(
            playerState = playerState,
            settings = settings,
            isInteractivePreviewFallback = playerState.uri.isBlank(),
            hasCompletedWalkthrough = hasCompletedWalkthrough,
            castState = castState,
            onPlayWalkthrough = { startFeatureId ->
                showGuideSheet = false
                onPlayWalkthrough(startFeatureId)
            },
            onDismiss = { showGuideSheet = false }
        )
    }

    if (showClearLogsConfirm) {
        PrismDialog(onDismissRequest = { showClearLogsConfirm = false }) {
            Text(
                text = "Clear Diagnostic Logs?",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "This permanently removes all local diagnostic logs and crash reports stored on this device.",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    style = PrismButtonStyle.TONAL,
                    onClick = { showClearLogsConfirm = false },
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Clear Logs",
                    style = PrismButtonStyle.DESTRUCTIVE,
                    onClick = {
                        showClearLogsConfirm = false
                        onClearDiagnosticLogs()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = PrismTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            color = colors.textMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        PrismCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            content = content
        )
    }
}

@Composable
internal fun <T> SettingsChipRow(
    label: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    useMonospace: Boolean = true,
    targetId: String? = null
) {
    val colors = PrismTheme.colors
    val reducedMotion = PrismTheme.prefersReducedMotion
    val isHighlighted = targetId != null && LocalHighlightedSettingId.current == targetId
    val highlightPadding by animateDpAsState(
        targetValue = if (isHighlighted) 8.dp else 0.dp,
        animationSpec = tween(
            durationMillis = PrismTheme.motion.duration(PrismTheme.motion.EmphasizedMs, reducedMotion)
        ),
        label = "settings_chip_highlight_pad"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .settingJumpHighlight(
                targetId = targetId,
                accentColor = colors.accent,
                shape = RoundedCornerShape(10.dp)
            )
            .then(if (targetId != null) Modifier.testTag(targetId) else Modifier)
            .padding(highlightPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            color = colors.textPrimary,
            style = MaterialTheme.typography.titleSmall
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                PrismChip(
                    label = labelOf(option),
                    selected = option == selected,
                    onClick = { onSelect(option) },
                    useMonospace = useMonospace,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .settingJumpHighlight(
                targetId = testTag,
                accentColor = colors.accent,
                shape = RoundedCornerShape(12.dp)
            )
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                uncheckedThumbColor = colors.textSecondary,
                uncheckedTrackColor = colors.surfaceContainer,
                uncheckedBorderColor = colors.border
            )
        )
    }
}

@Composable
internal fun SettingsActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    accentSoft: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .settingJumpHighlight(
                targetId = testTag,
                accentColor = colors.accent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textSecondary
        )
    }
}

@Composable
internal fun SmallSquareIconAction(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tint: Color = PrismTheme.colors.textPrimary
) {
    val colors = PrismTheme.colors
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surface)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else colors.textMuted.copy(alpha = 0.35f),
            modifier = Modifier.size(16.dp)
        )
    }
}

data class SearchableSettingItem(
    val title: String,
    val subtitle: String,
    val categoryLabel: String,
    val keywords: List<String>,
    val onClick: () -> Unit
)

private data class SearchIndexEntry(
    val item: SearchableSettingItem,
    val haystack: String
)
