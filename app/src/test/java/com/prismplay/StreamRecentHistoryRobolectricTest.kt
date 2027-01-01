package com.prismplay

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.local.ApexPlayerDatabase
import com.prismplay.data.repository.PlayerRepository
import com.prismplay.ui.screens.OnlineStreamScreen
import com.prismplay.ui.theme.ApexPlayerTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class StreamRecentHistoryRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var database: ApexPlayerDatabase
    private lateinit var repository: PlayerRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, ApexPlayerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PlayerRepository(context = context, database = database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `recordStreamOpened saves live HLS m3u8 stream to history without polluting continue watching`() {
        runBlocking {
            val hlsUrl = "https://example.com/live/master.m3u8"
            repository.recordStreamOpened(hlsUrl, "Live News HLS")

            val history = repository.history.first()
            val entry = history.firstOrNull { it.uri == hlsUrl }
            assertNotNull(entry)
            assertEquals("Live News HLS", entry!!.title)
            assertTrue(entry.isStream)
            assertEquals(0L, entry.durationMs)
            assertEquals(0L, entry.lastPositionMs)

            val continueWatching = repository.continueWatching.first()
            assertTrue(continueWatching.none { it.uri == hlsUrl })
        }
    }

    @Test
    fun `recordStreamOpened preserves existing VOD resume progress and updates title`() {
        runBlocking {
            val vodUrl = "https://example.com/vod/movie.m3u8"
            repository.recordProgress(
                uri = vodUrl,
                title = "Initial Title",
                durationMs = 600_000L,
                positionMs = 120_000L,
                isStream = true
            )
            val before = repository.getHistoryEntry(vodUrl)!!
            Thread.sleep(5)

            repository.recordStreamOpened(vodUrl, "Updated Movie Title")

            val after = repository.getHistoryEntry(vodUrl)!!
            assertEquals("Updated Movie Title", after.title)
            assertEquals(600_000L, after.durationMs)
            assertEquals(120_000L, after.lastPositionMs)
            assertTrue(after.isStream)
            assertTrue(after.updatedAt >= before.updatedAt)
        }
    }

    @Test
    fun `OnlineStreamScreen renders newly recorded HLS stream under Recent Streams`() {
        val hlsUrl = "https://example.com/sports/index.m3u8"
        val history = runBlocking {
            repository.recordStreamOpened(hlsUrl, "Sports HD")
            repository.history.first()
        }

        composeRule.setContent {
            ApexPlayerTheme {
                OnlineStreamScreen(
                    bookmarks = emptyList(),
                    history = history,
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    onPlayStream = { _, _, _ -> },
                    onAddBookmark = { _, _, _, _, _ -> },
                    onDeleteBookmark = {},
                    onDeleteHistoryItem = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("online_stream_screen")
            .performScrollToNode(hasText("Recent Streams"))
        composeRule.onNodeWithText("Recent Streams").assertIsDisplayed()
        composeRule.onNodeWithText("Sports HD").assertIsDisplayed()
    }
}
