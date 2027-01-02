package com.prismplay

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.prismplay.player.ApexPlayerManager
import com.prismplay.player.PlayerUiState
import com.prismplay.ui.components.InAppFloatingPipWindow
import com.prismplay.ui.components.PipCoordinateBounds
import com.prismplay.ui.components.PipFloatingPosition
import com.prismplay.ui.components.PipWindowSizePreset
import com.prismplay.ui.components.calculatePipWindowDimensions
import com.prismplay.ui.components.resolvePipPositionAfterBoundsChange
import com.prismplay.ui.theme.ApexPlayerTheme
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
class InAppPipControlsAndGesturesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `free position bounds clamping and orientation remapping preserve dropped location without corner snapping`() {
        val portraitBounds = PipCoordinateBounds(
            minX = 8f,
            maxX = 208f,
            minY = 24f,
            maxY = 624f
        )
        // Clamping keeps arbitrary mid-screen positions intact and restricts out-of-bounds coordinates
        assertEquals(108f to 324f, portraitBounds.clamp(108f, 324f))
        assertEquals(8f to 24f, portraitBounds.clamp(-50f, -10f))
        assertEquals(208f to 624f, portraitBounds.clamp(500f, 999f))

        // Mid-screen position converts cleanly to relative coordinates (0.5, 0.5)
        val (relX, relY) = portraitBounds.toRelative(108f, 324f)
        assertEquals(0.5f, relX, 0.001f)
        assertEquals(0.5f, relY, 0.001f)

        // Same-screen bounds change (e.g. nav bar change / compact->expanded) keeps exact position inside bounds
        val expandedSameScreenBounds = PipCoordinateBounds(
            minX = 8f,
            maxX = 150f,
            minY = 24f,
            maxY = 580f
        )
        assertEquals(
            108f to 324f,
            resolvePipPositionAfterBoundsChange(
                currentX = 108f,
                currentY = 324f,
                savedRelX = relX,
                savedRelY = relY,
                hasCustomPosition = true,
                containerSizeChanged = false,
                bounds = expandedSameScreenBounds
            )
        )

        // Rotation/container size change remaps saved relative location smoothly within new bounds
        val landscapeBounds = PipCoordinateBounds(
            minX = 8f,
            maxX = 608f,
            minY = 12f,
            maxY = 212f
        )
        assertEquals(
            308f to 112f,
            resolvePipPositionAfterBoundsChange(
                currentX = 108f,
                currentY = 324f,
                savedRelX = relX,
                savedRelY = relY,
                hasCustomPosition = true,
                containerSizeChanged = true,
                bounds = landscapeBounds
            )
        )
    }

    @Test
    fun `dragging floating pip stays at exact dropped position and respects screen bounds`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            var latestSavedPos: PipFloatingPosition? = null
            composeRule.setContent {
                ApexPlayerTheme {
                    InAppFloatingPipWindow(
                        playerManager = manager,
                        state = PlayerUiState(
                            uri = "content://media/external/video/42",
                            title = "Free Drag Test",
                            isPlaying = false,
                            durationMs = 120_000L,
                            videoWidthPx = 1920,
                            videoHeightPx = 1080
                        ),
                        bottomClearance = 80.dp,
                        onExpand = {},
                        onClose = {},
                        onPositionChanged = { latestSavedPos = it },
                        renderVideoSurface = false
                    )
                }
            }
            composeRule.waitForIdle()

            val pipNode = composeRule.onNodeWithTag("in_app_pip_window", useUnmergedTree = true)
            val initialBounds = pipNode.fetchSemanticsNode().boundsInRoot

            // Drag window toward upper-left / center area (up and left by 120px, 320px)
            pipNode.performTouchInput {
                swipe(
                    start = center,
                    end = Offset(center.x - 120f, center.y - 320f),
                    durationMillis = 200L
                )
            }
            composeRule.mainClock.advanceTimeBy(500L)
            composeRule.waitForIdle()

            val droppedBounds = pipNode.fetchSemanticsNode().boundsInRoot
            assertTrue("Expected PiP to move left after drag", droppedBounds.left < initialBounds.left - 50f)
            assertTrue("Expected PiP to move up after drag", droppedBounds.top < initialBounds.top - 150f)
            // Confirm it stayed mid-screen rather than snapping back to any corner
            assertTrue("Expected PiP not snapped to left edge (${droppedBounds.left})", droppedBounds.left > 20f)
            assertTrue("Expected PiP not snapped to top edge (${droppedBounds.top})", droppedBounds.top > 100f)
            assertTrue("Expected custom position callback to be saved", latestSavedPos?.hasCustomPosition == true)

            // Drag far past the top-left boundary to verify strict clamping inside screen bounds
            pipNode.performTouchInput {
                swipe(
                    start = center,
                    end = Offset(center.x - 2000f, center.y - 2000f),
                    durationMillis = 150L
                )
            }
            composeRule.mainClock.advanceTimeBy(300L)
            composeRule.waitForIdle()

            val clampedBounds = pipNode.fetchSemanticsNode().boundsInRoot
            assertTrue("Clamped left (${clampedBounds.left}) must remain >= 0", clampedBounds.left >= 0f)
            assertTrue("Clamped top (${clampedBounds.top}) must remain >= 0", clampedBounds.top >= 0f)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `adaptive pip dimensions stay tidy across portrait and landscape phone bounds`() {
        val (portraitCompactW, portraitCompactH) = calculatePipWindowDimensions(
            containerWidth = 412.dp,
            containerHeight = 915.dp,
            aspectRatio = 16f / 9f,
            sizePreset = PipWindowSizePreset.COMPACT
        )
        val (portraitExpandedW, portraitExpandedH) = calculatePipWindowDimensions(
            containerWidth = 412.dp,
            containerHeight = 915.dp,
            aspectRatio = 16f / 9f,
            sizePreset = PipWindowSizePreset.EXPANDED
        )
        assertTrue(portraitExpandedW > portraitCompactW)
        assertTrue(portraitExpandedH > portraitCompactH)
        assertTrue(portraitExpandedW <= 312.dp)

        // Short landscape phone (w840dp x h390dp) with tall vertical-ish video aspect (0.85)
        val (landCompactW, landCompactH) = calculatePipWindowDimensions(
            containerWidth = 840.dp,
            containerHeight = 390.dp,
            aspectRatio = 0.85f,
            sizePreset = PipWindowSizePreset.COMPACT
        )
        val (landExpandedW, landExpandedH) = calculatePipWindowDimensions(
            containerWidth = 840.dp,
            containerHeight = 390.dp,
            aspectRatio = 0.85f,
            sizePreset = PipWindowSizePreset.EXPANDED
        )
        assertTrue("Compact landscape height ($landCompactH) must remain <= 45% of container", landCompactH <= 390.dp * 0.45f)
        assertTrue("Expanded landscape height ($landExpandedH) must remain <= 57% of container", landExpandedH <= 390.dp * 0.57f)
        assertTrue(landExpandedH >= landCompactH)
        assertTrue(landCompactW >= 180.dp)
    }

    @Test
    fun `portrait floating pip renders seek buttons, resize toggle, play pause, expand and close`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            val seekDeltas = mutableListOf<Long>()
            var playPauseCalls = 0
            var expandCalls = 0
            var closeCalls = 0

            composeRule.setContent {
                ApexPlayerTheme {
                    InAppFloatingPipWindow(
                        playerManager = manager,
                        state = PlayerUiState(
                            uri = "content://media/external/video/99",
                            title = "Ocean Explorer",
                            isPlaying = false,
                            currentPositionMs = 45_000L,
                            durationMs = 300_000L,
                            videoWidthPx = 1920,
                            videoHeightPx = 1080
                        ),
                        bottomClearance = 80.dp,
                        onExpand = { expandCalls++ },
                        onClose = { closeCalls++ },
                        onSeekBy = { delta -> seekDeltas += delta },
                        onPlayPause = { playPauseCalls++ },
                        renderVideoSurface = false
                    )
                }
            }
            composeRule.waitForIdle()

            val windowNode = composeRule.onNodeWithTag("in_app_pip_window", useUnmergedTree = true)
            windowNode.assertIsDisplayed()
            val compactWidth = windowNode.fetchSemanticsNode().boundsInRoot.width

            composeRule.onNodeWithTag("in_app_pip_seek_back", useUnmergedTree = true)
                .assertIsDisplayed()
                .performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("« 10s", useUnmergedTree = true).assertIsDisplayed()

            composeRule.onNodeWithTag("in_app_pip_seek_forward", useUnmergedTree = true)
                .assertIsDisplayed()
                .performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("10s »", useUnmergedTree = true).assertIsDisplayed()

            composeRule.onNodeWithTag("in_app_pip_play_pause", useUnmergedTree = true)
                .assertIsDisplayed()
                .performClick()

            composeRule.onNodeWithTag("in_app_pip_resize", useUnmergedTree = true)
                .assertIsDisplayed()
                .performClick()
            composeRule.mainClock.advanceTimeBy(450L)
            composeRule.waitForIdle()
            val expandedWidth = composeRule.onNodeWithTag("in_app_pip_window", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot.width
            assertTrue("Expected expanded width ($expandedWidth) > compact width ($compactWidth)", expandedWidth > compactWidth)

            composeRule.onNodeWithTag("in_app_pip_expand", useUnmergedTree = true).performClick()
            composeRule.onNodeWithTag("in_app_pip_close", useUnmergedTree = true).performClick()

            assertEquals(listOf(-10_000L, 10_000L), seekDeltas)
            assertEquals(1, playPauseCalls)
            assertEquals(1, expandCalls)
            assertEquals(1, closeCalls)
        } finally {
            manager.release()
        }
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-land")
    fun `landscape floating pip stays within tidy bounds and hides seek for live streams`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            composeRule.setContent {
                ApexPlayerTheme {
                    InAppFloatingPipWindow(
                        playerManager = manager,
                        state = PlayerUiState(
                            uri = "https://stream.example.com/live/news.m3u8",
                            title = "World News Live",
                            isPlaying = true,
                            isLiveStream = true,
                            videoWidthPx = 1920,
                            videoHeightPx = 1080
                        ),
                        bottomClearance = 64.dp,
                        onExpand = {},
                        onClose = {},
                        renderVideoSurface = false
                    )
                }
            }
            composeRule.waitForIdle()

            val windowNode = composeRule.onNodeWithTag("in_app_pip_window", useUnmergedTree = true)
            windowNode.assertIsDisplayed()
            val bounds = windowNode.fetchSemanticsNode().boundsInRoot
            val heightDp = bounds.height / composeRule.density.density
            assertTrue("Expected tidy landscape PiP height <= 190.dp, got ${heightDp}dp", heightDp <= 190f)

            composeRule.onNodeWithTag("in_app_pip_play_pause", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithTag("in_app_pip_resize", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithText("LIVE", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithTag("in_app_pip_seek_back", useUnmergedTree = true).assertDoesNotExist()
            composeRule.onNodeWithTag("in_app_pip_seek_forward", useUnmergedTree = true).assertDoesNotExist()
        } finally {
            manager.release()
        }
    }

    @Test
    fun `isPiPAutoEnterEligible allows instant smooth pip entry when video is loaded`() {
        val eligible = com.prismplay.isPiPAutoEnterEligible(
            dest = com.prismplay.ui.viewmodel.AppDestination.PLAYER,
            pState = PlayerUiState(
                uri = "content://media/external/video/1",
                title = "Test Video",
                isPlaying = false,
                hasVideoTrack = true
            )
        )
        assertTrue(eligible)
    }

    @Test
    fun `compact initial floating pip displays channel title and LIVE badge completely unclipped within window bounds`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            composeRule.setContent {
                ApexPlayerTheme {
                    InAppFloatingPipWindow(
                        playerManager = manager,
                        state = PlayerUiState(
                            uri = "https://stream.example.com/live/sonymax.m3u8",
                            title = "SONY MAX HD",
                            isPlaying = true,
                            isLiveStream = true,
                            videoWidthPx = 1920,
                            videoHeightPx = 1080
                        ),
                        bottomClearance = 80.dp,
                        onExpand = {},
                        onClose = {},
                        onOpenQueueHub = {},
                        renderVideoSurface = false
                    )
                }
            }
            composeRule.waitForIdle()

            val windowBounds = composeRule.onNodeWithTag("in_app_pip_window", useUnmergedTree = true)
                .assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            val bottomBarBounds = composeRule.onNodeWithTag("in_app_pip_bottom_bar", useUnmergedTree = true)
                .assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            val titleNode = composeRule.onNodeWithTag("in_app_pip_title", useUnmergedTree = true)
                .assertIsDisplayed()
            val badgeNode = composeRule.onNodeWithTag("in_app_pip_status_badge", useUnmergedTree = true)
                .assertIsDisplayed()
            composeRule.onNodeWithText("SONY MAX HD", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithText("LIVE", useUnmergedTree = true).assertIsDisplayed()

            val titleBounds = titleNode.fetchSemanticsNode().boundsInRoot
            val badgeBounds = badgeNode.fetchSemanticsNode().boundsInRoot
            val playBounds = composeRule.onNodeWithTag("in_app_pip_play_pause", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot

            assertTrue(
                "Compact PiP bottom bar ($bottomBarBounds) must fit inside window bounds ($windowBounds) without clipping",
                bottomBarBounds.bottom <= windowBounds.bottom && bottomBarBounds.top >= windowBounds.top
            )
            assertTrue(
                "Compact PiP title ($titleBounds) must fit inside window bounds ($windowBounds)",
                titleBounds.bottom <= windowBounds.bottom && titleBounds.left >= windowBounds.left
            )
            assertTrue(
                "Compact PiP LIVE badge ($badgeBounds) must fit inside window bounds ($windowBounds)",
                badgeBounds.bottom <= windowBounds.bottom && badgeBounds.right <= windowBounds.right
            )
            assertTrue(
                "Bottom bar ($bottomBarBounds) must sit below play button ($playBounds)",
                bottomBarBounds.top >= playBounds.bottom - 2f
            )
        } finally {
            manager.release()
        }
    }

    @Test
    fun `computeFittedVideoRectInWindow removes portrait letterbox bars for 16 by 9 video`() {
        val portraitContainer = android.graphics.Rect(0, 0, 1080, 2400)
        val fitted = computeFittedVideoRectInWindow(
            containerRect = portraitContainer,
            videoWidthPx = 1280,
            videoHeightPx = 720,
            fitContent = true
        )
        assertEquals(android.graphics.Rect(0, 896, 1080, 1504), fitted)

        val uncropped = computeFittedVideoRectInWindow(
            containerRect = portraitContainer,
            videoWidthPx = 1280,
            videoHeightPx = 720,
            fitContent = false
        )
        assertEquals(portraitContainer, uncropped)
    }

    @Test
    fun `resolvePiPSourceRectHint clamps bounds and center crops mismatched aspect ratios`() {
        val raw = android.graphics.Rect(-50, 0, 1130, 2400)
        val resolved = resolvePiPSourceRectHint(
            rawRect = raw,
            targetAspectRatio = 16f / 9f,
            maxWidth = 1080,
            maxHeight = 2400
        )
        assertEquals(android.graphics.Rect(0, 896, 1080, 1504), resolved)
    }

    @Test
    fun `floating pip suppresses chrome and buttons when transitioning to system pip`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            composeRule.setContent {
                ApexPlayerTheme {
                    InAppFloatingPipWindow(
                        playerManager = manager,
                        state = PlayerUiState(
                            uri = "https://stream.example.com/live/cartoon.m3u8",
                            title = "Cartoon Live",
                            isPlaying = true,
                            isLiveStream = true,
                            videoWidthPx = 1280,
                            videoHeightPx = 720
                        ),
                        bottomClearance = 80.dp,
                        onExpand = {},
                        onClose = {},
                        suppressChrome = true,
                        renderVideoSurface = false
                    )
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("in_app_pip_window", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithTag("in_app_pip_play_pause", useUnmergedTree = true).assertDoesNotExist()
            composeRule.onNodeWithTag("in_app_pip_close", useUnmergedTree = true).assertDoesNotExist()
            composeRule.onNodeWithTag("in_app_pip_expand", useUnmergedTree = true).assertDoesNotExist()
            composeRule.onNodeWithTag("in_app_pip_resize", useUnmergedTree = true).assertDoesNotExist()
        } finally {
            manager.release()
        }
    }

    @Test
    fun `floating pip keeps controls hidden initially when returning from system pip`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            composeRule.setContent {
                ApexPlayerTheme {
                    InAppFloatingPipWindow(
                        playerManager = manager,
                        state = PlayerUiState(
                            uri = "https://stream.example.com/live/cartoon.m3u8",
                            title = "Cartoon Live",
                            isPlaying = true,
                            isLiveStream = true,
                            videoWidthPx = 1280,
                            videoHeightPx = 720
                        ),
                        bottomClearance = 80.dp,
                        onExpand = {},
                        onClose = {},
                        initialShowControls = false,
                        renderVideoSurface = false
                    )
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("in_app_pip_window", useUnmergedTree = true).assertIsDisplayed()
            composeRule.onNodeWithTag("in_app_pip_play_pause", useUnmergedTree = true).assertDoesNotExist()
            composeRule.onNodeWithTag("in_app_pip_close", useUnmergedTree = true).assertDoesNotExist()
            composeRule.onNodeWithTag("in_app_pip_expand", useUnmergedTree = true).assertDoesNotExist()
        } finally {
            manager.release()
        }
    }
}
