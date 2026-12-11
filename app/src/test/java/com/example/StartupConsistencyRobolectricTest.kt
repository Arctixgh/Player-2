package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalMediaSnapshotCache
import com.example.data.model.MediaItemModel
import com.example.data.preferences.NavigationPosition
import com.example.data.preferences.NavigationStyle
import com.example.data.preferences.PlayerPreferences
import com.example.data.preferences.PlayerSettings
import com.example.diagnostics.AppLogger
import com.example.diagnostics.LogCategory
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.VideoLibraryScreen
import com.example.ui.theme.ApexPlayerTheme
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.PrismColorTheme
import com.example.ui.theme.PrismVisualStyle
import com.example.ui.theme.ThemeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
            navOrder = listOf("IPTV", "LIBRARY", "ONLINE", "HOME"),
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
        assertEquals(listOf("IPTV", "LIBRARY", "ONLINE", "HOME"), syncSettings.navOrder)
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
}
