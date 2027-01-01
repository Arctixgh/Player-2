package com.prismplay

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.player.QueueSourceType
import com.prismplay.ui.screens.LibraryMediaFilter
import com.prismplay.ui.screens.LibraryViewMode
import com.prismplay.ui.screens.VideoLibraryScreen
import com.prismplay.ui.screens.buildLibraryFolderSummaries
import com.prismplay.ui.screens.computeLibraryGridColumns
import com.prismplay.ui.screens.formatLibraryRemainingTime
import com.prismplay.ui.screens.resolveLibraryContinueSuggestion
import com.prismplay.ui.theme.ApexPlayerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class VideoLibraryOverhaulRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleVideos(): List<MediaItemModel> = listOf(
        MediaItemModel(
            uri = "content://media/video/1",
            title = "Episode 01 - Arrival",
            durationMs = 2_400_000L, // 40m
            sizeBytes = 512L * 1024L * 1024L,
            resolution = "1080p",
            folderName = "SciFi Series",
            format = "MKV",
            dateAddedSec = 300L
        ),
        MediaItemModel(
            uri = "content://media/video/2",
            title = "Episode 02 - Orbit",
            durationMs = 2_700_000L, // 45m
            sizeBytes = 640L * 1024L * 1024L,
            resolution = "1080p",
            folderName = "SciFi Series",
            format = "MKV",
            dateAddedSec = 200L
        ),
        MediaItemModel(
            uri = "content://media/video/3",
            title = "Alpine Documentary",
            durationMs = 3_600_000L, // 60m
            sizeBytes = 1_200L * 1024L * 1024L,
            resolution = "4K",
            folderName = "Documentaries",
            format = "MP4",
            dateAddedSec = 100L
        )
    )

    @Test
    fun `computeLibraryGridColumns adapts across portrait landscape and tablet`() {
        assertEquals(2, computeLibraryGridColumns(412.dp, LibraryViewMode.GRID))
        assertEquals(3, computeLibraryGridColumns(720.dp, LibraryViewMode.GRID))
        assertEquals(4, computeLibraryGridColumns(1024.dp, LibraryViewMode.GRID))

        assertEquals(2, computeLibraryGridColumns(412.dp, LibraryViewMode.FOLDERS))
        assertEquals(3, computeLibraryGridColumns(800.dp, LibraryViewMode.FOLDERS))

        assertEquals(1, computeLibraryGridColumns(412.dp, LibraryViewMode.LIST))
        assertEquals(2, computeLibraryGridColumns(720.dp, LibraryViewMode.LIST))
    }

    @Test
    fun `buildLibraryFolderSummaries aggregates counts duration and active progress`() {
        val items = sampleVideos()
        val history = mapOf(
            "content://media/video/2" to WatchHistoryEntity(
                uri = "content://media/video/2",
                title = "Episode 02 - Orbit",
                durationMs = 2_700_000L,
                lastPositionMs = 1_350_000L,
                isCompleted = false
            )
        )

        val summaries = buildLibraryFolderSummaries(items, history)
        assertEquals(2, summaries.size)
        val docs = summaries.first { it.folderName == "Documentaries" }
        val scifi = summaries.first { it.folderName == "SciFi Series" }

        assertEquals(1, docs.videoCount)
        assertEquals(2, scifi.videoCount)
        assertEquals(5_100_000L, scifi.totalDurationMs)
        assertEquals(1, scifi.inProgressCount)
        assertEquals(1, scifi.nextPlayIndex) // points to Episode 02 which is in progress
    }

    @Test
    fun `resolveLibraryContinueSuggestion resolves active session and next episode`() {
        val items = sampleVideos()
        val history = listOf(
            WatchHistoryEntity(
                uri = "content://media/video/1",
                title = "Episode 01 - Arrival",
                durationMs = 2_400_000L,
                lastPositionMs = 1_200_000L,
                updatedAt = 5_000L,
                isCompleted = false
            )
        )

        val suggestion = resolveLibraryContinueSuggestion(
            scopedItems = items,
            allItems = items,
            watchHistory = history,
            selectedFolder = "All Folders",
            selectedMediaFilter = LibraryMediaFilter.ALL
        )
        assertNotNull(suggestion)
        assertEquals("content://media/video/1", suggestion!!.currentItem.uri)
        assertEquals("content://media/video/2", suggestion.nextItem?.uri)
        assertEquals(1, suggestion.nextIndex)
        assertEquals("20m left", formatLibraryRemainingTime(2_400_000L, 1_200_000L))
    }

    @Test
    fun `portrait library switches between Grid Folders drill-down and List views`() {
        val videos = sampleVideos()
        composeRule.setContent {
            ApexPlayerTheme {
                VideoLibraryScreen(
                    videos = videos,
                    audioItems = emptyList(),
                    favorites = emptyList(),
                    playlists = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    hasMediaPermission = true,
                    onRequestMediaPermission = {},
                    onPlayVideo = { _, _, _, _ -> },
                    onToggleFavorite = {},
                    onAddToPlaylist = { _, _ -> },
                    onCreatePlaylist = {},
                    onRefresh = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_media_grid").assertIsDisplayed()
        composeRule.onNodeWithText("Episode 01 - Arrival", useUnmergedTree = true).assertIsDisplayed()

        // Switch to Folders view
        composeRule.onNodeWithTag("library_view_folders").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_folder_card_SciFi Series").assertIsDisplayed()
        composeRule.onNodeWithTag("library_folder_card_Documentaries").assertIsDisplayed()

        // Drill into SciFi Series folder
        composeRule.onNodeWithTag("library_folder_card_SciFi Series").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_folder_breadcrumb").assertIsDisplayed()
        composeRule.onNodeWithText("Episode 01 - Arrival", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Alpine Documentary", useUnmergedTree = true).assertDoesNotExist()

        // Switch to List view inside folder
        composeRule.onNodeWithTag("library_view_list").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Episode 02 - Orbit", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w840dp-h390dp")
    fun `compact landscape library shows compact bar and one-tap Resume plus Next Up`() {
        val videos = sampleVideos()
        val history = listOf(
            WatchHistoryEntity(
                uri = "content://media/video/1",
                title = "Episode 01 - Arrival",
                durationMs = 2_400_000L,
                lastPositionMs = 1_320_000L, // 22m watched, 18m left
                updatedAt = 9_000L,
                isCompleted = false
            )
        )
        var resumedUri = ""
        var resumedStartMs = -1L
        var resumedSource: QueueSourceType? = null

        composeRule.setContent {
            ApexPlayerTheme {
                VideoLibraryScreen(
                    videos = videos,
                    audioItems = emptyList(),
                    favorites = emptyList(),
                    playlists = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 72.dp,
                    hasMediaPermission = true,
                    onRequestMediaPermission = {},
                    onPlayVideo = { _, _, _, _ -> },
                    onToggleFavorite = {},
                    onAddToPlaylist = { _, _ -> },
                    onCreatePlaylist = {},
                    onRefresh = {},
                    watchHistory = history,
                    onResumeQueue = { queue, idx, srcType, _, startMs ->
                        resumedUri = queue[idx].uri
                        resumedStartMs = startMs
                        resumedSource = srcType
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_compact_landscape_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("library_continue_banner").assertIsDisplayed()

        // Tap Resume
        composeRule.onNodeWithTag("library_resume_button").performClick()
        assertEquals("content://media/video/1", resumedUri)
        assertEquals(1_320_000L, resumedStartMs)
        assertEquals(QueueSourceType.LOCAL_LIBRARY, resumedSource)

        // Tap one-tap Next Up
        composeRule.onNodeWithTag("library_play_next_button").performClick()
        assertEquals("content://media/video/2", resumedUri)
        assertEquals(0L, resumedStartMs)

        // Session details are hidden at rest and expand on tap
        composeRule.onNodeWithTag("library_continue_details_panel", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("library_continue_details_toggle", useUnmergedTree = true)
            .assertIsDisplayed()
            .performClick()
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_continue_details_panel", useUnmergedTree = true).assertIsDisplayed()
    }
}
