package com.prismplay

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.prismplay.ui.viewmodel.PlayerViewModel
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.isAudioMediaRef
import com.prismplay.data.preferences.DEFAULT_NAV_ORDER
import com.prismplay.data.preferences.NavigationPosition
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.StreamBufferMode
import com.prismplay.data.preferences.StreamingQualityLimit
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import com.prismplay.diagnostics.PlaybackDiagnosticSnapshot
import com.prismplay.diagnostics.UriSanitizer
import com.prismplay.player.ApexPlayerManager
import com.prismplay.player.AspectRatioMode
import com.prismplay.player.PlayerUiState
import com.prismplay.player.PrismPlaybackService
import com.prismplay.player.PrismQueueNavigator
import com.prismplay.player.PrismSessionPlayer
import com.prismplay.player.SafeBufferPolicy
import com.prismplay.player.formatAudioCodecLabel
import com.prismplay.player.formatChannelLayout
import com.prismplay.player.formatDuration
import com.prismplay.ui.theme.AppThemeMode
import com.prismplay.ui.theme.SubtitleFontOption
import com.prismplay.ui.theme.resolveSubtitleTypeface
import com.prismplay.ui.viewmodel.AppDestination
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("PrismPlay", appName)
    }

    @Test
    fun `test format duration`() {
        assertEquals("00:00", formatDuration(0L))
        assertEquals("01:05", formatDuration(65000L))
        assertEquals("01:02:03", formatDuration((3600 + 120 + 3) * 1000L))
    }

    @Test
    fun `test media item model`() {
        val item = MediaItemModel(
            uri = "https://example.com/stream.m3u8",
            title = "Sample HLS",
            durationMs = 120000L,
            isStream = true,
            format = "HLS"
        )
        assertEquals("HLS", item.format)
        assertEquals(true, item.isStream)
    }

    @Test
    fun `test swappable navigation settings defaults`() {
        val defaults = PlayerSettings()
        assertEquals(NavigationStyle.FLOATING_PILL, defaults.navStyle)
        assertEquals(NavigationPosition.BOTTOM, defaults.navPosition)
        assertTrue(defaults.navShowLabels)
        assertTrue(defaults.videoUnderNotch)
        assertEquals("BEST_FIT", defaults.defaultAspectRatio)
        assertEquals(AppThemeMode.SYSTEM, defaults.themeMode)
        assertEquals(StreamBufferMode.BALANCED, defaults.streamBufferMode)
        assertEquals(SubtitleFontOption.ARCHIVO_BLACK.id, defaults.subtitleFont)
        assertEquals(listOf("HOME", "DISCOVER", "LIBRARY", "PLAYLISTS", "ONLINE", "IPTV"), DEFAULT_NAV_ORDER)
        assertEquals(18, NavigationStyle.entries.size)
        assertEquals(14, com.prismplay.data.preferences.SwipeScreenStyle.entries.size)
        assertEquals(com.prismplay.data.preferences.SwipeScreenStyle.DEPTH_ZOOM, defaults.swipeScreenStyle)
        NavigationStyle.entries.forEach { style ->
            assertTrue(com.prismplay.ui.components.prismNavClearance(style, false, true).value >= 56f)
        }
    }

    @Test
    fun `test theme modes, bold subtitle fonts and default thumbnail resource`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(listOf("System", "Dark", "Light"), AppThemeMode.entries.map { it.label })

        val allThemes = com.prismplay.ui.theme.PrismColorTheme.all
        assertEquals(55, allThemes.size)
        assertEquals(55, allThemes.map { it.id }.distinct().size)
        assertEquals(55, allThemes.map { it.label }.distinct().size)

        val darkAmoled = com.prismplay.ui.theme.PrismColorTheme.byCategory(com.prismplay.ui.theme.ThemeCategory.DARK_AMOLED)
        val deepSoftDark = com.prismplay.ui.theme.PrismColorTheme.byCategory(com.prismplay.ui.theme.ThemeCategory.DEEP_SOFT_DARK)
        val lightSoftLight = com.prismplay.ui.theme.PrismColorTheme.byCategory(com.prismplay.ui.theme.ThemeCategory.LIGHT_SOFT_LIGHT)
        assertEquals(18, darkAmoled.size)
        assertEquals(22, deepSoftDark.size)
        assertEquals(15, lightSoftLight.size)

        assertTrue(darkAmoled.all { it.palette.isDark })
        assertTrue(deepSoftDark.all { it.palette.isDark })
        assertTrue(lightSoftLight.all { !it.palette.isDark })

        // Verify unique visual identity across all 55 themes (no duplicate background+accent pairs)
        assertEquals(55, allThemes.map { it.palette.background to it.palette.accent }.distinct().size)

        assertEquals(com.prismplay.ui.theme.PrismColorTheme.PrismPlayBrand, allThemes.first())
        assertEquals(com.prismplay.ui.theme.PrismColorTheme.PrismPlayBrand, com.prismplay.ui.theme.PrismColorTheme.fromId("PRISM_BRAND"))
        assertEquals(com.prismplay.ui.theme.PrismColorTheme.PrismPlayBrand, com.prismplay.ui.theme.PrismColorTheme.fromId("prismplay"))
        assertEquals(androidx.compose.ui.graphics.Color(0xFF08101D), com.prismplay.ui.theme.PrismColorTheme.PrismPlayBrand.palette.background)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF00C8E8), com.prismplay.ui.theme.PrismColorTheme.PrismPlayBrand.palette.accent)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF7655E8), com.prismplay.ui.theme.PrismColorTheme.PrismPlayBrand.palette.secondaryAccent)

        assertEquals(com.prismplay.ui.theme.PrismColorTheme.AmoledMidnight, com.prismplay.ui.theme.PrismColorTheme.default)
        assertEquals(com.prismplay.ui.theme.PrismColorTheme.ClassicDark, com.prismplay.ui.theme.PrismColorTheme.fromId("CLASSIC_DARK"))
        assertEquals(com.prismplay.ui.theme.PrismColorTheme.ClassicDark, com.prismplay.ui.theme.PrismColorTheme.fromId("dark"))
        assertTrue(com.prismplay.ui.theme.PrismColorTheme.ClassicDark.palette.isDark)
        allThemes.forEach { theme ->
            assertEquals(theme, com.prismplay.ui.theme.PrismColorTheme.fromId(theme.id))
            assertNotNull(theme.palette)
        }
        assertEquals(
            com.prismplay.ui.theme.PrismColorTheme.MinimalWhite,
            com.prismplay.ui.theme.PrismColorTheme.fromId("MINIMAL_LIGHT")
        )
        assertEquals(
            com.prismplay.ui.theme.PrismColorTheme.Nord,
            com.prismplay.ui.theme.PrismColorTheme.fromId("nord")
        )
        assertEquals(
            com.prismplay.ui.theme.PrismColorTheme.Dracula,
            com.prismplay.ui.theme.PrismColorTheme.fromId("dracula")
        )
        assertEquals(
            com.prismplay.ui.theme.PrismColorTheme.GruvboxDark,
            com.prismplay.ui.theme.PrismColorTheme.fromId("gruvbox")
        )
        assertEquals(
            com.prismplay.ui.theme.PrismColorTheme.CatppuccinMocha,
            com.prismplay.ui.theme.PrismColorTheme.fromId("catppuccin")
        )
        assertEquals(
            com.prismplay.ui.theme.PrismColorTheme.CatppuccinLatte,
            com.prismplay.ui.theme.PrismColorTheme.fromId("latte")
        )
        assertEquals(
            com.prismplay.ui.theme.PrismColorTheme.TokyoNight,
            com.prismplay.ui.theme.PrismColorTheme.fromId("tokyonight")
        )
        assertEquals(
            com.prismplay.ui.theme.PrismColorTheme.HighContrast,
            com.prismplay.ui.theme.PrismColorTheme.fromId("contrast")
        )

        assertEquals(
            listOf("Default", "Glassy", "Neo Brutalism"),
            com.prismplay.ui.theme.PrismVisualStyle.entries.map { it.label }
        )
        com.prismplay.ui.theme.PrismVisualStyle.entries.forEach { style ->
            assertEquals(style, com.prismplay.ui.theme.PrismVisualStyle.fromId(style.id))
        }

        assertTrue(SubtitleFontOption.entries.size >= 18)
        SubtitleFontOption.entries.forEach { option ->
            val typeface = resolveSubtitleTypeface(context, option.id)
            val normalTypeface = resolveSubtitleTypeface(context, option.id, isBold = false)
            val boldTypeface = resolveSubtitleTypeface(context, option.id, isBold = true)
            assertNotNull(typeface)
            assertNotNull(normalTypeface)
            assertNotNull(boldTypeface)
            assertEquals(option, SubtitleFontOption.fromId(option.id))
        }
        assertNotNull(context.getDrawable(R.drawable.img_default_video_thumb_1796633410732))
    }

    @Test
    fun `test aspect ratio modes`() {
        assertEquals(
            listOf("Best Fit", "Fit Screen", "Fill", "16:9", "4:3", "Center"),
            AspectRatioMode.entries.map { it.label }
        )
    }

    @Test
    fun `test audio media item model`() {
        val audio = MediaItemModel(
            uri = "content://media/external/audio/media/42",
            title = "Lossless Track.flac",
            durationMs = 245000L,
            isStream = false,
            isAudio = true,
            format = "FLAC"
        )
        assertTrue(audio.isAudio)
        assertEquals("FLAC", audio.format)
    }

    @Test
    fun `test eac3 codec labels and ffmpeg audio renderer bundled`() {
        assertEquals("E-AC-3", formatAudioCodecLabel("audio/eac3"))
        assertEquals("E-AC-3 JOC", formatAudioCodecLabel("audio/eac3-joc"))
        assertEquals("AC-3", formatAudioCodecLabel("audio/ac3"))
        assertEquals("5.1", formatChannelLayout(6))
        assertEquals("7.1", formatChannelLayout(8))

        val rendererClass = Class.forName("androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer")
        assertNotNull(rendererClass)
    }

    @Test
    fun `test night mode adjusts night brightness independently of system brightness`() {
        val initialState = PlayerUiState()
        assertFalse(initialState.isNightMode)
        assertEquals(0.38f, initialState.nightModeBrightness, 0.001f)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            manager.setBrightnessPercent(0.8f)
            assertEquals(0.8f, manager.uiState.value.brightnessPercent, 0.001f)

            manager.toggleNightMode()
            assertTrue(manager.uiState.value.isNightMode)

            manager.setBrightnessPercent(0.22f)
            assertEquals(0.22f, manager.uiState.value.nightModeBrightness, 0.001f)
            assertEquals(0.8f, manager.uiState.value.brightnessPercent, 0.001f)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test version metadata updated and audio booster clamps up to 200`() {
        assertTrue(BuildConfig.VERSION_CODE >= 186)
        assertEquals("4.27.0", BuildConfig.VERSION_NAME)
        assertEquals("4K UHD", com.prismplay.ui.screens.extractChannelQualityBadge("Cinema 4K Live"))
        assertEquals("FHD", com.prismplay.ui.screens.extractChannelQualityBadge("Sports 1080p Stream"))
        assertEquals("HD", com.prismplay.ui.screens.extractChannelQualityBadge("World News HD"))

        val initial = PlayerUiState()
        assertEquals(100, initial.audioBoostPercent)
        assertEquals("", initial.currentSubtitleText)

        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNotNull(context.getDrawable(R.drawable.ic_pip_play))
        assertNotNull(context.getDrawable(R.drawable.ic_pip_pause))
        assertNotNull(context.getDrawable(R.drawable.ic_pip_headphones))
        assertNotNull(context.getDrawable(R.drawable.ic_notification_close))
        assertEquals("Close", context.getString(R.string.notification_action_close))
        val manager = ApexPlayerManager(context)
        try {
            manager.setAudioBoostPercent(175)
            assertEquals(175, manager.uiState.value.audioBoostPercent)

            manager.setAudioBoostPercent(260)
            assertEquals(200, manager.uiState.value.audioBoostPercent)

            manager.setAudioBoostPercent(50)
            assertEquals(100, manager.uiState.value.audioBoostPercent)

            manager.setVolumePercent(1.65f)
            assertEquals(165, manager.uiState.value.audioBoostPercent)
            assertEquals(1.0f, manager.uiState.value.volumePercent, 0.001f)

            manager.setVolumePercent(2.4f)
            assertEquals(200, manager.uiState.value.audioBoostPercent)

            manager.setVolumePercent(0.5f)
            assertEquals(100, manager.uiState.value.audioBoostPercent)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test play pause optimistic feedback and debounce`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            var fakeTime = 1000L
            manager.elapsedRealtimeMsProvider = { fakeTime }

            assertFalse(manager.uiState.value.isPlaying)
            manager.play()
            assertTrue(manager.uiState.value.isPlaying)

            manager.pause()
            assertFalse(manager.uiState.value.isPlaying)

            // First toggle at 1000ms triggers play
            manager.togglePlayPause()
            assertTrue(manager.uiState.value.isPlaying)

            // Rapid second toggle within 50ms is debounced (ignored)
            fakeTime += 50L
            manager.togglePlayPause()
            assertTrue(manager.uiState.value.isPlaying)

            // Toggle after 150ms proceeds to pause
            fakeTime += 150L
            manager.togglePlayPause()
            assertFalse(manager.uiState.value.isPlaying)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test online seek position not clamped to zero and low internet buffer mode`() {
        assertTrue(StreamBufferMode.LOW_INTERNET.minBufferMs >= 30_000)
        assertTrue(StreamBufferMode.LOW_INTERNET.maxBufferMs >= 100_000)
        assertEquals(480, StreamBufferMode.LOW_INTERNET.maxAutoHeight)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            // Seeking before ExoPlayer reports duration must preserve requested position instead of clamping to 1ms
            manager.seekTo(125_000L)
            assertEquals(125_000L, manager.uiState.value.currentPositionMs)

            manager.seekBy(15_000L)
            assertEquals(140_000L, manager.uiState.value.currentPositionMs)

            manager.setStreamBufferMode(StreamBufferMode.LOW_INTERNET)
            assertEquals(140_000L, manager.uiState.value.currentPositionMs)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test pip only activates when actively playing video inside player destination`() {
        val activeVideoPlaying = PlayerUiState(
            uri = "content://media/external/video/media/99",
            title = "Cinema.mp4",
            isPlaying = true,
            isAudioOnlyMode = false,
            hasVideoTrack = true
        )
        assertTrue(isPiPAutoEnterEligible(AppDestination.PLAYER, activeVideoPlaying))
        assertTrue(canEnterPiPManually(AppDestination.PLAYER, activeVideoPlaying))

        // Leaving Player to Home/Library/Settings without in-app PiP must NEVER auto-enter PiP
        assertFalse(isPiPAutoEnterEligible(AppDestination.HOME, activeVideoPlaying, isInAppPip = false))
        assertFalse(isPiPAutoEnterEligible(AppDestination.LIBRARY, activeVideoPlaying, isInAppPip = false))
        assertFalse(canEnterPiPManually(AppDestination.HOME, activeVideoPlaying, isInAppPip = false))

        // When in-app PiP is active, auto-enter and manual PiP are enabled across Home/Library destinations
        assertTrue(isPiPAutoEnterEligible(AppDestination.HOME, activeVideoPlaying, isInAppPip = true))
        assertTrue(canEnterPiPManually(AppDestination.HOME, activeVideoPlaying, isInAppPip = true))

        // Blank URI or audio-only playback must NEVER auto-enter PiP
        assertFalse(isPiPAutoEnterEligible(AppDestination.PLAYER, PlayerUiState()))
        assertFalse(isPiPAutoEnterEligible(AppDestination.PLAYER, activeVideoPlaying.copy(isAudioOnlyMode = true)))
        assertFalse(isPiPAutoEnterEligible(AppDestination.PLAYER, activeVideoPlaying.copy(hasVideoTrack = false, uri = "content://media/external/audio/media/1", title = "song.mp3")))
    }

    @Test
    fun `test audio classification and playback notification service registered`() {
        assertTrue(isAudioMediaRef("content://media/external/audio/media/12", "Track"))
        assertTrue(isAudioMediaRef("file:///storage/emulated/0/Music/song.flac", "song.flac"))
        assertFalse(isAudioMediaRef("file:///storage/emulated/0/Movies/film.mkv", "film.mkv"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNotNull(context.getDrawable(R.drawable.ic_stat_prism_play))
        assertEquals("Media Playback", context.getString(R.string.notification_channel_playback))
        assertNotNull(PrismPlaybackService::class.java)
    }

    @Test
    fun `test uri sanitizer strips credentials tokens and detects streaming protocols`() {
        val raw = "https://cdn.example.com/live/master.m3u8?token=SECRET123&auth=XYZ&quality=480p"
        val sanitized = UriSanitizer.sanitizeUrl(raw)
        assertFalse(sanitized.contains("SECRET123"))
        assertFalse(sanitized.contains("XYZ"))
        assertTrue(sanitized.contains("token=[REDACTED]"))
        assertTrue(sanitized.contains("auth=[REDACTED]"))
        assertTrue(sanitized.contains("quality=<present>"))

        assertEquals("HLS", UriSanitizer.detectProtocol("https://cdn.example.com/a/master.m3u8?token=1"))
        assertEquals("DASH", UriSanitizer.detectProtocol("https://cdn.example.com/a/manifest.mpd"))
        assertEquals("Progressive HTTP", UriSanitizer.detectProtocol("https://cdn.example.com/video.mp4"))
        assertEquals("Local Content", UriSanitizer.detectProtocol("content://media/external/video/media/9"))

        val headerSummary = UriSanitizer.summarizeHeaderNames(
            mapOf("Authorization" to "Bearer secret", "User-Agent" to "PrismPlay")
        )
        assertFalse(headerSummary.contains("Bearer secret"))
        assertTrue(headerSummary.contains("Authorization([REDACTED])"))
        assertTrue(headerSummary.contains("User-Agent"))
    }

    @Test
    fun `test safe buffer policy bounds memory and enforces 480p cap`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val lowNetCfg = SafeBufferPolicy.resolve(context, StreamBufferMode.LOW_INTERNET)
        assertTrue(lowNetCfg.targetBufferBytes in (16 * 1024 * 1024)..(36 * 1024 * 1024))
        assertTrue(lowNetCfg.maxBufferMs <= 100_000)

        val (capH, capBps) = SafeBufferPolicy.resolveEffectiveAdaptiveConstraints(
            mode = StreamBufferMode.BALANCED,
            qualityLimit = StreamingQualityLimit.CAP_480P,
            forceSafe480pStepDown = false
        )
        assertEquals(480, capH)
        assertEquals(1_200_000, capBps)

        val manager = ApexPlayerManager(context)
        try {
            manager.setStreamingQualityLimit(StreamingQualityLimit.CAP_480P)
            assertEquals(480, manager.trackSelector.parameters.maxVideoHeight)

            manager.setStreamingQualityLimit(StreamingQualityLimit.CAP_720P)
            assertEquals(720, manager.trackSelector.parameters.maxVideoHeight)

            // Low internet mode still keeps 480p cap even if limit is 720p
            manager.setStreamBufferMode(StreamBufferMode.LOW_INTERNET)
            assertEquals(480, manager.trackSelector.parameters.maxVideoHeight)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test app logger crash capture export and clear all`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppLogger.init(context)
        AppLogger.clearAll()

        AppLogger.updatePlaybackSnapshot(
            PlaybackDiagnosticSnapshot(
                sanitizedUri = "https://cdn.example.com/video.m3u8?token=[REDACTED]",
                mediaTitle = "Test Stream",
                protocol = "HLS",
                isStream = true,
                isPlaying = true,
                positionMs = 42_000L,
                durationMs = 120_000L,
                bufferMode = "LOW_INTERNET",
                qualityLimit = "CAP_480P",
                lastError = "Sample warning"
            )
        )
        AppLogger.warn(LogCategory.NETWORK, "TestNet", "Transient timeout")

        val report = AppLogger.captureUncaughtCrashSync(
            Thread.currentThread(),
            IllegalStateException("Simulated stream crash")
        )
        assertEquals("java.lang.IllegalStateException", report.exceptionType)
        assertEquals("HLS", report.streamingProtocol)
        assertTrue(report.lastPlaybackState.contains("Test Stream"))
        assertTrue(AppLogger.crashReports.value.isNotEmpty())

        val txt = AppLogger.buildDiagnosticReportText()
        assertTrue(txt.contains("PrismPlay Diagnostic Report"))
        assertTrue(txt.contains("IllegalStateException"))

        val json = AppLogger.buildDiagnosticReportJson()
        assertTrue(json.contains("\"crashReports\""))
        assertTrue(json.contains("\"streamingProtocol\": \"HLS\""))

        AppLogger.clearAll()
        assertTrue(AppLogger.logs.value.isEmpty())
        assertTrue(AppLogger.crashReports.value.isEmpty())
    }

    @Test
    fun `test media3 session forwarding player exposes next and prev queue commands`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            var hasNext = true
            var hasPrev = false
            var nextCalls = 0
            var prevCalls = 0

            val sessionPlayer = PrismSessionPlayer(manager.player) {
                object : PrismQueueNavigator {
                    override fun hasNextMediaItem(): Boolean = hasNext
                    override fun hasPreviousMediaItem(): Boolean = hasPrev
                    override fun seekToNextMediaItem() { nextCalls++ }
                    override fun seekToPreviousMediaItem() { prevCalls++ }
                }
            }

            assertTrue(sessionPlayer.isCommandAvailable(androidx.media3.common.Player.COMMAND_PLAY_PAUSE))
            assertTrue(sessionPlayer.isCommandAvailable(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT))
            assertFalse(sessionPlayer.isCommandAvailable(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS))

            sessionPlayer.seekToNext()
            assertEquals(1, nextCalls)

            hasPrev = true
            assertTrue(sessionPlayer.isCommandAvailable(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS))
            sessionPlayer.seekToPrevious()
            assertEquals(1, prevCalls)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test playback service creates and binds session cleanly without foreground crash`() {
        val controller = org.robolectric.Robolectric.buildService(PrismPlaybackService::class.java)
        val service = controller.create().get()
        try {
            val session = service.getSessions().firstOrNull()
            assertNotNull(session)
            assertEquals(PrismPlaybackService.SESSION_ID, session?.id)
        } finally {
            controller.destroy()
        }
    }

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test
    fun `test media thumbnail provider generates stream poster and immediate artwork bytes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val provider = com.prismplay.player.MediaThumbnailProvider(context)
        val streamUri = "https://example.com/live/master.m3u8?token=xyz"
        val streamBytes = provider.getImmediateArtworkBytes(
            uriString = streamUri,
            title = "Disney Adventure 1080p",
            isStream = true,
            isAudio = false
        )
        val musicBytes = provider.getImmediateArtworkBytes(
            uriString = "content://media/external/audio/media/42",
            title = "Midnight Jazz Session",
            isStream = false,
            isAudio = true
        )
        val musicAltBytes = provider.getImmediateArtworkBytes(
            uriString = "content://media/external/audio/media/99",
            title = "Sunrise Acoustics",
            isStream = false,
            isAudio = true
        )
        val videoBytes = provider.getImmediateArtworkBytes(
            uriString = "content://media/external/video/media/77",
            title = "Cinema Reel 4K",
            isStream = false,
            isAudio = false
        )

        assertNotNull(streamBytes)
        assertNotNull(musicBytes)
        assertNotNull(musicAltBytes)
        assertNotNull(videoBytes)
        assertTrue((streamBytes?.size ?: 0) > 100)
        assertTrue((musicBytes?.size ?: 0) > 100)
        assertTrue((videoBytes?.size ?: 0) > 100)

        assertFalse(streamBytes!!.contentEquals(musicBytes!!))
        assertFalse(musicBytes.contentEquals(videoBytes!!))
        assertFalse(streamBytes.contentEquals(videoBytes))
        assertFalse(musicBytes.contentEquals(musicAltBytes!!))

        val asyncAudioBytes = kotlinx.coroutines.runBlocking {
            provider.fetchArtwork(
                uriString = "content://media/external/audio/media/42",
                title = "Midnight Jazz Session",
                isStream = false,
                isAudio = true
            )
        }
        assertNotNull(asyncAudioBytes)
        assertTrue((asyncAudioBytes?.size ?: 0) > 100)

        val poster = com.prismplay.ui.components.VideoThumbnailLoader.generateStreamFallbackThumbnail(
            title = "Disney Adventure",
            protocol = "HLS"
        )
        assertNotNull(poster)
        assertEquals(480, poster?.width)
        assertEquals(270, poster?.height)
    }

    @Test
    fun `test video thumbnail loader skips playlists segments audio and clamps timestamps safely`() {
        val loader = com.prismplay.ui.components.VideoThumbnailLoader
        assertTrue(loader.shouldSkipRemoteThumbnailExtraction("https://cdn.example.com/live/master.m3u8?token=abc"))
        assertTrue(loader.shouldSkipRemoteThumbnailExtraction("https://cdn.example.com/manifest.mpd"))
        assertTrue(loader.shouldSkipRemoteThumbnailExtraction("https://cdn.example.com/chunk_001.m4s"))
        assertTrue(loader.shouldSkipRemoteThumbnailExtraction("https://cdn.example.com/seg_01.ts"))
        assertTrue(loader.shouldSkipRemoteThumbnailExtraction("https://cdn.example.com/track.mp3"))
        assertTrue(loader.shouldSkipRemoteThumbnailExtraction("https://cdn.example.com/live/channel1"))
        assertFalse(loader.shouldSkipRemoteThumbnailExtraction("https://cdn.example.com/movie.mp4?token=abc"))

        // Short clips stay at 0us; longer clips stay strictly below EOF margin
        assertEquals(0L, loader.resolveSafeFrameTimeUs(0L))
        assertEquals(0L, loader.resolveSafeFrameTimeUs(1_500L))
        assertEquals(750_000L, loader.resolveSafeFrameTimeUs(3_000L))
        assertEquals(4_500_000L, loader.resolveSafeFrameTimeUs(60_000L))
        assertEquals(2_750_000L, loader.clampFrameTimeUs(5_000_000L, 3_000L))
        assertEquals(0L, loader.clampFrameTimeUs(-500L, 3_000L))
    }

    @Test
    fun `test typography strictly uses four canonical font sizes`() {
        val type = com.prismplay.ui.theme.Typography
        val scale = com.prismplay.ui.theme.PrismTypeScale
        val allowedSizes = setOf(scale.Caption, scale.Body, scale.Title, scale.Display)
        assertEquals(4, allowedSizes.size)

        val allStyles = listOf(
            type.displaySmall,
            type.headlineMedium,
            type.headlineSmall,
            type.titleLarge,
            type.titleMedium,
            type.titleSmall,
            type.bodyLarge,
            type.bodyMedium,
            type.bodySmall,
            type.labelLarge,
            type.labelMedium,
            type.labelSmall
        )
        allStyles.forEach { style ->
            assertTrue(
                "Expected fontSize in $allowedSizes but found ${style.fontSize}",
                style.fontSize in allowedSizes
            )
            assertTrue(
                "Expected lineHeight > fontSize for ${style.fontSize}, found ${style.lineHeight}",
                style.lineHeight > style.fontSize
            )
        }

        // Interaction motion durations stay within 100–250ms and collapse to 0ms for reduced motion
        val motion = com.prismplay.ui.theme.PrismMotion
        assertTrue(motion.FastMs in 100..250)
        assertTrue(motion.StandardMs in 100..250)
        assertTrue(motion.EmphasizedMs in 100..250)
        assertEquals(motion.StandardMs, motion.duration(motion.StandardMs, prefersReducedMotion = false))
        assertEquals(0, motion.duration(motion.StandardMs, prefersReducedMotion = true))
    }

    @Test
    fun `test toggling audio-only mode updates notification media metadata and subtitle`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            manager.playMedia(
                uriString = "https://example.com/movie.mp4",
                title = "Cinema Feature"
            )
            val videoMeta = com.prismplay.player.PrismMediaSessionBridge.currentMediaMetadata()
            assertNotNull(videoMeta)
            assertEquals("Cinema Feature", videoMeta?.title?.toString())
            assertEquals("PrismPlay • Network Stream", videoMeta?.artist?.toString())
            assertTrue((videoMeta?.artworkData?.size ?: 0) > 100)

            manager.setAudioOnlyMode(true)
            val audioMeta = com.prismplay.player.PrismMediaSessionBridge.currentMediaMetadata()
            assertEquals("PrismPlay • Network Stream", audioMeta?.artist?.toString())
            assertTrue((audioMeta?.artworkData?.size ?: 0) > 100)

            manager.playMedia(
                uriString = "content://media/external/audio/media/15.mp3",
                title = "Lo-Fi Sunset"
            )
            val localMusicMeta = com.prismplay.player.PrismMediaSessionBridge.currentMediaMetadata()
            assertEquals("PrismPlay • Hi-Res Audio", localMusicMeta?.artist?.toString())
            assertTrue((localMusicMeta?.artworkData?.size ?: 0) > 100)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test onAppForegrounded restores video mode when media is video`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            manager.playMedia(
                uriString = "https://example.com/video.mp4",
                title = "Video Stream"
            )
            // User taps headphone button to enter background audio
            manager.setAudioOnlyMode(true)
            assertTrue(manager.uiState.value.isAudioOnlyMode)

            // User re-opens app / player view -> foreground event must restore video playback
            manager.onAppForegrounded()
            assertFalse(manager.uiState.value.isAudioOnlyMode)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test setAudioOnlyMode false re-enables video track selection from audio-only`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            manager.playMedia(
                uriString = "https://example.com/live/channel.m3u8",
                title = "Nickelodeon Toons LatAm (720p)"
            )
            manager.setAudioOnlyMode(true)
            assertTrue(manager.uiState.value.isAudioOnlyMode)
            assertTrue(
                manager.player.trackSelectionParameters.disabledTrackTypes.contains(
                    androidx.media3.common.C.TRACK_TYPE_VIDEO
                )
            )

            manager.setAudioOnlyMode(false)
            assertFalse(manager.uiState.value.isAudioOnlyMode)
            assertFalse(
                manager.player.trackSelectionParameters.disabledTrackTypes.contains(
                    androidx.media3.common.C.TRACK_TYPE_VIDEO
                )
            )
            assertTrue(manager.uiState.value.hasVideoTrack)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test stopPlaybackAndNotification halts player clears media and updates state`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            manager.playMedia(
                uriString = "https://example.com/video.mp4",
                title = "Video Stream"
            )
            assertTrue(manager.player.mediaItemCount > 0)

            // When PiP is closed via 'X' or drag close, stopPlaybackAndNotification is called
            manager.stopPlaybackAndNotification()
            assertEquals(0, manager.player.mediaItemCount)
            assertFalse(manager.uiState.value.isPlaying)
            assertFalse(manager.uiState.value.isBuffering)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test PiP exit stops playback when dismissed but preserves expand and background audio`() {
        // User closes PiP via 'X' or drag-to-dismiss -> activity moves to CREATED (stopped) even when isFinishing=false
        assertTrue(
            shouldStopPlaybackOnPiPExit(
                isChangingConfigurations = false,
                isFinishing = false,
                isStoppedState = true,
                isSwitchingToBackgroundAudio = false
            )
        )

        // Activity finishing while exiting PiP -> must stop
        assertTrue(
            shouldStopPlaybackOnPiPExit(
                isChangingConfigurations = false,
                isFinishing = true,
                isStoppedState = false,
                isSwitchingToBackgroundAudio = false
            )
        )

        // User taps expand to return to fullscreen -> activity stays STARTED -> keep playing
        assertFalse(
            shouldStopPlaybackOnPiPExit(
                isChangingConfigurations = false,
                isFinishing = false,
                isStoppedState = false,
                isSwitchingToBackgroundAudio = false
            )
        )

        // User explicitly tapped PiP headphone button for Background Audio -> keep playing audio
        assertFalse(
            shouldStopPlaybackOnPiPExit(
                isChangingConfigurations = false,
                isFinishing = false,
                isStoppedState = true,
                isSwitchingToBackgroundAudio = true
            )
        )

        // Configuration change -> never stop
        assertFalse(
            shouldStopPlaybackOnPiPExit(
                isChangingConfigurations = true,
                isFinishing = false,
                isStoppedState = true,
                isSwitchingToBackgroundAudio = false
            )
        )
    }

    @Test
    fun `test media notification thumbnail consistently uses default app icon`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val provider = com.prismplay.player.MediaThumbnailProvider(context)
        val localBytes = provider.getImmediateArtworkBytes(
            uriString = "content://media/external/video/media/42",
            title = "Sample Local Clip",
            isStream = false,
            isAudio = false
        )
        val streamBytes = provider.getImmediateArtworkBytes(
            uriString = "https://example.com/stream.m3u8",
            title = "Live Stream",
            isStream = true,
            isAudio = false
        )
        assertNotNull(localBytes)
        assertNotNull(streamBytes)
        assertTrue((localBytes?.size ?: 0) > 100)
        assertTrue(localBytes.contentEquals(streamBytes))
    }

    @Test
    fun `test KODIPROP ClearKey parsing supports hex kid_key pairs, raw JWK JSON, Base64 JWK, and license URLs`() {
        val m3uContent = """
            #EXTM3U
            #KODIPROP:inputstream.adaptive.license_type=org.w3.clearkey
            #KODIPROP:inputstream.adaptive.license_key=00112233445566778899aabbccddeeff:ffeeddccbbaa99887766554433221100
            #KODIPROP:inputstream.adaptive.stream_headers=User-Agent=KodiDash/1.0&Referer=https://portal.example.com
            #EXTINF:-1 tvg-id="sports.hd" group-title="Sports",Sports Dash 1
            https://cdn.example.com/dash/sports1/manifest.mpd

            #KODIPROP:inputstream.adaptive.license_type=clearkey
            #KODIPROP:inputstream.adaptive.license_key={"keys":[{"kty":"oct","k":"_-7dy7qpmId2ZVRDMhEA","kid":"ABEiM0RVZneImaq7zN3u_w"}],"type":"temporary"}
            #EXTINF:-1 tvg-id="cinema.hd" group-title="Movies",Cinema Dash 2
            https://cdn.example.com/dash/cinema2/stream

            #KODIPROP:inputstream.adaptive.license_type=clearkey
            #KODIPROP:inputstream.adaptive.license_key=https://license.example.com/clearkey?channel=3|Authorization=Bearer%20tok123
            #EXTINF:-1 tvg-id="news.hd" group-title="News",News Dash 3
            https://cdn.example.com/dash/news3.mpd

            #KODIPROP:inputstream.adaptive.license_type=clearkey
            #KODIPROP:inputstream.adaptive.license_key=not_a_valid_key_or_json
            #EXTINF:-1 tvg-id="broken.drm" group-title="Test",Malformed DRM Fallback Channel
            https://cdn.example.com/live/unencrypted.m3u8
        """.trimIndent()

        val result = com.prismplay.iptv.IptvM3uParser.parse(content = m3uContent, playlistId = 7L)
        assertTrue(result is com.prismplay.iptv.IptvM3uParseResult.Success)
        val channels = (result as com.prismplay.iptv.IptvM3uParseResult.Success).channels
        assertEquals(4, channels.size)

        // 1. Hex kid:key pair converted to W3C ClearKey JWK Set JSON + stream_headers preserved
        val ch1 = channels[0]
        assertEquals("Sports Dash 1", ch1.name)
        assertEquals("clearkey", ch1.drmLicenseType)
        assertNotNull(ch1.drmLicenseKey)
        assertTrue(ch1.drmLicenseKey!!.startsWith("{"))
        val jwk1 = org.json.JSONObject(ch1.drmLicenseKey)
        assertEquals("temporary", jwk1.optString("type"))
        val keyObj1 = jwk1.getJSONArray("keys").getJSONObject(0)
        assertEquals("oct", keyObj1.getString("kty"))
        assertEquals("ABEiM0RVZneImaq7zN3u_w", keyObj1.getString("kid"))
        assertEquals("_-7dzLuqmYh3ZlVEMyIRAA", keyObj1.getString("k"))
        assertEquals("KodiDash/1.0", ch1.vlcUserAgent)
        assertEquals("https://portal.example.com", ch1.vlcReferer)

        // 2. Raw JWK JSON preserved
        val ch2 = channels[1]
        assertEquals("Cinema Dash 2", ch2.name)
        assertEquals("clearkey", ch2.drmLicenseType)
        assertNotNull(ch2.drmLicenseKey)
        val jwk2 = org.json.JSONObject(ch2.drmLicenseKey!!)
        assertEquals(1, jwk2.getJSONArray("keys").length())

        // 3. Remote HTTP ClearKey license server URL preserved
        val ch3 = channels[2]
        assertEquals("News Dash 3", ch3.name)
        assertEquals("clearkey", ch3.drmLicenseType)
        assertTrue(ch3.drmLicenseKey!!.startsWith("https://license.example.com/clearkey"))

        // 4. Malformed DRM key safely discarded without losing channel
        val ch4 = channels[3]
        assertEquals("Malformed DRM Fallback Channel", ch4.name)
        assertEquals(null, ch4.drmLicenseType)
        assertEquals(null, ch4.drmLicenseKey)

        // Base64-encoded JWK JSON test
        val rawJwk = """{"keys":[{"kty":"oct","kid":"ABEiM0RVZneImaq7zN3u_w","k":"_-7dy7qpmId2ZVRDMhEA"}],"type":"temporary"}"""
        val b64Jwk = java.util.Base64.getEncoder().encodeToString(rawJwk.toByteArray(Charsets.UTF_8))
        val normalizedFromB64 = com.prismplay.iptv.IptvM3uParser.normalizeClearKeyLicenseKey(b64Jwk)
        assertNotNull(normalizedFromB64)
        assertEquals("ABEiM0RVZneImaq7zN3u_w", org.json.JSONObject(normalizedFromB64!!).getJSONArray("keys").getJSONObject(0).getString("kid"))
    }

    @Test
    fun `test Room database persists DRM fields and MIGRATION_3_4 preserves existing rows`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.prismplay.data.local.ApexPlayerDatabase::class.java
        ).allowMainThreadQueries().build()

        try {
            val dao = db.iptvDao()
            val playlistId = dao.insertPlaylist(
                com.prismplay.data.model.IptvPlaylistEntity(
                    name = "DRM Test Playlist",
                    sourceType = "REMOTE_URL",
                    sourceUri = "https://example.com/drm.m3u",
                    channelCount = 1
                )
            )
            val parsed = com.prismplay.iptv.IptvM3uParser.parse(
                playlistId = playlistId,
                content = """
                    #EXTM3U
                    #KODIPROP:inputstream.adaptive.license_type=clearkey
                    #KODIPROP:inputstream.adaptive.license_key=00112233445566778899aabbccddeeff:ffeeddccbbaa99887766554433221100
                    #EXTINF:-1 tvg-id="drm.ch",DRM Protected Channel
                    https://example.com/live/stream.mpd
                """.trimIndent()
            ) as com.prismplay.iptv.IptvM3uParseResult.Success

            dao.insertChannels(parsed.channels)
            val stored = dao.getChannelsForPlaylistOnce(playlistId)
            assertEquals(1, stored.size)
            assertEquals("clearkey", stored[0].drmLicenseType)
            assertTrue(stored[0].drmLicenseKey?.contains("\"keys\"") == true)
        } finally {
            db.close()
        }
    }

    @Test
    fun `test Media3 ApexPlayerManager configures ClearKey DrmConfiguration and MPD mimeType while preserving HTTP headers`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            val headers = mapOf(
                "User-Agent" to "CustomDashAgent/2.0",
                "Referer" to "https://iptv.example.com",
                "Origin" to "https://iptv.example.com"
            )
            val hexKey = "00112233445566778899aabbccddeeff:ffeeddccbbaa99887766554433221100"
            manager.playMedia(
                uriString = "https://cdn.example.com/dash/channel101/manifest",
                title = "Encrypted Sports HD",
                headers = headers,
                drmLicenseType = "org.w3.clearkey",
                drmLicenseKey = hexKey
            )

            val currentItem = manager.player.currentMediaItem
            assertNotNull(currentItem)
            val localConfig = currentItem?.localConfiguration
            assertNotNull(localConfig)
            assertEquals(androidx.media3.common.MimeTypes.APPLICATION_MPD, localConfig?.mimeType)
            assertEquals(androidx.media3.common.C.CLEARKEY_UUID, localConfig?.drmConfiguration?.scheme)

            // Also verify remote HTTP ClearKey license server configuration & merged headers
            val remoteDrmItem = manager.buildMediaItem(
                uriString = "https://cdn.example.com/dash/channel102.mpd",
                title = "Remote License Channel",
                drmLicenseType = "clearkey",
                drmLicenseKey = "https://drm.example.com/clearkey|X-DRM-Token=abc999",
                headers = headers
            )
            val remoteDrmConfig = remoteDrmItem.localConfiguration?.drmConfiguration
            assertNotNull(remoteDrmConfig)
            assertEquals(androidx.media3.common.C.CLEARKEY_UUID, remoteDrmConfig?.scheme)
            assertEquals("https://drm.example.com/clearkey", remoteDrmConfig?.licenseUri?.toString())
            assertEquals("CustomDashAgent/2.0", remoteDrmConfig?.licenseRequestHeaders?.get("User-Agent"))
            assertEquals("abc999", remoteDrmConfig?.licenseRequestHeaders?.get("X-DRM-Token"))
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test 2x speed hold restores non-1x original speed and formats compact circular 2x label`() {
        assertEquals("2x", com.prismplay.player.formatCompactSpeedLabel(2.0f))
        assertEquals("1.5x", com.prismplay.player.formatCompactSpeedLabel(1.5f))
        assertEquals("1.25x", com.prismplay.player.formatCompactSpeedLabel(1.25f))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            manager.setPlaybackSpeed(1.25f)
            assertEquals(1.25f, manager.uiState.value.playbackSpeed, 0.001f)

            // Activate 2x hold speed (including repeated activations during downward/upward hold gestures)
            manager.setTemporarySpeedActive(true, 2.0f)
            assertTrue(manager.uiState.value.isTemporarySpeedActive)
            assertEquals(2.0f, manager.uiState.value.temporarySpeedValue, 0.001f)
            assertEquals(2.0f, manager.player.playbackParameters.speed, 0.001f)

            // Repeated call while already active must not overwrite the saved 1.25f speed
            manager.setTemporarySpeedActive(true, 2.0f)

            // Release 2x speed -> restores 1.25f
            manager.setTemporarySpeedActive(false, 2.0f)
            assertFalse(manager.uiState.value.isTemporarySpeedActive)
            assertEquals(1.25f, manager.uiState.value.playbackSpeed, 0.001f)
            assertEquals(1.25f, manager.player.playbackParameters.speed, 0.001f)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test 2x downward hold gesture engagement rules in center and edge zones`() {
        // Center zone downward swipe engages 2x hold immediately without triggering brightness/volume
        assertTrue(
            com.prismplay.player.shouldEngage2xDownwardHoldGesture(
                startX = 500f,
                layoutWidth = 1000f,
                dx = 4f,
                dy = 28f,
                heldDurationMs = 18L,
                hasBriefStationaryHold = false,
                downwardEngageSlopPx = 22f
            )
        )

        // Side zone downward swipe does not engage 2x hold, leaving left/right areas strictly for brightness and volume
        assertFalse(
            com.prismplay.player.shouldEngage2xDownwardHoldGesture(
                startX = 120f,
                layoutWidth = 1000f,
                dx = 3f,
                dy = 26f,
                heldDurationMs = 60L,
                hasBriefStationaryHold = true,
                downwardEngageSlopPx = 22f
            )
        )

        // Side zone immediate fast drag (< 55ms, no stationary hold) leaves room for brightness/volume
        assertFalse(
            com.prismplay.player.shouldEngage2xDownwardHoldGesture(
                startX = 80f,
                layoutWidth = 1000f,
                dx = 2f,
                dy = 25f,
                heldDurationMs = 15L,
                hasBriefStationaryHold = false,
                downwardEngageSlopPx = 22f
            )
        )

        // Horizontal scrub (abs(dx) > dy) must NOT accidentally trigger 2x downward hold
        assertFalse(
            com.prismplay.player.shouldEngage2xDownwardHoldGesture(
                startX = 500f,
                layoutWidth = 1000f,
                dx = 40f,
                dy = 24f,
                heldDurationMs = 120L,
                hasBriefStationaryHold = true,
                downwardEngageSlopPx = 22f
            )
        )

        // Downward swipe during 2x hold locks 2x speed
        assertTrue(
            com.prismplay.player.shouldLock2xSpeedOnDownwardSwipe(
                dyFromStart = 24f,
                dyFromHoldOrigin = 22f,
                dx = 4f
            )
        )
        assertFalse(
            com.prismplay.player.shouldLock2xSpeedOnDownwardSwipe(
                dyFromStart = 6f,
                dyFromHoldOrigin = 5f,
                dx = 12f
            )
        )

        // Upward swipe releases 2x speed
        assertTrue(
            com.prismplay.player.shouldRelease2xSpeedOnUpwardSwipe(
                upwardDelta = 26f,
                dx = 3f
            )
        )
        assertFalse(
            com.prismplay.player.shouldRelease2xSpeedOnUpwardSwipe(
                upwardDelta = 10f,
                dx = 20f
            )
        )

        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            manager.setPlaybackSpeed(1.25f)
            // Lock 2x speed
            manager.setTemporarySpeedLocked(true, 2.0f)
            assertTrue(manager.uiState.value.isTemporarySpeedActive)
            assertTrue(manager.uiState.value.isTemporarySpeedLocked)
            assertEquals(2.0f, manager.player.playbackParameters.speed, 0.001f)

            // Unlock 2x speed -> restores 1.25f
            manager.setTemporarySpeedLocked(false, 2.0f)
            assertFalse(manager.uiState.value.isTemporarySpeedActive)
            assertFalse(manager.uiState.value.isTemporarySpeedLocked)
            assertEquals(1.25f, manager.uiState.value.playbackSpeed, 0.001f)
            assertEquals(1.25f, manager.player.playbackParameters.speed, 0.001f)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test custom input sleep timer supports hours minutes pause resume reset cancel and expiration pause`() {
        assertEquals("00:00", com.prismplay.player.formatSleepTimerCountdown(0L))
        assertEquals("14:05", com.prismplay.player.formatSleepTimerCountdown(14 * 60L + 5L))
        assertEquals("01:30:00", com.prismplay.player.formatSleepTimerCountdown(5400L))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            // Start custom 1h 15m timer (4500 seconds)
            manager.startCustomSleepTimer(hours = 1, minutes = 15)
            assertEquals(4500L, manager.uiState.value.sleepTimerTotalSec)
            assertEquals(4500L, manager.uiState.value.sleepTimerRemainingSec)
            assertFalse(manager.uiState.value.sleepTimerIsPaused)

            // Advance 300 seconds
            manager.advanceSleepTimerBySeconds(300L)
            assertEquals(4200L, manager.uiState.value.sleepTimerRemainingSec)

            // Pause timer -> advancing time does not reduce remaining seconds
            manager.pauseSleepTimer()
            assertTrue(manager.uiState.value.sleepTimerIsPaused)
            manager.advanceSleepTimerBySeconds(120L)
            assertEquals(4200L, manager.uiState.value.sleepTimerRemainingSec)

            // Resume timer -> advancing time reduces remaining seconds again
            manager.resumeSleepTimer()
            assertFalse(manager.uiState.value.sleepTimerIsPaused)
            manager.advanceSleepTimerBySeconds(200L)
            assertEquals(4000L, manager.uiState.value.sleepTimerRemainingSec)

            // Reset timer -> restores full 4500s duration
            manager.resetSleepTimer()
            assertEquals(4500L, manager.uiState.value.sleepTimerRemainingSec)
            assertFalse(manager.uiState.value.sleepTimerIsPaused)

            // Expiration smoothly pauses playback and clears remaining seconds
            manager.advanceSleepTimerBySeconds(4500L)
            assertEquals(null, manager.uiState.value.sleepTimerRemainingSec)
            assertFalse(manager.uiState.value.isPlaying)

            // Cancel clears total & remaining
            manager.startCustomSleepTimer(hours = 0, minutes = 20)
            assertEquals(1200L, manager.uiState.value.sleepTimerRemainingSec)
            manager.cancelSleepTimer()
            assertEquals(null, manager.uiState.value.sleepTimerRemainingSec)
            assertEquals(0L, manager.uiState.value.sleepTimerTotalSec)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test swipe navigation bar continuous index tracking and nearest item resolution`() {
        // 5 visible items across 500px width (each slot = 100px, centers at 50, 150, 250, 350, 450)
        assertEquals(
            0f,
            com.prismplay.ui.components.computeContinuousSwipeNavIndex(touchX = 50f, barWidthPx = 500f, itemCount = 5),
            0.01f
        )
        assertEquals(
            2f,
            com.prismplay.ui.components.computeContinuousSwipeNavIndex(touchX = 250f, barWidthPx = 500f, itemCount = 5),
            0.01f
        )
        assertEquals(
            1.5f,
            com.prismplay.ui.components.computeContinuousSwipeNavIndex(touchX = 200f, barWidthPx = 500f, itemCount = 5),
            0.01f
        )
        assertEquals(
            4f,
            com.prismplay.ui.components.computeContinuousSwipeNavIndex(touchX = 490f, barWidthPx = 500f, itemCount = 5),
            0.01f
        )

        assertEquals(0, com.prismplay.ui.components.resolveNearestSwipeNavIndex(0.2f, 5))
        assertEquals(2, com.prismplay.ui.components.resolveNearestSwipeNavIndex(1.6f, 5))
        assertEquals(4, com.prismplay.ui.components.resolveNearestSwipeNavIndex(4.8f, 5))

        // Verify directional screen transition ordering
        val defaultOrder = listOf("HOME", "LIBRARY", "ONLINE", "IPTV")
        assertTrue(navigationTransitionOrder(AppDestination.HOME, defaultOrder) < navigationTransitionOrder(AppDestination.IPTV, defaultOrder))
        assertTrue(navigationTransitionOrder(AppDestination.SETTINGS, defaultOrder) < navigationTransitionOrder(AppDestination.NAV_BAR_STYLE, defaultOrder))
    }

    @Test
    fun `test M3U parser deduplicates identical channels and merges metadata while offline refresh preserves cached playlist`() = kotlinx.coroutines.runBlocking {
        val duplicateM3u = """
            #EXTM3U
            #EXTINF:-1 tvg-id="" group-title="Uncategorized",World News HD
            https://live.example.com/worldnews/index.m3u8
            #EXTINF:-1 tvg-id="world.news.hd" tvg-logo="https://img.example.com/wn.png" group-title="News",World News HD
            https://live.example.com/worldnews/index.m3u8
            #EXTINF:-1 tvg-id="sports.one" group-title="Sports",Sports One
            https://live.example.com/sports1/index.m3u8
        """.trimIndent()

        val parsed = com.prismplay.iptv.IptvM3uParser.parse(content = duplicateM3u, playlistId = 99L)
        assertTrue(parsed is com.prismplay.iptv.IptvM3uParseResult.Success)
        val channels = (parsed as com.prismplay.iptv.IptvM3uParseResult.Success).channels
        // Duplicate World News HD entry must be merged into a single channel with enriched metadata
        assertEquals(2, channels.size)
        assertEquals("World News HD", channels[0].name)
        assertEquals("world.news.hd", channels[0].tvgId)
        assertEquals("https://img.example.com/wn.png", channels[0].logoUrl)
        assertEquals("News", channels[0].groupTitle)

        // Verify offline cache preservation when startup refresh encounters an unreachable remote server
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.prismplay.data.local.ApexPlayerDatabase::class.java
        ).allowMainThreadQueries().build()
        val dao = db.iptvDao()
        val playlistId = dao.insertPlaylist(
            com.prismplay.data.model.IptvPlaylistEntity(
                name = "Cached Startup Playlist",
                sourceType = "REMOTE_URL",
                sourceUri = "https://example.com/unreachable_playlist.m3u8",
                channelCount = channels.size,
                lastRefreshedAt = 0L
            )
        )
        try {
            dao.insertChannels(channels.map { it.copy(playlistId = playlistId) })
            val failingFetcher = object : com.prismplay.iptv.IptvHttpFetcher {
                override fun openStream(
                    url: String,
                    headers: Map<String, String>,
                    maxBytes: Long
                ): com.prismplay.iptv.IptvFetchResult {
                    return com.prismplay.iptv.IptvFetchResult.NetworkError("Simulated offline failure")
                }
            }
            val repo = com.prismplay.iptv.IptvRepository(
                context = context,
                iptvDao = dao,
                httpFetcher = failingFetcher
            )
            val result = repo.refreshPlaylist(playlistId, preserveErrorClearWhenCached = true)
            assertTrue(result is com.prismplay.iptv.IptvOperationResult.Failure)

            // Previously cached channels must remain intact in Room DB
            val cachedAfterFailedRefresh = dao.getChannelsForPlaylistOnce(playlistId)
            assertEquals(2, cachedAfterFailedRefresh.size)
            assertEquals("World News HD", cachedAfterFailedRefresh[0].name)
        } finally {
            db.close()
        }
    }

    @Test
    fun `test seekbar live progress never clamps to 100 percent when duration is unknown or zero`() {
        val stateWithZeroDuration = PlayerUiState(
            currentPositionMs = 45_000L,
            durationMs = 0L,
            bufferedPositionMs = 12_000L
        )

        val hasValidDuration = stateWithZeroDuration.durationMs > 0L
        val duration = if (hasValidDuration) stateWithZeroDuration.durationMs else 1L
        val liveProgress = if (hasValidDuration) {
            (stateWithZeroDuration.currentPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val bufferedProgress = if (hasValidDuration) {
            (stateWithZeroDuration.bufferedPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        // Must evaluate to 0f, NOT 1.0f (which previously occurred due to coerceAtLeast(1L) dividing by 1)
        assertEquals(0f, liveProgress, 0.0001f)
        assertEquals(0f, bufferedProgress, 0.0001f)

        // With valid duration (e.g. 600s), progress must be exact fraction
        val stateWithValidDuration = stateWithZeroDuration.copy(durationMs = 600_000L)
        val validProgress = (stateWithValidDuration.currentPositionMs.toFloat() / stateWithValidDuration.durationMs.toFloat()).coerceIn(0f, 1f)
        assertEquals(0.075f, validProgress, 0.0001f)
    }

    @Test
    fun `test playMedia pre-seeds durationMs immediately to prevent seekbar jumping`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            manager.playMedia(
                uriString = "https://example.com/test_video.mp4",
                title = "Resume Test",
                startPositionMs = 45_000L,
                knownDurationMs = 600_000L
            )
            // Duration must be immediately available on frame 0
            assertEquals(600_000L, manager.uiState.value.durationMs)
            assertEquals(45_000L, manager.uiState.value.currentPositionMs)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test in-app PiP mode transitions and state handling`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PlayerViewModel(app)
        try {
            // Initially not in in-app PiP
            assertFalse(vm.isInAppPip.value)
            assertEquals(AppDestination.HOME, vm.currentDestination.value)

            // Start playing media
            vm.playMedia(
                uri = "https://example.com/stream.m3u8",
                title = "PiP In-App Test",
                isStream = true
            )
            assertEquals(AppDestination.PLAYER, vm.currentDestination.value)
            assertFalse(vm.isInAppPip.value)

            // Enter In-App PiP -> Keep user in app on previous destination while floating window plays
            vm.enterInAppPip()
            assertTrue(vm.isInAppPip.value)
            assertEquals(AppDestination.HOME, vm.currentDestination.value)

            // Expand from In-App PiP -> Restores PLAYER full screen
            vm.expandFromInAppPip()
            assertFalse(vm.isInAppPip.value)
            assertEquals(AppDestination.PLAYER, vm.currentDestination.value)

            // Re-enter in-app PiP and close it
            vm.enterInAppPip()
            assertTrue(vm.isInAppPip.value)
            vm.closeInAppPip()
            assertFalse(vm.isInAppPip.value)
        } finally {
            vm.playerManager.release()
        }
    }

    @Test
    fun `test brightness and volume gesture isolation from 2x hold gesture`() {
        val layoutWidth = 1000f

        // Left 40% (Brightness zone): startX = 150f
        val leftZoneDown = com.prismplay.player.shouldEngage2xDownwardHoldGesture(
            startX = 150f,
            layoutWidth = layoutWidth,
            dx = 0f,
            dy = 50f,
            heldDurationMs = 100L,
            hasBriefStationaryHold = false
        )
        // Must be FALSE so brightness swipe is never hijacked by 2x speed!
        assertFalse(leftZoneDown)

        // Right 40% (Volume zone): startX = 850f
        val rightZoneDown = com.prismplay.player.shouldEngage2xDownwardHoldGesture(
            startX = 850f,
            layoutWidth = layoutWidth,
            dx = 0f,
            dy = 50f,
            heldDurationMs = 100L,
            hasBriefStationaryHold = false
        )
        // Must be FALSE so volume swipe is never hijacked by 2x speed!
        assertFalse(rightZoneDown)

        // Center area (2x zone): startX = 500f
        val centerZoneDown = com.prismplay.player.shouldEngage2xDownwardHoldGesture(
            startX = 500f,
            layoutWidth = layoutWidth,
            dx = 0f,
            dy = 50f,
            heldDurationMs = 100L,
            hasBriefStationaryHold = false
        )
        // Must be TRUE in the center zone
        assertTrue(centerZoneDown)
    }

    @Test
    fun `test in-app floating pip to native pip eligibility and destination preservation`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PlayerViewModel(app)
        try {
            vm.playMedia(
                uri = "https://example.com/video.mp4",
                title = "Big Buck Bunny",
                isStream = true
            )
            assertEquals(AppDestination.PLAYER, vm.currentDestination.value)

            // Minimize to in-app PiP
            vm.enterInAppPip()
            assertTrue(vm.isInAppPip.value)
            assertEquals(AppDestination.HOME, vm.currentDestination.value)

            // In-app PiP active on Home screen must be eligible for native PiP entry
            val playingState = PlayerUiState(
                uri = "https://example.com/video.mp4",
                title = "Big Buck Bunny",
                isPlaying = true,
                hasVideoTrack = true
            )
            assertTrue(isPiPAutoEnterEligible(vm.currentDestination.value, playingState, isInAppPip = vm.isInAppPip.value))
            assertTrue(canEnterPiPManually(vm.currentDestination.value, playingState, isInAppPip = vm.isInAppPip.value))

            // Expanding restores destination back to PLAYER
            vm.expandFromInAppPip()
            assertEquals(AppDestination.PLAYER, vm.currentDestination.value)
            assertFalse(vm.isInAppPip.value)
        } finally {
            vm.playerManager.release()
        }
    }

    @Test
    fun `test media notification close action terminates playback and exits player or in-app pip`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PlayerViewModel(app)
        var systemPipDismissedCount = 0
        com.prismplay.player.PrismMediaSessionBridge.setSystemPiPDismissCallback {
            systemPipDismissedCount++
        }
        try {
            vm.playMedia(
                uri = "https://example.com/live.m3u8",
                title = "Live Stream",
                isStream = true
            )
            assertEquals(AppDestination.PLAYER, vm.currentDestination.value)

            // Trigger external close from notification cross (X) button while in PLAYER or system PiP
            com.prismplay.player.PrismMediaSessionBridge.notifyExternalStop()
            assertEquals(AppDestination.HOME, vm.currentDestination.value)
            assertFalse(vm.isInAppPip.value)
            assertFalse(vm.playerState.value.isPlaying)
            assertEquals("", vm.playerState.value.uri)
            assertEquals(0, vm.playerManager.player.mediaItemCount)
            assertEquals(1, systemPipDismissedCount)

            // Also verify when in-app PiP is active
            vm.playMedia(
                uri = "https://example.com/live2.m3u8",
                title = "Live Stream 2",
                isStream = true
            )
            vm.enterInAppPip()
            assertTrue(vm.isInAppPip.value)
            assertEquals(AppDestination.HOME, vm.currentDestination.value)

            com.prismplay.player.PrismMediaSessionBridge.notifyExternalStop()
            assertFalse(vm.isInAppPip.value)
            assertFalse(vm.playerState.value.isPlaying)
            assertEquals("", vm.playerState.value.uri)
            assertEquals(0, vm.playerManager.player.mediaItemCount)
            assertEquals(2, systemPipDismissedCount)
        } finally {
            com.prismplay.player.PrismMediaSessionBridge.setSystemPiPDismissCallback(null)
            vm.playerManager.release()
        }
    }

    @Test
    fun `test media notification layout aligns close button at trailing slot and syncs metadata across Android versions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val closeButton = PrismPlaybackService.createCloseCommandButton(context)
        assertEquals(
            PrismPlaybackService.ACTION_CLOSE_PLAYBACK,
            closeButton.sessionCommand?.customAction
        )
        assertEquals(R.drawable.ic_notification_close, closeButton.iconResId)
        assertEquals(context.getString(R.string.notification_action_close), closeButton.displayName.toString())
        assertTrue(closeButton.isEnabled)

        val playPauseBtn = androidx.media3.session.CommandButton.Builder()
            .setPlayerCommand(androidx.media3.common.Player.COMMAND_PLAY_PAUSE)
            .setDisplayName("Play/Pause")
            .build()
        val prevBtn = androidx.media3.session.CommandButton.Builder()
            .setPlayerCommand(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS)
            .setDisplayName("Previous")
            .build()
        val nextBtn = androidx.media3.session.CommandButton.Builder()
            .setPlayerCommand(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT)
            .setDisplayName("Next")
            .build()

        // 1. Single item / stream: [Play/Pause, Close] -> compact view shows both [0, 1]
        val singleButtons = listOf(playPauseBtn, closeButton)
        val singleCompact = com.prismplay.player.PrismMediaNotificationProvider.resolveCompactViewActionIndices(
            mediaButtons = singleButtons,
            defaultCompactIndices = intArrayOf(0)
        )
        org.junit.Assert.assertArrayEquals(intArrayOf(0, 1), singleCompact)

        // 2. Full queue: [Prev, Play/Pause, Next, Close] -> compact view shows [Play/Pause, Next, Close] = [1, 2, 3]
        val queueButtons = listOf(prevBtn, playPauseBtn, nextBtn, closeButton)
        val queueCompact = com.prismplay.player.PrismMediaNotificationProvider.resolveCompactViewActionIndices(
            mediaButtons = queueButtons,
            defaultCompactIndices = intArrayOf(0, 1, 2)
        )
        org.junit.Assert.assertArrayEquals(intArrayOf(1, 2, 3), queueCompact)

        // 3. Last item in queue (only Prev + Play/Pause + Close): compact view shows [0, 1, 2]
        val tailQueueButtons = listOf(prevBtn, playPauseBtn, closeButton)
        val tailCompact = com.prismplay.player.PrismMediaNotificationProvider.resolveCompactViewActionIndices(
            mediaButtons = tailQueueButtons,
            defaultCompactIndices = intArrayOf(0, 1)
        )
        org.junit.Assert.assertArrayEquals(intArrayOf(0, 1, 2), tailCompact)

        // 4. Verify PrismSessionPlayer.getMediaMetadata and PrismMediaNotificationProvider title/subtitle alignment
        val manager = ApexPlayerManager(context)
        try {
            assertEquals(
                "Cyberpunk Stream 4K",
                manager.formatNotificationTitle("  Cyberpunk\n   Stream   4K  ", "https://example.com/live.m3u8")
            )
            assertEquals(
                "Episode_04.mp4",
                manager.formatNotificationTitle("https://cdn.example.com/media/Episode_04.mp4?token=123", "https://cdn.example.com/media/Episode_04.mp4?token=123")
            )

            manager.playMedia(
                uriString = "https://example.com/cinema_stream.m3u8",
                title = "  Interstellar\nLive   Stream  "
            )
            val sessionPlayer = PrismSessionPlayer(manager.player) { null }
            val syncedMeta = sessionPlayer.mediaMetadata
            assertEquals("Interstellar Live Stream", syncedMeta.title?.toString())
            assertEquals("Interstellar Live Stream", syncedMeta.displayTitle?.toString())
            assertEquals("PrismPlay • Network Stream", syncedMeta.artist?.toString())
            assertNotNull(syncedMeta.artworkData)

            val notificationProvider = com.prismplay.player.PrismMediaNotificationProvider(context)
            assertEquals(
                "Interstellar Live Stream",
                notificationProvider.getNotificationContentTitle(syncedMeta).toString()
            )
            assertEquals(
                "PrismPlay • Network Stream",
                notificationProvider.getNotificationContentText(syncedMeta).toString()
            )
        } finally {
            manager.release()
        }
    }

    @Test
    fun `test queue navigation previous 3s rule and edge states`() {
        val items = listOf(
            com.prismplay.data.model.MediaItemModel("file:///a.mp4", "Alpha", durationMs = 10_000L),
            com.prismplay.data.model.MediaItemModel("file:///b.mp4", "Beta", durationMs = 20_000L),
            com.prismplay.data.model.MediaItemModel("file:///c.mp4", "Gamma", durationMs = 30_000L)
        )
        val firstState = com.prismplay.player.PlaybackQueueLogic.createQueueState(
            items = items,
            currentIndex = 0,
            sourceType = com.prismplay.player.QueueSourceType.LOCAL_LIBRARY,
            sourceLabel = "Local Videos"
        )
        assertFalse(firstState.hasPrevious)
        assertTrue(firstState.hasNext)
        assertEquals("1 / 3", firstState.positionLabel)
        assertEquals(
            com.prismplay.player.PreviousButtonAction.DISABLED,
            com.prismplay.player.PlaybackQueueLogic.resolvePreviousAction(firstState, 1500L)
        )
        assertEquals(
            com.prismplay.player.PreviousButtonAction.DISABLED,
            com.prismplay.player.PlaybackQueueLogic.resolvePreviousAction(firstState, 3500L)
        )

        val midState = com.prismplay.player.PlaybackQueueLogic.createQueueState(
            items = items,
            currentIndex = 1,
            sourceType = com.prismplay.player.QueueSourceType.PLAYLIST,
            sourceLabel = "Favorites"
        )
        assertTrue(midState.hasPrevious)
        assertTrue(midState.hasNext)
        assertEquals(
            com.prismplay.player.PreviousButtonAction.NAVIGATE_PREVIOUS,
            com.prismplay.player.PlaybackQueueLogic.resolvePreviousAction(midState, 2500L)
        )
        assertEquals(
            com.prismplay.player.PreviousButtonAction.RESTART_CURRENT,
            com.prismplay.player.PlaybackQueueLogic.resolvePreviousAction(midState, 3001L)
        )

        val lastState = com.prismplay.player.PlaybackQueueLogic.createQueueState(
            items = items,
            currentIndex = 2,
            sourceType = com.prismplay.player.QueueSourceType.LOCAL_LIBRARY,
            sourceLabel = "Local Videos"
        )
        assertTrue(lastState.hasPrevious)
        assertFalse(lastState.hasNext)
    }

    @Test
    fun `test queue reorder remove clear append and auto play trigger conditions`() {
        val q = listOf(
            com.prismplay.data.model.MediaItemModel("file:///ex/1.mp4", "One", isStream = false),
            com.prismplay.data.model.MediaItemModel("file:///ex/2.mp4", "Two", isStream = false),
            com.prismplay.data.model.MediaItemModel("file:///ex/3.mp4", "Three", isStream = false),
            com.prismplay.data.model.MediaItemModel("file:///ex/4.mp4", "Four", isStream = false)
        )
        val initial = com.prismplay.player.PlaybackQueueLogic.createQueueState(
            items = q,
            currentIndex = 0,
            sourceType = com.prismplay.player.QueueSourceType.PLAYLIST,
            sourceLabel = "Watchlist"
        )
        val reordered = com.prismplay.player.PlaybackQueueLogic.reorderUpcomingItem(initial, fromUpcomingIndex = 0, toUpcomingIndex = 2)
        assertEquals(listOf("One", "Three", "Four", "Two"), reordered.items.map { it.title })

        val afterRemove = com.prismplay.player.PlaybackQueueLogic.removeItemAt(reordered, absoluteIndex = 1)
        assertEquals(0, afterRemove.currentIndex)
        assertEquals(listOf("One", "Four", "Two"), afterRemove.items.map { it.title })

        val (appended, added) = com.prismplay.player.PlaybackQueueLogic.appendItems(
            afterRemove,
            listOf(
                com.prismplay.data.model.MediaItemModel("file:///ex/2.mp4", "Two", isStream = false),
                com.prismplay.data.model.MediaItemModel("file:///ex/5.mp4", "Five", isStream = false)
            )
        )
        assertEquals(1, added)
        assertEquals(4, appended.items.size)

        val cleared = com.prismplay.player.PlaybackQueueLogic.clearUpcoming(appended)
        assertEquals(1, cleared.items.size)
        assertEquals("One", cleared.items.single().title)

        // Auto-Play Next eligibility checks
        assertTrue(
            com.prismplay.player.PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = initial,
                autoPlayEnabled = true,
                repeatOption = com.prismplay.player.RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            com.prismplay.player.PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = initial,
                autoPlayEnabled = false,
                repeatOption = com.prismplay.player.RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            com.prismplay.player.PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = initial,
                autoPlayEnabled = true,
                repeatOption = com.prismplay.player.RepeatOption.OFF,
                isManualStop = true,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            com.prismplay.player.PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = initial,
                autoPlayEnabled = true,
                repeatOption = com.prismplay.player.RepeatOption.OFF,
                isManualStop = false,
                isPaused = true,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            com.prismplay.player.PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = initial,
                autoPlayEnabled = true,
                repeatOption = com.prismplay.player.RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = true,
                isLiveStream = false
            )
        )
        assertFalse(
            com.prismplay.player.PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = initial,
                autoPlayEnabled = true,
                repeatOption = com.prismplay.player.RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = true
            )
        )
        assertFalse(
            com.prismplay.player.PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = initial,
                autoPlayEnabled = true,
                repeatOption = com.prismplay.player.RepeatOption.ONE,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            com.prismplay.player.PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = cleared,
                autoPlayEnabled = true,
                repeatOption = com.prismplay.player.RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
    }

    @Test
    fun `test queue persistence stale uri pruning and autoPlayNext preference roundtrip`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = com.prismplay.data.preferences.PlayerPreferences(context)
        prefs.updateAutoPlayNextEnabled(false)
        assertFalse(prefs.settings.first().autoPlayNextEnabled)
        prefs.updateAutoPlayNextEnabled(true)
        assertTrue(prefs.settings.first().autoPlayNextEnabled)

        val tempFile = java.io.File(context.cacheDir, "queue_valid_sample.mp4")
        tempFile.writeText("sample")
        val missingFile = java.io.File(context.cacheDir, "queue_missing_sample.mp4")
        if (missingFile.exists()) missingFile.delete()

        val persistence = com.prismplay.player.PlaybackQueuePersistence(context)
        val queue = com.prismplay.player.PlaybackQueueLogic.createQueueState(
            items = listOf(
                com.prismplay.data.model.MediaItemModel(missingFile.toURI().toString(), "Deleted File"),
                com.prismplay.data.model.MediaItemModel(tempFile.toURI().toString(), "Valid Local File"),
                com.prismplay.data.model.MediaItemModel("https://example.com/vod.mp4", "Valid Stream", isStream = true)
            ),
            currentIndex = 1,
            sourceType = com.prismplay.player.QueueSourceType.FOLDER,
            sourceLabel = "Movies"
        )
        persistence.save(queue)
        val restored = persistence.restore()
        assertNotNull(restored)
        assertEquals(2, restored!!.items.size)
        assertEquals("Valid Local File", restored.currentItem?.title)
        assertEquals(com.prismplay.player.QueueSourceType.FOLDER, restored.sourceType)
        assertEquals("Movies", restored.sourceLabel)
        persistence.clear()
        tempFile.delete()

        // Verify HUD dock order remained strictly untouched and new HUD toggles are non-dock controls
        assertFalse(com.prismplay.player.HudControlId.PREVIOUS_TRACK.isDockControl)
        assertFalse(com.prismplay.player.HudControlId.NEXT_TRACK.isDockControl)
        assertFalse(com.prismplay.player.HudControlId.UP_NEXT_QUEUE.isDockControl)
        assertEquals(
            listOf("audio", "subtitles", "speed", "quality", "aspect_ratio", "tools"),
            com.prismplay.player.HudControlId.entries
                .filter { it.isDockControl && it.defaultVisible }
                .map { it.id }
        )
        assertEquals(
            listOf("audio", "subtitles", "speed", "quality", "aspect_ratio", "tools", "equalizer", "video_enhancement", "playback_stats", "dock_pip"),
            com.prismplay.player.HudControlId.DEFAULT_DOCK_ORDER
        )
    }

    @Test
    fun `test cast hud id diagnostics category and pip suppression during active cast`() {
        val castHud = com.prismplay.player.HudControlId.fromId("cast")
        assertEquals(com.prismplay.player.HudControlId.CAST, castHud)
        assertFalse(com.prismplay.player.HudControlId.CAST.isDockControl)
        assertTrue(com.prismplay.player.HudControlId.CAST.defaultVisible)
        assertTrue(LogCategory.entries.contains(LogCategory.CAST))
        assertTrue(com.prismplay.diagnostics.LogViewerFilter.entries.contains(com.prismplay.diagnostics.LogViewerFilter.CAST))

        val playingVideoState = PlayerUiState(
            uri = "https://example.com/movie.mp4",
            title = "Movie",
            isPlaying = true,
            isAudioOnlyMode = false,
            hasVideoTrack = true
        )
        assertTrue(
            isPiPAutoEnterEligible(
                dest = AppDestination.PLAYER,
                pState = playingVideoState,
                isInAppPip = false,
                isCastingActive = false
            )
        )
        assertFalse(
            isPiPAutoEnterEligible(
                dest = AppDestination.PLAYER,
                pState = playingVideoState,
                isInAppPip = false,
                isCastingActive = true
            )
        )
        assertTrue(
            canEnterPiPManually(
                dest = AppDestination.PLAYER,
                pState = playingVideoState,
                isInAppPip = false,
                isCastingActive = false
            )
        )
        assertFalse(
            canEnterPiPManually(
                dest = AppDestination.PLAYER,
                pState = playingVideoState,
                isInAppPip = false,
                isCastingActive = true
            )
        )
    }

    @Test
    fun `test paused video back press does not enter in app pip`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = PlayerViewModel(app)
        vm.playMedia("https://example.com/movie.mp4", "Paused Movie")
        vm.playerManager.pause()
        assertFalse(vm.playerState.value.isPlaying)

        vm.navigateBack()
        assertFalse(vm.isInAppPip.value)
        assertFalse(vm.isMiniAudioPlayerActive.value)
        assertEquals(AppDestination.HOME, vm.currentDestination.value)
    }
}



