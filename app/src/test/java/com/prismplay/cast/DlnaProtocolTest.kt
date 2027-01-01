package com.prismplay.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DlnaProtocolTest {

    @Test
    fun `buildMSearchRequest includes standard UPnP discovery headers`() {
        val req = DlnaSsdpAndAvTransportClient.buildMSearchRequest(
            DlnaSsdpAndAvTransportClient.TARGET_MEDIA_RENDERER
        )
        assertTrue(req.startsWith("M-SEARCH * HTTP/1.1\r\n"))
        assertTrue(req.contains("HOST: 239.255.255.250:1900\r\n"))
        assertTrue(req.contains("MAN: \"ssdp:discover\"\r\n"))
        assertTrue(req.contains("ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n"))
    }

    @Test
    fun `parseSsdpMessage handles M-SEARCH response and ssdp byebye`() {
        val responseRaw = """
            HTTP/1.1 200 OK
            CACHE-CONTROL: max-age=1800
            LOCATION: http://192.168.1.45:7676/smp_2_
            SERVER: Linux/4.14 UPnP/1.0 Samsung/1.0
            ST: urn:schemas-upnp-org:device:MediaRenderer:1
            USN: uuid:1234-5678::urn:schemas-upnp-org:device:MediaRenderer:1
        """.trimIndent()

        val parsed = DlnaSsdpAndAvTransportClient.parseSsdpMessage(responseRaw)
        assertTrue(parsed.isResponse)
        assertFalse(parsed.isNotify)
        assertEquals("http://192.168.1.45:7676/smp_2_", parsed.location)
        assertEquals("urn:schemas-upnp-org:device:MediaRenderer:1", parsed.stOrNt)
        assertEquals(
            "uuid:1234-5678",
            DlnaSsdpAndAvTransportClient.extractUdnFromUsn(parsed.usn)
        )

        val byeRaw = """
            NOTIFY * HTTP/1.1
            NT: urn:schemas-upnp-org:device:MediaRenderer:1
            NTS: ssdp:byebye
            USN: uuid:1234-5678::urn:schemas-upnp-org:device:MediaRenderer:1
        """.trimIndent()
        val parsedBye = DlnaSsdpAndAvTransportClient.parseSsdpMessage(byeRaw)
        assertTrue(parsedBye.isNotify)
        assertEquals("ssdp:byebye", parsedBye.nts)
        assertEquals("uuid:1234-5678", DlnaSsdpAndAvTransportClient.extractUdnFromUsn(parsedBye.usn))
    }

    @Test
    fun `parseUpnpDeviceDescriptionXml extracts friendlyName and resolves relative service URLs`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <deviceType>urn:schemas-upnp-org:device:MediaRenderer:1</deviceType>
                <friendlyName>Living Room OLED TV</friendlyName>
                <manufacturer>LG Electronics</manufacturer>
                <modelName>OLED55C3</modelName>
                <UDN>uuid:9999-aaaa-bbbb</UDN>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:RenderingControl:1</serviceType>
                    <controlURL>/upnp/control/RenderingControl1</controlURL>
                  </service>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <controlURL>/upnp/control/AVTransport1</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()

        val endpoints = DlnaSsdpAndAvTransportClient.parseUpnpDeviceDescriptionXml(
            locationUrl = "http://192.168.1.50:1900/desc.xml",
            xml = xml
        )
        assertNotNull(endpoints)
        assertEquals("Living Room OLED TV", endpoints!!.friendlyName)
        assertEquals("LG Electronics", endpoints.manufacturer)
        assertEquals("OLED55C3", endpoints.modelName)
        assertEquals("uuid:9999-aaaa-bbbb", endpoints.udn)
        assertEquals("http://192.168.1.50:1900/upnp/control/AVTransport1", endpoints.avTransportControlUrl)
        assertEquals("http://192.168.1.50:1900/upnp/control/RenderingControl1", endpoints.renderingControlUrl)
    }

    @Test
    fun `parseUpnpDeviceDescriptionXml returns null when AVTransport is missing`() {
        val mediaServerOnlyXml = """
            <root><device>
              <friendlyName>NAS Server</friendlyName>
              <serviceList>
                <service>
                  <serviceType>urn:schemas-upnp-org:service:ContentDirectory:1</serviceType>
                  <controlURL>/ctl/ContentDir</controlURL>
                </service>
              </serviceList>
            </device></root>
        """.trimIndent()

        assertNull(
            DlnaSsdpAndAvTransportClient.parseUpnpDeviceDescriptionXml(
                locationUrl = "http://192.168.1.10:8200/rootDesc.xml",
                xml = mediaServerOnlyXml
            )
        )
    }

    @Test
    fun `didl metadata escaping and soap response parsing work accurately`() {
        val didl = DlnaSsdpAndAvTransportClient.buildDidlLiteMetadata(
            title = "Tom & Jerry <HD> \"Episode 1\"",
            mediaUrl = "http://192.168.1.20:8080/cast/tok/v.mp4?a=1&b=2",
            protocolInfo = "http-get:*:video/mp4:*"
        )
        assertTrue(didl.contains("Tom &amp; Jerry &lt;HD&gt; &quot;Episode 1&quot;"))
        assertTrue(didl.contains("a=1&amp;b=2"))
        assertTrue(didl.contains("object.item.videoItem.movie"))

        val didlWithMeta = DlnaSsdpAndAvTransportClient.buildDidlLiteMetadata(
            title = "Episode 31",
            mediaUrl = "http://192.168.29.102:9090/cast/tok/v.mp4",
            protocolInfo = "http-get:*:video/mp4:*",
            contentLengthBytes = 104_857_600L,
            durationMs = 1_294_000L
        )
        assertTrue(didlWithMeta.contains("size=\"104857600\""))
        assertTrue(didlWithMeta.contains("duration=\"00:21:34\""))

        val soap = DlnaSsdpAndAvTransportClient.buildSoapBody(
            serviceType = DlnaSsdpAndAvTransportClient.TARGET_AV_TRANSPORT,
            action = "Play",
            innerXml = "<InstanceID>0</InstanceID><Speed>1</Speed>"
        )
        assertTrue(soap.contains("<u:Play xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">"))

        val posXml = """
            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
              <s:Body><u:GetPositionInfoResponse xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">
                <TrackDuration>01:30:15</TrackDuration>
                <RelTime>00:12:34.500</RelTime>
              </u:GetPositionInfoResponse></s:Body>
            </s:Envelope>
        """.trimIndent()
        val snap = DlnaSsdpAndAvTransportClient.parsePositionInfoResponseXml(posXml)
        assertNotNull(snap)
        assertEquals((12 * 60 + 34) * 1000L + 500L, snap!!.positionMs)
        assertEquals((3600 + 30 * 60 + 15) * 1000L, snap.durationMs)
        assertEquals("01:30:15", DlnaSsdpAndAvTransportClient.formatUpnpDuration(snap.durationMs))

        val stateXml = "<u:GetTransportInfoResponse><CurrentTransportState>PLAYING</CurrentTransportState></u:GetTransportInfoResponse>"
        assertEquals("PLAYING", DlnaSsdpAndAvTransportClient.parseTransportStateResponseXml(stateXml))

        val faultXml = "<UPnPError><errorCode>714</errorCode><errorDescription>Illegal MIME-type</errorDescription></UPnPError>"
        assertEquals("TV Error 714: Illegal MIME-type", DlnaSsdpAndAvTransportClient.parseUpnpSoapFaultXml(faultXml))
        assertEquals(714, DlnaSsdpAndAvTransportClient.extractUpnpErrorCode(faultXml))
        assertEquals(
            705,
            DlnaSsdpAndAvTransportClient.extractUpnpErrorCode(
                "<UPnPError><errorCode>705</errorCode><errorDescription>Transport locked</errorDescription></UPnPError>"
            )
        )
    }

    @Test
    fun `parseUpnpDeviceDescriptionXml extracts connectionManagerControlUrl and Sink MIME types`() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <root xmlns="urn:schemas-upnp-org:device-1-0">
              <device>
                <friendlyName>BRAVIA KDL-32W6100</friendlyName>
                <manufacturer>Sony</manufacturer>
                <modelName>KDL-32W6100</modelName>
                <UDN>uuid:sony-bravia-1</UDN>
                <serviceList>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>
                    <controlURL>/upnp/control/AVTransport</controlURL>
                  </service>
                  <service>
                    <serviceType>urn:schemas-upnp-org:service:ConnectionManager:1</serviceType>
                    <controlURL>/upnp/control/ConnectionManager</controlURL>
                  </service>
                </serviceList>
              </device>
            </root>
        """.trimIndent()

        val endpoints = DlnaSsdpAndAvTransportClient.parseUpnpDeviceDescriptionXml(
            locationUrl = "http://192.168.1.99:52323/dmr.xml",
            xml = xml
        )
        assertNotNull(endpoints)
        assertEquals(
            "http://192.168.1.99:52323/upnp/control/ConnectionManager",
            endpoints!!.connectionManagerControlUrl
        )

        val sinkXml = """
            <u:GetProtocolInfoResponse xmlns:u="urn:schemas-upnp-org:service:ConnectionManager:1">
              <Source></Source>
              <Sink>http-get:*:video/mp4:*,http-get:*:video/vnd.dlna.mpeg-tts:DLNA.ORG_PN=MPEG_TS_SD_EU,http-get:*:video/mkv:*</Sink>
            </u:GetProtocolInfoResponse>
        """.trimIndent()
        val parsedMimes = DlnaSsdpAndAvTransportClient.parseProtocolInfoSinkMimeTypes(sinkXml)
        assertTrue("video/mp4" in parsedMimes)
        assertTrue("video/vnd.dlna.mpeg-tts" in parsedMimes)
        assertTrue("video/mkv" in parsedMimes)
    }

    @Test
    fun `buildProtocolInfoCandidates handles live streams aliases sink priority and empty metadata fallback`() {
        val liveDashCandidates = DlnaSsdpAndAvTransportClient.buildProtocolInfoCandidates(
            mimeType = "application/dash+xml",
            primaryProtocolInfo = "http-get:*:application/dash+xml:DLNA.ORG_OP=01;DLNA.ORG_CI=0",
            isLiveStream = true,
            supportedSinkMimeTypes = setOf("video/vnd.dlna.mpeg-tts")
        )
        assertTrue(liveDashCandidates.none { it?.contains("DLNA.ORG_OP=01") == true })
        assertEquals("http-get:*:application/dash+xml:*", liveDashCandidates.first())
        assertTrue("http-get:*:video/vnd.dlna.mpeg-tts:*" in liveDashCandidates)
        assertTrue("http-get:*:*:*" in liveDashCandidates)
        assertNull(liveDashCandidates.last())

        val mkvCandidates = DlnaSsdpAndAvTransportClient.buildProtocolInfoCandidates(
            mimeType = "video/x-matroska",
            primaryProtocolInfo = "http-get:*:video/x-matroska:DLNA.ORG_OP=01;DLNA.ORG_CI=0",
            isLiveStream = false,
            supportedSinkMimeTypes = setOf("video/mkv")
        )
        val mkvAliasIdx = mkvCandidates.indexOf("http-get:*:video/mkv:*")
        val mp4AliasIdx = mkvCandidates.indexOf("http-get:*:video/mp4:*")
        assertTrue(mkvAliasIdx in 0 until mp4AliasIdx)

        val dashMsg = DlnaSsdpAndAvTransportClient.formatIllegalMimeUserMessage("BRAVIA", "application/dash+xml")
        assertTrue(dashMsg.contains("DASH") && dashMsg.contains("Chromecast"))
        val hlsMsg = DlnaSsdpAndAvTransportClient.formatIllegalMimeUserMessage("BRAVIA", "application/x-mpegurl")
        assertTrue(hlsMsg.contains("HLS") && hlsMsg.contains("Chromecast"))
        val genericMsg = DlnaSsdpAndAvTransportClient.formatIllegalMimeUserMessage("BRAVIA", "video/webm")
        assertTrue(genericMsg.contains("video/webm") && genericMsg.contains("714"))

        val hls716 = DlnaSsdpAndAvTransportClient.formatResourceNotFoundUserMessage(
            deviceName = "Sibu",
            mimeType = "application/x-mpegURL",
            isLocalProxyUrl = false
        )
        assertTrue(hls716.contains("HLS/DASH") && hls716.contains("716"))

        val proxy716 = DlnaSsdpAndAvTransportClient.formatResourceNotFoundUserMessage(
            deviceName = "Sibu",
            mimeType = "video/mp4",
            isLocalProxyUrl = true
        )
        assertTrue(proxy716.contains("Wi-Fi") && proxy716.contains("716"))

        val minimalDidl = DlnaSsdpAndAvTransportClient.buildDidlLiteMetadata(
            title = "Clip",
            mediaUrl = "http://192.168.1.15:8080/v.mp4",
            protocolInfo = "http-get:*:video/mp4:*",
            contentLengthBytes = 1024L,
            durationMs = 60_000L,
            minimal = true
        )
        assertTrue(minimalDidl.contains("xmlns:dlna=\"urn:schemas-dlna-org:metadata-1-0/\""))
        assertTrue(minimalDidl.contains("<upnp:class>object.item.videoItem</upnp:class>"))
        assertFalse(minimalDidl.contains("size=\"1024\""))
        assertFalse(minimalDidl.contains("duration=\"00:01:00\""))
    }

    @Test
    fun `setAvTransportUriAndPlay falls back to relaxed metadata when renderer returns 716 on strict DLNA flags`() {
        val serverSocket = java.net.ServerSocket(0, 10, java.net.InetAddress.getByName("127.0.0.1"))
        val setAttempts = java.util.concurrent.atomic.AtomicInteger(0)
        val sawPlay = java.util.concurrent.atomic.AtomicBoolean(false)
        val serverThread = Thread {
            while (!serverSocket.isClosed) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Throwable) {
                    break
                }
                client.use { sock ->
                    val input = sock.getInputStream()
                    val reqBytes = java.io.ByteArrayOutputStream()
                    val headerBuf = ByteArray(4096)
                    var headerEnd = -1
                    var totalRead = 0
                    while (headerEnd < 0) {
                        val n = input.read(headerBuf)
                        if (n <= 0) break
                        reqBytes.write(headerBuf, 0, n)
                        totalRead += n
                        val str = reqBytes.toString("UTF-8")
                        val idx = str.indexOf("\r\n\r\n")
                        if (idx >= 0) headerEnd = idx + 4
                    }
                    val fullHeader = reqBytes.toString("UTF-8")
                    val contentLength = Regex("Content-Length:\\s*(\\d+)", RegexOption.IGNORE_CASE)
                        .find(fullHeader)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    while (headerEnd >= 0 && reqBytes.size() - headerEnd < contentLength) {
                        val n = input.read(headerBuf)
                        if (n <= 0) break
                        reqBytes.write(headerBuf, 0, n)
                    }
                    val fullReq = reqBytes.toString("UTF-8")
                    val body = if (headerEnd >= 0 && fullReq.length >= headerEnd) fullReq.substring(headerEnd) else ""

                    val (statusLine, respXml) = when {
                        fullReq.contains("AVTransport:1#Stop") -> {
                            "HTTP/1.1 200 OK" to "<s:Envelope><s:Body><u:StopResponse/></s:Body></s:Envelope>"
                        }
                        fullReq.contains("AVTransport:1#SetAVTransportURI") -> {
                            setAttempts.incrementAndGet()
                            if (body.contains("DLNA.ORG_OP=01")) {
                                "HTTP/1.1 500 Internal Server Error" to
                                    "<s:Envelope><s:Body><s:Fault><detail><UPnPError><errorCode>716</errorCode><errorDescription>Resource not found</errorDescription></UPnPError></detail></s:Fault></s:Body></s:Envelope>"
                            } else {
                                "HTTP/1.1 200 OK" to "<s:Envelope><s:Body><u:SetAVTransportURIResponse/></s:Body></s:Envelope>"
                            }
                        }
                        fullReq.contains("AVTransport:1#Play") -> {
                            sawPlay.set(true)
                            "HTTP/1.1 200 OK" to "<s:Envelope><s:Body><u:PlayResponse/></s:Body></s:Envelope>"
                        }
                        else -> "HTTP/1.1 200 OK" to "<ok/>"
                    }
                    val respBytes = respXml.toByteArray(Charsets.UTF_8)
                    val httpResp = "$statusLine\r\nContent-Type: text/xml; charset=\"utf-8\"\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
                    sock.getOutputStream().write(httpResp.toByteArray(Charsets.US_ASCII))
                    sock.getOutputStream().write(respBytes)
                    sock.getOutputStream().flush()
                }
            }
        }.apply {
            isDaemon = true
            start()
        }

        try {
            val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
            val client = DlnaSsdpAndAvTransportClient(ctx, scope)
            val endpoints = DlnaDeviceEndpoints(
                udn = "uuid:mock-win-dmr",
                locationUrl = "http://127.0.0.1:${serverSocket.localPort}/desc.xml",
                avTransportControlUrl = "http://127.0.0.1:${serverSocket.localPort}/upnp/control/AVTransport",
                friendlyName = "Sibu"
            )
            val result = kotlinx.coroutines.runBlocking {
                client.setAvTransportUriAndPlay(
                    endpoints = endpoints,
                    mediaUrl = "http://127.0.0.1:8080/cast/tok/media.mp4",
                    title = "Test Video",
                    protocolInfo = "http-get:*:video/mp4:DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000",
                    mimeType = "video/mp4",
                    isLiveStream = false,
                    contentLengthBytes = 123456L,
                    durationMs = 60_000L,
                    isLocalProxyUrl = true
                )
            }
            assertTrue("Expected 716 fallback to succeed, got: ${result.errorMessage}", result.success)
            assertEquals(2, setAttempts.get())
            assertTrue(sawPlay.get())
        } finally {
            serverSocket.close()
            serverThread.interrupt()
        }
    }

    @Test
    fun `play SOAP action waits beyond 5 seconds when TV pre-buffers before replying`() {
        val serverSocket = java.net.ServerSocket(0, 10, java.net.InetAddress.getByName("127.0.0.1"))
        val serverThread = Thread {
            while (!serverSocket.isClosed) {
                val client = try {
                    serverSocket.accept()
                } catch (_: Throwable) {
                    break
                }
                client.use { sock ->
                    val input = sock.getInputStream()
                    val reqBytes = java.io.ByteArrayOutputStream()
                    val headerBuf = ByteArray(4096)
                    var headerEnd = -1
                    while (headerEnd < 0) {
                        val n = input.read(headerBuf)
                        if (n <= 0) break
                        reqBytes.write(headerBuf, 0, n)
                        val idx = reqBytes.toString("UTF-8").indexOf("\r\n\r\n")
                        if (idx >= 0) headerEnd = idx + 4
                    }
                    val fullHeader = reqBytes.toString("UTF-8")
                    val contentLength = Regex("Content-Length:\\s*(\\d+)", RegexOption.IGNORE_CASE)
                        .find(fullHeader)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    while (headerEnd >= 0 && reqBytes.size() - headerEnd < contentLength) {
                        val n = input.read(headerBuf)
                        if (n <= 0) break
                        reqBytes.write(headerBuf, 0, n)
                    }
                    val fullReq = reqBytes.toString("UTF-8")
                    if (fullReq.contains("AVTransport:1#Play")) {
                        // Exceeds previous 4.5s SOAP readTimeout
                        Thread.sleep(5_200L)
                    }
                    val respXml = "<s:Envelope><s:Body><u:ActionResponse/></s:Body></s:Envelope>"
                    val respBytes = respXml.toByteArray(Charsets.UTF_8)
                    val httpResp = "HTTP/1.1 200 OK\r\nContent-Type: text/xml; charset=\"utf-8\"\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
                    sock.getOutputStream().write(httpResp.toByteArray(Charsets.US_ASCII))
                    sock.getOutputStream().write(respBytes)
                    sock.getOutputStream().flush()
                }
            }
        }.apply {
            isDaemon = true
            start()
        }

        try {
            val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO)
            val client = DlnaSsdpAndAvTransportClient(ctx, scope)
            val endpoints = DlnaDeviceEndpoints(
                udn = "uuid:mock-webos-tv",
                locationUrl = "http://127.0.0.1:${serverSocket.localPort}/desc.xml",
                avTransportControlUrl = "http://127.0.0.1:${serverSocket.localPort}/upnp/control/AVTransport",
                friendlyName = "webOS TV 32HS500G"
            )
            val result = kotlinx.coroutines.runBlocking {
                client.setAvTransportUriAndPlay(
                    endpoints = endpoints,
                    mediaUrl = "http://127.0.0.1:8080/cast/tok/media.mkv",
                    title = "Slow MKV",
                    protocolInfo = "http-get:*:video/x-matroska:DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000",
                    mimeType = "video/x-matroska",
                    isLiveStream = false,
                    contentLengthBytes = 3_577_755_580L,
                    durationMs = 26_607_112L,
                    isLocalProxyUrl = true
                )
            }
            assertTrue("Expected slow Play response (>5s) to succeed, got: ${result.errorMessage}", result.success)
        } finally {
            serverSocket.close()
            serverThread.interrupt()
        }
    }
}
