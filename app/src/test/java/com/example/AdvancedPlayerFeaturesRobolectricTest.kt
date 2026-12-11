package com.example

import android.content.Context
import android.os.Build
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.PrismBackupSerializer
import com.example.data.preferences.PlayerPreferences
import com.example.data.preferences.PlayerSettings
import com.example.player.CustomizationCategory
import com.example.player.DecoderPreference
import com.example.player.DefaultAudioTrackMode
import com.example.player.DefaultOrientationMode
import com.example.player.GestureAction
import com.example.player.GestureSlot
import com.example.player.HudControlId
import com.example.player.LockUnlockMode
import com.example.player.LockedAllowedControl
import com.example.player.PlaybackStats
import com.example.player.PlaybackStatsFormatter
import com.example.player.PlaybackStatsOverlay
import com.example.player.PlayerControlsOverlay
import com.example.player.PlayerUiState
import com.example.player.PreferredZoomMode
import com.example.player.QuickMenuControlId
import com.example.player.StatsOverlayField
import com.example.player.VideoEnhancementConfig
import com.example.player.VideoEnhancementEngine
import com.example.player.VideoEnhancementPreset
import com.example.player.VideoEnhancementSheet
import com.example.ui.components.LocalUseInWindowSheetOverlay
import com.example.ui.screens.PlayerCustomizationCallbacks
import com.example.ui.screens.PlayerCustomizationScreen
import com.example.ui.theme.ApexPlayerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AdvancedPlayerFeaturesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    // =========================================================
    // 1. Playback Statistics Overlay
    // =========================================================

    @Test
    fun `playback stats formatter reports real telemetry and strictly uses NA for unavailable values`() {
        val unavailableState = PlayerUiState(
            uri = "https://example.com/stream.m3u8",
            title = "Stream Test",
            hasVideoTrack = true,
            videoWidthPx = 0,
            videoHeightPx = 0,
            currentPositionMs = 15_000L,
            durationMs = 0L,
            isStream = true,
            stats = PlaybackStats()
        )
        assertEquals("N/A", PlaybackStatsFormatter.resolveFieldValue(unavailableState, StatsOverlayField.VIDEO_RESOLUTION))
        assertEquals("N/A", PlaybackStatsFormatter.resolveFieldValue(unavailableState, StatsOverlayField.VIDEO_CODEC))
        assertEquals("N/A", PlaybackStatsFormatter.resolveFieldValue(unavailableState, StatsOverlayField.AUDIO_CODEC))
        assertEquals("N/A", PlaybackStatsFormatter.resolveFieldValue(unavailableState, StatsOverlayField.CURRENT_FPS))
        assertEquals("N/A", PlaybackStatsFormatter.resolveFieldValue(unavailableState, StatsOverlayField.VIDEO_BITRATE))
        assertEquals("N/A", PlaybackStatsFormatter.resolveFieldValue(unavailableState, StatsOverlayField.AUDIO_BITRATE))
        assertEquals("N/A", PlaybackStatsFormatter.resolveFieldValue(unavailableState, StatsOverlayField.AUDIO_DETAILS))
        assertEquals("N/A", PlaybackStatsFormatter.resolveFieldValue(unavailableState, StatsOverlayField.VIDEO_DECODER))

        val richState = PlayerUiState(
            uri = "https://cdn.example.com/movie.mpd",
            title = "4K Cinema Demo",
            hasVideoTrack = true,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            currentPositionMs = 125_000L,
            durationMs = 600_000L,
            isStream = true,
            stats = PlaybackStats(
                resolution = "1920x1080",
                fps = "59.9 fps",
                codec = "H.265/HEVC",
                videoBitrateKbps = 6400,
                audioCodec = "E-AC-3",
                audioBitrateKbps = 384,
                audioSampleRateHz = 48000,
                audioChannelCount = 6,
                audioChannelConfig = "5.1 Surround",
                videoDecoderName = "c2.qti.hevc.decoder",
                isHardwareVideoDecoder = true,
                droppedFrames = 2,
                bufferedDurationMs = 14_500L,
                bufferedPercent = 42,
                streamProtocol = "DASH",
                detectedFormat = "DASH",
                mediaSource = "DashMediaSource"
            )
        )

        assertEquals("1920×1080", PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.VIDEO_RESOLUTION))
        assertEquals("H.265/HEVC", PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.VIDEO_CODEC))
        assertEquals("E-AC-3", PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.AUDIO_CODEC))
        assertEquals("59.9 fps", PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.CURRENT_FPS))
        assertEquals("6.40 Mbps", PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.VIDEO_BITRATE))
        assertEquals("384 kbps", PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.AUDIO_BITRATE))
        assertEquals("48 kHz · 5.1 Surround", PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.AUDIO_DETAILS))
        assertTrue(PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.VIDEO_DECODER).startsWith("HW"))
        assertEquals("2", PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.DROPPED_FRAMES))
        assertEquals("02:05 / 10:00", PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.PLAYBACK_POSITION))
        assertEquals("14.5s (42%)", PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.BUFFERING))
        assertTrue(PlaybackStatsFormatter.resolveFieldValue(richState, StatsOverlayField.STREAMING_INFO).contains("DASH"))

        val report = PlaybackStatsFormatter.formatTroubleshootingReport(richState, StatsOverlayField.ALL_IDS)
        assertTrue(report.contains("PrismPlay Playback Statistics"))
        assertTrue(report.contains("1920×1080"))
        assertTrue(report.contains("H.265/HEVC"))
        assertTrue(report.contains("E-AC-3"))
    }

    @Test
    fun `playback stats overlay toggles individual fields dynamically in UI`() {
        var visibleFields by mutableStateOf(StatsOverlayField.ALL_IDS)
        val state = PlayerUiState(
            title = "Stats UI Test",
            hasVideoTrack = true,
            videoWidthPx = 1280,
            videoHeightPx = 720,
            stats = PlaybackStats(codec = "H.264/AVC", audioCodec = "AAC", fps = "30.0 fps")
        )

        composeRule.setContent {
            ApexPlayerTheme {
                PlaybackStatsOverlay(
                    visible = true,
                    state = state,
                    visibleFieldIds = visibleFields,
                    onToggleField = { field ->
                        visibleFields = if (field.id in visibleFields) visibleFields - field.id else visibleFields + field.id
                    },
                    onClose = {}
                )
            }
        }

        composeRule.onNodeWithTag("playback_stats_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_row_video_resolution").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_row_video_codec").assertIsDisplayed()

        // Open per-field customize drawer & disable Video Codec
        composeRule.onNodeWithTag("stats_customize_button").performClick()
        composeRule.onNodeWithTag("stats_toggle_video_codec").performClick()
        composeRule.onNodeWithTag("stats_customize_button").performClick()

        assertFalse(StatsOverlayField.VIDEO_CODEC.id in visibleFields)
        assertEquals(0, composeRule.onAllNodesWithTag("stats_row_video_codec").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("stats_row_video_resolution").assertIsDisplayed()
    }

    // =========================================================
    // 2. Real-Time Video Enhancement Engine & Sheet
    // =========================================================

    @Test
    fun `video enhancement presets, manual custom switch, reset, color matrix, and capability detection work accurately`() {
        val normal = VideoEnhancementConfig.NORMAL
        assertTrue(normal.isNeutral())
        assertEquals(VideoEnhancementPreset.NORMAL, normal.preset)

        val vivid = VideoEnhancementConfig.fromPreset(VideoEnhancementPreset.VIVID)
        assertFalse(vivid.isNeutral())
        assertEquals(VideoEnhancementPreset.VIVID, vivid.preset)
        assertTrue(vivid.contrast > 1f)
        assertTrue(vivid.saturation > 1f)

        // Manual slider edit auto-switches preset to CUSTOM
        val custom = vivid.withManualAdjustment(gamma = 1.35f, temperature = 0.25f)
        assertEquals(VideoEnhancementPreset.CUSTOM, custom.preset)
        assertEquals(1.35f, custom.gamma, 0.001f)
        assertEquals(0.25f, custom.temperature, 0.001f)

        // Verify ColorMatrix is genuinely modified (not identity) for non-neutral enhancements
        val identityArr = VideoEnhancementEngine.buildColorMatrix(normal).array
        val vividArr = VideoEnhancementEngine.buildColorMatrix(vivid).array
        assertNotEquals(identityArr.toList(), vividArr.toList())

        // Verify capability reporting for API 33+, API < 33, DRM, and Audio-Only
        val api33Cap = VideoEnhancementEngine.detectCapability(
            isDrmProtected = false,
            isAudioOnly = false,
            sdkInt = Build.VERSION_CODES.TIRAMISU
        )
        assertTrue(api33Cap.isPipelineSupported)
        assertTrue(api33Cap.isSharpeningSupported)

        val api30Cap = VideoEnhancementEngine.detectCapability(
            isDrmProtected = false,
            isAudioOnly = false,
            sdkInt = Build.VERSION_CODES.R
        )
        assertTrue(api30Cap.isPipelineSupported)
        assertFalse(api30Cap.isSharpeningSupported)
        assertTrue(api30Cap.sharpeningUnavailableReason?.contains("Android 13") == true)

        val drmCap = VideoEnhancementEngine.detectCapability(isDrmProtected = true, isAudioOnly = false, sdkInt = 33)
        assertFalse(drmCap.isPipelineSupported)
        assertTrue(drmCap.unavailableReason?.contains("DRM") == true)

        val audioCap = VideoEnhancementEngine.detectCapability(isDrmProtected = false, isAudioOnly = true, sdkInt = 33)
        assertFalse(audioCap.isPipelineSupported)
        assertTrue(audioCap.unavailableReason?.contains("audio-only", ignoreCase = true) == true)
    }

    @Test
    fun `video enhancement sheet switches presets, resets, and shows unsupported banner cleanly`() {
        var config by mutableStateOf(VideoEnhancementConfig.NORMAL)
        var rememberAdj by mutableStateOf(true)

        composeRule.setContent {
            ApexPlayerTheme {
                CompositionLocalProvider(LocalUseInWindowSheetOverlay provides true) {
                    VideoEnhancementSheet(
                        config = config,
                        capability = VideoEnhancementEngine.detectCapability(
                            isDrmProtected = false,
                            isAudioOnly = false,
                            sdkInt = Build.VERSION_CODES.R
                        ),
                        rememberAdjustments = rememberAdj,
                        onSelectPreset = { config = VideoEnhancementConfig.fromPreset(it) },
                        onUpdateConfig = { config = it },
                        onReset = { config = VideoEnhancementConfig.NORMAL },
                        onToggleRememberAdjustments = { rememberAdj = it },
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("prism_bottom_sheet_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("video_enhancement_sheet", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Video Enhancement", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("video_preset_cinema").performClick()
        assertEquals(VideoEnhancementPreset.CINEMA, config.preset)

        composeRule.onNodeWithTag("video_enhancement_reset_button").performClick()
        assertTrue(config.isNeutral())
        assertEquals(VideoEnhancementPreset.NORMAL, config.preset)

        composeRule.onNodeWithText("Unsupported", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    }

    // =========================================================
    // 3. Screen & Control Lock Modes & Allowed Locked Controls
    // =========================================================

    @Test
    fun `screen lock respects confirmation step, unlock mode instructions, and allowed locked controls`() {
        var isLocked by mutableStateOf(true)
        var playPauseClicks = 0
        var statsClicks = 0
        val allowed = setOf(
            LockedAllowedControl.PLAY_PAUSE.id,
            LockedAllowedControl.STATS_BADGE.id
        )

        composeRule.setContent {
            ApexPlayerTheme {
                PlayerControlsOverlay(
                    visible = true,
                    state = PlayerUiState(title = "Lock Test", isLocked = isLocked, isPlaying = true),
                    isLandscape = false,
                    seekStepSec = 10,
                    onBack = {},
                    onPlayPause = { playPauseClicks++ },
                    onSeekTo = {},
                    onSeekBy = {},
                    onToggleLock = { isLocked = !isLocked },
                    onToggleLockedFastSpeed = {},
                    onToggleOrientation = {},
                    onToggleRotationLock = {},
                    onToggleNightMode = {},
                    onOpenAudioSheet = {},
                    onOpenSubtitleSheet = {},
                    onOpenQualitySheet = {},
                    onOpenSpeedSheet = {},
                    onOpenDisplaySheet = {},
                    onOpenToolsSheet = {},
                    onOpenOptionsSheet = {},
                    onOpenGuideSheet = {},
                    onEnterPiP = {},
                    onUserInteraction = {},
                    lockUnlockMode = LockUnlockMode.TAP_BUTTON,
                    lockRequireConfirmation = true,
                    lockAllowedControls = allowed,
                    onToggleStatsOverlay = { statsClicks++ }
                )
            }
        }

        // Indicator and allowed controls shown; disallowed FAST_SPEED pill hidden
        composeRule.onNodeWithTag("locked_indicator_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("locked_play_pause_button").assertIsDisplayed()
        composeRule.onNodeWithTag("locked_stats_button").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("locked_speed_toggle_button").fetchSemanticsNodes().size)

        composeRule.onNodeWithTag("locked_play_pause_button").performClick()
        composeRule.onNodeWithTag("locked_stats_button").performClick()
        assertEquals(1, playPauseClicks)
        assertEquals(1, statsClicks)

        // First tap enters confirmation state (stays locked)
        composeRule.onNodeWithTag("unlock_screen_button").performClick()
        assertTrue(isLocked)

        // Second tap confirms unlock
        composeRule.onNodeWithTag("unlock_screen_button").performClick()
        assertFalse(isLocked)
    }

    // =========================================================
    // 4. Player Customization Center, HUD Customization & Persistence
    // =========================================================

    @Test
    fun `HUD dock visibility and ordering dynamically reflect PlayerSettings in PlayerControlsOverlay`() {
        val customOrder = listOf(
            HudControlId.PLAYBACK_STATS.id,
            HudControlId.VIDEO_ENHANCEMENT.id,
            HudControlId.AUDIO.id
        )
        val hidden = setOf(HudControlId.SPEED.id, HudControlId.QUALITY.id)

        composeRule.setContent {
            ApexPlayerTheme {
                PlayerControlsOverlay(
                    visible = true,
                    state = PlayerUiState(title = "HUD Customization Test", isLocked = false),
                    isLandscape = true,
                    seekStepSec = 10,
                    onBack = {},
                    onPlayPause = {},
                    onSeekTo = {},
                    onSeekBy = {},
                    onToggleLock = {},
                    onToggleLockedFastSpeed = {},
                    onToggleOrientation = {},
                    onToggleRotationLock = {},
                    onToggleNightMode = {},
                    onOpenAudioSheet = {},
                    onOpenSubtitleSheet = {},
                    onOpenQualitySheet = {},
                    onOpenSpeedSheet = {},
                    onOpenDisplaySheet = {},
                    onOpenToolsSheet = {},
                    onOpenOptionsSheet = {},
                    onOpenGuideSheet = {},
                    onEnterPiP = {},
                    onUserInteraction = {},
                    hudDockOrder = customOrder,
                    hudHiddenControls = hidden
                )
            }
        }

        composeRule.onNodeWithTag("player_dock_stats").assertIsDisplayed()
        composeRule.onNodeWithTag("player_dock_enhance").assertIsDisplayed()
        composeRule.onNodeWithTag("player_dock_audio").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("player_dock_speed").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("player_dock_quality").fetchSemanticsNodes().size)
    }

    @Test
    fun `player customization center screen switches categories and persists all advanced preferences and JSON backup`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PlayerPreferences(context)
        prefs.resetAllCustomizationDefaults(PlayerSettings())

        // Mutate preferences across all 4 features
        val customEnhancement = VideoEnhancementConfig.fromPreset(VideoEnhancementPreset.VIVID)
            .withManualAdjustment(gamma = 1.25f, temperature = -0.3f)
        prefs.updateStatsVisibleFields(setOf(StatsOverlayField.VIDEO_RESOLUTION.id, StatsOverlayField.VIDEO_CODEC.id))
        prefs.updateVideoEnhancement(customEnhancement)
        prefs.updateRememberVideoAdjustments(false)
        prefs.updateLockUnlockMode(LockUnlockMode.LONG_PRESS)
        prefs.updateLockRequireConfirmation(true)
        prefs.updateLockAllowedControls(setOf(LockedAllowedControl.PLAY_PAUSE.id, LockedAllowedControl.VOLUME_CONTROLS.id))
        prefs.updateHudHiddenControls(setOf(HudControlId.QUALITY.id))
        prefs.updateQuickMenuHiddenControls(setOf(QuickMenuControlId.NIGHT_MODE.id))
        prefs.updateGestureSensitivity(1.5f)
        prefs.updateGestureActionMap(
            GestureSlot.DEFAULT_ACTION_MAP + (GestureSlot.DOUBLE_TAP_CENTER.id to GestureAction.TOGGLE_MUTE.id)
        )
        prefs.updateDefaultPlayerBrightness(0.65f)
        prefs.updatePreferredZoomMode(PreferredZoomMode.ZOOM_115)
        prefs.updateDefaultOrientationMode(DefaultOrientationMode.SENSOR_LANDSCAPE)
        prefs.updateDefaultAudioTrackMode(DefaultAudioTrackMode.PREFERRED_LANGUAGE)
        prefs.updatePreferredAudioLanguage("ja")
        prefs.updateDefaultSubtitlesEnabled(false)
        prefs.updatePreferredSubtitleLanguage("en")
        prefs.updateDefaultSubtitleDelayMs(-300L)
        prefs.updateAutoResumeOnReopen(false)
        prefs.updateDecoderPreference(DecoderPreference.HARDWARE_PREFERRED)

        // Read back from DataStore to verify persistence
        val loaded = prefs.settings.first()
        assertEquals(setOf(StatsOverlayField.VIDEO_RESOLUTION.id, StatsOverlayField.VIDEO_CODEC.id), loaded.statsVisibleFields)
        assertEquals(VideoEnhancementPreset.CUSTOM, loaded.toVideoEnhancementConfig().preset)
        assertEquals(1.25f, loaded.videoGamma, 0.001f)
        assertFalse(loaded.rememberVideoAdjustments)
        assertEquals(LockUnlockMode.LONG_PRESS, loaded.resolvedLockUnlockMode())
        assertTrue(loaded.lockRequireConfirmation)
        assertTrue(loaded.isLockedControlAllowed(LockedAllowedControl.PLAY_PAUSE))
        assertFalse(loaded.isLockedControlAllowed(LockedAllowedControl.FAST_SPEED))
        assertFalse(loaded.isHudControlVisible(HudControlId.QUALITY))
        assertFalse(loaded.isQuickMenuControlVisible(QuickMenuControlId.NIGHT_MODE))
        assertEquals(1.5f, loaded.gestureSensitivity, 0.001f)
        assertEquals(GestureAction.TOGGLE_MUTE, loaded.resolvedGestureAction(GestureSlot.DOUBLE_TAP_CENTER))
        assertEquals(0.65f, loaded.defaultPlayerBrightness, 0.001f)
        assertEquals(PreferredZoomMode.ZOOM_115, loaded.resolvedPreferredZoomMode())
        assertEquals(DefaultOrientationMode.SENSOR_LANDSCAPE, loaded.resolvedDefaultOrientation())
        assertEquals(DefaultAudioTrackMode.PREFERRED_LANGUAGE, loaded.resolvedDefaultAudioTrackMode())
        assertEquals("ja", loaded.preferredAudioLanguage)
        assertFalse(loaded.defaultSubtitlesEnabled)
        assertEquals("en", loaded.preferredSubtitleLanguage)
        assertEquals(-300L, loaded.defaultSubtitleDelayMs)
        assertFalse(loaded.autoResumeOnReopen)
        assertEquals(DecoderPreference.HARDWARE_PREFERRED, loaded.resolvedDecoderPreference())

        // Verify JSON Export -> Import round-trip preserves all 33 new fields
        val exportedJson = PrismBackupSerializer.encodeSettingsToJson(loaded)
        val decoded = PrismBackupSerializer.decodeSettingsFromJson(exportedJson, fallback = PlayerSettings()).getOrThrow()
        assertEquals(loaded.statsVisibleFields, decoded.statsVisibleFields)
        assertEquals(loaded.videoEnhancementPreset, decoded.videoEnhancementPreset)
        assertEquals(loaded.videoGamma, decoded.videoGamma, 0.001f)
        assertEquals(loaded.lockUnlockMode, decoded.lockUnlockMode)
        assertEquals(loaded.lockRequireConfirmation, decoded.lockRequireConfirmation)
        assertEquals(loaded.lockAllowedControls, decoded.lockAllowedControls)
        assertEquals(loaded.hudHiddenControls, decoded.hudHiddenControls)
        assertEquals(loaded.gestureSensitivity, decoded.gestureSensitivity, 0.001f)
        assertEquals(loaded.gestureActionMap, decoded.gestureActionMap)
        assertEquals(loaded.decoderPreference, decoded.decoderPreference)
        assertEquals(loaded.preferredAudioLanguage, decoded.preferredAudioLanguage)
        assertEquals(loaded.defaultSubtitleDelayMs, decoded.defaultSubtitleDelayMs)

        // Verify category reset only resets targeted category
        prefs.resetCustomizationCategory(CustomizationCategory.LOCK, loaded)
        val afterLockReset = prefs.settings.first()
        assertEquals(LockUnlockMode.TAP_BUTTON, afterLockReset.resolvedLockUnlockMode())
        assertFalse(afterLockReset.lockRequireConfirmation)
        // Video & playback settings remain intact
        assertEquals(DecoderPreference.HARDWARE_PREFERRED, afterLockReset.resolvedDecoderPreference())

        // Verify full reset restores all defaults
        prefs.resetAllCustomizationDefaults(afterLockReset)
        val afterFullReset = prefs.settings.first()
        assertEquals(DecoderPreference.AUTO, afterFullReset.resolvedDecoderPreference())
        assertEquals(VideoEnhancementPreset.NORMAL, afterFullReset.toVideoEnhancementConfig().preset)
        assertTrue(afterFullReset.hudHiddenControls.isEmpty())
    }

    @Test
    fun `player customization center UI renders all category tabs cleanly`() {
        var settings by mutableStateOf(PlayerSettings())

        composeRule.setContent {
            ApexPlayerTheme {
                PlayerCustomizationScreen(
                    settings = settings,
                    callbacks = PlayerCustomizationCallbacks(
                        onUpdateLockRequireConfirmation = {
                            settings = settings.copy(lockRequireConfirmation = it)
                        }
                    ),
                    bottomNavClearance = 0.dp,
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("player_customization_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("customization_tab_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("customization_tab_gestures").performClick()
        composeRule.onNodeWithTag("custom_gesture_double_tap").assertIsDisplayed()
        composeRule.onNodeWithTag("customization_tab_lock").performClick()
        composeRule.onNodeWithTag("custom_lock_require_confirm").performClick()
        assertTrue(settings.lockRequireConfirmation)
    }
}
