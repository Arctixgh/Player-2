package com.prismplay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.iptv.IptvPlayerSessionState
import com.prismplay.player.AudioOnlyPlayerBackdrop
import com.prismplay.player.AudioOnlyReturnToVideoOverlay
import com.prismplay.player.PlaybackStats
import com.prismplay.player.PlayerControlsOverlay
import com.prismplay.player.PlayerGestureOverlay
import com.prismplay.player.PlayerUiState
import com.prismplay.player.QueueSourceType
import com.prismplay.ui.theme.ApexPlayerTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioOnlyReturnToVideoRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Composable
    private fun AudioOnlyLayeredStage(
        width: Dp,
        height: Dp,
        initialAudioOnly: Boolean = true,
        initialControlsVisible: Boolean = true,
        initialLocked: Boolean = false,
        hasVideoTrack: Boolean = true,
        isIptvLiveSession: Boolean = true,
        onAudioOnlyChanged: (Boolean) -> Unit = {}
    ) {
        var isAudioOnly by remember { mutableStateOf(initialAudioOnly) }
        var controlsVisible by remember { mutableStateOf(initialControlsVisible) }
        var isLocked by remember { mutableStateOf(initialLocked) }
        var rootTopLeftInWindow by remember { mutableStateOf(Offset.Zero) }
        var slotTopLeftInWindow by remember { mutableStateOf<Offset?>(null) }
        var buttonSize by remember { mutableStateOf(IntSize.Zero) }

        val uiState = PlayerUiState(
            uri = "https://example.com/live/stream.m3u8",
            title = "Nickelodeon Toons LatAm (720p)",
            isPlaying = true,
            isLiveStream = isIptvLiveSession,
            queueSourceType = if (isIptvLiveSession) QueueSourceType.IPTV else QueueSourceType.SINGLE,
            hasVideoTrack = hasVideoTrack,
            isAudioOnlyMode = isAudioOnly,
            isLocked = isLocked,
            currentPositionMs = 7_000L,
            durationMs = 25_000L,
            stats = PlaybackStats(audioFormat = "AAC • 48kHz")
        )

        ApexPlayerTheme {
            Box(
                modifier = Modifier
                    .size(width = width, height = height)
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            rootTopLeftInWindow = coords.positionInWindow()
                        }
                    }
            ) {
                if (isAudioOnly) {
                    AudioOnlyPlayerBackdrop(
                        title = uiState.title,
                        isPlaying = uiState.isPlaying,
                        audioFormat = uiState.stats.audioFormat,
                        hasVideoTrack = uiState.hasVideoTrack,
                        controlsVisible = controlsVisible,
                        isLocked = uiState.isLocked,
                        isIptvLiveSession = isIptvLiveSession,
                        reserveReturnToVideoSlot = uiState.hasVideoTrack && !uiState.isLocked,
                        returnToVideoButtonSize = buttonSize,
                        onReturnToVideoSlotPositioned = { pos -> slotTopLeftInWindow = pos }
                    )
                }

                PlayerGestureOverlay(
                    isLocked = uiState.isLocked,
                    isPlaying = uiState.isPlaying,
                    currentPositionMs = uiState.currentPositionMs,
                    durationMs = uiState.durationMs,
                    isTemporarySpeedActive = false,
                    temporarySpeedValue = 2.0f,
                    volumePercent = 0.23f,
                    brightnessPercent = 0.5f,
                    seekStepSec = 10,
                    enableBrightnessGesture = true,
                    enableVolumeGesture = true,
                    enableSeekGesture = true,
                    controlsVisible = controlsVisible,
                    isAudioOnlyMode = uiState.isAudioOnlyMode,
                    onToggleControls = { controlsVisible = !controlsVisible },
                    onDoubleTapSeek = {},
                    onDoubleTapPlayPause = {},
                    onTemporarySpeed = {},
                    onAdjustBrightness = {},
                    onAdjustVolume = {},
                    onSeekConfirm = {}
                )

                PlayerControlsOverlay(
                    visible = controlsVisible,
                    state = uiState,
                    isLandscape = width > height,
                    seekStepSec = 10,
                    onBack = {},
                    onPlayPause = {},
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
                    iptvSessionState = if (isIptvLiveSession) {
                        val ch = IptvChannelEntity(
                            playlistId = 1L,
                            channelKey = "nick_toons_latam",
                            name = "Nickelodeon Toons LatAm (720p)",
                            streamUrl = "https://example.com/live/stream.m3u8",
                            orderIndex = 295
                        )
                        IptvPlayerSessionState(
                            isActive = true,
                            playlistId = 1L,
                            channels = listOf(ch),
                            currentIndex = 0,
                            currentChannel = ch
                        )
                    } else {
                        IptvPlayerSessionState()
                    }
                )

                AudioOnlyReturnToVideoOverlay(
                    visible = isAudioOnly && uiState.hasVideoTrack && !uiState.isLocked,
                    rootTopLeftInWindow = rootTopLeftInWindow,
                    slotTopLeftInWindow = slotTopLeftInWindow,
                    onMeasuredSize = { buttonSize = it },
                    onSwitchToVideo = {
                        isAudioOnly = false
                        onAudioOnlyChanged(false)
                    }
                )
            }
        }
    }

    @Test
    fun `clicking Return to Video in portrait with HUD controls visible converts back to video`() {
        var audioOnlyState = true
        composeRule.setContent {
            AudioOnlyLayeredStage(
                width = 400.dp,
                height = 840.dp,
                initialControlsVisible = true,
                isIptvLiveSession = true,
                onAudioOnlyChanged = { audioOnlyState = it }
            )
        }

        composeRule.waitForIdle()
        val button = composeRule.onNodeWithTag("audio_only_return_to_video_button")
        button.assertIsDisplayed()
        composeRule.onNodeWithText("Return to Video").assertIsDisplayed()

        // Ensure button does not overlap transport play/pause or IPTV bottom bar
        val buttonBounds = button.fetchSemanticsNode().boundsInRoot
        val playPauseBounds = composeRule.onNodeWithTag("player_play_pause_button")
            .fetchSemanticsNode().boundsInRoot
        val zapperBounds = composeRule.onNodeWithTag("player_iptv_zapper_bar")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected Return to Video (${buttonBounds.bottom}) above transport controls (${playPauseBounds.top})",
            buttonBounds.bottom <= playPauseBounds.top + 1f
        )
        assertTrue(
            "Expected transport controls (${playPauseBounds.bottom}) above zapper bar (${zapperBounds.top})",
            playPauseBounds.bottom <= zapperBounds.top + 1f
        )

        button.performClick()
        composeRule.waitForIdle()

        assertFalse(audioOnlyState)
        composeRule.onNodeWithTag("audio_only_return_to_video_button").assertDoesNotExist()
        composeRule.onNodeWithTag("audio_only_backdrop").assertDoesNotExist()
    }

    @Test
    fun `clicking Return to Video when HUD controls are hidden is not swallowed by gesture overlay`() {
        var audioOnlyState = true
        composeRule.setContent {
            AudioOnlyLayeredStage(
                width = 400.dp,
                height = 840.dp,
                initialControlsVisible = false,
                isIptvLiveSession = false,
                onAudioOnlyChanged = { audioOnlyState = it }
            )
        }

        composeRule.waitForIdle()
        val button = composeRule.onNodeWithTag("audio_only_return_to_video_button")
        button.assertIsDisplayed()
        button.performClick()
        composeRule.waitForIdle()

        assertFalse(audioOnlyState)
        composeRule.onNodeWithTag("audio_only_backdrop").assertDoesNotExist()
    }

    @Test
    fun `clicking Return to Video in compact landscape with HUD visible works without overlap`() {
        var audioOnlyState = true
        composeRule.setContent {
            AudioOnlyLayeredStage(
                width = 820.dp,
                height = 380.dp,
                initialControlsVisible = true,
                isIptvLiveSession = true,
                onAudioOnlyChanged = { audioOnlyState = it }
            )
        }

        composeRule.waitForIdle()
        val button = composeRule.onNodeWithTag("audio_only_return_to_video_button")
        button.assertIsDisplayed()

        val buttonBounds = button.fetchSemanticsNode().boundsInRoot
        val playPauseBounds = composeRule.onNodeWithTag("player_play_pause_button")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected compact landscape Return to Video (${buttonBounds.bottom}) above transport controls (${playPauseBounds.top})",
            buttonBounds.bottom <= playPauseBounds.top + 1f
        )

        button.performClick()
        composeRule.waitForIdle()

        assertFalse(audioOnlyState)
        composeRule.onNodeWithTag("audio_only_return_to_video_button").assertDoesNotExist()
    }

    @Test
    fun `Return to Video is hidden when screen is locked or media has no video track`() {
        composeRule.setContent {
            AudioOnlyLayeredStage(
                width = 400.dp,
                height = 840.dp,
                initialControlsVisible = true,
                initialLocked = true,
                hasVideoTrack = true
            )
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_only_backdrop").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_only_return_to_video_button").assertDoesNotExist()
    }

    @Test
    fun `Return to Video is hidden when media is audio-only without video tracks`() {
        composeRule.setContent {
            AudioOnlyLayeredStage(
                width = 400.dp,
                height = 840.dp,
                initialControlsVisible = false,
                hasVideoTrack = false
            )
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("audio_only_backdrop").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_only_return_to_video_button").assertDoesNotExist()
    }

}
