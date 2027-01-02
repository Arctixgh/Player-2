package com.prismplay.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.prismplay.cast.CastCompatibilityResolver
import com.prismplay.cast.CastCompatibilityResult
import com.prismplay.cast.CastDevice
import com.prismplay.cast.CastDisconnectBehavior
import com.prismplay.cast.CastManager
import com.prismplay.cast.CastMediaSource
import com.prismplay.cast.CastPlaybackUiState
import com.prismplay.cast.CastProtocol
import com.prismplay.cast.CastProtocolPreference
import com.prismplay.data.backup.PrismBackupSerializer
import com.prismplay.data.backup.PrismLibraryBackupSerializer
import com.prismplay.data.local.LocalMediaSnapshotCache
import com.prismplay.deeplink.DeepLinkConfig
import com.prismplay.deeplink.DeepLinkParser
import com.prismplay.deeplink.DeepLinkUiEvent
import com.prismplay.deeplink.ExternalLinkResolver
import com.prismplay.deeplink.ExternalMediaKind
import com.prismplay.deeplink.IncomingMediaItem
import com.prismplay.deeplink.IntentDeduplicator
import com.prismplay.deeplink.ParsedDeepLinkAction
import com.prismplay.deeplink.PendingExternalSubtitle
import com.prismplay.diagnostics.UriSanitizer
import com.prismplay.data.model.FavoriteVideoEntity
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.PlaylistEntity
import com.prismplay.data.model.PlaylistItemEntity
import com.prismplay.data.model.StreamBookmarkEntity
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.data.preferences.NavigationPosition
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.StartupUiHints
import com.prismplay.data.preferences.StreamBufferMode
import com.prismplay.data.preferences.StreamingQualityLimit
import com.prismplay.data.preferences.SwipeScreenStyle
import com.prismplay.data.repository.PlayerRepository
import com.prismplay.hasAnyMediaReadPermission
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.CrashReport
import com.prismplay.diagnostics.DiagnosticLogEntry
import com.prismplay.diagnostics.LogCategory
import com.prismplay.diagnostics.LogViewerFilter
import com.prismplay.player.ApexPlayerManager
import com.prismplay.player.AutoPlayCountdownState
import com.prismplay.player.CustomizationCategory
import com.prismplay.player.DecoderPreference
import com.prismplay.player.DefaultAudioTrackMode
import com.prismplay.player.DefaultOrientationMode
import com.prismplay.player.EqualizerPreset
import com.prismplay.player.EqualizerState
import com.prismplay.ui.components.PipFloatingPosition
import com.prismplay.player.GestureAction
import com.prismplay.player.GestureSlot
import com.prismplay.player.HudControlId
import com.prismplay.player.HudPreset
import com.prismplay.player.LockUnlockMode
import com.prismplay.player.PlaybackQueueLogic
import com.prismplay.player.PlaybackQueuePersistence
import com.prismplay.player.PlaybackQueueState
import com.prismplay.player.PlayerUiState
import com.prismplay.player.PreferredZoomMode
import com.prismplay.player.PreviousButtonAction
import com.prismplay.player.PrismMediaSessionBridge
import com.prismplay.player.PrismQueueNavigator
import com.prismplay.player.QueueSourceType
import com.prismplay.player.RepeatOption
import com.prismplay.player.SleepTimerMode
import com.prismplay.player.VideoEnhancementConfig
import com.prismplay.player.VideoEnhancementPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.prismplay.iptv.IptvController
import com.prismplay.iptv.IptvRepository
import com.prismplay.streaming.ResolvedStreamPlan
import com.prismplay.streaming.StreamResolutionOutcome
import com.prismplay.streaming.UniversalStreamResolver
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.theme.ThemeProvider
import com.prismplay.updater.AppUpdateManager
import com.prismplay.updater.AppUpdateUiState

enum class AppDestination(val id: String, val label: String) {
    HOME("HOME", "Home"),
    DISCOVER("DISCOVER", "Discover"),
    LIBRARY("LIBRARY", "Library"),
    ONLINE("ONLINE", "Online"),
    IPTV("IPTV", "IPTV"),
    PLAYLISTS("PLAYLISTS", "Vault"),
    SETTINGS("SETTINGS", "Settings"),
    COLOR_THEME("COLOR_THEME", "Color Theme"),
    NAV_BAR_STYLE("NAV_BAR_STYLE", "Bar Style"),
    MAIN_SUBTITLE_SETTINGS("MAIN_SUBTITLE_SETTINGS", "Main Subtitles"),
    PIP_SUBTITLE_SETTINGS("PIP_SUBTITLE_SETTINGS", "PiP Subtitles"),
    PLAYER_CUSTOMIZATION("PLAYER_CUSTOMIZATION", "Customization"),
    ABOUT("ABOUT", "About"),
    FAQ("FAQ", "FAQ"),
    DIAGNOSTICS("DIAGNOSTICS", "Diagnostics"),
    CUSTOM_THEME_BUILDER("CUSTOM_THEME_BUILDER", "Theme Studio"),
    CLOUD_SYNC_HUB("CLOUD_SYNC_HUB", "Local Backup"),
    GESTURE_TUTORIAL("GESTURE_TUTORIAL", "Gesture Guide"),
    PLAYER("PLAYER", "Player")
}

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    init {
        AppLogger.init(application)
    }

    val repository = PlayerRepository(application)
    val themeProvider = ThemeProvider(repository.preferences, viewModelScope)
    val selectedColorTheme: StateFlow<PrismColorTheme> = themeProvider.selectedTheme
    val userStoreTheme: StateFlow<PrismColorTheme> = themeProvider.userStoreTheme
    val selectedVisualStyle: StateFlow<PrismVisualStyle> = themeProvider.selectedVisualStyle
    val themeError: StateFlow<String?> = themeProvider.lastThemeError
    val playerManager = ApexPlayerManager(application)
    val updateManager = AppUpdateManager(
        context = application,
        scope = viewModelScope
    )
    val updateState: StateFlow<AppUpdateUiState> = updateManager.uiState
    val iptv = IptvController(
        repository = IptvRepository(application),
        scope = viewModelScope,
        onLaunchPlayback = { uri, title, headers, drmLicenseType, drmLicenseKey, queue, queueIndex, artworkUrl ->
            playMedia(
                uri = uri,
                title = title,
                startPosMs = 0L,
                headers = headers,
                drmLicenseType = drmLicenseType,
                drmLicenseKey = drmLicenseKey,
                isStream = true,
                queue = queue.takeIf { it.isNotEmpty() },
                queueIndex = queueIndex,
                queueSourceType = QueueSourceType.IPTV,
                queueSourceLabel = "Live Channels",
                forceAutoPlay = true,
                artworkUrl = artworkUrl
            )
        }
    )

    val playerState: StateFlow<PlayerUiState> = playerManager.uiState
    val castManager: CastManager = CastManager(
        context = application,
        scope = viewModelScope,
        onPauseLocalForCast = {
            cancelAutoPlayCountdown("cast_handoff")
            recordCurrentProgress()
            playerManager.pause()
        },
        onRestoreLocalPlayback = { resumePositionMs, resumePlaying ->
            val current = playerManager.uiState.value
            if (current.uri.isNotBlank()) {
                if (!current.isLiveStream && resumePositionMs > 0L) {
                    playerManager.seekTo(resumePositionMs)
                }
                if (resumePlaying) {
                    playerManager.play()
                }
            }
        },
        onMediaCompletedOnReceiver = {
            recordCurrentProgress()
        }
    )
    val castState: StateFlow<CastPlaybackUiState> = castManager.uiState
    val diagnosticLogs: StateFlow<List<DiagnosticLogEntry>> = AppLogger.logs
    val crashReports: StateFlow<List<CrashReport>> = AppLogger.crashReports

    val startupUiHints: StartupUiHints = repository.preferences.readStartupUiHintsSync()

    private val _isHistoryLoading = MutableStateFlow(true)
    val isHistoryLoading: StateFlow<Boolean> = _isHistoryLoading.asStateFlow()

    private val _isContinueWatchingLoading = MutableStateFlow(true)
    val isContinueWatchingLoading: StateFlow<Boolean> = _isContinueWatchingLoading.asStateFlow()

    private val _isBookmarksLoading = MutableStateFlow(true)
    val isBookmarksLoading: StateFlow<Boolean> = _isBookmarksLoading.asStateFlow()

    private val _isFavoritesLoading = MutableStateFlow(true)
    val isFavoritesLoading: StateFlow<Boolean> = _isFavoritesLoading.asStateFlow()

    private val _isPlaylistsLoading = MutableStateFlow(true)
    val isPlaylistsLoading: StateFlow<Boolean> = _isPlaylistsLoading.asStateFlow()

    val isVaultLoading: StateFlow<Boolean> = combine(
        _isPlaylistsLoading,
        _isFavoritesLoading,
        _isHistoryLoading
    ) { playlistsLoading, favoritesLoading, historyLoading ->
        playlistsLoading || favoritesLoading || historyLoading
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val history: StateFlow<List<WatchHistoryEntity>> = repository.history
        .onEach { list ->
            _isHistoryLoading.value = false
            repository.preferences.updateStartupUiHints(historyCount = list.size)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val continueWatching: StateFlow<List<WatchHistoryEntity>> = repository.continueWatching
        .map { list -> com.prismplay.player.PlaybackResumePolicy.deduplicateContinueWatching(list) }
        .distinctUntilChanged()
        .onEach { list ->
            _isContinueWatchingLoading.value = false
            repository.preferences.updateStartupUiHints(continueWatchingCount = list.size)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val bookmarks: StateFlow<List<StreamBookmarkEntity>> = repository.bookmarks
        .onEach { list ->
            _isBookmarksLoading.value = false
            repository.preferences.updateStartupUiHints(bookmarksCount = list.size)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favorites: StateFlow<List<FavoriteVideoEntity>> = repository.favorites
        .onEach { list ->
            _isFavoritesLoading.value = false
            repository.preferences.updateStartupUiHints(favoritesCount = list.size)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = repository.playlists
        .onEach { list ->
            _isPlaylistsLoading.value = false
            repository.preferences.updateStartupUiHints(playlistsCount = list.size)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val settings: StateFlow<PlayerSettings> = repository.settings
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            repository.preferences.readStartupSettingsSync()
        )

    private val _localVideos = MutableStateFlow<List<MediaItemModel>>(emptyList())
    val localVideos: StateFlow<List<MediaItemModel>> = _localVideos.asStateFlow()

    private val _localAudio = MutableStateFlow<List<MediaItemModel>>(emptyList())
    val localAudio: StateFlow<List<MediaItemModel>> = _localAudio.asStateFlow()

    private val _isLocalMediaLoading = MutableStateFlow(hasAnyMediaReadPermission(application))
    val isLocalMediaLoading: StateFlow<Boolean> = _isLocalMediaLoading.asStateFlow()

    private val _currentDestination = MutableStateFlow(AppDestination.HOME)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _diagnosticsFilter = MutableStateFlow(LogViewerFilter.ALL)
    val diagnosticsFilter: StateFlow<LogViewerFilter> = _diagnosticsFilter.asStateFlow()

    private val _playerCustomizationCategory = MutableStateFlow(CustomizationCategory.HUD)
    val playerCustomizationCategory: StateFlow<CustomizationCategory> = _playerCustomizationCategory.asStateFlow()

    private val _playerCustomizationHighlightId = MutableStateFlow<String?>(null)
    val playerCustomizationHighlightId: StateFlow<String?> = _playerCustomizationHighlightId.asStateFlow()

    private val _isInAppPip = MutableStateFlow(false)
    val isInAppPip: StateFlow<Boolean> = _isInAppPip.asStateFlow()

    private val _pipFloatingPosition = MutableStateFlow(PipFloatingPosition())
    val pipFloatingPosition: StateFlow<PipFloatingPosition> = _pipFloatingPosition.asStateFlow()

    private val _isMiniAudioPlayerActive = MutableStateFlow(false)
    val isMiniAudioPlayerActive: StateFlow<Boolean> = _isMiniAudioPlayerActive.asStateFlow()

    internal var universalStreamResolver: UniversalStreamResolver = UniversalStreamResolver()
    internal var externalLinkResolver: ExternalLinkResolver = ExternalLinkResolver(
        context = application,
        streamResolver = universalStreamResolver
    )
    internal val intentDeduplicator = IntentDeduplicator()

    private val _deepLinkEvent = MutableStateFlow<DeepLinkUiEvent>(DeepLinkUiEvent.Idle)
    val deepLinkEvent: StateFlow<DeepLinkUiEvent> = _deepLinkEvent.asStateFlow()

    private val _deepLinkFeedbackBanner = MutableStateFlow<String?>(null)
    val deepLinkFeedbackBanner: StateFlow<String?> = _deepLinkFeedbackBanner.asStateFlow()

    private val _pendingExternalSubtitle = MutableStateFlow<PendingExternalSubtitle?>(null)
    val pendingExternalSubtitle: StateFlow<PendingExternalSubtitle?> = _pendingExternalSubtitle.asStateFlow()

    private val _vaultTabRequest = MutableStateFlow<Int?>(null)
    val vaultTabRequest: StateFlow<Int?> = _vaultTabRequest.asStateFlow()

    private val _libraryFilterRequest = MutableStateFlow<Int?>(null)
    val libraryFilterRequest: StateFlow<Int?> = _libraryFilterRequest.asStateFlow()

    private val queuePersistence = PlaybackQueuePersistence(application)

    private val _playbackQueue = MutableStateFlow<List<MediaItemModel>>(emptyList())
    val playbackQueue: StateFlow<List<MediaItemModel>> = _playbackQueue.asStateFlow()

    private val _playbackQueueState = MutableStateFlow(PlaybackQueueState())
    val playbackQueueState: StateFlow<PlaybackQueueState> = _playbackQueueState.asStateFlow()

    // Session-scoped Video Enhancement state used when rememberVideoAdjustments is OFF,
    // surviving orientation changes, HUD visibility toggles, and PiP window transitions cleanly.
    private val _sessionVideoEnhancement = MutableStateFlow(VideoEnhancementConfig.NORMAL)
    val sessionVideoEnhancement: StateFlow<VideoEnhancementConfig> = _sessionVideoEnhancement.asStateFlow()

    data class WalkthroughLaunchRequest(
        val startFeatureId: String? = null,
        val token: Long = System.nanoTime()
    )

    private val _walkthroughLaunchRequest = MutableStateFlow<WalkthroughLaunchRequest?>(null)
    val walkthroughLaunchRequest: StateFlow<WalkthroughLaunchRequest?> = _walkthroughLaunchRequest.asStateFlow()

    private val _hasCompletedWalkthrough = MutableStateFlow(false)
    val hasCompletedWalkthrough: StateFlow<Boolean> = _hasCompletedWalkthrough.asStateFlow()

    private var walkthroughReturnDestination: AppDestination? = null

    private var deepLinkResolveJob: Job? = null
    private var feedbackDismissJob: Job? = null
    private var lastRetryableAction: ParsedDeepLinkAction? = null
    private var lastRetryableStreamRequest: (() -> Unit)? = null

    private var previousDestination: AppDestination = AppDestination.HOME
    private var historySaveJob: Job? = null
    private var lastProgressSaveJob: Job? = null
    private var autoPlayCountdownJob: Job? = null
    private var activeOriginalSourceUri: String? = null
    private val progressPersistenceScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )
    private val recentSavedPositions = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Long>>()
    @Volatile
    private var lastPersistedProgressUri: String? = null
    @Volatile
    private var lastPersistedProgressPosMs: Long = -1L
    @Volatile
    private var lastPersistedProgressDurationMs: Long = -1L

    private var activeQueue: List<MediaItemModel> = emptyList()
    private var activeQueueIndex: Int = -1
    private var queueSourceType: QueueSourceType = QueueSourceType.SINGLE
    private var queueSourceLabel: String = ""

    private fun isStreamUri(uri: String): Boolean {
        val trimmed = uri.trim()
        return trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("rtsp://", ignoreCase = true) ||
            trimmed.startsWith("rtsps://", ignoreCase = true) ||
            trimmed.startsWith("rtmp://", ignoreCase = true) ||
            trimmed.startsWith("udp://", ignoreCase = true) ||
            trimmed.startsWith("rtp://", ignoreCase = true) ||
            trimmed.startsWith("mms://", ignoreCase = true)
    }

    private val queueNavigator = object : PrismQueueNavigator {
        override fun hasNextMediaItem(): Boolean {
            val state = playerManager.uiState.value
            if (state.isStandaloneStreamOnly) return false
            if (state.isIptvLiveSession && iptv.activeIptvSession.value.isActive) {
                return iptv.activeIptvSession.value.hasNextChannel
            }
            return activeQueue.isNotEmpty() && activeQueueIndex + 1 in activeQueue.indices
        }

        override fun hasPreviousMediaItem(): Boolean {
            val state = playerManager.uiState.value
            if (state.isStandaloneStreamOnly) return false
            if (state.isIptvLiveSession && iptv.activeIptvSession.value.isActive) {
                return iptv.activeIptvSession.value.hasPreviousChannel
            }
            return PlaybackQueueLogic.resolvePreviousAction(
                state = _playbackQueueState.value,
                currentPositionMs = state.currentPositionMs
            ) != PreviousButtonAction.DISABLED
        }

        override fun seekToNextMediaItem() {
            if (!playerManager.uiState.value.isStandaloneStreamOnly) {
                playNextInQueue()
            }
        }

        override fun seekToPreviousMediaItem() {
            if (!playerManager.uiState.value.isStandaloneStreamOnly) {
                playPreviousInQueue()
            }
        }
    }

    init {
        loadLocalVideos()
        startHistoryProgressRecorder()

        viewModelScope.launch {
            settings
                .map { it.streamBufferMode to it.streamingQualityLimit }
                .distinctUntilChanged()
                .collect { (bufferMode, qualityLimit) ->
                    playerManager.setStreamingQualityLimit(qualityLimit)
                    playerManager.setStreamBufferMode(bufferMode)
                }
        }

        viewModelScope.launch {
            playerState
                .map { Triple(it.isIptvLiveSession, it.isBuffering, it.errorMessage) }
                .distinctUntilChanged()
                .collect { (isIptv, isBuffering, errorMsg) ->
                    if (isIptv) {
                        if (!errorMsg.isNullOrBlank()) {
                            iptv.markChannelPlaybackSettled(isSuccess = false, errorSummary = errorMsg)
                        } else if (!isBuffering) {
                            iptv.markChannelPlaybackSettled(isSuccess = true)
                        }
                    }
                }
        }

        val initialSettings = repository.preferences.readStartupSettingsSync()
        castManager.updateSettings(initialSettings.toCastSettingsConfig())
        viewModelScope.launch {
            settings
                .map { it.toCastSettingsConfig() }
                .distinctUntilChanged()
                .collect { castConfig ->
                    castManager.updateSettings(castConfig)
                }
        }
        playerManager.syncEqualizerSettings(
            enabled = initialSettings.eqEnabled,
            presetId = initialSettings.eqPreset,
            bandLevelsDb = initialSettings.eqBandLevelsDb,
            customBandLevelsDb = initialSettings.eqCustomBandLevelsDb,
            bassBoostPercent = initialSettings.eqBassBoostPercent
        )

        viewModelScope.launch {
            settings
                .map { s ->
                    listOf(
                        s.eqEnabled,
                        s.eqPreset,
                        s.eqBandLevelsDb,
                        s.eqCustomBandLevelsDb,
                        s.eqBassBoostPercent
                    )
                }
                .distinctUntilChanged()
                .collect {
                    val s = settings.value
                    playerManager.syncEqualizerSettings(
                        enabled = s.eqEnabled,
                        presetId = s.eqPreset,
                        bandLevelsDb = s.eqBandLevelsDb,
                        customBandLevelsDb = s.eqCustomBandLevelsDb,
                        bassBoostPercent = s.eqBassBoostPercent
                    )
                }
        }

        playerManager.onEqualizerStateChanged = { eq ->
            persistEqualizerState(eq)
        }
        playerManager.onAudioLanguageSelected = { langCode ->
            updateLastSelectedAudioLanguage(langCode)
        }

        playerManager.setDecoderPreference(initialSettings.resolvedDecoderPreference())
        playerManager.applyTrackLanguageDefaults(
            audioTrackMode = initialSettings.resolvedDefaultAudioTrackMode(),
            preferredAudioLanguage = initialSettings.preferredAudioLanguage,
            lastSelectedAudioLanguage = initialSettings.lastSelectedAudioLanguage,
            subtitlesEnabledByDefault = initialSettings.defaultSubtitlesEnabled,
            preferredSubtitleLanguage = initialSettings.preferredSubtitleLanguage
        )

        viewModelScope.launch {
            settings
                .map { s ->
                    listOf(
                        s.decoderPreference,
                        s.defaultAudioTrackMode,
                        s.preferredAudioLanguage,
                        s.lastSelectedAudioLanguage,
                        s.defaultSubtitlesEnabled,
                        s.preferredSubtitleLanguage
                    )
                }
                .distinctUntilChanged()
                .collect {
                    val s = settings.value
                    playerManager.setDecoderPreference(s.resolvedDecoderPreference())
                    playerManager.applyTrackLanguageDefaults(
                        audioTrackMode = s.resolvedDefaultAudioTrackMode(),
                        preferredAudioLanguage = s.preferredAudioLanguage,
                        lastSelectedAudioLanguage = s.lastSelectedAudioLanguage,
                        subtitlesEnabledByDefault = s.defaultSubtitlesEnabled,
                        preferredSubtitleLanguage = s.preferredSubtitleLanguage
                    )
                }
        }

        viewModelScope.launch {
            combine(
                iptv.isInitialDataLoading,
                iptv.playlists,
                iptv.allChannels
            ) { loading, pls, chs ->
                if (!loading) Triple(pls.size, chs.size, true) else Triple(0, 0, false)
            }
                .distinctUntilChanged()
                .collect { (plCount, chCount, ready) ->
                    if (ready) {
                        repository.preferences.updateStartupUiHints(
                            iptvPlaylistsCount = plCount,
                            iptvChannelsCount = chCount
                        )
                    }
                }
        }

        val restoredQueue = queuePersistence.restore()
        if (restoredQueue != null && restoredQueue.items.isNotEmpty()) {
            activeQueue = restoredQueue.items
            activeQueueIndex = restoredQueue.currentIndex.coerceIn(0, restoredQueue.items.lastIndex)
            queueSourceType = restoredQueue.sourceType
            queueSourceLabel = restoredQueue.sourceLabel
            syncQueueState(persist = false)
            AppLogger.info(
                category = LogCategory.PLAYER,
                component = "Queue",
                message = "Restored queue (${activeQueue.size} items, index=${activeQueueIndex + 1}, source=${queueSourceType.name})"
            )
        }

        playerManager.onMediaCompleted = {
            recordCurrentProgress(force = true)
            handleNaturalPlaybackCompletion()
        }
        playerManager.onSleepTimerExpired = {
            cancelAutoPlayCountdown("sleep_timer_expired")
            recordCurrentProgress(force = true)
        }
        playerManager.onUserPlaybackInteraction = {
            cancelAutoPlayCountdown("playback_interaction")
        }
        playerManager.onSeekCommitted = {
            recordCurrentProgress(force = false)
        }
        playerManager.onExternalPlaybackClosed = {
            cancelAutoPlayCountdown("external_stop")
            recordCurrentProgress()
            _isInAppPip.value = false
            if (_currentDestination.value == AppDestination.PLAYER) {
                _currentDestination.value = if (previousDestination != AppDestination.PLAYER) {
                    previousDestination
                } else {
                    AppDestination.HOME
                }
            }
        }
        PrismMediaSessionBridge.registerQueueNavigator(queueNavigator)
    }

    private var scanJob: Job? = null
    private var lastScanTimestampMs = 0L
    private var lastScanHadPermission = false

    fun loadLocalVideos(force: Boolean = false) {
        val app = getApplication<Application>()
        val hasPermission = hasAnyMediaReadPermission(app)
        val now = System.currentTimeMillis()
        if (!force &&
            lastScanHadPermission == hasPermission &&
            (scanJob?.isActive == true || (lastScanTimestampMs > 0L && now - lastScanTimestampMs < 3000L))
        ) {
            return
        }
        scanJob?.cancel()
        if (!hasPermission) {
            _isLocalMediaLoading.value = false
            lastScanHadPermission = false
            lastScanTimestampMs = now
            return
        }
        if (_localVideos.value.isEmpty() && _localAudio.value.isEmpty()) {
            _isLocalMediaLoading.value = true
        }
        scanJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                if (_localVideos.value.isEmpty() && _localAudio.value.isEmpty()) {
                    val cached = LocalMediaSnapshotCache.read(app)
                    if (cached != null) {
                        _localVideos.value = cached.videos
                        _localAudio.value = cached.audio
                        _isLocalMediaLoading.value = false
                        repository.preferences.updateStartupUiHints(
                            localVideoCount = cached.videos.size,
                            localAudioCount = cached.audio.size
                        )
                    }
                }
                val videos = repository.scanLocalVideos()
                val audio = repository.scanLocalAudio()
                if (videos != _localVideos.value) {
                    _localVideos.value = videos
                }
                if (audio != _localAudio.value) {
                    _localAudio.value = audio
                }
                LocalMediaSnapshotCache.write(app, videos, audio)
                repository.preferences.updateStartupUiHints(
                    localVideoCount = videos.size,
                    localAudioCount = audio.size
                )
                lastScanHadPermission = true
                lastScanTimestampMs = System.currentTimeMillis()
            } finally {
                _isLocalMediaLoading.value = false
            }
        }
    }

    fun onLocalMediaDeleted(deletedUris: Set<String>) {
        if (deletedUris.isEmpty()) return
        val remainingVideos = _localVideos.value.filterNot { it.uri in deletedUris }
        val remainingAudio = _localAudio.value.filterNot { it.uri in deletedUris }
        _localVideos.value = remainingVideos
        _localAudio.value = remainingAudio
        deletedUris.forEach { recentSavedPositions.remove(it) }
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            LocalMediaSnapshotCache.write(app, remainingVideos, remainingAudio)
            repository.preferences.updateStartupUiHints(
                localVideoCount = remainingVideos.size,
                localAudioCount = remainingAudio.size
            )
            repository.cleanupDeletedMediaRecords(deletedUris)
            loadLocalVideos(force = true)
        }
    }

    fun navigateTo(destination: AppDestination) {
        if (destination == AppDestination.PLAYER) {
            _isMiniAudioPlayerActive.value = false
            val currentUri = playerState.value.uri
            if (currentUri.isNotBlank() && !com.prismplay.data.model.isAudioMediaRef(currentUri, playerState.value.title)) {
                playerManager.setAudioOnlyMode(false)
            }
        }
        if (
            _currentDestination.value == AppDestination.HOME ||
            _currentDestination.value == AppDestination.LIBRARY ||
            _currentDestination.value == AppDestination.ONLINE ||
            _currentDestination.value == AppDestination.IPTV
        ) {
            previousDestination = _currentDestination.value
        }
        _currentDestination.value = destination
    }

    fun openDiagnostics(initialFilter: LogViewerFilter = LogViewerFilter.ALL) {
        _diagnosticsFilter.value = initialFilter
        navigateTo(AppDestination.DIAGNOSTICS)
    }

    fun openPlayerCustomization(category: CustomizationCategory = CustomizationCategory.HUD, highlightId: String? = null) {
        _playerCustomizationCategory.value = category
        _playerCustomizationHighlightId.value = highlightId
        navigateTo(AppDestination.PLAYER_CUSTOMIZATION)
    }

    fun clearPlayerCustomizationHighlight() {
        _playerCustomizationHighlightId.value = null
    }

    fun updateDiagnosticsFilter(filter: LogViewerFilter) {
        _diagnosticsFilter.value = filter
    }

    fun clearDiagnosticLogs() {
        AppLogger.clearAll()
        AppLogger.info(
            category = LogCategory.SYSTEM,
            component = "Diagnostics",
            message = "Diagnostic logs cleared by user"
        )
    }

    fun enterInAppPip() {
        if (_currentDestination.value == AppDestination.PLAYER || playerManager.uiState.value.uri.isNotBlank()) {
            _isMiniAudioPlayerActive.value = false
            _isInAppPip.value = true
            val target = if (previousDestination != AppDestination.PLAYER) {
                previousDestination
            } else {
                AppDestination.HOME
            }
            _currentDestination.value = target
        }
    }

    fun expandFromInAppPip() {
        _isInAppPip.value = false
        _isMiniAudioPlayerActive.value = false
        _currentDestination.value = AppDestination.PLAYER
    }

    fun updatePipFloatingPosition(position: PipFloatingPosition) {
        _pipFloatingPosition.value = position
    }

    fun closeInAppPip() {
        cancelAutoPlayCountdown("pip_closed")
        _isInAppPip.value = false
        _isMiniAudioPlayerActive.value = false
        recordCurrentProgress()
        playerManager.stopPlaybackAndNotification()
    }

    fun enterMiniAudioPlayer() {
        if (_currentDestination.value == AppDestination.PLAYER || playerManager.uiState.value.uri.isNotBlank()) {
            _isInAppPip.value = false
            _isMiniAudioPlayerActive.value = true
            val target = if (previousDestination != AppDestination.PLAYER) {
                previousDestination
            } else {
                AppDestination.HOME
            }
            _currentDestination.value = target
        }
    }

    fun expandFromMiniAudioPlayer() {
        _isMiniAudioPlayerActive.value = false
        _currentDestination.value = AppDestination.PLAYER
    }

    fun closeMiniAudioPlayer() {
        cancelAutoPlayCountdown("mini_audio_closed")
        _isMiniAudioPlayerActive.value = false
        recordCurrentProgress()
        playerManager.stopPlaybackAndNotification()
    }

    fun launchInteractiveWalkthrough(startFeatureId: String? = null) {
        val current = _currentDestination.value
        walkthroughReturnDestination = if (current != AppDestination.PLAYER) current else null
        _walkthroughLaunchRequest.value = WalkthroughLaunchRequest(startFeatureId = startFeatureId)
        if (current != AppDestination.PLAYER) {
            _currentDestination.value = AppDestination.PLAYER
        }
    }

    fun consumeWalkthroughLaunchRequest() {
        _walkthroughLaunchRequest.value = null
    }

    fun markWalkthroughCompleted() {
        _hasCompletedWalkthrough.value = true
    }

    fun exitWalkthroughSession() {
        val returnDest = walkthroughReturnDestination
        walkthroughReturnDestination = null
        if (returnDest != null && _currentDestination.value == AppDestination.PLAYER) {
            _currentDestination.value = returnDest
        }
    }

    fun navigateBack(): Boolean {
        return when {
            _currentDestination.value == AppDestination.PLAYER -> {
                val returnDest = walkthroughReturnDestination
                if (returnDest != null) {
                    walkthroughReturnDestination = null
                    _currentDestination.value = returnDest
                    return true
                }
                val state = playerManager.uiState.value
                val isPlaying = state.isPlaying
                if (isPlaying && shouldMinimizeToMiniAudio(state, castManager.isCastingActive())) {
                    enterMiniAudioPlayer()
                    return true
                }
                if (isPlaying && !castManager.isCastingActive() && state.uri.isNotBlank() && state.errorMessage == null) {
                    enterInAppPip()
                    return true
                }
                cancelAutoPlayCountdown("navigate_back")
                if (castManager.isCastingActive()) {
                    castManager.disconnect()
                }
                recordCurrentProgress()
                playerManager.stopPlaybackAndNotification()
                _isInAppPip.value = false
                _isMiniAudioPlayerActive.value = false
                _currentDestination.value = previousDestination
                true
            }
            _currentDestination.value == AppDestination.ABOUT ||
                _currentDestination.value == AppDestination.FAQ ||
                _currentDestination.value == AppDestination.DIAGNOSTICS ||
                _currentDestination.value == AppDestination.COLOR_THEME ||
                _currentDestination.value == AppDestination.NAV_BAR_STYLE ||
                _currentDestination.value == AppDestination.MAIN_SUBTITLE_SETTINGS ||
                _currentDestination.value == AppDestination.PIP_SUBTITLE_SETTINGS ||
                _currentDestination.value == AppDestination.PLAYER_CUSTOMIZATION -> {
                _currentDestination.value = AppDestination.SETTINGS
                true
            }
            _currentDestination.value == AppDestination.SETTINGS ||
                _currentDestination.value == AppDestination.PLAYLISTS -> {
                _currentDestination.value = if (
                    previousDestination != AppDestination.SETTINGS &&
                    previousDestination != AppDestination.PLAYLISTS &&
                    previousDestination != AppDestination.PLAYER
                ) {
                    previousDestination
                } else {
                    AppDestination.HOME
                }
                true
            }
            _currentDestination.value != AppDestination.HOME -> {
                _currentDestination.value = AppDestination.HOME
                true
            }
            else -> false
        }
    }

    /**
     * Resolves any user-pasted or bookmarked streaming URL (following redirects, inspecting headers
     * and manifests, validating DRM) and starts playback through the appropriate Media3 MediaSource.
     */
    fun resolveAndPlayStream(
        url: String,
        title: String = "",
        headers: Map<String, String> = emptyMap(),
        drmLicenseType: String? = null,
        drmLicenseKey: String? = null,
        drmLicenseHeaders: Map<String, String> = emptyMap(),
        queue: List<MediaItemModel>? = null,
        queueIndex: Int = -1,
        queueSourceType: QueueSourceType = QueueSourceType.ONLINE_STREAM,
        queueSourceLabel: String = "Online Streams",
        preserveActiveQueue: Boolean = false,
        startPosMs: Long = 0L,
        openPlayerScreen: Boolean = true,
        artworkUrl: String? = null
    ) {
        val trimmedUrl = url.trim()
        cancelAutoPlayCountdown("resolve_stream")
        if (!preserveActiveQueue) {
            clearActiveQueue(QueueSourceType.ONLINE_STREAM)
        }
        deepLinkResolveJob?.cancel()
        lastRetryableAction = null
        lastRetryableStreamRequest = {
            resolveAndPlayStream(
                url = trimmedUrl,
                title = title,
                headers = headers,
                drmLicenseType = drmLicenseType,
                drmLicenseKey = drmLicenseKey,
                drmLicenseHeaders = drmLicenseHeaders,
                preserveActiveQueue = true,
                startPosMs = startPosMs,
                artworkUrl = artworkUrl
            )
        }
        deepLinkResolveJob = viewModelScope.launch {
            _deepLinkEvent.value = DeepLinkUiEvent.Resolving(
                label = "Resolving stream & detecting format...",
                sanitizedTarget = UriSanitizer.sanitizeUrl(trimmedUrl)
            )
            when (val outcome = universalStreamResolver.resolve(
                rawUrl = trimmedUrl,
                customHeaders = headers,
                drmLicenseType = drmLicenseType,
                drmLicenseKeyOrUrl = drmLicenseKey,
                drmLicenseHeaders = drmLicenseHeaders,
                suggestedTitle = title.takeIf { it.isNotBlank() }
            )) {
                is StreamResolutionOutcome.Playable -> {
                    lastRetryableStreamRequest = null
                    _deepLinkEvent.value = DeepLinkUiEvent.Idle
                    val plan = outcome.plan
                    val resolvedTitle = title.trim().takeIf { it.isNotEmpty() }
                        ?: plan.suggestedTitle?.takeIf { it.isNotBlank() }
                        ?: "Network Stream"
                    playMedia(
                        uri = plan.resolvedUrl,
                        title = resolvedTitle,
                        startPosMs = startPosMs,
                        headers = plan.headers,
                        drmLicenseType = plan.drmLicenseType,
                        drmLicenseKey = plan.drmLicenseKeyOrUrl,
                        isStream = true,
                        explicitMimeType = plan.explicitMimeType,
                        resolvedPlan = plan,
                        drmLicenseHeaders = plan.drmLicenseHeaders,
                        queueSourceType = if (preserveActiveQueue && this@PlayerViewModel.queueSourceType == QueueSourceType.IPTV) {
                            QueueSourceType.IPTV
                        } else {
                            QueueSourceType.ONLINE_STREAM
                        },
                        preserveActiveQueue = preserveActiveQueue,
                        forceAutoPlay = true,
                        allowSavedResume = true,
                        alternateLookupUri = trimmedUrl,
                        openPlayerScreen = openPlayerScreen,
                        artworkUrl = artworkUrl
                    )
                }

                is StreamResolutionOutcome.Playlist -> {
                    lastRetryableStreamRequest = null
                    _deepLinkEvent.value = DeepLinkUiEvent.ConfirmPlaylistAction(
                        uri = outcome.resolvedUrl,
                        displayName = title.trim().ifBlank { outcome.displayName },
                        isRemote = true,
                        canDirectPlayAsStream = outcome.canDirectPlayAsStream
                    )
                }

                is StreamResolutionOutcome.Subtitle -> {
                    lastRetryableStreamRequest = null
                    val activeTitle = playerState.value.takeIf { it.uri.isNotBlank() }?.title
                    _deepLinkEvent.value = DeepLinkUiEvent.ConfirmSubtitleAttach(
                        uri = outcome.resolvedUrl,
                        displayName = outcome.displayName,
                        mimeType = outcome.mimeType,
                        activeVideoTitle = activeTitle
                    )
                }

                is StreamResolutionOutcome.Failed -> {
                    if (!outcome.error.isRetryable) {
                        lastRetryableStreamRequest = null
                    }
                    _deepLinkEvent.value = DeepLinkUiEvent.ErrorDialog(
                        title = outcome.error.title,
                        message = outcome.error.userMessage,
                        sanitizedTarget = UriSanitizer.sanitizeUrl(trimmedUrl),
                        canRetry = outcome.error.isRetryable
                    )
                }
            }
        }
    }

    fun playMedia(
        uri: String,
        title: String,
        startPosMs: Long = 0L,
        headers: Map<String, String> = emptyMap(),
        drmLicenseType: String? = null,
        drmLicenseKey: String? = null,
        isStream: Boolean = false,
        queue: List<MediaItemModel>? = null,
        queueIndex: Int = -1,
        knownDurationMs: Long = 0L,
        externalSubtitleUri: Uri? = null,
        externalSubtitleMime: String? = null,
        explicitMimeType: String? = null,
        resolvedPlan: ResolvedStreamPlan? = null,
        drmLicenseHeaders: Map<String, String> = emptyMap(),
        queueSourceType: QueueSourceType? = null,
        queueSourceLabel: String = "",
        preserveActiveQueue: Boolean = false,
        forceAutoPlay: Boolean = false,
        allowSavedResume: Boolean = true,
        alternateLookupUri: String? = null,
        openPlayerScreen: Boolean = true,
        artworkUrl: String? = null
    ) {
        cancelAutoPlayCountdown("play_media")
        val previousActiveUri = playerManager.uiState.value.uri
        if (previousActiveUri.isNotBlank() && previousActiveUri != uri) {
            recordCurrentProgress()
        }
        activeOriginalSourceUri = alternateLookupUri?.takeIf { it.isNotBlank() && it != uri }
        val isIptvSource = queueSourceType == QueueSourceType.IPTV ||
            (preserveActiveQueue && this.queueSourceType == QueueSourceType.IPTV) ||
            queue?.firstOrNull()?.format == "IPTV"
        if (!isIptvSource) {
            iptv.clearActiveSession()
        }
        val isStandaloneStream = !isIptvSource && (isStream || isStreamUri(uri))
        if (isStandaloneStream) {
            clearActiveQueue(QueueSourceType.ONLINE_STREAM)
        } else if (!preserveActiveQueue) {
            deepLinkResolveJob?.cancel()
            val candidateQueue = if (isIptvSource) {
                queue.orEmpty()
            } else {
                queue?.filterNot { it.isStream || isStreamUri(it.uri) }.orEmpty()
            }
            val resolvedIndex = if (candidateQueue.isNotEmpty()) {
                candidateQueue.indexOfFirst { it.uri == uri }
                    .takeIf { it >= 0 }
                    ?: queueIndex.takeIf { it in candidateQueue.indices }
                    ?: 0
            } else {
                -1
            }
            if (candidateQueue.isNotEmpty() && resolvedIndex in candidateQueue.indices) {
                activeQueue = candidateQueue
                activeQueueIndex = resolvedIndex
                val resolvedType = if (isIptvSource) {
                    QueueSourceType.IPTV
                } else {
                    queueSourceType ?: inferQueueSourceType(candidateQueue, false)
                }
                this.queueSourceType = resolvedType
                this.queueSourceLabel = queueSourceLabel.ifBlank { resolvedType.label }
            } else {
                val singleItem = MediaItemModel(
                    uri = uri,
                    title = title.ifBlank { "Media" },
                    durationMs = knownDurationMs,
                    isStream = isIptvSource,
                    isAudio = com.prismplay.data.model.isAudioMediaRef(uri, title),
                    format = if (isIptvSource) "IPTV" else "",
                    headers = headers,
                    drmLicenseType = drmLicenseType,
                    drmLicenseKey = drmLicenseKey,
                    artworkUrl = artworkUrl
                )
                activeQueue = listOf(singleItem)
                activeQueueIndex = 0
                val resolvedType = if (isIptvSource) {
                    QueueSourceType.IPTV
                } else {
                    queueSourceType ?: QueueSourceType.SINGLE
                }
                this.queueSourceType = resolvedType
                this.queueSourceLabel = queueSourceLabel.ifBlank { resolvedType.label }
            }
            syncQueueState(persist = !isIptvSource)
            AppLogger.info(
                category = LogCategory.PLAYER,
                component = "Queue",
                message = "Queue initialized (${activeQueue.size} items, source=${this.queueSourceType.name}, index=${activeQueueIndex + 1})",
                details = "label=${this.queueSourceLabel}, current=${UriSanitizer.sanitizeUrl(uri)}"
            )
        }
        val effectivePlayerSourceType = when {
            isStandaloneStream -> QueueSourceType.ONLINE_STREAM
            isIptvSource -> QueueSourceType.IPTV
            else -> this.queueSourceType
        }

        val stagedSubtitle = if (externalSubtitleUri == null) _pendingExternalSubtitle.value else null
        val effectiveSubUri = externalSubtitleUri ?: stagedSubtitle?.let { Uri.parse(it.uri) }
        val effectiveSubMime = externalSubtitleMime ?: stagedSubtitle?.mimeType
        if (stagedSubtitle != null) {
            _pendingExternalSubtitle.value = null
        }

        _isInAppPip.value = false
        if (openPlayerScreen) {
            _isMiniAudioPlayerActive.value = false
            if (_currentDestination.value != AppDestination.PLAYER) {
                previousDestination = _currentDestination.value
            }
            _currentDestination.value = AppDestination.PLAYER
        }

        viewModelScope.launch {
            try {
                lastProgressSaveJob?.join()
            } catch (_: Throwable) {
            }
            val historyEntry = repository.getHistoryEntry(uri)
                ?: alternateLookupUri?.takeIf { it.isNotBlank() && it != uri }?.let { repository.getHistoryEntry(it) }
            val inMemorySaved = recentSavedPositions[uri]
                ?: alternateLookupUri?.takeIf { it.isNotBlank() && it != uri }?.let { recentSavedPositions[it] }
            val effectiveDuration = maxOf(
                knownDurationMs,
                inMemorySaved?.second ?: 0L,
                historyEntry?.durationMs ?: 0L
            )
            val isLikelyLiveSource = resolvedPlan?.isLikelyLive == true || isIptvSource
            val isExplicitRestart = startPosMs == 0L && !allowSavedResume
            if (isExplicitRestart && !isLikelyLiveSource) {
                recentSavedPositions.remove(uri)
                alternateLookupUri?.takeIf { it.isNotBlank() }?.let { recentSavedPositions.remove(it) }
                val canonicalRestartUri = alternateLookupUri?.takeIf { it.isNotBlank() } ?: uri
                lastPersistedProgressUri = canonicalRestartUri
                lastPersistedProgressPosMs = 0L
                lastPersistedProgressDurationMs = effectiveDuration
                lastProgressSaveJob = progressPersistenceScope.launch {
                    repository.recordProgress(
                        uri = canonicalRestartUri,
                        title = title,
                        durationMs = effectiveDuration,
                        positionMs = 0L,
                        isStream = isStandaloneStream || isIptvSource || uri.startsWith("http", ignoreCase = true),
                        allowResetToZero = true
                    )
                }
            }
            val actualStartPos = com.prismplay.player.PlaybackResumePolicy.resolveStartPositionMs(
                explicitStartPosMs = startPosMs,
                inMemorySavedPosMs = if (isExplicitRestart) null else inMemorySaved?.first,
                historyLastPosMs = if (isExplicitRestart) null else historyEntry?.lastPositionMs,
                historyCompleted = historyEntry?.isCompleted ?: false,
                resumeEnabled = settings.value.resumePlayback,
                allowSavedResume = allowSavedResume,
                isLiveStream = isLikelyLiveSource,
                knownDurationMs = effectiveDuration
            )

            val currentSettings = settings.value
            val activeCastDev = castManager.uiState.value.activeDevice
                ?.takeIf { castManager.isCastingActive() && previousActiveUri.isNotBlank() && previousActiveUri != uri }
            playerManager.setStreamingQualityLimit(currentSettings.streamingQualityLimit)
            playerManager.setStreamBufferMode(currentSettings.streamBufferMode)
            playerManager.setDecoderPreference(currentSettings.resolvedDecoderPreference())
            playerManager.applyTrackLanguageDefaults(
                audioTrackMode = currentSettings.resolvedDefaultAudioTrackMode(),
                preferredAudioLanguage = currentSettings.preferredAudioLanguage,
                lastSelectedAudioLanguage = currentSettings.lastSelectedAudioLanguage,
                subtitlesEnabledByDefault = currentSettings.defaultSubtitlesEnabled,
                preferredSubtitleLanguage = currentSettings.preferredSubtitleLanguage
            )
            playerManager.playMedia(
                uriString = uri,
                title = title,
                startPositionMs = actualStartPos,
                headers = headers,
                drmLicenseType = drmLicenseType,
                drmLicenseKey = drmLicenseKey,
                knownDurationMs = effectiveDuration,
                externalSubtitleUri = effectiveSubUri,
                externalSubtitleMime = effectiveSubMime ?: androidx.media3.common.MimeTypes.APPLICATION_SUBRIP,
                explicitMimeType = explicitMimeType,
                resolvedPlan = resolvedPlan,
                drmLicenseHeaders = drmLicenseHeaders,
                autoPlay = if (activeCastDev != null) false else (forceAutoPlay || currentSettings.autoResumeOnReopen),
                queueSourceType = effectivePlayerSourceType,
                artworkUrl = artworkUrl
            )

            if (isStandaloneStream && uri.isNotBlank()) {
                val historyUri = alternateLookupUri?.takeIf { it.isNotBlank() } ?: uri
                val historyTitle = title.trim().ifBlank {
                    resolvedPlan?.suggestedTitle?.takeIf { it.isNotBlank() } ?: "Network Stream"
                }
                progressPersistenceScope.launch {
                    repository.recordStreamOpened(
                        uri = historyUri,
                        title = historyTitle
                    )
                }
            }

            playerManager.setPlaybackSpeed(currentSettings.defaultSpeed)
            playerManager.setTemporarySpeedValue(currentSettings.temporarySpeed)
            playerManager.setSubtitleFontSize(currentSettings.subtitleFontSize)
            playerManager.setSubtitleDelayMs(currentSettings.defaultSubtitleDelayMs)
            val mappedRatio = when (currentSettings.defaultAspectRatio) {
                "BEST_FIT", "FIT" -> com.prismplay.player.AspectRatioMode.BEST_FIT
                "FIT_SCREEN", "STRETCH" -> com.prismplay.player.AspectRatioMode.FIT_SCREEN
                "FILL" -> com.prismplay.player.AspectRatioMode.FILL
                "16:9", "RATIO_16_9" -> com.prismplay.player.AspectRatioMode.RATIO_16_9
                "4:3", "RATIO_4_3" -> com.prismplay.player.AspectRatioMode.RATIO_4_3
                "CENTER" -> com.prismplay.player.AspectRatioMode.CENTER
                else -> com.prismplay.player.AspectRatioMode.BEST_FIT
            }
            playerManager.setAspectRatio(mappedRatio)

            if (activeCastDev != null) {
                playerManager.buildCastSourceSnapshot(
                    currentPositionOverrideMs = actualStartPos,
                    isIptvSource = isIptvSource
                )?.let { newCastSource ->
                    castManager.connectAndCast(activeCastDev, newCastSource)
                }
            }
        }
    }

    fun openVaultTab(tabIndex: Int) {
        _vaultTabRequest.value = tabIndex
        navigateTo(AppDestination.PLAYLISTS)
    }

    fun consumeVaultTabRequest() {
        _vaultTabRequest.value = null
    }

    fun openLibraryFilter(filterIndex: Int) {
        _libraryFilterRequest.value = filterIndex
        navigateTo(AppDestination.LIBRARY)
    }

    fun consumeLibraryFilterRequest() {
        _libraryFilterRequest.value = null
    }

    /**
     * Universal entry point for incoming Android Intents (`ACTION_VIEW`, `ACTION_SEND`,
     * `ACTION_SEND_MULTIPLE`), `prismplay://` custom deep links, and verified HTTPS App Links.
     */
    fun handleExternalIntent(intent: Intent?) {
        if (intent == null) return
        val fingerprint = DeepLinkParser.buildIntentFingerprint(intent) ?: return
        if (!intentDeduplicator.shouldProcess(fingerprint)) {
            return
        }

        val parsed = DeepLinkParser.parseIntent(
            intent = intent,
            appPackageName = getApplication<Application>().packageName
        )
        intent.putExtra(DeepLinkConfig.EXTRA_INTENT_HANDLED, true)
        intent.data = null

        if (parsed is ParsedDeepLinkAction.Ignored) return

        AppLogger.info(
            category = LogCategory.SYSTEM,
            component = "DeepLink",
            message = "Received external intent action=${intent.action} parsed=${parsed::class.simpleName}"
        )
        resolveAndDispatchDeepLink(parsed)
    }

    private fun resolveAndDispatchDeepLink(parsed: ParsedDeepLinkAction) {
        deepLinkResolveJob?.cancel()
        deepLinkResolveJob = viewModelScope.launch {
            val needsAsyncResolve = when (parsed) {
                is ParsedDeepLinkAction.PlayMedia -> parsed.items.any {
                    it.needsM3u8Probe || it.needsRemoteResolution || it.uri.startsWith("content://", ignoreCase = true)
                }
                is ParsedDeepLinkAction.ImportPlaylist -> !parsed.isRemote
                is ParsedDeepLinkAction.AttachSubtitle -> true
                else -> false
            }

            if (needsAsyncResolve) {
                val targetPreview = when (parsed) {
                    is ParsedDeepLinkAction.PlayMedia -> parsed.items.firstOrNull()?.uri?.let { UriSanitizer.sanitizeUrl(it) }
                    is ParsedDeepLinkAction.ImportPlaylist -> UriSanitizer.sanitizeUrl(parsed.uri)
                    is ParsedDeepLinkAction.AttachSubtitle -> UriSanitizer.sanitizeUrl(parsed.uri)
                    else -> null
                }
                _deepLinkEvent.value = DeepLinkUiEvent.Resolving(
                    label = "Resolving external media...",
                    sanitizedTarget = targetPreview
                )
            }

            val resolved = externalLinkResolver.resolveAction(parsed)
            dispatchResolvedDeepLink(original = parsed, resolved = resolved)
        }
    }

    private fun dispatchResolvedDeepLink(
        original: ParsedDeepLinkAction,
        resolved: ParsedDeepLinkAction
    ) {
        when (resolved) {
            is ParsedDeepLinkAction.Ignored -> {
                _deepLinkEvent.value = DeepLinkUiEvent.Idle
            }

            is ParsedDeepLinkAction.OpenHistory -> {
                _deepLinkEvent.value = DeepLinkUiEvent.Idle
                _vaultTabRequest.value = 2 // VaultTab.HISTORY
                navigateTo(AppDestination.PLAYLISTS)
            }

            is ParsedDeepLinkAction.OpenSettings -> {
                _deepLinkEvent.value = DeepLinkUiEvent.Idle
                navigateTo(AppDestination.SETTINGS)
            }

            is ParsedDeepLinkAction.ImportPlaylist -> {
                lastRetryableAction = null
                _deepLinkEvent.value = DeepLinkUiEvent.ConfirmPlaylistAction(
                    uri = resolved.uri,
                    displayName = resolved.displayName,
                    isRemote = resolved.isRemote,
                    canDirectPlayAsStream = resolved.canDirectPlayAsStream
                )
            }

            is ParsedDeepLinkAction.AttachSubtitle -> {
                lastRetryableAction = null
                val activeTitle = playerState.value.takeIf { it.uri.isNotBlank() }?.title
                _deepLinkEvent.value = DeepLinkUiEvent.ConfirmSubtitleAttach(
                    uri = resolved.uri,
                    displayName = resolved.displayName,
                    mimeType = resolved.mimeType,
                    activeVideoTitle = activeTitle
                )
            }

            is ParsedDeepLinkAction.PlayMedia -> {
                lastRetryableAction = null
                val items = resolved.items
                if (items.isEmpty()) {
                    _deepLinkEvent.value = DeepLinkUiEvent.Idle
                    return
                }

                if (resolved.queueOnly) {
                    _deepLinkEvent.value = DeepLinkUiEvent.Idle
                    enqueueIncomingMedia(items)
                    return
                }

                val currentState = playerState.value
                val first = items.first()
                // Same media already loaded -> simply seek to requested timestamp (if any) and bring player forward
                if (items.size == 1 && currentState.uri == first.uri && currentState.uri.isNotBlank()) {
                    _deepLinkEvent.value = DeepLinkUiEvent.Idle
                    if (first.startPositionMs > 0L) {
                        playerManager.seekTo(first.startPositionMs)
                    }
                    if (!first.externalSubtitleUri.isNullOrBlank()) {
                        playerManager.addExternalSubtitle(
                            Uri.parse(first.externalSubtitleUri),
                            first.externalSubtitleMime ?: androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
                        )
                    }
                    _isInAppPip.value = false
                    navigateTo(AppDestination.PLAYER)
                    return
                }

                val hasActiveOtherMedia = currentState.uri.isNotBlank() &&
                    (currentState.isPlaying || _currentDestination.value == AppDestination.PLAYER || _isInAppPip.value)
                if (hasActiveOtherMedia) {
                    _deepLinkEvent.value = DeepLinkUiEvent.ConfirmPlaybackOrQueue(
                        items = items,
                        currentlyPlayingTitle = currentState.title.ifBlank { "Current Video" }
                    )
                } else {
                    _deepLinkEvent.value = DeepLinkUiEvent.Idle
                    playIncomingMediaNow(items)
                }
            }

            is ParsedDeepLinkAction.Error -> {
                lastRetryableAction = if (resolved.retryable) original else null
                AppLogger.warn(
                    category = LogCategory.SYSTEM,
                    component = "DeepLink",
                    message = "External link rejected/failed: ${resolved.title}",
                    details = resolved.sanitizedTarget.orEmpty()
                )
                _deepLinkEvent.value = DeepLinkUiEvent.ErrorDialog(
                    title = resolved.title,
                    message = resolved.message,
                    sanitizedTarget = resolved.sanitizedTarget,
                    canRetry = resolved.retryable
                )
            }
        }
    }

    fun playIncomingMediaNow(items: List<IncomingMediaItem>) {
        if (items.isEmpty()) return
        _deepLinkEvent.value = DeepLinkUiEvent.Idle
        recordCurrentProgress()

        val models = items.map { item ->
            MediaItemModel(
                uri = item.uri,
                title = item.title,
                durationMs = 0L,
                isStream = item.isStream,
                isAudio = item.kind == ExternalMediaKind.AUDIO,
                headers = item.headers
            )
        }
        val first = items.first()
        playMedia(
            uri = first.uri,
            title = first.title,
            startPosMs = first.startPositionMs,
            headers = first.headers,
            drmLicenseType = first.resolvedPlan?.drmLicenseType,
            drmLicenseKey = first.resolvedPlan?.drmLicenseKeyOrUrl,
            isStream = first.isStream,
            queue = models,
            queueIndex = 0,
            externalSubtitleUri = first.externalSubtitleUri?.let { Uri.parse(it) },
            externalSubtitleMime = first.externalSubtitleMime,
            explicitMimeType = first.resolvedPlan?.explicitMimeType,
            resolvedPlan = first.resolvedPlan,
            drmLicenseHeaders = first.resolvedPlan?.drmLicenseHeaders.orEmpty()
        )
    }

    fun enqueueIncomingMedia(items: List<IncomingMediaItem>) {
        if (items.isEmpty()) return
        _deepLinkEvent.value = DeepLinkUiEvent.Idle

        val incomingModels = items.map { item ->
            MediaItemModel(
                uri = item.uri,
                title = item.title,
                durationMs = 0L,
                isStream = item.isStream,
                isAudio = item.kind == ExternalMediaKind.AUDIO,
                headers = item.headers
            )
        }

        val currentState = playerState.value
        if (currentState.uri.isBlank()) {
            playIncomingMediaNow(items)
            return
        }

        val addedCount = addItemsToQueue(incomingModels)
        val msg = when {
            addedCount == 0 -> "Already in playback queue"
            addedCount == 1 -> "Added \"${incomingModels.first().title}\" to playback queue"
            else -> "Added $addedCount items to playback queue"
        }
        showDeepLinkFeedback(msg)
    }

    fun confirmImportExternalPlaylist(uri: String, displayName: String, isRemote: Boolean) {
        _deepLinkEvent.value = DeepLinkUiEvent.Idle
        navigateTo(AppDestination.IPTV)
        if (isRemote) {
            iptv.addRemotePlaylist(
                name = displayName,
                url = uri,
                onComplete = { ok ->
                    if (ok) showDeepLinkFeedback("Imported playlist \"$displayName\"")
                }
            )
        } else {
            iptv.importLocalPlaylist(
                name = displayName,
                contentUri = Uri.parse(uri),
                onComplete = { ok ->
                    if (ok) showDeepLinkFeedback("Imported local playlist \"$displayName\"")
                }
            )
        }
    }

    fun confirmDirectPlayPlaylistStream(uri: String, displayName: String, isRemote: Boolean) {
        playIncomingMediaNow(
            listOf(
                IncomingMediaItem(
                    uri = uri,
                    title = displayName,
                    kind = ExternalMediaKind.STREAM_HLS,
                    isStream = isRemote
                )
            )
        )
    }

    fun confirmAttachExternalSubtitle(uri: String, displayName: String, mimeType: String) {
        _deepLinkEvent.value = DeepLinkUiEvent.Idle
        if (playerState.value.uri.isNotBlank()) {
            playerManager.addExternalSubtitle(Uri.parse(uri), mimeType)
            _isInAppPip.value = false
            navigateTo(AppDestination.PLAYER)
            showDeepLinkFeedback("Subtitle loaded: $displayName")
        } else {
            _pendingExternalSubtitle.value = PendingExternalSubtitle(
                uri = uri,
                displayName = displayName,
                mimeType = mimeType
            )
            showDeepLinkFeedback("Subtitle ready: $displayName (will attach to next video)")
        }
    }

    fun retryLastDeepLink() {
        val retryStream = lastRetryableStreamRequest
        if (retryStream != null) {
            retryStream.invoke()
            return
        }
        val retryAction = lastRetryableAction ?: run {
            _deepLinkEvent.value = DeepLinkUiEvent.Idle
            return
        }
        resolveAndDispatchDeepLink(retryAction)
    }

    fun dismissDeepLinkEvent() {
        deepLinkResolveJob?.cancel()
        _deepLinkEvent.value = DeepLinkUiEvent.Idle
    }

    private fun showDeepLinkFeedback(message: String) {
        feedbackDismissJob?.cancel()
        _deepLinkFeedbackBanner.value = message
        feedbackDismissJob = viewModelScope.launch {
            delay(3_200L)
            _deepLinkFeedbackBanner.value = null
        }
    }

    private fun inferQueueSourceType(queue: List<MediaItemModel>, isStream: Boolean): QueueSourceType {
        return when {
            queue.size <= 1 -> QueueSourceType.SINGLE
            queue.firstOrNull()?.format == "IPTV" -> QueueSourceType.IPTV
            isStream || queue.all { it.isStream } -> QueueSourceType.ONLINE_STREAM
            else -> QueueSourceType.LOCAL_LIBRARY
        }
    }

    private fun clearActiveQueue(targetSourceType: QueueSourceType = QueueSourceType.SINGLE) {
        cancelAutoPlayCountdown("stream_playback")
        val hadItems = activeQueue.isNotEmpty() || _playbackQueueState.value.items.isNotEmpty() || activeQueueIndex != -1
        val sourceChanged = queueSourceType != targetSourceType || _playbackQueueState.value.sourceType != targetSourceType
        if (hadItems || sourceChanged) {
            activeQueue = emptyList()
            activeQueueIndex = -1
            queueSourceType = targetSourceType
            queueSourceLabel = ""
            _playbackQueueState.value = PlaybackQueueState(sourceType = targetSourceType)
            _playbackQueue.value = emptyList()
            queuePersistence.clear()
            PrismMediaSessionBridge.notifyQueueChanged()
        }
    }

    private fun syncQueueState(persist: Boolean = true) {
        val state = PlaybackQueueLogic.createQueueState(
            items = activeQueue,
            currentIndex = activeQueueIndex,
            sourceType = queueSourceType,
            sourceLabel = queueSourceLabel
        ).copy(autoPlayCountdown = _playbackQueueState.value.autoPlayCountdown)
        _playbackQueueState.value = state
        _playbackQueue.value = state.items
        PrismMediaSessionBridge.notifyQueueChanged()
        if (persist) {
            queuePersistence.save(state)
        }
    }

    fun playNextInQueue() {
        val currentState = playerManager.uiState.value
        if (currentState.isStandaloneStreamOnly) return
        if (currentState.isIptvLiveSession && iptv.activeIptvSession.value.isActive) {
            iptv.switchChannelUp(triggerSource = "transport_next")
            return
        }
        cancelAutoPlayCountdown("skip_next")
        if (activeQueue.isNotEmpty() && activeQueueIndex + 1 in activeQueue.indices) {
            val nextIdx = activeQueueIndex + 1
            val next = activeQueue[nextIdx]
            AppLogger.info(
                category = LogCategory.PLAYER,
                component = "Queue",
                message = "Next video selected (${nextIdx + 1}/${activeQueue.size}): ${next.title}",
                details = UriSanitizer.sanitizeUrl(next.uri)
            )
            playQueueItemAt(nextIdx)
        }
    }

    fun playPreviousInQueue() {
        val currentState = playerManager.uiState.value
        if (currentState.isStandaloneStreamOnly) return
        if (currentState.isIptvLiveSession && iptv.activeIptvSession.value.isActive) {
            iptv.switchChannelDown(triggerSource = "transport_prev")
            return
        }
        cancelAutoPlayCountdown("skip_previous")
        val currentPos = currentState.currentPositionMs
        when (PlaybackQueueLogic.resolvePreviousAction(_playbackQueueState.value, currentPos)) {
            PreviousButtonAction.RESTART_CURRENT -> {
                AppLogger.info(
                    category = LogCategory.PLAYER,
                    component = "Queue",
                    message = "Previous pressed (>3s at ${currentPos}ms): restarting current item",
                    positionMs = currentPos
                )
                playerManager.seekTo(0L)
                playerManager.play()
            }
            PreviousButtonAction.NAVIGATE_PREVIOUS -> {
                val prevIdx = activeQueueIndex - 1
                val prev = activeQueue[prevIdx]
                AppLogger.info(
                    category = LogCategory.PLAYER,
                    component = "Queue",
                    message = "Previous video selected (${prevIdx + 1}/${activeQueue.size}): ${prev.title}",
                    details = UriSanitizer.sanitizeUrl(prev.uri),
                    positionMs = currentPos
                )
                playQueueItemAt(prevIdx)
            }
            PreviousButtonAction.DISABLED -> Unit
        }
    }

    fun playQueueItemAt(index: Int) {
        if (index !in activeQueue.indices) return
        cancelAutoPlayCountdown("queue_item_selected")
        recordCurrentProgress()
        activeQueueIndex = index
        val target = activeQueue[index]
        val currentSourceType = queueSourceType
        syncQueueState(persist = currentSourceType != QueueSourceType.IPTV)
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "Queue",
            message = "Playing queue item ${index + 1}/${activeQueue.size}: ${target.title}",
            details = UriSanitizer.sanitizeUrl(target.uri)
        )
        val shouldResolveStream = target.isStream &&
            currentSourceType != QueueSourceType.IPTV &&
            target.drmLicenseType.isNullOrBlank()
        val keepMiniBar = _isMiniAudioPlayerActive.value && _currentDestination.value != AppDestination.PLAYER
        if (shouldResolveStream) {
            resolveAndPlayStream(
                url = target.uri,
                title = target.title,
                headers = target.headers,
                drmLicenseType = target.drmLicenseType,
                drmLicenseKey = target.drmLicenseKey,
                preserveActiveQueue = true,
                openPlayerScreen = !keepMiniBar,
                artworkUrl = target.artworkUrl
            )
        } else {
            playMedia(
                uri = target.uri,
                title = target.title,
                startPosMs = 0L,
                headers = target.headers,
                drmLicenseType = target.drmLicenseType,
                drmLicenseKey = target.drmLicenseKey,
                isStream = target.isStream,
                knownDurationMs = target.durationMs,
                queueSourceType = currentSourceType,
                preserveActiveQueue = true,
                forceAutoPlay = true,
                allowSavedResume = false,
                openPlayerScreen = !keepMiniBar,
                artworkUrl = target.artworkUrl
            )
        }
    }

    fun reorderUpcomingQueueItem(fromUpcomingIndex: Int, toUpcomingIndex: Int) {
        val currentState = _playbackQueueState.value
        val updatedState = PlaybackQueueLogic.reorderUpcomingItem(
            state = currentState,
            fromUpcomingIndex = fromUpcomingIndex,
            toUpcomingIndex = toUpcomingIndex
        )
        if (updatedState.items == activeQueue) return
        val nextChanged = updatedState.nextItem?.uri != currentState.nextItem?.uri
        if (nextChanged) {
            cancelAutoPlayCountdown("queue_reordered")
        }
        activeQueue = updatedState.items
        syncQueueState()
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "Queue",
            message = "Reordered upcoming queue item ($fromUpcomingIndex -> $toUpcomingIndex)"
        )
    }

    fun removeQueueItem(absoluteIndex: Int) {
        if (absoluteIndex !in activeQueue.indices || absoluteIndex == activeQueueIndex) return
        val removed = activeQueue[absoluteIndex]
        val updatedState = PlaybackQueueLogic.removeItemAt(
            state = _playbackQueueState.value,
            absoluteIndex = absoluteIndex
        )
        if (absoluteIndex == activeQueueIndex + 1) {
            cancelAutoPlayCountdown("next_item_removed")
        }
        activeQueue = updatedState.items
        activeQueueIndex = updatedState.currentIndex
        syncQueueState()
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "Queue",
            message = "Removed item from queue: ${removed.title}",
            details = UriSanitizer.sanitizeUrl(removed.uri)
        )
    }

    fun clearUpcomingQueue() {
        cancelAutoPlayCountdown("upcoming_cleared")
        val updatedState = PlaybackQueueLogic.clearUpcoming(_playbackQueueState.value)
        if (updatedState.items.size == activeQueue.size) return
        val removedCount = activeQueue.size - updatedState.items.size
        activeQueue = updatedState.items
        syncQueueState()
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "Queue",
            message = "Cleared $removedCount upcoming item(s) from queue"
        )
    }

    fun shuffleUpcomingQueue() {
        val currentState = _playbackQueueState.value
        val updatedState = PlaybackQueueLogic.shuffleUpcoming(currentState)
        if (updatedState.items == activeQueue) return
        if (updatedState.nextItem?.uri != currentState.nextItem?.uri) {
            cancelAutoPlayCountdown("queue_shuffled")
        }
        activeQueue = updatedState.items
        syncQueueState()
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "Queue",
            message = "Shuffled ${updatedState.upcomingItems.size} upcoming item(s) in queue"
        )
    }

    fun addItemsToQueue(itemsToAdd: List<MediaItemModel>): Int {
        if (itemsToAdd.isEmpty()) return 0
        val currentState = playerState.value
        val fallbackCurrentItem = if (activeQueue.isEmpty() && currentState.uri.isNotBlank()) {
            MediaItemModel(
                uri = currentState.uri,
                title = currentState.title.ifBlank { "Current Media" },
                durationMs = currentState.durationMs,
                isStream = currentState.isStream,
                isAudio = com.prismplay.data.model.isAudioMediaRef(currentState.uri, currentState.title)
            )
        } else {
            null
        }
        val (updatedState, addedCount) = PlaybackQueueLogic.appendItems(
            state = _playbackQueueState.value,
            newItems = itemsToAdd,
            fallbackCurrentItem = fallbackCurrentItem
        )
        if (addedCount > 0 || updatedState.items != activeQueue) {
            activeQueue = updatedState.items
            activeQueueIndex = updatedState.currentIndex
            if (updatedState.sourceType != queueSourceType) {
                queueSourceType = updatedState.sourceType
                queueSourceLabel = updatedState.sourceType.label
            }
            syncQueueState()
            AppLogger.info(
                category = LogCategory.PLAYER,
                component = "Queue",
                message = "Added $addedCount item(s) to Up Next queue (total=${activeQueue.size})"
            )
        }
        return addedCount
    }

    private fun handleNaturalPlaybackCompletion() {
        val currentSettings = settings.value
        val state = playerState.value
        if (state.sleepTimerMode == SleepTimerMode.END_OF_TRACK || state.sleepTimerExpired) {
            AppLogger.info(
                category = LogCategory.PLAYER,
                component = "AutoPlay",
                message = "Suppressing Auto-Play Next due to Sleep Timer (mode=${state.sleepTimerMode}, expired=${state.sleepTimerExpired})"
            )
            return
        }
        val isStandaloneStream = state.isStandaloneStreamOnly
        if (isStandaloneStream) {
            return
        }
        val queueState = _playbackQueueState.value
        val hasNext = queueState.hasNext
        val shouldStart = PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
            queueState = queueState,
            autoPlayEnabled = currentSettings.autoPlayNextEnabled,
            repeatOption = state.repeatOption,
            isManualStop = false,
            isPaused = false,
            hasError = state.errorMessage != null,
            isLiveStream = state.isLiveStream || queueSourceType.isLiveChannelSource,
            isStream = isStandaloneStream
        )
        if (!shouldStart) {
            AppLogger.info(
                category = LogCategory.PLAYER,
                component = "AutoPlay",
                message = "Playback completed without Auto-Play Next (enabled=${currentSettings.autoPlayNextEnabled}, hasNext=$hasNext, repeat=${state.repeatOption.name}, live=${state.isLiveStream || queueSourceType.isLiveChannelSource})"
            )
            return
        }

        val nextIdx = activeQueueIndex + 1
        val nextItem = activeQueue.getOrNull(nextIdx) ?: return
        autoPlayCountdownJob?.cancel()
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "AutoPlay",
            message = "Starting ${PlaybackQueueLogic.AUTO_PLAY_COUNTDOWN_SECONDS}s Auto-Play countdown for \"${nextItem.title}\"",
            details = UriSanitizer.sanitizeUrl(nextItem.uri)
        )
        autoPlayCountdownJob = viewModelScope.launch {
            val totalSeconds = PlaybackQueueLogic.AUTO_PLAY_COUNTDOWN_SECONDS
            for (sec in totalSeconds downTo 1) {
                if (!settings.value.autoPlayNextEnabled ||
                    playerState.value.errorMessage != null ||
                    activeQueueIndex + 1 !in activeQueue.indices
                ) {
                    _playbackQueueState.update { it.copy(autoPlayCountdown = null) }
                    return@launch
                }
                _playbackQueueState.update {
                    it.copy(
                        autoPlayCountdown = AutoPlayCountdownState(
                            nextItem = nextItem,
                            nextIndex = nextIdx,
                            remainingSeconds = sec,
                            totalSeconds = totalSeconds
                        )
                    )
                }
                delay(1_000L)
            }
            if (settings.value.autoPlayNextEnabled &&
                playerState.value.errorMessage == null &&
                activeQueueIndex + 1 in activeQueue.indices
            ) {
                playAutoPlayNextNow()
            } else {
                _playbackQueueState.update { it.copy(autoPlayCountdown = null) }
            }
        }
    }

    fun playAutoPlayNextNow() {
        val targetIndex = _playbackQueueState.value.autoPlayCountdown?.nextIndex
            ?: (activeQueueIndex + 1)
        cancelAutoPlayCountdown("play_now")
        if (targetIndex in activeQueue.indices) {
            val next = activeQueue[targetIndex]
            AppLogger.info(
                category = LogCategory.PLAYER,
                component = "AutoPlay",
                message = "Auto-Play Next advancing to \"${next.title}\"",
                details = UriSanitizer.sanitizeUrl(next.uri)
            )
            playQueueItemAt(targetIndex)
        }
    }

    fun cancelAutoPlayCountdown(reason: String = "user_cancelled") {
        autoPlayCountdownJob?.cancel()
        autoPlayCountdownJob = null
        if (_playbackQueueState.value.autoPlayCountdown != null) {
            _playbackQueueState.update { it.copy(autoPlayCountdown = null) }
            AppLogger.info(
                category = LogCategory.PLAYER,
                component = "AutoPlay",
                message = "Auto-Play countdown cancelled ($reason)"
            )
        }
    }

    fun updateAutoPlayNextEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.setAutoPlayNextEnabled(enabled)
        if (!enabled) {
            cancelAutoPlayCountdown("setting_disabled")
        }
    }

    fun recordCurrentProgress(force: Boolean = false) {
        val snapshot = playerManager.capturePlaybackSnapshot() ?: return
        if (snapshot.isLiveStream) return
        if (snapshot.durationMs <= 0L && snapshot.positionMs <= 0L) return

        val canonicalUri = activeOriginalSourceUri?.takeIf { it.isNotBlank() } ?: snapshot.uri
        val existingMemory = recentSavedPositions[canonicalUri] ?: recentSavedPositions[snapshot.uri]
        val effectiveDuration = maxOf(snapshot.durationMs, existingMemory?.second ?: 0L)
        val (resolvedPos, isCompleted) = com.prismplay.player.PlaybackResumePolicy.resolvePersistedPosition(
            incomingPositionMs = snapshot.positionMs,
            incomingDurationMs = effectiveDuration,
            existingLastPositionMs = existingMemory?.first,
            existingCompleted = false
        )
        if (com.prismplay.player.PlaybackResumePolicy.shouldThrottleProgressWrite(
                lastWrittenUri = lastPersistedProgressUri,
                lastWrittenPosMs = lastPersistedProgressPosMs,
                lastWrittenDurationMs = lastPersistedProgressDurationMs,
                newUri = canonicalUri,
                newPosMs = resolvedPos,
                newDurationMs = effectiveDuration,
                isCompleted = isCompleted,
                force = force
            )
        ) {
            return
        }

        if (isCompleted) {
            recentSavedPositions.remove(snapshot.uri)
            recentSavedPositions.remove(canonicalUri)
        } else {
            recentSavedPositions[canonicalUri] = resolvedPos to effectiveDuration
            if (snapshot.uri != canonicalUri) {
                recentSavedPositions[snapshot.uri] = resolvedPos to effectiveDuration
            }
        }
        lastPersistedProgressUri = canonicalUri
        lastPersistedProgressPosMs = resolvedPos
        lastPersistedProgressDurationMs = effectiveDuration

        lastProgressSaveJob = progressPersistenceScope.launch {
            repository.recordProgress(
                uri = canonicalUri,
                title = snapshot.title,
                durationMs = effectiveDuration,
                positionMs = snapshot.positionMs,
                isStream = snapshot.isStream
            )
        }
    }

    private fun startHistoryProgressRecorder() {
        historySaveJob?.cancel()
        historySaveJob = viewModelScope.launch {
            while (isActive) {
                delay(5000L)
                val s = playerManager.uiState.value
                if (s.isPlaying && s.uri.isNotBlank() && !s.isLiveStream) {
                    recordCurrentProgress(force = false)
                }
            }
        }
    }

    // History
    fun restartContinueWatchingEntry(entry: WatchHistoryEntity) {
        recentSavedPositions.remove(entry.uri)
        if (lastPersistedProgressUri == entry.uri) {
            lastPersistedProgressUri = null
            lastPersistedProgressPosMs = -1L
            lastPersistedProgressDurationMs = -1L
        }
        viewModelScope.launch {
            repository.recordProgress(
                uri = entry.uri,
                title = entry.title,
                durationMs = entry.durationMs,
                positionMs = 0L,
                isStream = entry.isStream,
                allowResetToZero = true
            )
        }
        playMedia(
            uri = entry.uri,
            title = entry.title,
            startPosMs = 0L,
            isStream = entry.isStream,
            knownDurationMs = entry.durationMs,
            allowSavedResume = false,
            queueSourceType = if (entry.isStream) QueueSourceType.ONLINE_STREAM else QueueSourceType.SINGLE,
            queueSourceLabel = "Continue Watching"
        )
    }

    fun dismissContinueWatching(uri: String) = viewModelScope.launch {
        recentSavedPositions.remove(uri)
        if (lastPersistedProgressUri == uri) {
            lastPersistedProgressUri = null
            lastPersistedProgressPosMs = -1L
            lastPersistedProgressDurationMs = -1L
        }
        repository.dismissFromContinueWatching(uri)
    }
    fun clearContinueWatching() = viewModelScope.launch {
        recentSavedPositions.clear()
        lastPersistedProgressUri = null
        lastPersistedProgressPosMs = -1L
        lastPersistedProgressDurationMs = -1L
        repository.clearContinueWatching()
    }
    fun deleteHistoryItem(uri: String) = viewModelScope.launch {
        recentSavedPositions.remove(uri)
        if (lastPersistedProgressUri == uri) {
            lastPersistedProgressUri = null
            lastPersistedProgressPosMs = -1L
            lastPersistedProgressDurationMs = -1L
        }
        repository.deleteHistory(uri)
    }
    fun clearAllHistory() = viewModelScope.launch {
        recentSavedPositions.clear()
        lastPersistedProgressUri = null
        lastPersistedProgressPosMs = -1L
        lastPersistedProgressDurationMs = -1L
        repository.clearHistory()
    }

    // Favorites
    fun toggleFavorite(
        uri: String,
        title: String,
        durationMs: Long = 0L,
        resolution: String? = null,
        isStream: Boolean = false
    ) = viewModelScope.launch {
        repository.toggleFavorite(uri, title, durationMs, resolution, isStream)
    }

    // Bookmarks
    fun addBookmark(
        url: String,
        title: String,
        userAgent: String? = null,
        referer: String? = null,
        auth: String? = null
    ) = viewModelScope.launch {
        repository.addBookmark(
            url = url,
            title = title,
            userAgent = userAgent,
            referer = referer,
            authHeader = auth
        )
    }

    fun deleteBookmark(id: Long) = viewModelScope.launch { repository.removeBookmarkById(id) }

    // Playlists
    fun createPlaylist(name: String) = viewModelScope.launch {
        if (name.isNotBlank()) repository.createPlaylist(name.trim())
    }

    fun deletePlaylist(playlistId: Long) = viewModelScope.launch {
        repository.deletePlaylist(playlistId)
    }

    fun getPlaylistItems(playlistId: Long): Flow<List<PlaylistItemEntity>> =
        repository.getPlaylistItems(playlistId)

    fun addToPlaylist(playlistId: Long, uri: String, title: String, durationMs: Long) =
        viewModelScope.launch {
            repository.addToPlaylist(playlistId, uri, title, durationMs)
        }

    fun removePlaylistItem(itemId: Long) = viewModelScope.launch {
        repository.removePlaylistItem(itemId)
    }

    // Playback Settings
    fun updateDefaultSpeed(speed: Float) = viewModelScope.launch { repository.setSpeed(speed) }
    fun updateTempSpeed(speed: Float) = viewModelScope.launch {
        repository.setTempSpeed(speed)
        playerManager.setTemporarySpeedValue(speed)
    }

    fun updateSubtitleFontSize(sizeSp: Int) = viewModelScope.launch {
        repository.setSubtitleFontSize(sizeSp)
        playerManager.setSubtitleFontSize(sizeSp)
    }

    fun updateSubtitleTextColor(color: String) = viewModelScope.launch {
        repository.setSubtitleTextColor(color)
    }

    fun updateSubtitleBackgroundColor(bgColor: String) = viewModelScope.launch {
        repository.setSubtitleBackgroundColor(bgColor)
    }

    fun updateSubtitlePosition(pos: String) = viewModelScope.launch {
        repository.setSubtitlePosition(pos)
    }

    fun updateSubtitleEdgeType(edge: String) = viewModelScope.launch {
        repository.setSubtitleEdgeType(edge)
    }

    fun updateSubtitleFont(fontId: String) = viewModelScope.launch {
        repository.setSubtitleFont(fontId)
    }

    fun updateSubtitleFontWeight(weightMode: String) = viewModelScope.launch {
        repository.setSubtitleFontWeight(weightMode)
    }

    fun updateSubtitleBackgroundOpacity(opacityPercent: Int) = viewModelScope.launch {
        repository.setSubtitleBackgroundOpacity(opacityPercent)
    }

    fun resetMainSubtitleDefaults() = viewModelScope.launch {
        repository.resetMainSubtitleDefaults()
        playerManager.setSubtitleFontSize(PlayerSettings().subtitleFontSize)
    }

    fun updatePipSubtitleFont(fontId: String) = viewModelScope.launch {
        repository.setPipSubtitleFont(fontId)
    }

    fun updatePipSubtitleFontSize(sizeSp: Int) = viewModelScope.launch {
        repository.setPipSubtitleFontSize(sizeSp)
    }

    fun updatePipSubtitleTextColor(color: String) = viewModelScope.launch {
        repository.setPipSubtitleTextColor(color)
    }

    fun updatePipSubtitleBackgroundColor(bgColor: String) = viewModelScope.launch {
        repository.setPipSubtitleBackgroundColor(bgColor)
    }

    fun updatePipSubtitleBackgroundOpacity(opacityPercent: Int) = viewModelScope.launch {
        repository.setPipSubtitleBackgroundOpacity(opacityPercent)
    }

    fun updatePipSubtitleEdgeType(edge: String) = viewModelScope.launch {
        repository.setPipSubtitleEdgeType(edge)
    }

    fun updatePipSubtitlePosition(pos: String) = viewModelScope.launch {
        repository.setPipSubtitlePosition(pos)
    }

    fun updatePipSubtitleFontWeight(weightMode: String) = viewModelScope.launch {
        repository.setPipSubtitleFontWeight(weightMode)
    }

    fun resetPipSubtitleDefaults() = viewModelScope.launch {
        repository.resetPipSubtitleDefaults()
    }

    fun updateColorTheme(theme: PrismColorTheme) {
        themeProvider.selectTheme(theme)
    }

    fun updateVisualStyle(style: PrismVisualStyle) {
        themeProvider.selectVisualStyle(style)
    }

    fun resetThemeDefaults() {
        themeProvider.resetToDefaults()
    }

    fun clearThemeError() {
        themeProvider.clearThemeError()
    }

    fun updateStreamBufferMode(mode: StreamBufferMode) = viewModelScope.launch {
        repository.setStreamBufferMode(mode)
        playerManager.setStreamBufferMode(mode)
    }

    fun updateStreamingQualityLimit(limit: StreamingQualityLimit) = viewModelScope.launch {
        repository.setStreamingQualityLimit(limit)
        playerManager.setStreamingQualityLimit(limit)
    }

    fun updateEnableScrubThumbnails(enabled: Boolean) = viewModelScope.launch {
        repository.setEnableScrubThumbnails(enabled)
    }

    fun toggleThemeQuick() {
        themeProvider.cycleQuickTheme()
    }

    fun updateSeekDuration(sec: Int) = viewModelScope.launch { repository.setSeekDuration(sec) }
    fun updateBrightnessGesture(en: Boolean) = viewModelScope.launch { repository.setBrightnessGesture(en) }
    fun updateVolumeGesture(en: Boolean) = viewModelScope.launch { repository.setVolumeGesture(en) }
    fun updateSeekGesture(en: Boolean) = viewModelScope.launch { repository.setSeekGesture(en) }
    fun updateKeepAwake(en: Boolean) = viewModelScope.launch { repository.setKeepAwake(en) }
    fun updateResumePlayback(en: Boolean) = viewModelScope.launch { repository.setResumePlayback(en) }
    fun updateControlsTimeout(sec: Int) = viewModelScope.launch { repository.setControlsTimeout(sec) }
    fun updateIptvSwipeChannelSwitch(enabled: Boolean) = viewModelScope.launch { repository.setIptvSwipeChannelSwitch(enabled) }
    fun updateIptvChannelInfoDurationSec(durationSec: Int) = viewModelScope.launch { repository.setIptvChannelInfoDurationSec(durationSec) }
    fun updateAspectRatio(ratio: String) = viewModelScope.launch { repository.setAspectRatio(ratio) }
    fun updateVideoUnderNotch(enabled: Boolean) = viewModelScope.launch { repository.setVideoUnderNotch(enabled) }

    // Navigation Customization Settings
    fun updateNavStyle(style: NavigationStyle) = viewModelScope.launch { repository.setNavStyle(style) }
    fun updateSwipeScreenStyle(style: SwipeScreenStyle) = viewModelScope.launch { repository.setSwipeScreenStyle(style) }
    fun updateNavPosition(pos: NavigationPosition) = viewModelScope.launch { repository.setNavPosition(pos) }
    fun updateNavCompactMode(compact: Boolean) = viewModelScope.launch { repository.setNavCompactMode(compact) }
    fun updateNavShowLabels(showLabels: Boolean) = viewModelScope.launch { repository.setNavShowLabels(showLabels) }

    fun moveNavItem(id: String, direction: Int) = viewModelScope.launch {
        val current = settings.value.navOrder.toMutableList()
        val index = current.indexOf(id)
        val target = index + direction
        if (index >= 0 && target in current.indices) {
            val item = current.removeAt(index)
            current.add(target, item)
            repository.setNavOrder(current)
        }
    }

    fun toggleNavItemVisibility(id: String) = viewModelScope.launch {
        if (id == "HOME" || id == "SETTINGS") return@launch
        val current = settings.value.navHiddenItems.toMutableSet()
        if (id in current) current.remove(id) else current.add(id)
        repository.setNavHiddenItems(current)
    }

    // Settings & M3U Links Backup / Transfer
    fun exportSettingsToUri(
        context: Context,
        uri: Uri,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val currentSettings = repository.settings.first().copy(
                userStoreTheme = themeProvider.userStoreTheme.value
            )
            val json = PrismBackupSerializer.encodeSettingsToJson(
                settings = currentSettings,
                updateNotificationsEnabled = updateManager.uiState.value.updateNotificationsEnabled
            )
            val writeResult = withContext(Dispatchers.IO) {
                PrismBackupSerializer.writeTextToUri(context, uri, json)
            }
            writeResult.fold(
                onSuccess = {
                    AppLogger.info(
                        category = LogCategory.SYSTEM,
                        component = "Backup",
                        message = "Exported PrismPlay settings backup"
                    )
                    onResult(true, "Settings exported successfully")
                },
                onFailure = { err ->
                    onResult(false, "Failed to export settings: ${err.message ?: "storage error"}")
                }
            )
        }
    }

    fun importSettingsFromUri(
        context: Context,
        uri: Uri,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val readResult = withContext(Dispatchers.IO) {
                PrismBackupSerializer.readTextFromUri(context, uri)
            }
            val rawJson = readResult.getOrElse { err ->
                onResult(false, "Could not read settings file: ${err.message ?: "unknown error"}")
                return@launch
            }

            val currentSettings = repository.settings.first()
            val decoded = PrismBackupSerializer.decodeSettingsFromJson(rawJson, fallback = currentSettings)
                .getOrElse { err ->
                    onResult(false, err.message ?: "Invalid settings backup file.")
                    return@launch
                }

            repository.applyImportedSettings(decoded)
            PrismBackupSerializer.decodeUpdateNotificationsEnabled(rawJson)?.let { enabled ->
                updateManager.setUpdateNotificationsEnabled(enabled)
            }
            playerManager.setTemporarySpeedValue(decoded.temporarySpeed)
            playerManager.setSubtitleFontSize(decoded.subtitleFontSize)
            playerManager.setSubtitleDelayMs(decoded.defaultSubtitleDelayMs)
            playerManager.setStreamingQualityLimit(decoded.streamingQualityLimit)
            playerManager.setStreamBufferMode(decoded.streamBufferMode)
            playerManager.setDecoderPreference(decoded.resolvedDecoderPreference())
            playerManager.applyTrackLanguageDefaults(
                audioTrackMode = decoded.resolvedDefaultAudioTrackMode(),
                preferredAudioLanguage = decoded.preferredAudioLanguage,
                lastSelectedAudioLanguage = decoded.lastSelectedAudioLanguage,
                subtitlesEnabledByDefault = decoded.defaultSubtitlesEnabled,
                preferredSubtitleLanguage = decoded.preferredSubtitleLanguage
            )
            playerManager.syncEqualizerSettings(
                enabled = decoded.eqEnabled,
                presetId = decoded.eqPreset,
                bandLevelsDb = decoded.eqBandLevelsDb,
                customBandLevelsDb = decoded.eqCustomBandLevelsDb,
                bassBoostPercent = decoded.eqBassBoostPercent
            )
            AppLogger.info(
                category = LogCategory.SYSTEM,
                component = "Backup",
                message = "Imported PrismPlay settings backup"
            )
            onResult(true, "Settings imported and applied")
        }
    }

    private fun persistEqualizerState(eq: EqualizerState) {
        viewModelScope.launch {
            repository.setEqualizerConfig(
                enabled = eq.enabled,
                presetId = eq.preset.id,
                bandLevelsDb = eq.activeBandLevelsDb,
                customBandLevelsDb = eq.customBandLevelsDb,
                bassBoostPercent = eq.bassBoostPercent
            )
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        playerManager.setEqualizerEnabled(enabled)
    }

    fun selectEqualizerPreset(preset: EqualizerPreset) {
        playerManager.selectEqualizerPreset(preset)
    }

    fun setEqualizerBandGain(bandIndex: Int, gainDb: Float) {
        playerManager.setEqualizerBandGain(bandIndex, gainDb)
    }

    fun setBassBoostPercent(percent: Int) {
        playerManager.setBassBoostPercent(percent)
    }

    fun resetEqualizer() {
        playerManager.resetEqualizer()
    }

    fun exportM3uLinksToUri(
        context: Context,
        uri: Uri,
        onResult: (Boolean, String) -> Unit
    ) {
        iptv.exportM3uLinksToUri(context, uri, onResult)
    }

    fun importM3uLinksFromUri(
        context: Context,
        uri: Uri,
        onResult: (Boolean, String) -> Unit
    ) {
        iptv.importM3uLinksFromUri(context, uri, onResult)
    }

    fun exportLibraryBackupToUri(
        context: Context,
        uri: Uri,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val backup = repository.exportLibraryBackup()
            if (backup.isEmpty()) {
                onResult(false, "No playlists, IPTV channels, bookmarks, favorites, or history to export yet.")
                return@launch
            }
            val json = withContext(Dispatchers.IO) {
                PrismLibraryBackupSerializer.encodeLibraryBackupToJson(backup)
            }
            val writeResult = withContext(Dispatchers.IO) {
                PrismBackupSerializer.writeTextToUri(context, uri, json)
            }
            writeResult.fold(
                onSuccess = {
                    val msg = "Exported library backup (${backup.totalItems} item(s))"
                    AppLogger.info(
                        category = LogCategory.SYSTEM,
                        component = "Backup",
                        message = msg
                    )
                    onResult(true, msg)
                },
                onFailure = { err ->
                    onResult(false, "Failed to export library backup: ${err.message ?: "storage error"}")
                }
            )
        }
    }

    fun importLibraryBackupFromUri(
        context: Context,
        uri: Uri,
        onResult: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            val readResult = withContext(Dispatchers.IO) {
                PrismBackupSerializer.readTextFromUri(context, uri)
            }
            val rawText = readResult.getOrElse { err ->
                onResult(false, "Could not read backup file: ${err.message ?: "unknown error"}")
                return@launch
            }

            val parsed = PrismLibraryBackupSerializer.decodeLibraryBackup(rawText)
                .getOrElse { err ->
                    onResult(false, err.message ?: "Invalid library backup file.")
                    return@launch
                }

            val summary = repository.importLibraryBackup(
                backup = parsed,
                iptvRepository = iptv.repository
            )
            val msg = summary.toUserMessage()
            if (summary.totalImported > 0) {
                AppLogger.info(
                    category = LogCategory.SYSTEM,
                    component = "Backup",
                    message = msg
                )
                onResult(true, msg)
            } else {
                onResult(false, msg)
            }
        }
    }

    // ==========================================
    // Advanced Features & Player Customization Center
    // ==========================================

    fun toggleStatsOverlayField(fieldId: String) = viewModelScope.launch {
        val current = settings.value.statsVisibleFields.toMutableSet()
        if (fieldId in current) current.remove(fieldId) else current.add(fieldId)
        repository.setStatsVisibleFields(current)
    }

    fun updateSessionVideoEnhancement(config: VideoEnhancementConfig) {
        _sessionVideoEnhancement.value = config.clamped()
    }

    fun updateVideoEnhancement(config: VideoEnhancementConfig) = viewModelScope.launch {
        val clamped = config.clamped()
        _sessionVideoEnhancement.value = clamped
        repository.setVideoEnhancement(clamped)
    }

    fun selectVideoEnhancementPreset(preset: VideoEnhancementPreset) = viewModelScope.launch {
        val current = if (settings.value.rememberVideoAdjustments) {
            settings.value.toVideoEnhancementConfig()
        } else {
            _sessionVideoEnhancement.value
        }
        val next = current.withColorPreset(preset)
        _sessionVideoEnhancement.value = next
        repository.setVideoEnhancement(next)
    }

    fun resetVideoEnhancement() = viewModelScope.launch {
        _sessionVideoEnhancement.value = VideoEnhancementConfig.NORMAL
        repository.setVideoEnhancement(VideoEnhancementConfig.NORMAL)
    }

    fun updateRememberVideoAdjustments(remember: Boolean) = viewModelScope.launch {
        repository.setRememberVideoAdjustments(remember)
    }

    fun updateLockUnlockMode(mode: LockUnlockMode) = viewModelScope.launch {
        repository.setLockUnlockMode(mode)
    }

    fun updateLockRequireConfirmation(require: Boolean) = viewModelScope.launch {
        repository.setLockRequireConfirmation(require)
    }

    fun toggleLockAllowedControl(controlId: String) = viewModelScope.launch {
        val current = settings.value.lockAllowedControls.toMutableSet()
        if (controlId in current) current.remove(controlId) else current.add(controlId)
        repository.setLockAllowedControls(current)
    }

    fun moveHudDockControl(controlId: String, direction: Int) = viewModelScope.launch {
        if (direction == 0) return@launch
        val currentSettings = settings.value
        val current = HudControlId.sanitizeDockOrder(currentSettings.hudDockOrder).toMutableList()
        val index = current.indexOf(controlId)
        if (index < 0) return@launch

        val step = if (direction < 0) -1 else 1
        var target = index + step
        while (target in current.indices) {
            val candidate = HudControlId.fromId(current[target])
            if (candidate != null && currentSettings.isHudControlVisible(candidate)) {
                break
            }
            target += step
        }
        if (target in current.indices) {
            val item = current.removeAt(index)
            current.add(target, item)
            repository.setHudDockOrder(current)
        }
    }

    fun updateHudPreset(preset: HudPreset) = viewModelScope.launch {
        repository.setHudPreset(preset)
    }

    fun toggleHudControlVisibility(controlId: String) = viewModelScope.launch {
        val control = HudControlId.fromId(controlId)
        if (control != null && !control.defaultVisible) {
            val current = settings.value.hudVisibleOptionalDockControls.toMutableSet()
            if (control.id in current) current.remove(control.id) else current.add(control.id)
            repository.setHudVisibleOptionalDockControls(current)
        } else {
            val current = settings.value.hudHiddenControls.toMutableSet()
            if (controlId in current) current.remove(controlId) else current.add(controlId)
            repository.setHudHiddenControls(current)
        }
    }

    fun toggleQuickMenuControlVisibility(controlId: String) = viewModelScope.launch {
        val current = settings.value.quickMenuHiddenControls.toMutableSet()
        if (controlId in current) current.remove(controlId) else current.add(controlId)
        repository.setQuickMenuHiddenControls(current)
    }

    fun updateDoubleTapGesture(enabled: Boolean) = viewModelScope.launch {
        repository.setGestureDoubleTap(enabled)
    }

    fun updatePinchZoomGesture(enabled: Boolean) = viewModelScope.launch {
        repository.setGesturePinchZoom(enabled)
    }

    fun updateLongPressGesture(enabled: Boolean) = viewModelScope.launch {
        repository.setGestureLongPress(enabled)
    }

    fun updateGestureSlotAction(slot: GestureSlot, action: GestureAction) = viewModelScope.launch {
        if (action !in slot.supportedActions) return@launch
        val updated = settings.value.gestureActionMap.toMutableMap()
        updated[slot.id] = action.id
        repository.setGestureActionMap(updated)
    }

    fun updateGestureSensitivity(sensitivity: Float) = viewModelScope.launch {
        repository.setGestureSensitivity(sensitivity.coerceIn(0.5f, 2.0f))
    }

    fun updateDefaultPlayerBrightness(brightness: Float) = viewModelScope.launch {
        repository.setDefaultPlayerBrightness(brightness)
    }

    fun updatePreferredZoomMode(mode: PreferredZoomMode) = viewModelScope.launch {
        repository.setPreferredZoomMode(mode)
    }

    fun updateLastVideoZoomScale(scale: Float) = viewModelScope.launch {
        repository.setLastVideoZoomScale(scale)
    }

    fun updateDefaultOrientationMode(mode: DefaultOrientationMode) = viewModelScope.launch {
        repository.setDefaultOrientationMode(mode)
    }

    fun updateDefaultAudioTrackMode(mode: DefaultAudioTrackMode) = viewModelScope.launch {
        repository.setDefaultAudioTrackMode(mode)
    }

    fun updatePreferredAudioLanguage(langCode: String) = viewModelScope.launch {
        repository.setPreferredAudioLanguage(langCode)
    }

    fun updateLastSelectedAudioLanguage(langCode: String) = viewModelScope.launch {
        repository.setLastSelectedAudioLanguage(langCode)
    }

    fun updateDefaultSubtitlesEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.setDefaultSubtitlesEnabled(enabled)
    }

    fun updatePreferredSubtitleLanguage(langCode: String) = viewModelScope.launch {
        repository.setPreferredSubtitleLanguage(langCode)
    }

    fun updateDefaultSubtitleDelayMs(delayMs: Long) = viewModelScope.launch {
        repository.setDefaultSubtitleDelayMs(delayMs)
        playerManager.setSubtitleDelayMs(delayMs)
    }

    fun updateAutoResumeOnReopen(enabled: Boolean) = viewModelScope.launch {
        repository.setAutoResumeOnReopen(enabled)
    }

    fun updateDecoderPreference(pref: DecoderPreference) = viewModelScope.launch {
        repository.setDecoderPreference(pref)
        playerManager.setDecoderPreference(pref)
    }

    fun resetCustomizationCategory(category: CustomizationCategory) = viewModelScope.launch {
        repository.resetCustomizationCategory(category, settings.value)
        if (category == CustomizationCategory.AUDIO) {
            playerManager.resetEqualizer()
        }
        if (category == CustomizationCategory.PLAYBACK) {
            playerManager.setDecoderPreference(DecoderPreference.AUTO)
        }
        if (category == CustomizationCategory.SUBTITLES) {
            playerManager.setSubtitleFontSize(PlayerSettings().subtitleFontSize)
            playerManager.setSubtitleDelayMs(0L)
        }
    }

    fun resetAllCustomizationDefaults() = viewModelScope.launch {
        repository.resetAllCustomizationDefaults(settings.value)
        playerManager.resetEqualizer()
        playerManager.setDecoderPreference(DecoderPreference.AUTO)
        playerManager.setSubtitleFontSize(PlayerSettings().subtitleFontSize)
        playerManager.setSubtitleDelayMs(0L)
        playerManager.setTemporarySpeedValue(PlayerSettings().temporarySpeed)
    }

    // ==========================================
    // TV Casting (Chromecast & DLNA / UPnP)
    // ==========================================

    fun openCastDevicePicker() {
        castManager.onCastPickerOpened()
    }

    fun closeCastDevicePicker() {
        castManager.onCastPickerClosed()
    }

    fun refreshCastDiscovery() {
        castManager.startDiscovery(forceEvenIfDisabled = true)
    }

    fun connectAndCastCurrentMedia(device: CastDevice) {
        val isIptvSource = queueSourceType == QueueSourceType.IPTV || playerState.value.isIptvLiveSession
        val source = playerManager.buildCastSourceSnapshot(isIptvSource = isIptvSource)
        if (source == null) {
            AppLogger.warn(
                category = LogCategory.CAST,
                component = "CastViewModel",
                message = "Cannot cast because no active media is loaded"
            )
            return
        }
        castManager.connectAndCast(device, source)
    }

    fun evaluateCurrentMediaForCast(protocol: CastProtocol? = null): CastCompatibilityResult? {
        val isIptvSource = queueSourceType == QueueSourceType.IPTV || playerState.value.isIptvLiveSession
        val source = playerManager.buildCastSourceSnapshot(isIptvSource = isIptvSource) ?: return null
        return CastCompatibilityResolver.evaluate(source, protocol)
    }

    fun disconnectCast(behaviorOverride: CastDisconnectBehavior? = null) {
        castManager.disconnect(behaviorOverride)
    }

    fun toggleCastPlayPause() {
        castManager.togglePlayPause()
    }

    fun seekCastTo(positionMs: Long) {
        castManager.seekTo(positionMs)
    }

    fun seekCastBy(deltaMs: Long) {
        castManager.seekBy(deltaMs)
    }

    fun setCastVolumePercent(volume: Float) {
        castManager.setVolumePercent(volume)
    }

    fun clearCastError() {
        castManager.clearError()
    }

    fun updateCastDiscoveryEnabled(enabled: Boolean) = viewModelScope.launch {
        repository.setCastDiscoveryEnabled(enabled)
    }

    fun updateCastAutoDiscoverOnOpen(enabled: Boolean) = viewModelScope.launch {
        repository.setCastAutoDiscoverOnOpen(enabled)
    }

    fun updateCastStopDiscoveryOnClose(enabled: Boolean) = viewModelScope.launch {
        repository.setCastStopDiscoveryOnClose(enabled)
    }

    fun updateCastPreferredProtocol(pref: CastProtocolPreference) = viewModelScope.launch {
        repository.setCastPreferredProtocol(pref)
    }

    fun updateCastDisconnectBehavior(behavior: CastDisconnectBehavior) = viewModelScope.launch {
        repository.setCastDisconnectBehavior(behavior)
    }

    override fun onCleared() {
        recordCurrentProgress()
        autoPlayCountdownJob?.cancel()
        playerManager.onUserPlaybackInteraction = null
        castManager.shutdown()
        updateManager.shutdown()
        PrismMediaSessionBridge.registerQueueNavigator(null)
        playerManager.release()
        super.onCleared()
    }
}

internal fun shouldMinimizeToMiniAudio(
    state: com.prismplay.player.PlayerUiState,
    isCasting: Boolean
): Boolean {
    return !isCasting &&
        state.uri.isNotBlank() &&
        state.isAudioOnlyMode &&
        state.isPlaying &&
        !state.isIptvLiveSession &&
        state.errorMessage == null
}

