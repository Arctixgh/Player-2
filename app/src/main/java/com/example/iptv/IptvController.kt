package com.example.iptv

import android.content.Context
import android.net.Uri
import com.example.data.backup.PrismBackupSerializer
import com.example.data.model.IptvChannelEntity
import com.example.data.model.IptvEpgProgramEntity
import com.example.data.model.IptvFavoriteEntity
import com.example.data.model.IptvPlaylistEntity
import com.example.data.model.IptvRecentChannelEntity
import com.example.data.model.MediaItemModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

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
        queueIndex: Int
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

    val epgByTvgId: StateFlow<Map<String, List<IptvEpgProgramEntity>>> = repository
        .getUpcomingEpgPrograms(System.currentTimeMillis() - 3L * 60L * 60L * 1000L)
        .map { list ->
            withContext(Dispatchers.Default) {
                list.groupBy { it.channelTvgId.trim().lowercase(Locale.US) }
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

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

            when (val result = repository.refreshPlaylist(playlistId)) {
                is IptvOperationResult.Success -> _statusMessage.value = result.message
                is IptvOperationResult.Failure -> _errorMessage.value = result.errorMessage
            }
            _isBusy.value = false
            _busyLabel.value = null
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

            when (val result = repository.refreshEpg(playlistId)) {
                is IptvOperationResult.Success -> _statusMessage.value = result.message
                is IptvOperationResult.Failure -> _errorMessage.value = result.errorMessage
            }
            _isBusy.value = false
            _busyLabel.value = null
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
     * passing merged playlist + channel headers and recording watch history.
     */
    fun playChannel(
        channel: IptvChannelEntity,
        visibleChannels: List<IptvChannelEntity> = emptyList()
    ) {
        scope.launch {
            repository.recordWatchedChannel(channel)
            val playlistsById = playlists.value.associateBy { it.id }
            val parentPlaylist = playlistsById[channel.playlistId]
                ?: repository.getPlaylistById(channel.playlistId)
            val headers = IptvRepository.buildPlaybackHeaders(parentPlaylist, channel)
            val queueSourceList = visibleChannels.ifEmpty {
                allChannels.value
                    .filter { it.playlistId == channel.playlistId }
                    .ifEmpty { listOf(channel) }
            }
            val (boundedQueue, boundedIndex) = buildBoundedQueue(
                target = channel,
                list = queueSourceList,
                playlistsById = playlistsById
            )

            onLaunchPlayback(
                channel.streamUrl,
                channel.name,
                headers,
                channel.drmLicenseType,
                channel.drmLicenseKey,
                boundedQueue,
                boundedIndex
            )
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
            val resolved = cached ?: IptvChannelEntity(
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
                drmLicenseKey = ch.drmLicenseKey
            )
        }
        return models to (targetIndex - windowStart)
    }
}
