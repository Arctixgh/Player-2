package com.prismplay

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.prismplay.data.local.ApexPlayerDatabase
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvSourceType
import com.prismplay.diagnostics.AppLogger
import com.prismplay.iptv.IptvFetchResult
import com.prismplay.iptv.IptvHttpFetcher
import com.prismplay.iptv.IptvOperationResult
import com.prismplay.iptv.IptvPlaylistScanEngine
import com.prismplay.iptv.IptvQuarantineStore
import com.prismplay.iptv.IptvRepository
import com.prismplay.iptv.IptvStreamHealthStatus
import com.prismplay.iptv.IptvStreamProbeResult
import com.prismplay.iptv.IptvStreamProber
import com.prismplay.iptv.OkHttpIptvStreamProber
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IptvFaultTolerantScannerTest {

    private lateinit var context: Context
    private lateinit var database: ApexPlayerDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppLogger.init(context)
        AppLogger.clearAll()
        database = Room.inMemoryDatabaseBuilder(context, ApexPlayerDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `verifyAndEjectStreams isolates failing playlist, ejects unresponsive streams, and preserves alive channels`() = runBlocking {
        val dao = database.iptvDao()
        val deadPlaylistId = dao.insertPlaylist(
            IptvPlaylistEntity(
                name = "DeadSource",
                sourceType = IptvSourceType.REMOTE_URL,
                sourceUri = "http://192.168.1.6:8080/dead.m3u",
                channelCount = 2
            )
        )
        dao.replaceChannelsForPlaylist(
            deadPlaylistId,
            listOf(
                IptvChannelEntity(
                    playlistId = deadPlaylistId,
                    channelKey = "dead_1",
                    name = "Dead Stream 1",
                    streamUrl = "http://192.168.1.6:8080/live/1.ts",
                    orderIndex = 0
                ),
                IptvChannelEntity(
                    playlistId = deadPlaylistId,
                    channelKey = "dead_2",
                    name = "Dead Stream 2",
                    streamUrl = "http://192.168.1.6:8080/live/2.ts",
                    orderIndex = 1
                )
            )
        )

        val healthyPlaylistId = dao.insertPlaylist(
            IptvPlaylistEntity(
                name = "HealthyPack",
                sourceType = IptvSourceType.REMOTE_URL,
                sourceUri = "https://healthy.example.com/list.m3u",
                channelCount = 4
            )
        )
        dao.replaceChannelsForPlaylist(
            healthyPlaylistId,
            listOf(
                IptvChannelEntity(
                    playlistId = healthyPlaylistId,
                    channelKey = "h_alive_1",
                    name = "Alive News",
                    streamUrl = "https://cdn.example.com/news.m3u8",
                    orderIndex = 0
                ),
                IptvChannelEntity(
                    playlistId = healthyPlaylistId,
                    channelKey = "h_404",
                    name = "Removed Channel",
                    streamUrl = "https://cdn.example.com/missing.m3u8",
                    orderIndex = 1
                ),
                IptvChannelEntity(
                    playlistId = healthyPlaylistId,
                    channelKey = "h_crash",
                    name = "Crashing Probe",
                    streamUrl = "https://crash.example.com/live.m3u8",
                    orderIndex = 2
                ),
                IptvChannelEntity(
                    playlistId = healthyPlaylistId,
                    channelKey = "h_alive_2",
                    name = "Alive Sports",
                    streamUrl = "https://cdn.example.com/sports.m3u8",
                    orderIndex = 3
                )
            )
        )

        val fakeFetcher = object : IptvHttpFetcher {
            override fun openStream(url: String, headers: Map<String, String>, maxBytes: Long): IptvFetchResult {
                return if (url.contains("192.168.1.6")) {
                    IptvFetchResult.NetworkError("Network error: Failed to connect to /192.168.1.6:8080.")
                } else {
                    val m3u = """
                        #EXTM3U
                        #EXTINF:-1,Alive News
                        https://cdn.example.com/news.m3u8
                        #EXTINF:-1,Removed Channel
                        https://cdn.example.com/missing.m3u8
                        #EXTINF:-1,Crashing Probe
                        https://crash.example.com/live.m3u8
                        #EXTINF:-1,Alive Sports
                        https://cdn.example.com/sports.m3u8
                    """.trimIndent()
                    val stream = ByteArrayInputStream(m3u.toByteArray(StandardCharsets.UTF_8))
                    IptvFetchResult.Success(stream, stream)
                }
            }
        }

        val fakeProber = object : IptvStreamProber {
            override fun probe(url: String, headers: Map<String, String>, timeoutMs: Long): IptvStreamProbeResult {
                return when {
                    url.contains("192.168.1.6") -> IptvStreamProbeResult(
                        status = IptvStreamHealthStatus.UNREACHABLE,
                        reason = "Connection refused"
                    )
                    url.contains("missing.m3u8") -> IptvStreamProbeResult(
                        status = IptvStreamHealthStatus.HTTP_ERROR,
                        httpCode = 404,
                        reason = "HTTP 404"
                    )
                    url.contains("crash.example.com") -> throw RuntimeException("unexpected prober crash")
                    else -> IptvStreamProbeResult(status = IptvStreamHealthStatus.ALIVE, httpCode = 200)
                }
            }
        }

        val quarantineFile = java.io.File.createTempFile("iptv_quarantine_test", ".json")
        quarantineFile.deleteOnExit()
        val quarantineStore = IptvQuarantineStore(quarantineFile)

        val repo = IptvRepository(
            context = context,
            iptvDao = dao,
            httpFetcher = fakeFetcher,
            streamProber = fakeProber,
            quarantineStore = quarantineStore
        )

        val report = repo.verifyAndEjectStreams(
            playlistId = null,
            refreshSourcesFirst = true,
            autoEject = true,
            maxChannelsPerScan = 100
        )

        assertEquals(6, report.scannedCount)
        assertEquals(2, report.aliveCount)
        assertEquals(4, report.ejectedCount)
        assertEquals(listOf("DeadSource"), report.failedPlaylistNames)
        assertTrue(report.hasIssues)
        assertFalse(report.wasCancelled)
        assertTrue(report.summaryMessage().contains("quarantined"))

        // Unresponsive streams were removed from active Room tables and counts resynced
        assertEquals(0, dao.getChannelsForPlaylistOnce(deadPlaylistId).size)
        assertEquals(0, dao.getPlaylistById(deadPlaylistId)!!.channelCount)

        val remainingHealthy = dao.getChannelsForPlaylistOnce(healthyPlaylistId)
        assertEquals(2, remainingHealthy.size)
        assertEquals(listOf("Alive News", "Alive Sports"), remainingHealthy.map { it.name })
        assertEquals(2, dao.getPlaylistById(healthyPlaylistId)!!.channelCount)

        // All 4 unresponsive streams are safely persisted in recoverable quarantine
        assertEquals(4, repo.quarantinedChannels.value.size)
        val reloadedStore = IptvQuarantineStore(quarantineFile)
        assertEquals(4, reloadedStore.quarantinedChannels.value.size)

        // Restore one quarantined channel cleanly
        val oneToRestore = repo.quarantinedChannels.value.first { it.name == "Removed Channel" }
        val singleRestore = repo.restoreQuarantinedChannel(oneToRestore.quarantineKey)
        assertTrue(singleRestore is IptvOperationResult.Success)
        assertEquals(1, (singleRestore as IptvOperationResult.Success).data)
        assertEquals(3, repo.quarantinedChannels.value.size)
        assertEquals(3, dao.getChannelsForPlaylistOnce(healthyPlaylistId).size)
        assertEquals(3, dao.getPlaylistById(healthyPlaylistId)!!.channelCount)

        // Restore remaining quarantined channels
        val restoreAll = repo.restoreAllQuarantinedChannels()
        assertTrue(restoreAll is IptvOperationResult.Success)
        assertEquals(3, (restoreAll as IptvOperationResult.Success).data)
        assertEquals(0, repo.quarantinedChannels.value.size)
        assertEquals(2, dao.getChannelsForPlaylistOnce(deadPlaylistId).size)
        assertEquals(2, dao.getPlaylistById(deadPlaylistId)!!.channelCount)
        assertEquals(4, dao.getChannelsForPlaylistOnce(healthyPlaylistId).size)
        assertEquals(4, dao.getPlaylistById(healthyPlaylistId)!!.channelCount)

        // Clear permanently empties store and removes file
        repo.clearQuarantinedChannels()
        assertTrue(repo.quarantinedChannels.value.isEmpty())
        assertFalse(quarantineFile.exists())
    }

    @Test
    fun `host circuit breaker skips dead host after threshold without tripping on HTTP 404`() = runBlocking {
        val probeCalls = ConcurrentHashMap<String, AtomicInteger>()
        val prober = object : IptvStreamProber {
            override fun probe(url: String, headers: Map<String, String>, timeoutMs: Long): IptvStreamProbeResult {
                probeCalls.computeIfAbsent(url) { AtomicInteger(0) }.incrementAndGet()
                return when {
                    url.contains("192.168.1.6:8080") -> IptvStreamProbeResult(
                        status = IptvStreamHealthStatus.TIMEOUT,
                        reason = "Connection timed out"
                    )
                    url.contains("cdn.example.com/dead") -> IptvStreamProbeResult(
                        status = IptvStreamHealthStatus.HTTP_ERROR,
                        httpCode = 404,
                        reason = "HTTP 404"
                    )
                    else -> IptvStreamProbeResult(status = IptvStreamHealthStatus.ALIVE, httpCode = 200)
                }
            }
        }

        val engine = IptvPlaylistScanEngine(prober = prober, hostFailureThreshold = 3)
        val deadHostChannels = (1..10).map { idx ->
            IptvChannelEntity(
                id = idx.toLong(),
                playlistId = 1L,
                channelKey = "dead_$idx",
                name = "Dead LAN $idx",
                streamUrl = "http://192.168.1.6:8080/ch/$idx.ts",
                orderIndex = idx
            )
        }
        val cdnChannels = (1..4).map { idx ->
            IptvChannelEntity(
                id = (100 + idx).toLong(),
                playlistId = 2L,
                channelKey = "cdn_dead_$idx",
                name = "CDN Missing $idx",
                streamUrl = "https://cdn.example.com/dead/$idx.m3u8",
                orderIndex = idx
            )
        } + IptvChannelEntity(
            id = 105L,
            playlistId = 2L,
            channelKey = "cdn_alive",
            name = "CDN Alive",
            streamUrl = "https://cdn.example.com/live/ok.m3u8",
            orderIndex = 5
        )

        val outcome = engine.scanChannels(
            channels = deadHostChannels + cdnChannels,
            playlistNames = mapOf(1L to "LAN", 2L to "CDN"),
            headersForChannel = { emptyMap() },
            maxConcurrency = 1
        )

        assertEquals(15, outcome.scannedCount)
        assertEquals(1, outcome.aliveCount)
        assertEquals(14, outcome.ejectedStreams.size)

        // Dead host was probed only 3 times before circuit breaker tripped for the remaining 7 channels
        val deadHostTotalProbes = deadHostChannels.sumOf { probeCalls[it.streamUrl]?.get() ?: 0 }
        assertEquals(3, deadHostTotalProbes)
        assertTrue(outcome.ejectedStreams.any { it.reason.contains("skipped") })

        // Healthy CDN returning HTTP 404 on 4 items never tripped circuit breaker, so Alive item was verified
        assertEquals(1, probeCalls["https://cdn.example.com/live/ok.m3u8"]?.get())
    }

    @Test
    fun `OkHttpIptvStreamProber falls back from HEAD 405 to Range GET and rejects invalid URLs`() {
        val methods = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                methods.add(req.method)
                val code = when {
                    req.url.encodedPath.contains("no-head") && req.method == "HEAD" -> 405
                    req.url.encodedPath.contains("no-head") && req.method == "GET" -> 206
                    req.url.encodedPath.contains("missing") -> 404
                    else -> 200
                }
                val body = if (req.method == "HEAD") {
                    ByteArray(0).toResponseBody("text/plain".toMediaType())
                } else {
                    "#EXTM3U".toResponseBody("application/vnd.apple.mpegurl".toMediaType())
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("Test")
                    .body(body)
                    .build()
            }
            .build()

        val prober = OkHttpIptvStreamProber(baseClient = client)

        val fallbackRes = prober.probe("https://example.com/no-head.m3u8", emptyMap(), 3_000L)
        assertTrue(fallbackRes.isAlive)
        assertEquals(206, fallbackRes.httpCode)
        assertEquals(listOf("HEAD", "GET"), methods)

        val missingRes = prober.probe("https://example.com/missing.m3u8", emptyMap(), 3_000L)
        assertEquals(IptvStreamHealthStatus.HTTP_ERROR, missingRes.status)
        assertEquals(404, missingRes.httpCode)

        val invalidRes = prober.probe("javascript:alert(1)", emptyMap(), 3_000L)
        assertEquals(IptvStreamHealthStatus.INVALID_URL, invalidRes.status)
    }
}
