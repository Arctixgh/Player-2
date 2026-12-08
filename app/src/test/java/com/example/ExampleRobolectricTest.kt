package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.MediaItemModel
import com.example.data.model.isAudioMediaRef
import com.example.data.preferences.DEFAULT_NAV_ORDER
import com.example.data.preferences.NavigationPosition
import com.example.data.preferences.NavigationStyle
import com.example.data.preferences.PlayerSettings
import com.example.data.preferences.StreamBufferMode
import com.example.data.preferences.StreamingQualityLimit
import com.example.diagnostics.AppLogger
import com.example.diagnostics.LogCategory
import com.example.diagnostics.PlaybackDiagnosticSnapshot
import com.example.diagnostics.UriSanitizer
import com.example.player.ApexPlayerManager
import com.example.player.AspectRatioMode
import com.example.player.PlayerUiState
import com.example.player.PrismPlaybackService
import com.example.player.PrismQueueNavigator
import com.example.player.PrismSessionPlayer
import com.example.player.SafeBufferPolicy
import com.example.player.formatAudioCodecLabel
import com.example.player.formatChannelLayout
import com.example.player.formatDuration
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.SubtitleFontOption
import com.example.ui.theme.resolveSubtitleTypeface
import com.example.ui.viewmodel.AppDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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
        assertEquals(listOf("HOME", "LIBRARY", "ONLINE", "IPTV"), DEFAULT_NAV_ORDER)
        assertEquals(8, NavigationStyle.entries.size)
        NavigationStyle.entries.forEach { style ->
            assertTrue(com.example.ui.components.prismNavClearance(style, false, true).value >= 60f)
        }
    }

    @Test
    fun `test theme modes, bold subtitle fonts and default thumbnail resource`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(listOf("System", "Dark", "Light"), AppThemeMode.entries.map { it.label })

        val allThemes = com.example.ui.theme.PrismColorTheme.all
        assertEquals(30, allThemes.size)
        assertEquals(30, allThemes.map { it.id }.distinct().size)
        assertEquals(30, allThemes.map { it.label }.distinct().size)

        val darkAmoled = com.example.ui.theme.PrismColorTheme.byCategory(com.example.ui.theme.ThemeCategory.DARK_AMOLED)
        val deepSoftDark = com.example.ui.theme.PrismColorTheme.byCategory(com.example.ui.theme.ThemeCategory.DEEP_SOFT_DARK)
        val lightSoftLight = com.example.ui.theme.PrismColorTheme.byCategory(com.example.ui.theme.ThemeCategory.LIGHT_SOFT_LIGHT)
        assertEquals(10, darkAmoled.size)
        assertEquals(10, deepSoftDark.size)
        assertEquals(10, lightSoftLight.size)

        assertTrue(darkAmoled.all { it.palette.isDark })
        assertTrue(deepSoftDark.all { it.palette.isDark })
        assertTrue(lightSoftLight.all { !it.palette.isDark })

        // Verify unique visual identity across all 30 themes (no duplicate background+accent pairs)
        assertEquals(30, allThemes.map { it.palette.background to it.palette.accent }.distinct().size)

        assertEquals(com.example.ui.theme.PrismColorTheme.AmoledMidnight, com.example.ui.theme.PrismColorTheme.default)
        allThemes.forEach { theme ->
            assertEquals(theme, com.example.ui.theme.PrismColorTheme.fromId(theme.id))
            assertNotNull(theme.palette)
        }
        assertEquals(
            com.example.ui.theme.PrismColorTheme.MinimalWhite,
            com.example.ui.theme.PrismColorTheme.fromId("MINIMAL_LIGHT")
        )

        assertEquals(
            listOf("Default", "Glassy", "Neo Brutalism"),
            com.example.ui.theme.PrismVisualStyle.entries.map { it.label }
        )
        com.example.ui.theme.PrismVisualStyle.entries.forEach { style ->
            assertEquals(style, com.example.ui.theme.PrismVisualStyle.fromId(style.id))
        }

        assertTrue(SubtitleFontOption.entries.size >= 6)
        SubtitleFontOption.entries.forEach { option ->
            val typeface = resolveSubtitleTypeface(context, option.id)
            assertNotNull(typeface)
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
        assertTrue(BuildConfig.VERSION_CODE >= 11)
        assertEquals("3.4", BuildConfig.VERSION_NAME)

        val initial = PlayerUiState()
        assertEquals(100, initial.audioBoostPercent)
        assertEquals("", initial.currentSubtitleText)

        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNotNull(context.getDrawable(R.drawable.ic_pip_play))
        assertNotNull(context.getDrawable(R.drawable.ic_pip_pause))
        assertNotNull(context.getDrawable(R.drawable.ic_pip_headphones))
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

        // Leaving Player to Home/Library/Settings must NEVER auto-enter PiP
        assertFalse(isPiPAutoEnterEligible(AppDestination.HOME, activeVideoPlaying))
        assertFalse(isPiPAutoEnterEligible(AppDestination.LIBRARY, activeVideoPlaying))
        assertFalse(canEnterPiPManually(AppDestination.HOME, activeVideoPlaying))

        // Blank URI, paused video, or audio-only playback must NEVER auto-enter PiP
        assertFalse(isPiPAutoEnterEligible(AppDestination.PLAYER, PlayerUiState()))
        assertFalse(isPiPAutoEnterEligible(AppDestination.PLAYER, activeVideoPlaying.copy(isPlaying = false)))
        assertFalse(isPiPAutoEnterEligible(AppDestination.PLAYER, activeVideoPlaying.copy(isAudioOnlyMode = true)))
        assertFalse(isPiPAutoEnterEligible(AppDestination.PLAYER, activeVideoPlaying.copy(hasVideoTrack = false)))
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

    @Test
    fun `test media thumbnail provider generates stream poster and immediate artwork bytes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val provider = com.example.player.MediaThumbnailProvider(context)
        val streamUri = "https://example.com/live/master.m3u8?token=xyz"
        val bytes = provider.getImmediateArtworkBytes(
            uriString = streamUri,
            title = "Disney Adventure 1080p",
            isStream = true,
            isAudio = false
        )
        assertNotNull(bytes)
        assertTrue((bytes?.size ?: 0) > 100)

        val poster = com.example.ui.components.VideoThumbnailLoader.generateStreamFallbackThumbnail(
            title = "Disney Adventure",
            protocol = "HLS"
        )
        assertNotNull(poster)
        assertEquals(480, poster?.width)
        assertEquals(270, poster?.height)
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
        val provider = com.example.player.MediaThumbnailProvider(context)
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
}
