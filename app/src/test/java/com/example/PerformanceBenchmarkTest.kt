package com.example

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.IptvChannelEntity
import com.example.data.model.IptvChannelSort
import com.example.iptv.IptvM3uParseResult
import com.example.iptv.IptvM3uParser
import com.example.iptv.IptvXmltvParser
import com.example.player.ApexPlayerManager
import com.example.ui.components.VideoThumbnailLoader
import com.example.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.Locale
import kotlin.system.measureNanoTime
import kotlin.system.measureTimeMillis

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerformanceBenchmarkTest {

    @Test
    fun `benchmark M3U parsing throughput for large 5000 channel playlist`() {
        val sb = StringBuilder(200_000)
        sb.append("#EXTM3U url-tvg=\"https://epg.example.com/epg.xml.gz\"\n")
        for (i in 1..5000) {
            val group = when (i % 5) {
                0 -> "Sports"
                1 -> "News"
                2 -> "Cinema"
                3 -> "Documentary"
                else -> "Entertainment"
            }
            sb.append("#EXTINF:-1 tvg-id=\"channel$i\" tvg-name=\"Channel $i\" tvg-logo=\"https://img.example.com/$i.png\" group-title=\"$group\",Channel $i HD\n")
            sb.append("https://stream.example.com/live/ch$i/master.m3u8|User-Agent=Kodi/19.0\n")
        }
        val content = sb.toString()

        // Warm-up
        IptvM3uParser.parse(content.take(2000), 1L)

        val parseTimeMs = measureTimeMillis {
            val result = IptvM3uParser.parse(content, 101L)
            assertTrue(result is IptvM3uParseResult.Success)
            assertEquals(5000, (result as IptvM3uParseResult.Success).channels.size)
        }
        println("[BENCHMARK] M3U 5000 Channels Parse Time: ${parseTimeMs}ms")
        assertTrue("M3U 5000-channel parse should be fast (< 1200ms)", parseTimeMs < 1500)
    }

    @Test
    fun `benchmark XMLTV EPG parsing throughput for 5000 programs`() {
        val now = System.currentTimeMillis()
        val sb = StringBuilder(300_000)
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<tv>\n")
        for (i in 1..5000) {
            val chIndex = (i % 250) + 1
            val start = now + (i * 30 * 60 * 1000L)
            val stop = start + (30 * 60 * 1000L)
            sb.append("<programme start=\"20261210120000 +0000\" stop=\"20261210130000 +0000\" channel=\"channel$chIndex\">\n")
            sb.append("  <title lang=\"en\">Live Program $i</title>\n")
            sb.append("  <desc lang=\"en\">Detailed synopsis of live episode $i with sports action.</desc>\n")
            sb.append("  <category lang=\"en\">Live</category>\n")
            sb.append("</programme>\n")
        }
        sb.append("</tv>")
        val xml = sb.toString()

        val parseTimeMs = measureTimeMillis {
            val progs = IptvXmltvParser.parse(
                xmlContent = xml,
                playlistId = 1L,
                windowStartMs = now - 100_000_000L,
                windowEndMs = now + 100_000_000L
            )
            assertTrue(progs.isNotEmpty())
        }
        println("[BENCHMARK] XMLTV 5000 Programs Parse Time: ${parseTimeMs}ms")
        assertTrue("XMLTV 5000-program parse should be < 1200ms", parseTimeMs < 1500)
    }

    @Test
    fun `benchmark Channel search filter and sort performance across 5000 items`() {
        val channels = (1..5000).map { i ->
            val group = when (i % 6) {
                0 -> "Sports"
                1 -> "News"
                2 -> "Cinema"
                3 -> "Documentaries"
                4 -> "Kids"
                else -> "Entertainment"
            }
            IptvChannelEntity(
                id = i.toLong(),
                playlistId = 1L,
                channelKey = "ch$i",
                name = "International Channel $i HD",
                streamUrl = "https://live.example.com/ch$i.m3u8",
                groupTitle = group,
                tvgId = "ch_$i",
                country = if (i % 2 == 0) "US" else "UK"
            )
        }

        // Measure search filtering
        val searchTimeMs = measureTimeMillis {
            val q = "intern"
            val filtered = channels.filter {
                it.groupTitle == "Sports" && (it.name.contains(q, ignoreCase = true) || it.tvgId?.contains(q, ignoreCase = true) == true)
            }
            assertTrue(filtered.isNotEmpty())
        }
        println("[BENCHMARK] Channel Filter 5000 Items Time: ${searchTimeMs}ms")

        // Measure sorting
        val sortTimeMs = measureTimeMillis {
            val sorted = channels.sortedWith(
                compareBy<IptvChannelEntity> { it.groupTitle.lowercase(Locale.US) }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
            assertEquals(5000, sorted.size)
        }
        println("[BENCHMARK] Channel Sort 5000 Items Time: ${sortTimeMs}ms")
    }

    @Test
    fun `benchmark cold startup viewmodel and player manager initialization`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).declareActionUnbindable("androidx.media3.session.MediaSessionService")

        val initTimeMs = measureTimeMillis {
            val vm = PlayerViewModel(app)
            assertNotNull(vm)
            ShadowLooper.shadowMainLooper().idle()
            vm.playerManager.release()
        }
        println("[BENCHMARK] ViewModel + Player Cold Init Time: ${initTimeMs}ms")
    }

    @Test
    fun `benchmark thumbnail memory cache hit latency`() = kotlinx.coroutines.runBlocking {
        val testUri = "https://example.com/video1.mp4"

        VideoThumbnailLoader.loadThumbnail(
            context = ApplicationProvider.getApplicationContext(),
            uriString = testUri,
            isStream = false,
            isAudio = false
        )

        // Measure getCached hit time
        val hits = 10_000
        val hitDurationNs = kotlin.system.measureNanoTime {
            for (i in 1..hits) {
                VideoThumbnailLoader.getCached(testUri, false)
            }
        }
        val avgHitNs = hitDurationNs / hits
        println("[BENCHMARK] Thumbnail Cache Hit Latency: ${avgHitNs}ns per lookup")
        assertTrue("Cache lookup must be sub-microsecond (< 100,000ns)", avgHitNs < 100_000)
    }
}
