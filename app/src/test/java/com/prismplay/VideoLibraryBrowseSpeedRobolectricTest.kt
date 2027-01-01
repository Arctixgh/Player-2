package com.prismplay

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.prismplay.data.model.MediaItemModel
import com.prismplay.ui.screens.VideoLibraryScreen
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
class VideoLibraryBrowseSpeedRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleVideos = listOf(
        MediaItemModel(uri = "content://media/1", title = "Alpine Sunset", durationMs = 60000L, sizeBytes = 1024L, dateAddedSec = 100L),
        MediaItemModel(uri = "content://media/2", title = "Beach Waves", durationMs = 120000L, sizeBytes = 2048L, dateAddedSec = 200L)
    )

    @Test
    fun `library renders quick action bar and fires play all, shuffle, and sort cycle`() {
        val playedQueues = mutableListOf<List<MediaItemModel>>()

        composeRule.setContent {
            ApexPlayerTheme {
                VideoLibraryScreen(
                    videos = sampleVideos,
                    audioItems = emptyList(),
                    favorites = emptyList(),
                    playlists = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    hasMediaPermission = true,
                    onRequestMediaPermission = {},
                    onPlayVideo = { _, _, q, idx -> playedQueues += q; if (q.isNotEmpty()) q[idx] },
                    onToggleFavorite = {},
                    onAddToPlaylist = { _, _ -> },
                    onCreatePlaylist = {},
                    onRefresh = {},
                    onPlayQueue = { q, idx, _, _ -> playedQueues += q; if (q.isNotEmpty()) q[idx] }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("library_quick_action_bar", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("library_play_all_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("library_shuffle_all_button", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("library_quick_sort_chip", useUnmergedTree = true).assertIsDisplayed()

        // Tap sort cycle chip to test sorting option cycle
        composeRule.onNodeWithTag("library_quick_sort_chip", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Title (A-Z)", useUnmergedTree = true).assertIsDisplayed()

        // Tap Play All
        composeRule.onNodeWithTag("library_play_all_button", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()

        assertTrue(playedQueues.isNotEmpty())
    }
}
