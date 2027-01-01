package com.prismplay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.ui.screens.HomeScreen
import com.prismplay.ui.screens.ResumeLastHeroCard
import com.prismplay.ui.theme.ApexPlayerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class HomeContinueWatchingRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val primaryEntry = WatchHistoryEntity(
        uri = "content://media/external/video/101",
        title = "Alpine Documentary 4K",
        durationMs = 1_800_000L,
        lastPositionMs = 420_000L,
        isStream = false
    )

    private val secondaryEntry = WatchHistoryEntity(
        uri = "https://cdn.example.com/live/concert.m3u8",
        title = "Live Concert Replay",
        durationMs = 900_000L,
        lastPositionMs = 120_000L,
        isStream = true
    )

    @Test
    fun `portrait home shows resume last hero card and fires resume restart dismiss actions`() {
        val playedCalls = mutableListOf<Pair<String, Long>>()
        val dismissedUris = mutableListOf<String>()

        composeRule.setContent {
            ApexPlayerTheme {
                HomeScreen(
                    continueWatching = listOf(primaryEntry, secondaryEntry),
                    history = listOf(primaryEntry, secondaryEntry),
                    localVideos = emptyList(),
                    localAudio = emptyList(),
                    favorites = emptyList(),
                    curatedStreams = emptyList(),
                    isDarkTheme = true,
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    hasMediaPermission = true,
                    onRequestMediaPermission = {},
                    onToggleTheme = {},
                    onPlayMedia = { uri, _, startPos, _, _ ->
                        playedCalls += uri to startPos
                    },
                    onToggleFavorite = { _, _, _, _, _ -> },
                    onNavigateToOnline = {},
                    onNavigateToIptv = {},
                    onNavigateToLibrary = {},
                    onNavigateToPlaylists = {},
                    onNavigateToSettings = {},
                    onDismissContinueWatching = { uri ->
                        dismissedUris += uri
                    }
                )
            }
        }
        composeRule.waitForIdle()

        val heroCardNode = composeRule.onNodeWithTag("home_resume_last_card", useUnmergedTree = true)
        heroCardNode.assertIsDisplayed()
        val density = composeRule.density.density
        val heroHeightDp = heroCardNode.fetchSemanticsNode().boundsInRoot.height / density
        val summaryNode = composeRule.onNodeWithTag("home_resume_details_toggle", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val resumeBtnNode = composeRule.onNodeWithTag("home_resume_last_button", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val restartBtnNode = composeRule.onNodeWithTag("home_restart_last_button", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val favoriteBtnNode = composeRule.onNodeWithTag("home_favorite_last_button", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val dismissBtnNode = composeRule.onNodeWithTag("home_dismiss_last_button", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val summaryToActionsGapDp = (resumeBtnNode.top - summaryNode.bottom) / density
        assertTrue(
            "Expected tight summary-to-actions gap <= 24.dp (bar + spacing), got ${summaryToActionsGapDp}dp",
            summaryToActionsGapDp in 0f..24f
        )
        assertTrue(
            "Expected all portrait action buttons aligned on one row",
            kotlin.math.abs(resumeBtnNode.top - restartBtnNode.top) <= 2f * density &&
                kotlin.math.abs(resumeBtnNode.top - favoriteBtnNode.top) <= 2f * density &&
                kotlin.math.abs(resumeBtnNode.top - dismissBtnNode.top) <= 2f * density
        )
        assertTrue(
            "Expected portrait hero card height <= 270.dp in Robolectric fallback font metrics, got ${heroHeightDp}dp",
            heroHeightDp <= 270f
        )
        composeRule.onNodeWithText("RESUME LAST", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Alpine Documentary 4K", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("07:00 / 30:00 · 23% · 23:00 left", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("home_resume_last_button", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("home_restart_last_button", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("home_dismiss_last_button", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()

        assertEquals(
            listOf(
                primaryEntry.uri to 420_000L,
                primaryEntry.uri to 0L
            ),
            playedCalls
        )
        assertEquals(listOf(primaryEntry.uri), dismissedUris)

        // Verify remaining Continue Watching card in LazyRow exposes Resume, Restart, and Dismiss
        composeRule.onNodeWithTag("home_cw_card_0", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("home_cw_resume_0", useUnmergedTree = true).performClick()
        composeRule.onNodeWithTag("home_cw_restart_0", useUnmergedTree = true).performClick()
        composeRule.onNodeWithTag("home_cw_dismiss_0", useUnmergedTree = true).performClick()

        assertEquals(
            listOf(
                primaryEntry.uri to 420_000L,
                primaryEntry.uri to 0L,
                secondaryEntry.uri to 120_000L,
                secondaryEntry.uri to 0L
            ),
            playedCalls
        )
        assertEquals(listOf(primaryEntry.uri, secondaryEntry.uri), dismissedUris)
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-land")
    fun `landscape resume last hero card uses compact single-band layout with all actions accessible`() {
        var resumeCount = 0
        var restartCount = 0
        var dismissCount = 0

        composeRule.setContent {
            ApexPlayerTheme {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    ResumeLastHeroCard(
                        entry = primaryEntry,
                        isFavorite = false,
                        onResume = { resumeCount++ },
                        onRestart = { restartCount++ },
                        onDismiss = { dismissCount++ },
                        onToggleFavorite = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_resume_last_landscape_layout", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("home_resume_last_portrait_layout", useUnmergedTree = true).assertDoesNotExist()

        val cardNode = composeRule.onNodeWithTag("home_resume_last_card", useUnmergedTree = true)
        cardNode.assertIsDisplayed()
        val bounds = cardNode.fetchSemanticsNode().boundsInRoot
        val landscapeRowNode = composeRule.onNodeWithTag("home_resume_last_landscape_layout", useUnmergedTree = true)
            .fetchSemanticsNode()
        val childDebug = landscapeRowNode.children.joinToString(", ") { child ->
            val b = child.boundsInRoot
            "${b.width / composeRule.density.density}x${b.height / composeRule.density.density}"
        }
        val heightDp = bounds.height / composeRule.density.density
        val widthDp = bounds.width / composeRule.density.density
        assertTrue(
            "Expected wide landscape card width >= 600.dp and compact height <= 160.dp, got ${widthDp}dp x ${heightDp}dp (row=${landscapeRowNode.boundsInRoot.height / composeRule.density.density}dp, children=[$childDebug])",
            widthDp >= 600f && heightDp <= 160f
        )

        composeRule.onNodeWithTag("home_resume_last_button", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("home_restart_last_button", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.onNodeWithTag("home_dismiss_last_button", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()

        assertEquals(1, resumeCount)
        assertEquals(1, restartCount)
        assertEquals(1, dismissCount)
    }

    @Test
    fun `continue watching cards keep details collapsed at rest and reveal them on tap`() {
        composeRule.setContent {
            ApexPlayerTheme {
                HomeScreen(
                    continueWatching = listOf(primaryEntry, secondaryEntry),
                    history = listOf(primaryEntry, secondaryEntry),
                    localVideos = emptyList(),
                    localAudio = emptyList(),
                    favorites = emptyList(),
                    curatedStreams = emptyList(),
                    isDarkTheme = true,
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    hasMediaPermission = true,
                    onRequestMediaPermission = {},
                    onToggleTheme = {},
                    onPlayMedia = { _, _, _, _, _ -> },
                    onToggleFavorite = { _, _, _, _, _ -> },
                    onNavigateToOnline = {},
                    onNavigateToIptv = {},
                    onNavigateToLibrary = {},
                    onNavigateToPlaylists = {},
                    onNavigateToSettings = {},
                    onDismissContinueWatching = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Hero card details collapsed at rest
        composeRule.onNodeWithTag("home_resume_details_panel", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("home_resume_details_toggle", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_resume_details_panel", useUnmergedTree = true).assertIsDisplayed()

        // Queue card details collapsed at rest and expand on tap
        composeRule.onNodeWithTag("home_resume_details_toggle", useUnmergedTree = true).performClick()
        composeRule.mainClock.advanceTimeBy(350L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_cw_card_0", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("home_cw_details_panel_0", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("home_cw_details_toggle_0", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.mainClock.advanceTimeBy(450L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_cw_details_panel_0", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `clear all button opens confirmation dialog and invokes callback only when confirmed`() {
        var clearCalls = 0
        composeRule.setContent {
            ApexPlayerTheme {
                HomeScreen(
                    continueWatching = listOf(primaryEntry, secondaryEntry),
                    history = listOf(primaryEntry, secondaryEntry),
                    localVideos = emptyList(),
                    localAudio = emptyList(),
                    favorites = emptyList(),
                    curatedStreams = emptyList(),
                    isDarkTheme = true,
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    hasMediaPermission = true,
                    onRequestMediaPermission = {},
                    onToggleTheme = {},
                    onPlayMedia = { _, _, _, _, _ -> },
                    onToggleFavorite = { _, _, _, _, _ -> },
                    onNavigateToOnline = {},
                    onNavigateToIptv = {},
                    onNavigateToLibrary = {},
                    onNavigateToPlaylists = {},
                    onNavigateToSettings = {},
                    onClearContinueWatching = { clearCalls++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_cw_clear_all_button", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Clear Continue Watching?", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("home_cw_clear_cancel_button", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertEquals(0, clearCalls)

        composeRule.onNodeWithTag("home_cw_clear_all_button", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_cw_clear_confirm_button", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        assertEquals(1, clearCalls)
    }
}
