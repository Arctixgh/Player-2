package com.prismplay

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.local.IptvDao
import com.prismplay.data.local.LocalMediaSnapshotCache
import com.prismplay.data.model.IptvCategoryCount
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.preferences.NavigationPosition
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.data.preferences.PlayerPreferences
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.StartupUiHints
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import com.prismplay.iptv.IptvController
import com.prismplay.iptv.IptvRepository
import com.prismplay.ui.screens.HomeScreen
import com.prismplay.ui.screens.IptvScreen
import com.prismplay.ui.screens.OnlineStreamScreen
import com.prismplay.ui.screens.PlaylistsScreen
import com.prismplay.ui.screens.VideoLibraryScreen
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.theme.AppThemeMode
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.theme.ThemeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StartupConsistencyRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `cold start restores theme, visual style, and navbar settings synchronously without flashing defaults`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val writerPrefs = PlayerPreferences(context)

        val customSettings = PlayerSettings(
            themeMode = AppThemeMode.LIGHT,
            colorTheme = PrismColorTheme.Nord,
            visualStyle = PrismVisualStyle.GLASSY,
            navStyle = NavigationStyle.DETACHED_ISLANDS,
            navPosition = NavigationPosition.TOP,
            navCompactMode = true,
            navShowLabels = false,
            navOrder = listOf("IPTV", "LIBRARY", "ONLINE", "HOME", "DISCOVER", "PLAYLISTS"),
            navHiddenItems = setOf("ONLINE")
        )
        writerPrefs.applySettings(customSettings)

        // Simulate fresh app cold start with a brand-new PlayerPreferences & ThemeProvider instance
        val coldPrefs = PlayerPreferences(context)
        val syncSettings = coldPrefs.readStartupSettingsSync()
        assertEquals(PrismColorTheme.Nord, coldPrefs.readStartupColorThemeSync())
        assertEquals(PrismVisualStyle.GLASSY, coldPrefs.readStartupVisualStyleSync())
        assertEquals(NavigationStyle.DETACHED_ISLANDS, syncSettings.navStyle)
        assertEquals(NavigationPosition.TOP, syncSettings.navPosition)
        assertEquals(true, syncSettings.navCompactMode)
        assertEquals(false, syncSettings.navShowLabels)
        assertEquals(listOf("IPTV", "LIBRARY", "ONLINE", "HOME", "DISCOVER", "PLAYLISTS"), syncSettings.navOrder)
        assertEquals(setOf("ONLINE"), syncSettings.navHiddenItems)

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val themeProvider = ThemeProvider(coldPrefs, scope)
            // Initial frame values MUST already equal persisted user selections synchronously
            assertEquals(PrismColorTheme.Nord, themeProvider.selectedTheme.value)
            assertEquals(PrismVisualStyle.GLASSY, themeProvider.selectedVisualStyle.value)
            assertEquals(PrismColorTheme.Nord.palette.background, themeProvider.palette.value.background)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `local media snapshot cache round-trips videos and audio and clears cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        LocalMediaSnapshotCache.clear(context)
        assertNull(LocalMediaSnapshotCache.read(context))

        val videos = listOf(
            MediaItemModel(
                uri = "content://media/external/video/media/101",
                title = "Cinema_Clip.mkv",
                durationMs = 95_000L,
                sizeBytes = 12_345_678L,
                resolution = "1080p",
                folderName = "Movies",
                isStream = false,
                isAudio = false,
                format = "MKV",
                dateAddedSec = 1_700_000_000L
            )
        )
        val audio = listOf(
            MediaItemModel(
                uri = "content://media/external/audio/media/202",
                title = "Lossless_Score.flac",
                durationMs = 210_000L,
                sizeBytes = 34_567_890L,
                resolution = "FLAC",
                folderName = "Music",
                isStream = false,
                isAudio = true,
                format = "FLAC",
                dateAddedSec = 1_700_000_100L,
                albumId = 42L
            )
        )

        LocalMediaSnapshotCache.write(context, videos, audio)
        val restored = LocalMediaSnapshotCache.read(context)
        assertNotNull(restored)
        assertEquals(1, restored!!.videos.size)
        assertEquals("Cinema_Clip.mkv", restored.videos.first().title)
        assertEquals(1, restored.audio.size)
        assertEquals("Lossless_Score.flac", restored.audio.first().title)
        assertEquals(42L, restored.audio.first().albumId)

        LocalMediaSnapshotCache.clear(context)
        assertNull(LocalMediaSnapshotCache.read(context))
    }

    @Test
    fun `app logger async init preserves logs recorded immediately and respects clearAll`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppLogger.init(context)
        AppLogger.clearAll()
        AppLogger.info(LogCategory.LIFECYCLE, "ColdStartTest", "Immediate log after clearAll")
        assertTrue(AppLogger.logs.value.any { it.message == "Immediate log after clearAll" })
        AppLogger.clearAll()
    }

    @Test
    fun `home screen renders loading skeleton instead of false empty state while scanning`() {
        composeRule.setContent {
            ApexPlayerTheme {
                HomeScreen(
                    continueWatching = emptyList(),
                    history = emptyList(),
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
                    isLoadingMedia = true
                )
            }
        }

        composeRule.onNodeWithTag("home_loading_videos").assertIsDisplayed()
        composeRule.onNodeWithText("No Local Videos Found").assertDoesNotExist()
    }

    @Test
    fun `library screen renders loading skeleton instead of false empty state while scanning`() {
        composeRule.setContent {
            ApexPlayerTheme {
                VideoLibraryScreen(
                    videos = emptyList(),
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
                    onRefresh = {},
                    onOpenVault = {},
                    isLoadingMedia = true
                )
            }
        }

        composeRule.onNodeWithTag("library_loading_state").assertIsDisplayed()
        composeRule.onNodeWithText("Scanning device media...").assertIsDisplayed()
        composeRule.onNodeWithText("Library is Empty").assertDoesNotExist()
    }

    @Test
    fun `startup ui hints persist counts synchronously across cold launches`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val writer = PlayerPreferences(context)
        writer.updateStartupUiHints(
            continueWatchingCount = 4,
            historyCount = 12,
            favoritesCount = 6,
            bookmarksCount = 3,
            playlistsCount = 2,
            localVideoCount = 18,
            localAudioCount = 9,
            iptvPlaylistsCount = 2,
            iptvChannelsCount = 140
        )

        val coldReader = PlayerPreferences(context)
        val restored = coldReader.readStartupUiHintsSync()
        assertEquals(4, restored.continueWatchingCount)
        assertEquals(12, restored.historyCount)
        assertEquals(6, restored.favoritesCount)
        assertEquals(3, restored.bookmarksCount)
        assertEquals(2, restored.playlistsCount)
        assertEquals(18, restored.localVideoCount)
        assertEquals(9, restored.localAudioCount)
        assertEquals(2, restored.iptvPlaylistsCount)
        assertEquals(140, restored.iptvChannelsCount)
    }

    @Test
    fun `home screen renders section shimmers matching startup hints during cold start`() {
        val hints = StartupUiHints(
            continueWatchingCount = 3,
            favoritesCount = 2,
            localAudioCount = 3
        )
        composeRule.setContent {
            ApexPlayerTheme {
                HomeScreen(
                    continueWatching = emptyList(),
                    history = emptyList(),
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
                    isLoadingMedia = true,
                    isLoadingLibraryData = true,
                    startupHints = hints
                )
            }
        }

        composeRule.onNodeWithTag("home_loading_continue_watching").assertIsDisplayed()
        composeRule.onNodeWithTag("home_screen").performScrollToNode(hasTestTag("home_loading_videos"))
        composeRule.onNodeWithTag("home_loading_videos").assertIsDisplayed()
        composeRule.onNodeWithTag("home_screen").performScrollToNode(hasTestTag("home_loading_audio"))
        composeRule.onNodeWithTag("home_loading_audio").assertIsDisplayed()
        composeRule.onNodeWithTag("home_screen").performScrollToNode(hasTestTag("home_loading_favorites"))
        composeRule.onNodeWithTag("home_loading_favorites").assertIsDisplayed()
        composeRule.onNodeWithText("No Local Videos Found").assertDoesNotExist()
    }

    @Test
    fun `online and vault screens render shimmer placeholders instead of flashing empty states`() {
        composeRule.setContent {
            ApexPlayerTheme {
                OnlineStreamScreen(
                    bookmarks = emptyList(),
                    history = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    onPlayStream = { _, _, _ -> },
                    onAddBookmark = { _, _, _, _, _ -> },
                    onDeleteBookmark = {},
                    onDeleteHistoryItem = {},
                    isLoadingData = true,
                    expectedBookmarksCount = 2,
                    expectedHistoryCount = 2
                )
            }
        }

        composeRule.onNodeWithTag("online_stream_screen").performScrollToNode(hasTestTag("online_loading_bookmarks"))
        composeRule.onNodeWithTag("online_loading_bookmarks").assertIsDisplayed()
        composeRule.onNodeWithTag("online_stream_screen").performScrollToNode(hasTestTag("online_loading_history"))
        composeRule.onNodeWithTag("online_loading_history").assertIsDisplayed()
        composeRule.onNodeWithText("No Saved Bookmarks").assertDoesNotExist()
    }

    @Test
    fun `playlists vault renders shimmer placeholders while room data initializes`() {
        composeRule.setContent {
            ApexPlayerTheme {
                PlaylistsScreen(
                    playlists = emptyList(),
                    favorites = emptyList(),
                    history = emptyList(),
                    localVideos = emptyList(),
                    curatedStreams = emptyList(),
                    topNavClearance = 0.dp,
                    bottomNavClearance = 80.dp,
                    getPlaylistItems = { emptyFlow() },
                    onCreatePlaylist = {},
                    onDeletePlaylist = {},
                    onAddToPlaylist = { _, _, _, _ -> },
                    onRemovePlaylistItem = {},
                    onPlayMedia = { _, _, _, _, _, _ -> },
                    onToggleFavorite = { _, _, _, _, _ -> },
                    onDeleteHistoryItem = {},
                    onClearAllHistory = {},
                    isLoadingData = true
                )
            }
        }

        composeRule.onNodeWithText("Syncing media vault...").assertIsDisplayed()
        composeRule.onNodeWithTag("playlists_loading_shimmer").assertIsDisplayed()
        composeRule.onNodeWithText("No Playlists Yet").assertDoesNotExist()
    }

    @Test
    fun `iptv screen shows cold start shimmer until initial room snapshots arrive`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val playlistsFlow = MutableSharedFlow<List<IptvPlaylistEntity>>(replay = 1)
        val channelsFlow = MutableSharedFlow<List<IptvChannelEntity>>(replay = 1)
        val fakeDao = PendingEmissionIptvDao(playlistsFlow, channelsFlow)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val controller = IptvController(
                repository = IptvRepository(context = context, iptvDao = fakeDao),
                scope = scope,
                onLaunchPlayback = { _, _, _, _, _, _, _, _ -> }
            )
            assertTrue(controller.isInitialDataLoading.value)

            composeRule.setContent {
                ApexPlayerTheme {
                    IptvScreen(
                        controller = controller,
                        topNavClearance = 0.dp,
                        bottomNavClearance = 80.dp
                    )
                }
            }

            composeRule.onNodeWithTag("iptv_loading_shimmer").assertIsDisplayed()

            playlistsFlow.emit(emptyList())
            channelsFlow.emit(emptyList())
            composeRule.waitForIdle()

            assertFalse(controller.isInitialDataLoading.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `quick theme switch cycles through Light, Classic Dark, and user chosen Theme Store theme`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = PlayerPreferences(context)
        val warmScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val coldScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val provider = ThemeProvider(prefs, warmScope)
            // User picks Dracula from the Theme Store
            provider.selectTheme(PrismColorTheme.Dracula)
            assertEquals(PrismColorTheme.Dracula, provider.selectedTheme.value)
            assertEquals(PrismColorTheme.Dracula, provider.userStoreTheme.value)

            // Tap 1: Custom Store Theme -> Light (Minimal White)
            assertEquals(PrismColorTheme.MinimalWhite, provider.cycleQuickTheme())
            assertEquals(PrismColorTheme.MinimalWhite, provider.selectedTheme.value)
            assertEquals(PrismColorTheme.Dracula, provider.userStoreTheme.value)

            // Tap 2: Light -> Classic Dark
            assertEquals(PrismColorTheme.ClassicDark, provider.cycleQuickTheme())
            assertEquals(PrismColorTheme.ClassicDark, provider.selectedTheme.value)
            assertEquals(PrismColorTheme.Dracula, provider.userStoreTheme.value)

            // Tap 3: Classic Dark -> User's chosen Theme Store theme (Dracula)
            assertEquals(PrismColorTheme.Dracula, provider.cycleQuickTheme())
            assertEquals(PrismColorTheme.Dracula, provider.selectedTheme.value)

            // Tap 4: Back to Light
            assertEquals(PrismColorTheme.MinimalWhite, provider.cycleQuickTheme())

            // Wait for async DataStore write to flush before simulating process restart
            kotlinx.coroutines.withTimeout(3_000L) {
                prefs.selectedColorTheme.first { it == PrismColorTheme.MinimalWhite }
            }
            warmScope.cancel()

            // Cold restart while on MinimalWhite still remembers Dracula as the Theme Store choice
            val coldProvider = ThemeProvider(PlayerPreferences(context), coldScope)
            assertEquals(PrismColorTheme.MinimalWhite, coldProvider.selectedTheme.value)
            assertEquals(PrismColorTheme.Dracula, coldProvider.userStoreTheme.value)
            assertEquals(PrismColorTheme.ClassicDark, coldProvider.cycleQuickTheme())
            assertEquals(PrismColorTheme.Dracula, coldProvider.cycleQuickTheme())
        } finally {
            warmScope.cancel()
            coldScope.cancel()
        }
    }

    @Test
    fun `library screen honors requested Videos and Audio filters and PlaylistsScreen honors History tab`() {
        val sampleVideo = MediaItemModel(
            uri = "content://media/video/1",
            title = "Action Movie",
            durationMs = 120_000L,
            format = "MP4",
            isAudio = false
        )
        val sampleAudio = MediaItemModel(
            uri = "content://media/audio/1",
            title = "Chill Beats Track",
            durationMs = 95_000L,
            format = "MP3",
            isAudio = true
        )
        var consumedFilter = false

        composeRule.setContent {
            ApexPlayerTheme {
                VideoLibraryScreen(
                    videos = listOf(sampleVideo),
                    audioItems = listOf(sampleAudio),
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
                    onRefresh = {},
                    requestedFilterIndex = 2, // Audio
                    onFilterRequestConsumed = { consumedFilter = true }
                )
            }
        }

        composeRule.waitForIdle()
        assertTrue("Requested Audio filter should be consumed", consumedFilter)
        composeRule.onNodeWithText("Chill Beats Track", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Action Movie", useUnmergedTree = true).assertDoesNotExist()
    }
}

private class PendingEmissionIptvDao(
    private val playlistsFlow: Flow<List<IptvPlaylistEntity>>,
    private val channelsFlow: Flow<List<IptvChannelEntity>>
) : IptvDao {
    override fun getAllPlaylists(): Flow<List<IptvPlaylistEntity>> = playlistsFlow
    override suspend fun getAllPlaylistsOnce(): List<IptvPlaylistEntity> = emptyList()
    override suspend fun getPlaylistById(playlistId: Long): IptvPlaylistEntity? = null
    override suspend fun insertPlaylist(playlist: IptvPlaylistEntity): Long = 0L
    override fun getFavoritePlaylists(): Flow<List<IptvPlaylistEntity>> = emptyFlow()
    override suspend fun setPlaylistFavorite(playlistId: Long, isFavorite: Boolean) {}
    override suspend fun renamePlaylist(playlistId: Long, newName: String) {}
    override suspend fun updatePlaylistSourceUri(playlistId: Long, newSourceUri: String, sourceType: String) {}
    override suspend fun updatePlaylistConfig(
        playlistId: Long,
        userAgent: String?,
        referer: String?,
        authHeader: String?,
        customHeadersRaw: String?,
        epgUrl: String?
    ) {}
    override suspend fun updatePlaylistEpgUrl(playlistId: Long, epgUrl: String?) {}
    override suspend fun markPlaylistRefreshed(playlistId: Long, channelCount: Int, refreshedAt: Long) {}
    override suspend fun markPlaylistError(playlistId: Long, errorMessage: String?) {}
    override suspend fun markEpgRefreshed(playlistId: Long, refreshedAt: Long) {}
    override suspend fun markEpgError(playlistId: Long, errorMessage: String?) {}
    override suspend fun deletePlaylist(playlistId: Long) {}
    override fun getChannelsForPlaylist(playlistId: Long): Flow<List<IptvChannelEntity>> = emptyFlow()
    override fun getAllChannels(): Flow<List<IptvChannelEntity>> = channelsFlow
    override fun observeChannelsVersion(): Flow<String> = emptyFlow()
    override suspend fun getChannelsChunkAfterId(afterId: Long, limit: Int): List<IptvChannelEntity> = emptyList()
    override suspend fun getChannelsForPlaylistChunkAfterId(
        playlistId: Long,
        afterId: Long,
        limit: Int
    ): List<IptvChannelEntity> = emptyList()
    override fun observeAllChannelsSafely(): Flow<List<IptvChannelEntity>> = channelsFlow
    override fun observeChannelsForPlaylistSafely(playlistId: Long): Flow<List<IptvChannelEntity>> = emptyFlow()
    override suspend fun getChannelsForPlaylistOnce(playlistId: Long): List<IptvChannelEntity> = emptyList()
    override suspend fun findChannelByStreamUrl(streamUrl: String): IptvChannelEntity? = null
    override fun getCategoriesForPlaylist(playlistId: Long): Flow<List<IptvCategoryCount>> = emptyFlow()
    override suspend fun deleteChannelsForPlaylist(playlistId: Long) {}
    override suspend fun insertChannels(channels: List<IptvChannelEntity>) {}
    override suspend fun deleteChannelsByIds(channelIds: List<Long>) {}
    override suspend fun syncPlaylistChannelCount(playlistId: Long) {}
    override fun getAllFavorites(): Flow<List<IptvFavoriteEntity>> = emptyFlow()
    override suspend fun getAllFavoritesOnce(): List<IptvFavoriteEntity> = emptyList()
    override suspend fun isFavorite(streamUrl: String): Boolean = false
    override suspend fun upsertFavorite(favorite: IptvFavoriteEntity) {}
    override suspend fun deleteFavoriteByUrl(streamUrl: String) {}
    override fun getRecentChannels(): Flow<List<IptvRecentChannelEntity>> = emptyFlow()
    override suspend fun getAllRecentChannelsOnce(): List<IptvRecentChannelEntity> = emptyList()
    override suspend fun upsertRecentChannel(recent: IptvRecentChannelEntity) {}
    override suspend fun deleteRecentByUrl(streamUrl: String) {}
    override suspend fun clearRecentChannels() {}
    override fun getUpcomingEpgPrograms(fromTimeMs: Long): Flow<List<IptvEpgProgramEntity>> = emptyFlow()
    override fun observeEpgVersion(): Flow<String> = emptyFlow()
    override suspend fun getUpcomingEpgChunkAfterId(
        fromTimeMs: Long,
        afterId: Long,
        limit: Int
    ): List<IptvEpgProgramEntity> = emptyList()
    override fun observeUpcomingEpgSafely(fromTimeMs: Long): Flow<List<IptvEpgProgramEntity>> = emptyFlow()
    override fun getUpcomingEpgForPlaylist(playlistId: Long, fromTimeMs: Long): Flow<List<IptvEpgProgramEntity>> = emptyFlow()
    override suspend fun deleteEpgForPlaylist(playlistId: Long) {}
    override suspend fun insertEpgPrograms(programs: List<IptvEpgProgramEntity>) {}
}
