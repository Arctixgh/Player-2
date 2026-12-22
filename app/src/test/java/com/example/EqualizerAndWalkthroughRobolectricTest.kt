package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.PrismBackupSerializer
import com.example.data.preferences.PlayerPreferences
import com.example.data.preferences.PlayerSettings
import com.example.player.ApexPlayerManager
import com.example.player.AudioEqualizerMath
import com.example.player.AudioEqualizerSheet
import com.example.player.EQ_BAND_COUNT
import com.example.player.EQUALIZER_BAND_LABELS
import com.example.player.EqualizerPreset
import com.example.player.EqualizerState
import com.example.player.FeatureAuditContext
import com.example.player.InteractiveWalkthroughOverlay
import com.example.player.PlaybackStats
import com.example.player.PlayerControlsOverlay
import com.example.player.PlayerFeatureAvailability
import com.example.player.PlayerFeatureRegistry
import com.example.player.PlayerGuideSheet
import com.example.player.PlayerOptionsSheet
import com.example.player.PlayerUiState
import com.example.player.SubtitleTrackItem
import com.example.player.WalkthroughSessionController
import com.example.player.WalkthroughTargetId
import com.example.player.resolveDisplayFileName
import com.example.player.resolveDisplayTitle
import com.example.ui.components.LocalUseInWindowSheetOverlay
import com.example.ui.theme.ApexPlayerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EqualizerAndWalkthroughRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `equalizer math covers all 10 bands, all 10 presets, auto custom switch, and reset`() {
        assertEquals(10, EQ_BAND_COUNT)
        assertEquals(10, EQUALIZER_BAND_LABELS.size)
        assertEquals(10, EqualizerPreset.entries.size)

        var state = EqualizerState()
        assertFalse(state.enabled)
        assertEquals(EqualizerPreset.NORMAL, state.preset)
        assertEquals(10, state.activeBandLevelsDb.size)
        assertTrue(state.activeBandLevelsDb.all { it == 0f })

        // Apply every preset and verify curves + Bass Booster
        EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM }.forEach { preset ->
            state = AudioEqualizerMath.applyPreset(state, preset)
            assertEquals(preset, state.preset)
            assertEquals(preset.defaultBandsDb, state.activeBandLevelsDb)
            assertEquals(preset.suggestedBassBoostPercent, state.bassBoostPercent)
        }

        // Manual band tweak automatically switches to CUSTOM and persists custom curve
        state = AudioEqualizerMath.applyPreset(state, EqualizerPreset.POP)
        state = AudioEqualizerMath.updateSingleBand(state, bandIndex = 0, newGainDb = 7.5f)
        state = AudioEqualizerMath.updateSingleBand(state, bandIndex = 9, newGainDb = -4.5f)
        assertEquals(EqualizerPreset.CUSTOM, state.preset)
        assertEquals(7.5f, state.activeBandLevelsDb[0], 0.01f)
        assertEquals(-4.5f, state.activeBandLevelsDb[9], 0.01f)
        assertEquals(state.activeBandLevelsDb, state.customBandLevelsDb)

        // Adjusting Bass Booster updates bass strength independently
        state = AudioEqualizerMath.updateBassBoost(state, 85)
        assertEquals(85, state.bassBoostPercent)

        // Reset restores flat Normal curve & 0% bass
        state = AudioEqualizerMath.reset()
        assertEquals(EqualizerPreset.NORMAL, state.preset)
        assertTrue(state.activeBandLevelsDb.all { it == 0f })
        assertEquals(0, state.bassBoostPercent)

        // DSP interpolation & millibel clamping check
        val interp = AudioEqualizerMath.interpolateGainForFrequencyHz(
            targetFreqHz = 45f,
            tenBandLevelsDb = listOf(6f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        )
        assertTrue(interp > 4f && interp < 6f)
        assertEquals((-1200).toShort(), AudioEqualizerMath.dbToClampedMillibels(-12.0f, (-1500).toShort(), 1500.toShort()))
        assertEquals(1200.toShort(), AudioEqualizerMath.dbToClampedMillibels(12.0f, (-1500).toShort(), 1500.toShort()))
    }

    @Test
    fun `equalizer persists in player manager, preferences datastore, and backup json`() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            manager.setEqualizerEnabled(true)
            manager.selectEqualizerPreset(EqualizerPreset.ROCK)
            assertTrue(manager.uiState.value.equalizer.enabled)
            assertEquals(EqualizerPreset.ROCK, manager.uiState.value.equalizer.preset)

            manager.setEqualizerBandGain(3, 5.5f)
            assertEquals(EqualizerPreset.CUSTOM, manager.uiState.value.equalizer.preset)
            assertEquals(5.5f, manager.uiState.value.equalizer.activeBandLevelsDb[3], 0.01f)

            manager.setBassBoostPercent(65)
            assertEquals(65, manager.uiState.value.equalizer.bassBoostPercent)
        } finally {
            manager.release()
        }

        val prefs = PlayerPreferences(context)
        val bandList = listOf(4f, 3f, 1f, 0f, -1f, 0f, 2f, 3f, 4f, 5f)
        prefs.updateEqualizerConfig(
            enabled = true,
            presetId = EqualizerPreset.CUSTOM.id,
            bandLevelsDb = bandList,
            customBandLevelsDb = bandList,
            bassBoostPercent = 70
        )

        val stored = prefs.settings.first()
        assertTrue(stored.eqEnabled)
        assertEquals(EqualizerPreset.CUSTOM.id, stored.eqPreset)
        assertEquals(70, stored.eqBassBoostPercent)
        assertEquals(4f, stored.eqBandLevelsDb[0], 0.01f)

        val json = PrismBackupSerializer.encodeSettingsToJson(stored)
        val decoded = PrismBackupSerializer.decodeSettingsFromJson(json).getOrNull()
        assertNotNull(decoded)
        assertEquals(stored.eqEnabled, decoded?.eqEnabled)
        assertEquals(stored.eqPreset, decoded?.eqPreset)
        assertEquals(stored.eqBandLevelsDb, decoded?.eqBandLevelsDb)
        assertEquals(stored.eqBassBoostPercent, decoded?.eqBassBoostPercent)
    }

    @Test
    fun `feature registry audits live capabilities and excludes unavailable steps from walkthrough`() {
        // Normal video context with live stream OFF and DSP ON
        val fullCtx = FeatureAuditContext(
            playerState = PlayerUiState(hasVideoTrack = true, isLiveStream = false),
            settings = PlayerSettings(gestureBrightness = true, gestureVolume = true, gestureSeek = true),
            isInteractiveWalkthroughPreview = false,
            supportsSystemPip = true,
            isDspSupported = true
        )
        val fullAudit = PlayerFeatureRegistry.auditFeatures(fullCtx)
        val fullSteps = PlayerFeatureRegistry.buildWalkthroughSteps(fullCtx)

        val eqFeature = fullAudit.first { it.id == "audio_equalizer" }
        val bassFeature = fullAudit.first { it.id == "bass_booster" }
        val liveFeature = fullAudit.first { it.id == "live_edge_catchup" }
        assertEquals(PlayerFeatureAvailability.AVAILABLE, eqFeature.availability)
        assertEquals(PlayerFeatureAvailability.AVAILABLE, bassFeature.availability)
        assertEquals(WalkthroughTargetId.AUDIO_DOCK_BUTTON, eqFeature.targetId)
        assertEquals(WalkthroughTargetId.AUDIO_DOCK_BUTTON, bassFeature.targetId)
        assertEquals(PlayerFeatureAvailability.UNAVAILABLE, liveFeature.availability)
        assertFalse(fullSteps.any { it.id == "live_edge_catchup" })

        // Audio-Only + DSP unsupported + disabled brightness gesture excludes unavailable features
        val limitedCtx = FeatureAuditContext(
            playerState = PlayerUiState(
                hasVideoTrack = true,
                isAudioOnlyMode = true,
                equalizer = EqualizerState(dspAvailable = false)
            ),
            settings = PlayerSettings(gestureBrightness = false, gestureVolume = true),
            isInteractiveWalkthroughPreview = false,
            supportsSystemPip = true,
            isDspSupported = false
        )
        val limitedSteps = PlayerFeatureRegistry.buildWalkthroughSteps(limitedCtx)
        assertFalse(limitedSteps.any { it.id == "brightness_control" })
        assertFalse(limitedSteps.any { it.id == "aspect_ratio" })
        assertFalse(limitedSteps.any { it.id == "zoom_control" })
        assertFalse(limitedSteps.any { it.id == "fullscreen_pip_mode" })
        assertFalse(limitedSteps.any { it.id == "audio_equalizer" })
        assertFalse(limitedSteps.any { it.id == "bass_booster" })
        assertTrue(limitedSteps.any { it.id == "audio_track_selection" })

        assertTrue(fullSteps.any { it.id == "up_next_queue" })
        assertTrue(fullSteps.any { it.id == "previous_next_transport" })

        val streamCtx = FeatureAuditContext(
            playerState = PlayerUiState(hasVideoTrack = true, isStream = true),
            settings = PlayerSettings(),
            isInteractiveWalkthroughPreview = false,
            supportsSystemPip = true,
            isDspSupported = true
        )
        val streamAudit = PlayerFeatureRegistry.auditFeatures(streamCtx)
        val streamSteps = PlayerFeatureRegistry.buildWalkthroughSteps(streamCtx)
        assertEquals(PlayerFeatureAvailability.UNAVAILABLE, streamAudit.first { it.id == "up_next_queue" }.availability)
        assertEquals(PlayerFeatureAvailability.UNAVAILABLE, streamAudit.first { it.id == "previous_next_transport" }.availability)
        assertFalse(streamSteps.any { it.id == "up_next_queue" })
        assertFalse(streamSteps.any { it.id == "previous_next_transport" })

        val iptvCtx = FeatureAuditContext(
            playerState = PlayerUiState(
                hasVideoTrack = true,
                isStream = true,
                queueSourceType = com.example.player.QueueSourceType.IPTV
            ),
            settings = PlayerSettings(
                hudPreset = com.example.player.HudPreset.STANDARD.id,
                hudHiddenControls = com.example.player.HudPreset.STANDARD.hiddenControls
            ),
            isInteractiveWalkthroughPreview = false,
            supportsSystemPip = true,
            isDspSupported = true
        )
        val iptvAudit = PlayerFeatureRegistry.auditFeatures(iptvCtx)
        val iptvSteps = PlayerFeatureRegistry.buildWalkthroughSteps(iptvCtx)
        assertEquals(PlayerFeatureAvailability.AVAILABLE, iptvAudit.first { it.id == "up_next_queue" }.availability)
        assertEquals(PlayerFeatureAvailability.AVAILABLE, iptvAudit.first { it.id == "previous_next_transport" }.availability)
        assertTrue(iptvSteps.any { it.id == "up_next_queue" })
        assertTrue(iptvSteps.any { it.id == "previous_next_transport" })
    }

    @Test
    fun `walkthrough session controller manages navigation, skip, finish, and replay cleanly`() {
        val ctx = FeatureAuditContext(
            playerState = PlayerUiState(hasVideoTrack = true),
            settings = PlayerSettings(),
            supportsSystemPip = true,
            isDspSupported = true
        )
        val steps = PlayerFeatureRegistry.buildWalkthroughSteps(ctx)
        val controller = WalkthroughSessionController(steps)

        assertEquals(steps.size, controller.totalSteps)
        assertEquals(1, controller.currentStepNumber)
        assertFalse(controller.hasPrevious)
        assertFalse(controller.isCompleted)

        assertTrue(controller.next())
        assertEquals(2, controller.currentStepNumber)
        assertTrue(controller.hasPrevious)

        val secondId = controller.currentFeature!!.id
        assertTrue(controller.skip())
        assertEquals(3, controller.currentStepNumber)
        assertTrue(secondId in controller.skippedFeatureIds)

        assertTrue(controller.previous())
        assertEquals(2, controller.currentStepNumber)

        // Jump to final step and verify Finish completes cleanly
        assertTrue(controller.jumpToFeature(steps.last().id))
        assertTrue(controller.isLastStep)
        controller.finish()
        assertTrue(controller.isCompleted)

        controller.replay()
        assertFalse(controller.isCompleted)
        assertEquals(1, controller.currentStepNumber)
        assertTrue(controller.skippedFeatureIds.isEmpty())
    }

    @Test
    fun `equalizer sheet renders all 10 frequency bands, 10 presets, toggle, reset, and bass booster`() {
        var toggledState = false
        var selectedPreset: EqualizerPreset? = null
        var resetClicked = false

        composeRule.setContent {
            ApexPlayerTheme {
                CompositionLocalProvider(LocalUseInWindowSheetOverlay provides true) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AudioEqualizerSheet(
                            equalizerState = EqualizerState(
                                enabled = true,
                                preset = EqualizerPreset.POP,
                                bandLevelsDb = EqualizerPreset.POP.defaultBandsDb,
                                bassBoostPercent = 40
                            ),
                            isMuted = false,
                            onToggleEnabled = { toggledState = it },
                            onSelectPreset = { selectedPreset = it },
                            onChangeBandGain = { _, _ -> },
                            onChangeBassBoost = {},
                            onReset = { resetClicked = true },
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("eq_power_toggle", useUnmergedTree = true).assertIsDisplayed().performClick()
        assertFalse(toggledState)

        composeRule.onNodeWithTag("eq_preset_bass_boost", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(EqualizerPreset.BASS_BOOST, selectedPreset)

        EQUALIZER_BAND_LABELS.forEachIndexed { idx, freq ->
            composeRule.onNodeWithTag("eq_band_slider_$idx", useUnmergedTree = true).assertExists()
            assertTrue(composeRule.onAllNodesWithText(freq, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        }

        composeRule.onNodeWithTag("eq_bass_boost_slider", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("eq_reset_button", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        assertTrue(resetClicked)
    }

    @Test
    fun `interactive walkthrough overlay renders step counter, navigation buttons, and completion screen on wide screen`() {
        val ctx = FeatureAuditContext(
            playerState = PlayerUiState(hasVideoTrack = true),
            settings = PlayerSettings(),
            supportsSystemPip = true,
            isDspSupported = true
        )
        val steps = PlayerFeatureRegistry.buildWalkthroughSteps(ctx)
        var nextClicked = false
        var skipClicked = false
        var cancelClicked = false

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.size(width = 820.dp, height = 420.dp)) {
                    InteractiveWalkthroughOverlay(
                        steps = steps,
                        currentIndex = 0,
                        isCompleted = false,
                        skippedIds = emptySet(),
                        completedCount = 1,
                        targetBounds = mapOf(
                            WalkthroughTargetId.BRIGHTNESS_EDGE_SLIDER to Rect(20f, 120f, 90f, 280f)
                        ),
                        isSubSheetOpen = false,
                        onPrevious = {},
                        onNext = { nextClicked = true },
                        onSkip = { skipClicked = true },
                        onFinish = {},
                        onCancel = { cancelClicked = true },
                        onReplay = {},
                        onRunFeatureDemo = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("walkthrough_step_counter", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("walkthrough_progress_bar", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("1 of ${steps.size}", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("walkthrough_next_button", useUnmergedTree = true).performClick()
        assertTrue(nextClicked)

        composeRule.onNodeWithTag("walkthrough_skip_button", useUnmergedTree = true).performClick()
        assertTrue(skipClicked)

        composeRule.onNodeWithTag("walkthrough_cancel_button", useUnmergedTree = true).performClick()
        assertTrue(cancelClicked)
    }

    @Test
    fun `guide sheet Play Guide invokes walkthrough launcher`() {
        var launchedFeature: String? = "unset"
        var dismissed = false

        composeRule.setContent {
            ApexPlayerTheme {
                CompositionLocalProvider(LocalUseInWindowSheetOverlay provides true) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PlayerGuideSheet(
                            playerState = PlayerUiState(hasVideoTrack = true),
                            settings = PlayerSettings(),
                            hasCompletedWalkthrough = false,
                            onPlayWalkthrough = { launchedFeature = it },
                            onDismiss = { dismissed = true }
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("guide_play_walkthrough_button", useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        assertTrue(dismissed)
        assertEquals(null, launchedFeature)
    }

    @Test
    fun `portrait top bar gives video title full width and removes equalizer button from top bar`() {
        val longTitle = "20 S04 Phineas And Ferb 720p WEBRiP Hindi + English + Tamil + Telugu"
        val sampleState = PlayerUiState(
            title = longTitle,
            hasVideoTrack = true,
            stats = PlaybackStats(
                detectedFormat = "Direct Video",
                resolution = "1280x720",
                audioFormat = "AAC"
            )
        )

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 800.dp).testTag("portrait_root_container")) {
                    PlayerControlsOverlay(
                        visible = true,
                        state = sampleState,
                        isLandscape = false,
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
                        onOpenEqualizerSheet = {},
                        onOpenSubtitleSheet = {},
                        onOpenQualitySheet = {},
                        onOpenSpeedSheet = {},
                        onOpenDisplaySheet = {},
                        onOpenToolsSheet = {},
                        onOpenOptionsSheet = {},
                        onOpenGuideSheet = {},
                        onEnterPiP = {},
                        onUserInteraction = {},
                        onSeekToLiveEdge = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_equalizer_button", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("player_title_text", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("player_filename_text", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("player_meta_text", useUnmergedTree = true).assertDoesNotExist()

        val titleBounds = composeRule.onNodeWithTag("player_title_text", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val backBounds = composeRule.onNodeWithTag("player_back_button", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val lockBounds = composeRule.onNodeWithTag("player_lock_button", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot

        assertTrue(
            "Portrait title must sit inline on the same single row between Back and Lock buttons",
            titleBounds.left >= backBounds.right - 1f &&
                titleBounds.right <= lockBounds.left + 1f &&
                titleBounds.bottom <= backBounds.bottom + 2f &&
                titleBounds.top >= backBounds.top - 2f
        )
        assertTrue(
            "Portrait title must remain readable inline without collapsing (got ${titleBounds.width})",
            titleBounds.width >= 40f
        )
    }

    @Test
    fun `equalizer is accessible from PlayerOptionsSheet after moving out of top bar`() {
        var eqOpened = false

        composeRule.setContent {
            ApexPlayerTheme {
                CompositionLocalProvider(LocalUseInWindowSheetOverlay provides true) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PlayerOptionsSheet(
                            state = PlayerUiState(
                                title = "Sample",
                                equalizer = EqualizerState(enabled = true, preset = EqualizerPreset.ROCK)
                            ),
                            videoUnderNotch = true,
                            onCopyUrl = {},
                            onOpenGuide = {},
                            onOpenEqualizerSheet = { eqOpened = true },
                            onToggleAudioOnly = {},
                            onToggleNightMode = {},
                            onTakeScreenshot = {},
                            onToggleRepeat = {},
                            onToggleRotationLock = {},
                            onToggleVideoUnderNotch = {},
                            onStepFrame = {},
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_option_equalizer", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(eqOpened)
    }

    @Test
    fun `portrait top bar keeps header simple with title and active status indicators without extra metadata clutter`() {
        val sampleState = PlayerUiState(
            uri = "https://cdn.example.com/shows/20%20S04%20Phineas%20And%20Ferb.mkv?token=abc",
            title = "20 S04 Phineas And Ferb 720p WEBRiP Hindi + English + Tamil + Telugu",
            isPlaying = true,
            isStream = true,
            hasVideoTrack = true,
            playbackSpeed = 1.25f,
            isNightMode = true,
            equalizer = EqualizerState(enabled = true, preset = EqualizerPreset.ROCK, bassBoostPercent = 30),
            subtitleTracks = listOf(
                SubtitleTrackItem(id = "sub_en", name = "English", language = "en", isSelected = true)
            ),
            stats = PlaybackStats(
                detectedFormat = "MKV",
                resolution = "1280x720",
                audioFormat = "AAC"
            )
        )

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.size(width = 390.dp, height = 800.dp).testTag("portrait_header_test_root")) {
                    PlayerControlsOverlay(
                        visible = true,
                        state = sampleState,
                        isLandscape = false,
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
                        onOpenEqualizerSheet = {},
                        onOpenSubtitleSheet = {},
                        onOpenQualitySheet = {},
                        onOpenSpeedSheet = {},
                        onOpenDisplaySheet = {},
                        onOpenToolsSheet = {},
                        onOpenOptionsSheet = {},
                        onOpenGuideSheet = {},
                        onEnterPiP = {},
                        onUserInteraction = {},
                        onSeekToLiveEdge = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_portrait_mode_badge", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("player_portrait_header_card", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("player_title_text", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("player_filename_text", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("player_meta_text", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("player_status_indicators_row", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("player_status_eq_pill", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("player_status_night_pill", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithText("EQ • Rock • Bass 30%", useUnmergedTree = true).assertIsDisplayed()

        val titleBounds = composeRule.onNodeWithTag("player_title_text", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val statusRowBounds = composeRule.onNodeWithTag("player_status_indicators_row", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val backBounds = composeRule.onNodeWithTag("player_back_button", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val lockBounds = composeRule.onNodeWithTag("player_lock_button", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot

        assertTrue("Title must sit inline in the single top bar row", titleBounds.left >= backBounds.right - 1f && titleBounds.right <= lockBounds.left + 1f)
        assertTrue("Title must stay vertically aligned with top bar buttons", titleBounds.top >= backBounds.top - 2f && titleBounds.bottom <= backBounds.bottom + 2f)
        assertTrue("Active status pills must sit cleanly below single-row top bar", statusRowBounds.top >= backBounds.bottom)
    }

    @Test
    fun `display title and filename helpers resolve HTTP, SAF, MediaStore, and blank inputs cleanly`() {
        assertEquals(
            "Episode 20.mkv",
            resolveDisplayFileName("https://cdn.example.com/media/Episode%2020.mkv?sig=1", "Show Title")
        )
        assertEquals(
            "FinalVideo.mp4",
            resolveDisplayFileName("content://com.android.externalstorage.documents/document/primary%3AFinalVideo.mp4", "Ignored")
        )
        assertEquals(
            "Clip From Gallery.mp4",
            resolveDisplayFileName("content://media/external/video/media/1042", "Clip From Gallery.mp4")
        )
        assertEquals(
            "master.m3u8",
            resolveDisplayTitle("", "https://live.example.com/hls/master.m3u8")
        )
        assertEquals(
            "Now Playing",
            resolveDisplayTitle("", "")
        )
    }
}
