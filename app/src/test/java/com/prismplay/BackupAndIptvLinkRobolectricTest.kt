package com.prismplay

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.backup.M3uPlaylistLinkBackup
import com.prismplay.data.backup.PrismBackupSerializer
import com.prismplay.data.local.ApexPlayerDatabase
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvSourceType
import com.prismplay.data.preferences.NavigationPosition
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.data.preferences.PlayerPreferences
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.StreamBufferMode
import com.prismplay.data.preferences.StreamingQualityLimit
import com.prismplay.iptv.IptvFetchResult
import com.prismplay.iptv.IptvHttpFetcher
import com.prismplay.iptv.IptvOperationResult
import com.prismplay.iptv.IptvRepository
import com.prismplay.ui.theme.AppThemeMode
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.theme.SubtitleFontOption
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupAndIptvLinkRobolectricTest {

    @Test
    fun `settings export and import round-trip preserves all preferences and applies atomically`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val original = PlayerSettings(
            themeMode = AppThemeMode.DARK,
            colorTheme = PrismColorTheme.Dracula,
            visualStyle = PrismVisualStyle.GLASSY,
            streamBufferMode = StreamBufferMode.LOW_INTERNET,
            streamingQualityLimit = StreamingQualityLimit.CAP_720P,
            defaultSpeed = 1.25f,
            temporarySpeed = 2.5f,
            seekDurationSec = 15,
            gestureBrightness = false,
            gestureVolume = true,
            gestureSeek = false,
            keepScreenAwake = false,
            resumePlayback = false,
            controlsTimeoutSec = 6,
            defaultAspectRatio = "RATIO_16_9",
            videoUnderNotch = false,
            subtitleFontSize = 24,
            subtitleTextColor = "#FFFF00",
            subtitleBackgroundColor = "#CC040A12",
            subtitlePosition = "TOP",
            subtitleEdgeType = "DROP_SHADOW",
            subtitleFont = SubtitleFontOption.ANTON.id,
            navStyle = NavigationStyle.MINIMAL_UNDERLINE,
            navPosition = NavigationPosition.BOTTOM,
            navCompactMode = true,
            navShowLabels = false,
            navOrder = listOf("IPTV", "HOME", "LIBRARY", "ONLINE", "DISCOVER", "PLAYLISTS"),
            navHiddenItems = setOf("ONLINE")
        )

        val exportedJson = PrismBackupSerializer.encodeSettingsToJson(original, exportedAtMs = 1700000000000L)
        assertTrue(exportedJson.contains("\"type\": \"prismplay_settings\""))
        assertTrue(exportedJson.contains(PrismColorTheme.Dracula.id))

        val decodedResult = PrismBackupSerializer.decodeSettingsFromJson(exportedJson)
        assertTrue(decodedResult.isSuccess)
        val decoded = decodedResult.getOrThrow()
        assertEquals(original, decoded)

        // Apply atomically to DataStore and verify persistence
        val prefs = PlayerPreferences(context)
        prefs.applySettings(decoded)
        val persisted = prefs.settings.first()
        assertEquals(PrismColorTheme.Dracula, persisted.colorTheme)
        assertEquals(PrismVisualStyle.GLASSY, persisted.visualStyle)
        assertEquals(StreamBufferMode.LOW_INTERNET, persisted.streamBufferMode)
        assertEquals(StreamingQualityLimit.CAP_720P, persisted.streamingQualityLimit)
        assertEquals(1.25f, persisted.defaultSpeed, 0.001f)
        assertEquals(2.5f, persisted.temporarySpeed, 0.001f)
        assertEquals(15, persisted.seekDurationSec)
        assertEquals(NavigationStyle.MINIMAL_UNDERLINE, persisted.navStyle)
        assertTrue(persisted.navCompactMode)
        assertFalse(persisted.navShowLabels)
        assertEquals(listOf("IPTV", "HOME", "LIBRARY", "ONLINE", "DISCOVER", "PLAYLISTS"), persisted.navOrder)
        assertEquals(setOf("ONLINE"), persisted.navHiddenItems)
        assertEquals(SubtitleFontOption.ANTON.id, persisted.subtitleFont)

        // Invalid or empty JSON fails gracefully
        assertTrue(PrismBackupSerializer.decodeSettingsFromJson("").isFailure)
        assertTrue(PrismBackupSerializer.decodeSettingsFromJson("{not-json").isFailure)
        assertTrue(PrismBackupSerializer.decodeSettingsFromJson("""{"unrelated": 42}""").isFailure)
    }

    @Test
    fun `M3U links serializer exports only remote playlists and decodes JSON and plain text`() {
        val playlists = listOf(
            IptvPlaylistEntity(
                id = 1L,
                name = "Sports Live",
                sourceType = IptvSourceType.REMOTE_URL,
                sourceUri = "https://iptv.example.com/sports.m3u8",
                epgUrl = "https://iptv.example.com/epg.xml.gz",
                userAgent = "PrismAgent/1.0",
                referer = "https://portal.example.com",
                authHeader = "Bearer tok",
                customHeadersRaw = "X-Region: US"
            ),
            IptvPlaylistEntity(
                id = 2L,
                name = "Local USB Playlist",
                sourceType = IptvSourceType.LOCAL_FILE,
                sourceUri = "content://com.android.externalstorage.documents/document/local.m3u"
            )
        )

        val json = PrismBackupSerializer.encodeM3uLinksToJson(playlists)
        assertTrue(json.contains("\"type\": \"prismplay_m3u_links\""))
        assertTrue(json.contains("https://iptv.example.com/sports.m3u8"))
        assertFalse(json.contains("local.m3u"))

        val parsedFromJson = PrismBackupSerializer.decodeM3uLinks(json).getOrThrow()
        assertEquals(1, parsedFromJson.size)
        assertEquals("Sports Live", parsedFromJson[0].name)
        assertEquals("https://iptv.example.com/sports.m3u8", parsedFromJson[0].url)
        assertEquals("https://iptv.example.com/epg.xml.gz", parsedFromJson[0].epgUrl)
        assertEquals("PrismAgent/1.0", parsedFromJson[0].userAgent)
        assertEquals("https://portal.example.com", parsedFromJson[0].referer)
        assertEquals("Bearer tok", parsedFromJson[0].authHeader)
        assertEquals("X-Region: US", parsedFromJson[0].customHeadersRaw)

        val plainText = """
            # Comment line
            World News | https://cdn.example.com/news.m3u8
            https://cdn.example.com/movies.m3u
            https://cdn.example.com/movies.m3u
            ftp://invalid.example.com/skip.m3u
        """.trimIndent()
        val parsedPlain = PrismBackupSerializer.decodeM3uLinks(plainText).getOrThrow()
        assertEquals(2, parsedPlain.size)
        assertEquals("World News", parsedPlain[0].name)
        assertEquals("https://cdn.example.com/news.m3u8", parsedPlain[0].url)
        assertEquals("https://cdn.example.com/movies.m3u", parsedPlain[1].url)
    }

    @Test
    fun `updatePlaylistLink updates URL, syncs new channels, preserves playlist ID and favorites, and rejects invalid URLs`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, ApexPlayerDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val initialM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="ch1" group-title="News",News One HD
            https://stream.example.com/news1.m3u8
        """.trimIndent()

        val updatedM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="ch1" group-title="News",News One HD
            https://stream.example.com/news1.m3u8
            #EXTINF:-1 tvg-id="ch2" group-title="Sports",Sports Arena 4K
            https://stream.example.com/sports4k.m3u8
        """.trimIndent()

        val fakeFetcher = object : IptvHttpFetcher {
            override fun openStream(url: String, headers: Map<String, String>, maxBytes: Long): IptvFetchResult {
                val payload = when (url) {
                    "https://old.example.com/list.m3u8" -> initialM3u
                    "https://new.example.com/updated.m3u8" -> updatedM3u
                    else -> return IptvFetchResult.NetworkError("Host unreachable: $url")
                }
                val stream = ByteArrayInputStream(payload.toByteArray(StandardCharsets.UTF_8))
                return IptvFetchResult.Success(stream = stream, closeable = stream)
            }
        }

        try {
            val repo = IptvRepository(context, db.iptvDao(), fakeFetcher)

            val added = repo.addRemotePlaylist(
                name = "My Live TV",
                url = "https://old.example.com/list.m3u8",
                userAgent = "CustomUA/1.0",
                epgUrl = "https://epg.example.com/guide.xml"
            ) as IptvOperationResult.Success

            val playlistId = added.data.id
            val initialChannels = db.iptvDao().getChannelsForPlaylistOnce(playlistId)
            assertEquals(1, initialChannels.size)

            // Pin favorite channel before updating link
            repo.toggleFavorite(initialChannels[0])
            assertTrue(db.iptvDao().isFavorite(initialChannels[0].streamUrl))

            // Reject invalid non-http URL
            val invalidRes = repo.updatePlaylistLink(playlistId, "not-a-valid-url", refreshNow = true)
            assertTrue(invalidRes is IptvOperationResult.Failure)

            // Update M3U link and immediately sync channels
            val updateRes = repo.updatePlaylistLink(
                playlistId = playlistId,
                newUrl = "https://new.example.com/updated.m3u8",
                refreshNow = true
            )
            assertTrue(updateRes is IptvOperationResult.Success)
            assertEquals(2, (updateRes as IptvOperationResult.Success).data)

            val updatedPlaylist = repo.getPlaylistById(playlistId)!!
            assertEquals("https://new.example.com/updated.m3u8", updatedPlaylist.sourceUri)
            assertEquals(IptvSourceType.REMOTE_URL, updatedPlaylist.sourceType)
            assertEquals("CustomUA/1.0", updatedPlaylist.userAgent)
            assertEquals("https://epg.example.com/guide.xml", updatedPlaylist.epgUrl)
            assertEquals(2, updatedPlaylist.channelCount)

            // Favorites must still be preserved after link update
            assertTrue(db.iptvDao().isFavorite("https://stream.example.com/news1.m3u8"))

            // Export remote links JSON & verify new URL is exported
            val exportRes = repo.exportRemotePlaylistLinksJson()
            assertTrue(exportRes is IptvOperationResult.Success)
            val exportedJson = (exportRes as IptvOperationResult.Success).data
            assertTrue(exportedJson.contains("https://new.example.com/updated.m3u8"))

            // Bulk import mix of reachable + offline links preserves both
            val importRes = repo.importRemotePlaylistLinks(
                listOf(
                    M3uPlaylistLinkBackup(name = "Online Source", url = "https://old.example.com/list.m3u8"),
                    M3uPlaylistLinkBackup(name = "Offline Source", url = "https://offline.example.com/backup.m3u8")
                )
            )
            assertTrue(importRes is IptvOperationResult.Success)
            val summary = (importRes as IptvOperationResult.Success).data
            assertEquals(1, summary.syncedCount)
            assertEquals(1, summary.savedOfflineCount)
            val allAfterImport = repo.getAllPlaylistsOnce()
            assertTrue(allAfterImport.any { it.sourceUri == "https://offline.example.com/backup.m3u8" })
        } finally {
            db.close()
        }
    }
}
