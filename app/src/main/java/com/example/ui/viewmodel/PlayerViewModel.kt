package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.backup.PrismBackupSerializer
import com.example.data.model.FavoriteVideoEntity
import com.example.data.model.MediaItemModel
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistItemEntity
import com.example.data.model.StreamBookmarkEntity
import com.example.data.model.WatchHistoryEntity
import com.example.data.preferences.NavigationPosition
import com.example.data.preferences.NavigationStyle
import com.example.data.preferences.PlayerSettings
import com.example.data.preferences.StreamBufferMode
import com.example.data.preferences.StreamingQualityLimit
import com.example.data.repository.PlayerRepository
import com.example.diagnostics.AppLogger
import com.example.diagnostics.CrashReport
import com.example.diagnostics.DiagnosticLogEntry
import com.example.diagnostics.LogCategory
import com.example.diagnostics.LogViewerFilter
import com.example.player.ApexPlayerManager
import com.example.player.PlayerUiState
import com.example.player.PrismMediaSessionBridge
import com.example.player.PrismQueueNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.example.iptv.IptvController
import com.example.iptv.IptvRepository
import com.example.ui.theme.PrismColorTheme
import com.example.ui.theme.PrismVisualStyle
import com.example.ui.theme.ThemeProvider
import com.example.updater.AppUpdateManager
import com.example.updater.AppUpdateUiState

enum class AppDestination(val id: String, val label: String) {
    HOME("HOME", "Home"),
    LIBRARY("LIBRARY", "Library"),
    ONLINE("ONLINE", "Online"),
    IPTV("IPTV", "IPTV"),
    PLAYLISTS("PLAYLISTS", "Playlists"),
    SETTINGS("SETTINGS", "Settings"),
    COLOR_THEME("COLOR_THEME", "Color Theme"),
    NAV_BAR_STYLE("NAV_BAR_STYLE", "Bar Style"),
    ABOUT("ABOUT", "About"),
    DIAGNOSTICS("DIAGNOSTICS", "Diagnostics"),
    PLAYER("PLAYER", "Player")
}

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    init {
        AppLogger.init(application)
    }

    val repository = PlayerRepository(application)
    val themeProvider = ThemeProvider(repository.preferences, viewModelScope)
    val selectedColorTheme: StateFlow<PrismColorTheme> = themeProvider.selectedTheme
    val selectedVisualStyle: StateFlow<PrismVisualStyle> = themeProvider.selectedVisualStyle
    val playerManager = ApexPlayerManager(application)
    val updateManager = AppUpdateManager(
        context = application,
        scope = viewModelScope
    )
    val updateState: StateFlow<AppUpdateUiState> = updateManager.uiState
    val iptv = IptvController(
        repository = IptvRepository(application),
        scope = viewModelScope,
        onLaunchPlayback = { uri, title, headers, drmLicenseType, drmLicenseKey, queue, queueIndex ->
            playMedia(
                uri = uri,
                title = title,
                startPosMs = 0L,
                headers = headers,
                drmLicenseType = drmLicenseType,
                drmLicenseKey = drmLicenseKey,
                isStream = true,
                queue = queue.takeIf { it.isNotEmpty() },
                queueIndex = queueIndex
            )
        }
    )

    val playerState: StateFlow<PlayerUiState> = playerManager.uiState
    val diagnosticLogs: StateFlow<List<DiagnosticLogEntry>> = AppLogger.logs
    val crashReports: StateFlow<List<CrashReport>> = AppLogger.crashReports

    val history: StateFlow<List<WatchHistoryEntity>> = repository.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val continueWatching: StateFlow<List<WatchHistoryEntity>> = repository.continueWatching
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarks: StateFlow<List<StreamBookmarkEntity>> = repository.bookmarks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favorites: StateFlow<List<FavoriteVideoEntity>> = repository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = repository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<PlayerSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlayerSettings())

    private val _localVideos = MutableStateFlow<List<MediaItemModel>>(emptyList())
    val localVideos: StateFlow<List<MediaItemModel>> = _localVideos.asStateFlow()

    private val _localAudio = MutableStateFlow<List<MediaItemModel>>(emptyList())
    val localAudio: StateFlow<List<MediaItemModel>> = _localAudio.asStateFlow()

    private val _currentDestination = MutableStateFlow(AppDestination.HOME)
    val currentDestination: StateFlow<AppDestination> = _currentDestination.asStateFlow()

    private val _diagnosticsFilter = MutableStateFlow(LogViewerFilter.ALL)
    val diagnosticsFilter: StateFlow<LogViewerFilter> = _diagnosticsFilter.asStateFlow()

    private val _isInAppPip = MutableStateFlow(false)
    val isInAppPip: StateFlow<Boolean> = _isInAppPip.asStateFlow()

    private var previousDestination: AppDestination = AppDestination.HOME
    private var historySaveJob: Job? = null

    private var activeQueue: List<MediaItemModel> = emptyList()
    private var activeQueueIndex: Int = -1

    private val queueNavigator = object : PrismQueueNavigator {
        override fun hasNextMediaItem(): Boolean =
            activeQueue.isNotEmpty() && activeQueueIndex + 1 in activeQueue.indices

        override fun hasPreviousMediaItem(): Boolean =
            activeQueue.isNotEmpty() && activeQueueIndex - 1 in activeQueue.indices

        override fun seekToNextMediaItem() {
            playNextInQueue()
        }

        override fun seekToPreviousMediaItem() {
            playPreviousInQueue()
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

        playerManager.onMediaCompleted = {
            playNextInQueue()
        }
        playerManager.onExternalPlaybackClosed = {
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

    fun loadLocalVideos() {
        viewModelScope.launch(Dispatchers.IO) {
            _localVideos.value = repository.scanLocalVideos()
            _localAudio.value = repository.scanLocalAudio()
        }
    }

    fun navigateTo(destination: AppDestination) {
        if (destination == AppDestination.PLAYER) {
            val currentUri = playerState.value.uri
            if (currentUri.isNotBlank() && !com.example.data.model.isAudioMediaRef(currentUri, playerState.value.title)) {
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
        _currentDestination.value = AppDestination.PLAYER
    }

    fun closeInAppPip() {
        _isInAppPip.value = false
        recordCurrentProgress()
        playerManager.stopPlaybackAndNotification()
    }

    fun navigateBack(): Boolean {
        return when {
            _currentDestination.value == AppDestination.PLAYER -> {
                recordCurrentProgress()
                playerManager.stopPlaybackAndNotification()
                _isInAppPip.value = false
                _currentDestination.value = previousDestination
                true
            }
            _currentDestination.value == AppDestination.ABOUT ||
                _currentDestination.value == AppDestination.DIAGNOSTICS ||
                _currentDestination.value == AppDestination.COLOR_THEME ||
                _currentDestination.value == AppDestination.NAV_BAR_STYLE -> {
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
        knownDurationMs: Long = 0L
    ) {
        if (queue != null && queueIndex >= 0) {
            activeQueue = queue
            activeQueueIndex = queueIndex
        } else {
            activeQueue = emptyList()
            activeQueueIndex = -1
        }

        _isInAppPip.value = false
        if (_currentDestination.value != AppDestination.PLAYER) {
            previousDestination = _currentDestination.value
        }
        _currentDestination.value = AppDestination.PLAYER

        viewModelScope.launch {
            val historyEntry = repository.getHistoryEntry(uri)
            var actualStartPos = startPosMs
            if (actualStartPos == 0L && settings.value.resumePlayback && historyEntry != null) {
                actualStartPos = historyEntry.lastPositionMs
            }
            val effectiveDuration = if (knownDurationMs > 0L) {
                knownDurationMs
            } else {
                historyEntry?.durationMs ?: 0L
            }

            playerManager.setStreamingQualityLimit(settings.value.streamingQualityLimit)
            playerManager.setStreamBufferMode(settings.value.streamBufferMode)
            playerManager.playMedia(
                uriString = uri,
                title = title,
                startPositionMs = actualStartPos,
                headers = headers,
                drmLicenseType = drmLicenseType,
                drmLicenseKey = drmLicenseKey,
                knownDurationMs = effectiveDuration
            )

            playerManager.setPlaybackSpeed(settings.value.defaultSpeed)
            playerManager.setTemporarySpeedValue(settings.value.temporarySpeed)
            playerManager.setSubtitleFontSize(settings.value.subtitleFontSize)
            val mappedRatio = when (settings.value.defaultAspectRatio) {
                "BEST_FIT", "FIT" -> com.example.player.AspectRatioMode.BEST_FIT
                "FIT_SCREEN", "STRETCH" -> com.example.player.AspectRatioMode.FIT_SCREEN
                "FILL" -> com.example.player.AspectRatioMode.FILL
                "16:9", "RATIO_16_9" -> com.example.player.AspectRatioMode.RATIO_16_9
                "4:3", "RATIO_4_3" -> com.example.player.AspectRatioMode.RATIO_4_3
                "CENTER" -> com.example.player.AspectRatioMode.CENTER
                else -> com.example.player.AspectRatioMode.BEST_FIT
            }
            playerManager.setAspectRatio(mappedRatio)
        }
    }

    private fun playNextInQueue() {
        if (activeQueue.isNotEmpty() && activeQueueIndex + 1 in activeQueue.indices) {
            activeQueueIndex++
            val next = activeQueue[activeQueueIndex]
            playMedia(
                uri = next.uri,
                title = next.title,
                startPosMs = 0L,
                headers = next.headers,
                drmLicenseType = next.drmLicenseType,
                drmLicenseKey = next.drmLicenseKey,
                isStream = next.isStream,
                queue = activeQueue,
                queueIndex = activeQueueIndex,
                knownDurationMs = next.durationMs
            )
        }
    }

    private fun playPreviousInQueue() {
        if (activeQueue.isNotEmpty() && activeQueueIndex - 1 in activeQueue.indices) {
            activeQueueIndex--
            val prev = activeQueue[activeQueueIndex]
            playMedia(
                uri = prev.uri,
                title = prev.title,
                startPosMs = 0L,
                headers = prev.headers,
                drmLicenseType = prev.drmLicenseType,
                drmLicenseKey = prev.drmLicenseKey,
                isStream = prev.isStream,
                queue = activeQueue,
                queueIndex = activeQueueIndex,
                knownDurationMs = prev.durationMs
            )
        }
    }

    fun recordCurrentProgress() {
        val s = playerManager.uiState.value
        if (s.uri.isNotBlank()) {
            viewModelScope.launch {
                repository.recordProgress(
                    uri = s.uri,
                    title = s.title,
                    durationMs = s.durationMs,
                    positionMs = s.currentPositionMs,
                    isStream = s.uri.startsWith("http://") || s.uri.startsWith("https://")
                )
            }
        }
    }

    private fun startHistoryProgressRecorder() {
        historySaveJob?.cancel()
        historySaveJob = viewModelScope.launch {
            while (isActive) {
                delay(5000L)
                val s = playerManager.uiState.value
                if (s.isPlaying && s.uri.isNotBlank()) {
                    repository.recordProgress(
                        uri = s.uri,
                        title = s.title,
                        durationMs = s.durationMs,
                        positionMs = s.currentPositionMs,
                        isStream = s.uri.startsWith("http://") || s.uri.startsWith("https://")
                    )
                }
            }
        }
    }

    // History
    fun deleteHistoryItem(uri: String) = viewModelScope.launch { repository.deleteHistory(uri) }
    fun clearAllHistory() = viewModelScope.launch { repository.clearHistory() }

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

    fun updateColorTheme(theme: PrismColorTheme) {
        themeProvider.selectTheme(theme)
    }

    fun updateVisualStyle(style: PrismVisualStyle) {
        themeProvider.selectVisualStyle(style)
    }

    fun updateStreamBufferMode(mode: StreamBufferMode) = viewModelScope.launch {
        repository.setStreamBufferMode(mode)
        playerManager.setStreamBufferMode(mode)
    }

    fun updateStreamingQualityLimit(limit: StreamingQualityLimit) = viewModelScope.launch {
        repository.setStreamingQualityLimit(limit)
        playerManager.setStreamingQualityLimit(limit)
    }

    fun toggleThemeQuick() {
        themeProvider.toggleLightDark()
    }

    fun updateSeekDuration(sec: Int) = viewModelScope.launch { repository.setSeekDuration(sec) }
    fun updateBrightnessGesture(en: Boolean) = viewModelScope.launch { repository.setBrightnessGesture(en) }
    fun updateVolumeGesture(en: Boolean) = viewModelScope.launch { repository.setVolumeGesture(en) }
    fun updateSeekGesture(en: Boolean) = viewModelScope.launch { repository.setSeekGesture(en) }
    fun updateKeepAwake(en: Boolean) = viewModelScope.launch { repository.setKeepAwake(en) }
    fun updateResumePlayback(en: Boolean) = viewModelScope.launch { repository.setResumePlayback(en) }
    fun updateControlsTimeout(sec: Int) = viewModelScope.launch { repository.setControlsTimeout(sec) }
    fun updateAspectRatio(ratio: String) = viewModelScope.launch { repository.setAspectRatio(ratio) }
    fun updateVideoUnderNotch(enabled: Boolean) = viewModelScope.launch { repository.setVideoUnderNotch(enabled) }

    // Navigation Customization Settings
    fun updateNavStyle(style: NavigationStyle) = viewModelScope.launch { repository.setNavStyle(style) }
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
            val currentSettings = repository.settings.first()
            val json = PrismBackupSerializer.encodeSettingsToJson(currentSettings)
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
            playerManager.setTemporarySpeedValue(decoded.temporarySpeed)
            playerManager.setSubtitleFontSize(decoded.subtitleFontSize)
            playerManager.setStreamingQualityLimit(decoded.streamingQualityLimit)
            playerManager.setStreamBufferMode(decoded.streamBufferMode)
            AppLogger.info(
                category = LogCategory.SYSTEM,
                component = "Backup",
                message = "Imported PrismPlay settings backup"
            )
            onResult(true, "Settings imported and applied")
        }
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

    override fun onCleared() {
        super.onCleared()
        updateManager.shutdown()
        PrismMediaSessionBridge.registerQueueNavigator(null)
        recordCurrentProgress()
        playerManager.release()
    }
}
