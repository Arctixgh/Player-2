package com.example.cast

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
    }
}
