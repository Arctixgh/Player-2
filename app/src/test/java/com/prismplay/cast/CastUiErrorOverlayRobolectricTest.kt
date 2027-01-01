package com.prismplay.cast

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.prismplay.player.PlayerControlsOverlay
import com.prismplay.player.PlayerUiState
import com.prismplay.ui.theme.ApexPlayerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class CastUiErrorOverlayRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `cast error hides center transport controls to prevent overlap and invokes Resume Local`() {
        var dismissErrorCalls by mutableIntStateOf(0)
        var resumeLocalCalls by mutableIntStateOf(0)

        val errorCastState = CastPlaybackUiState(
            connectionState = CastConnectionState.ERROR,
            activeDevice = null,
            castMediaTitle = "SONY YAY",
            errorMessage = "TV Error 714: Illegal mime type"
        )

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    ActiveCastSurfaceOverlay(
                        castState = errorCastState,
                        controlsVisible = true,
                        isLocked = false,
                        onOpenDevicePicker = {},
                        onDisconnect = {},
                        onDismissError = { dismissErrorCalls++ },
                        onResumeLocal = { resumeLocalCalls++ }
                    )
                    PlayerControlsOverlay(
                        visible = true,
                        state = PlayerUiState(
                            uri = "https://example.com/sony_yay/manifest.mpd",
                            title = "SONY YAY",
                            isPlaying = false,
                            hasVideoTrack = true
                        ),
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
                        onOpenSubtitleSheet = {},
                        onOpenQualitySheet = {},
                        onOpenSpeedSheet = {},
                        onOpenDisplaySheet = {},
                        onOpenToolsSheet = {},
                        onOpenOptionsSheet = {},
                        onOpenGuideSheet = {},
                        onEnterPiP = {},
                        onUserInteraction = {},
                        castState = errorCastState
                    )
                }
            }
        }

        composeRule.waitForIdle()

        composeRule.onNodeWithTag("active_cast_hero_card").assertIsDisplayed()
        composeRule.onNodeWithTag("cast_overlay_disconnect_button")
            .assertIsDisplayed()
            .assertTextContains("Resume Local")

        composeRule.onNodeWithTag("player_play_pause_button").assertDoesNotExist()
        composeRule.onNodeWithTag("player_rewind_button").assertDoesNotExist()
        composeRule.onNodeWithTag("player_forward_button").assertDoesNotExist()

        composeRule.onNodeWithTag("cast_overlay_disconnect_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, dismissErrorCalls)
        assertEquals(1, resumeLocalCalls)
    }
}
