package com.prismplay

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.local.ApexPlayerDatabase
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.data.repository.PlayerRepository
import com.prismplay.player.PlaybackResumePolicy
import com.prismplay.ui.screens.HomeScreen
import com.prismplay.ui.theme.ApexPlayerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class ContinueWatchingAuditRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: ApexPlayerDatabase
    private lateinit var repository: PlayerRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(context, ApexPlayerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PlayerRepository(context, database = db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `start halfway resume complete and explicit restart persist cleanly without stale position`() = runBlocking {
        val uri = "content://media/external/video/777"
        val title = "SciFi Series S01E03"
        val duration = 1_800_000L

        // Start watching & exit halfway
        repository.recordProgress(uri, title, duration, 600_000L, isStream = false)
        var cw = repository.continueWatching.first()
        assertEquals(1, cw.size)
        assertEquals(600_000L, cw.first().lastPositionMs)
        assertFalse(cw.first().isCompleted)

        // Accidental 0ms close without allowResetToZero must preserve halfway progress
        repository.recordProgress(uri, title, duration, 0L, isStream = false)
        assertEquals(600_000L, repository.getHistoryEntry(uri)?.lastPositionMs)

        // Explicit restart MUST clear saved position to 0L
        repository.recordProgress(uri, title, duration, 0L, isStream = false, allowResetToZero = true)
        assertEquals(0L, repository.getHistoryEntry(uri)?.lastPositionMs)
        assertTrue(repository.continueWatching.first().isEmpty())

        // Re-watch halfway, then watch to completion -> removed from Continue Watching
        repository.recordProgress(uri, title, duration, 900_000L, isStream = false)
        assertEquals(1, repository.continueWatching.first().size)
        repository.recordProgress(uri, title, duration, 1_799_000L, isStream = false)
        val completedEntry = repository.getHistoryEntry(uri)
        assertNotNull(completedEntry)
        assertTrue(completedEntry!!.isCompleted)
        assertTrue(repository.continueWatching.first().isEmpty())
    }

    @Test
    fun `remove from Continue Watching clears entry without deleting history row`() = runBlocking {
        val uri = "content://media/external/video/555"
        repository.recordProgress(uri, "Travel Vlog", 600_000L, 180_000L, isStream = false)
        assertEquals(1, repository.continueWatching.first().size)

        repository.dismissFromContinueWatching(uri)
        assertTrue(repository.continueWatching.first().isEmpty())
        val entry = repository.getHistoryEntry(uri)
        assertNotNull(entry)
        assertEquals(0L, entry!!.lastPositionMs)
        assertFalse(entry.isCompleted)
    }

    @Test
    fun `clear Continue Watching resets all in-progress entries without deleting history or completed items`() = runBlocking {
        val uriInProgress1 = "content://media/external/video/801"
        val uriInProgress2 = "https://cdn.example.com/movie.mp4"
        val uriCompleted = "content://media/external/video/802"

        repository.recordProgress(uriInProgress1, "In Progress One", 600_000L, 120_000L, isStream = false)
        repository.recordProgress(uriInProgress2, "In Progress Two", 900_000L, 300_000L, isStream = true)
        repository.recordProgress(uriCompleted, "Completed Movie", 600_000L, 599_000L, isStream = false)

        assertEquals(2, repository.continueWatching.first().size)

        repository.clearContinueWatching()

        assertTrue(repository.continueWatching.first().isEmpty())
        val first = repository.getHistoryEntry(uriInProgress1)
        val second = repository.getHistoryEntry(uriInProgress2)
        val completed = repository.getHistoryEntry(uriCompleted)
        assertNotNull(first)
        assertNotNull(second)
        assertNotNull(completed)
        assertEquals(0L, first!!.lastPositionMs)
        assertFalse(first.isCompleted)
        assertEquals(0L, second!!.lastPositionMs)
        assertFalse(second.isCompleted)
        assertTrue(completed!!.isCompleted)
    }

    @Test
    fun `deduplication ordering throttling episode parsing and edge cases behave correctly`() {
        val entries = listOf(
            WatchHistoryEntity(
                uri = "https://cdn.example.com/show.m3u8/",
                title = "Show S01E02",
                durationMs = 1_200_000L,
                lastPositionMs = 300_000L,
                updatedAt = 200L,
                isStream = true
            ),
            WatchHistoryEntity(
                uri = "https://cdn.example.com/show.m3u8",
                title = "Show S01E02",
                durationMs = 1_200_000L,
                lastPositionMs = 450_000L,
                updatedAt = 500L,
                isStream = true
            ),
            WatchHistoryEntity(
                uri = "content://media/external/video/completed",
                title = "Done Movie",
                durationMs = 1_200_000L,
                lastPositionMs = 900_000L,
                updatedAt = 999L,
                isCompleted = true
            ),
            WatchHistoryEntity(
                uri = "content://media/external/video/short",
                title = "Short Clip",
                durationMs = 5_000L,
                lastPositionMs = 2_500L,
                updatedAt = 400L,
                isCompleted = false
            ),
            WatchHistoryEntity(
                uri = "https://stream.example.com/unknown_dur.mp4",
                title = "Unknown Duration Episode 4",
                durationMs = 0L,
                lastPositionMs = 45_000L,
                updatedAt = 300L,
                isStream = true
            )
        )
        val deduped = PlaybackResumePolicy.deduplicateContinueWatching(entries)
        assertEquals(3, deduped.size)
        assertEquals(450_000L, deduped[0].lastPositionMs) // newest duplicate wins
        assertEquals("Short Clip", deduped[1].title)
        assertEquals("Unknown Duration Episode 4", deduped[2].title)

        // Write throttling skips < 1.5s deltas unless forced or completed
        assertTrue(
            PlaybackResumePolicy.shouldThrottleProgressWrite(
                lastWrittenUri = "u1",
                lastWrittenPosMs = 10_000L,
                lastWrittenDurationMs = 100_000L,
                newUri = "u1",
                newPosMs = 10_800L,
                newDurationMs = 100_000L,
                isCompleted = false
            )
        )
        assertFalse(
            PlaybackResumePolicy.shouldThrottleProgressWrite(
                lastWrittenUri = "u1",
                lastWrittenPosMs = 10_000L,
                lastWrittenDurationMs = 100_000L,
                newUri = "u1",
                newPosMs = 12_000L,
                newDurationMs = 100_000L,
                isCompleted = false
            )
        )
        assertFalse(
            PlaybackResumePolicy.shouldThrottleProgressWrite(
                lastWrittenUri = "u1",
                lastWrittenPosMs = 10_000L,
                lastWrittenDurationMs = 100_000L,
                newUri = "u1",
                newPosMs = 10_200L,
                newDurationMs = 100_000L,
                isCompleted = false,
                force = true
            )
        )

        // Episode badge parsing
        val (title1, badge1) = PlaybackResumePolicy.parseEpisodeLabel("Breaking Bad S02E05.mkv")
        assertTrue(title1.startsWith("Breaking Bad"))
        assertEquals("S2 • E5", badge1)

        val (title2, badge2) = PlaybackResumePolicy.parseEpisodeLabel("History Lecture Episode 4")
        assertEquals("History Lecture", title2)
        assertEquals("Ep 4", badge2)

        val (title3, badge3) = PlaybackResumePolicy.parseEpisodeLabel("Alpine Documentary 4K")
        assertEquals("Alpine Documentary 4K", title3)
        assertNull(badge3)
    }

    @Test
    fun `home screen renders episode badge missing media badge and invokes restart callback`() {
        val episodeEntry = WatchHistoryEntity(
            uri = "content://media/external/video/901",
            title = "Cosmos S01E03",
            durationMs = 2_400_000L,
            lastPositionMs = 600_000L,
            isStream = false
        )
        val missingEntry = WatchHistoryEntity(
            uri = "content://media/external/video/deleted_999",
            title = "Deleted Clip",
            durationMs = 300_000L,
            lastPositionMs = 90_000L,
            isStream = false
        )
        var restartedEntry: WatchHistoryEntity? = null

        composeRule.setContent {
            ApexPlayerTheme {
                HomeScreen(
                    continueWatching = listOf(episodeEntry, missingEntry),
                    history = listOf(episodeEntry, missingEntry),
                    localVideos = listOf(
                        MediaItemModel(
                            uri = episodeEntry.uri,
                            title = episodeEntry.title,
                            durationMs = episodeEntry.durationMs,
                            isStream = false
                        )
                    ),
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
                    onRestartContinueWatching = { restartedEntry = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("2 in progress", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Cosmos", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("S1 • E3", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("MISSING", useUnmergedTree = true).assertIsDisplayed()

        composeRule.onNodeWithTag("home_restart_last_button", useUnmergedTree = true).performClick()
        assertEquals(episodeEntry.uri, restartedEntry?.uri)
    }
}
