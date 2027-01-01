package com.prismplay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.player.FeatureAuditContext
import com.prismplay.player.InteractiveWalkthroughOverlay
import com.prismplay.player.PlayerControlsOverlay
import com.prismplay.player.PlayerFeatureRegistry
import com.prismplay.player.PlayerGestureOverlay
import com.prismplay.player.PlayerUiState
import com.prismplay.player.WalkthroughSafeBounds
import com.prismplay.player.WalkthroughSessionController
import com.prismplay.player.WalkthroughTargetId
import com.prismplay.player.computePaddedCutoutRect
import com.prismplay.player.resolveFallbackTargetRect
import com.prismplay.player.solveWalkthroughCardPlacement
import com.prismplay.ui.theme.ApexPlayerTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h960dp")
class WalkthroughPositioningRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun Rect.intersectsStrict(other: Rect): Boolean {
        val overlapW = minOf(right, other.right) - maxOf(left, other.left)
        val overlapH = minOf(bottom, other.bottom) - maxOf(top, other.top)
        return overlapW > 1f && overlapH > 1f
    }

    @Test
    fun `placement solver avoids cutout overlap and respects safe insets across every target in portrait and landscape`() {
        val portraitW = 1080f
        val portraitH = 2340f
        val portraitSafe = WalkthroughSafeBounds(left = 36f, top = 120f, right = 1044f, bottom = 2220f)

        val landscapeW = 2340f
        val landscapeH = 1080f
        val landscapeSafe = WalkthroughSafeBounds(left = 120f, top = 48f, right = 2220f, bottom = 1008f)

        val padPx = 24f
        val gapPx = 36f
        val minW = 600f
        val minH = 420f

        WalkthroughTargetId.entries.forEach { targetId ->
            val pCutout = computePaddedCutoutRect(
                rawRect = resolveFallbackTargetRect(targetId, portraitW, portraitH),
                containerWidthPx = portraitW,
                containerHeightPx = portraitH,
                padPx = padPx
            )
            val pResult = solveWalkthroughCardPlacement(
                cutout = pCutout,
                safeBounds = portraitSafe,
                isWideLayout = false,
                preferredCardWidthPx = minOf(portraitSafe.width, 1020f),
                measuredCardWidthPx = minOf(portraitSafe.width, 960f),
                measuredCardHeightPx = 680f,
                minCardWidthPx = minW,
                minCardHeightPx = minH,
                gapPx = gapPx
            )
            assertFalse("Portrait card overlapped $targetId", pResult.overlapsCutout)
            assertFalse("Portrait card rect intersects cutout for $targetId", pResult.cardRect.intersectsStrict(pCutout))
            assertTrue(pResult.cardRect.left >= portraitSafe.left - 0.5f)
            assertTrue(pResult.cardRect.top >= portraitSafe.top - 0.5f)
            assertTrue(pResult.cardRect.right <= portraitSafe.right + 0.5f)
            assertTrue(pResult.cardRect.bottom <= portraitSafe.bottom + 0.5f)

            val lCutout = computePaddedCutoutRect(
                rawRect = resolveFallbackTargetRect(targetId, landscapeW, landscapeH),
                containerWidthPx = landscapeW,
                containerHeightPx = landscapeH,
                padPx = padPx
            )
            val lResult = solveWalkthroughCardPlacement(
                cutout = lCutout,
                safeBounds = landscapeSafe,
                isWideLayout = true,
                preferredCardWidthPx = minOf(landscapeSafe.width * 0.48f, 1020f),
                measuredCardWidthPx = minOf(landscapeSafe.width * 0.46f, 960f),
                measuredCardHeightPx = 620f,
                minCardWidthPx = minW,
                minCardHeightPx = minH,
                gapPx = gapPx
            )
            assertFalse("Landscape card overlapped $targetId", lResult.overlapsCutout)
            assertFalse("Landscape card rect intersects cutout for $targetId", lResult.cardRect.intersectsStrict(lCutout))
            assertTrue(lResult.cardRect.left >= landscapeSafe.left - 0.5f)
            assertTrue(lResult.cardRect.top >= landscapeSafe.top - 0.5f)
            assertTrue(lResult.cardRect.right <= landscapeSafe.right + 0.5f)
            assertTrue(lResult.cardRect.bottom <= landscapeSafe.bottom + 0.5f)
        }

        // Verify oversized bounds guard never permits an accidental full-screen spotlight cutout
        val shrunk = computePaddedCutoutRect(
            rawRect = Rect(0f, 0f, landscapeW, landscapeH),
            containerWidthPx = landscapeW,
            containerHeightPx = landscapeH,
            padPx = padPx
        )
        val areaFraction = (shrunk.width * shrunk.height) / (landscapeW * landscapeH)
        assertTrue("Oversized bounds must shrink cleanly below 35% area, was $areaFraction", areaFraction < 0.35f)
    }

    @Composable
    private fun WalkthroughTestHarness(
        containerWidth: Dp,
        containerHeight: Dp,
        topInsetPadding: Dp = 0.dp,
        startInsetPadding: Dp = 0.dp
    ) {
        val steps = remember {
            PlayerFeatureRegistry.buildWalkthroughSteps(
                FeatureAuditContext(
                    playerState = PlayerUiState(
                        title = "Demo Film 1080p",
                        hasVideoTrack = true,
                        durationMs = 120_000L,
                        currentPositionMs = 30_000L
                    ),
                    settings = PlayerSettings(
                        hudPreset = com.prismplay.player.HudPreset.STANDARD.id,
                        hudHiddenControls = com.prismplay.player.HudPreset.STANDARD.hiddenControls
                    ),
                    supportsSystemPip = true,
                    isDspSupported = true
                )
            )
        }
        val controller = remember { WalkthroughSessionController(steps) }
        var uiTick by remember { mutableIntStateOf(0) }
        val targetBoundsMap = remember { mutableStateMapOf<WalkthroughTargetId, Rect>() }
        val isWide = containerWidth > containerHeight
        val state = remember {
            PlayerUiState(
                title = "Demo Film 1080p",
                hasVideoTrack = true,
                durationMs = 120_000L,
                currentPositionMs = 30_000L,
                brightnessPercent = 0.5f,
                volumePercent = 0.5f
            )
        }

        Box(
            modifier = Modifier
                .size(width = containerWidth + startInsetPadding, height = containerHeight + topInsetPadding)
                .padding(start = startInsetPadding, top = topInsetPadding)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("walkthrough_harness_container")
            ) {
                PlayerGestureOverlay(
                    isLocked = false,
                    isPlaying = true,
                    currentPositionMs = state.currentPositionMs,
                    durationMs = state.durationMs,
                    isTemporarySpeedActive = false,
                    temporarySpeedValue = 2.0f,
                    volumePercent = state.volumePercent,
                    brightnessPercent = state.brightnessPercent,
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
                    onSeekConfirm = {},
                    activeWalkthroughTargetId = controller.currentFeature?.targetId,
                    activeWalkthroughFeatureId = controller.currentFeature?.id,
                    onRegisterTargetBounds = { id, rect ->
                        if (rect.width > 1f && rect.height > 1f) {
                            targetBoundsMap[id] = rect
                        }
                    },
                    onClearTargetBounds = { id -> targetBoundsMap.remove(id) }
                )

                PlayerControlsOverlay(
                    visible = true,
                    state = state,
                    isLandscape = isWide,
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
                    onRegisterTargetBounds = { id, rect ->
                        if (rect.width > 1f && rect.height > 1f) {
                            targetBoundsMap[id] = rect
                        }
                    },
                    onClearTargetBounds = { id -> targetBoundsMap.remove(id) }
                )

                @Suppress("UNUSED_EXPRESSION")
                uiTick
                InteractiveWalkthroughOverlay(
                    steps = controller.allSteps,
                    currentIndex = controller.currentIndex,
                    isCompleted = controller.isCompleted,
                    skippedIds = controller.skippedFeatureIds,
                    completedCount = controller.completedCount,
                    targetBounds = targetBoundsMap,
                    targetBoundsAreWindowCoords = true,
                    isSubSheetOpen = false,
                    onPrevious = {
                        controller.previous()
                        uiTick++
                    },
                    onNext = {
                        controller.next()
                        uiTick++
                    },
                    onSkip = {
                        controller.skip()
                        uiTick++
                    },
                    onFinish = {
                        controller.finish()
                        uiTick++
                    },
                    onCancel = {},
                    onReplay = {
                        controller.replay()
                        uiTick++
                    },
                    onRunFeatureDemo = {}
                )
            }
        }
    }

    private fun assertWalkthroughStepNonOverlappingAndInsideBounds(targetTag: String) {
        val containerBounds = composeRule.onNodeWithTag("walkthrough_harness_container", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInWindow
        val cardNode = composeRule.onNodeWithTag("walkthrough_card", useUnmergedTree = true)
        cardNode.assertIsDisplayed()
        val cardBounds = cardNode.fetchSemanticsNode().boundsInWindow

        assertTrue("Card left clipped: ${cardBounds.left} < ${containerBounds.left}", cardBounds.left >= containerBounds.left - 1f)
        assertTrue("Card top clipped: ${cardBounds.top} < ${containerBounds.top}", cardBounds.top >= containerBounds.top - 1f)
        assertTrue("Card right clipped: ${cardBounds.right} > ${containerBounds.right}", cardBounds.right <= containerBounds.right + 1f)
        assertTrue("Card bottom clipped: ${cardBounds.bottom} > ${containerBounds.bottom}", cardBounds.bottom <= containerBounds.bottom + 1f)

        val targetBounds = composeRule.onNodeWithTag(targetTag, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInWindow
        assertFalse(
            "Tutorial card $cardBounds overlapped target '$targetTag' $targetBounds",
            cardBounds.intersectsStrict(targetBounds)
        )

        val containerArea = (containerBounds.width * containerBounds.height).coerceAtLeast(1f)
        val targetArea = targetBounds.width * targetBounds.height
        assertTrue(
            "Target cutout '$targetTag' should stay concise (< 20% container area), was ${targetArea / containerArea}",
            (targetArea / containerArea) < 0.20f
        )

        composeRule.onNodeWithTag("walkthrough_cancel_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("walkthrough_skip_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("walkthrough_previous_button", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `portrait walkthrough measures real controls cleanly with offset window origin and zero card overlap`() {
        composeRule.setContent {
            ApexPlayerTheme {
                WalkthroughTestHarness(
                    containerWidth = 390.dp,
                    containerHeight = 800.dp,
                    topInsetPadding = 24.dp,
                    startInsetPadding = 12.dp
                )
            }
        }

        val expectedTargetTags = listOf(
            "brightness_edge_slider",
            "volume_edge_slider",
            "player_dock_audio",
            "player_dock_audio",
            "player_dock_subtitles",
            "player_dock_audio",
            "player_dock_speed",
            "btn_rotate_screen",
            "player_dock_display",
            "gesture_zone_center",
            "gesture_zone_center",
            "player_pip_button",
            "player_seek_slider",
            "player_queue_button",
            "player_play_pause_button",
            "player_dock_quality",
            "player_dock_tools",
            "player_lock_button",
            "player_more_button",
            "player_dock_tools",
            "player_dock_tools",
            "player_cast_button",
            "player_more_button"
        )

        expectedTargetTags.forEachIndexed { idx, tag ->
            composeRule.waitForIdle()
            assertWalkthroughStepNonOverlappingAndInsideBounds(tag)
            if (idx < expectedTargetTags.lastIndex) {
                composeRule.onNodeWithTag("walkthrough_next_button", useUnmergedTree = true)
                    .assertIsDisplayed()
                    .performClick()
            } else {
                composeRule.onNodeWithTag("walkthrough_finish_button", useUnmergedTree = true)
                    .assertIsDisplayed()
                    .performClick()
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("walkthrough_completion_screen", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `landscape walkthrough positions card cleanly beside or clear of controls across orientation switch`() {
        var landscapeMode by mutableStateOf(false)

        composeRule.setContent {
            ApexPlayerTheme {
                WalkthroughTestHarness(
                    containerWidth = if (landscapeMode) 840.dp else 390.dp,
                    containerHeight = if (landscapeMode) 390.dp else 800.dp
                )
            }
        }

        composeRule.waitForIdle()
        assertWalkthroughStepNonOverlappingAndInsideBounds("brightness_edge_slider")

        // Switch dynamically to fullscreen landscape and verify every step recalculates without overlap
        landscapeMode = true
        composeRule.waitForIdle()

        val expectedTargetTags = listOf(
            "brightness_edge_slider",
            "volume_edge_slider",
            "player_dock_audio",
            "player_dock_audio",
            "player_dock_subtitles",
            "player_dock_audio",
            "player_dock_speed",
            "btn_rotate_screen",
            "player_dock_display",
            "gesture_zone_center",
            "gesture_zone_center",
            "player_pip_button",
            "player_seek_slider",
            "player_queue_button",
            "player_play_pause_button",
            "player_dock_quality",
            "player_dock_tools",
            "player_lock_button",
            "player_more_button",
            "player_dock_tools",
            "player_dock_tools",
            "player_cast_button",
            "player_more_button"
        )

        expectedTargetTags.forEachIndexed { idx, tag ->
            composeRule.waitForIdle()
            assertWalkthroughStepNonOverlappingAndInsideBounds(tag)
            if (idx < expectedTargetTags.lastIndex) {
                composeRule.onNodeWithTag("walkthrough_next_button", useUnmergedTree = true)
                    .assertIsDisplayed()
                    .performClick()
            } else {
                composeRule.onNodeWithTag("walkthrough_finish_button", useUnmergedTree = true)
                    .assertIsDisplayed()
                    .performClick()
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("walkthrough_completion_screen", useUnmergedTree = true).assertIsDisplayed()
    }
}
