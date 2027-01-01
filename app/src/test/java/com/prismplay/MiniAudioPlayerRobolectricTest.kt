package com.prismplay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.prismplay.player.AudioOnlyQuickControlsOverlay
import com.prismplay.player.PlaybackStats
import com.prismplay.player.PlayerUiState
import com.prismplay.player.QueueSourceType
import com.prismplay.player.RepeatOption
import com.prismplay.player.formatQuickSleepLabel
import com.prismplay.player.formatQuickSpeedLabel
import com.prismplay.player.nextQuickAudioSpeed
import com.prismplay.player.nextQuickRepeatOption
import com.prismplay.player.nextQuickSleepMinutes
import com.prismplay.ui.components.MiniAudioPlayerBar
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.viewmodel.shouldMinimizeToMiniAudio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class MiniAudioPlayerRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `shouldMinimizeToMiniAudio allows only playing non-live audio-only sessions without errors`() {
        val baseAudioPlaying = PlayerUiState(
            uri = "content://media/external/audio/media/42",
            title = "Midnight Jazz",
            isAudioOnlyMode = true,
            isPlaying = true,
            queueSourceType = QueueSourceType.SINGLE,
            errorMessage = null
        )

        assertTrue(shouldMinimizeToMiniAudio(baseAudioPlaying, isCasting = false))
        assertFalse(shouldMinimizeToMiniAudio(baseAudioPlaying.copy(isPlaying = false), isCasting = false))
        assertFalse(shouldMinimizeToMiniAudio(baseAudioPlaying.copy(isAudioOnlyMode = false), isCasting = false))
        assertFalse(shouldMinimizeToMiniAudio(baseAudioPlaying, isCasting = true))
        assertFalse(shouldMinimizeToMiniAudio(baseAudioPlaying.copy(queueSourceType = QueueSourceType.IPTV), isCasting = false))
        assertFalse(shouldMinimizeToMiniAudio(baseAudioPlaying.copy(errorMessage = "Decoder error"), isCasting = false))
        assertFalse(shouldMinimizeToMiniAudio(baseAudioPlaying.copy(uri = ""), isCasting = false))
    }

    @Test
    fun `quick audio control helpers cycle speed sleep repeat and format labels`() {
        assertEquals(1.25f, nextQuickAudioSpeed(1.0f), 0.001f)
        assertEquals(1.5f, nextQuickAudioSpeed(1.25f), 0.001f)
        assertEquals(2.0f, nextQuickAudioSpeed(1.5f), 0.001f)
        assertEquals(0.75f, nextQuickAudioSpeed(2.0f), 0.001f)
        assertEquals(1.0f, nextQuickAudioSpeed(0.75f), 0.001f)
        assertEquals(1.25f, nextQuickAudioSpeed(1.1f), 0.001f)

        assertEquals(15, nextQuickSleepMinutes(null))
        assertEquals(15, nextQuickSleepMinutes(0L))
        assertEquals(30, nextQuickSleepMinutes(15L * 60L))
        assertEquals(60, nextQuickSleepMinutes(25L * 60L))
        assertEquals(0, nextQuickSleepMinutes(45L * 60L))

        assertEquals(RepeatOption.ONE, nextQuickRepeatOption(RepeatOption.OFF))
        assertEquals(RepeatOption.ALL, nextQuickRepeatOption(RepeatOption.ONE))
        assertEquals(RepeatOption.OFF, nextQuickRepeatOption(RepeatOption.ALL))

        assertEquals("1x", formatQuickSpeedLabel(1.0f))
        assertEquals("1.25x", formatQuickSpeedLabel(1.25f))
        assertEquals("2x", formatQuickSpeedLabel(2.0f))

        assertEquals("Sleep", formatQuickSleepLabel(null))
        assertEquals("Sleep", formatQuickSleepLabel(0L))
        assertEquals("15m", formatQuickSleepLabel(15L * 60L))
        assertEquals("1m", formatQuickSleepLabel(10L))
    }

    @Test
    fun `MiniAudioPlayerBar portrait renders track info and handles all quick actions`() {
        var expanded = false
        var toggled = false
        var skipped = false
        var closed = false

        val state = PlayerUiState(
            uri = "https://example.com/audio/track.mp3",
            title = "Echoes of Rain",
            isStream = true,
            isAudioOnlyMode = true,
            isPlaying = true,
            currentPositionMs = 65_000L,
            durationMs = 190_000L,
            stats = PlaybackStats(audioFormat = "FLAC")
        )

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    MiniAudioPlayerBar(
                        visible = true,
                        playerState = state,
                        hasNext = true,
                        isLandscapeCompact = false,
                        bottomClearance = 80.dp,
                        onExpand = { expanded = true },
                        onPlayPause = { toggled = true },
                        onSkipNext = { skipped = true },
                        onClose = { closed = true },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }

        composeRule.onNodeWithTag("mini_audio_player_bar").assertIsDisplayed()
        composeRule.onNodeWithText("Echoes of Rain").assertIsDisplayed()
        composeRule.onNodeWithText("01:05 / 03:10").assertIsDisplayed()

        composeRule.onNodeWithTag("mini_audio_play_pause").performClick()
        assertTrue(toggled)

        composeRule.onNodeWithTag("mini_audio_next").performClick()
        assertTrue(skipped)

        composeRule.onNodeWithTag("mini_audio_close").performClick()
        assertTrue(closed)

        composeRule.onNodeWithTag("mini_audio_player_bar").performClick()
        assertTrue(expanded)
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-land")
    fun `MiniAudioPlayerBar landscape compact disables next when queue ends`() {
        val state = PlayerUiState(
            uri = "content://media/external/audio/media/7",
            title = "Night Drive Podcast",
            isAudioOnlyMode = true,
            isPlaying = false,
            currentPositionMs = 0L,
            durationMs = 0L,
            stats = PlaybackStats(audioFormat = "AAC")
        )

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    MiniAudioPlayerBar(
                        visible = true,
                        playerState = state,
                        hasNext = false,
                        isLandscapeCompact = true,
                        bottomClearance = 64.dp,
                        onExpand = {},
                        onPlayPause = {},
                        onSkipNext = {},
                        onClose = {},
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }

        composeRule.onNodeWithTag("mini_audio_player_bar").assertIsDisplayed()
        composeRule.onNodeWithText("Night Drive Podcast").assertIsDisplayed()
        composeRule.onNodeWithText("Audio • AAC").assertIsDisplayed()
        composeRule.onNodeWithTag("mini_audio_next").assertIsNotEnabled()
    }

    @Test
    fun `AudioOnlyQuickControlsOverlay displays all four chips and invokes callbacks`() {
        var speedClicked = false
        var sleepClicked = false
        var repeatClicked = false
        var minimizeClicked = false

        composeRule.setContent {
            ApexPlayerTheme {
                AudioOnlyQuickControlsOverlay(
                    visible = true,
                    rootTopLeftInWindow = Offset.Zero,
                    slotTopLeftInWindow = Offset(24f, 120f),
                    playbackSpeed = 1.25f,
                    sleepTimerRemainingSec = 15L * 60L,
                    repeatOption = RepeatOption.ONE,
                    onMeasuredSize = {},
                    onCycleSpeed = { speedClicked = true },
                    onCycleSleepTimer = { sleepClicked = true },
                    onCycleRepeat = { repeatClicked = true },
                    onMinimizeToMiniBar = { minimizeClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("audio_only_quick_controls").assertIsDisplayed()
        composeRule.onNodeWithText("1.25x").assertIsDisplayed()
        composeRule.onNodeWithText("15m").assertIsDisplayed()
        composeRule.onNodeWithText("1X").assertIsDisplayed()
        composeRule.onNodeWithText("Mini").assertIsDisplayed()

        composeRule.onNodeWithTag("audio_quick_speed").performClick()
        assertTrue(speedClicked)

        composeRule.onNodeWithTag("audio_quick_sleep").performClick()
        assertTrue(sleepClicked)

        composeRule.onNodeWithTag("audio_quick_repeat").performClick()
        assertTrue(repeatClicked)

        composeRule.onNodeWithTag("audio_quick_minimize").performClick()
        assertTrue(minimizeClicked)
    }

    @Test
    fun `MiniAudioPlayerBar animates smoothly in and out on visibility toggle`() {
        var visible by mutableStateOf(false)
        val state = PlayerUiState(
            uri = "content://media/external/audio/media/9",
            title = "Spring Slide Track",
            isAudioOnlyMode = true,
            isPlaying = true,
            currentPositionMs = 12_000L,
            durationMs = 120_000L,
            stats = PlaybackStats(audioFormat = "MP3")
        )

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    MiniAudioPlayerBar(
                        visible = visible,
                        playerState = state,
                        hasNext = true,
                        isLandscapeCompact = false,
                        bottomClearance = 80.dp,
                        onExpand = {},
                        onPlayPause = {},
                        onSkipNext = {},
                        onClose = { visible = false },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }

        composeRule.onNodeWithTag("mini_audio_player_bar").assertDoesNotExist()

        composeRule.runOnIdle { visible = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mini_audio_player_bar").assertIsDisplayed()

        composeRule.onNodeWithTag("mini_audio_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mini_audio_player_bar").assertDoesNotExist()
    }

    @Test
    fun `portrait standard audio-only mode keeps Mini button clear of right-edge volume gesture slider`() {
        composeRule.setContent {
            ApexPlayerTheme {
                var rootTopLeft by remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
                var quickSlot by remember { androidx.compose.runtime.mutableStateOf<Offset?>(null) }
                var quickSize by remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            rootTopLeft = coords.positionInWindow()
                        }
                ) {
                    com.prismplay.player.AudioOnlyPlayerBackdrop(
                        title = "audio:1000000018",
                        isPlaying = true,
                        audioFormat = "MP3 • 48kHz",
                        hasVideoTrack = false,
                        controlsVisible = true,
                        isLocked = false,
                        reserveReturnToVideoSlot = false,
                        reserveQuickControlsSlot = true,
                        quickControlsSize = quickSize,
                        onQuickControlsSlotPositioned = { quickSlot = it }
                    )
                    com.prismplay.player.PlayerGestureOverlay(
                        isLocked = false,
                        isPlaying = true,
                        currentPositionMs = 18_000L,
                        durationMs = 30_000L,
                        isTemporarySpeedActive = false,
                        temporarySpeedValue = 2.0f,
                        volumePercent = 0.4f,
                        brightnessPercent = 0.5f,
                        seekStepSec = 10,
                        enableBrightnessGesture = true,
                        enableVolumeGesture = true,
                        enableSeekGesture = true,
                        controlsVisible = true,
                        isAudioOnlyMode = true,
                        onToggleControls = {},
                        onDoubleTapSeek = {},
                        onDoubleTapPlayPause = {},
                        onTemporarySpeed = {},
                        onAdjustBrightness = {},
                        onAdjustVolume = {},
                        onSeekConfirm = {}
                    )
                    AudioOnlyQuickControlsOverlay(
                        visible = true,
                        rootTopLeftInWindow = rootTopLeft,
                        slotTopLeftInWindow = quickSlot,
                        playbackSpeed = 1.0f,
                        sleepTimerRemainingSec = null,
                        repeatOption = RepeatOption.OFF,
                        onMeasuredSize = { quickSize = it },
                        onCycleSpeed = {},
                        onCycleSleepTimer = {},
                        onCycleRepeat = {},
                        onMinimizeToMiniBar = {},
                        onOpenQueueHub = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val miniBounds = composeRule.onNodeWithTag("audio_quick_minimize")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        val volumeBounds = composeRule.onNodeWithTag("volume_edge_slider")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        assertFalse(
            "Expected Mini button ($miniBounds) not to overlap Volume slider ($volumeBounds)",
            miniBounds.overlaps(volumeBounds)
        )
    }

    @Test
    fun `MiniAudioPlayerBar toggles inline frosted details strip on thumbnail tap`() {
        var expanded = false
        val state = PlayerUiState(
            uri = "https://example.com/audio/session.flac",
            title = "Midnight Vinyl",
            isStream = true,
            isAudioOnlyMode = true,
            isPlaying = true,
            playbackSpeed = 1.25f,
            repeatOption = RepeatOption.ONE,
            currentPositionMs = 42_000L,
            durationMs = 240_000L,
            stats = PlaybackStats(audioFormat = "FLAC")
        )

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    MiniAudioPlayerBar(
                        visible = true,
                        playerState = state,
                        hasNext = true,
                        isLandscapeCompact = false,
                        bottomClearance = 80.dp,
                        onExpand = { expanded = true },
                        onPlayPause = {},
                        onSkipNext = {},
                        onClose = {},
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }

        composeRule.onNodeWithTag("mini_audio_details_panel", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("mini_audio_details_toggle").performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithTag("mini_audio_details_panel", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("FLAC", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("1.25x", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("STREAM", useUnmergedTree = true).assertIsDisplayed()
        assertFalse(expanded)

        composeRule.onNodeWithTag("mini_audio_expand_button").performClick()
        assertTrue(expanded)
    }

    @Test
    fun `AudioOnlyQuickControlsOverlay reveals audio specs panel on Info chip tap`() {
        composeRule.setContent {
            ApexPlayerTheme {
                AudioOnlyQuickControlsOverlay(
                    visible = true,
                    rootTopLeftInWindow = Offset.Zero,
                    slotTopLeftInWindow = Offset(24f, 120f),
                    playbackSpeed = 1.5f,
                    sleepTimerRemainingSec = 30L * 60L,
                    repeatOption = RepeatOption.ALL,
                    onMeasuredSize = {},
                    onCycleSpeed = {},
                    onCycleSleepTimer = {},
                    onCycleRepeat = {},
                    onMinimizeToMiniBar = {},
                    audioDetails = com.prismplay.player.AudioTrackQuickDetails(
                        audioFormat = "FLAC",
                        audioCodec = "flac",
                        audioBitrateKbps = 920,
                        audioSampleRateHz = 48000,
                        audioChannelConfig = "Stereo",
                        isStream = true,
                        durationMs = 215_000L
                    )
                )
            }
        }

        composeRule.onNodeWithTag("audio_quick_details_panel").assertDoesNotExist()
        composeRule.onNodeWithTag("audio_quick_details_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_quick_details_panel").assertIsDisplayed()
        composeRule.onNodeWithText("920 kbps").assertIsDisplayed()
        composeRule.onNodeWithText("48 kHz").assertIsDisplayed()
        composeRule.onNodeWithText("Stereo").assertIsDisplayed()
        composeRule.onNodeWithText("Stream").assertIsDisplayed()

        composeRule.onNodeWithTag("audio_quick_details_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_quick_details_panel").assertDoesNotExist()
    }
}
