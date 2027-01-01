package com.prismplay

import android.content.Context
import androidx.compose.foundation.layout.width
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.backup.PrismBackupSerializer
import com.prismplay.data.preferences.PlayerPreferences
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.SwipeScreenStyle
import com.prismplay.ui.components.computeSwipeScreenTransform
import com.prismplay.ui.screens.SettingsScreen
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismVisualStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class SwipeScreenStylesRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `computeSwipeScreenTransform yields distinct motion signatures for each swappable screen type`() {
        val settledTransforms = SwipeScreenStyle.entries.map { style ->
            computeSwipeScreenTransform(style, 0f)
        }
        settledTransforms.forEach { t ->
            assertEquals(1f, t.scaleX, 0.001f)
            assertEquals(1f, t.scaleY, 0.001f)
            assertEquals(1f, t.alpha, 0.001f)
            assertEquals(0f, t.rotationY, 0.001f)
        }

        val cubeLeft = computeSwipeScreenTransform(SwipeScreenStyle.CUBE_3D, 0.5f)
        val cubeRight = computeSwipeScreenTransform(SwipeScreenStyle.CUBE_3D, -0.5f)
        assertEquals(1f, cubeLeft.pivotFractionX, 0.001f)
        assertEquals(0f, cubeRight.pivotFractionX, 0.001f)
        assertTrue(cubeLeft.rotationY < 0f && cubeRight.rotationY > 0f)

        val stackBehind = computeSwipeScreenTransform(SwipeScreenStyle.CARD_STACK, 0.4f)
        val stackIncoming = computeSwipeScreenTransform(SwipeScreenStyle.CARD_STACK, -0.4f)
        assertTrue(stackBehind.zIndex < stackIncoming.zIndex)
        assertTrue(stackBehind.scaleX < 1f)

        val flipMid = computeSwipeScreenTransform(SwipeScreenStyle.FLIP_3D, 0.7f)
        assertEquals(0f, flipMid.alpha, 0.001f)

        val verticalLift = computeSwipeScreenTransform(SwipeScreenStyle.VERTICAL_LIFT, 0.5f)
        assertTrue(verticalLift.translationYFraction > 0f)

        val accordion = computeSwipeScreenTransform(SwipeScreenStyle.ACCORDION_FOLD, 0.5f)
        assertTrue(accordion.scaleX < 0.7f)
        assertEquals(1f, accordion.pivotFractionX, 0.001f)

        assertNotEquals(
            computeSwipeScreenTransform(SwipeScreenStyle.PARALLAX_FADE, 0.5f),
            computeSwipeScreenTransform(SwipeScreenStyle.TILT_CAROUSEL, 0.5f)
        )

        val wheel = computeSwipeScreenTransform(SwipeScreenStyle.ROTATING_WHEEL, 0.5f)
        assertTrue(wheel.rotationZ < 0f && wheel.pivotFractionY > 1f)

        val pageTurn = computeSwipeScreenTransform(SwipeScreenStyle.BOOK_PAGE_CURL, 0.5f)
        assertEquals(0f, pageTurn.pivotFractionX, 0.001f)
        assertTrue(pageTurn.rotationY < 0f)

        val dissolve = computeSwipeScreenTransform(SwipeScreenStyle.GLIDE_CROSSFADE, 0.5f)
        assertEquals(0.25f, dissolve.alpha, 0.001f)

        val galleryDeck = computeSwipeScreenTransform(SwipeScreenStyle.ZOOM_OUT_DECK, 1.0f)
        assertEquals(0.84f, galleryDeck.scaleX, 0.001f)
    }

    @Test
    fun `resolveVisibleNavItems exposes Discover and Vault primary tabs and honors order and hiding`() {
        val defaultVisible = com.prismplay.ui.components.resolveVisibleNavItems(
            com.prismplay.data.preferences.DEFAULT_NAV_ORDER,
            emptySet()
        )
        assertEquals(
            listOf(
                com.prismplay.ui.viewmodel.AppDestination.HOME,
                com.prismplay.ui.viewmodel.AppDestination.DISCOVER,
                com.prismplay.ui.viewmodel.AppDestination.LIBRARY,
                com.prismplay.ui.viewmodel.AppDestination.PLAYLISTS,
                com.prismplay.ui.viewmodel.AppDestination.ONLINE,
                com.prismplay.ui.viewmodel.AppDestination.IPTV
            ),
            defaultVisible.map { it.destination }
        )

        val customized = com.prismplay.ui.components.resolveVisibleNavItems(
            order = listOf("PLAYLISTS", "DISCOVER", "HOME", "IPTV", "LIBRARY", "ONLINE"),
            hiddenIds = setOf("ONLINE", "HOME") // HOME cannot be hidden
        )
        assertEquals(
            listOf("PLAYLISTS", "DISCOVER", "HOME", "IPTV", "LIBRARY"),
            customized.map { it.id }
        )
    }

    @Test
    fun `DiscoverScreen switches between swipeable discovery views and filters media`() {
        val sampleVideo = com.prismplay.data.model.MediaItemModel(
            uri = "content://video/1",
            title = "Cosmos Documentary 4K",
            format = "MKV",
            durationMs = 900_000L,
            resolution = "4K",
            folderName = "Documentaries"
        )
        val sampleAudio = com.prismplay.data.model.MediaItemModel(
            uri = "content://audio/1",
            title = "Synthwave Mixtape",
            format = "FLAC",
            durationMs = 240_000L,
            isAudio = true,
            folderName = "Music"
        )
        val sampleStream = com.prismplay.data.model.MediaItemModel(
            uri = "https://example.com/live.m3u8",
            title = "Demo Adaptive Stream",
            format = "HLS",
            durationMs = 300_000L,
            isStream = true
        )

        composeRule.setContent {
            ApexPlayerTheme(
                colorTheme = PrismColorTheme.PrismPlayBrand,
                visualStyle = PrismVisualStyle.DEFAULT
            ) {
                com.prismplay.ui.screens.DiscoverScreen(
                    localVideos = listOf(sampleVideo),
                    localAudio = listOf(sampleAudio),
                    favorites = emptyList(),
                    playlists = emptyList(),
                    history = emptyList(),
                    bookmarks = emptyList(),
                    curatedStreams = listOf(sampleStream),
                    iptvChannels = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 0.dp,
                    onPlayQueue = { _, _, _, _, _ -> },
                    onPlayStream = { _, _, _, _, _ -> },
                    onPlayIptvChannel = {},
                    onToggleFavorite = { _, _, _, _, _ -> },
                    onAddToPlaylist = { _, _, _, _ -> },
                    onCreatePlaylist = {},
                    onNavigateToLibrary = {},
                    onNavigateToVault = {},
                    onNavigateToOnline = {},
                    onNavigateToIptv = {}
                )
            }
        }

        composeRule.onNodeWithTag("discover_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("discover_spotlight_hero").assertIsDisplayed()

        // Filter to Audio only
        composeRule.onNodeWithTag("discover_filter_audio").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(
            hasTestTag("discover_spotlight_hero") and
                androidx.compose.ui.test.hasText("Synthwave Mixtape")
        ).assertIsDisplayed()

        // Switch across swipeable view tabs: Shelves, Folders, Streams
        composeRule.onNodeWithTag("discover_view_tab_shelves").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_shelves_list").assertIsDisplayed()

        composeRule.onNodeWithTag("discover_view_tab_folders").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_collections_list").assertIsDisplayed()

        composeRule.onNodeWithTag("discover_view_tab_streams").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("discover_channels_list").assertIsDisplayed()
    }

    @Test
    fun `VideoLibraryScreen supports new Deck Carousel and Timeline views`() {
        val nowSec = System.currentTimeMillis() / 1000L
        val recentItem = com.prismplay.data.model.MediaItemModel(
            uri = "content://video/today",
            title = "Today Clip",
            format = "MP4",
            durationMs = 120_000L,
            dateAddedSec = nowSec - 600L,
            folderName = "Camera"
        )
        val olderItem = com.prismplay.data.model.MediaItemModel(
            uri = "content://video/old",
            title = "Archive Film",
            format = "MKV",
            durationMs = 600_000L,
            dateAddedSec = nowSec - 60L * 86_400L,
            folderName = "Movies"
        )

        val groups = com.prismplay.ui.screens.buildLibraryTimelineGroups(
            listOf(recentItem, olderItem),
            nowEpochSec = nowSec
        )
        assertEquals(listOf("Today", "Earlier"), groups.map { it.title })

        composeRule.setContent {
            ApexPlayerTheme(
                colorTheme = PrismColorTheme.PrismPlayBrand,
                visualStyle = PrismVisualStyle.DEFAULT
            ) {
                com.prismplay.ui.screens.VideoLibraryScreen(
                    videos = listOf(recentItem, olderItem),
                    audioItems = emptyList(),
                    favorites = emptyList(),
                    playlists = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 0.dp,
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

        composeRule.onNodeWithTag("library_view_carousel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_carousel_deck").assertIsDisplayed()

        composeRule.onNodeWithTag("library_view_timeline").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Today").assertIsDisplayed()
        composeRule.onNodeWithText("Archive Film").assertIsDisplayed()
    }

    @Test
    fun `PlaylistsScreen Vault exposes swipeable Bookmarks tab`() {
        val bookmark = com.prismplay.data.model.StreamBookmarkEntity(
            id = 7L,
            title = "News Live 4K",
            url = "https://example.com/news.m3u8"
        )

        composeRule.setContent {
            ApexPlayerTheme(
                colorTheme = PrismColorTheme.PrismPlayBrand,
                visualStyle = PrismVisualStyle.DEFAULT
            ) {
                com.prismplay.ui.screens.PlaylistsScreen(
                    playlists = emptyList(),
                    favorites = emptyList(),
                    history = emptyList(),
                    localVideos = emptyList(),
                    curatedStreams = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 0.dp,
                    getPlaylistItems = { kotlinx.coroutines.flow.flowOf(emptyList()) },
                    onCreatePlaylist = {},
                    onDeletePlaylist = {},
                    onAddToPlaylist = { _, _, _, _ -> },
                    onRemovePlaylistItem = {},
                    onPlayMedia = { _, _, _, _, _, _ -> },
                    onToggleFavorite = { _, _, _, _, _ -> },
                    onDeleteHistoryItem = {},
                    onClearAllHistory = {},
                    bookmarks = listOf(bookmark),
                    showBackButton = false
                )
            }
        }

        composeRule.onNodeWithTag("vault_tab_pager").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_tab_bookmarks").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("News Live 4K").assertIsDisplayed()
    }

    @Test
    fun `swipeScreenStyle persists across DataStore startup snapshot and JSON backup`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PlayerPreferences(context)

        prefs.updateSwipeScreenStyle(SwipeScreenStyle.CUBE_3D)
        assertEquals(SwipeScreenStyle.CUBE_3D, prefs.settings.first().swipeScreenStyle)
        assertEquals(SwipeScreenStyle.CUBE_3D, prefs.readStartupSettingsSync().swipeScreenStyle)

        val exported = PrismBackupSerializer.encodeSettingsToJson(
            PlayerSettings(swipeScreenStyle = SwipeScreenStyle.CARD_STACK)
        )
        val decoded = PrismBackupSerializer.decodeSettingsFromJson(exported, PlayerSettings()).getOrNull()
        assertNotNull(decoded)
        assertEquals(SwipeScreenStyle.CARD_STACK, decoded!!.swipeScreenStyle)

        val corruptJson = """{"type":"prismplay_settings","schemaVersion":1,"settings":{"swipeScreenStyle":"UNKNOWN_MODE"}}"""
        val preserved = PrismBackupSerializer.decodeSettingsFromJson(
            rawJson = corruptJson,
            fallback = PlayerSettings(swipeScreenStyle = SwipeScreenStyle.FLIP_3D)
        ).getOrNull()
        assertNotNull(preserved)
        assertEquals(SwipeScreenStyle.FLIP_3D, preserved!!.swipeScreenStyle)
    }

    @Test
    fun `Settings search jumps to Swappable Screen Transitions and selects a new mode`() {
        var selectedStyle: SwipeScreenStyle? = null

        composeRule.setContent {
            ApexPlayerTheme(
                colorTheme = PrismColorTheme.PrismPlayBrand,
                visualStyle = PrismVisualStyle.DEFAULT
            ) {
                SettingsScreen(
                    settings = PlayerSettings(swipeScreenStyle = SwipeScreenStyle.DEPTH_ZOOM),
                    selectedColorTheme = PrismColorTheme.PrismPlayBrand,
                    selectedVisualStyle = PrismVisualStyle.DEFAULT,
                    topNavClearance = 0.dp,
                    bottomNavClearance = 0.dp,
                    onOpenColorThemes = {},
                    onUpdateNavStyle = {},
                    onUpdateSwipeScreenStyle = { selectedStyle = it },
                    onUpdateNavCompactMode = {},
                    onUpdateNavShowLabels = {},
                    onMoveNavItem = { _, _ -> },
                    onToggleNavItemVisibility = {},
                    onUpdateStreamBufferMode = {},
                    onUpdateSpeed = {},
                    onUpdateTempSpeed = {},
                    onUpdateSeekDuration = {},
                    onUpdateBrightnessGesture = {},
                    onUpdateVolumeGesture = {},
                    onUpdateSeekGesture = {},
                    onUpdateKeepAwake = {},
                    onUpdateResumePlayback = {},
                    onUpdateControlsTimeout = {},
                    onUpdateAspectRatio = {},
                    onUpdateVideoUnderNotch = {},
                    onUpdateStreamingQualityLimit = {},
                    logCount = 0,
                    crashReportCount = 0,
                    onOpenDiagnostics = {},
                    onOpenCrashReports = {},
                    onClearDiagnosticLogs = {},
                    onNavigateToAbout = {}
                )
            }
        }

        val searchInput = composeRule.onNode(
            hasSetTextAction() and hasAnyAncestor(hasTestTag("settings_search_input"))
        )
        searchInput.performTextInput("swappable")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Swappable Screen Transitions", useUnmergedTree = true).performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_screen")
            .performScrollToNode(hasTestTag("settings_swipe_screen_style_section"))
        composeRule.onNodeWithTag("settings_swipe_screen_style_section").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_screen")
            .performScrollToNode(hasTestTag("swipe_screen_card_cube_3d"))
        composeRule.onNodeWithTag("swipe_screen_card_cube_3d").performClick()

        assertEquals(SwipeScreenStyle.CUBE_3D, selectedStyle)
    }

    @Test
    fun `VideoThumbnailPreview renders distinct studio artwork for Music, Video, and Streams`() {
        assertEquals("SM", com.prismplay.ui.components.extractThumbnailMonogram("Synthwave Mixtape", "content://a/1", isAudio = true))
        assertEquals("CB", com.prismplay.ui.components.extractThumbnailMonogram("Cosmos_Beyond.mkv", "content://v/1", isAudio = false))
        assertNotEquals(
            com.prismplay.ui.components.resolveThumbnailSeed("Track One", "content://a/1"),
            com.prismplay.ui.components.resolveThumbnailSeed("Track Two", "content://a/2")
        )

        composeRule.setContent {
            ApexPlayerTheme(
                colorTheme = PrismColorTheme.PrismPlayBrand,
                visualStyle = PrismVisualStyle.DEFAULT
            ) {
                androidx.compose.foundation.layout.Column {
                    com.prismplay.ui.components.PrismMediaCard(
                        title = "Midnight Jazz Session",
                        subtitle = "FLAC • Lossless",
                        uriString = "file:///nonexistent/music.flac",
                        durationMs = 240_000L,
                        isStream = false,
                        isAudio = true,
                        onClick = {},
                        modifier = androidx.compose.ui.Modifier.width(220.dp)
                    )
                    com.prismplay.ui.components.PrismMediaCard(
                        title = "Alpine Expedition 4K",
                        subtitle = "MKV • 4K",
                        uriString = "file:///nonexistent/video.mkv",
                        durationMs = 600_000L,
                        isStream = false,
                        isAudio = false,
                        onClick = {},
                        modifier = androidx.compose.ui.Modifier.width(220.dp)
                    )
                    com.prismplay.ui.components.PrismMediaCard(
                        title = "Big Buck Bunny HLS",
                        subtitle = "HLS • 1080p",
                        uriString = "https://invalid.example.invalid/live.m3u8",
                        durationMs = 596_000L,
                        isStream = true,
                        isAudio = false,
                        badgeLabel = "HLS",
                        onClick = {},
                        modifier = androidx.compose.ui.Modifier.width(220.dp)
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("thumb_artwork_music", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("thumb_artwork_video", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("thumb_artwork_stream", useUnmergedTree = true).assertIsDisplayed()
    }
}
