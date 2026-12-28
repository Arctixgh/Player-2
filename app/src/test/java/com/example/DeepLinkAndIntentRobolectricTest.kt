package com.example

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.media3.common.MimeTypes
import androidx.test.core.app.ApplicationProvider
import com.example.deeplink.DeepLinkConfig
import com.example.deeplink.DeepLinkParser
import com.example.deeplink.DeepLinkUiEvent
import com.example.deeplink.ExternalLinkResolver
import com.example.deeplink.ExternalMediaKind
import com.example.deeplink.IntentDeduplicator
import com.example.deeplink.LinkProbeClient
import com.example.deeplink.LinkProbeResult
import com.example.deeplink.ParsedDeepLinkAction
import com.example.ui.viewmodel.AppDestination
import com.example.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.Dispatchers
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeepLinkAndIntentRobolectricTest {

    private class FakeProbeClient(
        var response: LinkProbeResult = LinkProbeResult.Success("application/vnd.apple.mpegurl", "#EXTM3U\n#EXT-X-TARGETDURATION:6\nseg1.ts")
    ) : LinkProbeClient {
        var callCount = 0
        override suspend fun probeTextSnippet(url: String, maxBytes: Int): LinkProbeResult {
            callCount++
            return response
        }
    }

    @Test
    fun `test scenarios 1, 2, 3, 4 - direct MP4, MKV, WebM, M3U8 HLS, and MPD DASH links`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // 1. Direct MP4 URL
        val mp4Intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://cdn.example.com/movies/sample_4k.mp4"))
        val mp4Action = DeepLinkParser.parseIntent(mp4Intent) as ParsedDeepLinkAction.PlayMedia
        assertEquals(1, mp4Action.items.size)
        assertEquals(ExternalMediaKind.VIDEO, mp4Action.items.first().kind)
        assertEquals("sample_4k.mp4", mp4Action.items.first().title)

        // 2. MKV & WebM files
        val mkvAction = DeepLinkParser.parseIntent(
            Intent(Intent.ACTION_VIEW).setDataAndType(
                Uri.parse("content://com.android.externalstorage.documents/document/primary%3AMovies%2Fdemo.mkv"),
                "video/x-matroska"
            )
        ) as ParsedDeepLinkAction.PlayMedia
        assertEquals(ExternalMediaKind.VIDEO, mkvAction.items.first().kind)

        val webmAction = DeepLinkParser.parseIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://cdn.example.com/clips/trailer.webm"))
        ) as ParsedDeepLinkAction.PlayMedia
        assertEquals(ExternalMediaKind.VIDEO, webmAction.items.first().kind)

        // 3. M3U8 HLS stream probed cleanly as STREAM_HLS (not IPTV playlist)
        val probeClient = FakeProbeClient(
            LinkProbeResult.Success(
                contentType = "application/vnd.apple.mpegurl",
                snippet = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-STREAM-INF:BANDWIDTH=2400000\n720p.m3u8"
            )
        )
        val resolver = ExternalLinkResolver(app, probeClient, Dispatchers.Unconfined)
        val m3u8Parsed = DeepLinkParser.parseIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://live.example.com/stream/master.m3u8"))
        )
        val m3u8Resolved = resolver.resolveAction(m3u8Parsed) as ParsedDeepLinkAction.PlayMedia
        assertEquals(ExternalMediaKind.STREAM_HLS, m3u8Resolved.items.first().kind)
        assertEquals(1, probeClient.callCount)

        // 4. MPD MPEG-DASH streaming URL
        val mpdAction = DeepLinkParser.parseIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://dash.example.com/live/manifest.mpd"))
        ) as ParsedDeepLinkAction.PlayMedia
        assertEquals(ExternalMediaKind.STREAM_DASH, mpdAction.items.first().kind)
    }

    @Test
    fun `test scenarios 5, 6, 7, 8 - M3U and M3U8 playlists, local files, browser share, and multiple shared links`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // 5a. Explicit .m3u playlist via custom deep link & ACTION_VIEW
        val m3uDeepLink = DeepLinkParser.parseIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("prismplay://playlist?url=https%3A%2F%2Fiptv.example.com%2Flist.m3u&name=World+TV"))
        ) as ParsedDeepLinkAction.ImportPlaylist
        assertTrue(m3uDeepLink.isRemote)
        assertEquals("World TV", m3uDeepLink.displayName)
        assertEquals("https://iptv.example.com/list.m3u", m3uDeepLink.uri)

        // 5b. Remote .m3u8 IPTV playlist distinguished automatically from HLS stream
        val iptvProbe = FakeProbeClient(
            LinkProbeResult.Success(
                contentType = "audio/x-mpegurl",
                snippet = "#EXTM3U\n#EXTINF:-1 tvg-id=\"ch1\" group-title=\"News\",News HD\nhttps://live.example.com/ch1.ts\n#EXTINF:-1 tvg-id=\"ch2\" group-title=\"Sports\",Sports HD\nhttps://live.example.com/ch2.ts"
            )
        )
        val resolver = ExternalLinkResolver(app, iptvProbe, Dispatchers.Unconfined)
        val m3u8PlaylistParsed = DeepLinkParser.parseIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://iptv.example.com/channels.m3u8"))
        )
        val m3u8PlaylistResolved = resolver.resolveAction(m3u8PlaylistParsed) as ParsedDeepLinkAction.ImportPlaylist
        assertTrue(m3u8PlaylistResolved.isRemote)
        assertTrue(m3u8PlaylistResolved.canDirectPlayAsStream)

        // 6. Local video from file manager (content:// and safe file://)
        val localFileIntent = Intent(Intent.ACTION_VIEW).setDataAndType(
            Uri.parse("file:///storage/emulated/0/Movies/vacation.mp4"),
            "video/mp4"
        )
        val localAction = DeepLinkParser.parseIntent(localFileIntent) as ParsedDeepLinkAction.PlayMedia
        assertFalse(localAction.items.first().isStream)
        assertEquals("vacation.mp4", localAction.items.first().title)

        // 7. Sharing a video URL from a browser via ACTION_SEND text/plain
        val browserShareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Shared Cinema Clip")
            putExtra(Intent.EXTRA_TEXT, "Watch this clip: https://cdn.example.com/videos/cinema.mp4?t=45")
        }
        val sharedAction = DeepLinkParser.parseIntent(browserShareIntent) as ParsedDeepLinkAction.PlayMedia
        assertEquals("https://cdn.example.com/videos/cinema.mp4?t=45", sharedAction.items.first().uri)
        assertEquals(45_000L, sharedAction.items.first().startPositionMs)
        assertEquals("Shared Cinema Clip", sharedAction.items.first().title)

        // 8. Receiving multiple shared video links via ACTION_SEND_MULTIPLE
        val multiIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "video/*"
            putParcelableArrayListExtra(
                Intent.EXTRA_STREAM,
                arrayListOf(
                    Uri.parse("content://media/external/video/media/101"),
                    Uri.parse("content://media/external/video/media/102"),
                    Uri.parse("content://media/external/video/media/103")
                )
            )
        }
        val multiAction = DeepLinkParser.parseIntent(multiIntent) as ParsedDeepLinkAction.PlayMedia
        assertEquals(3, multiAction.items.size)
    }

    @Test
    fun `test scenarios 9, 10, 15, 16 - subtitles, timestamps, invalid links, Telegram exclusion, and nested query parameters`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()

        // 9. External subtitles (.srt, .vtt, .ass) validation & corrupted rejection
        val srtProbe = FakeProbeClient(
            LinkProbeResult.Success("application/x-subrip", "1\n00:00:01,000 --> 00:00:04,000\nHello PrismPlay")
        )
        val subResolver = ExternalLinkResolver(app, srtProbe, Dispatchers.Unconfined)
        val srtParsed = DeepLinkParser.parseIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://cdn.example.com/subs/movie.srt"))
        )
        val srtResolved = subResolver.resolveAction(srtParsed) as ParsedDeepLinkAction.AttachSubtitle
        assertEquals(MimeTypes.APPLICATION_SUBRIP, srtResolved.mimeType)

        val vttParsed = DeepLinkParser.parseIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("prismplay://subtitle?url=https%3A%2F%2Fcdn.example.com%2Fsubs%2Fcaptions.vtt"))
        ) as ParsedDeepLinkAction.AttachSubtitle
        assertEquals(MimeTypes.TEXT_VTT, vttParsed.mimeType)

        val assParsed = DeepLinkParser.parseIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("prismplay://subtitle?url=https%3A%2F%2Fcdn.example.com%2Fsubs%2Fanime.ass"))
        ) as ParsedDeepLinkAction.AttachSubtitle
        assertEquals(MimeTypes.TEXT_SSA, assParsed.mimeType)

        // Corrupted binary subtitle rejected cleanly
        val badSubProbe = FakeProbeClient(LinkProbeResult.Success("application/octet-stream", "PK\u0003\u0004binarygarbage"))
        val badSubRes = ExternalLinkResolver(app, badSubProbe, Dispatchers.Unconfined).resolveAction(srtParsed)
        assertTrue(badSubRes is ParsedDeepLinkAction.Error)

        // 10 & 16. Timestamps + URL-encoded nested query parameters preserved safely
        assertEquals(120_000L, DeepLinkParser.parseTimestampMs("120"))
        assertEquals(135_000L, DeepLinkParser.parseTimestampMs("02:15"))
        assertEquals(3723_000L, DeepLinkParser.parseTimestampMs("1h2m3s"))

        val nestedDeepLink = Uri.parse(
            "prismplay://play?url=https%3A%2F%2Fcdn.example.com%2Fwatch%2Fep1.mp4%3Ftoken%3DSUPERSECRET%26sig%3DXYZ999&t=120&title=Episode+1"
        )
        val nestedAction = DeepLinkParser.parseIntent(Intent(Intent.ACTION_VIEW, nestedDeepLink)) as ParsedDeepLinkAction.PlayMedia
        assertEquals("https://cdn.example.com/watch/ep1.mp4?token=SUPERSECRET&sig=XYZ999", nestedAction.items.first().uri)
        assertEquals(120_000L, nestedAction.items.first().startPositionMs)
        assertEquals("Episode 1", nestedAction.items.first().title)

        // Verified HTTPS App Link mirrors custom scheme
        val appLink = Uri.parse(
            "https://${DeepLinkConfig.APP_LINK_HOST}${DeepLinkConfig.APP_LINK_PATH_PREFIX}/play?url=https%3A%2F%2Fcdn.example.com%2Fdemo.mp4&t=90"
        )
        val appLinkAction = DeepLinkParser.parseIntent(Intent(Intent.ACTION_VIEW, appLink)) as ParsedDeepLinkAction.PlayMedia
        assertEquals("https://cdn.example.com/demo.mp4", appLinkAction.items.first().uri)
        assertEquals(90_000L, appLinkAction.items.first().startPositionMs)

        // 15. Invalid, dangerous, private-file, and Telegram links rejected cleanly without leaking tokens
        val jsErr = DeepLinkParser.parseIntent(Intent(Intent.ACTION_VIEW, Uri.parse("prismplay://play?url=javascript:alert(1)")))
        assertTrue(jsErr is ParsedDeepLinkAction.Error)

        val tgErr = DeepLinkParser.parseIntent(Intent(Intent.ACTION_VIEW, Uri.parse("prismplay://play?url=https%3A%2F%2Ft.me%2Fsomechannel%2F123")))
        assertTrue(tgErr is ParsedDeepLinkAction.Error)

        val privateFileErr = DeepLinkParser.parseIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("file:///data/data/com.aistudio.apexplayer.vqxlyt/databases/app.db"))
        )
        assertTrue(privateFileErr is ParsedDeepLinkAction.Error)

        val missingUrlErr = DeepLinkParser.parseIntent(Intent(Intent.ACTION_VIEW, Uri.parse("prismplay://play")))
        assertTrue(missingUrlErr is ParsedDeepLinkAction.Error)

        // Auth-required (HTTP 401/403) error omits raw token in sanitizedTarget
        val authProbe = FakeProbeClient(LinkProbeResult.HttpFailure(403, "This media link requires authentication or has expired (HTTP 403)."))
        val secretM3u8 = DeepLinkParser.parseIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse("https://cdn.example.com/live/master.m3u8?token=TOPSECRETTOKEN"))
        )
        val authErr = ExternalLinkResolver(app, authProbe, Dispatchers.Unconfined).resolveAction(secretM3u8) as ParsedDeepLinkAction.Error
        assertFalse(authErr.sanitizedTarget.orEmpty().contains("TOPSECRETTOKEN"))
        assertTrue(authErr.sanitizedTarget.orEmpty().contains("[REDACTED]"))
    }

    @Test
    fun `test scenarios 11, 12, 13, 14, 17, 18, 19 - ViewModel lifecycle, active playback choice, queue, history, settings, network retry, deduplication, and PiP`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).declareActionUnbindable("androidx.media3.session.MediaSessionService")
        val vm = PlayerViewModel(app)
        val probeClient = FakeProbeClient()
        vm.externalLinkResolver = ExternalLinkResolver(app, probeClient, Dispatchers.Unconfined)

        try {
            // 13. Custom navigation routes: history & settings
            vm.handleExternalIntent(Intent(Intent.ACTION_VIEW, Uri.parse("prismplay://history")))
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(AppDestination.PLAYLISTS, vm.currentDestination.value)
            assertEquals(2, vm.vaultTabRequest.value)

            vm.handleExternalIntent(Intent(Intent.ACTION_VIEW, Uri.parse("prismplay://settings")))
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(AppDestination.SETTINGS, vm.currentDestination.value)

            // 11. Cold launch / idle player receives direct MP4 -> opens PLAYER immediately at timestamp
            val firstIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("prismplay://play?url=https%3A%2F%2Fcdn.example.com%2Fmovie1.mp4&t=75&title=Movie+One")
            )
            vm.handleExternalIntent(firstIntent)
            val deadline = System.currentTimeMillis() + 5_000L
            while (vm.playerState.value.uri != "https://cdn.example.com/movie1.mp4" && System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                Thread.sleep(20)
            }
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(AppDestination.PLAYER, vm.currentDestination.value)
            assertEquals("https://cdn.example.com/movie1.mp4", vm.playerState.value.uri)
            assertEquals(75_000L, vm.playerState.value.currentPositionMs)

            // 18. Duplicate intent prevention (exact same intent within window or marked handled)
            assertTrue(firstIntent.getBooleanExtra(DeepLinkConfig.EXTRA_INTENT_HANDLED, false))
            val dupIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("prismplay://play?url=https%3A%2F%2Fcdn.example.com%2Fmovie1.mp4&t=75&title=Movie+One")
            )
            vm.handleExternalIntent(dupIntent)
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertTrue(vm.deepLinkEvent.value is DeepLinkUiEvent.Idle)

            // Also verify IntentDeduplicator blocks duplicates inside window and allows after window expires
            var fakeClock = 10_000L
            val dedup = IntentDeduplicator(windowMs = 2_000L, clockMs = { fakeClock })
            assertTrue(dedup.shouldProcess("fp-1"))
            assertFalse(dedup.shouldProcess("fp-1"))
            fakeClock += 3_000L
            assertTrue(dedup.shouldProcess("fp-1"))

            // FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY must be ignored
            val historyFlagIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://cdn.example.com/old.mp4")).apply {
                addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
            }
            assertEquals(ParsedDeepLinkAction.Ignored, DeepLinkParser.parseIntent(historyFlagIntent))

            // 14 & 19. While another video is actively playing (and even in-app PiP), incoming video prompts Play Now vs Add to Queue
            vm.enterInAppPip()
            assertTrue(vm.isInAppPip.value)

            val secondIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("prismplay://play?url=https%3A%2F%2Fcdn.example.com%2Fmovie2.mp4&title=Movie+Two")
            )
            vm.handleExternalIntent(secondIntent)
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val choiceEvent = vm.deepLinkEvent.value
            assertTrue("Expected ConfirmPlaybackOrQueue while PiP active, got $choiceEvent", choiceEvent is DeepLinkUiEvent.ConfirmPlaybackOrQueue)

            // User chooses Add to Queue -> preserves PiP & continuous playback of Movie One while queueing Movie Two!
            vm.enqueueIncomingMedia((choiceEvent as DeepLinkUiEvent.ConfirmPlaybackOrQueue).items)
            assertTrue(vm.isInAppPip.value)
            assertEquals("https://cdn.example.com/movie1.mp4", vm.playerState.value.uri)
            assertEquals(2, vm.playbackQueue.value.size)
            assertEquals("https://cdn.example.com/movie2.mp4", vm.playbackQueue.value[1].uri)

            // 12. Background / open app receives prismplay://queue?url=... -> directly appends to queue without interrupting playback
            val queueIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("prismplay://queue?url=https%3A%2F%2Fcdn.example.com%2Fmovie3.mkv&title=Movie+Three")
            )
            vm.handleExternalIntent(queueIntent)
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(3, vm.playbackQueue.value.size)
            assertEquals("https://cdn.example.com/movie3.mkv", vm.playbackQueue.value[2].uri)
            assertEquals("https://cdn.example.com/movie1.mp4", vm.playerState.value.uri)

            // 17. Network interruption during M3U8 link resolution -> retryable ErrorDialog -> retry succeeds
            probeClient.response = LinkProbeResult.NetworkFailure("Connection timed out")
            val m3u8Intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://live.example.com/interrupted/master.m3u8"))
            vm.handleExternalIntent(m3u8Intent)
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val errEvent = vm.deepLinkEvent.value
            assertTrue("Expected ErrorDialog on network interruption, got $errEvent", errEvent is DeepLinkUiEvent.ErrorDialog)
            assertTrue((errEvent as DeepLinkUiEvent.ErrorDialog).canRetry)

            // Restore network and tap Retry -> resolves cleanly!
            probeClient.response = LinkProbeResult.Success("application/vnd.apple.mpegurl", "#EXTM3U\n#EXT-X-TARGETDURATION:6\nseg1.ts")
            vm.retryLastDeepLink()
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            assertTrue(vm.deepLinkEvent.value is DeepLinkUiEvent.ConfirmPlaybackOrQueue)
            vm.dismissDeepLinkEvent()

            // Verify external subtitle attaches directly to active video without losing playback
            probeClient.response = LinkProbeResult.Success("application/x-subrip", "1\n00:00:01,000 --> 00:00:03,000\nLine 1")
            val subIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://cdn.example.com/subs/en.srt"))
            vm.handleExternalIntent(subIntent)
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            val subEvent = vm.deepLinkEvent.value
            assertTrue(subEvent is DeepLinkUiEvent.ConfirmSubtitleAttach)
            assertNotNull((subEvent as DeepLinkUiEvent.ConfirmSubtitleAttach).activeVideoTitle)
            vm.confirmAttachExternalSubtitle(subEvent.uri, subEvent.displayName, subEvent.mimeType)
            assertEquals(AppDestination.PLAYER, vm.currentDestination.value)

            // Verify assetlinks.json reference file exists in repo
            assertTrue(File("docs/assetlinks.json").exists() || File("../docs/assetlinks.json").exists())
        } finally {
            vm.playerManager.release()
            vm.updateManager.shutdown()
        }
    }

    @Test
    fun `test App Links assetlinks json schema, Pages hidden-file config, manifest autoVerify, and case-insensitive routes`() {
        fun resolveRepoFile(relativePath: String): File {
            val direct = File(relativePath)
            return if (direct.exists()) direct else File("..", relativePath)
        }

        val wellKnownFile = resolveRepoFile("docs/.well-known/assetlinks.json")
        val legacyDocsFile = resolveRepoFile("docs/assetlinks.json")
        val noJekyllFile = resolveRepoFile("docs/.nojekyll")
        val jekyllConfigFile = resolveRepoFile("docs/_config.yml")
        val cfHeadersFile = resolveRepoFile("docs/_headers")
        val cfIndexFile = resolveRepoFile("docs/index.html")
        val wranglerFile = resolveRepoFile("wrangler.jsonc")
        val manifestFile = resolveRepoFile("app/src/main/AndroidManifest.xml")

        assertTrue("docs/.well-known/assetlinks.json must exist", wellKnownFile.exists())
        assertTrue("docs/assetlinks.json must exist", legacyDocsFile.exists())
        assertTrue("docs/.nojekyll must exist so static hosts include .well-known", noJekyllFile.exists())
        assertTrue("docs/_config.yml must exist", jekyllConfigFile.exists())
        assertTrue(jekyllConfigFile.readText().contains(".well-known"))
        assertTrue("docs/_headers must exist for Cloudflare Content-Type", cfHeadersFile.exists())
        assertTrue(cfHeadersFile.readText().contains("/.well-known/assetlinks.json"))
        assertTrue(cfHeadersFile.readText().contains("application/json"))
        assertTrue("docs/index.html must exist for Cloudflare root", cfIndexFile.exists())
        val prismPlayOpenFallback = resolveRepoFile("docs/prismplay/open/index.html")
        val workerEntry = resolveRepoFile("worker/index.js")
        assertTrue("docs/prismplay/open/index.html must exist for static fallback", prismPlayOpenFallback.exists())
        assertTrue("worker/index.js must exist for Cloudflare Worker routing", workerEntry.exists())
        assertTrue("wrangler.jsonc must exist in repository root", wranglerFile.exists())
        val wranglerJson = org.json.JSONObject(wranglerFile.readText())
        assertEquals("prismplay", wranglerJson.getString("name"))
        assertEquals("worker/index.js", wranglerJson.getString("main"))
        assertEquals("2026-12-09", wranglerJson.getString("compatibility_date"))
        val assetsObj = wranglerJson.getJSONObject("assets")
        assertEquals("./docs", assetsObj.getString("directory"))
        assertEquals("ASSETS", assetsObj.getString("binding"))
        assertTrue(assetsObj.getBoolean("run_worker_first"))

        val sha256Pattern = Regex("^([0-9A-F]{2}:){31}[0-9A-F]{2}$")
        listOf(wellKnownFile, legacyDocsFile).forEach { file ->
            val root = org.json.JSONArray(file.readText())
            assertTrue("assetlinks.json must contain at least one statement", root.length() >= 1)
            val statement = root.getJSONObject(0)
            val relations = statement.getJSONArray("relation")
            val relationList = (0 until relations.length()).map { relations.getString(it) }
            assertTrue(relationList.contains("delegate_permission/common.handle_all_urls"))

            val target = statement.getJSONObject("target")
            assertEquals("android_app", target.getString("namespace"))
            assertEquals("com.aistudio.apexplayer.vqxlyt", target.getString("package_name"))

            val fingerprints = target.getJSONArray("sha256_cert_fingerprints")
            assertTrue("Must contain at least one real SHA-256 fingerprint", fingerprints.length() >= 1)
            for (i in 0 until fingerprints.length()) {
                val fp = fingerprints.getString(i)
                assertFalse("Placeholder fingerprint must not exist", fp.contains("REPLACE_"))
                assertTrue("Invalid SHA-256 fingerprint format: $fp", sha256Pattern.matches(fp))
            }
        }

        // Verify AndroidManifest.xml declares android:autoVerify="true" for prismplay.arctixapis.workers.dev
        assertTrue(manifestFile.exists())
        val manifestText = manifestFile.readText()
        assertTrue(manifestText.contains("""android:autoVerify="true""""))
        assertTrue(manifestText.contains("""android:host="prismplay.arctixapis.workers.dev""""))
        assertTrue(manifestText.contains("""android:pathPrefix="/open""""))
        assertTrue(manifestText.contains("""android:pathPrefix="/PrismPlay/open""""))
        assertTrue(manifestText.contains("""android:pathPrefix="/prismplay/open""""))
        assertFalse("Legacy Player-2 prefix must be removed from manifest", manifestText.contains("Player-2", ignoreCase = true))
        assertFalse("Obsolete github.io host must be removed from manifest", manifestText.contains("arctixgh.github.io"))
        assertTrue(manifestText.contains("""android:scheme="prismplay""""))
        assertFalse(manifestText.contains("""android:scheme="tg""""))

        // Verify generated HTTPS App Link URL uses verified Cloudflare hostname and /open prefix
        assertEquals(
            "https://prismplay.arctixapis.workers.dev/open/play?url=https%3A%2F%2Fcdn.example.com%2Fclip.mp4&t=45",
            DeepLinkConfig.buildAppLinkUrl("play", "url=https%3A%2F%2Fcdn.example.com%2Fclip.mp4&t=45")
        )
        assertEquals(
            "https://prismplay.arctixapis.workers.dev/.well-known/assetlinks.json",
            DeepLinkConfig.ASSET_LINKS_URL
        )

        // Verify canonical /open/play, /prismplay/open/stream, and /PrismPlay/open/queue App Link routes
        val canonicalAppLink = DeepLinkParser.parseIntent(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://prismplay.arctixapis.workers.dev/open/play?url=https%3A%2F%2Fcdn.example.com%2Fclip.mp4&t=45&title=Cloud+Clip")
            )
        ) as ParsedDeepLinkAction.PlayMedia
        assertEquals("https://cdn.example.com/clip.mp4", canonicalAppLink.items.first().uri)
        assertEquals(45_000L, canonicalAppLink.items.first().startPositionMs)
        assertEquals("Cloud Clip", canonicalAppLink.items.first().title)

        val prismPlayRepoAppLink = DeepLinkParser.parseIntent(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://prismplay.arctixapis.workers.dev/prismplay/open/stream?url=https%3A%2F%2Fcdn.example.com%2Flive.m3u8")
            )
        ) as ParsedDeepLinkAction.PlayMedia
        assertEquals("https://cdn.example.com/live.m3u8", prismPlayRepoAppLink.items.first().uri)

        val prismPlayQueueAppLink = DeepLinkParser.parseIntent(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://prismplay.arctixapis.workers.dev/PrismPlay/open/queue?url=https%3A%2F%2Fcdn.example.com%2Fclip2.mkv")
            )
        ) as ParsedDeepLinkAction.PlayMedia
        assertTrue(prismPlayQueueAppLink.queueOnly)
        assertEquals("https://cdn.example.com/clip2.mkv", prismPlayQueueAppLink.items.first().uri)
    }
}
