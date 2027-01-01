package com.prismplay.ui.screens

import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.StreamBufferMode
import com.prismplay.data.preferences.StreamingQualityLimit
import com.prismplay.player.AspectRatioMode
import com.prismplay.player.CustomizationCategory
import com.prismplay.player.DecoderPreference
import com.prismplay.player.DefaultAudioTrackMode
import com.prismplay.player.DefaultOrientationMode
import com.prismplay.player.EqualizerPreset
import com.prismplay.player.GestureAction
import com.prismplay.player.GestureSlot
import com.prismplay.player.HudPreset
import com.prismplay.player.LockUnlockMode
import com.prismplay.player.PreferredZoomMode
import com.prismplay.player.VideoEnhancementConfig
import com.prismplay.player.VideoEnhancementPreset
import com.prismplay.ui.components.LocalHighlightedSettingId
import com.prismplay.ui.components.settingJumpHighlight
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.theme.SubtitleFontOption
import kotlin.math.roundToInt

/**
 * Unified callback contract for the Player Customization Center so both Settings and in-player
 * sheet entry points stay completely synchronized without duplicating wiring boilerplate.
 */
data class PlayerCustomizationCallbacks(
    val onToggleStatsField: (String) -> Unit = {},
    val onSelectVideoEnhancementPreset: (VideoEnhancementPreset) -> Unit = {},
    val onUpdateVideoEnhancementConfig: (VideoEnhancementConfig) -> Unit = {},
    val onResetVideoEnhancement: () -> Unit = {},
    val onToggleRememberVideoAdjustments: (Boolean) -> Unit = {},
    val onUpdateLockUnlockMode: (LockUnlockMode) -> Unit = {},
    val onUpdateLockRequireConfirmation: (Boolean) -> Unit = {},
    val onToggleLockAllowedControl: (String) -> Unit = {},
    val onSelectHudPreset: (HudPreset) -> Unit = {},
    val onMoveHudDockControl: (String, Int) -> Unit = { _, _ -> },
    val onToggleHudControlVisibility: (String) -> Unit = {},
    val onToggleQuickMenuControlVisibility: (String) -> Unit = {},
    val onUpdateControlsTimeout: (Int) -> Unit = {},
    val onUpdateIptvChannelInfoDurationSec: (Int) -> Unit = {},
    val onUpdateBrightnessGesture: (Boolean) -> Unit = {},
    val onUpdateVolumeGesture: (Boolean) -> Unit = {},
    val onUpdateSeekGesture: (Boolean) -> Unit = {},
    val onUpdateDoubleTapGesture: (Boolean) -> Unit = {},
    val onUpdatePinchZoomGesture: (Boolean) -> Unit = {},
    val onUpdateLongPressGesture: (Boolean) -> Unit = {},
    val onUpdateIptvSwipeChannelSwitch: (Boolean) -> Unit = {},
    val onUpdateGestureSlotAction: (GestureSlot, GestureAction) -> Unit = { _, _ -> },
    val onUpdateGestureSensitivity: (Float) -> Unit = {},
    val onUpdateSeekDuration: (Int) -> Unit = {},
    val onUpdateDefaultPlayerBrightness: (Float) -> Unit = {},
    val onUpdateAspectRatio: (String) -> Unit = {},
    val onUpdatePreferredZoomMode: (PreferredZoomMode) -> Unit = {},
    val onUpdateDefaultOrientationMode: (DefaultOrientationMode) -> Unit = {},
    val onUpdateVideoUnderNotch: (Boolean) -> Unit = {},
    val onSetEqualizerEnabled: (Boolean) -> Unit = {},
    val onSelectEqualizerPreset: (EqualizerPreset) -> Unit = {},
    val onSetBassBoostPercent: (Int) -> Unit = {},
    val onUpdateDefaultAudioTrackMode: (DefaultAudioTrackMode) -> Unit = {},
    val onUpdatePreferredAudioLanguage: (String) -> Unit = {},
    val onUpdateDefaultSubtitlesEnabled: (Boolean) -> Unit = {},
    val onUpdatePreferredSubtitleLanguage: (String) -> Unit = {},
    val onUpdateDefaultSubtitleDelayMs: (Long) -> Unit = {},
    val onUpdateSubtitleFont: (String) -> Unit = {},
    val onUpdateSubtitleFontSize: (Int) -> Unit = {},
    val onUpdateSubtitleTextColor: (String) -> Unit = {},
    val onUpdateSubtitleBackgroundOpacity: (Int) -> Unit = {},
    val onUpdateSubtitlePosition: (String) -> Unit = {},
    val onUpdateDefaultSpeed: (Float) -> Unit = {},
    val onUpdateTempSpeed: (Float) -> Unit = {},
    val onUpdateResumePlayback: (Boolean) -> Unit = {},
    val onUpdateAutoResumeOnReopen: (Boolean) -> Unit = {},
    val onUpdateAutoPlayNextEnabled: (Boolean) -> Unit = {},
    val onUpdateKeepAwake: (Boolean) -> Unit = {},
    val onUpdateDecoderPreference: (DecoderPreference) -> Unit = {},
    val onUpdateStreamBufferMode: (StreamBufferMode) -> Unit = {},
    val onUpdateStreamingQualityLimit: (StreamingQualityLimit) -> Unit = {},
    val onUpdateEnableScrubThumbnails: (Boolean) -> Unit = {},
    val onResetCategory: (CustomizationCategory) -> Unit = {},
    val onResetAllDefaults: () -> Unit = {},
    val onOpenMainSubtitles: (() -> Unit)? = null,
    val onOpenPipSubtitles: (() -> Unit)? = null,
    val onOpenVideoEnhancementSheet: (() -> Unit)? = null,
    val onOpenAudioEqualizerSheet: (() -> Unit)? = null,
    val onExportSettings: ((Uri, (Boolean, String) -> Unit) -> Unit)? = null,
    val onImportSettings: ((Uri, (Boolean, String) -> Unit) -> Unit)? = null
)

internal data class CustomizationColors(
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val accent: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val danger: Color
)

@Composable
internal fun rememberCustomizationColors(darkSurface: Boolean): CustomizationColors {
    return if (darkSurface) {
        CustomizationColors(
            surface = PlayerPalette.surfaceSubtle,
            surfaceElevated = PlayerPalette.surfaceElevated,
            border = PlayerPalette.border,
            accent = PlayerPalette.accent,
            onAccent = PlayerPalette.onAccent,
            textPrimary = PlayerPalette.textPrimary,
            textSecondary = PlayerPalette.textSecondary,
            textMuted = PlayerPalette.textMuted,
            danger = PlayerPalette.danger
        )
    } else {
        val c = PrismTheme.colors
        CustomizationColors(
            surface = c.surface,
            surfaceElevated = c.surfaceSubtle,
            border = c.border,
            accent = c.accent,
            onAccent = c.onAccent,
            textPrimary = c.textPrimary,
            textSecondary = c.textSecondary,
            textMuted = c.textMuted,
            danger = c.danger
        )
    }
}

private val COMMON_MEDIA_LANGUAGES = listOf(
    "" to "Auto",
    "en" to "English",
    "es" to "Spanish",
    "hi" to "Hindi",
    "ja" to "Japanese",
    "fr" to "French",
    "de" to "German",
    "ko" to "Korean",
    "zh" to "Chinese",
    "ar" to "Arabic",
    "pt" to "Portuguese",
    "ru" to "Russian"
)

@Composable
internal fun VideoCustomizationTab(
    settings: PlayerSettings,
    callbacks: PlayerCustomizationCallbacks,
    palette: CustomizationColors
) {
    val activeEnhancement = settings.toVideoEnhancementConfig()
    val preferredZoom = settings.resolvedPreferredZoomMode()
    val defaultOrientation = settings.resolvedDefaultOrientation()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CustomizationCard(title = "Default Player Brightness", palette = palette) {
            val useSystemBrightness = settings.defaultPlayerBrightness < 0f
            CustomizationSwitchRow(
                title = "Follow System Brightness",
                subtitle = "Disable to lock a preferred starting brightness in player",
                checked = useSystemBrightness,
                onCheckedChange = { followSys ->
                    callbacks.onUpdateDefaultPlayerBrightness(if (followSys) -1f else 0.7f)
                },
                palette = palette,
                testTag = "custom_video_system_brightness_switch"
            )
            if (!useSystemBrightness) {
                CustomizationSliderRow(
                    label = "Starting Brightness",
                    valueLabel = "${(settings.defaultPlayerBrightness * 100f).roundToInt()}%",
                    value = settings.defaultPlayerBrightness.coerceIn(0.10f, 1.0f),
                    valueRange = 0.10f..1.0f,
                    onValueChange = callbacks.onUpdateDefaultPlayerBrightness,
                    palette = palette,
                    testTag = "custom_video_brightness_slider"
                )
            }
        }

        CustomizationCard(title = "Framing, Zoom & Orientation", palette = palette) {
            CustomizationChipGroup(
                label = "Default Aspect Ratio",
                options = AspectRatioMode.entries,
                selected = AspectRatioMode.entries.firstOrNull { it.name == settings.defaultAspectRatio }
                    ?: AspectRatioMode.BEST_FIT,
                labelOf = { it.label },
                onSelect = { callbacks.onUpdateAspectRatio(it.name) },
                palette = palette,
                tagPrefix = "custom_aspect"
            )
            CustomizationChipGroup(
                label = "Preferred Zoom Mode",
                options = PreferredZoomMode.entries,
                selected = preferredZoom,
                labelOf = { it.label },
                onSelect = callbacks.onUpdatePreferredZoomMode,
                palette = palette,
                tagPrefix = "custom_zoom"
            )
            CustomizationChipGroup(
                label = "Default Orientation",
                options = DefaultOrientationMode.entries,
                selected = defaultOrientation,
                labelOf = { it.label },
                onSelect = callbacks.onUpdateDefaultOrientationMode,
                palette = palette,
                tagPrefix = "custom_orientation"
            )
            CustomizationSwitchRow(
                title = "Video Under Display Cutout",
                subtitle = "Extend landscape video cleanly behind notch/punch-hole",
                checked = settings.videoUnderNotch,
                onCheckedChange = callbacks.onUpdateVideoUnderNotch,
                palette = palette,
                testTag = "custom_video_under_notch_switch"
            )
        }

        CustomizationCard(title = "Real-Time Video Enhancement", palette = palette) {
            CustomizationChipGroup(
                label = "Enhancement Preset",
                options = VideoEnhancementPreset.entries.filter { it != VideoEnhancementPreset.CUSTOM },
                selected = activeEnhancement.preset,
                labelOf = { it.label },
                onSelect = callbacks.onSelectVideoEnhancementPreset,
                palette = palette,
                tagPrefix = "custom_enhance_preset"
            )
            CustomizationSwitchRow(
                title = "Remember Video Adjustments",
                subtitle = "Persist brightness, contrast, saturation & shader presets across videos",
                checked = settings.rememberVideoAdjustments,
                onCheckedChange = callbacks.onToggleRememberVideoAdjustments,
                palette = palette,
                testTag = "custom_remember_video_adjustments"
            )
            callbacks.onOpenVideoEnhancementSheet?.let { openSheet ->
                CustomizationNavigationRow(
                    title = "Fine-Tune Sliders Live",
                    subtitle = "Open Brightness, Contrast, Saturation, Gamma, Temperature & Sharpening",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_auto_fix_high),
                    onClick = openSheet,
                    palette = palette,
                    testTag = "custom_open_video_enhancement_sheet"
                )
            }
        }

        CustomizationResetRow(
            label = "Reset Video Defaults",
            onClick = { callbacks.onResetCategory(CustomizationCategory.VIDEO) },
            palette = palette,
            testTag = "custom_reset_video"
        )
    }
}

@Composable
internal fun AudioCustomizationTab(
    settings: PlayerSettings,
    callbacks: PlayerCustomizationCallbacks,
    palette: CustomizationColors
) {
    val activeEqPreset = EqualizerPreset.fromId(settings.eqPreset)
    val trackMode = settings.resolvedDefaultAudioTrackMode()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CustomizationCard(title = "Equalizer & Bass Booster", palette = palette) {
            CustomizationSwitchRow(
                title = "10-Band Audio Equalizer",
                subtitle = if (settings.eqEnabled) "Active • ${activeEqPreset.label}" else "Disabled",
                checked = settings.eqEnabled,
                onCheckedChange = callbacks.onSetEqualizerEnabled,
                palette = palette,
                testTag = "custom_audio_eq_switch"
            )
            CustomizationChipGroup(
                label = "Default Equalizer Preset",
                options = EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM },
                selected = activeEqPreset,
                labelOf = { it.label },
                onSelect = callbacks.onSelectEqualizerPreset,
                palette = palette,
                tagPrefix = "custom_eq_preset"
            )
            CustomizationSliderRow(
                label = "Bass Booster Strength",
                valueLabel = "${settings.eqBassBoostPercent}%",
                value = settings.eqBassBoostPercent.toFloat(),
                valueRange = 0f..100f,
                onValueChange = { callbacks.onSetBassBoostPercent(it.roundToInt()) },
                palette = palette,
                testTag = "custom_audio_bass_slider"
            )
            callbacks.onOpenAudioEqualizerSheet?.let { openEq ->
                CustomizationNavigationRow(
                    title = "Open 10-Band Custom Equalizer",
                    subtitle = "Fine-tune individual frequency bands from 32Hz to 16kHz",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_equalizer),
                    onClick = openEq,
                    palette = palette,
                    testTag = "custom_open_eq_sheet"
                )
            }
        }

        CustomizationCard(title = "Default Audio Track Selection", palette = palette) {
            CustomizationChipGroup(
                label = "Track Selection Mode",
                options = DefaultAudioTrackMode.entries,
                selected = trackMode,
                labelOf = { it.label },
                onSelect = callbacks.onUpdateDefaultAudioTrackMode,
                palette = palette,
                tagPrefix = "custom_audio_track_mode"
            )
            Text(
                text = trackMode.description,
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily
            )
            CustomizationChipGroup(
                label = "Preferred Audio Language",
                options = COMMON_MEDIA_LANGUAGES,
                selected = COMMON_MEDIA_LANGUAGES.firstOrNull {
                    it.first.equals(settings.preferredAudioLanguage, ignoreCase = true)
                } ?: COMMON_MEDIA_LANGUAGES.first(),
                labelOf = { it.second },
                onSelect = { callbacks.onUpdatePreferredAudioLanguage(it.first) },
                palette = palette,
                tagPrefix = "custom_audio_lang"
            )
        }

        CustomizationResetRow(
            label = "Reset Audio Defaults",
            onClick = { callbacks.onResetCategory(CustomizationCategory.AUDIO) },
            palette = palette,
            testTag = "custom_reset_audio"
        )
    }
}

@Composable
internal fun SubtitleCustomizationTab(
    settings: PlayerSettings,
    callbacks: PlayerCustomizationCallbacks,
    palette: CustomizationColors
) {
    val activeFont = SubtitleFontOption.fromId(settings.subtitleFont)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CustomizationCard(title = "Default Caption Behavior", palette = palette) {
            CustomizationSwitchRow(
                title = "Enable Subtitles by Default",
                subtitle = "Automatically select matching captions when a video starts",
                checked = settings.defaultSubtitlesEnabled,
                onCheckedChange = callbacks.onUpdateDefaultSubtitlesEnabled,
                palette = palette,
                testTag = "custom_subtitles_default_enabled"
            )
            CustomizationChipGroup(
                label = "Preferred Subtitle Language",
                options = COMMON_MEDIA_LANGUAGES,
                selected = COMMON_MEDIA_LANGUAGES.firstOrNull {
                    it.first.equals(settings.preferredSubtitleLanguage, ignoreCase = true)
                } ?: COMMON_MEDIA_LANGUAGES.first(),
                labelOf = { it.second },
                onSelect = { callbacks.onUpdatePreferredSubtitleLanguage(it.first) },
                palette = palette,
                tagPrefix = "custom_sub_lang"
            )
            val delaySec = settings.defaultSubtitleDelayMs / 1000f
            CustomizationSliderRow(
                label = "Default Subtitle Sync Delay",
                valueLabel = "${settings.defaultSubtitleDelayMs} ms",
                value = delaySec.coerceIn(-5f, 5f),
                valueRange = -5f..5f,
                onValueChange = { sec ->
                    val steppedMs = ((sec * 10f).roundToInt() * 100L).coerceIn(-5000L, 5000L)
                    callbacks.onUpdateDefaultSubtitleDelayMs(steppedMs)
                },
                palette = palette,
                testTag = "custom_sub_delay_slider"
            )
        }

        CustomizationCard(title = "Quick Main Subtitle Styling", palette = palette) {
            CustomizationChipGroup(
                label = "Font Size",
                options = listOf(14, 18, 22, 26, 30),
                selected = settings.subtitleFontSize,
                labelOf = { "${it}sp" },
                onSelect = callbacks.onUpdateSubtitleFontSize,
                palette = palette,
                tagPrefix = "custom_sub_size"
            )
            CustomizationChipGroup(
                label = "Text Color",
                options = listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green"),
                selected = listOf("#FFFFFF" to "White", "#FFFF00" to "Yellow", "#00FFFF" to "Cyan", "#00FF00" to "Green")
                    .firstOrNull { it.first.equals(settings.subtitleTextColor, ignoreCase = true) }
                    ?: ("#FFFFFF" to "White"),
                labelOf = { it.second },
                onSelect = { callbacks.onUpdateSubtitleTextColor(it.first) },
                palette = palette,
                tagPrefix = "custom_sub_color"
            )
            CustomizationChipGroup(
                label = "Position",
                options = listOf("TOP" to "Top", "CENTER" to "Center", "BOTTOM" to "Bottom"),
                selected = listOf("TOP" to "Top", "CENTER" to "Center", "BOTTOM" to "Bottom")
                    .firstOrNull { it.first.equals(settings.subtitlePosition, ignoreCase = true) }
                    ?: ("BOTTOM" to "Bottom"),
                labelOf = { it.second },
                onSelect = { callbacks.onUpdateSubtitlePosition(it.first) },
                palette = palette,
                tagPrefix = "custom_sub_pos"
            )
            val mainBgOpacity = settings.effectiveMainBackgroundOpacityPercent() ?: 50
            CustomizationSliderRow(
                label = "Background Opacity",
                valueLabel = "$mainBgOpacity%",
                value = mainBgOpacity.toFloat(),
                valueRange = 0f..100f,
                onValueChange = { callbacks.onUpdateSubtitleBackgroundOpacity(it.roundToInt()) },
                palette = palette,
                testTag = "custom_sub_opacity_slider"
            )
            CustomizationChipGroup(
                label = "Quick Typeface (${activeFont.label})",
                options = SubtitleFontOption.entries.take(8),
                selected = activeFont,
                labelOf = { it.label },
                onSelect = { callbacks.onUpdateSubtitleFont(it.id) },
                palette = palette,
                tagPrefix = "custom_sub_font"
            )
            callbacks.onOpenMainSubtitles?.let { openMain ->
                CustomizationNavigationRow(
                    title = "Full Main Subtitle Studio",
                    subtitle = "All ${SubtitleFontOption.entries.size} fonts, live preview, outline & weight",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_subtitles),
                    onClick = openMain,
                    palette = palette,
                    testTag = "custom_open_main_subtitles"
                )
            }
            callbacks.onOpenPipSubtitles?.let { openPip ->
                CustomizationNavigationRow(
                    title = "Dedicated PiP Subtitle Studio",
                    subtitle = "Independent Picture-in-Picture font, size, weight & backdrop",
                    icon = ImageVector.vectorResource(R.drawable.ic_m_picture_in_picture_alt),
                    onClick = openPip,
                    palette = palette,
                    testTag = "custom_open_pip_subtitles"
                )
            }
        }

        CustomizationResetRow(
            label = "Reset Subtitle Defaults",
            onClick = { callbacks.onResetCategory(CustomizationCategory.SUBTITLES) },
            palette = palette,
            testTag = "custom_reset_subtitles"
        )
    }
}

@Composable
internal fun PlaybackCustomizationTab(
    settings: PlayerSettings,
    callbacks: PlayerCustomizationCallbacks,
    palette: CustomizationColors
) {
    val decoderPref = settings.resolvedDecoderPreference()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CustomizationCard(title = "Speed & Seeking", palette = palette) {
            CustomizationChipGroup(
                label = "Default Playback Speed",
                options = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f),
                selected = settings.defaultSpeed,
                labelOf = { "${it}x" },
                onSelect = callbacks.onUpdateDefaultSpeed,
                palette = palette,
                tagPrefix = "custom_speed"
            )
            CustomizationChipGroup(
                label = "Long-Press Hold Speed",
                options = listOf(1.5f, 2.0f, 2.5f, 3.0f),
                selected = settings.temporarySpeed,
                labelOf = { "${it}x" },
                onSelect = callbacks.onUpdateTempSpeed,
                palette = palette,
                tagPrefix = "custom_temp_speed"
            )
            CustomizationChipGroup(
                label = "Seek Interval",
                options = listOf(5, 10, 15, 30),
                selected = settings.seekDurationSec,
                labelOf = { "${it}s" },
                onSelect = callbacks.onUpdateSeekDuration,
                palette = palette,
                tagPrefix = "custom_playback_seek"
            )
        }

        CustomizationCard(title = "Resume & Session Behavior", palette = palette) {
            CustomizationSwitchRow(
                title = "Remember Last Position",
                subtitle = "Resume videos and streams from where you left off",
                checked = settings.resumePlayback,
                onCheckedChange = callbacks.onUpdateResumePlayback,
                palette = palette,
                testTag = "custom_resume_playback_switch"
            )
            CustomizationSwitchRow(
                title = "Auto-Resume on Reopen",
                subtitle = "Start playing immediately when opening media (turn off to open paused)",
                checked = settings.autoResumeOnReopen,
                onCheckedChange = callbacks.onUpdateAutoResumeOnReopen,
                palette = palette,
                testTag = "custom_auto_resume_switch"
            )
            CustomizationSwitchRow(
                title = "Auto-Play Next Video",
                subtitle = "Show a 10s Up Next countdown and play the next queued item when a video finishes",
                checked = settings.autoPlayNextEnabled,
                onCheckedChange = callbacks.onUpdateAutoPlayNextEnabled,
                palette = palette,
                testTag = "custom_auto_play_next_switch"
            )
            CustomizationSwitchRow(
                title = "Keep Screen Awake",
                subtitle = "Prevent display timeout during active playback",
                checked = settings.keepScreenAwake,
                onCheckedChange = callbacks.onUpdateKeepAwake,
                palette = palette,
                testTag = "custom_keep_awake_switch"
            )
        }

        CustomizationCard(title = "Decoder & Streaming Engine", palette = palette) {
            CustomizationChipGroup(
                label = "Video Decoder Preference",
                options = DecoderPreference.entries,
                selected = decoderPref,
                labelOf = { it.label },
                onSelect = callbacks.onUpdateDecoderPreference,
                palette = palette,
                tagPrefix = "custom_decoder"
            )
            Text(
                text = decoderPref.description,
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily
            )
            CustomizationChipGroup(
                label = "Stream Buffer Profile",
                options = StreamBufferMode.entries,
                selected = settings.streamBufferMode,
                labelOf = { it.shortLabel },
                onSelect = callbacks.onUpdateStreamBufferMode,
                palette = palette,
                tagPrefix = "custom_buffer"
            )
            CustomizationChipGroup(
                label = "Adaptive Quality Cap",
                options = StreamingQualityLimit.entries,
                selected = settings.streamingQualityLimit,
                labelOf = { it.shortLabel },
                onSelect = callbacks.onUpdateStreamingQualityLimit,
                palette = palette,
                tagPrefix = "custom_quality_cap"
            )
        }

        CustomizationCard(title = "Timeline Scrubbing & Thumbnails", palette = palette) {
            CustomizationSwitchRow(
                title = "Timeline Scrub Thumbnails",
                subtitle = "Display visual keyframe preview thumbnails when dragging the seekbar",
                checked = settings.enableScrubThumbnails,
                onCheckedChange = callbacks.onUpdateEnableScrubThumbnails,
                palette = palette,
                testTag = "custom_enable_scrub_thumbnails_switch"
            )
        }

        CustomizationResetRow(
            label = "Reset Playback Defaults",
            onClick = { callbacks.onResetCategory(CustomizationCategory.PLAYBACK) },
            palette = palette,
            testTag = "custom_reset_playback"
        )
    }
}

// ==========================================
// Shared Customization UI Building Blocks
// ==========================================

@Composable
internal fun CustomizationCard(
    title: String,
    palette: CustomizationColors,
    highlightTargetId: String? = null,
    summaryBadge: String? = null,
    collapsible: Boolean = false,
    initiallyExpanded: Boolean = true,
    autoExpandIfHighlightedIds: Set<String> = emptySet(),
    headerTestTag: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val activeHighlight = LocalHighlightedSettingId.current
    val matchesHighlight = activeHighlight != null && (
        activeHighlight == highlightTargetId || activeHighlight in autoExpandIfHighlightedIds
    )
    var userExpanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val reducedMotion = PrismTheme.prefersReducedMotion
    val isExpanded = !collapsible || userExpanded || matchesHighlight
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(
            durationMillis = PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion)
        ),
        label = "customCardChevron_$title"
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .settingJumpHighlight(
                targetId = highlightTargetId,
                accentColor = palette.accent,
                shape = RoundedCornerShape(14.dp),
                highlightFillAlpha = 0.08f
            ),
        shape = RoundedCornerShape(14.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = if (collapsible && !isExpanded) 4.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (collapsible && !isExpanded) 0.dp else 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (collapsible) {
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { userExpanded = !isExpanded }
                        } else {
                            Modifier
                        }
                    )
                    .then(if (headerTestTag != null) Modifier.testTag(headerTestTag) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title.uppercase(),
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 0.7.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (summaryBadge != null || collapsible) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (summaryBadge != null) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surfaceElevated)
                                    .border(0.75.dp, palette.border, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = summaryBadge,
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1
                                )
                            }
                        }
                        if (collapsible) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_expand_more),
                                contentDescription = if (isExpanded) "Collapse $title" else "Expand $title",
                                tint = palette.textSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .rotate(chevronRotation)
                            )
                        }
                    }
                }
            }

            if (collapsible) {
                AnimatedVisibility(
                    visible = isExpanded,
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
                            .padding(top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = content
                    )
                }
            } else {
                content()
            }
        }
    }
}

@Composable
internal fun CustomizationSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: CustomizationColors,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .settingJumpHighlight(
                targetId = testTag,
                accentColor = palette.accent,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = OutfitFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = PlusJakartaFontFamily,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent
            )
        )
    }
}

@Composable
internal fun <T> CustomizationChipGroup(
    label: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    palette: CustomizationColors,
    tagPrefix: String
) {
    val isHighlighted = LocalHighlightedSettingId.current == tagPrefix
    val reducedMotion = PrismTheme.prefersReducedMotion
    val highlightPadding by animateDpAsState(
        targetValue = if (isHighlighted) 8.dp else 0.dp,
        animationSpec = tween(
            durationMillis = PrismTheme.motion.duration(
                if (isHighlighted) PrismTheme.motion.EmphasizedMs else PrismTheme.motion.EmphasizedMs,
                reducedMotion
            )
        ),
        label = "chip_group_highlight_pad"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .settingJumpHighlight(
                targetId = tagPrefix,
                accentColor = palette.accent,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(highlightPadding),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = OutfitFontFamily
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEachIndexed { idx, option ->
                val isSelected = option == selected
                Box(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) palette.accent else palette.surfaceElevated)
                        .border(1.dp, if (isSelected) palette.accent else palette.border, RoundedCornerShape(10.dp))
                        .clickable { onSelect(option) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("${tagPrefix}_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelOf(option),
                        color = if (isSelected) palette.onAccent else palette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = PlusJakartaFontFamily,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun CustomizationSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    palette: CustomizationColors,
    testTag: String
) {
    val isHighlighted = LocalHighlightedSettingId.current == testTag
    val reducedMotion = PrismTheme.prefersReducedMotion
    val highlightPadding by animateDpAsState(
        targetValue = if (isHighlighted) 8.dp else 0.dp,
        animationSpec = tween(
            durationMillis = PrismTheme.motion.duration(PrismTheme.motion.EmphasizedMs, reducedMotion)
        ),
        label = "slider_highlight_pad"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .settingJumpHighlight(
                targetId = testTag,
                accentColor = palette.accent,
                shape = RoundedCornerShape(10.dp)
            )
            .padding(highlightPadding)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = OutfitFontFamily
            )
            Text(
                text = valueLabel,
                color = palette.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = JetBrainsMonoFontFamily
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.border
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

@Composable
internal fun CustomizationNavigationRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    palette: CustomizationColors,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .settingJumpHighlight(
                targetId = testTag,
                accentColor = palette.accent,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = OutfitFontFamily
            )
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
internal fun CustomizationResetRow(
    label: String,
    onClick: () -> Unit,
    palette: CustomizationColors,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .settingJumpHighlight(
                targetId = testTag,
                accentColor = palette.accent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_m_restart_alt),
            contentDescription = label,
            tint = palette.accent,
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = OutfitFontFamily
        )
    }
}
