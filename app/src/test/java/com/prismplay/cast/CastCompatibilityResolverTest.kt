package com.prismplay.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CastCompatibilityResolverTest {

    @Test
    fun `local video and audio require local HTTP server proxy`() {
        val localVideo = CastCompatibilityResolver.evaluate(
            CastMediaSource(
                uri = "content://media/external/video/media/42",
                title = "Holiday Clip.mkv",
                isLocalContent = true,
                subtitleUri = "file:///storage/emulated/0/Movies/Holiday.srt",
                subtitleMimeType = "application/x-subrip"
            ),
            targetProtocol = CastProtocol.CHROMECAST
        )
        assertTrue(localVideo is CastCompatibilityResult.Compatible)
        val compat = localVideo as CastCompatibilityResult.Compatible
        assertEquals("video/x-matroska", compat.resolvedMimeType)
        assertTrue(compat.requiresLocalProxy)
        assertTrue(compat.subtitleCompatibleForCast)
        assertFalse(compat.subtitleCompatibleForDlna)

        val localMp3 = CastCompatibilityResolver.evaluate(
            CastMediaSource(
                uri = "/storage/emulated/0/Music/track.mp3",
                title = "track.mp3",
                isLocalContent = true,
                isAudioOnly = true
            ),
            targetProtocol = CastProtocol.DLNA
        )
        assertTrue(localMp3 is CastCompatibilityResult.Compatible)
        val audioCompat = localMp3 as CastCompatibilityResult.Compatible
        assertEquals("audio/mpeg", audioCompat.resolvedMimeType)
        assertTrue(audioCompat.requiresLocalProxy)
        assertTrue(audioCompat.dlnaProtocolInfo.contains("audio/mpeg"))
    }

    @Test
    fun `online HLS IPTV streams directly without local proxy and warns only on DLNA`() {
        val hlsIptv = CastMediaSource(
            uri = "https://stream.example.com/live/channel1.m3u8?token=super_secret_token",
            title = "News 1 HD",
            isStream = true,
            isLiveStream = true,
            isIptv = true
        )

        val castRes = CastCompatibilityResolver.evaluate(hlsIptv, CastProtocol.CHROMECAST)
        assertTrue(castRes is CastCompatibilityResult.Compatible)
        val castCompat = castRes as CastCompatibilityResult.Compatible
        assertEquals("application/x-mpegURL", castCompat.resolvedMimeType)
        assertFalse(castCompat.requiresLocalProxy)
        assertFalse(castCompat.sanitizedDisplaySource.contains("super_secret_token"))
        assertTrue(castCompat.sanitizedDisplaySource.contains("[REDACTED]"))

        val dlnaRes = CastCompatibilityResolver.evaluate(hlsIptv, CastProtocol.DLNA)
        assertTrue(dlnaRes is CastCompatibilityResult.Compatible)
        val dlnaCompat = dlnaRes as CastCompatibilityResult.Compatible
        assertTrue(dlnaCompat.warnings.any { it.contains("DLNA") })
        assertFalse(dlnaCompat.requiresLocalProxy)

        val progressiveHttps = CastMediaSource(
            uri = "https://cdn.example.com/movies/episode_720p.mp4?hash=abc123",
            title = "Episode 720p",
            isStream = true,
            isLiveStream = false
        )
        val dlnaProgressive = CastCompatibilityResolver.evaluate(progressiveHttps, CastProtocol.DLNA)
        assertTrue(dlnaProgressive is CastCompatibilityResult.Compatible)
        assertTrue((dlnaProgressive as CastCompatibilityResult.Compatible).requiresLocalProxy)
        assertEquals("video/mp4", dlnaProgressive.resolvedMimeType)

        val chromecastProgressive = CastCompatibilityResolver.evaluate(progressiveHttps, CastProtocol.CHROMECAST)
        assertTrue(chromecastProgressive is CastCompatibilityResult.Compatible)
        assertFalse((chromecastProgressive as CastCompatibilityResult.Compatible).requiresLocalProxy)
    }

    @Test
    fun `blocks drm rtsp rtmp embedded credentials and private headers without leaking secrets`() {
        val drmRes = CastCompatibilityResolver.evaluate(
            CastMediaSource(
                uri = "https://cdn.example.com/movie.mpd",
                title = "DRM Movie",
                drmLicenseType = "widevine",
                drmLicenseKey = "https://license.example.com/wv"
            )
        )
        assertTrue(drmRes is CastCompatibilityResult.Blocked)
        assertEquals("DRM_PROTECTED", (drmRes as CastCompatibilityResult.Blocked).reasonCode)

        val rtspRes = CastCompatibilityResolver.evaluate(
            CastMediaSource(uri = "rtsp://camera.example.com:554/stream", title = "Cam")
        )
        assertTrue(rtspRes is CastCompatibilityResult.Blocked)
        assertEquals("UNSUPPORTED_SCHEME", (rtspRes as CastCompatibilityResult.Blocked).reasonCode)

        val credsRes = CastCompatibilityResolver.evaluate(
            CastMediaSource(
                uri = "https://alice:top_secret_pw@cdn.example.com/private.mp4",
                title = "Creds"
            )
        )
        assertTrue(credsRes is CastCompatibilityResult.Blocked)
        val credsBlocked = credsRes as CastCompatibilityResult.Blocked
        assertEquals("EMBEDDED_CREDENTIALS", credsBlocked.reasonCode)
        assertFalse(credsBlocked.userMessage.contains("alice"))
        assertFalse(credsBlocked.userMessage.contains("top_secret_pw"))

        val headerRes = CastCompatibilityResolver.evaluate(
            CastMediaSource(
                uri = "https://cdn.example.com/protected.m3u8",
                title = "Auth Stream",
                headers = mapOf("Authorization" to "Bearer secret_jwt_xyz", "Cookie" to "sid=999")
            )
        )
        assertTrue(headerRes is CastCompatibilityResult.Blocked)
        val headerBlocked = headerRes as CastCompatibilityResult.Blocked
        assertEquals("PRIVATE_AUTH_HEADERS", headerBlocked.reasonCode)
        assertFalse(headerBlocked.userMessage.contains("secret_jwt_xyz"))
        assertFalse(headerBlocked.userMessage.contains("sid=999"))
    }
}
