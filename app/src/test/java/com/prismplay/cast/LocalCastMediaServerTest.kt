package com.prismplay.cast

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalCastMediaServerTest {

    private var server: LocalCastMediaServer? = null

    @After
    fun tearDown() {
        server?.stop()
        server = null
    }

    @Test
    fun `start binds strictly to loopback host and rejects wildcard`() {
        val srv = LocalCastMediaServer(fakeOpener("content://media/1" to ByteArray(64)))
        server = srv

        try {
            srv.start(InetAddress.getByName("0.0.0.0"))
            fail("Expected wildcard 0.0.0.0 bind to be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected
        }

        val status = srv.start(InetAddress.getByName("127.0.0.1"))
        assertTrue(status.isRunning)
        assertEquals("127.0.0.1", status.bindHost)
        assertTrue(status.port > 0)

        srv.stop()
        assertFalse(srv.currentStatus().isRunning)
        assertNull(srv.currentStatus().bindHost)
        assertEquals(0, srv.currentStatus().port)
    }

    @Test
    fun `get head range and security token checks work end to end`() {
        val payload = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ".toByteArray(StandardCharsets.US_ASCII)
        val lastRequestedOffset = AtomicLong(-1L)
        val opener = object : CastMediaDataOpener {
            override fun openSource(uriString: String): ResolvedByteSource? {
                if (uriString != "content://local/sample.mp4") return null
                return ResolvedByteSource(
                    totalBytes = payload.size.toLong(),
                    openStreamAtOffset = { offset ->
                        lastRequestedOffset.set(offset)
                        val start = offset.toInt().coerceIn(0, payload.size)
                        ByteArrayInputStream(payload, start, payload.size - start)
                    }
                )
            }

            override fun readSmallTextUtf8(uriString: String, maxBytes: Int): String? = null
        }

        val srv = LocalCastMediaServer(opener)
        server = srv
        val status = srv.start(InetAddress.getByName("127.0.0.1"))
        val servedUrl = srv.registerMedia("content://local/sample.mp4", "video/mp4")
        assertNotNull(servedUrl)
        val baseUrl = servedUrl!!

        // 1. Valid GET returns 200 OK with CORS headers and exact payload
        val getConn = (URL(baseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 2_000
            readTimeout = 2_000
        }
        assertEquals(200, getConn.responseCode)
        assertEquals("*", getConn.getHeaderField("Access-Control-Allow-Origin"))
        assertEquals("bytes", getConn.getHeaderField("Accept-Ranges"))
        assertEquals(payload.size.toString(), getConn.getHeaderField("Content-Length"))
        assertEquals("Streaming", getConn.getHeaderField("transferMode.dlna.org"))
        assertTrue(getConn.getHeaderField("contentFeatures.dlna.org").orEmpty().contains("DLNA.ORG_OP=01"))
        assertEquals("DLNA.ORG_TLAG=*", getConn.getHeaderField("realTimeInfo.dlna.org"))
        assertArrayEquals(payload, getConn.inputStream.readBytes())
        getConn.disconnect()

        // 2. Valid HEAD returns 200 OK with Content-Length, DLNA headers, and empty body
        val headConn = (URL(baseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"
        }
        assertEquals(200, headConn.responseCode)
        assertEquals(payload.size.toString(), headConn.getHeaderField("Content-Length"))
        assertEquals("Streaming", headConn.getHeaderField("transferMode.dlna.org"))
        assertTrue(headConn.getHeaderField("contentFeatures.dlna.org").orEmpty().contains("DLNA.ORG_OP=01"))
        assertEquals(0, headConn.inputStream.readBytes().size)
        headConn.disconnect()

        // 3. Valid Range bytes=2-5 returns 206 Partial Content
        val rangeConn = (URL(baseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Range", "bytes=2-5")
        }
        assertEquals(206, rangeConn.responseCode)
        assertEquals("bytes 2-5/${payload.size}", rangeConn.getHeaderField("Content-Range"))
        assertEquals("4", rangeConn.getHeaderField("Content-Length"))
        assertEquals("2345", String(rangeConn.inputStream.readBytes(), StandardCharsets.US_ASCII))
        assertEquals(2L, lastRequestedOffset.get())
        rangeConn.disconnect()

        // 4. Open-ended Range bytes=30- returns 206 Partial Content
        val tailConn = (URL(baseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Range", "bytes=30-")
        }
        assertEquals(206, tailConn.responseCode)
        assertEquals("bytes 30-35/36", tailConn.getHeaderField("Content-Range"))
        assertEquals("UVWXYZ", String(tailConn.inputStream.readBytes(), StandardCharsets.US_ASCII))
        assertEquals(30L, lastRequestedOffset.get())
        tailConn.disconnect()

        // 5. Suffix Range bytes=-4 returns last 4 bytes
        val suffixConn = (URL(baseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Range", "bytes=-4")
        }
        assertEquals(206, suffixConn.responseCode)
        assertEquals("bytes 32-35/36", suffixConn.getHeaderField("Content-Range"))
        assertEquals("WXYZ", String(suffixConn.inputStream.readBytes(), StandardCharsets.US_ASCII))
        suffixConn.disconnect()

        // 6. Unsatisfiable Range returns 416
        val badRangeConn = (URL(baseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Range", "bytes=999-1200")
        }
        assertEquals(416, badRangeConn.responseCode)
        assertEquals("bytes */36", badRangeConn.getHeaderField("Content-Range"))
        badRangeConn.disconnect()

        // 7. Wrong session token returns 403
        val mediaId = baseUrl.substringAfterLast('/')
        val wrongTokenUrl = "http://127.0.0.1:${status.port}/cast/wrong_token_1234/$mediaId"
        val badTokenConn = (URL(wrongTokenUrl).openConnection() as HttpURLConnection)
        assertEquals(403, badTokenConn.responseCode)
        badTokenConn.disconnect()

        // 8. Missing token / path traversal returns 403
        val noTokenUrl = "http://127.0.0.1:${status.port}/$mediaId"
        assertEquals(403, (URL(noTokenUrl).openConnection() as HttpURLConnection).responseCode)

        val traversalUrl = baseUrl.replace(mediaId, "../secret")
        assertEquals(403, (URL(traversalUrl).openConnection() as HttpURLConnection).responseCode)

        // 9. Unknown entry ID with valid token returns 404
        val unknownEntryUrl = baseUrl.replace(mediaId, "nonexistent.mp4")
        assertEquals(404, (URL(unknownEntryUrl).openConnection() as HttpURLConnection).responseCode)

        // 10. Disallowed HTTP method returns 405
        val postConn = (URL(baseUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
        }
        assertEquals(405, postConn.responseCode)
        postConn.disconnect()

        // 11. Stop shuts down server socket immediately and refuses new connections
        val port = status.port
        srv.stop()
        assertFalse(srv.currentStatus().isRunning)
        try {
            Socket("127.0.0.1", port).use {
                fail("Expected stopped server socket to refuse new connections")
            }
        } catch (_: Throwable) {
            // Expected ConnectionException
        }
    }

    @Test
    fun `subtitle registration converts srt to webvtt and serves utf8`() {
        val sampleSrt = "\uFEFF1\r\n00:00:01,250 --> 00:00:03,500\r\nHello TV!\r\n"
        val opener = object : CastMediaDataOpener {
            override fun openSource(uriString: String): ResolvedByteSource? = null
            override fun readSmallTextUtf8(uriString: String, maxBytes: Int): String? =
                if (uriString == "file:///subs/movie.srt") sampleSrt else null
        }
        val srv = LocalCastMediaServer(opener)
        server = srv
        srv.start(InetAddress.getByName("127.0.0.1"))

        val subUrl = srv.registerSubtitle("file:///subs/movie.srt", "application/x-subrip")
        assertNotNull(subUrl)
        assertTrue(subUrl!!.endsWith(".vtt"))

        val conn = (URL(subUrl).openConnection() as HttpURLConnection)
        assertEquals(200, conn.responseCode)
        assertTrue(conn.getHeaderField("Content-Type").orEmpty().contains("text/vtt"))
        assertNull(conn.getHeaderField("transferMode.dlna.org"))
        assertNull(conn.getHeaderField("contentFeatures.dlna.org"))
        val servedText = String(conn.inputStream.readBytes(), StandardCharsets.UTF_8)
        conn.disconnect()

        assertTrue(servedText.startsWith("WEBVTT"))
        assertTrue(servedText.contains("00:00:01.250 --> 00:00:03.500"))
        assertTrue(servedText.contains("Hello TV!"))
        assertFalse(servedText.contains("00:00:01,250"))
    }

    @Test
    fun `short one-character header line does not truncate subsequent Range header`() {
        val payload = "0123456789".toByteArray(StandardCharsets.US_ASCII)
        val srv = LocalCastMediaServer(fakeOpener("content://local/clip.mp4" to payload))
        server = srv
        val status = srv.start(InetAddress.getByName("127.0.0.1"))
        val url = URL(srv.registerMedia("content://local/clip.mp4", "video/mp4")!!)

        Socket("127.0.0.1", status.port).use { socket ->
            val rawReq = "GET ${url.path} HTTP/1.1\r\n" +
                "X: a\r\n" +
                "Range: bytes=2-5\r\n" +
                "Connection: close\r\n\r\n"
            socket.getOutputStream().write(rawReq.toByteArray(StandardCharsets.US_ASCII))
            socket.getOutputStream().flush()
            val responseText = String(socket.getInputStream().readBytes(), StandardCharsets.US_ASCII)
            assertTrue(responseText.startsWith("HTTP/1.1 206 Partial Content"))
            assertTrue(responseText.endsWith("2345"))
        }
    }

    @Test
    fun `parseHttpRangeHeader handles edge cases accurately`() {
        assertEquals(
            ParsedHttpRange.ValidRange(0L, 999L, isPartial = false),
            LocalCastMediaServer.parseHttpRangeHeader(null, 1000L)
        )
        assertEquals(
            ParsedHttpRange.ValidRange(500L, 999L, isPartial = true),
            LocalCastMediaServer.parseHttpRangeHeader("bytes=500-", 1000L)
        )
        assertEquals(
            ParsedHttpRange.ValidRange(900L, 999L, isPartial = true),
            LocalCastMediaServer.parseHttpRangeHeader("bytes=-100", 1000L)
        )
        assertEquals(
            ParsedHttpRange.ValidRange(0L, 999L, isPartial = true),
            LocalCastMediaServer.parseHttpRangeHeader("bytes=0-5000", 1000L)
        )
        assertTrue(
            LocalCastMediaServer.parseHttpRangeHeader("bytes=1000-1200", 1000L) is ParsedHttpRange.Unsatisfiable
        )
        assertTrue(
            LocalCastMediaServer.parseHttpRangeHeader("bytes=500-100", 1000L) is ParsedHttpRange.Unsatisfiable
        )
    }

    @Test
    fun `openStreamRange receives exact range bounds and open failures return 502`() {
        val payload = "ABCDEFGHIJKLMNOPQRSTUVWXYZ012345".toByteArray(StandardCharsets.US_ASCII)
        var capturedRange: Pair<Long, Long>? = null
        var shouldFailOpen = false

        val opener = object : CastMediaDataOpener {
            override fun openSource(uriString: String): ResolvedByteSource? {
                return ResolvedByteSource(
                    totalBytes = payload.size.toLong(),
                    openStreamAtOffset = { off ->
                        if (shouldFailOpen) throw java.io.IOException("Simulated upstream failure")
                        ByteArrayInputStream(payload, off.toInt(), payload.size - off.toInt())
                    },
                    openStreamRange = { start, end ->
                        if (shouldFailOpen) throw java.io.IOException("Simulated upstream failure")
                        capturedRange = start to end
                        val len = (end - start + 1L).toInt()
                        ByteArrayInputStream(payload, start.toInt(), len)
                    }
                )
            }

            override fun readSmallTextUtf8(uriString: String, maxBytes: Int): String? = null
        }

        val srv = LocalCastMediaServer(opener)
        server = srv
        srv.start(InetAddress.getByName("127.0.0.1"))
        val mediaUrl = srv.registerMedia("https://cdn.example.com/movie.mp4", "video/mp4")!!
        assertEquals(payload.size.toLong(), srv.resolveEntryTotalBytes(mediaUrl))

        val conn = (URL(mediaUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Range", "bytes=3-7")
        }
        assertEquals(206, conn.responseCode)
        assertEquals("DEFGH", String(conn.inputStream.readBytes(), StandardCharsets.US_ASCII))
        assertEquals(3L to 7L, capturedRange)
        conn.disconnect()

        shouldFailOpen = true
        val failConn = (URL(mediaUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
        }
        assertEquals(502, failConn.responseCode)
        failConn.disconnect()
    }

    @Test
    fun `androidCastMediaDataOpener relays upstream http byte ranges through proxy server`() {
        val upstreamPayload = "PrismPlay-HTTP-Relay-Stream-Payload-9876543210".toByteArray(StandardCharsets.US_ASCII)
        val upstreamServer = LocalCastMediaServer(fakeOpener("content://origin/video.mp4" to upstreamPayload))
        try {
            upstreamServer.start(InetAddress.getByName("127.0.0.1"))
            val originUrl = upstreamServer.registerMedia("content://origin/video.mp4", "video/mp4")!!

            val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            val proxyOpener = AndroidCastMediaDataOpener(context)
            val proxyServer = LocalCastMediaServer(proxyOpener)
            server = proxyServer
            proxyServer.start(InetAddress.getByName("127.0.0.1"))

            val relayedUrl = proxyServer.registerMedia(
                sourceUri = originUrl,
                mimeType = "video/mp4",
                headers = mapOf("User-Agent" to "CustomAgent/1.0")
            )
            assertNotNull(relayedUrl)
            assertEquals(upstreamPayload.size.toLong(), proxyServer.resolveEntryTotalBytes(relayedUrl!!))

            val fullConn = (URL(relayedUrl).openConnection() as HttpURLConnection)
            assertEquals(200, fullConn.responseCode)
            assertEquals("Streaming", fullConn.getHeaderField("transferMode.dlna.org"))
            assertArrayEquals(upstreamPayload, fullConn.inputStream.readBytes())
            fullConn.disconnect()

            val rangeConn = (URL(relayedUrl).openConnection() as HttpURLConnection).apply {
                setRequestProperty("Range", "bytes=10-19")
            }
            assertEquals(206, rangeConn.responseCode)
            assertEquals("HTTP-Relay", String(rangeConn.inputStream.readBytes(), StandardCharsets.US_ASCII))
            rangeConn.disconnect()
        } finally {
            upstreamServer.stop()
        }
    }

    @Test
    fun `server supports absolute URI request targets OPTIONS and tracks connection count`() {
        val payload = "AbsoluteUriDlnaPayload".toByteArray(StandardCharsets.US_ASCII)
        val srv = LocalCastMediaServer(fakeOpener("content://local/win.mp4" to payload))
        server = srv
        val status = srv.start(InetAddress.getByName("127.0.0.1"))
        val fullUrl = srv.registerMedia("content://local/win.mp4", "video/mp4")!!
        assertEquals(0, srv.acceptedConnectionCount())

        // Absolute-URI form sent by some DLNA / Windows DMR HTTP stacks
        Socket("127.0.0.1", status.port).use { socket ->
            val rawReq = "GET $fullUrl HTTP/1.1\r\nHost: 127.0.0.1:${status.port}\r\nConnection: close\r\n\r\n"
            socket.getOutputStream().write(rawReq.toByteArray(StandardCharsets.US_ASCII))
            socket.getOutputStream().flush()
            val responseText = String(socket.getInputStream().readBytes(), StandardCharsets.US_ASCII)
            assertTrue(responseText.startsWith("HTTP/1.1 200 OK"))
            assertTrue(responseText.contains("Server: Android/15 UPnP/1.1 DLNADOC/1.50 PrismPlay/1.0"))
            assertTrue(responseText.contains("Date: "))
            assertTrue(responseText.endsWith("AbsoluteUriDlnaPayload"))
        }

        // OPTIONS probe
        Socket("127.0.0.1", status.port).use { socket ->
            val rawReq = "OPTIONS $fullUrl HTTP/1.1\r\nHost: 127.0.0.1:${status.port}\r\nConnection: close\r\n\r\n"
            socket.getOutputStream().write(rawReq.toByteArray(StandardCharsets.US_ASCII))
            socket.getOutputStream().flush()
            val responseText = String(socket.getInputStream().readBytes(), StandardCharsets.US_ASCII)
            assertTrue(responseText.startsWith("HTTP/1.1 200 OK"))
            assertTrue(responseText.contains("Allow: GET, HEAD, OPTIONS"))
        }

        assertTrue(srv.acceptedConnectionCount() >= 2)
    }

    private fun fakeOpener(vararg entries: Pair<String, ByteArray>): CastMediaDataOpener {
        val map = entries.toMap()
        return object : CastMediaDataOpener {
            override fun openSource(uriString: String): ResolvedByteSource? {
                val data = map[uriString] ?: return null
                return ResolvedByteSource(
                    totalBytes = data.size.toLong(),
                    openStreamAtOffset = { offset ->
                        val start = offset.toInt().coerceIn(0, data.size)
                        ByteArrayInputStream(data, start, data.size - start)
                    }
                )
            }

            override fun readSmallTextUtf8(uriString: String, maxBytes: Int): String? = null
        }
    }
}
