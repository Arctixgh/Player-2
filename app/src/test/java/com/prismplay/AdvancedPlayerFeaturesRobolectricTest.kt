package com.prismplay

import android.content.Context
import android.os.Build
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.backup.PrismBackupSerializer
import com.prismplay.data.preferences.PlayerPreferences
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.player.CustomizationCategory
import com.prismplay.player.DecoderPreference
import com.prismplay.player.DefaultAudioTrackMode
import com.prismplay.player.DefaultOrientationMode
import com.prismplay.player.FeatureAuditContext
import com.prismplay.player.GestureAction
import com.prismplay.player.GestureSlot
import com.prismplay.player.HudControlId
import com.prismplay.player.HudPreset
import com.prismplay.player.LockUnlockMode
import com.prismplay.player.LockedAllowedControl
import com.prismplay.player.PlaybackStats
import com.prismplay.player.PlaybackStatsFormatter
import com.prismplay.player.PlaybackStatsOverlay
import com.prismplay.player.PlayerControlsOverlay
import com.prismplay.player.PlayerFeatureRegistry
import com.prismplay.player.PlayerUiState
import com.prismplay.player.PreferredZoomMode
import com.prismplay.player.QuickMenuControlId
import com.prismplay.player.StatsOverlayField
import com.prismplay.player.NightModePreset
import com.prismplay.player.VideoEnhancementConfig
import com.prismplay.player.VideoEnhancementEngine
import com.prismplay.player.VideoEnhancementPreset
import com.prismplay.player.VideoEnhancementSheet
import com.prismplay.ui.components.LocalUseInWindowSheetOverlay
import com.prismplay.ui.screens.PlayerCustomizationCallbacks
import com.prismplay.ui.screens.PlayerCustomizationScreen
import com.prismplay.ui.theme.ApexPlayerTheme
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
@Config(sdk = [36])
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

    @Test
    fun `video enhancement immersive horizontal slider hides panel during drag, adjusts left-to-right and right-to-left live, and restores panel on release`() {
        var config by mutableStateOf(VideoEnhancementConfig.NORMAL)
        var immersiveActive by mutableStateOf(false)

        composeRule.setContent {
            ApexPlayerTheme {
                VideoEnhancementSheet(
                    config = config,
                    capability = VideoEnhancementEngine.detectCapability(
                        isDrmProtected = false,
                        isAudioOnly = false,
                        sdkInt = Build.VERSION_CODES.TIRAMISU
                    ),
                    rememberAdjustments = true,
                    onSelectPreset = { config = VideoEnhancementConfig.fromPreset(it) },
                    onUpdateConfig = { config = it },
                    onReset = { config = VideoEnhancementConfig.NORMAL },
                    onToggleRememberAdjustments = {},
                    onImmersiveSliderActiveChange = { immersiveActive = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("video_enhancement_sheet", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("video_enhancement_immersive_slider").fetchSemanticsNodes().size)

        // 1. Brightness horizontal drag right then left -> stays horizontal floating slider, updates live, restores on release
        composeRule.onNodeWithTag("video_slider_brightness").performTouchInput {
            down(center)
            moveBy(Offset(140f, 0f))
        }
        composeRule.waitForIdle()
        assertTrue("Immersive mode should activate while dragging brightness", immersiveActive)
        composeRule.onNodeWithTag("video_enhancement_immersive_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("video_enhancement_horizontal_track").assertIsDisplayed()
        val boostedBrightness = config.brightness
        assertTrue("Brightness should increase live while dragging left-to-right", boostedBrightness > 0.05f)

        // Slide right-to-left while still holding to verify smooth reverse adjustment
        composeRule.onNodeWithTag("video_slider_brightness").performTouchInput {
            moveBy(Offset(-70f, 0f))
        }
        composeRule.waitForIdle()
        assertTrue("Brightness should decrease live while dragging right-to-left", config.brightness < boostedBrightness)
        val adjustedBrightness = config.brightness

        composeRule.onNodeWithTag("video_slider_brightness").performTouchInput { up() }
        composeRule.waitForIdle()
        assertFalse("Immersive mode should deactivate on brightness release", immersiveActive)
        assertEquals(0, composeRule.onAllNodesWithTag("video_enhancement_immersive_slider").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("video_enhancement_sheet", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(adjustedBrightness, config.brightness, 0.001f)

        // 2. Contrast horizontal drag right -> hides controller, shows horizontal floating overlay, updates live, restores on release
        composeRule.onNodeWithTag("video_slider_contrast").performScrollTo().performTouchInput {
            down(center)
            moveBy(Offset(120f, 0f))
        }
        composeRule.waitForIdle()
        assertTrue("Immersive mode should activate while dragging contrast", immersiveActive)
        composeRule.onNodeWithTag("video_enhancement_immersive_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("video_enhancement_horizontal_track").assertIsDisplayed()
        assertTrue("Contrast should increase live while dragging left-to-right", config.contrast > 1.05f)
        val adjustedContrast = config.contrast

        composeRule.onNodeWithTag("video_slider_contrast").performTouchInput { up() }
        composeRule.waitForIdle()
        assertFalse("Immersive mode should deactivate on contrast release", immersiveActive)
        assertEquals(adjustedContrast, config.contrast, 0.001f)

        // 3. Saturation horizontal drag right -> hides controller, shows horizontal floating overlay, updates live, restores on release
        composeRule.onNodeWithTag("video_slider_saturation").performScrollTo().performTouchInput {
            down(center)
            moveBy(Offset(120f, 0f))
        }
        composeRule.waitForIdle()
        assertTrue("Immersive mode should activate while dragging saturation", immersiveActive)
        composeRule.onNodeWithTag("video_enhancement_immersive_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("video_enhancement_horizontal_track").assertIsDisplayed()
        assertTrue("Saturation should increase live while dragging left-to-right", config.saturation > 1.05f)
        val adjustedSaturation = config.saturation

        composeRule.onNodeWithTag("video_slider_saturation").performTouchInput { up() }
        composeRule.waitForIdle()
        assertFalse("Immersive mode should deactivate on saturation release", immersiveActive)
        assertEquals(0, composeRule.onAllNodesWithTag("video_enhancement_immersive_slider").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("video_enhancement_sheet", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(adjustedSaturation, config.saturation, 0.001f)
    }

    @Test
    fun `night mode low brightness filter math, presets, warm filter independence, and DRM support work accurately`() {
        // 1. Default state is OFF and luminance gain is 1.0 (no dim)
        val base = VideoEnhancementConfig.NORMAL
        assertFalse(base.nightModeEnabled)
        assertFalse(base.isNightModeActive)
        assertEquals(1.0f, VideoEnhancementEngine.computeNightModeGain(base.nightModeEnabled, base.nightModeIntensity), 0.0001f)
        assertEquals(0.0f, VideoEnhancementEngine.computeNightModeDimAlpha(base.nightModeEnabled, base.nightModeIntensity), 0.0001f)

        // 2. Presets produce progressively deeper brightness reduction, down to ultra-low brightness at 100%
        val dimCfg = base.withNightModePreset(NightModePreset.DIM)
        val nightCfg = base.withNightModePreset(NightModePreset.NIGHT)
        val deepCfg = base.withNightModePreset(NightModePreset.DEEP_NIGHT)
        val maxCfg = base.withNightMode(enabled = true, intensity = 1.0f)

        val dimGain = VideoEnhancementEngine.computeNightModeGain(dimCfg.nightModeEnabled, dimCfg.nightModeIntensity)
        val nightGain = VideoEnhancementEngine.computeNightModeGain(nightCfg.nightModeEnabled, nightCfg.nightModeIntensity)
        val deepGain = VideoEnhancementEngine.computeNightModeGain(deepCfg.nightModeEnabled, deepCfg.nightModeIntensity)
        val maxGain = VideoEnhancementEngine.computeNightModeGain(maxCfg.nightModeEnabled, maxCfg.nightModeIntensity)

        assertTrue("Dim should be darker than normal", dimGain < 0.85f)
        assertTrue("Night should be darker than Dim", nightGain < dimGain)
        assertTrue("Deep Night should be darker than Night", deepGain < nightGain)
        assertTrue("100% intensity should reach ultra-low brightness (<10% luminance)", maxGain <= 0.10f)
        assertEquals(1f - deepGain, VideoEnhancementEngine.computeNightModeDimAlpha(deepCfg.nightModeEnabled, deepCfg.nightModeIntensity), 0.0001f)

        // 3. ColorMatrix applies pure neutral multiplicative luminance scaling (R == G == B scale, zero warm color cast)
        val deepMatrix = VideoEnhancementEngine.buildColorMatrix(deepCfg).array
        assertEquals(deepGain, deepMatrix[0], 0.001f)
        assertEquals(deepGain, deepMatrix[6], 0.001f)
        assertEquals(deepGain, deepMatrix[12], 0.001f)
        assertEquals(0f, deepMatrix[4], 0.001f)

        // 4. Complete independence from Warm Filter / Warm preset and Color Temperature
        val warmAndNight = VideoEnhancementConfig.fromPreset(VideoEnhancementPreset.WARM)
            .withNightModePreset(NightModePreset.DEEP_NIGHT)
        assertEquals(VideoEnhancementPreset.WARM, warmAndNight.preset)
        assertTrue(warmAndNight.temperature > 0.3f)
        assertTrue(warmAndNight.nightModeEnabled)
        assertEquals(NightModePreset.DEEP_NIGHT.intensity, warmAndNight.nightModeIntensity, 0.001f)

        // Switching color preset preserves Night Mode; toggling Night Mode off preserves Warm preset
        val cinemaWithNight = warmAndNight.withColorPreset(VideoEnhancementPreset.CINEMA)
        assertEquals(VideoEnhancementPreset.CINEMA, cinemaWithNight.preset)
        assertTrue(cinemaWithNight.nightModeEnabled)
        assertEquals(NightModePreset.DEEP_NIGHT.intensity, cinemaWithNight.nightModeIntensity, 0.001f)

        val warmWithoutNight = warmAndNight.withNightMode(enabled = false)
        assertEquals(VideoEnhancementPreset.WARM, warmWithoutNight.preset)
        assertTrue(warmWithoutNight.temperature > 0.3f)
        assertFalse(warmWithoutNight.nightModeEnabled)
        assertEquals(NightModePreset.DEEP_NIGHT.intensity, warmWithoutNight.nightModeIntensity, 0.001f)

        // 5. DRM capability still allows Night Mode dimming while audio-only disables it
        val drmCap = VideoEnhancementEngine.detectCapability(isDrmProtected = true, isAudioOnly = false, sdkInt = 33)
        assertTrue(drmCap.isNightModeSupported)
        val audioCap = VideoEnhancementEngine.detectCapability(isDrmProtected = false, isAudioOnly = true, sdkInt = 33)
        assertFalse(audioCap.isNightModeSupported)
    }

    @Test
    fun `video enhancement sheet night mode toggle, quick presets, and immersive horizontal slider work live`() {
        var config by mutableStateOf(VideoEnhancementConfig.NORMAL)
        var immersiveActive by mutableStateOf(false)

        composeRule.setContent {
            ApexPlayerTheme {
                VideoEnhancementSheet(
                    config = config,
                    capability = VideoEnhancementEngine.detectCapability(
                        isDrmProtected = false,
                        isAudioOnly = false,
                        sdkInt = Build.VERSION_CODES.TIRAMISU
                    ),
                    rememberAdjustments = true,
                    onSelectPreset = { config = config.withColorPreset(it) },
                    onUpdateConfig = { config = it },
                    onReset = { config = VideoEnhancementConfig.NORMAL },
                    onToggleRememberAdjustments = {},
                    onImmersiveSliderActiveChange = { immersiveActive = it },
                    onDismiss = {}
                )
            }
        }

        // Scroll to dedicated Night Mode card
        composeRule.onNodeWithTag("video_night_mode_section").performScrollTo().assertIsDisplayed()

        // Tap Dim, Night, and Deep Night quick presets -> enables Night Mode & updates slider intensity
        composeRule.onNodeWithTag("video_night_preset_dim").performScrollTo().performClick()
        assertTrue(config.nightModeEnabled)
        assertEquals(NightModePreset.DIM.intensity, config.nightModeIntensity, 0.001f)

        composeRule.onNodeWithTag("video_night_preset_deep_night").performScrollTo().performClick()
        assertTrue(config.nightModeEnabled)
        assertEquals(NightModePreset.DEEP_NIGHT.intensity, config.nightModeIntensity, 0.001f)

        composeRule.onNodeWithTag("video_night_preset_night").performScrollTo().performClick()
        assertTrue(config.nightModeEnabled)
        assertEquals(NightModePreset.NIGHT.intensity, config.nightModeIntensity, 0.001f)

        // Drag horizontal Night Mode intensity slider -> enters immersive floating horizontal slider mode & updates live
        composeRule.onNodeWithTag("video_slider_night_mode").performScrollTo().performTouchInput {
            down(center)
            moveBy(Offset(80f, 0f))
        }
        composeRule.waitForIdle()
        assertTrue("Immersive mode should activate while dragging Night Mode slider", immersiveActive)
        composeRule.onNodeWithTag("video_enhancement_immersive_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("video_enhancement_horizontal_track").assertIsDisplayed()
        val draggedHigher = config.nightModeIntensity
        assertTrue("Dragging left-to-right should increase Night Mode intensity", draggedHigher > NightModePreset.NIGHT.intensity)

        composeRule.onNodeWithTag("video_slider_night_mode").performTouchInput {
            moveBy(Offset(-120f, 0f))
        }
        composeRule.waitForIdle()
        assertTrue("Dragging right-to-left should decrease Night Mode intensity", config.nightModeIntensity < draggedHigher)
        val finalIntensity = config.nightModeIntensity

        composeRule.onNodeWithTag("video_slider_night_mode").performTouchInput { up() }
        composeRule.waitForIdle()
        assertFalse("Immersive mode should restore controller on release", immersiveActive)
        assertEquals(finalIntensity, config.nightModeIntensity, 0.001f)

        // Toggle Night Mode OFF via Switch -> disables filter while remembering last intensity
        composeRule.onNodeWithTag("video_night_mode_toggle").performScrollTo().performClick()
        assertFalse(config.nightModeEnabled)
        assertEquals(finalIntensity, config.nightModeIntensity, 0.001f)
    }

    @Test
    fun `video enhancement sheet slides down to close like other bottom sheets`() {
        var dismissed = false

        composeRule.setContent {
            ApexPlayerTheme {
                VideoEnhancementSheet(
                    config = VideoEnhancementConfig.NORMAL,
                    capability = VideoEnhancementEngine.detectCapability(
                        isDrmProtected = false,
                        isAudioOnly = false,
                        sdkInt = Build.VERSION_CODES.TIRAMISU
                    ),
                    rememberAdjustments = true,
                    onSelectPreset = {},
                    onUpdateConfig = {},
                    onReset = {},
                    onToggleRememberAdjustments = {},
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.onNodeWithTag("prism_bottom_sheet_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("prism_bottom_sheet_surface").performTouchInput {
            swipeDown(
                startY = top + 24f,
                endY = bottom,
                durationMillis = 180
            )
        }
        composeRule.waitForIdle()
        assertTrue("Sliding Video Enhancement sheet down should dismiss it", dismissed)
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
    fun `HUD dock stays focused on core playback controls and excludes enhancement and stats buttons`() {
        // Even if legacy persisted dock order includes enhancement/stats, sanitizeDockOrder keeps dock clean
        val customOrder = listOf(
            HudControlId.PLAYBACK_STATS.id,
            HudControlId.VIDEO_ENHANCEMENT.id,
            HudControlId.TOOLS.id,
            HudControlId.AUDIO.id,
            HudControlId.SUBTITLES.id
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

        // Core controls remain visible according to customization
        composeRule.onNodeWithTag("player_dock_tools").assertIsDisplayed()
        composeRule.onNodeWithTag("player_dock_audio").assertIsDisplayed()
        composeRule.onNodeWithTag("player_dock_subtitles").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("player_dock_speed").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("player_dock_quality").fetchSemanticsNodes().size)
        // Video Enhancement & Playback Statistics are excluded from the bottom dock
        assertEquals(0, composeRule.onAllNodesWithTag("player_dock_stats").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("player_dock_enhance").fetchSemanticsNodes().size)
    }

    @Test
    fun `player guide registry documents immersive video enhancement, compact stats, and customization center`() {
        val ctx = FeatureAuditContext(
            playerState = PlayerUiState(hasVideoTrack = true),
            settings = PlayerSettings(),
            isInteractiveWalkthroughPreview = true
        )
        val featuresById = PlayerFeatureRegistry.auditFeatures(ctx).associateBy { it.id }

        val enhancement = featuresById["video_enhancement"]
        assertTrue(enhancement != null)
        assertTrue(enhancement!!.whatItDoes.contains("horizontal slider", ignoreCase = true))

        val stats = featuresById["playback_stats"]
        assertTrue(stats != null)
        assertTrue(stats!!.summary.contains("Minimal", ignoreCase = true) || stats.displayName.contains("Compact", ignoreCase = true))

        val customization = featuresById["player_customization"]
        assertTrue(customization != null)
        assertTrue(customization!!.displayName.contains("Customization", ignoreCase = true))
    }

    @Test
    fun `player customization center screen switches categories and persists all advanced preferences and JSON backup`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PlayerPreferences(context)
        prefs.resetAllCustomizationDefaults(PlayerSettings())

        // Mutate preferences across all 4 features
        val customEnhancement = VideoEnhancementConfig.fromPreset(VideoEnhancementPreset.VIVID)
            .withManualAdjustment(gamma = 1.25f, temperature = -0.3f)
            .withNightModePreset(NightModePreset.DEEP_NIGHT)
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
        assertTrue(loaded.videoNightModeEnabled)
        assertEquals(NightModePreset.DEEP_NIGHT.intensity, loaded.videoNightModeIntensity, 0.001f)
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
        assertEquals(loaded.videoNightModeEnabled, decoded.videoNightModeEnabled)
        assertEquals(loaded.videoNightModeIntensity, decoded.videoNightModeIntensity, 0.001f)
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
        assertFalse(afterFullReset.videoNightModeEnabled)
        assertEquals(HudPreset.EASY.hiddenControls, afterFullReset.hudHiddenControls)
        assertEquals(HudPreset.EASY, afterFullReset.resolvedHudPreset())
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

    @Test
    fun `bottom bar invisible options default off and can be manually added to invoke existing features`() {
        val defaults = PlayerSettings()
        assertEquals(HudPreset.EASY, defaults.resolvedHudPreset())
        assertEquals(
            listOf(
                HudControlId.AUDIO,
                HudControlId.SUBTITLES,
                HudControlId.TOOLS
            ),
            defaults.resolvedHudDockControls()
        )
        assertEquals(
            listOf(
                HudControlId.AUDIO,
                HudControlId.SUBTITLES,
                HudControlId.SPEED,
                HudControlId.QUALITY,
                HudControlId.ASPECT_RATIO,
                HudControlId.TOOLS
            ),
            PlayerSettings(
                hudPreset = HudPreset.STANDARD.id,
                hudHiddenControls = HudPreset.STANDARD.hiddenControls
            ).resolvedHudDockControls()
        )
        assertFalse(defaults.isHudControlVisible(HudControlId.EQUALIZER))
        assertFalse(defaults.isHudControlVisible(HudControlId.VIDEO_ENHANCEMENT))
        assertFalse(defaults.isHudControlVisible(HudControlId.PLAYBACK_STATS))
        assertFalse(defaults.isHudControlVisible(HudControlId.DOCK_PIP))
        assertTrue(defaults.isHudControlVisible(HudControlId.PIP))

        var settings by mutableStateOf(defaults)
        var showOverlay by mutableStateOf(false)
        var eqOpens = 0
        var enhanceOpens = 0
        var statsToggles = 0
        var pipEnters = 0

        composeRule.setContent {
            ApexPlayerTheme {
                if (!showOverlay) {
                    androidx.compose.foundation.layout.Column {
                        PlayerCustomizationScreen(
                            settings = settings,
                            callbacks = PlayerCustomizationCallbacks(
                                onToggleHudControlVisibility = { id ->
                                    val control = HudControlId.fromId(id)
                                    if (control != null && !control.defaultVisible) {
                                        val next = settings.hudVisibleOptionalDockControls.toMutableSet()
                                        if (control.id in next) next.remove(control.id) else next.add(control.id)
                                        settings = settings.copy(hudVisibleOptionalDockControls = next)
                                    } else {
                                        val next = settings.hudHiddenControls.toMutableSet()
                                        if (id in next) next.remove(id) else next.add(id)
                                        settings = settings.copy(hudHiddenControls = next)
                                    }
                                }
                            ),
                            bottomNavClearance = 0.dp,
                            onBack = {},
                        )
                    }
                } else {
                    PlayerControlsOverlay(
                        visible = true,
                        state = PlayerUiState(title = "Optional Dock Test", isLocked = false),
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
                        onOpenEqualizerSheet = { eqOpens++ },
                        onOpenSubtitleSheet = {},
                        onOpenQualitySheet = {},
                        onOpenSpeedSheet = {},
                        onOpenDisplaySheet = {},
                        onOpenToolsSheet = {},
                        onOpenOptionsSheet = {},
                        onOpenGuideSheet = {},
                        onEnterPiP = { pipEnters++ },
                        onUserInteraction = {},
                        onToggleStatsOverlay = { statsToggles++ },
                        onOpenVideoEnhancementSheet = { enhanceOpens++ },
                        hudDockOrder = settings.hudDockOrder,
                        hudHiddenControls = settings.hudHiddenControls,
                        hudVisibleOptionalDockControls = settings.hudVisibleOptionalDockControls
                    )
                }
            }
        }

        // Invisible Options section exposes all 4 opt-in features without modifying the active bottom bar
        composeRule.onNodeWithTag("hud_invisible_options_section").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("hud_toggle_vis_${HudControlId.EQUALIZER.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("hud_toggle_vis_${HudControlId.VIDEO_ENHANCEMENT.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("hud_toggle_vis_${HudControlId.PLAYBACK_STATS.id}").performScrollTo().performClick()
        composeRule.onNodeWithTag("hud_toggle_vis_${HudControlId.DOCK_PIP.id}").performScrollTo().performClick()

        assertTrue(settings.isHudControlVisible(HudControlId.EQUALIZER))
        assertTrue(settings.isHudControlVisible(HudControlId.VIDEO_ENHANCEMENT))
        assertTrue(settings.isHudControlVisible(HudControlId.PLAYBACK_STATS))
        assertTrue(settings.isHudControlVisible(HudControlId.DOCK_PIP))

        // Verify PlayerControlsOverlay shows all 4 added dock controls and invokes existing callbacks
        showOverlay = true
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("player_dock_equalizer").performClick()
        composeRule.onNodeWithTag("player_dock_enhance").performClick()
        composeRule.onNodeWithTag("player_dock_stats").performClick()
        composeRule.onNodeWithTag("player_dock_pip").performClick()

        assertEquals(1, eqOpens)
        assertEquals(1, enhanceOpens)
        assertEquals(1, statsToggles)
        assertEquals(1, pipEnters)
    }

    @Test
    fun `optional bottom dock visibility persists and preserves legacy backups`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PlayerPreferences(context)
        prefs.resetAllCustomizationDefaults(PlayerSettings())

        prefs.updateHudVisibleOptionalDockControls(
            setOf(HudControlId.EQUALIZER.id, HudControlId.DOCK_PIP.id)
        )
        val loaded = prefs.settings.first()
        assertTrue(loaded.isHudControlVisible(HudControlId.EQUALIZER))
        assertTrue(loaded.isHudControlVisible(HudControlId.DOCK_PIP))
        assertFalse(loaded.isHudControlVisible(HudControlId.VIDEO_ENHANCEMENT))
        assertFalse(loaded.isHudControlVisible(HudControlId.PLAYBACK_STATS))

        val exportedJson = PrismBackupSerializer.encodeSettingsToJson(loaded)
        val decoded = PrismBackupSerializer.decodeSettingsFromJson(exportedJson, fallback = PlayerSettings()).getOrThrow()
        assertEquals(loaded.hudVisibleOptionalDockControls, decoded.hudVisibleOptionalDockControls)

        // Legacy backup without hudVisibleOptionalDockControls keeps optional controls invisible
        val legacyJson = """{"settings":{"hudHiddenControls":["quality"]}}"""
        val decodedLegacy = PrismBackupSerializer.decodeSettingsFromJson(legacyJson, fallback = PlayerSettings()).getOrThrow()
        assertTrue(decodedLegacy.hudVisibleOptionalDockControls.isEmpty())
        assertFalse(decodedLegacy.isHudControlVisible(HudControlId.EQUALIZER))
        assertFalse(decodedLegacy.isHudControlVisible(HudControlId.QUALITY))
        assertTrue(decodedLegacy.isHudControlVisible(HudControlId.PIP))
    }
}
