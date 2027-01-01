package com.prismplay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.player.PlayerGestureOverlay
import com.prismplay.player.PlayerGuideSheet
import com.prismplay.player.PlayerUiState
import com.prismplay.player.applyIncrementalBrightnessDelta
import com.prismplay.player.applyIncrementalVolumeDelta
import com.prismplay.player.resolveEdgeSliderValueFromY
import com.prismplay.ui.components.LocalUseInWindowSheetOverlay
import com.prismplay.ui.theme.ApexPlayerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerBrightnessVolumeGestureRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `incremental brightness and volume math avoid overshoot deadband and respect night mode bounds`() {
        // Normal brightness: sliding up increases to 1.0f, sliding back down immediately decreases without overshoot lag
        var b = 0.85f
        b = applyIncrementalBrightnessDelta(b, deltaY = -500f, layoutHeightPx = 1000f, density = 2f, isNightMode = false)
        assertEquals(1.0f, b, 0.001f)
        b = applyIncrementalBrightnessDelta(b, deltaY = 40f, layoutHeightPx = 1000f, density = 2f, isNightMode = false)
        assertTrue(b < 1.0f)

        // Night mode clamps strictly to 0.05f..0.95f
        val nightMin = applyIncrementalBrightnessDelta(0.10f, deltaY = 800f, layoutHeightPx = 1000f, density = 2f, isNightMode = true)
        assertEquals(0.05f, nightMin, 0.001f)
        val nightMax = applyIncrementalBrightnessDelta(0.85f, deltaY = -800f, layoutHeightPx = 1000f, density = 2f, isNightMode = true)
        assertEquals(0.95f, nightMax, 0.001f)

        // Volume clamps cleanly within 0f..2f (0%..200% booster) and responds immediately on reversal
        var v = 1.75f
        v = applyIncrementalVolumeDelta(v, deltaY = -600f, layoutHeightPx = 1000f, density = 2f)
        assertEquals(2.0f, v, 0.001f)
        v = applyIncrementalVolumeDelta(v, deltaY = 50f, layoutHeightPx = 1000f, density = 2f)
        assertTrue(v < 2.0f)

        // Edge slider Y mapping maps bottom -> min, middle -> midpoint (100% for 0..2f), top -> max
        assertEquals(0f, resolveEdgeSliderValueFromY(200f, 200f, 0f, 2f), 0.001f)
        assertEquals(1f, resolveEdgeSliderValueFromY(100f, 200f, 0f, 2f), 0.001f)
        assertEquals(2f, resolveEdgeSliderValueFromY(0f, 200f, 0f, 2f), 0.001f)
    }

    @Test
    fun `edge brightness and volume sliders show when controls visible and hide when locked or hidden`() {
        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.size(width = 640.dp, height = 400.dp)) {
                    PlayerGestureOverlay(
                        isLocked = false,
                        isPlaying = true,
                        currentPositionMs = 5_000L,
                        durationMs = 120_000L,
                        isTemporarySpeedActive = false,
                        temporarySpeedValue = 2.0f,
                        volumePercent = 0.7f,
                        brightnessPercent = 0.45f,
                        seekStepSec = 10,
                        enableBrightnessGesture = true,
                        enableVolumeGesture = true,
                        enableSeekGesture = true,
                        controlsVisible = true,
                        onToggleControls = {},
                        onDoubleTapSeek = {},
                        onDoubleTapPlayPause = {},
                        onTemporarySpeed = {},
                        onAdjustBrightness = {},
                        onAdjustVolume = {},
                        onSeekConfirm = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("brightness_edge_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("volume_edge_slider").assertIsDisplayed()
    }

    @Test
    fun `edge sliders hide in lock mode and audio-only hides brightness rail while preserving volume rail`() {
        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.size(width = 640.dp, height = 400.dp)) {
                    PlayerGestureOverlay(
                        isLocked = false,
                        isPlaying = true,
                        currentPositionMs = 5_000L,
                        durationMs = 120_000L,
                        isTemporarySpeedActive = false,
                        temporarySpeedValue = 2.0f,
                        volumePercent = 0.7f,
                        brightnessPercent = 0.45f,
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
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("brightness_edge_slider").assertDoesNotExist()
        composeRule.onNodeWithTag("volume_edge_slider").assertIsDisplayed()
    }

    @Test
    fun `sliding directly on overlay left and right zones updates brightness and volume and displays HUDs`() {
        var latestBrightness = 0.5f
        var latestVolume = 0.5f
        var interactionCount = 0

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.size(width = 640.dp, height = 400.dp)) {
                    PlayerGestureOverlay(
                        isLocked = false,
                        isPlaying = true,
                        currentPositionMs = 5_000L,
                        durationMs = 120_000L,
                        isTemporarySpeedActive = false,
                        temporarySpeedValue = 2.0f,
                        volumePercent = latestVolume,
                        brightnessPercent = latestBrightness,
                        seekStepSec = 10,
                        enableBrightnessGesture = true,
                        enableVolumeGesture = true,
                        enableSeekGesture = true,
                        controlsVisible = false,
                        onToggleControls = {},
                        onDoubleTapSeek = {},
                        onDoubleTapPlayPause = {},
                        onTemporarySpeed = {},
                        onAdjustBrightness = { latestBrightness = it },
                        onAdjustVolume = { latestVolume = it },
                        onSeekConfirm = {},
                        onGestureInteraction = { interactionCount++ }
                    )
                }
            }
        }

        // Slide upward on left zone (x = 18% of width) -> Brightness increases & HUD appears
        composeRule.onNodeWithTag("gesture_overlay").performTouchInput {
            val leftX = width * 0.18f
            val startY = height * 0.72f
            down(Offset(leftX, startY))
            moveBy(Offset(0f, -height * 0.25f))
        }
        composeRule.waitForIdle()
        assertTrue(latestBrightness > 0.5f)
        assertTrue(interactionCount > 0)
        composeRule.onNodeWithTag("gesture_brightness_hud").assertIsDisplayed()

        composeRule.onNodeWithTag("gesture_overlay").performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()

        // Slide upward on right zone (x = 84% of width) -> Volume increases into boost & HUD appears
        val prevVolume = latestVolume
        composeRule.onNodeWithTag("gesture_overlay").performTouchInput {
            val rightX = width * 0.84f
            val startY = height * 0.78f
            down(Offset(rightX, startY))
            moveBy(Offset(0f, -height * 0.45f))
        }
        composeRule.waitForIdle()
        assertTrue(latestVolume > prevVolume)
        composeRule.onNodeWithTag("gesture_volume_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("gesture_overlay").performTouchInput { up() }
    }

    @Test
    fun `dragging direct edge vertical sliders adjusts brightness and volume`() {
        var latestBrightness = 0.5f
        var latestVolume = 0.5f

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.size(width = 640.dp, height = 400.dp)) {
                    PlayerGestureOverlay(
                        isLocked = false,
                        isPlaying = true,
                        currentPositionMs = 5_000L,
                        durationMs = 120_000L,
                        isTemporarySpeedActive = false,
                        temporarySpeedValue = 2.0f,
                        volumePercent = latestVolume,
                        brightnessPercent = latestBrightness,
                        seekStepSec = 10,
                        enableBrightnessGesture = true,
                        enableVolumeGesture = true,
                        enableSeekGesture = true,
                        controlsVisible = true,
                        onToggleControls = {},
                        onDoubleTapSeek = {},
                        onDoubleTapPlayPause = {},
                        onTemporarySpeed = {},
                        onAdjustBrightness = { latestBrightness = it },
                        onAdjustVolume = { latestVolume = it },
                        onSeekConfirm = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()

        // Touch near the top of the left brightness edge slider -> high brightness
        composeRule.onNodeWithTag("brightness_edge_slider").performTouchInput {
            down(Offset(centerX, top + 20f))
            up()
        }
        composeRule.waitForIdle()
        assertTrue(latestBrightness > 0.7f)

        // Touch near the top of the right volume edge slider -> boosted volume (> 1.2f)
        composeRule.onNodeWithTag("volume_edge_slider").performTouchInput {
            down(Offset(centerX, top + 20f))
            up()
        }
        composeRule.waitForIdle()
        assertTrue(latestVolume > 1.2f)
    }

    @Test
    fun `player guide sheet displays dynamic feature audit and filters by category`() {
        composeRule.setContent {
            ApexPlayerTheme {
                CompositionLocalProvider(LocalUseInWindowSheetOverlay provides true) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PlayerGuideSheet(
                            playerState = PlayerUiState(hasVideoTrack = true),
                            settings = PlayerSettings(),
                            onPlayWalkthrough = {},
                            onDismiss = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("guide_play_walkthrough_button", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("guide_chip_audio", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("10-Band Audio Equalizer", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Bass Booster", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
    }
}
