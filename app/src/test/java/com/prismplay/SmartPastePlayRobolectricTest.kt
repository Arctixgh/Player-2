package com.prismplay

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.local.ApexPlayerDatabase
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.data.repository.PlayerRepository
import com.prismplay.ui.screens.OnlineStreamScreen
import com.prismplay.ui.screens.formatCompactStreamUrl
import com.prismplay.ui.screens.parseClipboardStreamCandidate
import com.prismplay.ui.screens.resolveStreamProtocolLabel
import com.prismplay.ui.theme.ApexPlayerTheme
import org.junit.After
import org.junit.Assert.assertEquals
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
class SmartPastePlayRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: ApexPlayerDatabase
    private lateinit var repository: PlayerRepository
    private lateinit var clipboardManager: ClipboardManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboardManager.setPrimaryClip(ClipData.newPlainText("", ""))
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
    fun `parseClipboardStreamCandidate extracts valid stream URLs from noisy clipboard text and rejects invalid text`() {
        val parsed = parseClipboardStreamCandidate(
            "Watch live: https://cdn.example.com/channels/world_news/master.m3u8?token=abc123!"
        )
        assertNotNull(parsed)
        assertEquals("https://cdn.example.com/channels/world_news/master.m3u8?token=abc123", parsed!!.url)
        assertEquals("HLS", parsed.protocolLabel)
        assertEquals("world news", parsed.suggestedTitle)

        assertEquals("DASH", resolveStreamProtocolLabel("https://example.com/vod/manifest.mpd"))
        assertEquals("RTSP", resolveStreamProtocolLabel("rtsp://cam.example.com:554/stream1"))
        assertEquals("example.com/.../index.m3u8", formatCompactStreamUrl("https://example.com/very/long/nested/channel/path/index.m3u8"))

        assertNull(parseClipboardStreamCandidate("just some plain text without url"))
        assertNull(parseClipboardStreamCandidate("https://"))
    }

    @Test
    fun `opening OnlineStreamScreen automatically detects and parses clipboard stream URL and shows animated protocol badge`() {
        val copiedUrl = "https://cdn.example.com/live/sports_feed/master.m3u8"
        clipboardManager.setPrimaryClip(
            ClipData.newPlainText("stream", "Stream link -> $copiedUrl")
        )
        var playedUrl: String? = null

        composeRule.setContent {
            ApexPlayerTheme {
                OnlineStreamScreen(
                    bookmarks = emptyList(),
                    history = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    onPlayStream = { url, _, _ -> playedUrl = url },
                    onAddBookmark = { _, _, _, _, _ -> },
                    onDeleteBookmark = {},
                    onDeleteHistoryItem = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.waitForIdle()

        // Smart Paste-and-Play card + protocol badge appear automatically
        composeRule.onNodeWithTag("smart_paste_play_card").assertIsDisplayed()
        composeRule.onNodeWithTag("smart_paste_protocol_badge", useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasText("HLS")))

        // Composer input is auto-populated with parsed URL
        composeRule.onNodeWithTag("stream_url_input").assert(
            hasAnyDescendant(hasText(copiedUrl))
        )

        // Tapping Smart Paste card triggers immediate playback
        composeRule.onNodeWithTag("smart_paste_play_card").performClick()
        composeRule.waitForIdle()
        assertEquals(copiedUrl, playedUrl)
    }

    @Test
    fun `horizontal recent stream URLs strip sits right above composer and reloads stream in one tap`() {
        val recentHistory = listOf(
            WatchHistoryEntity(
                uri = "https://alpha.example.com/live/news.m3u8",
                title = "Alpha News",
                durationMs = 0L,
                lastPositionMs = 0L,
                updatedAt = 3000L,
                isStream = true
            ),
            WatchHistoryEntity(
                uri = "https://beta.example.com/vod/feature.mpd",
                title = "Beta Cinema",
                durationMs = 0L,
                lastPositionMs = 0L,
                updatedAt = 2000L,
                isStream = true
            ),
            WatchHistoryEntity(
                uri = "rtsp://gamma.example.com:554/cam1",
                title = "Gamma Cam",
                durationMs = 0L,
                lastPositionMs = 0L,
                updatedAt = 1000L,
                isStream = true
            )
        )
        var reloadedUrl: String? = null
        var reloadedTitle: String? = null

        composeRule.setContent {
            ApexPlayerTheme {
                OnlineStreamScreen(
                    bookmarks = emptyList(),
                    history = recentHistory,
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    onPlayStream = { url, title, _ ->
                        reloadedUrl = url
                        reloadedTitle = title
                    },
                    onAddBookmark = { _, _, _, _, _ -> },
                    onDeleteBookmark = {},
                    onDeleteHistoryItem = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("recent_stream_urls_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("recent_stream_url_chip_0").assertIsDisplayed()

        // Verify strip appears vertically above the composer URL input
        val stripBottom = composeRule.onNodeWithTag("recent_stream_urls_strip")
            .fetchSemanticsNode().boundsInRoot.bottom
        val composerTop = composeRule.onNodeWithTag("stream_url_input")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue("Recent URL strip should sit above the composer", stripBottom <= composerTop + 24f)

        // Scroll horizontally and tap the third recent stream URL chip for instant reload
        composeRule.onNodeWithTag("recent_stream_urls_strip").performScrollToIndex(2)
        composeRule.onNodeWithTag("recent_stream_url_chip_2").performClick()
        composeRule.waitForIdle()

        assertEquals("rtsp://gamma.example.com:554/cam1", reloadedUrl)
        assertEquals("Gamma Cam", reloadedTitle)
        composeRule.onNodeWithTag("stream_url_input").assert(
            hasAnyDescendant(hasText("rtsp://gamma.example.com:554/cam1"))
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = "w915dp-h412dp")
    fun `smart paste card and recent stream URL strip remain tidy and visible in landscape`() {
        val copiedUrl = "https://stream.example.org/dash/manifest.mpd"
        clipboardManager.setPrimaryClip(ClipData.newPlainText("url", copiedUrl))
        val history = listOf(
            WatchHistoryEntity(
                uri = "https://recent.example.org/live.m3u8",
                title = "Recent Live",
                durationMs = 0L,
                lastPositionMs = 0L,
                updatedAt = 1000L,
                isStream = true
            )
        )

        composeRule.setContent {
            ApexPlayerTheme {
                OnlineStreamScreen(
                    bookmarks = emptyList(),
                    history = history,
                    topNavClearance = 0.dp,
                    bottomNavClearance = 48.dp,
                    onPlayStream = { _, _, _ -> },
                    onAddBookmark = { _, _, _, _, _ -> },
                    onDeleteBookmark = {},
                    onDeleteHistoryItem = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("smart_paste_play_card").assertIsDisplayed()
        composeRule.onNodeWithTag("smart_paste_protocol_badge", useUnmergedTree = true)
            .assertIsDisplayed()
            .assert(hasAnyDescendant(hasText("DASH")))
        composeRule.onNodeWithTag("recent_stream_urls_strip").assertIsDisplayed()
    }
}
