package com.prismplay

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.local.ApexPlayerDatabase
import com.prismplay.data.model.IptvChannelSort
import com.prismplay.data.model.IptvSourceType
import com.prismplay.data.model.detectedLanguage
import com.prismplay.diagnostics.AppLogger
import com.prismplay.iptv.IptvFetchResult
import com.prismplay.iptv.IptvHttpFetcher
import com.prismplay.iptv.IptvLanguageDetector
import com.prismplay.iptv.IptvM3uParseResult
import com.prismplay.iptv.IptvM3uParser
import com.prismplay.iptv.IptvOperationResult
import com.prismplay.iptv.IptvParseErrorType
import com.prismplay.iptv.IptvRepository
import com.prismplay.iptv.IptvXmltvParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IptvFeatureTest {

    private lateinit var context: Context
    private lateinit var database: ApexPlayerDatabase
    private lateinit var fakeFetcher: FakeIptvHttpFetcher
    private lateinit var repository: IptvRepository

    private class FakeIptvHttpFetcher : IptvHttpFetcher {
        val responses = mutableMapOf<String, () -> IptvFetchResult>()
        val capturedRequests = mutableListOf<Pair<String, Map<String, String>>>()

        override fun openStream(
            url: String,
            headers: Map<String, String>,
            maxBytes: Long
        ): IptvFetchResult {
            capturedRequests.add(url to headers)
            val provider = responses[url]
                ?: return IptvFetchResult.HttpError(404, "Playlist or EPG source not found or expired (HTTP 404).")
            return provider()
        }

        fun respondText(url: String, text: String) {
            responses[url] = {
                val stream = ByteArrayInputStream(text.toByteArray(StandardCharsets.UTF_8))
                IptvFetchResult.Success(stream = stream, closeable = stream)
            }
        }

        fun respondBytes(url: String, bytes: ByteArray) {
            responses[url] = {
                val stream = ByteArrayInputStream(bytes)
                IptvFetchResult.Success(stream = stream, closeable = stream)
            }
        }

        fun respondError(url: String, result: IptvFetchResult) {
            responses[url] = { result }
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppLogger.init(context)
        AppLogger.clearAll()
        database = Room.inMemoryDatabaseBuilder(context, ApexPlayerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeFetcher = FakeIptvHttpFetcher()
        repository = IptvRepository(
            context = context,
            iptvDao = database.iptvDao(),
            httpFetcher = fakeFetcher
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `parses rich M3U attributes, EXTGRP, EXTVLCOPT, pipe headers, and malformed metadata safely`() {
        val sampleM3u = """
            #EXTM3U url-tvg="https://epg.example.com/guide.xml.gz"
            #EXTINF:-1 tvg-id="bbc.news.uk" tvg-name="BBC World News" tvg-logo="https://logos.example.com/bbc.png" group-title="News, Global" tvg-country="UK" tvg-language="English",BBC News HD
            #EXTVLCOPT:http-user-agent=ChannelVlcUA/1.0
            #EXTVLCOPT:http-referrer=https://ref.bbc.example/
            #EXTVLCOPT:http-origin=https://origin.bbc.example
            https://live.example.com/bbc/master.m3u8
            #EXTINF:-1 tvg-id=sports.1 group-title="Sports" tvg-country=US tvg-language=English,Sports Arena 1
            https://live.example.com/sports/ch1.m3u8|User-Agent=PipeUA%2F2.0&Referer=https%3A%2F%2Fpipe.example%2F
            #EXTINF:-1,Fallback Group Channel
            #EXTGRP:Documentary
            https://live.example.com/doc/stream.ts
            #EXTINF:-1 tvg-logo="javascript:alert(1)" broken_attr,Unlisted Channel
            https://live.example.com/unlisted/live.m3u8
            #EXTINF:-1,Blocked File Scheme
            file:///etc/passwd
        """.trimIndent()

        val result = IptvM3uParser.parse(sampleM3u, playlistId = 7L)
        assertTrue(result is IptvM3uParseResult.Success)
        val success = result as IptvM3uParseResult.Success

        assertEquals("https://epg.example.com/guide.xml.gz", success.epgUrl)
        assertEquals(4, success.channels.size)

        val ch0 = success.channels[0]
        assertEquals("BBC News HD", ch0.name)
        assertEquals("bbc.news.uk", ch0.tvgId)
        assertEquals("BBC World News", ch0.tvgName)
        assertEquals("https://logos.example.com/bbc.png", ch0.logoUrl)
        assertEquals("News, Global", ch0.groupTitle)
        assertEquals("UK", ch0.country)
        assertEquals("English", ch0.language)
        assertEquals("ChannelVlcUA/1.0", ch0.vlcUserAgent)
        assertEquals("https://ref.bbc.example/", ch0.vlcReferer)
        assertEquals("https://origin.bbc.example", ch0.vlcOrigin)

        val ch1 = success.channels[1]
        assertEquals("Sports Arena 1", ch1.name)
        assertEquals("https://live.example.com/sports/ch1.m3u8", ch1.streamUrl)
        assertEquals("PipeUA/2.0", ch1.vlcUserAgent)
        assertEquals("https://pipe.example/", ch1.vlcReferer)

        val ch2 = success.channels[2]
        assertEquals("Documentary", ch2.groupTitle)

        // Unsafe logo scheme stripped; missing group falls back to Uncategorized; file:// stream rejected
        val ch3 = success.channels[3]
        assertEquals("Unlisted Channel", ch3.name)
        assertNull(ch3.logoUrl)
        assertEquals("Uncategorized", ch3.groupTitle)
    }

    @Test
    fun `distinguishes single HLS media and master manifests from multi-channel IPTV M3U8 playlists`() {
        val hlsMediaManifest = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:6
            #EXT-X-MEDIA-SEQUENCE:100
            #EXTINF:6.000,
            segment_100.ts
            #EXTINF:6.000,
            segment_101.ts
            #EXT-X-ENDLIST
        """.trimIndent()

        val mediaResult = IptvM3uParser.parse(hlsMediaManifest, playlistId = 1L)
        assertTrue(mediaResult is IptvM3uParseResult.Error)
        assertEquals(
            IptvParseErrorType.SINGLE_HLS_STREAM,
            (mediaResult as IptvM3uParseResult.Error).type
        )

        val hlsMasterManifest = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=2800000,RESOLUTION=1280x720
            https://cdn.example.com/live/720p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=1920x1080
            https://cdn.example.com/live/1080p.m3u8
        """.trimIndent()

        val masterResult = IptvM3uParser.parse(hlsMasterManifest, playlistId = 1L)
        assertTrue(masterResult is IptvM3uParseResult.Error)
        assertEquals(
            IptvParseErrorType.SINGLE_HLS_STREAM,
            (masterResult as IptvM3uParseResult.Error).type
        )

        val htmlPage = "<!DOCTYPE html><html><body>403 Forbidden</body></html>"
        val htmlResult = IptvM3uParser.parse(htmlPage, playlistId = 1L)
        assertTrue(htmlResult is IptvM3uParseResult.Error)
        assertEquals(IptvParseErrorType.INVALID_FORMAT, (htmlResult as IptvM3uParseResult.Error).type)

        val emptyM3u = "#EXTM3U\n# No channels here\n"
        val emptyResult = IptvM3uParser.parse(emptyM3u, playlistId = 1L)
        assertTrue(emptyResult is IptvM3uParseResult.Error)
        assertEquals(IptvParseErrorType.EMPTY_PLAYLIST, (emptyResult as IptvM3uParseResult.Error).type)
    }

    @Test
    fun `imports remote M3U8 playlist with custom headers, preserves favorites on refresh, and redacts secrets in logs`() =
        runBlocking {
            val playlistUrl = "https://iptv.example.com/sub/channels.m3u8?token=SUPER_SECRET_TOKEN"
            val initialM3u = """
                #EXTM3U
                #EXTINF:-1 tvg-id="ch.news" group-title="News",Global News 24
                https://cdn.example.com/news/index.m3u8
                #EXTINF:-1 tvg-id="ch.music" group-title="Music",Prism Music TV
                #EXTVLCOPT:http-user-agent=ChannelSpecificUA
                https://cdn.example.com/music/index.m3u8
            """.trimIndent()
            fakeFetcher.respondText(playlistUrl, initialM3u)

            val addResult = repository.addRemotePlaylist(
                name = "World IPTV",
                url = playlistUrl,
                userAgent = "PlaylistUA/3.4",
                referer = "https://portal.example.com/",
                authHeader = "Bearer TOP_SECRET_JWT_999",
                customHeadersRaw = "X-Device-Id: android-tv-01\nX-Region: global"
            )
            assertTrue(addResult is IptvOperationResult.Success)
            val playlist = (addResult as IptvOperationResult.Success).data
            assertEquals("World IPTV", playlist.name)
            assertEquals(2, playlist.channelCount)

            // Verify custom headers were sent on the HTTP request
            val (_, sentHeaders) = fakeFetcher.capturedRequests.last()
            assertEquals("PlaylistUA/3.4", sentHeaders["User-Agent"])
            assertEquals("https://portal.example.com/", sentHeaders["Referer"])
            assertEquals("Bearer TOP_SECRET_JWT_999", sentHeaders["Authorization"])
            assertEquals("android-tv-01", sentHeaders["X-Device-Id"])
            assertEquals("global", sentHeaders["X-Region"])

            // Verify sensitive token/auth values are NEVER logged
            val combinedLogs = AppLogger.logs.value.joinToString("\n") { "${it.message} ${it.details}" }
            assertFalse(combinedLogs.contains("SUPER_SECRET_TOKEN"))
            assertFalse(combinedLogs.contains("TOP_SECRET_JWT_999"))

            // Verify playback header merging (channel #EXTVLCOPT overrides playlist UA, keeps playlist Authorization)
            val savedChannels = repository.getChannelsForPlaylist(playlist.id).first()
            assertEquals(2, savedChannels.size)
            val musicChannel = savedChannels.first { it.tvgId == "ch.music" }
            val playbackHeaders = IptvRepository.buildPlaybackHeaders(playlist, musicChannel)
            assertEquals("ChannelSpecificUA", playbackHeaders["User-Agent"])
            assertEquals("Bearer TOP_SECRET_JWT_999", playbackHeaders["Authorization"])
            assertEquals("https://portal.example.com/", playbackHeaders["Referer"])
            assertEquals("android-tv-01", playbackHeaders["X-Device-Id"])

            // Favorite a channel and record watch history
            val newsChannel = savedChannels.first { it.tvgId == "ch.news" }
            repository.toggleFavorite(newsChannel)
            repository.recordWatchedChannel(newsChannel)
            assertEquals(1, repository.favorites.first().size)
            assertEquals(1, repository.recentChannels.first().size)

            // Refresh playlist with an updated channel lineup -> favorites MUST survive refresh
            val updatedM3u = """
                #EXTM3U
                #EXTINF:-1 tvg-id="ch.news" group-title="News",Global News 24 HD
                https://cdn.example.com/news/index.m3u8
                #EXTINF:-1 tvg-id="ch.sports" group-title="Sports",Live Sports HD
                https://cdn.example.com/sports/index.m3u8
                #EXTINF:-1 tvg-id="ch.science" group-title="Science",Science World
                https://cdn.example.com/science/index.m3u8
            """.trimIndent()
            fakeFetcher.respondText(playlistUrl, updatedM3u)

            val refreshResult = repository.refreshPlaylist(playlist.id)
            assertTrue(refreshResult is IptvOperationResult.Success)
            assertEquals(3, (refreshResult as IptvOperationResult.Success).data)

            val refreshedChannels = repository.getChannelsForPlaylist(playlist.id).first()
            assertEquals(3, refreshedChannels.size)
            val categories = repository.getCategoriesForPlaylist(playlist.id).first()
            assertEquals(3, categories.size)

            // Favorite and history are intact after playlist refresh
            val favoritesAfterRefresh = repository.favorites.first()
            assertEquals(1, favoritesAfterRefresh.size)
            assertEquals("https://cdn.example.com/news/index.m3u8", favoritesAfterRefresh.first().streamUrl)

            // Rename and delete playlist
            repository.renamePlaylist(playlist.id, "Global Live TV")
            assertEquals("Global Live TV", repository.getPlaylistById(playlist.id)?.name)

            repository.deletePlaylist(playlist.id)
            assertNull(repository.getPlaylistById(playlist.id))
            assertTrue(repository.getChannelsForPlaylist(playlist.id).first().isEmpty())
        }

    @Test
    fun `imports local playlist stream and supports multiple playlists simultaneously`() = runBlocking {
        val localM3u1 = """
            #EXTM3U
            #EXTINF:-1 tvg-id="local.1" group-title="Local News",City News 1
            https://local1.example.com/ch1.m3u8
        """.trimIndent()
        val localM3u2 = """
            #EXTM3U
            #EXTINF:-1 tvg-id="local.2" group-title="Sports",Stadium Live
            https://local2.example.com/ch2.m3u8
        """.trimIndent()

        val res1 = repository.importFromStream(
            name = "Local Feed A",
            sourceType = IptvSourceType.LOCAL_FILE,
            sourceUri = "content://downloads/feed_a.m3u",
            inputStream = ByteArrayInputStream(localM3u1.toByteArray(StandardCharsets.UTF_8))
        )
        val res2 = repository.importFromStream(
            name = "Local Feed B",
            sourceType = IptvSourceType.LOCAL_FILE,
            sourceUri = "content://downloads/feed_b.m3u8",
            inputStream = ByteArrayInputStream(localM3u2.toByteArray(StandardCharsets.UTF_8))
        )

        assertTrue(res1 is IptvOperationResult.Success)
        assertTrue(res2 is IptvOperationResult.Success)
        assertEquals(2, repository.playlists.first().size)
        assertEquals(2, repository.allChannels.first().size)
    }

    @Test
    fun `parses plain and gzipped XMLTV EPG feeds, matches tvg-id, and resolves current and upcoming programs`() =
        runBlocking {
            val nowMs = System.currentTimeMillis()
            val fmt = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val startCurrent = fmt.format(Date(nowMs - 20 * 60_000L)) + " +0000"
            val endCurrent = fmt.format(Date(nowMs + 40 * 60_000L)) + " +0000"
            val startNext = fmt.format(Date(nowMs + 40 * 60_000L)) + " +0000"
            val endNext = fmt.format(Date(nowMs + 100 * 60_000L)) + " +0000"

            val xmltv = """
                <?xml version="1.0" encoding="UTF-8"?>
                <tv>
                  <channel id="ch.news"><display-name>Global News</display-name></channel>
                  <programme start="$startCurrent" stop="$endCurrent" channel="ch.news">
                    <title>World Headlines Live</title>
                    <desc>Breaking international coverage.</desc>
                    <category>News</category>
                  </programme>
                  <programme start="$startNext" stop="$endNext" channel="ch.news">
                    <title>Tech Tonight</title>
                    <desc>Weekly technology showcase.</desc>
                    <category>Technology</category>
                  </programme>
                  <programme start="$startCurrent" stop="$endCurrent" channel="unmatched.channel">
                    <title>Ignored Show</title>
                  </programme>
                </tv>
            """.trimIndent()

            // Verify timezone offset parsing (+0530 vs UTC)
            val utcTs = IptvXmltvParser.parseXmltvTimestamp("20261208100000 +0000")
            val istTs = IptvXmltvParser.parseXmltvTimestamp("20261208153000 +0530")
            assertNotNull(utcTs)
            assertEquals(utcTs, istTs)

            // Import playlist first
            val playlistRes = repository.importFromStream(
                name = "EPG Test List",
                sourceType = IptvSourceType.LOCAL_FILE,
                sourceUri = "content://downloads/epg_test.m3u",
                inputStream = ByteArrayInputStream(
                    """
                    #EXTM3U
                    #EXTINF:-1 tvg-id="ch.news" group-title="News",Global News
                    https://cdn.example.com/news.m3u8
                    """.trimIndent().toByteArray(StandardCharsets.UTF_8)
                )
            )
            val playlist = (playlistRes as IptvOperationResult.Success).data

            // Serve GZIP-compressed XMLTV EPG feed
            val gzipBytes = ByteArrayOutputStream().use { baos ->
                GZIPOutputStream(baos).use { gz ->
                    gz.write(xmltv.toByteArray(StandardCharsets.UTF_8))
                }
                baos.toByteArray()
            }
            val epgUrl = "https://epg.example.com/guide.xml.gz"
            fakeFetcher.respondBytes(epgUrl, gzipBytes)

            val epgRes = repository.saveAndRefreshEpg(playlist.id, epgUrl)
            assertTrue(epgRes is IptvOperationResult.Success)
            // Only the 2 programs matching tvg-id="ch.news" should be stored
            assertEquals(2, (epgRes as IptvOperationResult.Success).data)

            val storedPrograms = repository.getUpcomingEpgPrograms(nowMs).first()
            assertEquals(2, storedPrograms.size)

            val nowNext = IptvXmltvParser.resolveNowAndNext(storedPrograms, nowMs)
            assertEquals("World Headlines Live", nowNext.current?.title)
            assertEquals("Tech Tonight", nowNext.next?.title)
            val progress = nowNext.progressFraction(nowMs)
            assertTrue(progress in 0.2f..0.5f)
        }

    @Test
    fun `handles unavailable, expired, unauthorized, and malformed remote playlists cleanly`() =
        runBlocking {
            val expiredUrl = "https://iptv.example.com/expired.m3u"
            fakeFetcher.respondError(
                expiredUrl,
                IptvFetchResult.HttpError(410, "Playlist or EPG source not found or expired (HTTP 410).")
            )
            val expiredRes = repository.addRemotePlaylist("Expired", expiredUrl)
            assertTrue(expiredRes is IptvOperationResult.Failure)
            assertTrue((expiredRes as IptvOperationResult.Failure).errorMessage.contains("410"))

            val authUrl = "https://iptv.example.com/private.m3u"
            fakeFetcher.respondError(
                authUrl,
                IptvFetchResult.HttpError(401, "Authentication required or access denied (HTTP 401).")
            )
            val authRes = repository.addRemotePlaylist("Private", authUrl)
            assertTrue(authRes is IptvOperationResult.Failure)
            assertTrue((authRes as IptvOperationResult.Failure).errorMessage.contains("401"))

            val offlineUrl = "https://offline.example.com/list.m3u"
            fakeFetcher.respondError(
                offlineUrl,
                IptvFetchResult.NetworkError("Unable to resolve host.")
            )
            val offlineRes = repository.addRemotePlaylist("Offline", offlineUrl)
            assertTrue(offlineRes is IptvOperationResult.Failure)

            val badSchemeRes = repository.addRemotePlaylist("Bad Scheme", "ftp://example.com/list.m3u")
            assertTrue(badSchemeRes is IptvOperationResult.Failure)
        }

    @Test
    fun `test language detection from metadata, group, name and tvgId`() {
        // Explicit metadata
        assertEquals(IptvLanguageDetector.HINDI, IptvLanguageDetector.detectLanguage(explicitLanguage = "hin"))
        assertEquals(IptvLanguageDetector.ENGLISH, IptvLanguageDetector.detectLanguage(explicitLanguage = "en"))
        assertEquals(IptvLanguageDetector.ODIA, IptvLanguageDetector.detectLanguage(explicitLanguage = "ori"))
        assertEquals(IptvLanguageDetector.TAMIL, IptvLanguageDetector.detectLanguage(explicitLanguage = "tam"))
        assertEquals(IptvLanguageDetector.TELUGU, IptvLanguageDetector.detectLanguage(explicitLanguage = "tel"))
        assertEquals(IptvLanguageDetector.MALAYALAM, IptvLanguageDetector.detectLanguage(explicitLanguage = "mal"))
        assertEquals(IptvLanguageDetector.BENGALI, IptvLanguageDetector.detectLanguage(explicitLanguage = "ben"))
        assertEquals(IptvLanguageDetector.KANNADA, IptvLanguageDetector.detectLanguage(explicitLanguage = "kan"))
        assertEquals(IptvLanguageDetector.MARATHI, IptvLanguageDetector.detectLanguage(explicitLanguage = "mar"))

        // Detection from group title
        assertEquals(IptvLanguageDetector.ODIA, IptvLanguageDetector.detectLanguage(groupTitle = "Odia News"))
        assertEquals(IptvLanguageDetector.HINDI, IptvLanguageDetector.detectLanguage(groupTitle = "Hindi Entertainment"))
        assertEquals(IptvLanguageDetector.BENGALI, IptvLanguageDetector.detectLanguage(groupTitle = "Bangla Movies"))
        assertEquals(IptvLanguageDetector.ENGLISH, IptvLanguageDetector.detectLanguage(groupTitle = "English HD"))

        // Detection from channel name
        assertEquals(IptvLanguageDetector.ODIA, IptvLanguageDetector.detectLanguage(name = "Tarang TV HD"))
        assertEquals(IptvLanguageDetector.TAMIL, IptvLanguageDetector.detectLanguage(name = "Sun TV Tamil"))
        assertEquals(IptvLanguageDetector.TELUGU, IptvLanguageDetector.detectLanguage(name = "Zee Telugu"))
        assertEquals(IptvLanguageDetector.MALAYALAM, IptvLanguageDetector.detectLanguage(name = "Asianet News"))
        assertEquals(IptvLanguageDetector.HINDI, IptvLanguageDetector.detectLanguage(name = "Zee Cinema (Hindi)"))

        // Detection from tvgId
        assertEquals(IptvLanguageDetector.HINDI, IptvLanguageDetector.detectLanguage(tvgId = "ZeeNews.hi"))
        assertEquals(IptvLanguageDetector.ODIA, IptvLanguageDetector.detectLanguage(tvgId = "Tarang.or"))
        assertEquals(IptvLanguageDetector.TAMIL, IptvLanguageDetector.detectLanguage(tvgId = "Vijay.ta"))

        // Fallback
        assertEquals(IptvLanguageDetector.OTHER, IptvLanguageDetector.detectLanguage())
    }

    @Test
    fun `test M3U parsing automatically resolves channel language and supports language sorting`() = runBlocking {
        val m3uContent = """
            #EXTM3U
            #EXTINF:-1 tvg-id="tarang.or" group-title="Odia",Tarang TV
            https://stream.example.com/tarang.m3u8
            #EXTINF:-1 tvg-language="hin" group-title="Entertainment",Zee Cinema
            https://stream.example.com/zeecinema.m3u8
            #EXTINF:-1 group-title="Tamil News",Sun News Tamil
            https://stream.example.com/sunnews.m3u8
            #EXTINF:-1 group-title="Global News",BBC World News
            https://stream.example.com/bbc.m3u8
        """.trimIndent()

        val parsed = IptvM3uParser.parse(m3uContent, playlistId = 1L)
        assertTrue(parsed is IptvM3uParseResult.Success)
        val channels = (parsed as IptvM3uParseResult.Success).channels
        assertEquals(4, channels.size)

        val tarang = channels.first { it.name == "Tarang TV" }
        assertEquals(IptvLanguageDetector.ODIA, tarang.detectedLanguage())

        val zeeCinema = channels.first { it.name == "Zee Cinema" }
        assertEquals(IptvLanguageDetector.HINDI, zeeCinema.detectedLanguage())

        val sunNews = channels.first { it.name == "Sun News Tamil" }
        assertEquals(IptvLanguageDetector.TAMIL, sunNews.detectedLanguage())

        val bbc = channels.first { it.name == "BBC World News" }
        assertEquals(IptvLanguageDetector.ENGLISH, bbc.detectedLanguage())

        // Test sorting by language
        val sortedByLang = channels.sortedWith(
            compareBy<com.prismplay.data.model.IptvChannelEntity> {
                val l = it.detectedLanguage()
                if (l == IptvLanguageDetector.OTHER) "zzz_other" else l.lowercase(Locale.US)
            }.thenBy { it.name.lowercase(Locale.US) }
        )
        val langOrder = sortedByLang.map { it.detectedLanguage() }
        assertEquals(listOf(IptvLanguageDetector.ENGLISH, IptvLanguageDetector.HINDI, IptvLanguageDetector.ODIA, IptvLanguageDetector.TAMIL), langOrder)
    }

    @Test
    fun `test marking playlist as favourite and accessing favourite playlists section`() = runBlocking {
        val pl1 = com.prismplay.data.model.IptvPlaylistEntity(
            id = 1L,
            name = "Indian Live TV",
            sourceType = IptvSourceType.REMOTE_URL,
            sourceUri = "https://iptv.example.com/india.m3u8",
            channelCount = 100,
            isFavorite = false
        )
        val pl2 = com.prismplay.data.model.IptvPlaylistEntity(
            id = 2L,
            name = "Sports Streams",
            sourceType = IptvSourceType.REMOTE_URL,
            sourceUri = "https://iptv.example.com/sports.m3u8",
            channelCount = 20,
            isFavorite = false
        )

        database.iptvDao().insertPlaylist(pl1)
        database.iptvDao().insertPlaylist(pl2)

        // Initially no favorites
        val initialFavs = repository.favoritePlaylists.first()
        assertTrue(initialFavs.isEmpty())

        // Mark Indian Live TV as favourite
        repository.setPlaylistFavorite(pl1.id, true)
        val updatedFavs = repository.favoritePlaylists.first()
        assertEquals(1, updatedFavs.size)
        assertEquals("Indian Live TV", updatedFavs[0].name)
        assertTrue(updatedFavs[0].isFavorite)

        // Mark Sports as favourite too
        repository.setPlaylistFavorite(pl2.id, true)
        val twoFavs = repository.favoritePlaylists.first()
        assertEquals(2, twoFavs.size)

        // Unfavourite Indian Live TV
        repository.setPlaylistFavorite(pl1.id, false)
        val oneFav = repository.favoritePlaylists.first()
        assertEquals(1, oneFav.size)
        assertEquals("Sports Streams", oneFav[0].name)
    }

    @Test
    fun `test large dataset language detection and sorting completes rapidly without crash`() {
        val sampleGroups = listOf("Hindi Movies", "Odia News", "Tamil HD", "Telugu Entertainment", "Global Sports", "Malayalam", "Bengali", "Uncategorized")
        val sampleNames = listOf("Zee Cinema", "Tarang TV", "Sun TV HD", "Star Maa", "BBC World News", "Asianet News", "Star Jalsha", "Random Stream")
        val channels = (1..15_000).map { i ->
            com.prismplay.data.model.IptvChannelEntity(
                id = i.toLong(),
                playlistId = 1L,
                channelKey = "ch_$i",
                name = "${sampleNames[i % sampleNames.size]} $i",
                streamUrl = "https://stream.example.com/ch_$i.m3u8",
                groupTitle = sampleGroups[i % sampleGroups.size],
                tvgId = if (i % 5 == 0) "ch$i.hi" else null,
                language = null
            )
        }

        val startMs = System.currentTimeMillis()
        val indexed = channels.map { ch ->
            Triple(ch, ch.detectedLanguage(), ch.name.lowercase(Locale.US))
        }
        val sorted = indexed.sortedWith(
            compareBy<Triple<com.prismplay.data.model.IptvChannelEntity, String, String>> {
                if (it.second == IptvLanguageDetector.OTHER) "zzz_other" else it.second.lowercase(Locale.US)
            }.thenBy { it.third }
        )
        val elapsedMs = System.currentTimeMillis() - startMs

        assertEquals(15_000, sorted.size)
        assertTrue("Expected fast language sort for 15,000 channels, took ${elapsedMs}ms", elapsedMs < 3_000L)
        // Verify Bengali comes before Hindi and Other is at the end
        assertEquals(IptvLanguageDetector.BENGALI, sorted.first().second)
    }

    @Test
    fun `test favourite channel retains source playlist id for origin display`() = runBlocking {
        val pl = com.prismplay.data.model.IptvPlaylistEntity(
            id = 42L,
            name = "Odisha & India Mega Pack",
            sourceType = IptvSourceType.REMOTE_URL,
            sourceUri = "https://iptv.example.com/mega.m3u8",
            channelCount = 1
        )
        database.iptvDao().insertPlaylist(pl)

        val channel = com.prismplay.data.model.IptvChannelEntity(
            id = 100L,
            playlistId = 42L,
            channelKey = "tarang",
            name = "Tarang TV HD",
            streamUrl = "https://stream.example.com/tarang_hd.m3u8",
            groupTitle = "Odia Entertainment",
            language = IptvLanguageDetector.ODIA
        )
        repository.toggleFavorite(channel)

        val favs = repository.favorites.first()
        val playlistsById = repository.playlists.first().associateBy { it.id }
        assertEquals(1, favs.size)
        assertEquals(42L, favs.first().playlistId)
        assertEquals("Odisha & India Mega Pack", playlistsById[favs.first().playlistId]?.name)
    }

    @Test
    fun `loads more than 3000 channels across multiple playlists via chunked queries without truncation`() = runBlocking {
        val dao = database.iptvDao()
        val p1Id = dao.insertPlaylist(
            com.prismplay.data.model.IptvPlaylistEntity(
                name = "Mega Playlist 1",
                sourceType = IptvSourceType.REMOTE_URL,
                sourceUri = "https://iptv.example.com/mega1.m3u"
            )
        )
        val p2Id = dao.insertPlaylist(
            com.prismplay.data.model.IptvPlaylistEntity(
                name = "Mega Playlist 2",
                sourceType = IptvSourceType.REMOTE_URL,
                sourceUri = "https://iptv.example.com/mega2.m3u"
            )
        )

        val p1Channels = (0 until 2100).map { idx ->
            com.prismplay.data.model.IptvChannelEntity(
                playlistId = p1Id,
                channelKey = "p1_$idx",
                name = "Channel A $idx",
                streamUrl = "https://cdn1.example.com/live/$idx/master.m3u8",
                groupTitle = "General",
                orderIndex = idx
            )
        }
        val p2Channels = (0 until 1500).map { idx ->
            com.prismplay.data.model.IptvChannelEntity(
                playlistId = p2Id,
                channelKey = "p2_$idx",
                name = "Channel B $idx",
                streamUrl = "https://cdn2.example.com/live/$idx/master.m3u8",
                groupTitle = "Sports",
                orderIndex = idx
            )
        }

        dao.replaceChannelsForPlaylist(p1Id, p1Channels)
        dao.replaceChannelsForPlaylist(p2Id, p2Channels)

        val allLoaded = repository.allChannels.first()
        assertEquals(3600, allLoaded.size)
        assertEquals(2100, repository.getChannelsForPlaylist(p1Id).first().size)
        assertEquals(1500, dao.getChannelsForPlaylistOnce(p2Id).size)
        assertEquals("Channel A 0", allLoaded.first().name)
        assertEquals("Channel B 1499", allLoaded.last().name)
    }

    @Test
    fun `refreshAllPlaylists and startup refresh update healthy playlists even when one URL fails or throws`() = runBlocking {
        val dao = database.iptvDao()
        val deadId = dao.insertPlaylist(
            com.prismplay.data.model.IptvPlaylistEntity(
                name = "playlist",
                sourceType = IptvSourceType.REMOTE_URL,
                sourceUri = "http://192.168.1.6:8080/playlist.m3u",
                channelCount = 1,
                lastRefreshedAt = 0L
            )
        )
        dao.replaceChannelsForPlaylist(
            deadId,
            listOf(
                com.prismplay.data.model.IptvChannelEntity(
                    playlistId = deadId,
                    channelKey = "cached_1",
                    name = "Cached Dead Source Channel",
                    streamUrl = "http://192.168.1.6:8080/live/1.ts",
                    orderIndex = 0
                )
            )
        )
        val crashingId = dao.insertPlaylist(
            com.prismplay.data.model.IptvPlaylistEntity(
                name = "CrashFeed",
                sourceType = IptvSourceType.REMOTE_URL,
                sourceUri = "https://crash.example.com/list.m3u",
                lastRefreshedAt = 0L
            )
        )
        val healthyId = dao.insertPlaylist(
            com.prismplay.data.model.IptvPlaylistEntity(
                name = "HealthyPack",
                sourceType = IptvSourceType.REMOTE_URL,
                sourceUri = "https://healthy.example.com/list.m3u",
                lastRefreshedAt = 0L
            )
        )

        fakeFetcher.respondError(
            "http://192.168.1.6:8080/playlist.m3u",
            IptvFetchResult.NetworkError("Network error: Failed to connect to /192.168.1.6:8080.")
        )
        fakeFetcher.responses["https://crash.example.com/list.m3u"] = {
            throw RuntimeException("simulated unexpected failure")
        }
        fakeFetcher.respondText(
            "https://healthy.example.com/list.m3u",
            """
            #EXTM3U
            #EXTINF:-1 tvg-id="news.1",Healthy News HD
            https://cdn.example.com/healthy/news1.m3u8
            #EXTINF:-1 tvg-id="sport.1",Healthy Sports HD
            https://cdn.example.com/healthy/sport1.m3u8
            """.trimIndent()
        )

        val summary = repository.refreshAllPlaylists(preserveErrorClearWhenCached = false)
        assertEquals(3, summary.totalCount)
        assertEquals(1, summary.successCount)
        assertEquals(2, summary.failedCount)
        assertTrue(summary.failedNames.contains("playlist"))
        assertTrue(summary.failedNames.contains("CrashFeed"))

        // Healthy playlist refreshed cleanly
        val healthyAfter = dao.getPlaylistById(healthyId)!!
        assertEquals(2, healthyAfter.channelCount)
        assertNull(healthyAfter.lastError)
        assertTrue(healthyAfter.lastRefreshedAt > 0L)

        // Failing playlist kept its cached channel and recorded its own error
        val deadAfter = dao.getPlaylistById(deadId)!!
        assertNotNull(deadAfter.lastError)
        assertEquals(1, dao.getChannelsForPlaylistOnce(deadId).size)

        // Crashing playlist did not break batch and recorded its own error
        val crashAfter = dao.getPlaylistById(crashingId)!!
        assertNotNull(crashAfter.lastError)

        // Startup refresh also skips/isolates failures and refreshes healthy playlists
        val startupRefreshed = repository.refreshRemotePlaylistsOnStartup(minIntervalMs = 0L)
        assertEquals(1, startupRefreshed)
    }

    @Test
    fun `refreshAllEpgFeeds updates healthy XMLTV guides even when first playlist EPG URL is unreachable`() = runBlocking {
        val dao = database.iptvDao()
        val deadId = dao.insertPlaylist(
            com.prismplay.data.model.IptvPlaylistEntity(
                name = "playlist",
                sourceType = IptvSourceType.REMOTE_URL,
                sourceUri = "http://192.168.1.6:8080/playlist.m3u",
                epgUrl = "http://192.168.1.6:8080/epg.xml"
            )
        )
        val healthyId = dao.insertPlaylist(
            com.prismplay.data.model.IptvPlaylistEntity(
                name = "GoodGuide",
                sourceType = IptvSourceType.REMOTE_URL,
                sourceUri = "https://good.example.com/list.m3u",
                epgUrl = "https://good.example.com/epg.xml"
            )
        )
        dao.replaceChannelsForPlaylist(
            healthyId,
            listOf(
                com.prismplay.data.model.IptvChannelEntity(
                    playlistId = healthyId,
                    channelKey = "good_1",
                    name = "Good Channel 1",
                    streamUrl = "https://good.example.com/live/1.m3u8",
                    tvgId = "good.ch1",
                    orderIndex = 0
                )
            )
        )
        // Playlist with no EPG URL should be ignored
        dao.insertPlaylist(
            com.prismplay.data.model.IptvPlaylistEntity(
                name = "NoEpg",
                sourceType = IptvSourceType.REMOTE_URL,
                sourceUri = "https://noepg.example.com/list.m3u",
                epgUrl = null
            )
        )

        val fmt = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val now = System.currentTimeMillis()
        val startStr = fmt.format(Date(now - 10 * 60_000L))
        val endStr = fmt.format(Date(now + 50 * 60_000L))
        val sampleXmltv = """
            <?xml version="1.0" encoding="UTF-8"?>
            <tv>
              <programme start="$startStr" stop="$endStr" channel="good.ch1">
                <title>Live Match</title>
              </programme>
            </tv>
        """.trimIndent()

        fakeFetcher.respondError(
            "http://192.168.1.6:8080/epg.xml",
            IptvFetchResult.NetworkError("Network error: Failed to connect to /192.168.1.6:8080.")
        )
        fakeFetcher.respondText("https://good.example.com/epg.xml", sampleXmltv)

        val summary = repository.refreshAllEpgFeeds()
        assertEquals(2, summary.totalCount)
        assertEquals(1, summary.successCount)
        assertEquals(listOf("playlist"), summary.failedNames)

        val deadAfter = dao.getPlaylistById(deadId)!!
        assertNotNull(deadAfter.epgLastError)

        val healthyAfter = dao.getPlaylistById(healthyId)!!
        assertNull(healthyAfter.epgLastError)
        assertTrue(healthyAfter.epgLastRefreshedAt > 0L)
        assertEquals(1, dao.observeUpcomingEpgSafely(now - 60_000L).first().size)
    }
}
