package com.prismplay

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.extractor.text.SubtitleDecoderException
import androidx.test.core.app.ApplicationProvider
import com.prismplay.deeplink.DeepLinkConfig
import com.prismplay.deeplink.DeepLinkParser
import com.prismplay.deeplink.DeepLinkUiEvent
import com.prismplay.deeplink.ExternalLinkResolver
import com.prismplay.deeplink.ExternalMediaKind
import com.prismplay.deeplink.ParsedDeepLinkAction
import com.prismplay.player.ApexPlayerManager
import com.prismplay.streaming.DetectedMediaFormat
import com.prismplay.streaming.DrmCapabilityChecker
import com.prismplay.streaming.DrmPreparationResult
import com.prismplay.streaming.DrmSchemeType
import com.prismplay.streaming.DrmSupportManager
import com.prismplay.streaming.MediaFormatDetector
import com.prismplay.streaming.PlaybackErrorCategory
import com.prismplay.streaming.PlaybackErrorClassifier
import com.prismplay.streaming.StreamHttpProbe
import com.prismplay.streaming.StreamHttpProbeResponse
import com.prismplay.streaming.StreamResolutionOutcome
import com.prismplay.streaming.StreamingHttpClientFactory
import com.prismplay.streaming.UniversalStreamResolver
import com.prismplay.ui.viewmodel.AppDestination
import com.prismplay.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.net.SocketTimeoutException
import java.net.UnknownHostException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StreamingCompatibilityRobolectricTest {

    private class FakeStreamHttpProbe(
        private val routes: Map<String, (Map<String, String>) -> StreamHttpProbeResponse>
    ) : StreamHttpProbe {
        val capturedHeadersByUrl = LinkedHashMap<String, Map<String, String>>()

        override suspend fun probe(
            url: String,
            headers: Map<String, String>,
            rangeEndBytes: Int?
        ): StreamHttpProbeResponse {
            capturedHeadersByUrl[url] = LinkedHashMap(headers)
            val handler = routes[url]
                ?: return StreamHttpProbeResponse(statusCode = 404, contentType = "text/plain")
            return handler(headers)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 1. Real-World Regression Test: https://jmp2.uk/stvp-IN3000010V5
    //    302 redirect -> Amagi HLS master playlist (.m3u8) with multiple video qualities +
    //    external English WebVTT subtitle rendition
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `regression test jmp2 uk redirect resolves to Amagi HLS master playlist with qualities and English WebVTT subtitles`() {
        val shortUrl = "https://jmp2.uk/stvp-IN3000010V5"
        val amagiMasterUrl =
            "https://amg00627-amg00627c23-samsung-in-5130.playouts.now.amagi.tv/playlist/amg00627-banijayfast-mrbeanuk-samsungin/playlist.m3u8?ads.did=sample"

        val amagiMasterM3u8 = """
            #EXTM3U
            #EXT-X-VERSION:4
            #EXT-X-INDEPENDENT-SEGMENTS
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",NAME="English",DEFAULT=YES,AUTOSELECT=YES,FORCED=NO,LANGUAGE="en",URI="subtitles/en/prog_index.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English Stereo",DEFAULT=YES,AUTOSELECT=YES,LANGUAGE="en",URI="audio/en/prog_index.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080,FRAME-RATE=25.000,CODECS="avc1.640028,mp4a.40.2",AUDIO="aud",SUBTITLES="subs"
            1080p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2400000,RESOLUTION=1280x720,FRAME-RATE=25.000,CODECS="avc1.4d401f,mp4a.40.2",AUDIO="aud",SUBTITLES="subs"
            720p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1100000,RESOLUTION=854x480,FRAME-RATE=25.000,CODECS="avc1.4d401e,mp4a.40.2",AUDIO="aud",SUBTITLES="subs"
            480p/index.m3u8
        """.trimIndent()

        val fakeProbe = FakeStreamHttpProbe(
            mapOf(
                shortUrl to {
                    StreamHttpProbeResponse(
                        statusCode = 302,
                        location = amagiMasterUrl
                    )
                },
                amagiMasterUrl to {
                    StreamHttpProbeResponse(
                        statusCode = 200,
                        contentType = "application/vnd.apple.mpegurl; charset=utf-8",
                        bodyBytes = amagiMasterM3u8.toByteArray(Charsets.UTF_8)
                    )
                }
            )
        )

        val resolver = UniversalStreamResolver(probe = fakeProbe)
        val outcome = runBlocking {
            resolver.resolve(
                rawUrl = shortUrl,
                customHeaders = mapOf(
                    "Authorization" to "Bearer origin-only-secret",
                    "User-Agent" to "PrismPlayTest/3.13.0"
                )
            )
        }

        assertTrue("Expected Playable outcome, got $outcome", outcome is StreamResolutionOutcome.Playable)
        val plan = (outcome as StreamResolutionOutcome.Playable).plan
        assertEquals(shortUrl, plan.originalUrl)
        assertEquals(amagiMasterUrl, plan.resolvedUrl)
        assertEquals(listOf(amagiMasterUrl), plan.redirectChain)
        assertEquals(DetectedMediaFormat.HLS, plan.detectedFormat)
        assertEquals(MimeTypes.APPLICATION_M3U8, plan.explicitMimeType)
        assertEquals("HlsMediaSource", plan.mediaSourceName)
        assertEquals(200, plan.httpStatus)
        assertTrue("Amagi FAST live master playlist should flag isLikelyLive", plan.isLikelyLive)
        assertEquals(3, plan.playlistVariantCount)
        assertEquals(listOf("English (en)"), plan.subtitleRenditions)
        assertEquals(listOf("English Stereo (en)"), plan.audioRenditions)

        // Verify sensitive Authorization header was sent to origin host (jmp2.uk)
        // and scrubbed before crossing to unrelated CDN host (amagi.tv)
        assertEquals("Bearer origin-only-secret", fakeProbe.capturedHeadersByUrl[shortUrl]?.get("Authorization"))
        assertFalse(fakeProbe.capturedHeadersByUrl[amagiMasterUrl]?.containsKey("Authorization") == true)
        assertEquals("PrismPlayTest/3.13.0", fakeProbe.capturedHeadersByUrl[amagiMasterUrl]?.get("User-Agent"))
        assertFalse(plan.headers.containsKey("Authorization"))

        // Verify Android Sharesheet / Deep Link integration resolves the exact same shortened URL
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shortUrl)
        }
        val parsed = DeepLinkParser.parseIntent(shareIntent)
        assertTrue(parsed is ParsedDeepLinkAction.PlayMedia)
        val parsedPlay = parsed as ParsedDeepLinkAction.PlayMedia
        assertEquals(1, parsedPlay.items.size)
        assertTrue(parsedPlay.items.first().needsRemoteResolution)

        val externalResolver = ExternalLinkResolver(context = app, streamResolver = resolver)
        val resolvedAction = runBlocking { externalResolver.resolveAction(parsedPlay) }
        assertTrue(resolvedAction is ParsedDeepLinkAction.PlayMedia)
        val resolvedItem = (resolvedAction as ParsedDeepLinkAction.PlayMedia).items.first()
        assertEquals(amagiMasterUrl, resolvedItem.uri)
        assertEquals(ExternalMediaKind.STREAM_HLS, resolvedItem.kind)
        assertFalse(resolvedItem.needsRemoteResolution)
        assertEquals(DetectedMediaFormat.HLS, resolvedItem.resolvedPlan?.detectedFormat)

        // Verify full ViewModel -> ApexPlayerManager -> Media3 MediaItem playback pipeline
        Shadows.shadowOf(app).declareActionUnbindable("androidx.media3.session.MediaSessionService")
        val vm = PlayerViewModel(app)
        try {
            vm.universalStreamResolver = resolver
            vm.resolveAndPlayStream(url = shortUrl)
            val deadline = System.currentTimeMillis() + 5_000L
            while (vm.playerManager.player.currentMediaItem == null && System.currentTimeMillis() < deadline) {
                ShadowLooper.shadowMainLooper().idle()
                Thread.sleep(25)
            }
            ShadowLooper.shadowMainLooper().idle()

            assertEquals(AppDestination.PLAYER, vm.currentDestination.value)
            val currentMediaItem = vm.playerManager.player.currentMediaItem
            assertNotNull(currentMediaItem)
            assertEquals(amagiMasterUrl, currentMediaItem?.localConfiguration?.uri?.toString())
            assertEquals(MimeTypes.APPLICATION_M3U8, currentMediaItem?.localConfiguration?.mimeType)
            assertEquals("HLS", vm.playerState.value.stats.detectedFormat)
            assertEquals("HlsMediaSource", vm.playerState.value.stats.mediaSource)
            assertEquals(1, vm.playerState.value.stats.redirectCount)
        } finally {
            vm.playerManager.release()
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 2. Multi-hop redirects, relative Location headers, loop detection, and max hops
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `multi-hop redirects including relative Location resolve cleanly and loops or excessive hops fail safely`() = runBlocking {
        val hop1 = "https://short.example.com/live/ch1"
        val hop2 = "https://router.example.com/v2/dispatch"
        val hop3Relative = "/streams/channel1/master.m3u8?exp=999999"
        val hop3Absolute = "https://router.example.com/streams/channel1/master.m3u8?exp=999999"

        val probe = FakeStreamHttpProbe(
            mapOf(
                hop1 to { StreamHttpProbeResponse(statusCode = 301, location = hop2) },
                hop2 to { StreamHttpProbeResponse(statusCode = 307, location = hop3Relative) },
                hop3Absolute to {
                    StreamHttpProbeResponse(
                        statusCode = 200,
                        contentType = "application/x-mpegURL",
                        bodyBytes = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6.0,\nseg0.ts\n".toByteArray()
                    )
                }
            )
        )

        val outcome = UniversalStreamResolver(probe = probe).resolve(hop1)
        assertTrue(outcome is StreamResolutionOutcome.Playable)
        val plan = (outcome as StreamResolutionOutcome.Playable).plan
        assertEquals(hop3Absolute, plan.resolvedUrl)
        assertEquals(listOf(hop2, hop3Absolute), plan.redirectChain)
        assertEquals(DetectedMediaFormat.HLS, plan.detectedFormat)
        assertTrue(plan.isLikelyLive)

        // Redirect loop detection
        val loopA = "https://loop.example.com/a"
        val loopB = "https://loop.example.com/b"
        val loopProbe = FakeStreamHttpProbe(
            mapOf(
                loopA to { StreamHttpProbeResponse(statusCode = 302, location = loopB) },
                loopB to { StreamHttpProbeResponse(statusCode = 302, location = loopA) }
            )
        )
        val loopOutcome = UniversalStreamResolver(probe = loopProbe).resolve(loopA)
        assertTrue(loopOutcome is StreamResolutionOutcome.Failed)
        assertEquals(
            PlaybackErrorCategory.URL_RESOLUTION_FAILURE,
            (loopOutcome as StreamResolutionOutcome.Failed).error.category
        )
        assertTrue(loopOutcome.error.title.contains("Loop", ignoreCase = true))

        // Max redirect hop limit (11 redirects > MAX_REDIRECT_HOPS = 10)
        val chainRoutes = (0..12).associate { i ->
            "https://hops.example.com/h$i" to { _: Map<String, String> ->
                StreamHttpProbeResponse(statusCode = 302, location = "https://hops.example.com/h${i + 1}")
            }
        }
        val maxHopOutcome = UniversalStreamResolver(probe = FakeStreamHttpProbe(chainRoutes))
            .resolve("https://hops.example.com/h0")
        assertTrue(maxHopOutcome is StreamResolutionOutcome.Failed)
        assertEquals(
            PlaybackErrorCategory.URL_RESOLUTION_FAILURE,
            (maxHopOutcome as StreamResolutionOutcome.Failed).error.category
        )
    }

    // ---------------------------------------------------------------------------------------------
    // 3. Universal Media Format Detection Matrix (DASH, SmoothStreaming, MPEG-TS, MP4, MKV/WebM,
    //    Audio, IPTV M3U, Subtitles, HTML Rejection)
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `format detector accurately identifies DASH, SmoothStreaming, MPEG-TS, MP4, MKV, WebM, Audio, M3U, Subtitles, and rejects HTML`() = runBlocking {
        // DASH live manifest with Widevine UUID
        val dashMpd = """
            <?xml version="1.0" encoding="utf-8"?>
            <MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="dynamic" minimumUpdatePeriod="PT2S">
              <Period>
                <AdaptationSet mimeType="video/mp4">
                  <ContentProtection schemeIdUri="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"/>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val dashRes = MediaFormatDetector.detectFromResponse(
            finalUrl = "https://cdn.example.com/play/9988",
            contentType = "application/octet-stream",
            bodyBytes = dashMpd.toByteArray()
        )
        assertEquals(DetectedMediaFormat.DASH, dashRes.format)
        assertEquals(MimeTypes.APPLICATION_MPD, dashRes.explicitMimeType)
        assertTrue(dashRes.isLikelyLive)
        assertEquals(DrmSchemeType.WIDEVINE, dashRes.detectedDrmHint)

        // SmoothStreaming XML
        val ssXml = """<?xml version="1.0"?><SmoothStreamingMedia MajorVersion="2" MinorVersion="2" IsLive="TRUE"></SmoothStreamingMedia>"""
        val ssRes = MediaFormatDetector.detectFromResponse(
            finalUrl = "https://cdn.example.com/live/channel.ism/Manifest",
            contentType = "text/xml",
            bodyBytes = ssXml.toByteArray()
        )
        assertEquals(DetectedMediaFormat.SMOOTH_STREAMING, ssRes.format)
        assertEquals(MimeTypes.APPLICATION_SS, ssRes.explicitMimeType)
        assertTrue(ssRes.isLikelyLive)

        // Extensionless MPEG-TS via 0x47 sync byte at offsets 0 and 188
        val tsBytes = ByteArray(376).apply {
            this[0] = 0x47
            this[188] = 0x47
        }
        val tsRes = MediaFormatDetector.detectFromResponse(
            finalUrl = "https://iptv.example.com/live/user/pass/1042",
            contentType = "application/octet-stream",
            bodyBytes = tsBytes
        )
        assertEquals(DetectedMediaFormat.MPEG_TS, tsRes.format)
        assertEquals(MimeTypes.VIDEO_MP2T, tsRes.explicitMimeType)
        assertTrue(tsRes.isLikelyLive)

        // MP4 ftyp header on extensionless CDN URL
        val mp4Bytes = byteArrayOf(
            0x00, 0x00, 0x00, 0x18,
            'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
            'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte()
        )
        val mp4Res = MediaFormatDetector.detectFromResponse(
            finalUrl = "https://cdn.example.com/download?id=abc",
            contentType = "application/octet-stream",
            bodyBytes = mp4Bytes
        )
        assertEquals(DetectedMediaFormat.DIRECT_VIDEO, mp4Res.format)
        assertEquals(MimeTypes.VIDEO_MP4, mp4Res.explicitMimeType)

        // WebM EBML header
        val webmBytes = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()) + "webm".toByteArray()
        val webmRes = MediaFormatDetector.detectFromResponse(
            finalUrl = "https://cdn.example.com/blob/42",
            contentType = null,
            bodyBytes = webmBytes
        )
        assertEquals(DetectedMediaFormat.DIRECT_VIDEO, webmRes.format)
        assertEquals(MimeTypes.VIDEO_WEBM, webmRes.explicitMimeType)

        // FLAC audio signature
        val flacRes = MediaFormatDetector.detectFromResponse(
            finalUrl = "https://cdn.example.com/audio/1",
            contentType = null,
            bodyBytes = "fLaC\u0000\u0000\u0000\u0022".toByteArray()
        )
        assertEquals(DetectedMediaFormat.DIRECT_AUDIO, flacRes.format)
        assertEquals(MimeTypes.AUDIO_FLAC, flacRes.explicitMimeType)

        // WebVTT & TTML subtitles
        val vttRes = MediaFormatDetector.detectFromResponse(
            finalUrl = "https://cdn.example.com/captions/en",
            contentType = "text/plain",
            bodyBytes = "WEBVTT\n\n00:00:01.000 --> 00:00:03.000\nHello".toByteArray()
        )
        assertEquals(DetectedMediaFormat.SUBTITLE, vttRes.format)
        assertEquals(MimeTypes.TEXT_VTT, vttRes.explicitMimeType)

        val ttmlRes = MediaFormatDetector.detectFromResponse(
            finalUrl = "https://cdn.example.com/captions/en.ttml",
            contentType = "application/ttml+xml",
            bodyBytes = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><p>Hi</p></body></tt>".toByteArray()
        )
        assertEquals(DetectedMediaFormat.SUBTITLE, ttmlRes.format)
        assertEquals(MimeTypes.APPLICATION_TTML, ttmlRes.explicitMimeType)

        // IPTV M3U playlist classification
        val iptvM3u = "#EXTM3U\n#EXTINF:-1 tvg-id=\"ch1\" group-title=\"News\",News 24\nhttps://live.example.com/news.m3u8\n"
        val m3uProbe = FakeStreamHttpProbe(
            mapOf(
                "https://iptv.example.com/get.php?type=m3u" to {
                    StreamHttpProbeResponse(
                        statusCode = 200,
                        contentType = "audio/x-mpegurl",
                        bodyBytes = iptvM3u.toByteArray()
                    )
                }
            )
        )
        val m3uOutcome = UniversalStreamResolver(probe = m3uProbe).resolve("https://iptv.example.com/get.php?type=m3u")
        assertTrue(m3uOutcome is StreamResolutionOutcome.Playlist)

        // HTML web page rejected cleanly
        val htmlProbe = FakeStreamHttpProbe(
            mapOf(
                "https://example.com/watch/123" to {
                    StreamHttpProbeResponse(
                        statusCode = 200,
                        contentType = "text/html; charset=utf-8",
                        bodyBytes = "<!DOCTYPE html><html><head><title>Watch</title></head><body>Player</body></html>".toByteArray()
                    )
                }
            )
        )
        val htmlOutcome = UniversalStreamResolver(probe = htmlProbe).resolve("https://example.com/watch/123")
        assertTrue(htmlOutcome is StreamResolutionOutcome.Failed)
        assertEquals(
            PlaybackErrorCategory.UNSUPPORTED_MEDIA_FORMAT,
            (htmlOutcome as StreamResolutionOutcome.Failed).error.category
        )
    }

    // ---------------------------------------------------------------------------------------------
    // 4. Protocols: RTSP Supported, RTMP Honestly Classified Unsupported, Unsafe Schemes Blocked
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `rtsp resolves directly to RtspMediaSource while rtmp and unsafe schemes return honest errors`() = runBlocking {
        val resolver = UniversalStreamResolver(probe = FakeStreamHttpProbe(emptyMap()))

        val rtspOutcome = resolver.resolve("rtsp://cam.example.com:554/h264/ch1/main/av_stream")
        assertTrue(rtspOutcome is StreamResolutionOutcome.Playable)
        val rtspPlan = (rtspOutcome as StreamResolutionOutcome.Playable).plan
        assertEquals(DetectedMediaFormat.RTSP, rtspPlan.detectedFormat)
        assertEquals(MimeTypes.APPLICATION_RTSP, rtspPlan.explicitMimeType)
        assertEquals("RtspMediaSource", rtspPlan.mediaSourceName)
        assertTrue(rtspPlan.isLikelyLive)

        // RTMP honestly reported as UNSUPPORTED_PROTOCOL (not silently broken or falsely claimed)
        val rtmpOutcome = resolver.resolve("rtmp://live.example.com/app/streamKey")
        assertTrue(rtmpOutcome is StreamResolutionOutcome.Failed)
        assertEquals(
            PlaybackErrorCategory.UNSUPPORTED_PROTOCOL,
            (rtmpOutcome as StreamResolutionOutcome.Failed).error.category
        )
        assertTrue(rtmpOutcome.error.title.contains("RTMP", ignoreCase = true))

        // Unsafe / non-media schemes blocked
        for (blocked in listOf("javascript:alert(1)", "tg://resolve?domain=test", "file_missing_scheme")) {
            val res = resolver.resolve(blocked)
            assertTrue("Expected Failed for $blocked", res is StreamResolutionOutcome.Failed)
            assertEquals(
                PlaybackErrorCategory.INVALID_URL,
                (res as StreamResolutionOutcome.Failed).error.category
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // 5. Host-Scoped Sensitive Header Protection & Custom Header Parsing
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `host scoped header protection keeps credentials on same site and strips on third party redirects`() {
        assertTrue(StreamingHttpClientFactory.isSameOriginOrSite("cdn1.example.com", "cdn2.example.com"))
        assertTrue(StreamingHttpClientFactory.isSameOriginOrSite("example.com", "sub.example.com"))
        assertFalse(StreamingHttpClientFactory.isSameOriginOrSite("jmp2.uk", "amagi.tv"))
        assertFalse(StreamingHttpClientFactory.isSameOriginOrSite("app1.workers.dev", "app2.workers.dev"))
        assertFalse(StreamingHttpClientFactory.isSameOriginOrSite("10.0.0.1", "10.0.0.2"))

        val headers = mapOf(
            "Authorization" to "Bearer secret-token",
            "Cookie" to "sid=xyz",
            "Referer" to "https://player.example.com/",
            "Origin" to "https://player.example.com",
            "User-Agent" to "CustomAgent/1.0"
        )

        val sameSite = StreamingHttpClientFactory.filterHeadersForHost(headers, "api.example.com", "edge.example.com")
        assertEquals("Bearer secret-token", sameSite["Authorization"])
        assertEquals("sid=xyz", sameSite["Cookie"])
        assertEquals("https://player.example.com/", sameSite["Referer"])

        val crossSite = StreamingHttpClientFactory.filterHeadersForHost(headers, "jmp2.uk", "amagi.tv")
        assertFalse(crossSite.containsKey("Authorization"))
        assertFalse(crossSite.containsKey("Cookie"))
        assertEquals("https://player.example.com/", crossSite["Referer"])
        assertEquals("https://player.example.com", crossSite["Origin"])
        assertEquals("CustomAgent/1.0", crossSite["User-Agent"])

        val parsedLines = StreamingHttpClientFactory.parseCustomHeaderLines(
            "X-Api-Key: 12345\nAccept-Language: en-US\ninvalid line\nX-Blank:   "
        )
        assertEquals(mapOf("X-Api-Key" to "12345", "Accept-Language" to "en-US"), parsedLines)
    }

    // ---------------------------------------------------------------------------------------------
    // 6. DRM Support Manager (Widevine, ClearKey, PlayReady, FairPlay)
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `drm manager configures Widevine and ClearKey cleanly and rejects FairPlay or unsupported PlayReady honestly`() {
        val widevineCapable = DrmCapabilityChecker { uuid ->
            uuid == C.WIDEVINE_UUID || uuid == C.CLEARKEY_UUID
        }

        // Widevine with license URL + pipe headers + explicit headers
        val wvRes = DrmSupportManager.prepare(
            rawLicenseType = "widevine",
            rawLicenseKeyOrUrl = "https://license.example.com/wv|X-License-Auth=tok1",
            explicitLicenseHeaders = mapOf("X-Client" to "PrismPlay"),
            capabilityChecker = widevineCapable
        )
        assertTrue(wvRes is DrmPreparationResult.Ready)
        val wvSpec = (wvRes as DrmPreparationResult.Ready).spec
        assertEquals(DrmSchemeType.WIDEVINE, wvSpec.scheme)
        assertEquals(C.WIDEVINE_UUID, wvSpec.schemeUuid)
        assertEquals("https://license.example.com/wv", wvSpec.licenseUrl)
        assertEquals("tok1", wvSpec.licenseHeaders["X-License-Auth"])
        assertEquals("PrismPlay", wvSpec.licenseHeaders["X-Client"])
        assertTrue(wvSpec.multiSession)

        // Widevine on a device without Widevine CDM -> honest DRM_FAILURE
        val noWidevine = DrmCapabilityChecker { false }
        val wvUnavailable = DrmSupportManager.prepare(
            rawLicenseType = "widevine",
            rawLicenseKeyOrUrl = "https://license.example.com/wv",
            capabilityChecker = noWidevine
        )
        assertTrue(wvUnavailable is DrmPreparationResult.Unsupported)
        assertEquals(
            PlaybackErrorCategory.DRM_FAILURE,
            (wvUnavailable as DrmPreparationResult.Unsupported).error.category
        )

        // ClearKey hex kid:key pair
        val ckRes = DrmSupportManager.prepare(
            rawLicenseType = "org.w3.clearkey",
            rawLicenseKeyOrUrl = "00112233445566778899aabbccddeeff:ffeeddccbbaa99887766554433221100",
            capabilityChecker = widevineCapable
        )
        assertTrue(ckRes is DrmPreparationResult.Ready)
        val ckSpec = (ckRes as DrmPreparationResult.Ready).spec
        assertEquals(C.CLEARKEY_UUID, ckSpec.schemeUuid)
        assertTrue(ckSpec.localClearKeyJwkJson?.contains("\"keys\"") == true)

        // FairPlay -> honest DRM_FAILURE
        val fpRes = DrmSupportManager.prepare(
            rawLicenseType = "com.apple.fps.1_0",
            rawLicenseKeyOrUrl = "https://fps.example.com/license",
            capabilityChecker = widevineCapable
        )
        assertTrue(fpRes is DrmPreparationResult.Unsupported)
        assertEquals(
            PlaybackErrorCategory.DRM_FAILURE,
            (fpRes as DrmPreparationResult.Unsupported).error.category
        )

        // PlayReady on device without PlayReady CDM -> honest DRM_FAILURE
        val prRes = DrmSupportManager.prepare(
            rawLicenseType = "playready",
            rawLicenseKeyOrUrl = "https://pr.example.com/license",
            capabilityChecker = widevineCapable
        )
        assertTrue(prRes is DrmPreparationResult.Unsupported)
        assertEquals(
            PlaybackErrorCategory.DRM_FAILURE,
            (prRes as DrmPreparationResult.Unsupported).error.category
        )
    }

    // ---------------------------------------------------------------------------------------------
    // 7. Error Classification & Non-Fatal Subtitle Error Isolation
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `error classifier categorizes HTTP, network, DRM, manifest, and isolates subtitle-only failures`() {
        assertEquals(
            PlaybackErrorCategory.AUTHENTICATION_FAILURE,
            PlaybackErrorClassifier.classifyHttpStatus(401).category
        )
        assertEquals(
            PlaybackErrorCategory.AUTHENTICATION_FAILURE,
            PlaybackErrorClassifier.classifyHttpStatus(403).category
        )
        assertEquals(
            PlaybackErrorCategory.EXPIRED_STREAM_URL,
            PlaybackErrorClassifier.classifyHttpStatus(404).category
        )
        assertEquals(
            PlaybackErrorCategory.EXPIRED_STREAM_URL,
            PlaybackErrorClassifier.classifyHttpStatus(410).category
        )
        assertEquals(
            PlaybackErrorCategory.HTTP_NETWORK_FAILURE,
            PlaybackErrorClassifier.classifyHttpStatus(503).category
        )

        assertEquals(
            PlaybackErrorCategory.HTTP_NETWORK_FAILURE,
            PlaybackErrorClassifier.classifyNetworkException(UnknownHostException("no dns")).category
        )
        assertEquals(
            PlaybackErrorCategory.HTTP_NETWORK_FAILURE,
            PlaybackErrorClassifier.classifyNetworkException(SocketTimeoutException("timed out")).category
        )

        // HTTP 403 wrapped inside Media3 PlaybackException
        val httpEx = HttpDataSource.InvalidResponseCodeException(
            403,
            "Forbidden",
            null,
            emptyMap(),
            DataSpec(Uri.parse("https://cdn.example.com/live.m3u8")),
            ByteArray(0)
        )
        val playbackHttpErr = PlaybackException(
            "Source error",
            httpEx,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        )
        val classifiedHttp = PlaybackErrorClassifier.classifyPlaybackException(
            error = playbackHttpErr,
            isStream = true,
            isLive = true
        )
        assertEquals(PlaybackErrorCategory.AUTHENTICATION_FAILURE, classifiedHttp.category)
        assertEquals(403, classifiedHttp.httpStatus)

        // SubtitleDecoderException detected as subtitle-only error so video playback continues
        val subEx = SubtitleDecoderException("Invalid WebVTT cue timestamp")
        assertTrue(PlaybackErrorClassifier.isSubtitleOnlyError(subEx))
        val playbackSubErr = PlaybackException(
            "Subtitle error",
            subEx,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
        )
        assertTrue(PlaybackErrorClassifier.isSubtitleOnlyError(playbackSubErr))
        assertEquals(
            PlaybackErrorCategory.SUBTITLE_FAILURE,
            PlaybackErrorClassifier.classifyPlaybackException(playbackSubErr, isStream = true).category
        )
    }

    // ---------------------------------------------------------------------------------------------
    // 8. Existing Feature Preservation: PrismPlay Scheme, Verified App Links, & Subtitle Auto-MIME
    // ---------------------------------------------------------------------------------------------

    @Test
    fun `existing custom scheme, verified App Links host, and Media3 external subtitle MIME detection remain intact`() {
        assertEquals("prismplay", DeepLinkConfig.CUSTOM_SCHEME)
        assertEquals("prismplay.arctixapis.workers.dev", DeepLinkConfig.APP_LINK_HOST)

        // Verified HTTPS App Link still parses cleanly
        val appLinkIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://prismplay.arctixapis.workers.dev/open/stream?url=https%3A%2F%2Fjmp2.uk%2Fstvp-IN3000010V5")
        )
        val parsed = DeepLinkParser.parseIntent(appLinkIntent)
        assertTrue(parsed is ParsedDeepLinkAction.PlayMedia)
        val item = (parsed as ParsedDeepLinkAction.PlayMedia).items.first()
        assertEquals("https://jmp2.uk/stvp-IN3000010V5", item.uri)
        assertTrue(item.needsRemoteResolution)

        // Auto-detected subtitle MIME types
        assertEquals(MimeTypes.TEXT_VTT, MediaFormatDetector.resolveSubtitleMimeType("https://cdn.example.com/en.vtt?token=1"))
        assertEquals(MimeTypes.APPLICATION_TTML, MediaFormatDetector.resolveSubtitleMimeType("https://cdn.example.com/en.ttml"))
        assertEquals(MimeTypes.TEXT_SSA, MediaFormatDetector.resolveSubtitleMimeType("https://cdn.example.com/en.ass"))
        assertEquals(MimeTypes.APPLICATION_SUBRIP, MediaFormatDetector.resolveSubtitleMimeType("https://cdn.example.com/en.srt"))

        // ApexPlayerManager adds external subtitle with auto-detected WebVTT MIME cleanly
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            manager.playMedia(
                uriString = "https://cdn.example.com/movie.mp4",
                title = "Sample Movie"
            )
            manager.addExternalSubtitle(Uri.parse("https://cdn.example.com/en.vtt"))
            val subConfigs = manager.player.currentMediaItem?.localConfiguration?.subtitleConfigurations
            assertEquals(1, subConfigs?.size)
            assertEquals(MimeTypes.TEXT_VTT, subConfigs?.first()?.mimeType)
        } finally {
            manager.release()
        }
    }
}
