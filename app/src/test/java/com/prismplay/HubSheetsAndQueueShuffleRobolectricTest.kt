package com.prismplay

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.iptv.IptvZapperDiscoveryHubSheet
import com.prismplay.player.BackgroundAudioQueueManagerHubSheet
import com.prismplay.player.PlaybackQueueLogic
import com.prismplay.player.PlaybackQueueState
import com.prismplay.player.PlayerGestureSpeedHubSheet
import com.prismplay.player.PlayerUiState
import com.prismplay.player.QueueSourceType
import com.prismplay.ui.components.MiniAudioPlayerBar
import com.prismplay.ui.theme.ApexPlayerTheme
import kotlin.random.Random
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
class HubSheetsAndQueueShuffleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `shuffleUpcoming preserves current and played tracks while shuffling up next`() {
        val items = (0..5).map { idx ->
            MediaItemModel(
                uri = "file:///track_$idx.mp3",
                title = "Track $idx",
                isAudio = true
            )
        }
        val state = PlaybackQueueState(
            items = items,
            currentIndex = 1,
            sourceType = QueueSourceType.LOCAL_LIBRARY,
            sourceLabel = "Music"
        )

        val shuffled = PlaybackQueueLogic.shuffleUpcoming(state, random = Random(42))

        assertEquals(1, shuffled.currentIndex)
        assertEquals(items[0], shuffled.items[0])
        assertEquals(items[1], shuffled.items[1])
        assertEquals(items.drop(2).toSet(), shuffled.items.drop(2).toSet())
        assertFalse(items.drop(2) == shuffled.items.drop(2))
    }

    @Test
    fun `background audio and pip hub sheet triggers controls and queue actions`() {
        var toggledInAppPip = 0
        var enteredSystemPip = 0
        var toggledAudioOnly = 0
        var shuffledCount = 0
        var selectedIndex = -1
        var removedIndex = -1

        val queue = PlaybackQueueState(
            items = listOf(
                MediaItemModel(uri = "https://example.com/1.mp4", title = "Episode 1"),
                MediaItemModel(uri = "https://example.com/2.mp4", title = "Episode 2"),
                MediaItemModel(uri = "https://example.com/3.mp4", title = "Episode 3")
            ),
            currentIndex = 0,
            sourceType = QueueSourceType.PLAYLIST,
            sourceLabel = "Watchlist"
        )

        composeRule.setContent {
            ApexPlayerTheme {
                BackgroundAudioQueueManagerHubSheet(
                    settings = PlayerSettings(),
                    playerState = PlayerUiState(
                        uri = "https://example.com/1.mp4",
                        title = "Episode 1",
                        isPlaying = true,
                        hasVideoTrack = true
                    ),
                    queueState = queue,
                    isInAppPip = false,
                    isMiniAudioActive = false,
                    onTogglePlayPause = {},
                    onSkipPrevious = {},
                    onSkipNext = {},
                    onToggleInAppPip = { toggledInAppPip++ },
                    onEnterSystemPip = { enteredSystemPip++ },
                    onToggleAudioOnlyMode = { toggledAudioOnly++ },
                    onMinimizeToMiniAudio = {},
                    onOpenPipSubtitleSettings = {},
                    onSelectQueueItem = { selectedIndex = it },
                    onRemoveQueueItem = { removedIndex = it },
                    onShuffleQueue = { shuffledCount++ },
                    onClearUpcomingQueue = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("background_audio_queue_hub_sheet", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("PiP & Background Audio Hub", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_in_app_pip_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("enter_system_pip_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("toggle_background_audio_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("shuffle_queue_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("queue_item_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("queue_remove_2").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(1, toggledInAppPip)
        assertEquals(1, enteredSystemPip)
        assertEquals(1, toggledAudioOnly)
        assertEquals(1, shuffledCount)
        assertEquals(1, selectedIndex)
        assertEquals(2, removedIndex)
    }

    @Test
    fun `mini audio player bar exposes queue hub button when callback provided`() {
        var openedHub = 0
        composeRule.setContent {
            ApexPlayerTheme {
                MiniAudioPlayerBar(
                    visible = true,
                    playerState = PlayerUiState(
                        uri = "file:///podcast.mp3",
                        title = "Podcast Episode",
                        isPlaying = true
                    ),
                    hasNext = true,
                    isLandscapeCompact = false,
                    bottomClearance = 0.dp,
                    onExpand = {},
                    onPlayPause = {},
                    onSkipNext = {},
                    onOpenQueueHub = { openedHub++ },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("mini_audio_queue_hub_button").assertIsDisplayed().performClick()
        assertEquals(1, openedHub)
    }

    @Test
    fun `gesture speed hub sheet updates speed, seek step and toggles`() {
        var selectedSpeed = 1.0f
        var seekSec = 10
        var toggledKey = ""

        composeRule.setContent {
            ApexPlayerTheme {
                PlayerGestureSpeedHubSheet(
                    settings = PlayerSettings(),
                    currentSpeed = 1.0f,
                    onSelectSpeed = { selectedSpeed = it },
                    onUpdateSeekDuration = { seekSec = it },
                    onUpdateGestureSensitivity = {},
                    onToggleGestureSetting = { key, _ -> toggledKey = key },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("speed_preset_1.5").performScrollTo().performClick()
        composeRule.onNodeWithTag("seek_step_15s").performScrollTo().performClick()
        composeRule.onNodeWithTag("hub_toggle_brightness").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(1.5f, selectedSpeed, 0.001f)
        assertEquals(15, seekSec)
        assertEquals("brightness", toggledKey)
    }

    @Test
    fun `iptv zapper discovery hub displays epg program and selects channel`() {
        val nowMs = System.currentTimeMillis()
        val ch1 = IptvChannelEntity(
            id = 10L,
            playlistId = 1L,
            channelKey = "news1",
            name = "News One HD",
            groupTitle = "News",
            streamUrl = "https://example.com/news1.m3u8",
            tvgId = "news1.tv"
        )
        val epg = mapOf(
            "news1.tv" to listOf(
                IptvEpgProgramEntity(
                    playlistId = 1L,
                    channelTvgId = "news1.tv",
                    title = "Evening Bulletin",
                    startTimeMs = nowMs - 600_000L,
                    endTimeMs = nowMs + 600_000L
                )
            )
        )
        var pickedChannelId = -1L

        composeRule.setContent {
            ApexPlayerTheme {
                IptvZapperDiscoveryHubSheet(
                    channels = listOf(ch1),
                    favoriteStreamUrls = setOf(ch1.streamUrl),
                    recentStreamUrls = emptySet(),
                    epgByTvgId = epg,
                    darkSurface = false,
                    onSelectChannel = { pickedChannelId = it.id },
                    onToggleFavorite = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Now: Evening Bulletin").assertIsDisplayed()
        composeRule.onNodeWithTag("zapper_channel_10").performClick()
        assertTrue(pickedChannelId == 10L)
    }
}
