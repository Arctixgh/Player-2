package com.prismplay.player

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
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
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
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.extractor.DefaultExtractorsFactory
import com.prismplay.BuildConfig
import com.prismplay.R
import com.prismplay.data.preferences.StreamBufferMode
import com.prismplay.data.preferences.StreamingQualityLimit
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import com.prismplay.diagnostics.PlaybackDiagnosticSnapshot
import com.prismplay.diagnostics.UriSanitizer
import com.prismplay.iptv.IptvM3uParser
import com.prismplay.streaming.DetectedMediaFormat
import com.prismplay.streaming.DrmPreparationResult
import com.prismplay.streaming.DrmSchemeType
import com.prismplay.streaming.DrmSupportManager
import com.prismplay.streaming.MediaFormatDetector
import com.prismplay.streaming.PlaybackErrorCategory
import com.prismplay.streaming.PlaybackErrorClassifier
import com.prismplay.streaming.ResolvedStreamPlan
import com.prismplay.streaming.StreamingHttpClientFactory
import com.prismplay.ui.components.VideoThumbnailLoader
import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil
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
    private var currentDecoderPreference: DecoderPreference = DecoderPreference.AUTO
    private val audioDiscontinuityThrottle = DiscontinuityThrottle()
    private var defaultSubtitlesEnabled: Boolean = true
    private var preferredAudioLanguageCode: String = ""
    private var preferredSubtitleLanguageCode: String = ""
    private var forceDecoderStepDown480p: Boolean = false
    private var activeHeaders: Map<String, String> = emptyMap()
    val activeHeadersMap: Map<String, String> get() = activeHeaders
    private var activeDrmLicenseType: String? = null
    private var activeDrmLicenseKey: String? = null
    private var activeDrmLicenseHeaders: Map<String, String> = emptyMap()
    private var activeExplicitMimeType: String? = null
    private var activeResolvedPlan: ResolvedStreamPlan? = null
    private var activeOriginUrl: String = ""
    private var activeArtworkUrl: String? = null
    private var lastExternalSubtitleUri: Uri? = null
    private var lastExternalSubtitleMime: String = MimeTypes.APPLICATION_SUBRIP
    private var lastSeekTimestampMs: Long = 0L
    private var pendingResumePositionMs: Long = 0L

    private var bufferingStartedAtMs: Long = 0L
    private var lastLoggedResolution: String = ""
    private var droppedFramesTotal: Int = 0
    private var activeVideoDecoderName: String = ""
    private var activeAudioDecoderName: String = ""
    private var lastFpsSampleTimeMs: Long = 0L
    private var lastRenderedFrameCount: Int = 0
    private var measuredFpsValue: Float = 0f
    private var recoveryAttemptsForUri: Int = 0
    private var liveRecoveryJob: Job? = null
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
    private val equalizerDspController = AudioEqualizerDspController()
    private var attachedAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var hasExplicitBrightnessOverride: Boolean = false

    var onMediaCompleted: (() -> Unit)? = null
    var onSleepTimerExpired: (() -> Unit)? = null
    var onExternalPlaybackClosed: (() -> Unit)? = null
    var onUserPlaybackInteraction: (() -> Unit)? = null
    var onSeekCommitted: ((Long) -> Unit)? = null
    var onEqualizerStateChanged: ((EqualizerState) -> Unit)? = null
    var onAudioLanguageSelected: ((String) -> Unit)? = null

    internal var elapsedRealtimeMsProvider: () -> Long = { SystemClock.elapsedRealtime() }
    private var lastTogglePlayPauseTimestampMs: Long = 0L
    private val sleepTimerGeneration = AtomicLong(0L)
    private var lastExpiredSleepTimerGen: Long = -1L
    private var sleepTimerDeadlineElapsedMs: Long = 0L
    private var sleepTimerPausedRemainingMs: Long = 0L
    private var sleepTimerSavedRepeatOption: RepeatOption? = null

    @Volatile
    private var isManualStopRequested: Boolean = false
    @Volatile
    private var completionDispatchedForCurrentRun: Boolean = false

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
        drmLicenseType: String?,
        explicitMimeType: String? = activeExplicitMimeType
    ): String? {
        if (!explicitMimeType.isNullOrBlank()) {
            return explicitMimeType
        }
        val detected = MediaFormatDetector.detectFromUrlOnly(uriString)
        if (detected.media3MimeType != null) {
            return detected.media3MimeType
        }
        val cleanPath = uriString.substringBefore("?").substringBefore("#").lowercase(Locale.US)
        if (IptvM3uParser.isClearKeyLicenseType(drmLicenseType) &&
            !cleanPath.endsWith(".m3u8") &&
            !cleanPath.endsWith(".ts") &&
            !cleanPath.endsWith(".mp4") &&
            !cleanPath.endsWith(".mkv") &&
            !cleanPath.endsWith(".webm")
        ) {
            return MimeTypes.APPLICATION_MPD
        }
        return null
    }

    private fun buildDrmSessionManagerProvider(
        httpDataSourceFactory: HttpDataSource.Factory,
        drmLicenseType: String?,
        drmLicenseKey: String?,
        drmLicenseHeaders: Map<String, String> = activeDrmLicenseHeaders
    ): DrmSessionManagerProvider? {
        val prep = DrmSupportManager.prepare(
            rawLicenseType = drmLicenseType,
            rawLicenseKeyOrUrl = drmLicenseKey,
            explicitLicenseHeaders = drmLicenseHeaders
        )
        if (prep !is DrmPreparationResult.Ready) return null
        val provider = DrmSupportManager.buildSessionManagerProvider(
            spec = prep.spec,
            httpDataSourceFactory = httpDataSourceFactory
        )
        if (provider != null) {
            AppLogger.info(
                category = LogCategory.STREAMING,
                component = "DRM",
                message = "Configured ${prep.spec.scheme.displayLabel} DRM session manager (multiSession=${prep.spec.multiSession})"
            )
        }
        return provider
    }

    private fun buildPlayer(
        customHeaders: Map<String, String> = emptyMap(),
        bufferMode: StreamBufferMode = currentBufferMode,
        isAudioContent: Boolean = false,
        drmLicenseType: String? = null,
        drmLicenseKey: String? = null,
        drmLicenseHeaders: Map<String, String> = activeDrmLicenseHeaders,
        originUrl: String = activeOriginUrl
    ): ExoPlayer {
        val httpDataSourceFactory = StreamingHttpClientFactory.createMedia3DataSourceFactory(
            originUrl = originUrl,
            customHeaders = customHeaders,
            connectTimeoutMs = 18_000L,
            readTimeoutMs = 25_000L
        )

        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)

        val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)
        val mediaSourceFactory = PrismMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(4))

        val drmProvider = buildDrmSessionManagerProvider(
            httpDataSourceFactory = httpDataSourceFactory,
            drmLicenseType = drmLicenseType,
            drmLicenseKey = drmLicenseKey,
            drmLicenseHeaders = drmLicenseHeaders
        )
        if (drmProvider != null) {
            mediaSourceFactory.setDrmSessionManagerProvider(drmProvider)
        }

        val extensionMode = resolveExtensionRendererMode(currentDecoderPreference)
        val codecSelector = when (currentDecoderPreference) {
            DecoderPreference.HARDWARE_PREFERRED -> MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
                val hw = all.filter { !it.softwareOnly }
                if (hw.isNotEmpty()) hw + all.filter { it.softwareOnly } else all
            }
            DecoderPreference.SOFTWARE_PREFERRED -> MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
                val all = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
                val sw = all.filter { it.softwareOnly }
                if (sw.isNotEmpty()) sw + all.filter { !it.softwareOnly } else all
            }
            DecoderPreference.AUTO -> MediaCodecSelector.DEFAULT
        }
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                val baseSink = super.buildAudioSink(
                    context,
                    enableFloatOutput,
                    enableAudioTrackPlaybackParams
                ) ?: DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
                return DiscontinuityTolerantAudioSink(
                    delegate = baseSink,
                    onDiscontinuity = ::logAudioDiscontinuity
                )
            }
        }
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(extensionMode)
            .setMediaCodecSelector(codecSelector)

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
                val isEnded = playbackState == Player.STATE_ENDED
                val syncedPos = if (isEnded && validDuration > 0L) {
                    validDuration
                } else {
                    exoPlayer.currentPosition.coerceAtLeast(0L)
                }

                var updatedPositionMs: Long? = if (isEnded) syncedPos else null
                if (playbackState == Player.STATE_READY) {
                    recoveryAttemptsForUri = 0
                    awaitingNetworkRecovery = false
                    val pendingTarget = pendingResumePositionMs
                    if (pendingTarget > 0L) {
                        pendingResumePositionMs = 0L
                        val isLiveNow = try {
                            exoPlayer.isCurrentMediaItemLive || _uiState.value.isLiveStream
                        } catch (_: Throwable) {
                            _uiState.value.isLiveStream
                        }
                        val isSeekableNow = try {
                            exoPlayer.isCurrentMediaItemSeekable
                        } catch (_: Throwable) {
                            !isLiveNow
                        }
                        val deferredTarget = PlaybackResumePolicy.resolveDeferredReadySeekTarget(
                            pendingResumePositionMs = pendingTarget,
                            currentExoPositionMs = syncedPos,
                            isLive = isLiveNow,
                            isSeekable = isSeekableNow,
                            durationMs = validDuration
                        )
                        if (deferredTarget != null) {
                            lastSeekTimestampMs = System.currentTimeMillis()
                            try {
                                exoPlayer.seekTo(deferredTarget)
                            } catch (t: Throwable) {
                                AppLogger.warn(
                                    LogCategory.PLAYER,
                                    "ApexPlayerManager",
                                    "Deferred resume seek failed",
                                    t.message.orEmpty()
                                )
                            }
                            updatedPositionMs = deferredTarget
                        } else {
                            val clampedPending = PlaybackResumePolicy.clampResumePosition(
                                positionMs = pendingTarget,
                                durationMs = validDuration
                            )
                            updatedPositionMs = if (syncedPos > 0L) syncedPos else clampedPending
                        }
                    } else if (syncedPos > 0L) {
                        updatedPositionMs = syncedPos
                    }
                    refreshTrackInformation(exoPlayer.currentTracks)
                    attachOrUpdateAudioBooster(exoPlayer.audioSessionId)
                }

                _uiState.update {
                    it.copy(
                        isBuffering = isBuffering,
                        durationMs = validDuration,
                        currentPositionMs = updatedPositionMs ?: it.currentPositionMs
                    )
                }

                if (isEnded) {
                    if (_uiState.value.sleepTimerMode == SleepTimerMode.END_OF_TRACK &&
                        !isManualStopRequested &&
                        _uiState.value.errorMessage == null &&
                        !_uiState.value.isLiveStream
                    ) {
                        expireSleepTimer(sleepTimerGeneration.get())
                        syncDiagnosticSnapshot()
                        return
                    }
                    if (exoPlayer.repeatMode == Player.REPEAT_MODE_OFF) {
                        if (!completionDispatchedForCurrentRun &&
                            !isManualStopRequested &&
                            exoPlayer.playWhenReady &&
                            _uiState.value.errorMessage == null &&
                            !_uiState.value.isLiveStream
                        ) {
                            completionDispatchedForCurrentRun = true
                            AppLogger.info(
                                category = LogCategory.PLAYER,
                                component = "ExoPlayer",
                                message = "Media playback completed",
                                positionMs = syncedPos
                            )
                            onMediaCompleted?.invoke()
                        }
                    }
                }
                syncDiagnosticSnapshot()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (isReleased) return
                if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION &&
                    _uiState.value.sleepTimerMode == SleepTimerMode.END_OF_TRACK
                ) {
                    expireSleepTimer(sleepTimerGeneration.get())
                    return
                }
                if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                    reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
                ) {
                    val pos = newPosition.positionMs.coerceAtLeast(0L)
                    lastSeekTimestampMs = System.currentTimeMillis()
                    _uiState.update { it.copy(currentPositionMs = pos) }
                    syncDiagnosticSnapshot()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (isReleased) return
                if ((reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) &&
                    _uiState.value.sleepTimerMode == SleepTimerMode.END_OF_TRACK
                ) {
                    expireSleepTimer(sleepTimerGeneration.get())
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (!isReleased) attachOrUpdateAudioBooster(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isReleased) return
                val rawPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val isReadyNow = exoPlayer.playbackState == Player.STATE_READY
                val recentlySeeked = (System.currentTimeMillis() - lastSeekTimestampMs) < 1200L
                val preservedPos = when {
                    PlaybackResumePolicy.shouldPreservePendingPosition(
                        pendingResumePositionMs = pendingResumePositionMs,
                        isPlaybackReady = isReadyNow,
                        reportedPositionMs = rawPos
                    ) -> pendingResumePositionMs
                    recentlySeeked && rawPos == 0L && _uiState.value.currentPositionMs > 0L ->
                        _uiState.value.currentPositionMs
                    else -> rawPos
                }
                val knownDuration = resolveKnownDurationMs()
                _uiState.update {
                    it.copy(
                        isPlaying = isPlaying,
                        currentPositionMs = preservedPos,
                        durationMs = knownDuration.takeIf { d -> d > 0L } ?: it.durationMs
                    )
                }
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
                val rawTexts = cueGroup.cues.mapNotNull { it.text }.filter { it.isNotBlank() }
                val text = rawTexts.joinToString("\n") { it.toString() }
                val styled = if (rawTexts.isEmpty()) null else buildStyledSubtitleText(rawTexts)
                val hasBitmap = cueGroup.cues.any { it.bitmap != null }
                _uiState.update {
                    it.copy(
                        currentSubtitleText = text,
                        currentSubtitleStyledText = styled,
                        hasBitmapSubtitleCues = hasBitmap
                    )
                }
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
                activeVideoDecoderName = decoderName
                val isHw = isLikelyHardwareDecoder(decoderName)
                _uiState.update { current ->
                    current.copy(
                        stats = current.stats.copy(
                            videoDecoderName = decoderName,
                            isHardwareVideoDecoder = isHw
                        )
                    )
                }
                AppLogger.info(
                    category = LogCategory.DECODER,
                    component = "VideoDecoder",
                    message = "Initialized $decoderName (${initializationDurationMs}ms, hw=$isHw)"
                )
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                activeAudioDecoderName = decoderName
                _uiState.update { current ->
                    current.copy(
                        stats = current.stats.copy(audioDecoderName = decoderName)
                    )
                }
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
                if (audioSinkError is AudioSink.UnexpectedDiscontinuityException) {
                    logAudioDiscontinuity(audioSinkError)
                    return
                }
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
                droppedFramesTotal += droppedFrames.coerceAtLeast(0)
                if (droppedFrames >= 15) {
                    AppLogger.warn(
                        category = LogCategory.PLAYER,
                        component = "VideoRenderer",
                        message = "Dropped $droppedFrames frames in ${elapsedMs}ms (total=$droppedFramesTotal)",
                        details = AppLogger.captureMemorySummary(context)
                    )
                }
            }
        })
    }

    private fun logAudioDiscontinuity(error: AudioSink.UnexpectedDiscontinuityException) {
        if (!audioDiscontinuityThrottle.shouldLog()) return
        AppLogger.warn(
            category = LogCategory.DECODER,
            component = "AudioSink",
            message = formatDiscontinuityMessage(error),
            details = error.message.orEmpty()
        )
    }

    private fun handlePlaybackError(exoPlayer: ExoPlayer, error: PlaybackException) {
        val cause = error.cause
        val httpCode = extractHttpResponseCode(error)
        val isOom = generateSequence(error as Throwable) { it.cause }.any { it is OutOfMemoryError }
        val resumePos = exoPlayer.currentPosition.takeIf { it > 0L } ?: _uiState.value.currentPositionMs
        val isLive = _uiState.value.isLiveStream || try {
            exoPlayer.isCurrentMediaItemLive
        } catch (_: Throwable) {
            false
        }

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
            val oomClassified = com.prismplay.streaming.ClassifiedPlaybackError(
                category = PlaybackErrorCategory.DECODER_FAILURE,
                title = "Low Memory",
                userMessage = "Memory ran low while buffering high-resolution video. Quality has been capped to 480p — tap Retry to continue.",
                media3ErrorCode = error.errorCodeName,
                isRetryable = true
            )
            _uiState.update {
                it.copy(
                    errorMessage = oomClassified.userMessage,
                    classifiedError = oomClassified,
                    isBuffering = false
                )
            }
            syncDiagnosticSnapshot()
            return
        }

        // 0. Non-fatal subtitle track failure isolation — never break video/audio playback
        if (PlaybackErrorClassifier.isSubtitleOnlyError(error) && recoveryAttemptsForUri < 2) {
            recoveryAttemptsForUri++
            AppLogger.warn(
                category = LogCategory.TRACK,
                component = "SubtitleIsolation",
                message = "Subtitle error isolated; disabling text tracks so video continues",
                details = error.localizedMessage.orEmpty(),
                positionMs = resumePos
            )
            try {
                trackSelector.parameters = trackSelector.parameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                _uiState.update {
                    it.copy(
                        errorMessage = null,
                        classifiedError = null,
                        nonFatalNotice = "Subtitle track failed to load — video continues without subtitles."
                    )
                }
                if (isLive) {
                    exoPlayer.seekToDefaultPosition()
                } else if (resumePos > 0L) {
                    exoPlayer.seekTo(resumePos)
                }
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
                return
            } catch (_: Throwable) {
            }
        }

        // 1. Live window drift recovery (HLS / DASH live streams)
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW && recoveryAttemptsForUri < 3) {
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

        // 3. Hardware decoder error recovery: step down to 480p first, then fallback to software preferred decoding if persistent
        if ((error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED) &&
            recoveryAttemptsForUri < 3
        ) {
            recoveryAttemptsForUri++
            val switchedToSoftware = !forceDecoderStepDown480p || currentDecoderPreference != DecoderPreference.SOFTWARE_PREFERRED
            forceDecoderStepDown480p = true
            if (currentDecoderPreference != DecoderPreference.SOFTWARE_PREFERRED) {
                currentDecoderPreference = DecoderPreference.SOFTWARE_PREFERRED
            }
            AppLogger.warn(
                category = LogCategory.DECODER,
                component = "Recovery",
                message = "Decoder error (${error.errorCodeName}) — switching to software decoding & 480p cap and retrying (attempt $recoveryAttemptsForUri)",
                details = error.localizedMessage.orEmpty(),
                positionMs = resumePos
            )
            try {
                if (switchedToSoftware) {
                    val activeUri = _uiState.value.uri
                    val currentRepeat = try { exoPlayer.repeatMode } catch (_: Throwable) { Player.REPEAT_MODE_OFF }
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
                    if (activeUri.isNotBlank()) {
                        val mediaItem = buildMediaItem(
                            uriString = activeUri,
                            title = _uiState.value.title,
                            isStream = _uiState.value.isStream,
                            isAudio = _uiState.value.isAudioOnlyMode,
                            externalSubtitleUri = lastExternalSubtitleUri,
                            externalSubtitleMime = lastExternalSubtitleMime,
                            drmLicenseType = activeDrmLicenseType,
                            drmLicenseKey = activeDrmLicenseKey
                        )
                        player.setMediaItem(mediaItem)
                    }
                    if (isLive) {
                        player.seekToDefaultPosition()
                    } else if (resumePos > 0L) {
                        player.seekTo(resumePos)
                    }
                    player.prepare()
                    player.playWhenReady = true
                    return
                } else {
                    trackSelector.parameters = trackSelector.parameters.buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                        .build()
                    applyAdaptiveTrackConstraints()
                    if (isLive) {
                        exoPlayer.seekToDefaultPosition()
                    } else if (resumePos > 0L) {
                        exoPlayer.seekTo(resumePos)
                    }
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    return
                }
            } catch (_: Throwable) {
            }
        }

        val classified = PlaybackErrorClassifier.classifyPlaybackException(
            error = error,
            isStream = _uiState.value.isStream,
            isLive = isLive
        )

        // 4. Bounded automatic live-stream reconnect with exponential backoff on transient network drops
        val isTransientLiveError = isLive &&
            isNetworkAvailable &&
            httpCode !in setOf(401, 403, 404, 410) &&
            (classified.category == PlaybackErrorCategory.HTTP_NETWORK_FAILURE ||
                classified.category == PlaybackErrorCategory.SEGMENT_LOADING_FAILURE)
        if (isTransientLiveError && recoveryAttemptsForUri < 3) {
            recoveryAttemptsForUri++
            val backoffMs = 1_500L * (1L shl (recoveryAttemptsForUri - 1))
            AppLogger.warn(
                category = LogCategory.STREAMING,
                component = "LiveRecovery",
                message = "Transient live stream drop (${error.errorCodeName}); reconnecting to live edge in ${backoffMs}ms (attempt $recoveryAttemptsForUri/3)"
            )
            _uiState.update {
                it.copy(
                    isBuffering = true,
                    nonFatalNotice = "Reconnecting live stream (attempt $recoveryAttemptsForUri/3)..."
                )
            }
            liveRecoveryJob?.cancel()
            liveRecoveryJob = scope.launch {
                delay(backoffMs)
                if (!isReleased && _uiState.value.uri.isNotBlank()) {
                    try {
                        player.seekToDefaultPosition()
                        player.prepare()
                        player.playWhenReady = true
                    } catch (_: Throwable) {
                    }
                }
            }
            return
        }

        val networkRelated = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            cause is UnknownHostException ||
            cause is SocketTimeoutException

        if (networkRelated && _uiState.value.isStream) {
            awaitingNetworkRecovery = true
        }

        val effectiveClassified = if (networkRelated && !isNetworkAvailable) {
            classified.copy(
                userMessage = "Internet connection lost. Playback will resume automatically when reconnected, or tap Retry."
            )
        } else {
            classified
        }

        val plan = activeResolvedPlan
        val diagnosticDetails = buildString {
            append("[${effectiveClassified.category.name}] ${effectiveClassified.userMessage}")
            plan?.let {
                append(" | original=${UriSanitizer.sanitizeUrl(it.originalUrl)}")
                append(", resolved=${UriSanitizer.sanitizeUrl(it.resolvedUrl)}")
                append(", redirects=${it.redirectChain.size}")
                append(", format=${it.detectedFormat.displayLabel}")
                append(", source=${it.mediaSourceName}")
                append(", drm=${it.drmScheme.displayLabel}")
            }
            effectiveClassified.httpStatus?.let { append(", http=$it") }
            effectiveClassified.rootCauseSummary?.let { append(", cause=$it") }
            append(", audioTracks=${_uiState.value.audioTracks.size}, subTracks=${_uiState.value.subtitleTracks.size}")
            append(" | ${AppLogger.captureMemorySummary(context)}")
        }

        AppLogger.error(
            category = if (httpCode != null || networkRelated) LogCategory.NETWORK else LogCategory.PLAYER,
            component = "ExoPlayer",
            message = "PlaybackException [${error.errorCodeName}] [${effectiveClassified.category.label}]${if (httpCode != null) " HTTP=$httpCode" else ""}",
            details = diagnosticDetails,
            throwable = error,
            positionMs = resumePos
        )

        val cancelledEndOfTrackOnError = _uiState.value.sleepTimerMode == SleepTimerMode.END_OF_TRACK
        if (cancelledEndOfTrackOnError) {
            clearSleepTimerInternals(restoreRepeatMode = true)
        }
        _uiState.update {
            it.copy(
                errorMessage = effectiveClassified.userMessage,
                classifiedError = effectiveClassified,
                isBuffering = false,
                sleepTimerMode = if (cancelledEndOfTrackOnError) SleepTimerMode.OFF else it.sleepTimerMode,
                sleepTimerEndOfTrackUri = if (cancelledEndOfTrackOnError) null else it.sleepTimerEndOfTrackUri,
                nonFatalNotice = if (cancelledEndOfTrackOnError) {
                    "End of Track timer cancelled — playback failed."
                } else {
                    it.nonFatalNotice
                }
            )
        }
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
        isStream: Boolean = uriString.startsWith("http://") || uriString.startsWith("https://") || uriString.startsWith("rtsp://"),
        isAudio: Boolean = _uiState.value.isAudioOnlyMode,
        externalSubtitleUri: Uri? = null,
        externalSubtitleMime: String = MimeTypes.APPLICATION_SUBRIP,
        drmLicenseType: String? = activeDrmLicenseType,
        drmLicenseKey: String? = activeDrmLicenseKey,
        headers: Map<String, String> = activeHeaders,
        explicitMimeType: String? = activeExplicitMimeType,
        drmLicenseHeaders: Map<String, String> = activeDrmLicenseHeaders,
        artworkUrl: String? = activeArtworkUrl
    ): MediaItem {
        val artworkBytes = thumbnailProvider.getImmediateArtworkBytes(
            uriString = uriString,
            title = title,
            isStream = isStream,
            isAudio = isAudio,
            artworkUrl = artworkUrl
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

        val resolvedMime = resolveStreamMimeType(uriString, drmLicenseType, explicitMimeType)
        if (resolvedMime != null) {
            mediaItemBuilder.setMimeType(resolvedMime)
        }

        val mergedDrmHeaders = LinkedHashMap<String, String>().apply {
            putAll(headers)
            putAll(drmLicenseHeaders)
        }
        val drmPrep = DrmSupportManager.prepare(
            rawLicenseType = drmLicenseType,
            rawLicenseKeyOrUrl = drmLicenseKey,
            explicitLicenseHeaders = mergedDrmHeaders
        )
        if (drmPrep is DrmPreparationResult.Ready) {
            DrmSupportManager.applyToMediaItem(mediaItemBuilder, drmPrep.spec)
        }

        if (externalSubtitleUri != null) {
            val resolvedSubMime = MediaFormatDetector.resolveSubtitleMimeType(
                uriString = externalSubtitleUri.toString(),
                fallbackMime = externalSubtitleMime
            )
            val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(externalSubtitleUri)
                .setMimeType(resolvedSubMime)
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
        headers: Map<String, String>,
        artworkUrl: String? = activeArtworkUrl
    ) {
        notificationArtworkJob?.cancel()
        val immediateBytes = thumbnailProvider.getImmediateArtworkBytes(
            uriString = uriString,
            title = title,
            isStream = isStream,
            isAudio = isAudio,
            artworkUrl = artworkUrl
        )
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
                headers = headers,
                artworkUrl = artworkUrl
            ) ?: return@launch
            if (isReleased || _uiState.value.uri != uriString) return@launch
            if (immediateBytes != null && enrichedBytes.contentEquals(immediateBytes)) return@launch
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
        drmLicenseKey: String? = activeDrmLicenseKey,
        drmLicenseHeaders: Map<String, String> = activeDrmLicenseHeaders,
        originUrl: String = activeOriginUrl
    ) {
        if (isReleased) return
        val oldPlayer = player
        releaseLoudnessEnhancer()
        equalizerDspController.release()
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
            drmLicenseKey = drmLicenseKey,
            drmLicenseHeaders = drmLicenseHeaders,
            originUrl = originUrl
        )
        applyEndOfTrackPlayerFlagsIfArmed()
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

    fun setDecoderPreference(preference: DecoderPreference) {
        if (isReleased) return
        if (preference == currentDecoderPreference) return
        currentDecoderPreference = preference
        AppLogger.info(
            category = LogCategory.DECODER,
            component = "DecoderPreference",
            message = "Switched decoder preference -> ${preference.label}"
        )
        val activeUri = _uiState.value.uri
        if (activeUri.isBlank()) {
            recreatePlayerPreservingAudioType(
                isAudioContent = _uiState.value.isAudioOnlyMode,
                headers = activeHeaders,
                drmLicenseType = activeDrmLicenseType,
                drmLicenseKey = activeDrmLicenseKey
            )
            return
        }
        val resumePos = try {
            player.currentPosition.takeIf { it > 0L } ?: _uiState.value.currentPositionMs
        } catch (_: Throwable) {
            _uiState.value.currentPositionMs
        }
        val wasPlaying = try { player.playWhenReady } catch (_: Throwable) { false }
        val currentRepeat = try { player.repeatMode } catch (_: Throwable) { Player.REPEAT_MODE_OFF }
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
        if (resumePos > 0L) player.setMediaItem(mediaItem, resumePos) else player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = wasPlaying
        if (!isAppInBackground) startProgressPolling()
        syncDiagnosticSnapshot()
    }

    fun applyTrackLanguageDefaults(
        audioTrackMode: DefaultAudioTrackMode,
        preferredAudioLanguage: String,
        lastSelectedAudioLanguage: String,
        subtitlesEnabledByDefault: Boolean,
        preferredSubtitleLanguage: String
    ) {
        defaultSubtitlesEnabled = subtitlesEnabledByDefault
        preferredAudioLanguageCode = when (audioTrackMode) {
            DefaultAudioTrackMode.PREFERRED_LANGUAGE -> preferredAudioLanguage.trim().lowercase(Locale.US)
            DefaultAudioTrackMode.REMEMBER_LAST -> lastSelectedAudioLanguage.trim().lowercase(Locale.US)
            DefaultAudioTrackMode.AUTO -> ""
        }
        preferredSubtitleLanguageCode = preferredSubtitleLanguage.trim().lowercase(Locale.US)
        if (isReleased) return
        try {
            val builder = trackSelector.parameters.buildUpon()
            if (preferredAudioLanguageCode.isNotBlank()) {
                builder.setPreferredAudioLanguage(preferredAudioLanguageCode)
            } else {
                builder.setPreferredAudioLanguage(null)
            }
            if (preferredSubtitleLanguageCode.isNotBlank()) {
                builder.setPreferredTextLanguage(preferredSubtitleLanguageCode)
            } else {
                builder.setPreferredTextLanguage(null)
            }
            trackSelector.parameters = builder.build()
        } catch (_: Throwable) {
        }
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
     * Start playing a local or remote media item with optional headers, DRM config, resolved plan,
     * explicit MIME type, external subtitle, and start position.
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
        knownDurationMs: Long = 0L,
        explicitMimeType: String? = null,
        resolvedPlan: ResolvedStreamPlan? = null,
        drmLicenseHeaders: Map<String, String> = emptyMap(),
        autoPlay: Boolean = true,
        queueSourceType: QueueSourceType? = null,
        artworkUrl: String? = null
    ) {
        if (isReleased) return
        val normalizedArtworkUrl = artworkUrl?.trim()?.takeIf { it.isNotEmpty() }
        activeArtworkUrl = normalizedArtworkUrl
        isManualStopRequested = false
        completionDispatchedForCurrentRun = false
        liveRecoveryJob?.cancel()
        liveRecoveryJob = null

        val effectiveUri = resolvedPlan?.resolvedUrl?.takeIf { it.isNotBlank() } ?: uriString
        val effectiveHeaders = if (resolvedPlan != null && resolvedPlan.headers.isNotEmpty() && headers.isEmpty()) {
            resolvedPlan.headers
        } else {
            headers
        }
        val effectiveDrmTypeInput = drmLicenseType ?: resolvedPlan?.drmLicenseType
        val effectiveDrmKeyInput = drmLicenseKey ?: resolvedPlan?.drmLicenseKeyOrUrl
        val effectiveDrmHeaders = LinkedHashMap<String, String>().apply {
            resolvedPlan?.drmLicenseHeaders?.let { putAll(it) }
            putAll(drmLicenseHeaders)
        }
        val effectiveExplicitMime = explicitMimeType ?: resolvedPlan?.explicitMimeType

        val isStream = effectiveUri.startsWith("http://", ignoreCase = true) ||
            effectiveUri.startsWith("https://", ignoreCase = true) ||
            effectiveUri.startsWith("rtsp://", ignoreCase = true) ||
            effectiveUri.startsWith("rtsps://", ignoreCase = true)
        val resolvedQueueSourceType = queueSourceType ?: if (isStream) {
            QueueSourceType.ONLINE_STREAM
        } else {
            QueueSourceType.SINGLE
        }
        val isLikelyLive = resolvedPlan?.isLikelyLive == true ||
            effectiveUri.startsWith("rtsp://", ignoreCase = true) ||
            effectiveUri.startsWith("rtsps://", ignoreCase = true)
        val isExplicitAudio = resolvedPlan?.detectedFormat == DetectedMediaFormat.DIRECT_AUDIO ||
            isLikelyAudioMedia(effectiveUri, title)
        val safeStartPos = if (isLikelyLive) 0L else startPositionMs.coerceAtLeast(0L)

        // Validate DRM configuration (supports ClearKey, Widevine, and device-supported PlayReady)
        val drmPrep = DrmSupportManager.prepare(
            rawLicenseType = effectiveDrmTypeInput,
            rawLicenseKeyOrUrl = effectiveDrmKeyInput,
            explicitLicenseHeaders = effectiveDrmHeaders,
            manifestDrmHint = resolvedPlan?.drmScheme ?: DrmSchemeType.NONE
        )
        if (drmPrep is DrmPreparationResult.Unsupported) {
            AppLogger.error(
                category = LogCategory.STREAMING,
                component = "DRM",
                message = "DRM rejected before playback: ${drmPrep.error.title}",
                details = drmPrep.error.userMessage
            )
            _uiState.update {
                it.copy(
                    uri = effectiveUri,
                    title = title,
                    isStream = isStream,
                    queueSourceType = resolvedQueueSourceType,
                    isBuffering = false,
                    errorMessage = drmPrep.error.userMessage,
                    classifiedError = drmPrep.error
                )
            }
            syncDiagnosticSnapshot()
            return
        }

        val (resolvedDrmType, resolvedDrmKey) = when (drmPrep) {
            is DrmPreparationResult.Ready -> {
                drmPrep.spec.scheme.name.lowercase(Locale.US) to
                    (drmPrep.spec.localClearKeyJwkJson ?: drmPrep.spec.licenseUrl)
            }
            else -> resolveEffectiveDrm(effectiveDrmTypeInput, effectiveDrmKeyInput)
        }

        val detectedFormat = resolvedPlan?.detectedFormat ?: MediaFormatDetector.detectFromUrlOnly(effectiveUri)
        val drmLabel = (drmPrep as? DrmPreparationResult.Ready)?.spec?.scheme?.displayLabel
            ?: resolvedPlan?.drmScheme?.displayLabel
            ?: "None"
        val protocol = when {
            drmLabel != "None" -> "${detectedFormat.displayLabel}+$drmLabel"
            detectedFormat != DetectedMediaFormat.UNKNOWN -> detectedFormat.displayLabel
            else -> UriSanitizer.detectProtocol(effectiveUri)
        }
        val sanitized = UriSanitizer.sanitizeUrl(effectiveUri)

        lastExternalSubtitleUri = externalSubtitleUri
        lastExternalSubtitleMime = externalSubtitleMime
        activeExplicitMimeType = effectiveExplicitMime
        activeResolvedPlan = resolvedPlan
        recoveryAttemptsForUri = 0
        droppedFramesTotal = 0
        awaitingNetworkRecovery = false
        forceDecoderStepDown480p = false
        bufferingStartedAtMs = 0L
        lastLoggedResolution = ""

        val effectiveDuration = if (isLikelyLive) {
            0L
        } else if (knownDurationMs > 0L) {
            knownDurationMs
        } else if (effectiveUri == _uiState.value.uri && _uiState.value.durationMs > 0L) {
            _uiState.value.durationMs
        } else {
            0L
        }

        AppLogger.info(
            category = LogCategory.STREAMING,
            component = "Playback",
            message = "Starting playback ($protocol via ${detectedFormat.mediaSourceName})",
            details = buildString {
                append("uri=$sanitized, title=$title, startPos=${safeStartPos}ms, dur=${effectiveDuration}ms")
                if (resolvedPlan != null && resolvedPlan.redirectChain.isNotEmpty()) {
                    append(", redirects=${resolvedPlan.redirectChain.size}")
                }
                effectiveExplicitMime?.let { append(", mime=$it") }
                append(", live=$isLikelyLive, headers=${UriSanitizer.summarizeHeaderNames(effectiveHeaders)}")
                append(", drm=$drmLabel, qualityLimit=${currentQualityLimit.shortLabel}")
            },
            protocol = protocol,
            positionMs = safeStartPos
        )

        val isNewMediaUri = effectiveUri != _uiState.value.uri
        val previousState = _uiState.value
        val cancelEndOfTrackForTrackChange = isNewMediaUri &&
            previousState.sleepTimerMode == SleepTimerMode.END_OF_TRACK &&
            previousState.sleepTimerEndOfTrackUri != null &&
            previousState.sleepTimerEndOfTrackUri != effectiveUri
        val clearExpiredForNewMedia = isNewMediaUri && previousState.sleepTimerExpired
        if (cancelEndOfTrackForTrackChange) {
            clearSleepTimerInternals(restoreRepeatMode = true)
        }

        _uiState.update {
            it.copy(
                uri = effectiveUri,
                title = title,
                isStream = isStream,
                queueSourceType = resolvedQueueSourceType,
                isLiveStream = isLikelyLive,
                isAtLiveEdge = true,
                liveOffsetMs = 0L,
                errorMessage = null,
                classifiedError = null,
                nonFatalNotice = when {
                    cancelEndOfTrackForTrackChange -> "End of Track timer cancelled (track changed)"
                    else -> resolvedPlan?.warnings?.firstOrNull()
                },
                sleepTimerMode = if (cancelEndOfTrackForTrackChange) SleepTimerMode.OFF else it.sleepTimerMode,
                sleepTimerEndOfTrackUri = if (cancelEndOfTrackForTrackChange) null else it.sleepTimerEndOfTrackUri,
                sleepTimerDimFactor = if (clearExpiredForNewMedia || cancelEndOfTrackForTrackChange) 0f else it.sleepTimerDimFactor,
                sleepTimerExpired = if (clearExpiredForNewMedia) false else it.sleepTimerExpired,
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
                currentSubtitleStyledText = null,
                hasBitmapSubtitleCues = false,
                isAudioOnlyMode = isExplicitAudio,
                hasVideoTrack = !isExplicitAudio,
                isAutoQuality = true,
                volumePercent = readSystemVolumePercent(),
                stats = PlaybackStats(
                    detectedFormat = detectedFormat.displayLabel,
                    mediaSource = resolvedPlan?.mediaSourceName ?: detectedFormat.mediaSourceName,
                    streamProtocol = protocol,
                    sanitizedResolvedUrl = sanitized,
                    redirectCount = resolvedPlan?.redirectChain?.size ?: 0,
                    drmStatus = drmLabel
                )
            )
        }
        activeVideoDecoderName = ""
        activeAudioDecoderName = ""
        lastFpsSampleTimeMs = 0L
        lastRenderedFrameCount = 0
        measuredFpsValue = 0f

        try {
            val paramsBuilder = trackSelector.parameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !defaultSubtitlesEnabled && externalSubtitleUri == null)
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            if (isNewMediaUri) {
                paramsBuilder.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            }
            if (preferredAudioLanguageCode.isNotBlank()) {
                paramsBuilder.setPreferredAudioLanguage(preferredAudioLanguageCode)
            } else {
                paramsBuilder.setPreferredAudioLanguage(null)
            }
            if (preferredSubtitleLanguageCode.isNotBlank()) {
                paramsBuilder.setPreferredTextLanguage(preferredSubtitleLanguageCode)
            } else {
                paramsBuilder.setPreferredTextLanguage(null)
            }
            trackSelector.parameters = paramsBuilder.build()
            applyAdaptiveTrackConstraints()

            val oldOriginHost = activeOriginUrl.toHttpUrlOrNull()?.host
            val newOriginHost = effectiveUri.toHttpUrlOrNull()?.host
            val drmChanged = resolvedDrmType != activeDrmLicenseType ||
                resolvedDrmKey != activeDrmLicenseKey ||
                effectiveDrmHeaders != activeDrmLicenseHeaders
            val hasSensitiveHeaders = effectiveHeaders.keys.any {
                it.trim().equals("Authorization", ignoreCase = true) ||
                    it.trim().equals("Cookie", ignoreCase = true)
            } || activeHeaders.keys.any {
                it.trim().equals("Authorization", ignoreCase = true) ||
                    it.trim().equals("Cookie", ignoreCase = true)
            }
            val originChanged = isStream && hasSensitiveHeaders && oldOriginHost != newOriginHost
            if (effectiveHeaders != activeHeaders || drmChanged || originChanged) {
                activeHeaders = effectiveHeaders
                activeDrmLicenseType = resolvedDrmType
                activeDrmLicenseKey = resolvedDrmKey
                activeDrmLicenseHeaders = effectiveDrmHeaders
                activeOriginUrl = effectiveUri
                recreatePlayerPreservingAudioType(
                    isAudioContent = isExplicitAudio,
                    headers = effectiveHeaders,
                    drmLicenseType = resolvedDrmType,
                    drmLicenseKey = resolvedDrmKey,
                    drmLicenseHeaders = effectiveDrmHeaders,
                    originUrl = effectiveUri
                )
            }

            player.setSeekParameters(if (isStream) SeekParameters.CLOSEST_SYNC else SeekParameters.DEFAULT)

            val mediaItem = buildMediaItem(
                uriString = effectiveUri,
                title = title,
                isStream = isStream,
                isAudio = isExplicitAudio,
                externalSubtitleUri = externalSubtitleUri,
                externalSubtitleMime = externalSubtitleMime,
                drmLicenseType = resolvedDrmType,
                drmLicenseKey = resolvedDrmKey,
                headers = effectiveHeaders,
                explicitMimeType = effectiveExplicitMime,
                drmLicenseHeaders = effectiveDrmHeaders,
                artworkUrl = normalizedArtworkUrl
            )
            if (safeStartPos > 0L && !isLikelyLive) {
                pendingResumePositionMs = safeStartPos
                lastSeekTimestampMs = System.currentTimeMillis()
                player.setMediaItem(mediaItem, safeStartPos)
            } else {
                pendingResumePositionMs = 0L
                player.setMediaItem(mediaItem)
            }
            player.prepare()
            player.playWhenReady = autoPlay
            if (!isAppInBackground) startProgressPolling()
            PrismMediaSessionBridge.startPlaybackService(context)
            refreshNotificationArtworkAsync(
                uriString = effectiveUri,
                title = title,
                isStream = isStream,
                isAudio = isExplicitAudio,
                headers = effectiveHeaders,
                artworkUrl = normalizedArtworkUrl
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
            val oomErr = com.prismplay.streaming.ClassifiedPlaybackError(
                category = PlaybackErrorCategory.DECODER_FAILURE,
                title = "Insufficient Memory",
                userMessage = "Insufficient memory to start playback. Close background apps and tap Retry.",
                isRetryable = true
            )
            _uiState.update {
                it.copy(
                    errorMessage = oomErr.userMessage,
                    classifiedError = oomErr,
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
            val unexpectedErr = com.prismplay.streaming.ClassifiedPlaybackError(
                category = PlaybackErrorCategory.DECODER_FAILURE,
                title = "Playback Preparation Failed",
                userMessage = t.localizedMessage ?: "Failed to prepare media stream.",
                rootCauseSummary = t.javaClass.simpleName,
                isRetryable = true
            )
            _uiState.update {
                it.copy(
                    errorMessage = unexpectedErr.userMessage,
                    classifiedError = unexpectedErr,
                    isBuffering = false
                )
            }
        }
        syncDiagnosticSnapshot()
    }

    fun play() {
        if (isReleased) return
        isManualStopRequested = false
        completionDispatchedForCurrentRun = false
        if (_uiState.value.sleepTimerExpired ||
            (_uiState.value.sleepTimerMode == SleepTimerMode.OFF && _uiState.value.sleepTimerDimFactor > 0f)
        ) {
            dismissSleepTimerExpiredState()
        }
        onUserPlaybackInteraction?.invoke()
        if (_uiState.value.uri.isNotBlank()) {
            PrismMediaSessionBridge.startPlaybackService(context)
        }
        _uiState.update { it.copy(isPlaying = true) }
        try {
            player.play()
        } catch (t: Throwable) {
            _uiState.update { it.copy(isPlaying = false) }
            AppLogger.error(LogCategory.PLAYER, "ApexPlayerManager", "play() failed", throwable = t)
        }
    }

    fun pause() {
        if (isReleased) return
        _uiState.update { it.copy(isPlaying = false) }
        try {
            player.pause()
        } catch (t: Throwable) {
            AppLogger.warn(LogCategory.PLAYER, "ApexPlayerManager", "pause() failed", t.message.orEmpty())
        }
    }

    /**
     * Synchronously captures the exact active playback position and duration directly from ExoPlayer
     * before playback is stopped, switched, or backgrounded.
     */
    fun capturePlaybackSnapshot(): PlaybackPositionSnapshot? {
        if (isReleased) return null
        val state = _uiState.value
        if (state.uri.isBlank()) return null

        val playbackStateNow = try {
            player.playbackState
        } catch (_: Throwable) {
            Player.STATE_IDLE
        }
        val rawPos = try {
            player.currentPosition.coerceAtLeast(0L)
        } catch (_: Throwable) {
            state.currentPositionMs.coerceAtLeast(0L)
        }
        val duration = resolveKnownDurationMs()
        val isReadyNow = playbackStateNow == Player.STATE_READY
        val isEndedNow = playbackStateNow == Player.STATE_ENDED
        val recentlySeeked = (System.currentTimeMillis() - lastSeekTimestampMs) < 1200L

        val effectivePosition = when {
            isEndedNow && duration > 0L -> duration
            PlaybackResumePolicy.shouldPreservePendingPosition(
                pendingResumePositionMs = pendingResumePositionMs,
                isPlaybackReady = isReadyNow,
                reportedPositionMs = rawPos
            ) -> pendingResumePositionMs
            recentlySeeked && rawPos == 0L && state.currentPositionMs > 0L -> state.currentPositionMs
            rawPos == 0L && playbackStateNow != Player.STATE_READY && state.currentPositionMs > 0L ->
                state.currentPositionMs
            else -> rawPos
        }.coerceAtLeast(0L)

        val isLive = state.isLiveStream || try {
            player.isCurrentMediaItemLive
        } catch (_: Throwable) {
            false
        }

        return PlaybackPositionSnapshot(
            uri = state.uri,
            title = state.title,
            positionMs = effectivePosition,
            durationMs = duration,
            isStream = state.isStream || state.uri.startsWith("http://", ignoreCase = true) || state.uri.startsWith("https://", ignoreCase = true),
            isLiveStream = isLive
        )
    }

    fun stopPlaybackAndNotification() {
        if (isReleased) return
        isManualStopRequested = true
        completionDispatchedForCurrentRun = true
        pendingResumePositionMs = 0L
        activeArtworkUrl = null
        notificationArtworkJob?.cancel()
        clearSleepTimerInternals(restoreRepeatMode = true)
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
                sleepTimerMode = SleepTimerMode.OFF,
                sleepTimerRemainingSec = null,
                sleepTimerTotalSec = 0L,
                sleepTimerIsPaused = false,
                sleepTimerEndOfTrackUri = null,
                sleepTimerDimFactor = 0f,
                sleepTimerExpired = false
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
        val now = elapsedRealtimeMsProvider()
        if (now - lastTogglePlayPauseTimestampMs < 120L) {
            return
        }
        lastTogglePlayPauseTimestampMs = now
        try {
            val isCurrentlyPlaying = _uiState.value.isPlaying || player.isPlaying
            if (isCurrentlyPlaying) pause() else play()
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

    private val _scrubPreviewBitmap = MutableStateFlow<Bitmap?>(null)
    val scrubPreviewBitmap: StateFlow<Bitmap?> = _scrubPreviewBitmap.asStateFlow()

    private val _scrubPreviewTimestamp = MutableStateFlow<Long>(0L)
    val scrubPreviewTimestamp: StateFlow<Long> = _scrubPreviewTimestamp.asStateFlow()

    private val _isScrubPreviewActive = MutableStateFlow(false)
    val isScrubPreviewActive: StateFlow<Boolean> = _isScrubPreviewActive.asStateFlow()

    private var scrubExtractionJob: Job? = null

    fun requestScrubPreview(positionMs: Long, durationMs: Long, enableThumbnails: Boolean) {
        _scrubPreviewTimestamp.value = positionMs
        _isScrubPreviewActive.value = true
        if (!enableThumbnails) {
            _scrubPreviewBitmap.value = null
            return
        }
        val state = _uiState.value
        val uri = state.uri
        val eligibility = TimelineScrubThumbnailProvider.evaluateEligibility(
            uriString = uri,
            isStream = state.isStream,
            isLiveStream = state.isLiveStream,
            isSeekable = durationMs > 0L && !state.isLiveStream,
            hasVideoTrack = state.hasVideoTrack,
            isAudioOnly = state.isAudioOnlyMode,
            durationMs = durationMs,
            drmStatus = state.stats.drmStatus
        )
        if (!eligibility.isEligible) {
            _scrubPreviewBitmap.value = null
            return
        }
        scrubExtractionJob?.cancel()
        scrubExtractionJob = scope.launch {
            delay(35L)
            val bmp = TimelineScrubThumbnailProvider.extractScrubThumbnail(
                context = context,
                uriString = uri,
                positionMs = positionMs,
                durationMs = durationMs,
                headers = activeHeaders
            )
            if (_isScrubPreviewActive.value && _scrubPreviewTimestamp.value == positionMs) {
                _scrubPreviewBitmap.value = bmp
            }
        }
    }

    fun clearScrubPreview() {
        scrubExtractionJob?.cancel()
        _isScrubPreviewActive.value = false
        _scrubPreviewBitmap.value = null
    }

    fun seekTo(positionMs: Long) {
        if (isReleased) return
        completionDispatchedForCurrentRun = false
        pendingResumePositionMs = 0L
        onUserPlaybackInteraction?.invoke()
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
        onSeekCommitted?.invoke(safePos)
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

    fun seekToLiveEdge() {
        if (isReleased) return
        pendingResumePositionMs = 0L
        try {
            player.seekToDefaultPosition()
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.playWhenReady = true
            _uiState.update { it.copy(isAtLiveEdge = true, liveOffsetMs = 0L, errorMessage = null, classifiedError = null) }
            AppLogger.info(
                category = LogCategory.STREAMING,
                component = "LiveEdge",
                message = "Jumped to live stream edge"
            )
        } catch (t: Throwable) {
            AppLogger.warn(LogCategory.STREAMING, "LiveEdge", "seekToLiveEdge failed", t.message.orEmpty())
        }
    }

    fun retryPlayback() {
        if (isReleased) return
        isManualStopRequested = false
        completionDispatchedForCurrentRun = false
        liveRecoveryJob?.cancel()
        liveRecoveryJob = null
        val currentUri = _uiState.value.uri
        if (currentUri.isNotBlank()) {
            val isLive = _uiState.value.isLiveStream || try {
                player.isCurrentMediaItemLive
            } catch (_: Throwable) {
                false
            }
            val pos = _uiState.value.currentPositionMs
            _uiState.update { it.copy(errorMessage = null, classifiedError = null, nonFatalNotice = null, isBuffering = true) }
            AppLogger.info(
                category = LogCategory.STREAMING,
                component = "Recovery",
                message = if (isLive) "Live stream retry requested (seeking to live edge)" else "Manual/auto playback retry requested",
                positionMs = pos
            )
            try {
                if (isLive) {
                    player.seekToDefaultPosition()
                } else if (pos > 0) {
                    player.seekTo(pos)
                }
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
        _uiState.update { it.copy(repeatOption = option) }
        if (!isReleased) {
            if (_uiState.value.sleepTimerMode == SleepTimerMode.END_OF_TRACK) {
                sleepTimerSavedRepeatOption = option
                try {
                    player.repeatMode = Player.REPEAT_MODE_OFF
                    player.pauseAtEndOfMediaItems = true
                } catch (_: Throwable) {
                }
            } else {
                try {
                    player.repeatMode = option.exoMode
                } catch (_: Throwable) {
                }
            }
        }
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
            val currentState = _uiState.value
            if (currentState.uri.isNotBlank()) {
                refreshNotificationArtworkAsync(
                    uriString = currentState.uri,
                    title = currentState.title,
                    isStream = currentState.isStream,
                    isAudio = enabled,
                    headers = activeHeaders
                )
            }
            if (!enabled) {
                val currentTracks = player.currentTracks
                if (currentTracks.groups.isNotEmpty()) {
                    refreshTrackInformation(currentTracks)
                }
            }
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
            equalizerDspController.release()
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
            }
        }
        applyBoosterGain()
        applyEqualizerToAudioSession(sessionId)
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

    private fun applyEqualizerToAudioSession(sessionId: Int = player.audioSessionId) {
        if (isReleased) return
        val currentState = _uiState.value
        val (backendLabel, available) = equalizerDspController.attachAndApply(
            audioSessionId = if (sessionId == C.AUDIO_SESSION_ID_UNSET) -1 else sessionId,
            state = currentState.equalizer,
            isMuted = currentState.isMuted
        )
        _uiState.update { ui ->
            if (ui.equalizer.dspBackendLabel == backendLabel && ui.equalizer.dspAvailable == available) {
                ui
            } else {
                ui.copy(
                    equalizer = ui.equalizer.copy(
                        dspBackendLabel = backendLabel,
                        dspAvailable = available
                    )
                )
            }
        }
    }

    private fun updateEqualizerState(transform: (EqualizerState) -> EqualizerState) {
        if (isReleased) return
        var latest: EqualizerState? = null
        _uiState.update { ui ->
            val next = transform(ui.equalizer)
            latest = next
            ui.copy(equalizer = next)
        }
        applyEqualizerToAudioSession()
        latest?.let { updated ->
            onEqualizerStateChanged?.invoke(_uiState.value.equalizer)
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        updateEqualizerState { it.copy(enabled = enabled) }
    }

    fun selectEqualizerPreset(preset: EqualizerPreset) {
        updateEqualizerState { current ->
            AudioEqualizerMath.applyPreset(current, preset).copy(enabled = true)
        }
    }

    fun setEqualizerBandGain(bandIndex: Int, gainDb: Float) {
        updateEqualizerState { current ->
            AudioEqualizerMath.updateSingleBand(current, bandIndex, gainDb).copy(enabled = true)
        }
    }

    fun setBassBoostPercent(percent: Int) {
        updateEqualizerState { current ->
            AudioEqualizerMath.updateBassBoost(current, percent).copy(enabled = true)
        }
    }

    fun resetEqualizer() {
        updateEqualizerState { current ->
            AudioEqualizerMath.reset().copy(
                dspBackendLabel = current.dspBackendLabel,
                dspAvailable = current.dspAvailable
            )
        }
    }

    fun restoreEqualizerState(snapshot: EqualizerState) {
        if (isReleased) return
        _uiState.update { ui ->
            ui.copy(
                equalizer = snapshot.copy(
                    bandLevelsDb = AudioEqualizerMath.sanitizeBandLevels(snapshot.bandLevelsDb),
                    customBandLevelsDb = AudioEqualizerMath.sanitizeBandLevels(snapshot.customBandLevelsDb),
                    bassBoostPercent = snapshot.bassBoostPercent.coerceIn(0, 100)
                )
            )
        }
        applyEqualizerToAudioSession()
        onEqualizerStateChanged?.invoke(_uiState.value.equalizer)
    }

    fun syncEqualizerSettings(
        enabled: Boolean,
        presetId: String,
        bandLevelsDb: List<Float>,
        customBandLevelsDb: List<Float>,
        bassBoostPercent: Int
    ) {
        if (isReleased) return
        val resolvedPreset = EqualizerPreset.fromId(presetId)
        val sanitizedBands = AudioEqualizerMath.sanitizeBandLevels(bandLevelsDb)
        val sanitizedCustom = AudioEqualizerMath.sanitizeBandLevels(customBandLevelsDb)
        val clampedBass = bassBoostPercent.coerceIn(0, 100)
        _uiState.update { ui ->
            val current = ui.equalizer
            if (
                current.enabled == enabled &&
                current.preset == resolvedPreset &&
                current.bandLevelsDb == sanitizedBands &&
                current.customBandLevelsDb == sanitizedCustom &&
                current.bassBoostPercent == clampedBass
            ) {
                return
            }
            ui.copy(
                equalizer = current.copy(
                    enabled = enabled,
                    preset = resolvedPreset,
                    bandLevelsDb = sanitizedBands,
                    customBandLevelsDb = sanitizedCustom,
                    bassBoostPercent = clampedBass
                )
            )
        }
        applyEqualizerToAudioSession()
    }

    fun setBrightnessPercent(percent: Float) {
        if (_uiState.value.isNightMode) {
            val clampedNight = percent.coerceIn(0.05f, 0.95f)
            _uiState.update { it.copy(nightModeBrightness = clampedNight) }
        } else {
            hasExplicitBrightnessOverride = true
            val clamped = percent.coerceIn(0.01f, 1f)
            _uiState.update { it.copy(brightnessPercent = clamped) }
        }
    }

    fun syncInitialSystemBrightnessIfUnset(systemFraction: Float) {
        if (hasExplicitBrightnessOverride) return
        val clamped = systemFraction.coerceIn(0.01f, 1f)
        _uiState.update { it.copy(brightnessPercent = clamped) }
    }

    fun syncSystemVolumeFromHardware() {
        if (isReleased) return
        val sysVol = readSystemVolumePercent()
        val shouldMute = sysVol <= 0f
        _uiState.update { cur ->
            val nextBoost = if (sysVol < 0.99f) 100 else cur.audioBoostPercent
            if (cur.volumePercent == sysVol &&
                cur.isMuted == shouldMute &&
                cur.audioBoostPercent == nextBoost
            ) {
                cur
            } else {
                cur.copy(
                    volumePercent = sysVol,
                    isMuted = shouldMute,
                    audioBoostPercent = nextBoost
                )
            }
        }
        val targetPlayerVol = if (shouldMute) 0f else 1f
        if (player.volume != targetPlayerVol) {
            player.volume = targetPlayerVol
        }
        applyBoosterGain()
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
            var matchedGroup: Tracks.Group? = null
            var matchedTrackIndex = -1

            // First pass: exact synthetic slot ID ("audio_<group>_<track>") or unique format ID
            loop@ for ((groupIndex, group) in tracks.groups.withIndex()) {
                if (group.type == C.TRACK_TYPE_AUDIO) {
                    for (i in 0 until group.length) {
                        val format = group.getTrackFormat(i)
                        val fallbackId = "audio_${groupIndex}_$i"
                        if (fallbackId == trackItem.id ||
                            (!format.id.isNullOrBlank() && format.id == trackItem.id)
                        ) {
                            matchedGroup = group
                            matchedTrackIndex = i
                            break@loop
                        }
                    }
                }
            }

            // Second pass: explicit metadata label + language fallback
            if (matchedGroup == null && !trackItem.language.isNullOrBlank()) {
                loop@ for (group in tracks.groups) {
                    if (group.type == C.TRACK_TYPE_AUDIO) {
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            if (format.label != null &&
                                format.label == trackItem.name &&
                                format.language == trackItem.language
                            ) {
                                matchedGroup = group
                                matchedTrackIndex = i
                                break@loop
                            }
                        }
                    }
                }
            }

            if (matchedGroup != null && matchedTrackIndex >= 0) {
                val format = matchedGroup.getTrackFormat(matchedTrackIndex)
                trackSelector.parameters = trackSelector.parameters.buildUpon()
                    .setOverrideForType(TrackSelectionOverride(matchedGroup.mediaTrackGroup, matchedTrackIndex))
                    .build()
                format.language?.takeIf { it.isNotBlank() }?.let { lang ->
                    onAudioLanguageSelected?.invoke(lang)
                }
                AppLogger.info(
                    category = LogCategory.TRACK,
                    component = "AudioTrack",
                    message = "Switched audio track -> ${trackItem.name} (${trackItem.language ?: "auto"})"
                )
                refreshTrackInformation(player.currentTracks)
                syncDiagnosticSnapshot()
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
                _uiState.update {
                    it.copy(
                        currentSubtitleText = "",
                        currentSubtitleStyledText = null,
                        hasBitmapSubtitleCues = false
                    )
                }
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
                                _uiState.update {
                                    it.copy(
                                        currentSubtitleText = "",
                                        currentSubtitleStyledText = null,
                                        hasBitmapSubtitleCues = false
                                    )
                                }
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

    fun addExternalSubtitle(uri: Uri, mimeType: String? = null) {
        if (isReleased) return
        val currentPos = player.currentPosition
        val currentMediaItem = player.currentMediaItem ?: return
        val currentUri = currentMediaItem.localConfiguration?.uri?.toString() ?: _uiState.value.uri
        val resolvedMime = MediaFormatDetector.resolveSubtitleMimeType(uri.toString(), mimeType)

        playMedia(
            uriString = currentUri,
            title = _uiState.value.title,
            startPositionMs = currentPos,
            headers = activeHeaders,
            drmLicenseType = activeDrmLicenseType,
            drmLicenseKey = activeDrmLicenseKey,
            externalSubtitleUri = uri,
            externalSubtitleMime = resolvedMime,
            explicitMimeType = activeExplicitMimeType,
            resolvedPlan = activeResolvedPlan,
            drmLicenseHeaders = activeDrmLicenseHeaders,
            queueSourceType = _uiState.value.queueSourceType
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
                for ((groupIndex, group) in tracks.groups.withIndex()) {
                    if (group.type == C.TRACK_TYPE_VIDEO) {
                        for (i in 0 until group.length) {
                            val format = group.getTrackFormat(i)
                            val fallbackId = "video_${groupIndex}_$i"
                            val idMatch = format.id == videoTrack.id || fallbackId == videoTrack.id
                            val dimBitrateMatch = format.height == videoTrack.height &&
                                format.width == videoTrack.width &&
                                (videoTrack.bitrate <= 0 || format.bitrate == videoTrack.bitrate)
                            if (idMatch || dimBitrateMatch) {
                                trackSelector.parameters = trackSelector.parameters.buildUpon()
                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                                    .build()
                                _uiState.update { it.copy(isAutoQuality = false) }
                                AppLogger.info(
                                    category = LogCategory.TRACK,
                                    component = "Quality",
                                    message = "Locked manual video quality -> ${videoTrack.label}"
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
        _uiState.update { it.copy(subtitleDelayMs = (it.subtitleDelayMs + deltaMs).coerceIn(-10_000L, 10_000L)) }
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        _uiState.update { it.copy(subtitleDelayMs = delayMs.coerceIn(-10_000L, 10_000L)) }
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
        if (totalSeconds <= 0L) {
            cancelSleepTimer()
            return
        }

        val gen = clearSleepTimerInternals(restoreRepeatMode = true)
        val clampedTotal = totalSeconds.coerceIn(1L, 24L * 3600L)
        val totalMs = clampedTotal * 1000L
        sleepTimerDeadlineElapsedMs = elapsedRealtimeMsProvider() + totalMs
        sleepTimerPausedRemainingMs = 0L
        val initialDim = computeSleepTimerDimFactor(totalMs)

        _uiState.update {
            it.copy(
                sleepTimerMode = SleepTimerMode.COUNTDOWN,
                sleepTimerRemainingSec = clampedTotal,
                sleepTimerTotalSec = clampedTotal,
                sleepTimerIsPaused = false,
                sleepTimerEndOfTrackUri = null,
                sleepTimerDimFactor = initialDim,
                sleepTimerExpired = false
            )
        }
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "SleepTimer",
            message = "Started countdown sleep timer (${clampedTotal}s, gen=$gen)"
        )
        launchSleepTimerTicker(gen)
    }

    fun setSleepTimerEndOfTrack() {
        val currentState = _uiState.value
        if (currentState.uri.isBlank()) {
            _uiState.update {
                it.copy(nonFatalNotice = "Start playback before enabling End of Track sleep timer.")
            }
            return
        }
        if (currentState.isLiveStream) {
            _uiState.update {
                it.copy(nonFatalNotice = "End of Track is unavailable for live streams — pick a countdown instead.")
            }
            return
        }
        val alreadySavedRepeat = sleepTimerSavedRepeatOption
        val gen = clearSleepTimerInternals(restoreRepeatMode = false)
        sleepTimerSavedRepeatOption = alreadySavedRepeat ?: currentState.repeatOption
        applyEndOfTrackPlayerFlagsIfArmed(forceEnable = true)

        _uiState.update {
            it.copy(
                sleepTimerMode = SleepTimerMode.END_OF_TRACK,
                sleepTimerRemainingSec = null,
                sleepTimerTotalSec = 0L,
                sleepTimerIsPaused = false,
                sleepTimerEndOfTrackUri = currentState.uri,
                sleepTimerDimFactor = 0f,
                sleepTimerExpired = false
            )
        }
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "SleepTimer",
            message = "Armed End of Track sleep timer (gen=$gen, savedRepeat=${sleepTimerSavedRepeatOption?.name})"
        )
    }

    private fun applyEndOfTrackPlayerFlagsIfArmed(forceEnable: Boolean = false) {
        if (isReleased) return
        val shouldArm = forceEnable || _uiState.value.sleepTimerMode == SleepTimerMode.END_OF_TRACK
        if (!shouldArm) return
        try {
            player.pauseAtEndOfMediaItems = true
            player.repeatMode = Player.REPEAT_MODE_OFF
        } catch (_: Throwable) {
        }
    }

    private fun clearSleepTimerInternals(restoreRepeatMode: Boolean): Long {
        val nextGen = sleepTimerGeneration.incrementAndGet()
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerDeadlineElapsedMs = 0L
        sleepTimerPausedRemainingMs = 0L
        if (restoreRepeatMode) {
            val savedRepeat = sleepTimerSavedRepeatOption
            sleepTimerSavedRepeatOption = null
            if (!isReleased) {
                try {
                    player.pauseAtEndOfMediaItems = false
                    player.repeatMode = (savedRepeat ?: _uiState.value.repeatOption).exoMode
                } catch (_: Throwable) {
                }
            }
        }
        return nextGen
    }

    private fun launchSleepTimerTicker(expectedGen: Long) {
        sleepTimerJob?.cancel()
        sleepTimerJob = scope.launch {
            while (isActive && sleepTimerGeneration.get() == expectedGen) {
                val state = _uiState.value
                if (state.sleepTimerMode != SleepTimerMode.COUNTDOWN || state.sleepTimerIsPaused) {
                    break
                }
                val remainingMs = sleepTimerDeadlineElapsedMs - elapsedRealtimeMsProvider()
                if (remainingMs <= 0L) {
                    expireSleepTimer(expectedGen)
                    return@launch
                }
                val delayMs = when {
                    remainingMs <= SLEEP_TIMER_DIM_LEAD_MS -> remainingMs.coerceIn(50L, 250L)
                    else -> remainingMs.coerceIn(100L, 500L)
                }
                delay(delayMs)
                if (!isActive || sleepTimerGeneration.get() != expectedGen) break
                syncSleepTimerFromClock(expectedGen)
            }
        }
    }

    internal fun syncSleepTimerFromClock(expectedGen: Long = sleepTimerGeneration.get()) {
        if (isReleased) return
        if (expectedGen != sleepTimerGeneration.get()) return
        val state = _uiState.value
        if (state.sleepTimerMode != SleepTimerMode.COUNTDOWN || state.sleepTimerIsPaused) return
        if (sleepTimerDeadlineElapsedMs <= 0L) return

        val remainingMs = sleepTimerDeadlineElapsedMs - elapsedRealtimeMsProvider()
        if (remainingMs <= 0L) {
            expireSleepTimer(expectedGen)
            return
        }
        val nextSec = ceil(remainingMs / 1000.0).toLong().coerceAtLeast(1L)
        val nextDim = computeSleepTimerDimFactor(remainingMs)
        if (nextSec != state.sleepTimerRemainingSec ||
            kotlin.math.abs(nextDim - state.sleepTimerDimFactor) >= 0.01f
        ) {
            _uiState.update {
                if (sleepTimerGeneration.get() != expectedGen ||
                    it.sleepTimerMode != SleepTimerMode.COUNTDOWN ||
                    it.sleepTimerIsPaused
                ) {
                    it
                } else {
                    it.copy(
                        sleepTimerRemainingSec = nextSec,
                        sleepTimerDimFactor = nextDim
                    )
                }
            }
        }
    }

    internal fun triggerSleepTimerExpirationForTest() {
        expireSleepTimer(sleepTimerGeneration.get())
    }

    private fun expireSleepTimer(expectedGen: Long) {
        if (isReleased) return
        if (expectedGen != sleepTimerGeneration.get()) return
        if (expectedGen == lastExpiredSleepTimerGen) return
        lastExpiredSleepTimerGen = expectedGen

        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerDeadlineElapsedMs = 0L
        sleepTimerPausedRemainingMs = 0L
        val savedRepeat = sleepTimerSavedRepeatOption
        sleepTimerSavedRepeatOption = null
        completionDispatchedForCurrentRun = true

        try {
            player.pauseAtEndOfMediaItems = false
            player.repeatMode = (savedRepeat ?: _uiState.value.repeatOption).exoMode
        } catch (_: Throwable) {
        }

        _uiState.update {
            it.copy(
                sleepTimerMode = SleepTimerMode.OFF,
                sleepTimerRemainingSec = null,
                sleepTimerTotalSec = 0L,
                sleepTimerIsPaused = false,
                sleepTimerEndOfTrackUri = null,
                sleepTimerDimFactor = SLEEP_TIMER_EXPIRED_DIM,
                sleepTimerExpired = true,
                nonFatalNotice = "Sleep timer ended — playback paused"
            )
        }

        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "SleepTimer",
            message = "Sleep timer expired (gen=$expectedGen) — pausing playback and dimming screen"
        )
        onSleepTimerExpired?.invoke()
        try {
            player.playWhenReady = false
            player.pause()
        } catch (t: Throwable) {
            AppLogger.warn(
                category = LogCategory.PLAYER,
                component = "SleepTimer",
                message = "pause() on sleep expiration failed",
                details = t.message.orEmpty()
            )
        }
    }

    fun pauseSleepTimer() {
        val state = _uiState.value
        if (state.sleepTimerMode != SleepTimerMode.COUNTDOWN || state.sleepTimerRemainingSec == null) return
        if (state.sleepTimerIsPaused) return

        val now = elapsedRealtimeMsProvider()
        sleepTimerPausedRemainingMs = if (sleepTimerDeadlineElapsedMs > 0L) {
            (sleepTimerDeadlineElapsedMs - now).coerceAtLeast(1_000L)
        } else {
            (state.sleepTimerRemainingSec * 1_000L).coerceAtLeast(1_000L)
        }
        sleepTimerGeneration.incrementAndGet()
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        val displaySec = ceil(sleepTimerPausedRemainingMs / 1000.0).toLong().coerceAtLeast(1L)
        _uiState.update {
            it.copy(
                sleepTimerRemainingSec = displaySec,
                sleepTimerIsPaused = true,
                sleepTimerDimFactor = 0f
            )
        }
    }

    fun resumeSleepTimer() {
        val state = _uiState.value
        if (state.sleepTimerMode != SleepTimerMode.COUNTDOWN || state.sleepTimerRemainingSec == null) return
        if (!state.sleepTimerIsPaused) return

        val remMs = if (sleepTimerPausedRemainingMs > 0L) {
            sleepTimerPausedRemainingMs
        } else {
            (state.sleepTimerRemainingSec * 1_000L).coerceAtLeast(1_000L)
        }
        val gen = sleepTimerGeneration.incrementAndGet()
        sleepTimerDeadlineElapsedMs = elapsedRealtimeMsProvider() + remMs
        sleepTimerPausedRemainingMs = 0L
        _uiState.update {
            it.copy(
                sleepTimerIsPaused = false,
                sleepTimerRemainingSec = ceil(remMs / 1000.0).toLong().coerceAtLeast(1L),
                sleepTimerDimFactor = computeSleepTimerDimFactor(remMs)
            )
        }
        launchSleepTimerTicker(gen)
    }

    fun togglePauseSleepTimer() {
        if (_uiState.value.sleepTimerMode != SleepTimerMode.COUNTDOWN || _uiState.value.sleepTimerRemainingSec == null) {
            return
        }
        if (_uiState.value.sleepTimerIsPaused) {
            resumeSleepTimer()
        } else {
            pauseSleepTimer()
        }
    }

    fun resetSleepTimer() {
        val state = _uiState.value
        when (state.sleepTimerMode) {
            SleepTimerMode.COUNTDOWN -> {
                if (state.sleepTimerTotalSec > 0L) {
                    startSleepTimerSeconds(state.sleepTimerTotalSec)
                }
            }
            SleepTimerMode.END_OF_TRACK -> setSleepTimerEndOfTrack()
            SleepTimerMode.OFF -> {
                if (state.sleepTimerTotalSec > 0L) {
                    startSleepTimerSeconds(state.sleepTimerTotalSec)
                }
            }
        }
    }

    fun dismissSleepTimerExpiredState() {
        _uiState.update {
            if (!it.sleepTimerExpired && it.sleepTimerDimFactor <= 0f) {
                it
            } else {
                it.copy(
                    sleepTimerExpired = false,
                    sleepTimerDimFactor = 0f
                )
            }
        }
    }

    fun cancelSleepTimer() {
        clearSleepTimerInternals(restoreRepeatMode = true)
        _uiState.update {
            it.copy(
                sleepTimerMode = SleepTimerMode.OFF,
                sleepTimerRemainingSec = null,
                sleepTimerTotalSec = 0L,
                sleepTimerIsPaused = false,
                sleepTimerEndOfTrackUri = null,
                sleepTimerDimFactor = 0f,
                sleepTimerExpired = false
            )
        }
    }

    internal fun advanceSleepTimerBySeconds(seconds: Long) {
        val state = _uiState.value
        if (state.sleepTimerMode != SleepTimerMode.COUNTDOWN || state.sleepTimerRemainingSec == null) return
        if (state.sleepTimerIsPaused || seconds <= 0L) return
        sleepTimerDeadlineElapsedMs -= seconds * 1000L
        syncSleepTimerFromClock()
    }

    fun clearErrorMessage() {
        _uiState.update { it.copy(errorMessage = null, classifiedError = null) }
        syncDiagnosticSnapshot()
    }

    fun clearNonFatalNotice() {
        _uiState.update { it.copy(nonFatalNotice = null) }
    }

    fun buildCastSourceSnapshot(
        currentPositionOverrideMs: Long? = null,
        isIptvSource: Boolean = false
    ): com.prismplay.cast.CastMediaSource? {
        val state = _uiState.value
        val uri = state.uri.trim()
        if (uri.isEmpty()) return null
        val isLocal = uri.startsWith("content://", ignoreCase = true) ||
            uri.startsWith("file://", ignoreCase = true) ||
            uri.startsWith("/")
        val livePos = try {
            player.currentPosition.coerceAtLeast(0L)
        } catch (_: Throwable) {
            state.currentPositionMs
        }
        val startPos = (currentPositionOverrideMs ?: livePos.takeIf { it > 0L } ?: state.currentPositionMs)
            .coerceAtLeast(0L)
        return com.prismplay.cast.CastMediaSource(
            uri = uri,
            title = state.title.ifBlank { "PrismPlay Media" },
            isLocalContent = isLocal,
            isStream = state.isStream,
            isLiveStream = state.isLiveStream,
            isIptv = isIptvSource,
            isAudioOnly = state.isAudioOnlyMode || (!state.hasVideoTrack && state.audioTracks.isNotEmpty()),
            durationMs = state.durationMs.coerceAtLeast(0L),
            startPositionMs = if (state.isLiveStream) 0L else startPos,
            mimeType = activeExplicitMimeType,
            drmLicenseType = activeDrmLicenseType,
            drmLicenseKey = activeDrmLicenseKey,
            headers = activeHeaders,
            subtitleUri = lastExternalSubtitleUri?.toString(),
            subtitleMimeType = lastExternalSubtitleMime,
            subtitleLanguage = state.subtitleTracks.firstOrNull { it.isSelected }?.language,
            audioTrackCount = state.audioTracks.size,
            subtitleTrackCount = state.subtitleTracks.size
        )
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
        syncSleepTimerFromClock()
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
                        val trackName = formatAudioTrackDisplayName(format, audioList.size + 1)
                        val rawId = format.id?.takeIf { it.isNotBlank() }
                        val uniqueId = if (rawId != null && audioList.none { it.id == rawId }) {
                            rawId
                        } else {
                            "audio_${groupIndex}_$i"
                        }
                        audioList.add(
                            AudioTrackItem(
                                id = uniqueId,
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
                            val fpsPart = if (format.frameRate > 0f && !format.frameRate.isNaN()) {
                                val rounded = format.frameRate.roundToInt()
                                if (rounded >= 45) " ${rounded}fps" else ""
                            } else ""
                            val bitratePart = if (format.bitrate > 0) " (${format.bitrate / 1000} kbps)" else ""
                            val label = "${format.height}p$fpsPart$bitratePart"
                            videoList.add(
                                VideoTrackItem(
                                    id = format.id ?: "video_${groupIndex}_$i",
                                    width = format.width,
                                    height = format.height,
                                    bitrate = format.bitrate,
                                    label = label,
                                    isSelected = group.isTrackSelected(i),
                                    frameRate = if (format.frameRate > 0f) format.frameRate else 0f
                                )
                            )
                        }
                    }
                }
            }
        }

        val uniqueVideoTracks = videoList
            .distinctBy { Triple(it.height, it.bitrate / 150_000, it.frameRate.roundToInt()) }
            .sortedWith(compareByDescending<VideoTrackItem> { it.height }.thenByDescending { it.bitrate })
        val hasVideo = uniqueVideoTracks.isNotEmpty() || _uiState.value.videoWidthPx > 0

        val videoFormat = try { player.videoFormat } catch (_: Throwable) { null }
        val audioFormat = try { player.audioFormat } catch (_: Throwable) { null }
        val videoCodecLabel = if (hasVideo && videoFormat != null) {
            formatVideoCodecLabel(videoFormat.sampleMimeType, videoFormat.codecs)
        } else "N/A"
        val audioCodecLabel = formatAudioCodecLabel(audioFormat?.sampleMimeType)
        val audioSampleRate = audioFormat?.sampleRate?.takeIf { it > 0 } ?: 0
        val audioChannelCount = audioFormat?.channelCount?.takeIf { it > 0 } ?: 0
        val audioChannelConfig = formatChannelLayout(audioChannelCount)
        val sampleRateLabel = if (audioSampleRate > 0) {
            " • ${audioSampleRate / 1000}kHz"
        } else ""
        val rawVideoBitrate = when {
            videoFormat == null -> 0
            videoFormat.bitrate > 0 -> videoFormat.bitrate / 1000
            videoFormat.averageBitrate > 0 -> videoFormat.averageBitrate / 1000
            videoFormat.peakBitrate > 0 -> videoFormat.peakBitrate / 1000
            else -> 0
        }
        val rawAudioBitrate = when {
            audioFormat == null -> 0
            audioFormat.bitrate > 0 -> audioFormat.bitrate / 1000
            audioFormat.averageBitrate > 0 -> audioFormat.averageBitrate / 1000
            audioFormat.peakBitrate > 0 -> audioFormat.peakBitrate / 1000
            else -> 0
        }
        val effectiveBitrate = if (rawVideoBitrate > 0) rawVideoBitrate else rawAudioBitrate
        val bufferedLead = try {
            (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
        } catch (_: Throwable) {
            0L
        }
        val bufferedPct = try {
            player.bufferedPercentage.coerceIn(0, 100)
        } catch (_: Throwable) {
            -1
        }
        val fpsNumeric = when {
            videoFormat != null && videoFormat.frameRate > 0f && !videoFormat.frameRate.isNaN() -> videoFormat.frameRate
            measuredFpsValue > 0.5f -> measuredFpsValue
            else -> 0f
        }
        val fpsLabel = if (fpsNumeric > 0f) {
            if (kotlin.math.abs(fpsNumeric - fpsNumeric.roundToInt()) < 0.05f) {
                "${fpsNumeric.roundToInt()} fps"
            } else {
                String.format(Locale.US, "%.2f fps", fpsNumeric)
            }
        } else "N/A"

        val currentStats = _uiState.value.stats
        val resolutionLabel = when {
            videoFormat != null && videoFormat.width > 0 && videoFormat.height > 0 ->
                "${videoFormat.width}×${videoFormat.height}"
            _uiState.value.videoWidthPx > 0 && _uiState.value.videoHeightPx > 0 ->
                "${_uiState.value.videoWidthPx}×${_uiState.value.videoHeightPx}"
            !hasVideo && audioList.isNotEmpty() -> "Audio Only"
            else -> "N/A"
        }
        val stats = currentStats.copy(
            resolution = resolutionLabel,
            codec = videoCodecLabel,
            bitrateKbps = effectiveBitrate,
            videoBitrateKbps = rawVideoBitrate,
            audioCodec = audioCodecLabel,
            audioBitrateKbps = rawAudioBitrate,
            audioSampleRateHz = audioSampleRate,
            audioChannelCount = audioChannelCount,
            audioChannelConfig = audioChannelConfig,
            audioFormat = if (audioCodecLabel == "N/A") "N/A" else "$audioCodecLabel$sampleRateLabel",
            videoDecoderName = activeVideoDecoderName.ifBlank { currentStats.videoDecoderName },
            isHardwareVideoDecoder = if (activeVideoDecoderName.isNotBlank()) {
                isLikelyHardwareDecoder(activeVideoDecoderName)
            } else currentStats.isHardwareVideoDecoder,
            audioDecoderName = activeAudioDecoderName.ifBlank { currentStats.audioDecoderName },
            bufferedDurationMs = bufferedLead,
            bufferedPercent = bufferedPct,
            droppedFrames = droppedFramesTotal,
            fps = fpsLabel,
            audioTrackCount = audioList.size,
            subtitleTrackCount = subList.size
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
        val lowerUri = uriString.substringBefore("?").lowercase(Locale.US)
        val lowerTitle = title.lowercase(Locale.US)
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
                val isPlayingNow = try { player.isPlaying } catch (_: Throwable) { false }
                val playbackStateNow = try { player.playbackState } catch (_: Throwable) { Player.STATE_IDLE }
                val isBufferingNow = playbackStateNow == Player.STATE_BUFFERING

                if (!isPlayingNow && !isBufferingNow) {
                    delay(500L)
                    continue
                }

                val rawPos = try {
                    player.currentPosition.coerceAtLeast(0L)
                } catch (_: Throwable) {
                    0L
                }
                val recentlySeeked = (System.currentTimeMillis() - lastSeekTimestampMs) < 1200L
                val isSeekingBuffering = recentlySeeked && isBufferingNow
                val current = when {
                    PlaybackResumePolicy.shouldPreservePendingPosition(
                        pendingResumePositionMs = pendingResumePositionMs,
                        isPlaybackReady = playbackStateNow == Player.STATE_READY,
                        reportedPositionMs = rawPos
                    ) -> pendingResumePositionMs
                    isSeekingBuffering && rawPos == 0L && _uiState.value.currentPositionMs > 0L ->
                        _uiState.value.currentPositionMs
                    else -> rawPos
                }
                val duration = resolveKnownDurationMs()
                val buffered = try {
                    player.bufferedPosition.coerceAtLeast(0L)
                } catch (_: Throwable) {
                    0L
                }
                val liveNow = try {
                    player.isCurrentMediaItemLive || activeResolvedPlan?.isLikelyLive == true
                } catch (_: Throwable) {
                    activeResolvedPlan?.isLikelyLive == true
                }
                val liveOffset = try {
                    val raw = player.currentLiveOffset
                    if (raw == C.TIME_UNSET || raw < 0L) 0L else raw
                } catch (_: Throwable) {
                    0L
                }
                val atLiveEdge = !liveNow || liveOffset < 15_000L

                val ab = _uiState.value.abRepeat
                if (ab.enabled && ab.pointA != null && ab.pointB != null && ab.pointB > ab.pointA) {
                    if (current >= ab.pointB) {
                        seekTo(ab.pointA)
                    }
                }

                val bufferedPctNow = try {
                    player.bufferedPercentage.coerceIn(0, 100)
                } catch (_: Throwable) {
                    -1
                }

                // Measure live rendered FPS from real ExoPlayer DecoderCounters (minimum overhead, sampled every >=1s)
                val nowMs = System.currentTimeMillis()
                val counters = try { player.videoDecoderCounters } catch (_: Throwable) { null }
                if (counters != null) {
                    counters.ensureUpdated()
                    val rendered = counters.renderedOutputBufferCount
                    val droppedFromCounters = counters.droppedBufferCount
                    if (droppedFromCounters > droppedFramesTotal) {
                        droppedFramesTotal = droppedFromCounters
                    }
                    if (lastFpsSampleTimeMs == 0L) {
                        lastFpsSampleTimeMs = nowMs
                        lastRenderedFrameCount = rendered
                    } else {
                        val elapsed = nowMs - lastFpsSampleTimeMs
                        if (elapsed >= 1000L && isPlayingNow) {
                            val deltaFrames = (rendered - lastRenderedFrameCount).coerceAtLeast(0)
                            if (deltaFrames > 0) {
                                measuredFpsValue = (deltaFrames * 1000f) / elapsed.toFloat()
                            }
                            lastFpsSampleTimeMs = nowMs
                            lastRenderedFrameCount = rendered
                        }
                    }
                }
                val liveVideoFmt = try { player.videoFormat } catch (_: Throwable) { null }
                val liveFpsNumeric = when {
                    measuredFpsValue > 0.5f -> measuredFpsValue
                    liveVideoFmt != null && liveVideoFmt.frameRate > 0f && !liveVideoFmt.frameRate.isNaN() -> liveVideoFmt.frameRate
                    else -> 0f
                }
                val liveFpsLabel = if (liveFpsNumeric > 0f) {
                    if (kotlin.math.abs(liveFpsNumeric - liveFpsNumeric.roundToInt()) < 0.05f) {
                        "${liveFpsNumeric.roundToInt()} fps"
                    } else {
                        String.format(Locale.US, "%.1f fps", liveFpsNumeric)
                    }
                } else {
                    _uiState.value.stats.fps
                }

                _uiState.update {
                    it.copy(
                        currentPositionMs = current,
                        durationMs = duration,
                        bufferedPositionMs = buffered,
                        isLiveStream = liveNow,
                        liveOffsetMs = liveOffset,
                        isAtLiveEdge = atLiveEdge,
                        stats = it.stats.copy(
                            bufferedDurationMs = (buffered - current).coerceAtLeast(0L),
                            bufferedPercent = bufferedPctNow,
                            droppedFrames = droppedFramesTotal,
                            fps = liveFpsLabel
                        )
                    )
                }
                delay(200L)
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

    internal fun formatAudioTrackDisplayName(format: Format, trackNumber: Int): String {
        val explicitLabel = format.label?.trim()?.takeIf { it.isNotEmpty() }
        if (explicitLabel != null) return explicitLabel

        val rawLang = format.language?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals("und", ignoreCase = true)
        }
        if (rawLang != null) {
            val normalized = Util.normalizeLanguageCode(rawLang)
            val locale = Locale.forLanguageTag(normalized)
            val displayLang = locale.getDisplayLanguage(Locale.ENGLISH).trim()
            if (displayLang.isNotEmpty() && !displayLang.equals(normalized, ignoreCase = true)) {
                return displayLang.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.ENGLISH) else ch.toString()
                }
            }
            return normalized
        }

        val codecTag = formatAudioCodecLabel(format.sampleMimeType)
        return codecTag.takeIf { it != "--" }?.let { "$it Audio $trackNumber" }
            ?: "Audio Track $trackNumber"
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        liveRecoveryJob?.cancel()
        unregisterNetworkCallback()
        notificationArtworkJob?.cancel()
        stopProgressPolling()
        clearSleepTimerInternals(restoreRepeatMode = true)
        releaseLoudnessEnhancer()
        equalizerDspController.release()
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
