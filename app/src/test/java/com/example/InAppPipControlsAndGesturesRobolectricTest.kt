package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.player.ApexPlayerManager
import com.example.player.PlayerUiState
import com.example.ui.components.InAppFloatingPipWindow
import com.example.ui.components.PipCorner
import com.example.ui.components.PipWindowSizePreset
import com.example.ui.components.calculatePipWindowDimensions
import com.example.ui.components.cornerCoordinates
import com.example.ui.components.resolveNearestPipCorner
import com.example.ui.theme.ApexPlayerTheme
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
    fun `corner snapping resolves nearest quadrant with drag flick momentum`() {
        assertEquals(
            PipCorner.TOP_START,
            resolveNearestPipCorner(
                currentX = 40f,
                currentY = 60f,
                dragDeltaX = -20f,
                dragDeltaY = -20f,
                minX = 14f,
                maxX = 200f,
                minY = 36f,
                maxY = 600f
            )
        )
        assertEquals(
            PipCorner.TOP_END,
            resolveNearestPipCorner(
                currentX = 100f,
                currentY = 260f,
                dragDeltaX = 160f,
                dragDeltaY = -80f,
                minX = 14f,
                maxX = 200f,
                minY = 36f,
                maxY = 600f
            )
        )
        assertEquals(
            PipCorner.BOTTOM_START,
            resolveNearestPipCorner(
                currentX = 35f,
                currentY = 520f,
                dragDeltaX = -10f,
                dragDeltaY = 40f,
                minX = 14f,
                maxX = 200f,
                minY = 36f,
                maxY = 600f
            )
        )
        assertEquals(14f to 36f, cornerCoordinates(PipCorner.TOP_START, 14f, 200f, 36f, 600f))
        assertEquals(200f to 600f, cornerCoordinates(PipCorner.BOTTOM_END, 14f, 200f, 36f, 600f))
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
    fun `navigate back from player enters in-app pip when video is active`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = com.example.ui.viewmodel.PlayerViewModel(app)
        try {
            viewModel.navigateTo(com.example.ui.viewmodel.AppDestination.PLAYER)
            assertEquals(com.example.ui.viewmodel.AppDestination.PLAYER, viewModel.currentDestination.value)
            assertFalse(viewModel.isInAppPip.value)

            viewModel.enterInAppPip()
            assertTrue(viewModel.isInAppPip.value)
            assertEquals(com.example.ui.viewmodel.AppDestination.HOME, viewModel.currentDestination.value)
        } finally {
            viewModel.closeInAppPip()
        }
    }
}


