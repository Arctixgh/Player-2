package com.prismplay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.ui.screens.IptvQuickAccessStrip
import com.prismplay.ui.screens.QuickAccessChannelItem
import com.prismplay.ui.theme.ApexPlayerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IptvQuickAccessStripRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val baseNowMs = 1_760_000_000_000L

    private fun sampleRecents(): List<IptvRecentChannelEntity> = listOf(
        IptvRecentChannelEntity(
            id = 1L,
            streamUrl = "https://example.com/news-hd.m3u8",
            channelKey = "ch_news",
            playlistId = 10L,
            name = "World News HD",
            groupTitle = "News",
            tvgId = "world.news",
            watchedAt = baseNowMs - 60_000L
        ),
        IptvRecentChannelEntity(
            id = 2L,
            streamUrl = "https://example.com/sports-1.m3u8",
            channelKey = "ch_sports",
            playlistId = 10L,
            name = "Apex Sports 1",
            groupTitle = "Sports",
            tvgId = "apex.sports",
            watchedAt = baseNowMs - 300_000L
        )
    )

    private fun sampleFavorites(): List<IptvFavoriteEntity> = listOf(
        IptvFavoriteEntity(
            id = 100L,
            streamUrl = "https://example.com/cinema-4k.m3u8",
            channelKey = "ch_cinema",
            playlistId = 10L,
            name = "Cinema 4K",
            groupTitle = "Movies",
            tvgId = "cinema.4k",
            addedAt = baseNowMs - 10_000L
        ),
        IptvFavoriteEntity(
            id = 101L,
            streamUrl = "https://example.com/news-hd.m3u8",
            channelKey = "ch_news",
            playlistId = 10L,
            name = "World News HD",
            groupTitle = "News",
            tvgId = "world.news",
            addedAt = baseNowMs - 20_000L
        )
    )

    private fun sampleEpg(): Map<String, List<IptvEpgProgramEntity>> = mapOf(
        "world.news" to listOf(
            IptvEpgProgramEntity(
                id = 1L,
                playlistId = 10L,
                channelTvgId = "world.news",
                title = "Evening Briefing Live",
                startTimeMs = baseNowMs - 600_000L,
                endTimeMs = baseNowMs + 1_200_000L
            )
        )
    )

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun `portrait shows resume last with live epg and switches to favorites tab`() {
        val played = mutableListOf<QuickAccessChannelItem>()
        val favorites = sampleFavorites()
        val recents = sampleRecents()

        composeTestRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    IptvQuickAccessStrip(
                        recentChannels = recents,
                        favorites = favorites,
                        favoriteUrls = favorites.map { it.streamUrl }.toSet(),
                        epgByTvgId = sampleEpg(),
                        nowMs = baseNowMs,
                        onPlayItem = { played += it },
                        onClearRecent = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("iptv_quick_access_strip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("iptv_resume_last_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Now: Evening Briefing Live", useUnmergedTree = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("iptv_resume_last_button").performClick()
        assertEquals(1, played.size)
        assertEquals("https://example.com/news-hd.m3u8", played.first().streamUrl)

        composeTestRule.onNodeWithTag("iptv_quick_tab_favorites").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("iptv_favorites_quick_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("iptv_quick_chip_fav_100").performClick()
        assertEquals(2, played.size)
        assertEquals("https://example.com/cinema-4k.m3u8", played.last().streamUrl)
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun `portrait shows friendly hint when favorites tab is empty and falls back after clearing recents`() {
        val recentsState = mutableStateOf(sampleRecents())
        val favoritesState = mutableStateOf<List<IptvFavoriteEntity>>(emptyList())

        composeTestRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    IptvQuickAccessStrip(
                        recentChannels = recentsState.value,
                        favorites = favoritesState.value,
                        favoriteUrls = favoritesState.value.map { it.streamUrl }.toSet(),
                        epgByTvgId = sampleEpg(),
                        nowMs = baseNowMs,
                        onPlayItem = {},
                        onClearRecent = {
                            favoritesState.value = sampleFavorites()
                            recentsState.value = emptyList()
                        }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Empty Favorites tab shows guidance message
        composeTestRule.onNodeWithTag("iptv_quick_tab_favorites").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("iptv_favorites_quick_empty_hint").assertIsDisplayed()

        // Switching back to Recent and clearing transitions cleanly to Favorites
        composeTestRule.onNodeWithTag("iptv_quick_tab_recent").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("iptv_quick_clear_recent").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("iptv_favorites_quick_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("iptv_resume_last_button").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-xhdpi")
    fun `landscape renders compact single-row strip without clipping`() {
        val played = mutableListOf<QuickAccessChannelItem>()
        val recents = sampleRecents()
        val favorites = sampleFavorites()

        composeTestRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    IptvQuickAccessStrip(
                        recentChannels = recents,
                        favorites = favorites,
                        favoriteUrls = favorites.map { it.streamUrl }.toSet(),
                        epgByTvgId = sampleEpg(),
                        nowMs = baseNowMs,
                        onPlayItem = { played += it },
                        onClearRecent = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val stripBounds = composeTestRule.onNodeWithTag("iptv_quick_access_strip")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val resumeBounds = composeTestRule.onNodeWithTag("iptv_resume_last_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val recentTabBounds = composeTestRule.onNodeWithTag("iptv_quick_tab_recent")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val favTabBounds = composeTestRule.onNodeWithTag("iptv_quick_tab_favorites")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val clearBounds = composeTestRule.onNodeWithTag("iptv_quick_clear_recent")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        val stripHeight = stripBounds.bottom - stripBounds.top
        assertTrue(
            "Landscape quick-access strip should stay compact (<= 88.dp), was $stripHeight",
            stripHeight <= 88.dp
        )

        listOf(
            "resume" to resumeBounds,
            "recentTab" to recentTabBounds,
            "favTab" to favTabBounds,
            "clear" to clearBounds
        ).forEach { (label, bounds) ->
            assertTrue(
                "$label right edge (${bounds.right}) overflows strip right (${stripBounds.right})",
                bounds.right <= stripBounds.right + 1.dp
            )
            assertTrue(
                "$label left edge (${bounds.left}) overflows strip left (${stripBounds.left})",
                bounds.left >= stripBounds.left - 1.dp
            )
        }

        // Resume card and tabs should sit on the same horizontal row in landscape
        assertTrue(
            "Resume card (${resumeBounds.left}..${resumeBounds.right}) should sit to the left of Recent tab (${recentTabBounds.left})",
            resumeBounds.right <= recentTabBounds.left + 1.dp
        )

        composeTestRule.onNodeWithTag("iptv_resume_last_button").performClick()
        assertEquals("https://example.com/news-hd.m3u8", played.single().streamUrl)
    }
}
