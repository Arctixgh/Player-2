package com.prismplay.iptv

import android.content.Context
import android.net.Uri
import com.prismplay.data.backup.PrismBackupSerializer
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.data.model.MediaItemModel
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import com.prismplay.diagnostics.UriSanitizer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates IPTV playlist subscriptions, channel browsing, favorites, watch history,
 * optional XMLTV EPG loading, and hand-off into PrismPlay's existing Media3 player.
 */
class IptvController(
    val repository: IptvRepository,
    private val scope: CoroutineScope,
    private val onLaunchPlayback: (
        uri: String,
        title: String,
        headers: Map<String, String>,
        drmLicenseType: String?,
        drmLicenseKey: String?,
        queue: List<MediaItemModel>,
        queueIndex: Int,
        artworkUrl: String?
    ) -> Unit
) {
    private val _hasLoadedPlaylists = MutableStateFlow(false)
    private val _hasLoadedChannels = MutableStateFlow(false)

    val isInitialDataLoading: StateFlow<Boolean> = combine(
        _hasLoadedPlaylists,
        _hasLoadedChannels
    ) { playlistsReady, channelsReady ->
        !(playlistsReady && channelsReady)
    }.stateIn(scope, SharingStarted.Eagerly, true)

    val playlists: StateFlow<List<IptvPlaylistEntity>> = repository.playlists
        .onEach { _hasLoadedPlaylists.value = true }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val favoritePlaylists: StateFlow<List<IptvPlaylistEntity>> = repository.favoritePlaylists
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val allChannels: StateFlow<List<IptvChannelEntity>> = repository.allChannels
        .onEach { _hasLoadedChannels.value = true }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val favorites: StateFlow<List<IptvFavoriteEntity>> = repository.favorites
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val recentChannels: StateFlow<List<IptvRecentChannelEntity>> = repository.recentChannels
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val epgPrograms: StateFlow<List<IptvEpgProgramEntity>> = repository
        .getUpcomingEpgPrograms(System.currentTimeMillis() - 3L * 60L * 60L * 1000L)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val epgByTvgId: StateFlow<Map<String, List<IptvEpgProgramEntity>>> = epgPrograms
        .map { list ->
            withContext(Dispatchers.Default) {
                list.groupBy { it.channelTvgId.trim().lowercase(Locale.US) }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    private val _activeIptvSession = MutableStateFlow(IptvPlayerSessionState())
    val activeIptvSession: StateFlow<IptvPlayerSessionState> = _activeIptvSession.asStateFlow()

    private val _isRefreshingActiveEpg = MutableStateFlow(false)
    val isRefreshingActiveEpg: StateFlow<Boolean> = _isRefreshingActiveEpg.asStateFlow()

    private var channelSwitchJob: Job? = null
    private val loggedEpgMissKeys = ConcurrentHashMap.newKeySet<String>()

    private val _selectedPlaylistId = MutableStateFlow<Long?>(null)
    val selectedPlaylistId: StateFlow<Long?> = _selectedPlaylistId.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _busyLabel = MutableStateFlow<String?>(null)
    val busyLabel: StateFlow<String?> = _busyLabel.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _scanProgress = MutableStateFlow<IptvScanProgress?>(null)
    val scanProgress: StateFlow<IptvScanProgress?> = _scanProgress.asStateFlow()

    private val _lastScanReport = MutableStateFlow<IptvScanReport?>(null)
    val lastScanReport: StateFlow<IptvScanReport?> = _lastScanReport.asStateFlow()

    val quarantinedChannels: StateFlow<List<QuarantinedIptvChannel>> = repository.quarantinedChannels

    private var activeScanJob: Job? = null

    init {
        refreshAllRemotePlaylistsOnStart()
    }

    /**
     * Refreshes all remote M3U/M3U8 playlists silently in the background when the application starts,
     * preserving cached channels if offline and avoiding reloading the UI.
     */
    fun refreshAllRemotePlaylistsOnStart() {
        scope.launch {
            try {
                repository.refreshRemotePlaylistsOnStartup()
            } catch (_: Exception) {
                // Keep cached playlists intact on startup network error
            }
        }
    }

    fun selectPlaylist(playlistId: Long?) {
        _selectedPlaylistId.value = playlistId
    }

    fun clearFeedback() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    fun dismissScanReport() {
        _lastScanReport.value = null
    }

    fun cancelActiveScan() {
        activeScanJob?.cancel()
        activeScanJob = null
        _scanProgress.value = null
        _isBusy.value = false
        _busyLabel.value = null
        _statusMessage.value = "Stream scan stopped"
    }

    /**
     * Runs fault-tolerant IPTV & playlist verification with automatic ejection of unresponsive streams.
     */
    fun scanAndCleanSources(
        playlistId: Long? = _selectedPlaylistId.value,
        autoEject: Boolean = true,
        maxChannelsPerScan: Int = 400
    ) {
        activeScanJob?.cancel()
        activeScanJob = scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Starting fault-tolerant scan..."
            _errorMessage.value = null
            _statusMessage.value = null
            _lastScanReport.value = null

            try {
                val report = repository.verifyAndEjectStreams(
                    playlistId = playlistId,
                    refreshSourcesFirst = true,
                    autoEject = autoEject,
                    maxChannelsPerScan = maxChannelsPerScan,
                    onProgress = { progress ->
                        _scanProgress.value = progress
                        _busyLabel.value = if (progress.phase == "Checking playlist sources") {
                            "Checking sources (${progress.scanned}/${progress.total})..."
                        } else {
                            "Scanning ${progress.scanned}/${progress.total} • ${progress.ejectedCount} quarantined"
                        }
                    }
                )
                _lastScanReport.value = report
                val summary = report.summaryMessage()
                if (report.hasIssues) {
                    _statusMessage.value = summary
                    _errorMessage.value = summary
                } else {
                    _statusMessage.value = summary
                    _errorMessage.value = null
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _errorMessage.value = "Scan failed: ${e.message ?: "unexpected error"}"
            } finally {
                _scanProgress.value = null
                _isBusy.value = false
                _busyLabel.value = null
                activeScanJob = null
            }
        }
    }

    fun restoreQuarantinedStream(quarantineKey: String) {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Restoring stream..."
            _errorMessage.value = null
            when (val res = repository.restoreQuarantinedChannel(quarantineKey)) {
                is IptvOperationResult.Success -> _statusMessage.value = res.message
                is IptvOperationResult.Failure -> _errorMessage.value = res.errorMessage
            }
            _isBusy.value = false
            _busyLabel.value = null
        }
    }

    fun restoreAllQuarantined() {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Restoring quarantined streams..."
            _errorMessage.value = null
            when (val res = repository.restoreAllQuarantinedChannels()) {
                is IptvOperationResult.Success -> {
                    _statusMessage.value = res.message
                    _lastScanReport.value = null
                }
                is IptvOperationResult.Failure -> _errorMessage.value = res.errorMessage
            }
            _isBusy.value = false
            _busyLabel.value = null
        }
    }

    fun restoreQuarantinedForReport(report: IptvScanReport) {
        val keys = report.ejectedStreams
            .map { "${it.playlistId}|${it.streamUrl.trim().lowercase(Locale.US)}" }
            .toSet()
        if (keys.isEmpty()) return
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Restoring quarantined streams..."
            _errorMessage.value = null
            when (val res = repository.restoreQuarantinedByKeys(keys)) {
                is IptvOperationResult.Success -> {
                    _statusMessage.value = res.message
                    _lastScanReport.value = null
                }
                is IptvOperationResult.Failure -> _errorMessage.value = res.errorMessage
            }
            _isBusy.value = false
            _busyLabel.value = null
        }
    }

    fun clearQuarantine() {
        repository.clearQuarantinedChannels()
        _statusMessage.value = "Cleared quarantined stream archive"
        _errorMessage.value = null
    }

    fun addRemotePlaylist(
        name: String,
        url: String,
        userAgent: String? = null,
        referer: String? = null,
        authHeader: String? = null,
        customHeadersRaw: String? = null,
        epgUrl: String? = null,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Importing IPTV playlist..."
            _errorMessage.value = null
            _statusMessage.value = null

            val result = repository.addRemotePlaylist(
                name = name,
                url = url,
                userAgent = userAgent,
                referer = referer,
                authHeader = authHeader,
                customHeadersRaw = customHeadersRaw,
                epgUrl = epgUrl
            )
            when (result) {
                is IptvOperationResult.Success -> {
                    val saved = result.data
                    _selectedPlaylistId.value = saved.id
                    _statusMessage.value = result.message
                    if (!saved.epgUrl.isNullOrBlank()) {
                        _busyLabel.value = "Syncing optional TV guide..."
                        repository.refreshEpg(saved.id)
                    }
                    onComplete?.invoke(true)
                }
                is IptvOperationResult.Failure -> {
                    _errorMessage.value = result.errorMessage
                    onComplete?.invoke(false)
                }
            }
            _isBusy.value = false
            _busyLabel.value = null
        }
    }

    fun importLocalPlaylist(
        name: String,
        contentUri: Uri,
        userAgent: String? = null,
        referer: String? = null,
        authHeader: String? = null,
        customHeadersRaw: String? = null,
        epgUrl: String? = null,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Parsing local M3U playlist..."
            _errorMessage.value = null
            _statusMessage.value = null

            val result = repository.importLocalPlaylist(
                name = name,
                contentUri = contentUri,
                userAgent = userAgent,
                referer = referer,
                authHeader = authHeader,
                customHeadersRaw = customHeadersRaw,
                epgUrl = epgUrl
            )
            when (result) {
                is IptvOperationResult.Success -> {
                    val saved = result.data
                    _selectedPlaylistId.value = saved.id
                    _statusMessage.value = result.message
                    if (!saved.epgUrl.isNullOrBlank()) {
                        _busyLabel.value = "Syncing optional TV guide..."
                        repository.refreshEpg(saved.id)
                    }
                    onComplete?.invoke(true)
                }
                is IptvOperationResult.Failure -> {
                    _errorMessage.value = result.errorMessage
                    onComplete?.invoke(false)
                }
            }
            _isBusy.value = false
            _busyLabel.value = null
        }
    }

    fun refreshPlaylist(playlistId: Long) {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Refreshing IPTV channels..."
            _errorMessage.value = null
            _statusMessage.value = null

            try {
                when (val result = repository.refreshPlaylist(playlistId)) {
                    is IptvOperationResult.Success -> _statusMessage.value = result.message
                    is IptvOperationResult.Failure -> _errorMessage.value = result.errorMessage
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _errorMessage.value = "Refresh failed: ${e.message ?: "unexpected error"}"
            } finally {
                _isBusy.value = false
                _busyLabel.value = null
            }
        }
    }

    /**
     * Refreshes all connected IPTV playlists independently so one unreachable URL
     * never blocks or prevents the remaining sources from syncing.
     */
    fun refreshAllPlaylists() {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Syncing all IPTV sources..."
            _errorMessage.value = null
            _statusMessage.value = null

            try {
                val summary = repository.refreshAllPlaylists { done, total, _ ->
                    _busyLabel.value = "Syncing playlists ($done/$total)..."
                }
                val (status, error) = formatBatchRefreshFeedback(summary, "playlist", "playlists")
                _statusMessage.value = status
                _errorMessage.value = error
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _errorMessage.value = "Sync failed: ${e.message ?: "unexpected error"}"
            } finally {
                _isBusy.value = false
                _busyLabel.value = null
            }
        }
    }

    private fun formatBatchRefreshFeedback(
        summary: IptvBatchRefreshSummary,
        singular: String,
        plural: String
    ): Pair<String?, String?> {
        if (summary.totalCount == 0) {
            return "No linked $plural to sync" to null
        }
        val noun = if (summary.totalCount == 1) singular else plural
        return when {
            summary.failedCount == 0 ->
                "Synced ${summary.successCount}/${summary.totalCount} $noun" to null
            summary.successCount > 0 -> {
                val preview = summary.failedNames.take(3).joinToString(", ")
                val extra = if (summary.failedNames.size > 3) " +${summary.failedNames.size - 3} more" else ""
                val okText = "Synced ${summary.successCount}/${summary.totalCount} $plural"
                okText to "$okText • ${summary.failedCount} unreachable ($preview$extra)"
            }
            else -> {
                val preview = summary.failedNames.take(2).joinToString(", ")
                val errDetail = summary.firstErrorMessage ?: "Servers unreachable"
                null to "Could not sync ${summary.failedCount} $noun ($preview): $errDetail"
            }
        }
    }

    fun togglePlaylistFavorite(playlist: IptvPlaylistEntity) {
        scope.launch {
            val newFav = !playlist.isFavorite
            repository.setPlaylistFavorite(playlist.id, newFav)
            _statusMessage.value = if (newFav) {
                "Added \"${playlist.name}\" to favorite playlists"
            } else {
                "Removed \"${playlist.name}\" from favorite playlists"
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        scope.launch {
            repository.renamePlaylist(playlistId, newName)
            _statusMessage.value = "Playlist renamed"
        }
    }

    fun updatePlaylistLink(
        playlistId: Long,
        newUrl: String,
        refreshNow: Boolean = true,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = if (refreshNow) "Updating M3U link & syncing..." else "Updating M3U link..."
            _errorMessage.value = null
            _statusMessage.value = null

            when (val result = repository.updatePlaylistLink(playlistId, newUrl, refreshNow)) {
                is IptvOperationResult.Success -> {
                    _statusMessage.value = result.message
                    onComplete?.invoke(true)
                }
                is IptvOperationResult.Failure -> {
                    _errorMessage.value = result.errorMessage
                    onComplete?.invoke(false)
                }
            }
            _isBusy.value = false
            _busyLabel.value = null
        }
    }

    fun updatePlaylistHeadersAndEpg(
        playlistId: Long,
        userAgent: String?,
        referer: String?,
        authHeader: String?,
        customHeadersRaw: String?,
        epgUrl: String?,
        refreshEpgNow: Boolean = false,
        sourceUri: String? = null
    ) {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Saving playlist configuration..."
            _errorMessage.value = null
            _statusMessage.value = null

            val existing = repository.getPlaylistById(playlistId)
            repository.updatePlaylistConfig(
                playlistId = playlistId,
                userAgent = userAgent,
                referer = referer,
                authHeader = authHeader,
                customHeadersRaw = customHeadersRaw,
                epgUrl = epgUrl
            )

            val trimmedUrl = sourceUri?.trim()?.takeIf { it.isNotEmpty() }
            val urlChanged = trimmedUrl != null &&
                existing != null &&
                !existing.sourceUri.trim().equals(trimmedUrl, ignoreCase = true)

            if (urlChanged && trimmedUrl != null) {
                _busyLabel.value = "Updating M3U link & syncing channels..."
                when (val linkResult = repository.updatePlaylistLink(playlistId, trimmedUrl, refreshNow = true)) {
                    is IptvOperationResult.Success -> _statusMessage.value = linkResult.message
                    is IptvOperationResult.Failure -> _errorMessage.value = linkResult.errorMessage
                }
            } else if (!refreshEpgNow || epgUrl.isNullOrBlank()) {
                _statusMessage.value = "Playlist settings saved"
            }

            if (refreshEpgNow && !epgUrl.isNullOrBlank()) {
                _busyLabel.value = "Refreshing XMLTV guide..."
                when (val epgResult = repository.refreshEpg(playlistId)) {
                    is IptvOperationResult.Success -> {
                        if (_errorMessage.value == null) {
                            _statusMessage.value = epgResult.message
                        }
                    }
                    is IptvOperationResult.Failure -> {
                        _errorMessage.value = epgResult.errorMessage
                    }
                }
            }

            _isBusy.value = false
            _busyLabel.value = null
        }
    }

    fun exportM3uLinksToUri(
        context: Context,
        uri: Uri,
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Exporting M3U playlist links..."
            _errorMessage.value = null
            _statusMessage.value = null

            when (val exportResult = repository.exportRemotePlaylistLinksJson()) {
                is IptvOperationResult.Failure -> {
                    _errorMessage.value = exportResult.errorMessage
                    _isBusy.value = false
                    _busyLabel.value = null
                    onComplete?.invoke(false, exportResult.errorMessage)
                }
                is IptvOperationResult.Success -> {
                    val writeRes = withContext(Dispatchers.IO) {
                        PrismBackupSerializer.writeTextToUri(context, uri, exportResult.data)
                    }
                    _isBusy.value = false
                    _busyLabel.value = null
                    writeRes.fold(
                        onSuccess = {
                            val msg = exportResult.message ?: "M3U playlist links exported"
                            _statusMessage.value = msg
                            onComplete?.invoke(true, msg)
                        },
                        onFailure = { err ->
                            val msg = "Failed to save M3U export: ${err.message ?: "storage error"}"
                            _errorMessage.value = msg
                            onComplete?.invoke(false, msg)
                        }
                    )
                }
            }
        }
    }

    fun importM3uLinksFromUri(
        context: Context,
        uri: Uri,
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Importing M3U playlist links..."
            _errorMessage.value = null
            _statusMessage.value = null

            val readRes = withContext(Dispatchers.IO) {
                PrismBackupSerializer.readTextFromUri(context, uri)
            }
            val rawText = readRes.getOrElse { err ->
                val msg = "Could not read M3U links file: ${err.message ?: "unknown error"}"
                _errorMessage.value = msg
                _isBusy.value = false
                _busyLabel.value = null
                onComplete?.invoke(false, msg)
                return@launch
            }

            val parsedLinks = PrismBackupSerializer.decodeM3uLinks(rawText).getOrElse { err ->
                val msg = err.message ?: "Invalid M3U links backup file."
                _errorMessage.value = msg
                _isBusy.value = false
                _busyLabel.value = null
                onComplete?.invoke(false, msg)
                return@launch
            }

            _busyLabel.value = "Syncing ${parsedLinks.size} M3U playlist link(s)..."
            when (val importResult = repository.importRemotePlaylistLinks(parsedLinks)) {
                is IptvOperationResult.Success -> {
                    val msg = importResult.message ?: importResult.data.toUserMessage()
                    _statusMessage.value = msg
                    _isBusy.value = false
                    _busyLabel.value = null
                    onComplete?.invoke(true, msg)
                }
                is IptvOperationResult.Failure -> {
                    _errorMessage.value = importResult.errorMessage
                    _isBusy.value = false
                    _busyLabel.value = null
                    onComplete?.invoke(false, importResult.errorMessage)
                }
            }
        }
    }

    fun deletePlaylist(playlistId: Long) {
        scope.launch {
            repository.deletePlaylist(playlistId)
            if (_selectedPlaylistId.value == playlistId) {
                _selectedPlaylistId.value = null
            }
            _statusMessage.value = "Playlist removed"
        }
    }

    fun saveAndRefreshEpg(playlistId: Long, epgUrl: String?) {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = if (epgUrl.isNullOrBlank()) "Clearing TV guide..." else "Loading XMLTV guide..."
            _errorMessage.value = null
            _statusMessage.value = null

            when (val result = repository.saveAndRefreshEpg(playlistId, epgUrl)) {
                is IptvOperationResult.Success -> _statusMessage.value = result.message
                is IptvOperationResult.Failure -> _errorMessage.value = result.errorMessage
            }
            _isBusy.value = false
            _busyLabel.value = null
        }
    }

    fun refreshEpg(playlistId: Long) {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Refreshing XMLTV guide..."
            _errorMessage.value = null
            _statusMessage.value = null

            try {
                when (val result = repository.refreshEpg(playlistId)) {
                    is IptvOperationResult.Success -> _statusMessage.value = result.message
                    is IptvOperationResult.Failure -> _errorMessage.value = result.errorMessage
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _errorMessage.value = "EPG sync failed: ${e.message ?: "unexpected error"}"
            } finally {
                _isBusy.value = false
                _busyLabel.value = null
            }
        }
    }

    /**
     * Refreshes all linked XMLTV EPG feeds independently so a single unreachable guide URL
     * never blocks or prevents other sources' TV guides from syncing.
     */
    fun refreshAllEpgFeeds() {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Syncing all XMLTV guides..."
            _errorMessage.value = null
            _statusMessage.value = null

            try {
                val summary = repository.refreshAllEpgFeeds { done, total, _ ->
                    _busyLabel.value = "Syncing TV guides ($done/$total)..."
                }
                val (status, error) = formatBatchRefreshFeedback(summary, "TV guide", "TV guides")
                _statusMessage.value = status
                _errorMessage.value = error
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _errorMessage.value = "EPG sync failed: ${e.message ?: "unexpected error"}"
            } finally {
                _isBusy.value = false
                _busyLabel.value = null
            }
        }
    }

    fun toggleFavorite(channel: IptvChannelEntity) {
        scope.launch {
            repository.toggleFavorite(channel)
        }
    }

    fun removeFavorite(streamUrl: String) {
        scope.launch {
            repository.removeFavorite(streamUrl)
        }
    }

    fun removeRecentChannel(streamUrl: String) {
        scope.launch {
            repository.removeRecentChannel(streamUrl)
        }
    }

    fun clearRecentChannels() {
        scope.launch {
            repository.clearRecentChannels()
            _statusMessage.value = "Cleared recently watched channels"
        }
    }

    /**
     * Launches playback of an IPTV channel through PrismPlay's existing Media3 player,
     * passing merged playlist + channel headers, updating the active in-player session
     * immediately, cancelling obsolete rapid-switch jobs, and recording watch history.
     */
    fun playChannel(
        channel: IptvChannelEntity,
        visibleChannels: List<IptvChannelEntity> = emptyList(),
        triggerSource: String = "iptv_screen",
        switchDirection: ChannelSwitchDirection = ChannelSwitchDirection.DIRECT
    ) {
        val playlistsById = playlists.value.associateBy { it.id }
        val queueSourceList = visibleChannels.ifEmpty {
            allChannels.value
                .filter { it.playlistId == channel.playlistId }
                .ifEmpty { listOf(channel) }
        }
        val targetIndex = queueSourceList.indexOfFirst { it.streamUrl == channel.streamUrl && it.id == channel.id }
            .takeIf { it >= 0 }
            ?: queueSourceList.indexOfFirst { it.streamUrl == channel.streamUrl }
                .takeIf { it >= 0 }
            ?: 0
        val effectiveList = if (queueSourceList.isEmpty()) listOf(channel) else queueSourceList
        val safeIndex = targetIndex.coerceIn(0, effectiveList.lastIndex)
        val channelNumber = IptvZapperLogic.resolveChannelNumber(channel, safeIndex)
        val parentPlaylistName = playlistsById[channel.playlistId]?.name ?: "Live Channels"

        // Update in-player channel metadata immediately so Channel Info Overlay and HUD reflect the new channel right away.
        _activeIptvSession.value = IptvPlayerSessionState(
            isActive = true,
            playlistId = channel.playlistId,
            playlistName = parentPlaylistName,
            channels = effectiveList,
            currentIndex = safeIndex,
            currentChannel = channel,
            isSwitching = true,
            switchingTargetName = channel.name,
            switchingTargetNumber = channelNumber,
            lastSwitchDirection = switchDirection,
            channelInfoToken = System.nanoTime()
        )

        AppLogger.info(
            category = LogCategory.STREAMING,
            component = "IptvZapper",
            message = "Channel switch requested: #$channelNumber ${channel.name} (source=$triggerSource, dir=${switchDirection.name})",
            details = "playlist=$parentPlaylistName, index=${safeIndex + 1}/${effectiveList.size}, host=${UriSanitizer.sanitizeUrl(channel.streamUrl).substringAfter("://").substringBefore("/")}"
        )

        logEpgMappingMissIfNeeded(channel)

        // Cancel any in-flight channel switch so rapid repeated switches never stack overlapping playback requests.
        channelSwitchJob?.cancel()
        channelSwitchJob = scope.launch {
            if (triggerSource == "zapper_up" || triggerSource == "zapper_down" || triggerSource == "gesture_swipe") {
                delay(90L)
            }
            val parentPlaylist = playlistsById[channel.playlistId]
                ?: repository.getPlaylistById(channel.playlistId)
            val headers = IptvRepository.buildPlaybackHeaders(parentPlaylist, channel)
            val (boundedQueue, boundedIndex) = buildBoundedQueue(
                target = channel,
                list = effectiveList,
                playlistsById = playlistsById
            )

            onLaunchPlayback(
                channel.streamUrl,
                channel.name,
                headers,
                channel.drmLicenseType,
                channel.drmLicenseKey,
                boundedQueue,
                boundedIndex,
                channel.logoUrl?.trim()?.takeIf { it.isNotEmpty() }
            )
            repository.recordWatchedChannel(channel)
        }
    }

    /**
     * Switches to the next channel in the active IPTV playlist session.
     * Returns true if a next channel exists and switch was dispatched, false at the end boundary.
     */
    fun switchChannelUp(triggerSource: String = "zapper_up"): Boolean {
        val session = _activeIptvSession.value
        if (!session.isActive || session.channels.isEmpty()) return false
        val nextIndex = IptvZapperLogic.resolveAdjacentIndex(
            currentIndex = session.currentIndex,
            size = session.channels.size,
            direction = ChannelSwitchDirection.UP,
            wrapAround = false
        )
        if (nextIndex == null) {
            AppLogger.debug(
                category = LogCategory.STREAMING,
                component = "IptvZapper",
                message = "Channel Up ignored at last channel boundary (${session.currentIndex + 1}/${session.channels.size}, source=$triggerSource)"
            )
            return false
        }
        playChannel(
            channel = session.channels[nextIndex],
            visibleChannels = session.channels,
            triggerSource = triggerSource,
            switchDirection = ChannelSwitchDirection.UP
        )
        return true
    }

    /**
     * Switches to the previous channel in the active IPTV playlist session.
     * Returns true if a previous channel exists and switch was dispatched, false at the first boundary.
     */
    fun switchChannelDown(triggerSource: String = "zapper_down"): Boolean {
        val session = _activeIptvSession.value
        if (!session.isActive || session.channels.isEmpty()) return false
        val prevIndex = IptvZapperLogic.resolveAdjacentIndex(
            currentIndex = session.currentIndex,
            size = session.channels.size,
            direction = ChannelSwitchDirection.DOWN,
            wrapAround = false
        )
        if (prevIndex == null) {
            AppLogger.debug(
                category = LogCategory.STREAMING,
                component = "IptvZapper",
                message = "Channel Down ignored at first channel boundary (1/${session.channels.size}, source=$triggerSource)"
            )
            return false
        }
        playChannel(
            channel = session.channels[prevIndex],
            visibleChannels = session.channels,
            triggerSource = triggerSource,
            switchDirection = ChannelSwitchDirection.DOWN
        )
        return true
    }

    /**
     * Switches directly to a chosen channel from the in-player Channel Browser Drawer,
     * preserving the full playlist list for subsequent Channel Up / Down zapping.
     */
    fun switchToChannel(
        channel: IptvChannelEntity,
        sourceList: List<IptvChannelEntity>? = null,
        triggerSource: String = "browser"
    ) {
        val currentSession = _activeIptvSession.value
        val fullPlaylistChannels = allChannels.value.filter { it.playlistId == channel.playlistId }
        val resolvedList = when {
            !sourceList.isNullOrEmpty() && sourceList.any { it.streamUrl == channel.streamUrl } -> sourceList
            currentSession.isActive && currentSession.channels.any { it.streamUrl == channel.streamUrl } -> currentSession.channels
            fullPlaylistChannels.isNotEmpty() -> fullPlaylistChannels
            else -> listOf(channel)
        }
        playChannel(
            channel = channel,
            visibleChannels = resolvedList,
            triggerSource = triggerSource,
            switchDirection = ChannelSwitchDirection.DIRECT
        )
    }

    /**
     * Syncs the active session when playback settles (ready/playing) or fails with an error.
     */
    fun markChannelPlaybackSettled(isSuccess: Boolean, errorSummary: String? = null) {
        val session = _activeIptvSession.value
        if (!session.isActive) return
        val wasSwitching = session.isSwitching
        if (wasSwitching) {
            _activeIptvSession.update { it.copy(isSwitching = false) }
            val ch = session.currentChannel
            val chNum = session.currentChannelNumber
            if (isSuccess) {
                AppLogger.info(
                    category = LogCategory.STREAMING,
                    component = "IptvZapper",
                    message = "Channel switch completed: #$chNum ${ch?.name.orEmpty()}"
                )
            } else if (!errorSummary.isNullOrBlank()) {
                AppLogger.warn(
                    category = LogCategory.STREAMING,
                    component = "IptvZapper",
                    message = "Channel load failed: #$chNum ${ch?.name.orEmpty()}",
                    details = errorSummary
                )
            }
        }
    }

    /**
     * Clears the active IPTV session when playing local media, standalone streams, or exiting the player.
     */
    fun clearActiveSession() {
        channelSwitchJob?.cancel()
        channelSwitchJob = null
        if (_activeIptvSession.value.isActive) {
            _activeIptvSession.value = IptvPlayerSessionState()
        }
    }

    /**
     * Triggers an on-demand XMLTV EPG refresh for the currently active IPTV playlist without
     * leaving the player. Logs failures safely without exposing credentials or URLs.
     */
    fun refreshActivePlaylistEpg() {
        val playlistId = _activeIptvSession.value.playlistId
        if (playlistId <= 0L || _isRefreshingActiveEpg.value) return
        scope.launch {
            _isRefreshingActiveEpg.value = true
            try {
                when (val result = repository.refreshEpg(playlistId)) {
                    is IptvOperationResult.Success -> {
                        AppLogger.info(
                            category = LogCategory.STREAMING,
                            component = "IptvEpg",
                            message = "In-player EPG refresh succeeded: ${result.message}"
                        )
                    }
                    is IptvOperationResult.Failure -> {
                        AppLogger.warn(
                            category = LogCategory.STREAMING,
                            component = "IptvEpg",
                            message = "In-player EPG refresh failed: ${result.errorMessage}"
                        )
                    }
                }
            } catch (e: Exception) {
                AppLogger.error(
                    category = LogCategory.STREAMING,
                    component = "IptvEpg",
                    message = "In-player EPG refresh error: ${e.message ?: "unknown"}",
                    throwable = e
                )
            } finally {
                _isRefreshingActiveEpg.value = false
            }
        }
    }

    fun logChannelBrowserInteraction(action: String, details: String = "") {
        AppLogger.debug(
            category = LogCategory.STREAMING,
            component = "IptvBrowser",
            message = action,
            details = details
        )
    }

    private fun logEpgMappingMissIfNeeded(channel: IptvChannelEntity) {
        val cache = epgByTvgId.value
        val lookup = IptvZapperLogic.resolveEpgForChannel(channel, cache)
        if (!lookup.hasMappedPrograms || lookup.nowNext.current == null) {
            val dedupeKey = "${channel.playlistId}:${channel.channelKey}:${lookup.hasMappedPrograms}"
            if (loggedEpgMissKeys.add(dedupeKey)) {
                val reason = if (cache.isEmpty()) {
                    "No XMLTV EPG guide loaded"
                } else if (!lookup.hasMappedPrograms) {
                    "No EPG mapping for tvgId='${channel.tvgId.orEmpty()}'"
                } else {
                    "No active programme scheduled at current time"
                }
                AppLogger.debug(
                    category = LogCategory.STREAMING,
                    component = "IptvEpg",
                    message = "EPG unavailable for ${channel.name}: $reason"
                )
            }
        }
    }

    fun playSavedChannel(
        streamUrl: String,
        name: String,
        playlistId: Long,
        channelKey: String,
        logoUrl: String?,
        groupTitle: String,
        tvgId: String?,
        country: String?,
        language: String?,
        drmLicenseType: String? = null,
        drmLicenseKey: String? = null
    ) {
        scope.launch {
            val cached = repository.findChannelByStreamUrl(streamUrl)
            val resolved = cached?.let {
                if (it.logoUrl.isNullOrBlank() && !logoUrl.isNullOrBlank()) {
                    it.copy(logoUrl = logoUrl)
                } else {
                    it
                }
            } ?: IptvChannelEntity(
                playlistId = playlistId,
                channelKey = channelKey,
                name = name,
                streamUrl = streamUrl,
                logoUrl = logoUrl,
                groupTitle = groupTitle,
                tvgId = tvgId,
                country = country,
                language = language,
                drmLicenseType = drmLicenseType,
                drmLicenseKey = drmLicenseKey
            )
            playChannel(resolved)
        }
    }

    private fun buildBoundedQueue(
        target: IptvChannelEntity,
        list: List<IptvChannelEntity>,
        playlistsById: Map<Long, IptvPlaylistEntity>
    ): Pair<List<MediaItemModel>, Int> {
        if (list.isEmpty()) return emptyList<MediaItemModel>() to -1
        val targetIndex = list.indexOfFirst { it.streamUrl == target.streamUrl && it.id == target.id }
            .takeIf { it >= 0 }
            ?: list.indexOfFirst { it.streamUrl == target.streamUrl }
        if (targetIndex < 0) return emptyList<MediaItemModel>() to -1

        val windowStart = (targetIndex - 40).coerceAtLeast(0)
        val windowEnd = (targetIndex + 40).coerceAtMost(list.lastIndex)
        val slice = list.subList(windowStart, windowEnd + 1)
        val models = slice.map { ch ->
            val pl = playlistsById[ch.playlistId]
            MediaItemModel(
                uri = ch.streamUrl,
                title = ch.name,
                isStream = true,
                folderName = ch.groupTitle,
                format = "IPTV",
                headers = IptvRepository.buildPlaybackHeaders(pl, ch),
                drmLicenseType = ch.drmLicenseType,
                drmLicenseKey = ch.drmLicenseKey,
                artworkUrl = ch.logoUrl?.trim()?.takeIf { it.isNotEmpty() }
            )
        }
        return models to (targetIndex - windowStart)
    }

    fun mergePlaylists(targetPlaylistId: Long, sourcePlaylistIds: List<Long>, onComplete: ((Boolean, String?) -> Unit)? = null) {
        scope.launch {
            _isBusy.value = true
            _busyLabel.value = "Merging playlists and deduplicating channels..."
            val result = repository.mergePlaylistsAndDeduplicate(targetPlaylistId, sourcePlaylistIds)
            _isBusy.value = false
            _busyLabel.value = null
            when (result) {
                is IptvOperationResult.Success -> {
                    _statusMessage.value = result.message
                    onComplete?.invoke(true, result.message)
                }
                is IptvOperationResult.Failure -> {
                    _errorMessage.value = result.errorMessage
                    onComplete?.invoke(false, result.errorMessage)
                }
            }
        }
    }
}
