package com.prismplay

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.prismplay.player.AspectRatioMode
import com.prismplay.player.DisplayAspectSheet
import com.prismplay.player.PlayerGestureOverlay
import com.prismplay.player.VideoZoomMath
import com.prismplay.player.VideoZoomState
import com.prismplay.ui.theme.ApexPlayerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoPinchZoomRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `pinch outward zooms in and pinch inward zooms out within bounds`() {
        var state = VideoZoomState.DEFAULT

        // Outward pinch (scaleFactor > 1f) zooms in cleanly
        state = VideoZoomMath.applyPinchZoom(
            current = state,
            scaleFactor = 1.8f,
            focusX = 1170f,
            focusY = 540f,
            panDx = 0f,
            panDy = 0f,
            containerWidth = 2340f,
            containerHeight = 1080f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            aspectRatioMode = AspectRatioMode.BEST_FIT
        )
        assertEquals(1.8f, state.scale, 0.001f)
        assertTrue(state.isZoomed)

        // Further outward pinch clamps at MAX_ZOOM_SCALE (4.0x)
        state = VideoZoomMath.applyPinchZoom(
            current = state,
            scaleFactor = 5.0f,
            focusX = 1170f,
            focusY = 540f,
            panDx = 0f,
            panDy = 0f,
            containerWidth = 2340f,
            containerHeight = 1080f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            aspectRatioMode = AspectRatioMode.BEST_FIT
        )
        assertEquals(VideoZoomState.MAX_ZOOM_SCALE, state.scale, 0.001f)

        // Inward pinch (scaleFactor < 1f) zooms back out and clamps at 1.0x
        state = VideoZoomMath.applyPinchZoom(
            current = state,
            scaleFactor = 0.2f,
            focusX = 1170f,
            focusY = 540f,
            panDx = 0f,
            panDy = 0f,
            containerWidth = 2340f,
            containerHeight = 1080f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            aspectRatioMode = AspectRatioMode.BEST_FIT
        )
        assertEquals(VideoZoomState.DEFAULT, state)
        assertFalse(state.isZoomed)
    }

    @Test
    fun `finalizeAfterPinch snaps near 1x back to exact default fit`() {
        val almostUnzoomed = VideoZoomState(scale = 1.03f, offsetX = 14f, offsetY = -9f)
        assertEquals(VideoZoomState.DEFAULT, VideoZoomMath.finalizeAfterPinch(almostUnzoomed))

        val clearlyZoomed = VideoZoomState(scale = 1.5f, offsetX = 40f, offsetY = -20f)
        assertEquals(clearlyZoomed, VideoZoomMath.finalizeAfterPinch(clearlyZoomed))
    }

    @Test
    fun `pan bounds prevent dragging into black voids in portrait and landscape`() {
        // 16:9 video (1920x1080) in Portrait container (1080x2340) -> rendered size is 1080 x 607.5
        val portraitZoomed = VideoZoomState(scale = 2.0f, offsetX = 0f, offsetY = 0f)
        val portraitPanned = VideoZoomMath.applyPan(
            current = portraitZoomed,
            panDx = 5000f,
            panDy = 5000f,
            containerWidth = 1080f,
            containerHeight = 2340f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            aspectRatioMode = AspectRatioMode.BEST_FIT
        )
        // At 2.0x in portrait: scaled width = 2160 (> 1080 -> maxPanX = 540),
        // scaled height = 1215 (< 2340 -> maxPanY = 0 so no empty letterbox drift)
        assertEquals(540f, portraitPanned.offsetX, 0.5f)
        assertEquals(0f, portraitPanned.offsetY, 0.5f)

        // Same 16:9 video in Landscape container (2340x1080) -> rendered size is 1920 x 1080
        val landscapePanned = VideoZoomMath.applyPan(
            current = portraitZoomed,
            panDx = -5000f,
            panDy = -5000f,
            containerWidth = 2340f,
            containerHeight = 1080f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            aspectRatioMode = AspectRatioMode.BEST_FIT
        )
        // At 2.0x in landscape: scaled width = 3840 -> maxPanX = (3840 - 2340)/2 = 750
        // scaled height = 2160 -> maxPanY = (2160 - 1080)/2 = 540
        assertEquals(-750f, landscapePanned.offsetX, 0.5f)
        assertEquals(-540f, landscapePanned.offsetY, 0.5f)
    }

    @Test
    fun `reclampForContainer keeps offsets in bounds across portrait landscape rotation`() {
        val landscapeZoomed = VideoZoomState(scale = 2.0f, offsetX = 740f, offsetY = 530f)
        val afterRotateToPortrait = VideoZoomMath.reclampForContainer(
            current = landscapeZoomed,
            containerWidth = 1080f,
            containerHeight = 2340f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            aspectRatioMode = AspectRatioMode.BEST_FIT
        )
        assertEquals(2.0f, afterRotateToPortrait.scale, 0.001f)
        assertEquals(540f, afterRotateToPortrait.offsetX, 0.5f)
        assertEquals(0f, afterRotateToPortrait.offsetY, 0.5f)
    }

    @Test
    fun `double tap toggles between normal 1x and zoomed 2x anchored near tap point`() {
        val zoomed = VideoZoomMath.toggleDoubleTapZoom(
            current = VideoZoomState.DEFAULT,
            tapX = 1600f,
            tapY = 400f,
            containerWidth = 2340f,
            containerHeight = 1080f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            aspectRatioMode = AspectRatioMode.BEST_FIT
        )
        assertEquals(VideoZoomState.DOUBLE_TAP_ZOOM_SCALE, zoomed.scale, 0.001f)
        assertTrue(zoomed.offsetX < 0f)
        assertTrue(zoomed.offsetY > 0f)

        val reset = VideoZoomMath.toggleDoubleTapZoom(
            current = zoomed,
            tapX = 1170f,
            tapY = 540f,
            containerWidth = 2340f,
            containerHeight = 1080f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            aspectRatioMode = AspectRatioMode.BEST_FIT
        )
        assertEquals(VideoZoomState.DEFAULT, reset)
    }

    @Test
    fun `rendered video size strictly preserves video aspect ratio`() {
        val (w169, h169) = VideoZoomMath.computeRenderedVideoSize(
            containerWidth = 1080f,
            containerHeight = 2340f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            aspectRatioMode = AspectRatioMode.BEST_FIT
        )
        assertTrue(abs((w169 / h169) - (16f / 9f)) < 0.001f)

        val (w916, h916) = VideoZoomMath.computeRenderedVideoSize(
            containerWidth = 2340f,
            containerHeight = 1080f,
            videoWidthPx = 1080,
            videoHeightPx = 1920,
            aspectRatioMode = AspectRatioMode.BEST_FIT
        )
        assertTrue(abs((w916 / h916) - (9f / 16f)) < 0.001f)
    }

    @Test
    fun `zoom reset pill is visible when zoomed and triggers reset callback`() {
        var resetClicks = 0
        composeRule.setContent {
            ApexPlayerTheme {
                PlayerGestureOverlay(
                    isLocked = false,
                    isPlaying = true,
                    currentPositionMs = 10_000L,
                    durationMs = 120_000L,
                    isTemporarySpeedActive = false,
                    temporarySpeedValue = 2.0f,
                    volumePercent = 0.8f,
                    brightnessPercent = 0.5f,
                    seekStepSec = 10,
                    enableBrightnessGesture = true,
                    enableVolumeGesture = true,
                    enableSeekGesture = true,
                    enableZoomGesture = true,
                    zoomScale = 2.25f,
                    onToggleControls = {},
                    onDoubleTapSeek = {},
                    onDoubleTapPlayPause = {},
                    onTemporarySpeed = {},
                    onAdjustBrightness = {},
                    onAdjustVolume = {},
                    onSeekConfirm = {},
                    onResetZoom = { resetClicks++ }
                )
            }
        }

        composeRule.onNodeWithTag("player_zoom_reset_button")
            .assertIsDisplayed()
            .performClick()

        assertEquals(1, resetClicks)
    }

    @Test
    fun `zoom reset pill is hidden when unzoomed or when player is locked`() {
        composeRule.setContent {
            ApexPlayerTheme {
                PlayerGestureOverlay(
                    isLocked = true,
                    isPlaying = true,
                    currentPositionMs = 10_000L,
                    durationMs = 120_000L,
                    isTemporarySpeedActive = false,
                    temporarySpeedValue = 2.0f,
                    volumePercent = 0.8f,
                    brightnessPercent = 0.5f,
                    seekStepSec = 10,
                    enableBrightnessGesture = true,
                    enableVolumeGesture = true,
                    enableSeekGesture = true,
                    enableZoomGesture = true,
                    zoomScale = 2.5f,
                    onToggleControls = {},
                    onDoubleTapSeek = {},
                    onDoubleTapPlayPause = {},
                    onTemporarySpeed = {},
                    onAdjustBrightness = {},
                    onAdjustVolume = {},
                    onSeekConfirm = {},
                    onResetZoom = {}
                )
            }
        }

        composeRule.onNodeWithTag("player_zoom_reset_button").assertDoesNotExist()
    }

    @Test
    fun `display aspect sheet shows reset zoom button when zoomed`() {
        var resetCalled = false
        composeRule.setContent {
            ApexPlayerTheme {
                DisplayAspectSheet(
                    currentAspectRatio = AspectRatioMode.BEST_FIT,
                    videoUnderNotch = true,
                    isRotationLocked = false,
                    currentZoomScale = 2.4f,
                    onSelectAspectRatio = {},
                    onToggleVideoUnderNotch = {},
                    onRotateScreen = {},
                    onToggleRotationLock = {},
                    onResetZoom = { resetCalled = true },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("display_sheet_reset_zoom_button")
            .assertIsDisplayed()
            .performClick()

        assertTrue(resetCalled)
    }
}
