package com.example.player

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DefaultDrmSessionManagerProvider
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import com.example.BuildConfig
import com.example.R
import com.example.data.preferences.StreamBufferMode
import com.example.data.preferences.StreamingQualityLimit
import com.example.diagnostics.AppLogger
import com.example.diagnostics.LogCategory
import com.example.diagnostics.PlaybackDiagnosticSnapshot
import com.example.diagnostics.UriSanitizer
import com.example.iptv.IptvM3uParser
import com.example.ui.components.VideoThumbnailLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.math.roundToInt

internal data class SafeBufferConfig(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val playbackBufferMs: Int,
    val rebufferMs: Int,
    val backBufferMs: Int,
    val targetBufferBytes: Int,
    val isLowRamProfile: Boolean
)

internal object SafeBufferPolicy {
    private const val MB = 1024 * 1024

    fun resolve(context: Context, mode: StreamBufferMode): SafeBufferConfig {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val hasMemInfo = try {
            am?.getMemoryInfo(memInfo)
            am != null
        } catch (_: Throwable) {
            false
        }
        val maxHeapMb = Runtime.getRuntime().maxMemory() / MB
        val totalRamMb = if (hasMemInfo) memInfo.totalMem / MB else 4096L
        val isLowRam = (am?.isLowRamDevice == true) || maxHeapMb <= 192L || totalRamMb <= 3072L
        val isMidRam = !isLowRam && (maxHeapMb <= 384L || totalRamMb <= 4608L)

        // Strict targetBufferBytes cap prevents DefaultLoadControl from exhausting RAM on 30s-100s buffers
        val targetBytes = when {
            isLowRam -> 16 * MB
            isMidRam -> 24 * MB
            mode == StreamBufferMode.LOW_INTERNET -> 32 * MB
            else -> 36 * MB
        }

        val maxBufferMs = if (isLowRam) {
            mode.maxBufferMs.coerceAtMost(60_000)
        } else {
            mode.maxBufferMs
        }
        val minBufferMs = mode.minBufferMs.coerceAtMost(maxBufferMs)
        val backBufferMs = if (isLowRam) mode.backBufferMs.coerceAtMost(15_000) else mode.backBufferMs

        return SafeBufferConfig(
            minBufferMs = minBufferMs,
            maxBufferMs = maxBufferMs,
            playbackBufferMs = mode.playbackBufferMs,
            rebufferMs = mode.rebufferMs,
            backBufferMs = backBufferMs,
            targetBufferBytes = targetBytes,
            isLowRamProfile = isLowRam
        )
    }

    fun resolveEffectiveAdaptiveConstraints(
        mode: StreamBufferMode,
        qualityLimit: StreamingQualityLimit,
        forceSafe480pStepDown: Boolean = false
    ): Pair<Int?, Int?> {
        val heights = listOfNotNull(
            mode.maxAutoHeight,
            qualityLimit.maxHeight,
            if (forceSafe480pStepDown) 480 else null
        )
        val bitrates = listOfNotNull(
            mode.maxAutoBitrateBps,
            qualityLimit.maxBitrateBps,
            if (forceSafe480pStepDown) 1_200_000 else null
        )
        return heights.minOrNull() to bitrates.minOrNull()
    }
}

@OptIn(UnstableApi::class)
class ApexPlayerManager(private val context: Context) {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var progressJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var notificationArtworkJob: Job? = null

    private val adaptiveTrackSelectionFactory = AdaptiveTrackSelection.Factory(
        8_000,   // minDurationForQualityIncreaseMs
        10_000,  // maxDurationForQualityDecreaseMs — step down rapidly when throughput drops
        10_000,  // minDurationToRetainAfterDiscardMs
        0.55f    // bandwidthFraction — conservative headroom against stalls
    )

    val trackSelector = DefaultTrackSelector(context, adaptiveTrackSelectionFactory).apply {
        parameters = buildUponParameters()
            .setAllowAudioMixedDecoderSupportAdaptiveness(true)
            .setAllowAudioMixedMimeTypeAdaptiveness(true)
            .setExceedAudioConstraintsIfNecessary(true)
            .build()
    }

    @Volatile
    private var isReleased = false
    private var currentBufferMode: StreamBufferMode = StreamBufferMode.BALANCED
    private var currentQualityLimit: StreamingQualityLimit = StreamingQualityLimit.CAP_480P
    private var forceDecoderStepDown480p: Boolean = false
    private var activeHeaders: Map<String, String> = emptyMap()
    private var activeDrmLicenseType: String? = null
    private var activeDrmLicenseKey: String? = null
    private var lastExternalSubtitleUri: Uri? = null
    private var lastExternalSubtitleMime: String = MimeTypes.APPLICATION_SUBRIP
    private var lastSeekTimestampMs: Long = 0L

    private var bufferingStartedAtMs: Long = 0L
    private var lastLoggedResolution: String = ""
    private var recoveryAttemptsForUri: Int = 0
    private var awaitingNetworkRecovery: Boolean = false
    @Volatile
    private var isNetworkAvailable: Boolean = true
    private var isAppInBackground: Boolean = false

    val thumbnailProvider = MediaThumbnailProvider(context)

    private val cachedDefaultArtworkBytes: ByteArray? by lazy {
        thumbnailProvider.getImmediateArtworkBytes("", "", isStream = false, isAudio = false)
    }

    var player: ExoPlayer = buildPlayer(emptyMap(), currentBufferMode, isAudioContent = false)
        private set

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            volumePercent = readSystemVolumePercent()
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var savedSpeed: Float = 1.0f
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    var onMediaCompleted: (() -> Unit)? = null
    var onExternalPlaybackClosed: (() -> Unit)? = null

    init {
        AppLogger.init(context)
        applyAdaptiveTrackConstraints()
        registerNetworkCallback()
        PrismMediaSessionBridge.setExternalStopCallback {
            onExternalPlaybackClosed?.invoke()
            stopPlaybackAndNotification()
        }
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "ApexPlayerManager",
            message = "Player manager initialized",
            details = "bufferMode=${currentBufferMode.name}, qualityLimit=${currentQualityLimit.name}"
        )
        syncDiagnosticSnapshot()
    }

    private fun readSystemVolumePercent(): Float {
        val am = audioManager ?: return 1.0f
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curr = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return (curr.toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }

    private fun buildLoadControl(mode: StreamBufferMode): DefaultLoadControl {
        val cfg = SafeBufferPolicy.resolve(context, mode)
        AppLogger.debug(
            category = LogCategory.BUFFER,
            component = "LoadControl",
            message = "Configured SafeBufferPolicy (${mode.name})",
            details = "min=${cfg.minBufferMs}ms, max=${cfg.maxBufferMs}ms, play=${cfg.playbackBufferMs}ms, " +
                "rebuf=${cfg.rebufferMs}ms, back=${cfg.backBufferMs}ms, targetBytes=${cfg.targetBufferBytes / (1024 * 1024)}MB, lowRam=${cfg.isLowRamProfile}"
        )
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                cfg.minBufferMs,
                cfg.maxBufferMs,
                cfg.playbackBufferMs,
                cfg.rebufferMs
            )
            .setTargetBufferBytes(cfg.targetBufferBytes)
            .setBackBuffer(cfg.backBufferMs, true)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
    }

    internal fun applyAdaptiveTrackConstraints() {
        val (maxHeight, maxBitrateBps) = SafeBufferPolicy.resolveEffectiveAdaptiveConstraints(
            mode = currentBufferMode,
            qualityLimit = currentQualityLimit,
            forceSafe480pStepDown = forceDecoderStepDown480p
        )
        val builder = trackSelector.parameters.buildUpon()
        if (maxHeight != null && maxBitrateBps != null) {
            builder
                .setMaxVideoSize(Int.MAX_VALUE, maxHeight)
                .setMaxVideoBitrate(maxBitrateBps)
        } else {
            builder
                .clearVideoSizeConstraints()
                .setMaxVideoBitrate(Int.MAX_VALUE)
        }
        trackSelector.parameters = builder.build()
    }

    internal fun resolveEffectiveDrm(
        drmLicenseType: String?,
        drmLicenseKey: String?
    ): Pair<String?, String?> {
        return IptvM3uParser.resolveChannelDrmConfig(
            rawLicenseType = drmLicenseType,
            rawLicenseKey = drmLicenseKey
        )
    }

    internal fun resolveStreamMimeType(
        uriString: String,
        drmLicenseType: String?
    ): String? {
        val cleanPath = uriString.substringBefore("?").substringBefore("#").lowercase()
        val query = uriString.substringAfter("?", "").substringBefore("#").lowercase()
        return when {
            cleanPath.endsWith(".mpd") ||
                cleanPath.contains(".mpd/") ||
                query.contains("format=mpd") ||
                query.contains("manifest=mpd") ||
                query.contains("type=mpd") -> MimeTypes.APPLICATION_MPD
            cleanPath.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            IptvM3uParser.isClearKeyLicenseType(drmLicenseType) &&
                !cleanPath.endsWith(".m3u8") &&
                !cleanPath.endsWith(".ts") &&
                !cleanPath.endsWith(".mp4") &&
                !cleanPath.endsWith(".mkv") &&
                !cleanPath.endsWith(".webm") -> MimeTypes.APPLICATION_MPD
            else -> null
        }
    }

    private fun buildDrmSessionManagerProvider(
        httpDataSourceFactory: DefaultHttpDataSource.Factory,
        drmLicenseType: String?,
        drmLicenseKey: String?
    ): DrmSessionManagerProvider? {
        if (!IptvM3uParser.isClearKeyLicenseType(drmLicenseType) || drmLicenseKey.isNullOrBlank()) {
            return null
        }
        val trimmedKey = drmLicenseKey.trim()
        return try {
            when {
                trimmedKey.startsWith("{") -> {
                    val keyBytes = trimmedKey.toByteArray(Charsets.UTF_8)
                    val localCallback = LocalMediaDrmCallback(keyBytes)
                    val drmSessionManager = DefaultDrmSessionManager.Builder()
                        .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                        .setMultiSession(false)
                        .build(localCallback)
                    AppLogger.info(
                        category = LogCategory.STREAMING,
                        component = "ClearKeyDRM",
                        message = "Configured LocalMediaDrmCallback for W3C ClearKey JWK payload (${keyBytes.size} bytes)"
                    )
                    DrmSessionManagerProvider { drmSessionManager }
                }
                trimmedKey.startsWith("http://", ignoreCase = true) ||
                    trimmedKey.startsWith("https://", ignoreCase = true) -> {
                    AppLogger.info(
                        category = LogCategory.STREAMING,
                        component = "ClearKeyDRM",
                        message = "Configured remote HTTP ClearKey license server provider"
                    )
                    DefaultDrmSessionManagerProvider().apply {
                        setDrmHttpDataSourceFactory(httpDataSourceFactory)
                    }
                }
                else -> null
            }
        } catch (t: Throwable) {
            AppLogger.error(
                category = LogCategory.STREAMING,
                component = "ClearKeyDRM",
                message = "Failed to initialize ClearKey DRM session manager",
                throwable = t
            )
            null
        }
    }

    private fun buildPlayer(
        customHeaders: Map<String, String> = emptyMap(),
        bufferMode: StreamBufferMode = currentBufferMode,
        isAudioContent: Boolean = false,
        drmLicenseType: String? = null,
        drmLicenseKey: String? = null
    ): ExoPlayer {
        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setKeepPostFor302Redirects(true)
            .setConnectTimeoutMs(18_000)
            .setReadTimeoutMs(25_000)

        val userAgent = customHeaders["User-Agent"] ?: "PrismPlay/${BuildConfig.VERSION_NAME} (Android)"
        httpDataSourceFactory.setUserAgent(userAgent)

        if (customHeaders.isNotEmpty()) {
            val headersMap = mutableMapOf<String, String>()
            customHeaders.forEach { (k, v) ->
                if (!k.equals("User-Agent", ignoreCase = true)) {
                    headersMap[k] = v
                }
            }
            if (headersMap.isNotEmpty()) {
                httpDataSourceFactory.setDefaultRequestProperties(headersMap)
            }
        }

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)

        val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))

        val drmProvider = buildDrmSessionManagerProvider(
            httpDataSourceFactory = httpDataSourceFactory,
            drmLicenseType = drmLicenseType,
            drmLicenseKey = drmLicenseKey
        )
        if (drmProvider != null) {
            mediaSourceFactory.setDrmSessionManagerProvider(drmProvider)
        }

        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(if (isAudioContent) C.AUDIO_CONTENT_TYPE_MUSIC else C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val newPlayer = ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(buildLoadControl(bufferMode))
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
            .build()

        setupPlayerListener(newPlayer)
        setupAnalyticsListener(newPlayer)
        PrismMediaSessionBridge.attachPlayer(newPlayer)
        return newPlayer
    }

    private fun setupPlayerListener(exoPlayer: ExoPlayer) {
        exoPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (isReleased) return
                val isBuffering = playbackState == Player.STATE_BUFFERING
                if (isBuffering && bufferingStartedAtMs == 0L) {
                    bufferingStartedAtMs = System.currentTimeMillis()
                    AppLogger.debug(
                        category = LogCategory.BUFFER,
                        component = "ExoPlayer",
                        message = "Buffering started",
                        positionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                        bufferedMs = (exoPlayer.bufferedPosition - exoPlayer.currentPosition).coerceAtLeast(0L)
                    )
                } else if (!isBuffering && bufferingStartedAtMs > 0L) {
                    val elapsed = System.currentTimeMillis() - bufferingStartedAtMs
                    bufferingStartedAtMs = 0L
                    AppLogger.info(
                        category = LogCategory.BUFFER,
                        component = "ExoPlayer",
                        message = "Buffering completed (${elapsed}ms)",
                        positionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                        bufferedMs = (exoPlayer.bufferedPosition - exoPlayer.currentPosition).coerceAtLeast(0L)
                    )
                }

                val exoDuration = exoPlayer.duration
                val validDuration = if (exoDuration > 0L && exoDuration != C.TIME_UNSET) {
                    exoDuration
                } else {
                    _uiState.value.durationMs
                }
                _uiState.update {
                    it.copy(
                        isBuffering = isBuffering,
                        durationMs = validDuration
                    )
                }
                if (playbackState == Player.STATE_READY) {
                    recoveryAttemptsForUri = 0
                    awaitingNetworkRecovery = false
                    refreshTrackInformation(exoPlayer.currentTracks)
                    attachOrUpdateAudioBooster(exoPlayer.audioSessionId)
                } else if (playbackState == Player.STATE_ENDED && exoPlayer.repeatMode == Player.REPEAT_MODE_OFF) {
                    AppLogger.info(
                        category = LogCategory.PLAYER,
                        component = "ExoPlayer",
                        message = "Media playback completed",
                        positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    )
                    onMediaCompleted?.invoke()
                }
                syncDiagnosticSnapshot()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (isReleased) return
                if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                    reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
                ) {
                    val pos = newPosition.positionMs.coerceAtLeast(0L)
                    lastSeekTimestampMs = System.currentTimeMillis()
                    _uiState.update { it.copy(currentPositionMs = pos) }
                    syncDiagnosticSnapshot()
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (!isReleased) attachOrUpdateAudioBooster(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isReleased) return
                _uiState.update { it.copy(isPlaying = isPlaying) }
                if (!isAppInBackground && (isPlaying || exoPlayer.playbackState == Player.STATE_BUFFERING)) {
                    startProgressPolling()
                } else {
                    stopProgressPolling()
                }
                syncDiagnosticSnapshot()
            }

            override fun onTracksChanged(tracks: Tracks) {
                if (!isReleased) {
                    refreshTrackInformation(tracks)
                    syncDiagnosticSnapshot()
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (isReleased) return
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val res = "${videoSize.width}x${videoSize.height}"
                    if (res != lastLoggedResolution) {
                        lastLoggedResolution = res
                        AppLogger.info(
                            category = LogCategory.STREAMING,
                            component = "ExoPlayer",
                            message = "Selected video resolution $res",
                            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        )
                    }
                    _uiState.update {
                        it.copy(
                            videoWidthPx = videoSize.width,
                            videoHeightPx = videoSize.height
                        )
                    }
                    syncDiagnosticSnapshot()
                }
            }

            override fun onCues(cueGroup: CueGroup) {
                if (isReleased) return
                val text = cueGroup.cues.mapNotNull { it.text?.toString() }
                    .filter { it.isNotBlank() }
                    .joinToString("\n")
                _uiState.update { it.copy(currentSubtitleText = text) }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (isReleased) return
                handlePlaybackError(exoPlayer, error)
            }
        })
    }

    private fun setupAnalyticsListener(exoPlayer: ExoPlayer) {
        exoPlayer.addAnalyticsListener(object : AnalyticsListener {
            override fun onDownstreamFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                mediaLoadData: MediaLoadData
            ) {
                if (isReleased) return
                val fmt = mediaLoadData.trackFormat ?: return
                if (mediaLoadData.trackType == C.TRACK_TYPE_VIDEO && fmt.height > 0) {
                    val kbps = if (fmt.bitrate > 0) "${fmt.bitrate / 1000}kbps" else "auto"
                    AppLogger.info(
                        category = LogCategory.STREAMING,
                        component = "ABR",
                        message = "Adaptive quality changed to ${fmt.width}x${fmt.height} ($kbps)",
                        details = "codec=${fmt.sampleMimeType ?: "--"}, limit=${currentQualityLimit.shortLabel}",
                        positionMs = eventTime.currentPlaybackPositionMs.coerceAtLeast(0L)
                    )
                }
            }

            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                AppLogger.info(
                    category = LogCategory.DECODER,
                    component = "VideoDecoder",
                    message = "Initialized $decoderName (${initializationDurationMs}ms)"
                )
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                AppLogger.info(
                    category = LogCategory.DECODER,
                    component = "AudioDecoder",
                    message = "Initialized $decoderName (${initializationDurationMs}ms)"
                )
            }

            override fun onLoadError(
                eventTime: AnalyticsListener.EventTime,
                loadEventInfo: LoadEventInfo,
                mediaLoadData: MediaLoadData,
                error: IOException,
                wasCanceled: Boolean
            ) {
                if (wasCanceled) return
                val httpCode = extractHttpResponseCode(error)
                val sanitized = UriSanitizer.sanitizeUrl(loadEventInfo.uri.toString())
                AppLogger.warn(
                    category = LogCategory.NETWORK,
                    component = "DataSource",
                    message = if (httpCode != null) "HTTP $httpCode load error" else "Stream chunk load error",
                    details = "uri=$sanitized, type=${error.javaClass.simpleName}: ${error.message.orEmpty()}",
                    positionMs = eventTime.currentPlaybackPositionMs.coerceAtLeast(0L)
                )
            }

            override fun onVideoCodecError(
                eventTime: AnalyticsListener.EventTime,
                videoCodecError: Exception
            ) {
                AppLogger.error(
                    category = LogCategory.DECODER,
                    component = "VideoCodec",
                    message = "Video codec error",
                    throwable = videoCodecError,
                    positionMs = eventTime.currentPlaybackPositionMs.coerceAtLeast(0L)
                )
            }

            override fun onAudioCodecError(
                eventTime: AnalyticsListener.EventTime,
                audioCodecError: Exception
            ) {
                AppLogger.error(
                    category = LogCategory.DECODER,
                    component = "AudioCodec",
                    message = "Audio codec error",
                    throwable = audioCodecError,
                    positionMs = eventTime.currentPlaybackPositionMs.coerceAtLeast(0L)
                )
            }

            override fun onAudioSinkError(
                eventTime: AnalyticsListener.EventTime,
                audioSinkError: Exception
            ) {
                AppLogger.error(
                    category = LogCategory.DECODER,
                    component = "AudioSink",
                    message = "Audio sink failure",
                    throwable = audioSinkError
                )
            }

            override fun onDroppedVideoFrames(
                eventTime: AnalyticsListener.EventTime,
                droppedFrames: Int,
                elapsedMs: Long
            ) {
                if (droppedFrames >= 15) {
                    AppLogger.warn(
                        category = LogCategory.PLAYER,
                        component = "VideoRenderer",
                        message = "Dropped $droppedFrames frames in ${elapsedMs}ms",
                        details = AppLogger.captureMemorySummary(context)
                    )
                }
            }
        })
    }

    private fun handlePlaybackError(exoPlayer: ExoPlayer, error: PlaybackException) {
        val cause = error.cause
        val httpCode = extractHttpResponseCode(error)
        val isOom = generateSequence(error as Throwable) { it.cause }.any { it is OutOfMemoryError }
        val resumePos = exoPlayer.currentPosition.takeIf { it > 0L } ?: _uiState.value.currentPositionMs

        if (isOom) {
            VideoThumbnailLoader.trimCache(aggressive = true)
            forceDecoderStepDown480p = true
            applyAdaptiveTrackConstraints()
            AppLogger.error(
                category = LogCategory.CRASH,
                component = "ExoPlayer",
                message = "OutOfMemoryError during playback",
                details = AppLogger.captureMemorySummary(context),
                throwable = error,
                positionMs = resumePos
            )
            _uiState.update {
                it.copy(
                    errorMessage = "Memory ran low while buffering high-resolution video. Quality has been capped to 480p — tap Retry to continue.",
                    isBuffering = false
                )
            }
            syncDiagnosticSnapshot()
            return
        }

        // 1. Live window drift recovery (HLS / DASH live streams)
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && recoveryAttemptsForUri < 2) {
            recoveryAttemptsForUri++
            AppLogger.warn(
                category = LogCategory.STREAMING,
                component = "Recovery",
                message = "Behind live window; seeking to default live position (attempt $recoveryAttemptsForUri)"
            )
            try {
                exoPlayer.seekToDefaultPosition()
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
                return
            } catch (_: Throwable) {
            }
        }

        // 2. HTTP 416 Range Not Satisfiable (invalid resume offset on some servers)
        if (httpCode == 416 && recoveryAttemptsForUri < 1) {
            recoveryAttemptsForUri++
            AppLogger.warn(
                category = LogCategory.NETWORK,
                component = "Recovery",
                message = "HTTP 416 Range Not Satisfiable — retrying from start (0ms)"
            )
            try {
                exoPlayer.seekTo(0L)
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
                return
            } catch (_: Throwable) {
            }
        }

        // 3. One-shot hardware decoder step-down to 480p safe profile
        if ((error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED) &&
            !forceDecoderStepDown480p &&
            recoveryAttemptsForUri < 2
        ) {
            recoveryAttemptsForUri++
            forceDecoderStepDown480p = true
            AppLogger.warn(
                category = LogCategory.DECODER,
                component = "Recovery",
                message = "Decoder error (${error.errorCodeName}) — stepping down adaptive cap to 480p and retrying",
                details = error.localizedMessage.orEmpty(),
                positionMs = resumePos
            )
            try {
                trackSelector.parameters = trackSelector.parameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .build()
                applyAdaptiveTrackConstraints()
                if (resumePos > 0L) exoPlayer.seekTo(resumePos)
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
                return
            } catch (_: Throwable) {
            }
        }

        val networkRelated = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            cause is UnknownHostException ||
            cause is SocketTimeoutException

        if (networkRelated && _uiState.value.isStream) {
            awaitingNetworkRecovery = true
        }

        val friendlyMsg = when {
            httpCode == 401 || httpCode == 403 ->
                "Access denied (HTTP $httpCode). Check stream headers or token."
            httpCode == 404 || httpCode == 410 ->
                "Stream resource was not found or expired (HTTP $httpCode)."
            httpCode != null && httpCode >= 500 ->
                "Streaming server error (HTTP $httpCode). Please try again shortly."
            httpCode != null ->
                "HTTP $httpCode error while loading media stream."
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                if (!isNetworkAvailable) {
                    "Internet connection lost. Playback will resume automatically when reconnected, or tap Retry."
                } else {
                    "Network connection failed or timed out. Tap Retry to reconnect."
                }
            error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                "Media file or stream could not be found."
            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ->
                "Media decoder failed for this stream format or resolution."
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
                "Unsupported video container or manifest format."
            error.errorCode == PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED ->
                "ClearKey DRM scheme is not supported for this stream."
            error.errorCode == PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED ->
                "DRM provisioning failed for this protected stream."
            error.errorCode == PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR ->
                "Invalid ClearKey DRM key or malformed encrypted stream content."
            error.errorCode == PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED ->
                "ClearKey DRM license acquisition failed. Verify the channel's license key or headers."
            error.errorCode == PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION ->
                "DRM operation disallowed for this protected channel."
            error.errorCode == PlaybackException.ERROR_CODE_DRM_SYSTEM_ERROR ->
                "DRM decryption system error occurred."
            error.errorCode == PlaybackException.ERROR_CODE_DRM_DEVICE_REVOKED ->
                "DRM credentials rejected by stream provider."
            error.errorCode == PlaybackException.ERROR_CODE_DRM_LICENSE_EXPIRED ->
                "DRM license for this channel has expired."
            else -> error.localizedMessage ?: "Playback interrupted (${error.errorCodeName})."
        }

        AppLogger.error(
            category = if (httpCode != null || networkRelated) LogCategory.NETWORK else LogCategory.PLAYER,
            component = "ExoPlayer",
            message = "PlaybackException [${error.errorCodeName}]${if (httpCode != null) " HTTP=$httpCode" else ""}",
            details = "$friendlyMsg | ${AppLogger.captureMemorySummary(context)}",
            throwable = error,
            positionMs = resumePos
        )

        _uiState.update { it.copy(errorMessage = friendlyMsg, isBuffering = false) }
        syncDiagnosticSnapshot()
    }

    private fun extractHttpResponseCode(t: Throwable?): Int? {
        return generateSequence(t) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
            ?.responseCode
    }

    private fun registerNetworkCallback() {
        val cm = connectivityManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val activeCaps = cm.getNetworkCapabilities(cm.activeNetwork)
                isNetworkAvailable = activeCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val wasOffline = !isNetworkAvailable
                    isNetworkAvailable = true
                    AppLogger.info(
                        category = LogCategory.NETWORK,
                        component = "Connectivity",
                        message = if (wasOffline) "Network connection restored" else "Network available"
                    )
                    if (awaitingNetworkRecovery && !isReleased) {
                        scope.launch {
                            val state = _uiState.value
                            if (state.uri.isNotBlank() && state.isStream) {
                                awaitingNetworkRecovery = false
                                AppLogger.info(
                                    category = LogCategory.STREAMING,
                                    component = "Recovery",
                                    message = "Auto-resuming buffered stream after network recovery",
                                    positionMs = state.currentPositionMs
                                )
                                retryPlayback()
                            }
                        }
                    }
                }

                override fun onLost(network: Network) {
                    isNetworkAvailable = false
                    AppLogger.warn(
                        category = LogCategory.NETWORK,
                        component = "Connectivity",
                        message = "Network connection lost"
                    )
                }
            }
            networkCallback = callback
            cm.registerNetworkCallback(request, callback)
        } catch (t: Throwable) {
            AppLogger.debug(
                category = LogCategory.NETWORK,
                component = "Connectivity",
                message = "NetworkCallback unavailable in current environment",
                details = t.message.orEmpty()
            )
        }
    }

    private fun unregisterNetworkCallback() {
        val cb = networkCallback ?: return
        networkCallback = null
        try {
            connectivityManager?.unregisterNetworkCallback(cb)
        } catch (_: Throwable) {
        }
    }

    internal fun formatNotificationTitle(rawTitle: String, uriString: String = ""): String {
        val collapsed = rawTitle.replace(Regex("\\s+"), " ").trim()
        val candidate = when {
            collapsed.isNotEmpty() &&
                !collapsed.startsWith("http://", ignoreCase = true) &&
                !collapsed.startsWith("https://", ignoreCase = true) &&
                !collapsed.startsWith("content://", ignoreCase = true) -> collapsed
            uriString.isNotBlank() -> {
                val strippedQuery = uriString.substringBefore('?').substringBefore('#').trimEnd('/')
                val lastSegment = strippedQuery.substringAfterLast('/').trim()
                if (lastSegment.isNotEmpty() && !lastSegment.equals("index.m3u8", ignoreCase = true) && !lastSegment.equals("manifest.mpd", ignoreCase = true)) {
                    Uri.decode(lastSegment).replace(Regex("\\s+"), " ").trim()
                } else {
                    collapsed
                }
            }
            else -> collapsed
        }
        return candidate.takeIf { it.isNotEmpty() } ?: "PrismPlay Media"
    }

    private fun buildMediaMetadata(
        title: String,
        isStream: Boolean,
        isAudio: Boolean,
        artworkBytes: ByteArray? = null,
        allowDefaultFallback: Boolean = true,
        uriString: String = ""
    ): MediaMetadata {
        val cleanTitle = formatNotificationTitle(title, uriString)
        val subtitle = when {
            isStream -> "PrismPlay • Network Stream"
            isAudio -> "PrismPlay • Hi-Res Audio"
            else -> "PrismPlay • Cinema Player"
        }
        val effectiveArtwork = artworkBytes?.takeIf { it.isNotEmpty() }
            ?: if (allowDefaultFallback) cachedDefaultArtworkBytes else null
        val builder = MediaMetadata.Builder()
            .setTitle(cleanTitle)
            .setDisplayTitle(cleanTitle)
            .setArtist(subtitle)
            .setSubtitle(subtitle)
        if (effectiveArtwork != null && effectiveArtwork.isNotEmpty()) {
            builder.setArtworkData(effectiveArtwork, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        return builder.build()
    }

    private fun bitmapToJpegBytes(bitmap: Bitmap): ByteArray? {
        return try {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        }
    }

    internal fun buildMediaItem(
        uriString: String,
        title: String = _uiState.value.title,
        isStream: Boolean = uriString.startsWith("http://") || uriString.startsWith("https://"),
        isAudio: Boolean = _uiState.value.isAudioOnlyMode,
        externalSubtitleUri: Uri? = null,
        externalSubtitleMime: String = MimeTypes.APPLICATION_SUBRIP,
        drmLicenseType: String? = activeDrmLicenseType,
        drmLicenseKey: String? = activeDrmLicenseKey,
        headers: Map<String, String> = activeHeaders
    ): MediaItem {
        val artworkBytes = thumbnailProvider.getImmediateArtworkBytes(
            uriString = uriString,
            title = title,
            isStream = isStream,
            isAudio = isAudio
        )
        val metadata = buildMediaMetadata(
            title = title,
            isStream = isStream,
            isAudio = isAudio,
            artworkBytes = artworkBytes,
            allowDefaultFallback = true,
            uriString = uriString
        )
        PrismMediaSessionBridge.updateMediaMetadata(metadata)

        val mediaItemBuilder = MediaItem.Builder()
            .setUri(uriString)
            .setMediaMetadata(metadata)

        val explicitMime = resolveStreamMimeType(uriString, drmLicenseType)
        if (explicitMime != null) {
            mediaItemBuilder.setMimeType(explicitMime)
        }

        if (IptvM3uParser.isClearKeyLicenseType(drmLicenseType) && !drmLicenseKey.isNullOrBlank()) {
            val trimmedKey = drmLicenseKey.trim()
            if (trimmedKey.startsWith("http://", ignoreCase = true) ||
                trimmedKey.startsWith("https://", ignoreCase = true)
            ) {
                val (cleanLicenseUri, inlineLicenseHeaders) = IptvM3uParser.splitInlinePipeHeaders(
                    rawUrl = trimmedKey,
                    preserveCase = true
                )
                val mergedLicenseHeaders = LinkedHashMap<String, String>().apply {
                    putAll(headers)
                    putAll(inlineLicenseHeaders)
                }
                val drmConfigBuilder = MediaItem.DrmConfiguration.Builder(C.CLEARKEY_UUID)
                    .setLicenseUri(cleanLicenseUri)
                if (mergedLicenseHeaders.isNotEmpty()) {
                    drmConfigBuilder.setLicenseRequestHeaders(mergedLicenseHeaders)
                }
                mediaItemBuilder.setDrmConfiguration(drmConfigBuilder.build())
            } else if (trimmedKey.startsWith("{")) {
                val drmConfig = MediaItem.DrmConfiguration.Builder(C.CLEARKEY_UUID).build()
                mediaItemBuilder.setDrmConfiguration(drmConfig)
            }
        }

        if (externalSubtitleUri != null) {
            val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(externalSubtitleUri)
                .setMimeType(externalSubtitleMime)
                .setLanguage("und")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            mediaItemBuilder.setSubtitleConfigurations(listOf(subtitleConfig))
        }
        return mediaItemBuilder.build()
    }

    private fun refreshNotificationArtworkAsync(
        uriString: String,
        title: String,
        isStream: Boolean,
        isAudio: Boolean,
        headers: Map<String, String>
    ) {
        notificationArtworkJob?.cancel()
        val immediateBytes = thumbnailProvider.getImmediateArtworkBytes(uriString, title, isStream, isAudio)
        safeUpdatePlaylistMetadata(
            buildMediaMetadata(
                title = title,
                isStream = isStream,
                isAudio = isAudio,
                artworkBytes = immediateBytes,
                uriString = uriString
            )
        )

        notificationArtworkJob = scope.launch {
            val enrichedBytes = thumbnailProvider.fetchArtwork(
                uriString = uriString,
                title = title,
                isStream = isStream,
                isAudio = isAudio,
                headers = headers
            ) ?: return@launch
            if (isReleased || _uiState.value.uri != uriString) return@launch
            safeUpdatePlaylistMetadata(
                buildMediaMetadata(
                    title = title,
                    isStream = isStream,
                    isAudio = isAudio,
                    artworkBytes = enrichedBytes,
                    uriString = uriString
                )
            )
        }
    }

    private fun safeUpdatePlaylistMetadata(metadata: MediaMetadata) {
        PrismMediaSessionBridge.updateMediaMetadata(metadata)
        try {
            if (!isReleased) {
                player.playlistMetadata = metadata
            }
        } catch (_: Throwable) {
        }
    }

    private fun recreatePlayerPreservingAudioType(
        isAudioContent: Boolean,
        headers: Map<String, String>,
        drmLicenseType: String? = activeDrmLicenseType,
        drmLicenseKey: String? = activeDrmLicenseKey
    ) {
        if (isReleased) return
        val oldPlayer = player
        releaseLoudnessEnhancer()
        PrismMediaSessionBridge.detachPlayer(oldPlayer)
        try {
            oldPlayer.stop()
            oldPlayer.release()
        } catch (t: Throwable) {
            AppLogger.warn(
                category = LogCategory.PLAYER,
                component = "ExoPlayer",
                message = "Non-fatal error releasing previous player instance",
                details = t.message.orEmpty()
            )
        }
        player = buildPlayer(
            customHeaders = headers,
            bufferMode = currentBufferMode,
            isAudioContent = isAudioContent,
            drmLicenseType = drmLicenseType,
            drmLicenseKey = drmLicenseKey
        )
    }

    fun setStreamingQualityLimit(limit: StreamingQualityLimit) {
        if (isReleased) return
        if (limit == currentQualityLimit) return
        currentQualityLimit = limit
        forceDecoderStepDown480p = false
        AppLogger.info(
            category = LogCategory.STREAMING,
            component = "QualityCap",
            message = "Updated streaming quality cap -> ${limit.label}"
        )
        if (_uiState.value.isAutoQuality) {
            applyAdaptiveTrackConstraints()
        }
        syncDiagnosticSnapshot()
    }

    /**
     * Switch anti-buffering strategy (Balanced, Low Internet, or Instant Start).
     * Avoids redundant player tear-down when the mode hasn't changed.
     */
    fun setStreamBufferMode(mode: StreamBufferMode) {
        if (isReleased) return
        if (mode == currentBufferMode) {
            applyAdaptiveTrackConstraints()
            return
        }
        currentBufferMode = mode
        applyAdaptiveTrackConstraints()

        AppLogger.info(
            category = LogCategory.BUFFER,
            component = "BufferConfig",
            message = "Switched buffer profile -> ${mode.label}"
        )

        val activeUri = _uiState.value.uri
        val resumePos = try {
            player.currentPosition.takeIf { it > 0L } ?: _uiState.value.currentPositionMs
        } catch (_: Throwable) {
            _uiState.value.currentPositionMs
        }
        val wasPlaying = try {
            player.playWhenReady
        } catch (_: Throwable) {
            false
        }
        val currentRepeat = try {
            player.repeatMode
        } catch (_: Throwable) {
            Player.REPEAT_MODE_OFF
        }
        val isMuted = _uiState.value.isMuted

        recreatePlayerPreservingAudioType(
            isAudioContent = _uiState.value.isAudioOnlyMode,
            headers = activeHeaders,
            drmLicenseType = activeDrmLicenseType,
            drmLicenseKey = activeDrmLicenseKey
        )
        player.repeatMode = currentRepeat
        player.volume = if (isMuted) 0f else 1f
        player.playbackParameters = PlaybackParameters(_uiState.value.playbackSpeed)
        player.setSeekParameters(if (_uiState.value.isStream) SeekParameters.CLOSEST_SYNC else SeekParameters.DEFAULT)

        if (activeUri.isNotBlank()) {
            val mediaItem = buildMediaItem(
                uriString = activeUri,
                title = _uiState.value.title,
                isStream = _uiState.value.isStream,
                isAudio = _uiState.value.isAudioOnlyMode,
                externalSubtitleUri = lastExternalSubtitleUri,
                externalSubtitleMime = lastExternalSubtitleMime,
                drmLicenseType = activeDrmLicenseType,
                drmLicenseKey = activeDrmLicenseKey,
                headers = activeHeaders
            )
            if (resumePos > 0L) {
                player.setMediaItem(mediaItem, resumePos)
            } else {
                player.setMediaItem(mediaItem)
            }
            player.prepare()
            player.playWhenReady = wasPlaying
            if (!isAppInBackground) startProgressPolling()
            refreshNotificationArtworkAsync(
                uriString = activeUri,
                title = _uiState.value.title,
                isStream = _uiState.value.isStream,
                isAudio = _uiState.value.isAudioOnlyMode,
                headers = activeHeaders
            )
        }
        syncDiagnosticSnapshot()
    }

    /**
     * Start playing a local or remote video with optional headers, ClearKey DRM config, and start position.
     */
    fun playMedia(
        uriString: String,
        title: String,
        startPositionMs: Long = 0L,
        headers: Map<String, String> = emptyMap(),
        drmLicenseType: String? = null,
        drmLicenseKey: String? = null,
        externalSubtitleUri: Uri? = null,
        externalSubtitleMime: String = MimeTypes.APPLICATION_SUBRIP,
        knownDurationMs: Long = 0L
    ) {
        if (isReleased) return
        val isStream = uriString.startsWith("http://", ignoreCase = true) ||
            uriString.startsWith("https://", ignoreCase = true) ||
            uriString.startsWith("rtsp://", ignoreCase = true) ||
            uriString.startsWith("rtmp://", ignoreCase = true)
        val isExplicitAudio = isLikelyAudioMedia(uriString, title)
        val safeStartPos = startPositionMs.coerceAtLeast(0L)
        val (resolvedDrmType, resolvedDrmKey) = resolveEffectiveDrm(drmLicenseType, drmLicenseKey)
        val protocol = if (IptvM3uParser.isClearKeyLicenseType(resolvedDrmType)) {
            "DASH+CLEARKEY"
        } else {
            UriSanitizer.detectProtocol(uriString)
        }
        val sanitized = UriSanitizer.sanitizeUrl(uriString)

        lastExternalSubtitleUri = externalSubtitleUri
        lastExternalSubtitleMime = externalSubtitleMime
        recoveryAttemptsForUri = 0
        awaitingNetworkRecovery = false
        forceDecoderStepDown480p = false
        bufferingStartedAtMs = 0L
        lastLoggedResolution = ""

        val effectiveDuration = if (knownDurationMs > 0L) {
            knownDurationMs
        } else if (uriString == _uiState.value.uri && _uiState.value.durationMs > 0L) {
            _uiState.value.durationMs
        } else {
            0L
        }

        AppLogger.info(
            category = LogCategory.STREAMING,
            component = "Playback",
            message = "Starting playback ($protocol)",
            details = "uri=$sanitized, title=$title, startPos=${safeStartPos}ms, dur=${effectiveDuration}ms, headers=${UriSanitizer.summarizeHeaderNames(headers)}, drm=${resolvedDrmType ?: "none"}, qualityLimit=${currentQualityLimit.shortLabel}",
            protocol = protocol,
            positionMs = safeStartPos
        )

        _uiState.update {
            it.copy(
                uri = uriString,
                title = title,
                isStream = isStream,
                errorMessage = null,
                isBuffering = true,
                currentPositionMs = safeStartPos,
                durationMs = effectiveDuration,
                bufferedPositionMs = 0L,
                videoWidthPx = 0,
                videoHeightPx = 0,
                audioTracks = emptyList(),
                subtitleTracks = emptyList(),
                videoTracks = emptyList(),
                currentSubtitleText = "",
                isAudioOnlyMode = isExplicitAudio,
                hasVideoTrack = !isExplicitAudio,
                isAutoQuality = true,
                volumePercent = readSystemVolumePercent()
            )
        }

        try {
            trackSelector.parameters = trackSelector.parameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                .build()
            applyAdaptiveTrackConstraints()

            val drmChanged = resolvedDrmType != activeDrmLicenseType || resolvedDrmKey != activeDrmLicenseKey
            if (headers != activeHeaders || drmChanged) {
                activeHeaders = headers
                activeDrmLicenseType = resolvedDrmType
                activeDrmLicenseKey = resolvedDrmKey
                recreatePlayerPreservingAudioType(
                    isAudioContent = isExplicitAudio,
                    headers = headers,
                    drmLicenseType = resolvedDrmType,
                    drmLicenseKey = resolvedDrmKey
                )
            }

            player.setSeekParameters(if (isStream) SeekParameters.CLOSEST_SYNC else SeekParameters.DEFAULT)

            val mediaItem = buildMediaItem(
                uriString = uriString,
                title = title,
                isStream = isStream,
                isAudio = isExplicitAudio,
                externalSubtitleUri = externalSubtitleUri,
                externalSubtitleMime = externalSubtitleMime,
                drmLicenseType = resolvedDrmType,
                drmLicenseKey = resolvedDrmKey,
                headers = headers
            )
            if (safeStartPos > 0L) {
                lastSeekTimestampMs = System.currentTimeMillis()
                player.setMediaItem(mediaItem, safeStartPos)
            } else {
                player.setMediaItem(mediaItem)
            }
            player.prepare()
            player.playWhenReady = true
            if (!isAppInBackground) startProgressPolling()
            PrismMediaSessionBridge.startPlaybackService(context)
            refreshNotificationArtworkAsync(
                uriString = uriString,
                title = title,
                isStream = isStream,
                isAudio = isExplicitAudio,
                headers = headers
            )
        } catch (oom: OutOfMemoryError) {
            VideoThumbnailLoader.trimCache(aggressive = true)
            AppLogger.error(
                category = LogCategory.CRASH,
                component = "Playback",
                message = "OutOfMemoryError preparing media",
                details = AppLogger.captureMemorySummary(context),
                throwable = oom
            )
            _uiState.update {
                it.copy(
                    errorMessage = "Insufficient memory to start playback. Close background apps and tap Retry.",
                    isBuffering = false
                )
            }
        } catch (t: Throwable) {
            AppLogger.error(
                category = LogCategory.PLAYER,
                component = "Playback",
                message = "Unexpected error preparing playback",
                throwable = t
            )
            _uiState.update {
                it.copy(
                    errorMessage = t.localizedMessage ?: "Failed to prepare media stream.",
                    isBuffering = false
                )
            }
        }
        syncDiagnosticSnapshot()
    }

    fun play() {
        if (isReleased) return
        if (_uiState.value.uri.isNotBlank()) {
            PrismMediaSessionBridge.startPlaybackService(context)
        }
        try {
            player.play()
        } catch (t: Throwable) {
            AppLogger.error(LogCategory.PLAYER, "ApexPlayerManager", "play() failed", throwable = t)
        }
    }

    fun pause() {
        if (isReleased) return
        try {
            player.pause()
        } catch (t: Throwable) {
            AppLogger.warn(LogCategory.PLAYER, "ApexPlayerManager", "pause() failed", t.message.orEmpty())
        }
    }

    fun stopPlaybackAndNotification() {
        if (isReleased) return
        notificationArtworkJob?.cancel()
        sleepTimerJob?.cancel()
        try {
            player.playWhenReady = false
            player.pause()
            player.stop()
            player.clearMediaItems()
        } catch (_: Throwable) {
        }
        stopProgressPolling()
        _uiState.update {
            it.copy(
                uri = "",
                title = "",
                isPlaying = false,
                isBuffering = false,
                hasVideoTrack = false,
                isTemporarySpeedActive = false,
                sleepTimerRemainingSec = null
            )
        }
        PrismMediaSessionBridge.stopPlaybackService(context)
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "ApexPlayerManager",
            message = "Playback and media notification stopped"
        )
        syncDiagnosticSnapshot()
    }

    fun togglePlayPause() {
        if (isReleased) return
        try {
            if (player.isPlaying) pause() else play()
        } catch (_: Throwable) {
        }
    }

    private fun resolveKnownDurationMs(): Long {
        val exoDur = try {
            player.duration
        } catch (_: Throwable) {
            C.TIME_UNSET
        }
        val validExoDur = if (exoDur > 0L && exoDur != C.TIME_UNSET) exoDur else 0L
        return maxOf(validExoDur, _uiState.value.durationMs)
    }

    fun seekTo(positionMs: Long) {
        if (isReleased) return
        val knownDuration = resolveKnownDurationMs()
        val safePos = if (knownDuration > 0L) {
            positionMs.coerceIn(0L, knownDuration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        lastSeekTimestampMs = System.currentTimeMillis()
        try {
            player.seekTo(safePos)
        } catch (t: Throwable) {
            AppLogger.warn(LogCategory.PLAYER, "ApexPlayerManager", "seekTo failed", t.message.orEmpty())
        }
        _uiState.update { current ->
            current.copy(
                currentPositionMs = safePos,
                durationMs = if (knownDuration > 0L) knownDuration else current.durationMs
            )
        }
    }

    fun seekBy(deltaMs: Long) {
        if (isReleased) return
        val basePos = if (System.currentTimeMillis() - lastSeekTimestampMs < 600L) {
            _uiState.value.currentPositionMs
        } else {
            try {
                player.currentPosition.coerceAtLeast(0L)
            } catch (_: Throwable) {
                _uiState.value.currentPositionMs
            }
        }
        val knownDuration = resolveKnownDurationMs()
        val target = if (knownDuration > 0L) {
            (basePos + deltaMs).coerceIn(0L, knownDuration)
        } else {
            (basePos + deltaMs).coerceAtLeast(0L)
        }
        seekTo(target)
    }

    /**
     * Frame-by-frame stepping (+/- 40ms) while paused.
     */
    fun stepFrame(forward: Boolean) {
        if (isReleased) return
        if (player.isPlaying) pause()
        val delta = if (forward) 42L else -42L
        seekBy(delta)
    }

    fun setPlaybackSpeed(speed: Float) {
        if (isReleased) return
        savedSpeed = speed
        try {
            player.playbackParameters = PlaybackParameters(speed)
        } catch (_: Throwable) {
        }
        _uiState.update {
            it.copy(
                playbackSpeed = speed,
                isTemporarySpeedActive = false,
                isTemporarySpeedLocked = false
            )
        }
    }

    fun setTemporarySpeedActive(
        active: Boolean,
        temporarySpeed: Float = 2.0f,
        locked: Boolean = false
    ) {
        if (isReleased) return
        if (active) {
            if (!_uiState.value.isTemporarySpeedActive) {
                savedSpeed = _uiState.value.playbackSpeed
            }
            try {
                player.playbackParameters = PlaybackParameters(temporarySpeed)
            } catch (_: Throwable) {
            }
            _uiState.update {
                it.copy(
                    isTemporarySpeedActive = true,
                    isTemporarySpeedLocked = locked || it.isTemporarySpeedLocked,
                    temporarySpeedValue = temporarySpeed
                )
            }
        } else {
            val restoredSpeed = savedSpeed
            try {
                player.playbackParameters = PlaybackParameters(restoredSpeed)
            } catch (_: Throwable) {
            }
            _uiState.update {
                it.copy(
                    isTemporarySpeedActive = false,
                    isTemporarySpeedLocked = false,
                    playbackSpeed = restoredSpeed
                )
            }
        }
    }

    fun setTemporarySpeedLocked(
        locked: Boolean,
        temporarySpeed: Float = _uiState.value.temporarySpeedValue
    ) {
        if (isReleased) return
        if (locked) {
            setTemporarySpeedActive(
                active = true,
                temporarySpeed = temporarySpeed,
                locked = true
            )
            _uiState.update { it.copy(isTemporarySpeedLocked = true) }
        } else {
            setTemporarySpeedActive(
                active = false,
                temporarySpeed = temporarySpeed,
                locked = false
            )
        }
    }

    fun setTemporarySpeedValue(speed: Float) {
        _uiState.update { it.copy(temporarySpeedValue = speed) }
    }

    fun setSubtitleFontSize(sizeSp: Int) {
        _uiState.update { it.copy(subtitleFontSizeSp = sizeSp) }
    }

    fun retryPlayback() {
        if (isReleased) return
        val currentUri = _uiState.value.uri
        if (currentUri.isNotBlank()) {
            val pos = _uiState.value.currentPositionMs
            _uiState.update { it.copy(errorMessage = null, isBuffering = true) }
            AppLogger.info(
                category = LogCategory.STREAMING,
                component = "Recovery",
                message = "Manual/auto playback retry requested",
                positionMs = pos
            )
            try {
                if (pos > 0) player.seekTo(pos)
                player.prepare()
                player.playWhenReady = true
                PrismMediaSessionBridge.startPlaybackService(context)
            } catch (t: Throwable) {
                AppLogger.error(LogCategory.PLAYER, "Recovery", "retryPlayback failed", throwable = t)
                _uiState.update {
                    it.copy(
                        isBuffering = false,
                        errorMessage = t.localizedMessage ?: "Retry failed."
                    )
                }
            }
        }
        syncDiagnosticSnapshot()
    }

    fun setAspectRatio(mode: AspectRatioMode) {
        _uiState.update { it.copy(aspectRatio = mode) }
    }

    fun setRepeatOption(option: RepeatOption) {
        if (!isReleased) {
            player.repeatMode = option.exoMode
        }
        _uiState.update { it.copy(repeatOption = option) }
    }

    fun setLocked(locked: Boolean) {
        _uiState.update { it.copy(isLocked = locked) }
    }

    fun setRotationLocked(locked: Boolean) {
        _uiState.update { it.copy(isRotationLocked = locked) }
    }

    fun toggleRotationLocked() {
        _uiState.update { it.copy(isRotationLocked = !it.isRotationLocked) }
    }

    fun toggleNightMode() {
        _uiState.update { it.copy(isNightMode = !it.isNightMode) }
    }

    fun setAudioOnlyMode(enabled: Boolean) {
        if (isReleased) return
        try {
            trackSelector.parameters = trackSelector.parameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, enabled)
                .build()
            _uiState.update { it.copy(isAudioOnlyMode = enabled) }
            AppLogger.info(
                category = LogCategory.TRACK,
                component = "TrackSelector",
                message = "Audio-only background mode set to $enabled"
            )
        } catch (t: Throwable) {
            AppLogger.error(LogCategory.TRACK, "TrackSelector", "setAudioOnlyMode failed", throwable = t)
        }
        syncDiagnosticSnapshot()
    }

    fun toggleAudioOnlyMode() {
        setAudioOnlyMode(!_uiState.value.isAudioOnlyMode)
    }

    fun toggleMute() {
        if (isReleased) return
        val currentlyMuted = _uiState.value.isMuted
        val newMute = !currentlyMuted
        player.volume = if (newMute) 0f else 1f
        _uiState.update { it.copy(isMuted = newMute) }
        applyBoosterGain()
    }

    fun setAudioBoostPercent(percent: Int) {
        val clamped = percent.coerceIn(100, 200)
        _uiState.update { it.copy(audioBoostPercent = clamped) }
        if (!isReleased) attachOrUpdateAudioBooster()
    }

    fun setVolumePercent(percent: Float) {
        if (isReleased) return
        val clamped = percent.coerceIn(0f, 2f)
        val streamRatio = clamped.coerceIn(0f, 1f)
        audioManager?.let { am ->
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = Math.round(streamRatio * max).coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
        val boostPct = if (clamped > 1f) {
            (100 + ((clamped - 1f) * 100f).roundToInt()).coerceIn(100, 200)
        } else {
            100
        }
        player.volume = if (streamRatio == 0f) 0f else 1f
        _uiState.update {
            it.copy(
                volumePercent = streamRatio,
                audioBoostPercent = boostPct,
                isMuted = streamRatio == 0f
            )
        }
        attachOrUpdateAudioBooster()
    }

    private fun attachOrUpdateAudioBooster(sessionId: Int = player.audioSessionId) {
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) {
            releaseLoudnessEnhancer()
            return
        }
        if (attachedAudioSessionId != sessionId || loudnessEnhancer == null) {
            releaseLoudnessEnhancer()
            try {
                loudnessEnhancer = LoudnessEnhancer(sessionId)
                attachedAudioSessionId = sessionId
            } catch (_: Throwable) {
                loudnessEnhancer = null
                attachedAudioSessionId = C.AUDIO_SESSION_ID_UNSET
                return
            }
        }
        applyBoosterGain()
    }

    private fun applyBoosterGain() {
        val enhancer = loudnessEnhancer ?: return
        val state = _uiState.value
        val boostPct = state.audioBoostPercent.coerceIn(100, 200)
        val active = boostPct > 100 && !state.isMuted
        val gainMb = if (active) ((boostPct - 100) * 15) else 0
        try {
            enhancer.setTargetGain(gainMb)
            enhancer.enabled = active
        } catch (_: Throwable) {
        }
    }

    private fun releaseLoudnessEnhancer() {
        try {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
        } catch (_: Throwable) {
        }
        loudnessEnhancer = null
        attachedAudioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    fun setBrightnessPercent(percent: Float) {
        if (_uiState.value.isNightMode) {
            val clampedNight = percent.coerceIn(0.05f, 0.95f)
            _uiState.update { it.copy(nightModeBrightness = clampedNight) }
        } else {
            val clamped = percent.coerceIn(0.01f, 1f)
            _uiState.update { it.copy(brightnessPercent = clamped) }
        }
    }

    // A-B Repeat Controls
    fun setPointA() {
        if (isReleased) return
        val current = player.currentPosition
        _uiState.update {
            it.copy(
                abRepeat = it.abRepeat.copy(
                    enabled = true,
                    pointA = current
                )
            )
        }
    }

    fun setPointB() {
        if (isReleased) return
        val current = player.currentPosition
        _uiState.update {
            it.copy(
                abRepeat = it.abRepeat.copy(
                    enabled = true,
                    pointB = current
                )
            )
        }
    }

    fun clearABRepeat() {
        _uiState.update { it.copy(abRepeat = ABRepeatState()) }
    }

    // Audio & Subtitle Track Selection (guarded against codec/track switch crashes)
    fun selectAudioTrack(trackItem: AudioTrackItem) {
        if (isReleased) return
        try {
            val tracks = player.currentTracks
            for ((groupIndex, group) in tracks.groups.withIndex()) {
                if (group.type == C.TRACK_TYPE_AUDIO && groupIndex >= 0) {
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val fallbackId = "audio_${groupIndex}_$i"
                        if (format.id == trackItem.id ||
                            fallbackId == trackItem.id ||
                            (format.label == trackItem.name && format.language == trackItem.language)
                        ) {
                            trackSelector.parameters = trackSelector.parameters.buildUpon()
                                .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                                .build()
                            AppLogger.info(
                                category = LogCategory.TRACK,
                                component = "AudioTrack",
                                message = "Switched audio track -> ${trackItem.name} (${trackItem.language ?: "auto"})"
                            )
                            refreshTrackInformation(player.currentTracks)
                            syncDiagnosticSnapshot()
                            return
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            AppLogger.error(LogCategory.TRACK, "AudioTrack", "Failed switching audio track", throwable = t)
        }
    }

    fun selectSubtitleTrack(trackItem: SubtitleTrackItem?) {
        if (isReleased) return
        try {
            if (trackItem == null) {
                trackSelector.parameters = trackSelector.parameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                AppLogger.info(
                    category = LogCategory.TRACK,
                    component = "SubtitleTrack",
                    message = "Subtitles turned off"
                )
            } else {
                val tracks = player.currentTracks
                for ((groupIndex, group) in tracks.groups.withIndex()) {
                    if (group.type == C.TRACK_TYPE_TEXT) {
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            val fallbackId = "sub_${groupIndex}_$i"
                            if (format.id == trackItem.id || fallbackId == trackItem.id || format.label == trackItem.name) {
                                trackSelector.parameters = trackSelector.parameters.buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                                    .build()
                                AppLogger.info(
                                    category = LogCategory.TRACK,
                                    component = "SubtitleTrack",
                                    message = "Switched subtitle track -> ${trackItem.name} (${trackItem.language ?: "auto"})"
                                )
                                refreshTrackInformation(player.currentTracks)
                                syncDiagnosticSnapshot()
                                return
                            }
                        }
                    }
                }
            }
            refreshTrackInformation(player.currentTracks)
        } catch (t: Throwable) {
            AppLogger.error(LogCategory.TRACK, "SubtitleTrack", "Failed switching subtitle track", throwable = t)
        }
        syncDiagnosticSnapshot()
    }

    fun addExternalSubtitle(uri: Uri, mimeType: String = MimeTypes.APPLICATION_SUBRIP) {
        if (isReleased) return
        val currentPos = player.currentPosition
        val currentMediaItem = player.currentMediaItem ?: return
        val currentUri = currentMediaItem.localConfiguration?.uri?.toString() ?: _uiState.value.uri

        playMedia(
            uriString = currentUri,
            title = _uiState.value.title,
            startPositionMs = currentPos,
            headers = activeHeaders,
            drmLicenseType = activeDrmLicenseType,
            drmLicenseKey = activeDrmLicenseKey,
            externalSubtitleUri = uri,
            externalSubtitleMime = mimeType
        )
    }

    // Video Resolution Selection (preserves configured adaptive cap on Auto)
    fun selectVideoQuality(videoTrack: VideoTrackItem?) {
        if (isReleased) return
        try {
            if (videoTrack == null) {
                trackSelector.parameters = trackSelector.parameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .build()
                applyAdaptiveTrackConstraints()
                _uiState.update { it.copy(isAutoQuality = true) }
                AppLogger.info(
                    category = LogCategory.TRACK,
                    component = "Quality",
                    message = "Switched video quality -> Auto (cap=${currentQualityLimit.shortLabel})"
                )
            } else {
                val tracks = player.currentTracks
                for (group in tracks.groups) {
                    if (group.type == C.TRACK_TYPE_VIDEO) {
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            if (format.height == videoTrack.height && format.width == videoTrack.width) {
                                trackSelector.parameters = trackSelector.parameters.buildUpon()
                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                                    .build()
                                _uiState.update { it.copy(isAutoQuality = false) }
                                AppLogger.info(
                                    category = LogCategory.TRACK,
                                    component = "Quality",
                                    message = "Locked manual video quality -> ${videoTrack.height}p"
                                )
                                refreshTrackInformation(player.currentTracks)
                                syncDiagnosticSnapshot()
                                return
                            }
                        }
                    }
                }
            }
            refreshTrackInformation(player.currentTracks)
        } catch (t: Throwable) {
            AppLogger.error(LogCategory.TRACK, "Quality", "Failed switching video quality", throwable = t)
        }
        syncDiagnosticSnapshot()
    }

    fun adjustAudioDelay(deltaMs: Long) {
        _uiState.update { it.copy(audioDelayMs = it.audioDelayMs + deltaMs) }
    }

    fun adjustSubtitleDelay(deltaMs: Long) {
        _uiState.update { it.copy(subtitleDelayMs = it.subtitleDelayMs + deltaMs) }
    }

    fun setSleepTimer(durationMinutes: Int) {
        if (durationMinutes <= 0) {
            cancelSleepTimer()
        } else {
            startSleepTimerSeconds(durationMinutes * 60L)
        }
    }

    fun startCustomSleepTimer(hours: Int, minutes: Int) {
        val safeHours = hours.coerceIn(0, 24)
        val safeMinutes = minutes.coerceIn(0, 59)
        val totalSec = safeHours * 3600L + safeMinutes * 60L
        if (totalSec <= 0L) {
            cancelSleepTimer()
        } else {
            startSleepTimerSeconds(totalSec)
        }
    }

    fun startSleepTimerSeconds(totalSeconds: Long) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (totalSeconds <= 0L) {
            _uiState.update {
                it.copy(
                    sleepTimerRemainingSec = null,
                    sleepTimerTotalSec = 0L,
                    sleepTimerIsPaused = false
                )
            }
            return
        }

        val clampedTotal = totalSeconds.coerceIn(1L, 24L * 3600L)
        _uiState.update {
            it.copy(
                sleepTimerRemainingSec = clampedTotal,
                sleepTimerTotalSec = clampedTotal,
                sleepTimerIsPaused = false
            )
        }
        launchSleepTimerTicker()
    }

    private fun launchSleepTimerTicker() {
        sleepTimerJob?.cancel()
        sleepTimerJob = scope.launch {
            while (isActive) {
                val currentRemaining = _uiState.value.sleepTimerRemainingSec ?: break
                if (currentRemaining <= 0L) break
                delay(1000L)
                val latestState = _uiState.value
                val rem = latestState.sleepTimerRemainingSec ?: break
                if (!latestState.sleepTimerIsPaused) {
                    val nextRem = rem - 1L
                    if (nextRem <= 0L) {
                        _uiState.update {
                            it.copy(
                                sleepTimerRemainingSec = null,
                                sleepTimerTotalSec = 0L,
                                sleepTimerIsPaused = false
                            )
                        }
                        pause()
                        return@launch
                    } else {
                        _uiState.update { it.copy(sleepTimerRemainingSec = nextRem) }
                    }
                }
            }
        }
    }

    fun pauseSleepTimer() {
        if (_uiState.value.sleepTimerRemainingSec != null) {
            _uiState.update { it.copy(sleepTimerIsPaused = true) }
        }
    }

    fun resumeSleepTimer() {
        if (_uiState.value.sleepTimerRemainingSec != null) {
            _uiState.update { it.copy(sleepTimerIsPaused = false) }
            if (sleepTimerJob?.isActive != true) {
                launchSleepTimerTicker()
            }
        }
    }

    fun togglePauseSleepTimer() {
        if (_uiState.value.sleepTimerRemainingSec == null) return
        if (_uiState.value.sleepTimerIsPaused) {
            resumeSleepTimer()
        } else {
            pauseSleepTimer()
        }
    }

    fun resetSleepTimer() {
        val total = _uiState.value.sleepTimerTotalSec
        if (total > 0L) {
            startSleepTimerSeconds(total)
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _uiState.update {
            it.copy(
                sleepTimerRemainingSec = null,
                sleepTimerTotalSec = 0L,
                sleepTimerIsPaused = false
            )
        }
    }

    internal fun advanceSleepTimerBySeconds(seconds: Long) {
        val current = _uiState.value.sleepTimerRemainingSec ?: return
        if (_uiState.value.sleepTimerIsPaused || seconds <= 0L) return
        val next = current - seconds
        if (next <= 0L) {
            cancelSleepTimer()
            pause()
        } else {
            _uiState.update { it.copy(sleepTimerRemainingSec = next) }
        }
    }

    fun clearErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
        syncDiagnosticSnapshot()
    }

    fun onAppBackgrounded(inPip: Boolean) {
        isAppInBackground = true
        val state = _uiState.value
        AppLogger.info(
            category = LogCategory.LIFECYCLE,
            component = "Lifecycle",
            message = "Activity entered background (inPiP=$inPip, audioOnly=${state.isAudioOnlyMode})"
        )
        stopProgressPolling()
        if (!inPip && !state.isAudioOnlyMode && !isReleased) {
            pause()
        }
        syncDiagnosticSnapshot()
    }

    fun onAppForegrounded() {
        isAppInBackground = false
        AppLogger.info(
            category = LogCategory.LIFECYCLE,
            component = "Lifecycle",
            message = "Activity returned to foreground"
        )
        val state = _uiState.value
        if (state.uri.isNotBlank() && !isLikelyAudioMedia(state.uri, state.title) && state.isAudioOnlyMode) {
            setAudioOnlyMode(false)
        }
        if (!isReleased && (_uiState.value.isPlaying || _uiState.value.isBuffering)) {
            startProgressPolling()
        }
        syncDiagnosticSnapshot()
    }

    fun onTrimMemory(level: Int) {
        val aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        VideoThumbnailLoader.trimCache(aggressive)
        AppLogger.warn(
            category = LogCategory.SYSTEM,
            component = "MemoryTrim",
            message = "System requested memory trim (level=$level, aggressive=$aggressive)",
            details = AppLogger.captureMemorySummary(context)
        )
    }

    private fun refreshTrackInformation(tracks: Tracks) {
        val audioList = mutableListOf<AudioTrackItem>()
        val subList = mutableListOf<SubtitleTrackItem>()
        val videoList = mutableListOf<VideoTrackItem>()

        for ((groupIndex, group) in tracks.groups.withIndex()) {
            when (group.type) {
                C.TRACK_TYPE_AUDIO -> {
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val codecTag = formatAudioCodecLabel(format.sampleMimeType)
                        val trackName = format.label
                            ?: format.language
                            ?: codecTag.takeIf { it != "--" }?.let { "$it Audio ${audioList.size + 1}" }
                            ?: "Audio Track ${audioList.size + 1}"
                        audioList.add(
                            AudioTrackItem(
                                id = format.id ?: "audio_${groupIndex}_$i",
                                name = trackName,
                                language = format.language,
                                format = format,
                                isSelected = group.isTrackSelected(i)
                            )
                        )
                    }
                }
                C.TRACK_TYPE_TEXT -> {
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val name = format.label ?: format.language ?: "Subtitle ${subList.size + 1}"
                        subList.add(
                            SubtitleTrackItem(
                                id = format.id ?: "sub_${groupIndex}_$i",
                                name = name,
                                language = format.language,
                                isSelected = group.isTrackSelected(i)
                            )
                        )
                    }
                }
                C.TRACK_TYPE_VIDEO -> {
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        if (format.height > 0) {
                            val label = "${format.height}p" + (if (format.bitrate > 0) " (${format.bitrate / 1000} kbps)" else "")
                            videoList.add(
                                VideoTrackItem(
                                    id = format.id ?: "video_${groupIndex}_$i",
                                    width = format.width,
                                    height = format.height,
                                    bitrate = format.bitrate,
                                    label = label,
                                    isSelected = group.isTrackSelected(i)
                                )
                            )
                        }
                    }
                }
            }
        }

        val uniqueVideoTracks = videoList.distinctBy { it.height }.sortedByDescending { it.height }
        val hasVideo = uniqueVideoTracks.isNotEmpty() || _uiState.value.videoWidthPx > 0

        val videoFormat = try { player.videoFormat } catch (_: Throwable) { null }
        val audioFormat = try { player.audioFormat } catch (_: Throwable) { null }
        val audioCodec = formatAudioCodecLabel(audioFormat?.sampleMimeType)
        val sampleRateLabel = if (audioFormat != null && audioFormat.sampleRate > 0) {
            " • ${audioFormat.sampleRate / 1000}kHz"
        } else ""
        val effectiveBitrate = when {
            videoFormat != null && videoFormat.bitrate > 0 -> videoFormat.bitrate / 1000
            audioFormat != null && audioFormat.bitrate > 0 -> audioFormat.bitrate / 1000
            else -> 0
        }
        val bufferedLead = try {
            (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
        } catch (_: Throwable) {
            0L
        }

        val stats = PlaybackStats(
            resolution = if (videoFormat != null && videoFormat.width > 0) "${videoFormat.width}x${videoFormat.height}" else if (!hasVideo && audioList.isNotEmpty()) "AUDIO" else "--",
            codec = videoFormat?.sampleMimeType?.substringAfter("/")?.uppercase() ?: audioCodec,
            bitrateKbps = effectiveBitrate,
            audioFormat = "$audioCodec$sampleRateLabel",
            bufferedDurationMs = bufferedLead,
            droppedFrames = 0
        )

        _uiState.update { current ->
            val autoAudioOnly = !hasVideo && audioList.isNotEmpty()
            current.copy(
                audioTracks = audioList,
                subtitleTracks = subList,
                videoTracks = uniqueVideoTracks,
                hasVideoTrack = hasVideo,
                isAudioOnlyMode = current.isAudioOnlyMode || autoAudioOnly,
                stats = stats
            )
        }
    }

    private fun isLikelyAudioMedia(uriString: String, title: String): Boolean {
        val lowerUri = uriString.substringBefore("?").lowercase()
        val lowerTitle = title.lowercase()
        val audioExtensions = listOf(
            ".mp3", ".aac", ".m4a", ".flac", ".wav", ".ogg", ".oga",
            ".opus", ".wma", ".amr", ".aiff", ".aif", ".alac", ".mka",
            ".weba", ".ac3", ".eac3", ".ec3", ".dts", ".mid", ".midi", ".spx"
        )
        if (audioExtensions.any { lowerUri.endsWith(it) || lowerTitle.endsWith(it) }) {
            return true
        }
        return try {
            val mime = context.contentResolver.getType(Uri.parse(uriString))
            mime?.startsWith("audio/") == true
        } catch (_: Exception) {
            false
        }
    }

    private fun startProgressPolling() {
        if (isReleased) return
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive && !isReleased) {
                val rawPos = try {
                    player.currentPosition.coerceAtLeast(0L)
                } catch (_: Throwable) {
                    0L
                }
                val recentlySeeked = (System.currentTimeMillis() - lastSeekTimestampMs) < 1200L
                val isSeekingBuffering = recentlySeeked && try {
                    player.playbackState == Player.STATE_BUFFERING
                } catch (_: Throwable) {
                    false
                }
                val current = if (isSeekingBuffering && rawPos == 0L && _uiState.value.currentPositionMs > 0L) {
                    _uiState.value.currentPositionMs
                } else {
                    rawPos
                }
                val duration = resolveKnownDurationMs()
                val buffered = try {
                    player.bufferedPosition.coerceAtLeast(0L)
                } catch (_: Throwable) {
                    0L
                }

                val ab = _uiState.value.abRepeat
                if (ab.enabled && ab.pointA != null && ab.pointB != null && ab.pointB > ab.pointA) {
                    if (current >= ab.pointB) {
                        seekTo(ab.pointA)
                    }
                }

                _uiState.update {
                    it.copy(
                        currentPositionMs = current,
                        durationMs = duration,
                        bufferedPositionMs = buffered,
                        stats = it.stats.copy(
                            bufferedDurationMs = (buffered - current).coerceAtLeast(0L)
                        )
                    )
                }
                syncDiagnosticSnapshot()
                delay(250L)
            }
        }
    }

    private fun stopProgressPolling() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun syncDiagnosticSnapshot() {
        val state = _uiState.value
        AppLogger.updatePlaybackSnapshot(
            PlaybackDiagnosticSnapshot(
                sanitizedUri = UriSanitizer.sanitizeUrl(state.uri),
                mediaTitle = state.title,
                protocol = if (state.uri.isBlank()) "" else UriSanitizer.detectProtocol(state.uri),
                isStream = state.isStream,
                isPlaying = state.isPlaying,
                isBuffering = state.isBuffering,
                positionMs = state.currentPositionMs,
                durationMs = state.durationMs,
                bufferedMs = state.stats.bufferedDurationMs,
                resolution = state.stats.resolution,
                videoCodec = state.stats.codec,
                audioFormat = state.stats.audioFormat,
                bufferMode = currentBufferMode.name,
                qualityLimit = if (forceDecoderStepDown480p) "480p_SAFE_FALLBACK" else currentQualityLimit.name,
                isAudioOnlyMode = state.isAudioOnlyMode,
                lastError = state.errorMessage
            )
        )
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        unregisterNetworkCallback()
        notificationArtworkJob?.cancel()
        stopProgressPolling()
        sleepTimerJob?.cancel()
        releaseLoudnessEnhancer()
        PrismMediaSessionBridge.detachPlayer(player)
        PrismMediaSessionBridge.setExternalStopCallback(null)
        PrismMediaSessionBridge.stopPlaybackService(context)
        try {
            player.release()
        } catch (_: Throwable) {
        }
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "ApexPlayerManager",
            message = "Player released cleanly"
        )
        scope.cancel()
    }
}
