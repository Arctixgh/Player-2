package com.prismplay

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.backup.M3uPlaylistLinkBackup
import com.prismplay.data.backup.PrismBackupSerializer
import com.prismplay.data.backup.PrismLibraryBackupSerializer
import com.prismplay.data.local.ApexPlayerDatabase
import com.prismplay.data.model.FavoriteVideoEntity
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.data.model.IptvSourceType
import com.prismplay.data.model.PlaylistEntity
import com.prismplay.data.model.PlaylistItemEntity
import com.prismplay.data.model.StreamBookmarkEntity
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.data.preferences.NavigationPosition
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.data.preferences.PlayerPreferences
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.StreamBufferMode
import com.prismplay.data.repository.PlayerRepository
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

        // Verify scrub thumbnails import bug fix and optional updateNotificationsEnabled field
        val withScrubOff = original.copy(enableScrubThumbnails = false)
        val scrubJson = PrismBackupSerializer.encodeSettingsToJson(
            settings = withScrubOff,
            exportedAtMs = 1700000000001L,
            updateNotificationsEnabled = false
        )
        val decodedScrub = PrismBackupSerializer.decodeSettingsFromJson(scrubJson).getOrThrow()
        assertEquals(withScrubOff, decodedScrub)
        assertFalse(decodedScrub.enableScrubThumbnails)
        assertEquals(false, PrismBackupSerializer.decodeUpdateNotificationsEnabled(scrubJson))
        assertEquals(null, PrismBackupSerializer.decodeUpdateNotificationsEnabled(exportedJson))
        prefs.applySettings(decodedScrub)
        assertFalse(prefs.settings.first().enableScrubThumbnails)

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
                customHeadersRaw = "X-Region: US",
                isFavorite = true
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
        assertTrue(parsedFromJson[0].isFavorite)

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

    @Test
    fun `full v2 library backup round-trips all IPTV, playlist, bookmark, favorite, and watch history data`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sourceDb = Room.inMemoryDatabaseBuilder(context, ApexPlayerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val targetDb = Room.inMemoryDatabaseBuilder(context, ApexPlayerDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val offlineFetcher = object : IptvHttpFetcher {
            override fun openStream(url: String, headers: Map<String, String>, maxBytes: Long): IptvFetchResult {
                return IptvFetchResult.NetworkError("Offline in test")
            }
        }

        try {
            val sourceRepo = PlayerRepository(context, sourceDb)
            val targetRepo = PlayerRepository(context, targetDb)
            val targetIptvRepo = IptvRepository(context, targetDb.iptvDao(), offlineFetcher)

            // Seed remote IPTV playlist (favorite)
            val remoteId = sourceDb.iptvDao().insertPlaylist(
                IptvPlaylistEntity(
                    name = "Global News",
                    sourceType = IptvSourceType.REMOTE_URL,
                    sourceUri = "https://iptv.example.com/global.m3u8",
                    epgUrl = "https://iptv.example.com/global.xml",
                    userAgent = "PrismUA/2",
                    isFavorite = true
                )
            )
            // Seed local IPTV playlist (favorite) with cached channel + VLC headers + DRM
            val localId = sourceDb.iptvDao().insertPlaylist(
                IptvPlaylistEntity(
                    name = "Local File List",
                    sourceType = IptvSourceType.LOCAL_FILE,
                    sourceUri = "content://docs/local_channels.m3u",
                    isFavorite = true,
                    channelCount = 1
                )
            )
            sourceDb.iptvDao().insertChannels(
                listOf(
                    IptvChannelEntity(
                        playlistId = localId,
                        channelKey = "ch_local_1",
                        name = "Cinema One",
                        streamUrl = "https://cdn.example.com/cinema.mpd",
                        groupTitle = "Movies",
                        tvgId = "cinema.1",
                        vlcUserAgent = "CinemaUA",
                        vlcReferer = "https://cinema.example.com",
                        vlcOrigin = "https://cinema.example.com",
                        drmLicenseType = "org.w3.clearkey",
                        drmLicenseKey = "abc:def",
                        orderIndex = 0
                    )
                )
            )
            sourceDb.iptvDao().upsertFavorite(
                IptvFavoriteEntity(
                    streamUrl = "https://cdn.example.com/cinema.mpd",
                    channelKey = "ch_local_1",
                    playlistId = localId,
                    name = "Cinema One",
                    groupTitle = "Movies",
                    drmLicenseType = "org.w3.clearkey",
                    drmLicenseKey = "abc:def",
                    addedAt = 1000L
                )
            )
            sourceDb.iptvDao().upsertRecentChannel(
                IptvRecentChannelEntity(
                    streamUrl = "https://iptv.example.com/news.m3u8",
                    channelKey = "ch_news_1",
                    playlistId = remoteId,
                    name = "News HD",
                    groupTitle = "News",
                    watchedAt = 2000L
                )
            )
            // Seed custom playlist & ordered items
            val customPlId = sourceDb.playlistDao().createPlaylist(PlaylistEntity(name = "Weekend Watch", createdAt = 3000L))
            sourceDb.playlistDao().insertItem(
                PlaylistItemEntity(playlistId = customPlId, uri = "https://cdn.example.com/a.mp4", title = "Movie A", durationMs = 60000L, orderIndex = 0)
            )
            sourceDb.playlistDao().insertItem(
                PlaylistItemEntity(playlistId = customPlId, uri = "https://cdn.example.com/b.mp4", title = "Movie B", durationMs = 120000L, orderIndex = 1)
            )
            // Seed stream bookmark, favorite video, and watch history
            sourceDb.streamBookmarkDao().insert(
                StreamBookmarkEntity(
                    url = "https://live.example.com/event.m3u8",
                    title = "Live Event",
                    format = "HLS",
                    userAgent = "EventUA",
                    createdAt = 4000L
                )
            )
            sourceDb.favoriteVideoDao().insert(
                FavoriteVideoEntity(
                    uri = "https://cdn.example.com/fav.mp4",
                    title = "Fav Video",
                    durationMs = 90000L,
                    resolution = "1080p",
                    isStream = true,
                    addedAt = 5000L
                )
            )
            sourceDb.watchHistoryDao().upsert(
                WatchHistoryEntity(
                    uri = "https://cdn.example.com/a.mp4",
                    title = "Movie A",
                    durationMs = 60000L,
                    lastPositionMs = 15000L,
                    updatedAt = 6000L,
                    isCompleted = false,
                    isStream = true
                )
            )

            // Export -> JSON -> Decode -> Import into clean DB
            val backup = sourceRepo.exportLibraryBackup()
            val json = PrismLibraryBackupSerializer.encodeLibraryBackupToJson(backup, exportedAtMs = 9999L)
            assertTrue(json.contains("\"type\": \"prismplay_library_backup\""))
            assertTrue(json.contains("local_channels.m3u"))

            val decoded = PrismLibraryBackupSerializer.decodeLibraryBackup(json).getOrThrow()
            val summary = targetRepo.importLibraryBackup(decoded, targetIptvRepo)
            assertEquals(1, summary.remoteSavedOfflineCount)
            assertEquals(1, summary.localPlaylistsImported)
            assertEquals(1, summary.localChannelsImported)
            assertEquals(1, summary.iptvFavoritesImported)
            assertEquals(1, summary.iptvRecentsImported)
            assertEquals(1, summary.customPlaylistsImported)
            assertEquals(2, summary.customPlaylistItemsImported)
            assertEquals(1, summary.bookmarksImported)
            assertEquals(1, summary.favoritesImported)
            assertEquals(1, summary.historyImported)

            // Verify restored data integrity + remapped playlistIds + favorite flags
            val targetPlaylists = targetDb.iptvDao().getAllPlaylistsOnce()
            val restoredRemote = targetPlaylists.first { it.sourceType == IptvSourceType.REMOTE_URL }
            val restoredLocal = targetPlaylists.first { it.sourceType == IptvSourceType.LOCAL_FILE }
            assertTrue(restoredRemote.isFavorite)
            assertTrue(restoredLocal.isFavorite)
            val restoredChannels = targetDb.iptvDao().getChannelsForPlaylistOnce(restoredLocal.id)
            assertEquals(1, restoredChannels.size)
            assertEquals("CinemaUA", restoredChannels[0].vlcUserAgent)
            assertEquals("org.w3.clearkey", restoredChannels[0].drmLicenseType)
            assertEquals("abc:def", restoredChannels[0].drmLicenseKey)
            val restoredIptvFavs = targetDb.iptvDao().getAllFavoritesOnce()
            assertEquals(1, restoredIptvFavs.size)
            assertEquals(restoredLocal.id, restoredIptvFavs[0].playlistId)
            val restoredIptvRecents = targetDb.iptvDao().getAllRecentChannelsOnce()
            assertEquals(1, restoredIptvRecents.size)
            assertEquals(restoredRemote.id, restoredIptvRecents[0].playlistId)
            val restoredCustomPlaylists = targetDb.playlistDao().getAllPlaylistsOnce()
            assertEquals(1, restoredCustomPlaylists.size)
            assertEquals(2, targetDb.playlistDao().getItemsForPlaylistOnce(restoredCustomPlaylists[0].id).size)
            assertEquals(1, targetDb.streamBookmarkDao().getAllBookmarksOnce().size)
            assertEquals(1, targetDb.favoriteVideoDao().getAllFavoritesOnce().size)
            assertEquals(15000L, targetDb.watchHistoryDao().getByUri("https://cdn.example.com/a.mp4")?.lastPositionMs)

            // Re-importing should NOT duplicate custom playlist items
            val reimport = targetRepo.importLibraryBackup(decoded, targetIptvRepo)
            assertEquals(0, reimport.customPlaylistItemsImported)
            assertEquals(2, targetDb.playlistDao().getItemsForPlaylistOnce(restoredCustomPlaylists[0].id).size)

            // Backward compatibility: decodeLibraryBackup reads v1 JSON & plain-text URLs
            val v1Json = PrismBackupSerializer.encodeM3uLinksToJson(listOf(restoredRemote))
            val fromV1 = PrismLibraryBackupSerializer.decodeLibraryBackup(v1Json).getOrThrow()
            assertEquals(1, fromV1.remotePlaylists.size)
            assertTrue(fromV1.remotePlaylists[0].isFavorite)
            val fromPlain = PrismLibraryBackupSerializer.decodeLibraryBackup("Sports | https://example.com/s.m3u8").getOrThrow()
            assertEquals(1, fromPlain.remotePlaylists.size)
            assertEquals("Sports", fromPlain.remotePlaylists[0].name)
        } finally {
            sourceDb.close()
            targetDb.close()
        }
    }
}
