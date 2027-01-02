package com.prismplay.data.repository

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.prismplay.data.backup.CustomPlaylistBackup
import com.prismplay.data.backup.CustomPlaylistItemBackup
import com.prismplay.data.backup.FavoriteVideoBackup
import com.prismplay.data.backup.IptvChannelBackup
import com.prismplay.data.backup.IptvFavoriteBackup
import com.prismplay.data.backup.IptvRecentChannelBackup
import com.prismplay.data.backup.LibraryBackupImportSummary
import com.prismplay.data.backup.LocalIptvPlaylistBackup
import com.prismplay.data.backup.M3uPlaylistLinkBackup
import com.prismplay.data.backup.PrismLibraryBackup
import com.prismplay.data.backup.StreamBookmarkBackup
import com.prismplay.data.backup.WatchHistoryBackup
import com.prismplay.data.local.ApexPlayerDatabase
import com.prismplay.data.local.IptvDao
import com.prismplay.data.model.FavoriteVideoEntity
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.data.model.IptvSourceType
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.PlaylistEntity
import com.prismplay.data.model.PlaylistItemEntity
import com.prismplay.data.model.StreamBookmarkEntity
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.iptv.IptvM3uParser
import com.prismplay.iptv.IptvOperationResult
import com.prismplay.iptv.IptvRepository
import com.prismplay.ui.theme.AppThemeMode
import com.prismplay.ui.theme.PrismColorTheme
import com.prismplay.data.preferences.NavigationPosition
import com.prismplay.data.preferences.NavigationStyle
import com.prismplay.data.preferences.PlayerPreferences
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.StreamBufferMode
import com.prismplay.data.preferences.StreamingQualityLimit
import com.prismplay.data.preferences.SwipeScreenStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class PlayerRepository(
    private val context: Context,
    private val database: ApexPlayerDatabase = ApexPlayerDatabase.getDatabase(context),
    val preferences: PlayerPreferences = PlayerPreferences(context)
) {
    val history: Flow<List<WatchHistoryEntity>> = database.watchHistoryDao().getAllHistory()
    val continueWatching: Flow<List<WatchHistoryEntity>> = database.watchHistoryDao().getContinueWatching()
    val bookmarks: Flow<List<StreamBookmarkEntity>> = database.streamBookmarkDao().getAllBookmarks()
    val favorites: Flow<List<FavoriteVideoEntity>> = database.favoriteVideoDao().getAllFavorites()
    val playlists: Flow<List<PlaylistEntity>> = database.playlistDao().getAllPlaylists()
    val settings: Flow<PlayerSettings> = preferences.settings

    suspend fun recordProgress(
        uri: String,
        title: String,
        durationMs: Long,
        positionMs: Long,
        isStream: Boolean,
        allowResetToZero: Boolean = false
    ) {
        if (!allowResetToZero && durationMs <= 0 && positionMs <= 0) return
        val cleanUri = uri.trim()
        if (cleanUri.isEmpty()) return
        val existing = database.watchHistoryDao().getByUri(cleanUri)
        val effectiveDuration = maxOf(durationMs, existing?.durationMs ?: 0L)
        val (persistedPositionMs, isCompleted) = com.prismplay.player.PlaybackResumePolicy.resolvePersistedPosition(
            incomingPositionMs = positionMs,
            incomingDurationMs = effectiveDuration,
            existingLastPositionMs = existing?.lastPositionMs,
            existingCompleted = existing?.isCompleted ?: false,
            allowResetToZero = allowResetToZero
        )
        val entity = WatchHistoryEntity(
            uri = cleanUri,
            title = title.ifBlank { existing?.title ?: "Media" },
            durationMs = effectiveDuration,
            lastPositionMs = persistedPositionMs,
            updatedAt = System.currentTimeMillis(),
            isCompleted = isCompleted,
            isStream = isStream
        )
        database.watchHistoryDao().upsert(entity)
    }

    suspend fun recordStreamOpened(
        uri: String,
        title: String
    ) {
        val cleanUri = uri.trim()
        if (cleanUri.isEmpty()) return
        val existing = database.watchHistoryDao().getByUri(cleanUri)
        val resolvedTitle = title.trim().ifBlank {
            existing?.title?.takeIf { it.isNotBlank() } ?: "Network Stream"
        }
        val entity = WatchHistoryEntity(
            uri = cleanUri,
            title = resolvedTitle,
            durationMs = existing?.durationMs ?: 0L,
            lastPositionMs = existing?.lastPositionMs ?: 0L,
            updatedAt = System.currentTimeMillis(),
            isCompleted = existing?.isCompleted ?: false,
            isStream = true
        )
        database.watchHistoryDao().upsert(entity)
    }

    suspend fun getResumePosition(uri: String): Long {
        return database.watchHistoryDao().getByUri(uri)?.lastPositionMs ?: 0L
    }

    suspend fun getHistoryEntry(uri: String): WatchHistoryEntity? {
        return database.watchHistoryDao().getByUri(uri)
    }

    suspend fun dismissFromContinueWatching(uri: String) {
        database.watchHistoryDao().dismissFromContinueWatching(uri)
    }

    suspend fun clearContinueWatching() {
        database.watchHistoryDao().clearContinueWatching()
    }

    suspend fun deleteHistory(uri: String) {
        database.watchHistoryDao().deleteByUri(uri)
    }

    suspend fun clearHistory() {
        database.watchHistoryDao().clearAll()
    }

    suspend fun toggleFavorite(
        uri: String,
        title: String,
        durationMs: Long = 0L,
        resolution: String? = null,
        isStream: Boolean = false
    ) {
        val exists = database.favoriteVideoDao().isFavorite(uri)
        if (exists) {
            database.favoriteVideoDao().deleteByUri(uri)
        } else {
            database.favoriteVideoDao().insert(
                FavoriteVideoEntity(
                    uri = uri,
                    title = title,
                    durationMs = durationMs,
                    resolution = resolution,
                    isStream = isStream
                )
            )
        }
    }

    suspend fun removeFavorite(uri: String) {
        database.favoriteVideoDao().deleteByUri(uri)
    }

    suspend fun addBookmark(
        url: String,
        title: String,
        format: String = "AUTO",
        userAgent: String? = null,
        referer: String? = null,
        authHeader: String? = null
    ) {
        database.streamBookmarkDao().insert(
            StreamBookmarkEntity(
                url = url,
                title = title,
                format = format,
                userAgent = userAgent,
                referer = referer,
                authHeader = authHeader
            )
        )
    }

    suspend fun removeBookmarkById(id: Long) {
        database.streamBookmarkDao().deleteById(id)
    }

    suspend fun createPlaylist(name: String): Long {
        return database.playlistDao().createPlaylist(PlaylistEntity(name = name))
    }

    suspend fun deletePlaylist(playlistId: Long) {
        database.playlistDao().clearPlaylistItems(playlistId)
        database.playlistDao().deletePlaylist(playlistId)
    }

    fun getPlaylistItems(playlistId: Long): Flow<List<PlaylistItemEntity>> {
        return database.playlistDao().getItemsForPlaylist(playlistId)
    }

    suspend fun addToPlaylist(playlistId: Long, uri: String, title: String, durationMs: Long) {
        database.playlistDao().insertItem(
            PlaylistItemEntity(
                playlistId = playlistId,
                uri = uri,
                title = title,
                durationMs = durationMs
            )
        )
    }

    suspend fun removePlaylistItem(itemId: Long) {
        database.playlistDao().deleteItem(itemId)
    }

    suspend fun cleanupDeletedMediaRecords(uris: Collection<String>) {
        if (uris.isEmpty()) return
        val distinctUris = uris.distinct()
        distinctUris.forEach { uri ->
            database.watchHistoryDao().deleteByUri(uri)
            database.favoriteVideoDao().deleteByUri(uri)
        }
        distinctUris.chunked(500).forEach { chunk ->
            database.playlistDao().deleteItemsByUris(chunk)
        }
    }

    /**
     * Collects a complete snapshot of user-authored Room data across IPTV playlists,
     * local IPTV channel caches, IPTV favorites/recents, custom playlists, stream bookmarks,
     * favorite videos, and watch history for portable JSON backup export.
     */
    suspend fun exportLibraryBackup(
        iptvDao: IptvDao = database.iptvDao()
    ): PrismLibraryBackup = withContext(Dispatchers.IO) {
        val allIptvPlaylists = iptvDao.getAllPlaylistsOnce()
        val playlistUriById = allIptvPlaylists.associate { it.id to it.sourceUri.trim() }

        val remotePlaylists = allIptvPlaylists
            .filter { it.sourceType == IptvSourceType.REMOTE_URL && IptvM3uParser.isSafeHttpUrl(it.sourceUri.trim()) }
            .map { pl ->
                M3uPlaylistLinkBackup(
                    name = pl.name,
                    url = pl.sourceUri.trim(),
                    epgUrl = pl.epgUrl,
                    userAgent = pl.userAgent,
                    referer = pl.referer,
                    authHeader = pl.authHeader,
                    customHeadersRaw = pl.customHeadersRaw,
                    isFavorite = pl.isFavorite
                )
            }

        val localIptvPlaylists = allIptvPlaylists
            .filter { it.sourceType == IptvSourceType.LOCAL_FILE }
            .map { pl ->
                val channels = iptvDao.getChannelsForPlaylistOnce(pl.id).map { ch ->
                    IptvChannelBackup(
                        channelKey = ch.channelKey,
                        name = ch.name,
                        streamUrl = ch.streamUrl,
                        logoUrl = ch.logoUrl,
                        groupTitle = ch.groupTitle,
                        tvgId = ch.tvgId,
                        tvgName = ch.tvgName,
                        country = ch.country,
                        language = ch.language,
                        vlcUserAgent = ch.vlcUserAgent,
                        vlcReferer = ch.vlcReferer,
                        vlcOrigin = ch.vlcOrigin,
                        drmLicenseType = ch.drmLicenseType,
                        drmLicenseKey = ch.drmLicenseKey,
                        orderIndex = ch.orderIndex
                    )
                }
                LocalIptvPlaylistBackup(
                    name = pl.name,
                    sourceUri = pl.sourceUri,
                    epgUrl = pl.epgUrl,
                    userAgent = pl.userAgent,
                    referer = pl.referer,
                    authHeader = pl.authHeader,
                    customHeadersRaw = pl.customHeadersRaw,
                    isFavorite = pl.isFavorite,
                    createdAt = pl.createdAt,
                    channels = channels
                )
            }

        val iptvFavorites = iptvDao.getAllFavoritesOnce().map { fav ->
            IptvFavoriteBackup(
                streamUrl = fav.streamUrl,
                channelKey = fav.channelKey,
                name = fav.name,
                playlistSourceUri = playlistUriById[fav.playlistId]?.takeIf { it.isNotEmpty() },
                logoUrl = fav.logoUrl,
                groupTitle = fav.groupTitle,
                tvgId = fav.tvgId,
                country = fav.country,
                language = fav.language,
                drmLicenseType = fav.drmLicenseType,
                drmLicenseKey = fav.drmLicenseKey,
                addedAt = fav.addedAt
            )
        }

        val iptvRecents = iptvDao.getAllRecentChannelsOnce().map { rec ->
            IptvRecentChannelBackup(
                streamUrl = rec.streamUrl,
                channelKey = rec.channelKey,
                name = rec.name,
                playlistSourceUri = playlistUriById[rec.playlistId]?.takeIf { it.isNotEmpty() },
                logoUrl = rec.logoUrl,
                groupTitle = rec.groupTitle,
                tvgId = rec.tvgId,
                country = rec.country,
                language = rec.language,
                drmLicenseType = rec.drmLicenseType,
                drmLicenseKey = rec.drmLicenseKey,
                watchedAt = rec.watchedAt
            )
        }

        val customPlaylists = database.playlistDao().getAllPlaylistsOnce().map { pl ->
            val items = database.playlistDao().getItemsForPlaylistOnce(pl.id).map { item ->
                CustomPlaylistItemBackup(
                    uri = item.uri,
                    title = item.title,
                    durationMs = item.durationMs,
                    orderIndex = item.orderIndex
                )
            }
            CustomPlaylistBackup(
                name = pl.name,
                createdAt = pl.createdAt,
                items = items
            )
        }

        val bookmarks = database.streamBookmarkDao().getAllBookmarksOnce().map { bm ->
            StreamBookmarkBackup(
                url = bm.url,
                title = bm.title,
                format = bm.format,
                userAgent = bm.userAgent,
                referer = bm.referer,
                authHeader = bm.authHeader,
                createdAt = bm.createdAt
            )
        }

        val favoriteVideos = database.favoriteVideoDao().getAllFavoritesOnce().map { fv ->
            FavoriteVideoBackup(
                uri = fv.uri,
                title = fv.title,
                durationMs = fv.durationMs,
                resolution = fv.resolution,
                isStream = fv.isStream,
                addedAt = fv.addedAt
            )
        }

        val watchHistory = database.watchHistoryDao().getAllHistoryOnce().map { h ->
            WatchHistoryBackup(
                uri = h.uri,
                title = h.title,
                durationMs = h.durationMs,
                lastPositionMs = h.lastPositionMs,
                updatedAt = h.updatedAt,
                isCompleted = h.isCompleted,
                mimeType = h.mimeType,
                thumbnailUri = h.thumbnailUri,
                isStream = h.isStream
            )
        }

        PrismLibraryBackup(
            remotePlaylists = remotePlaylists,
            localIptvPlaylists = localIptvPlaylists,
            iptvFavorites = iptvFavorites,
            iptvRecentChannels = iptvRecents,
            customPlaylists = customPlaylists,
            streamBookmarks = bookmarks,
            favoriteVideos = favoriteVideos,
            watchHistory = watchHistory
        )
    }

    /**
     * Merges a decoded [PrismLibraryBackup] into Room idempotently without losing
     * existing data or duplicating playlist items.
     */
    suspend fun importLibraryBackup(
        backup: PrismLibraryBackup,
        iptvRepository: IptvRepository,
        iptvDao: IptvDao = database.iptvDao()
    ): LibraryBackupImportSummary = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var remoteSyncedCount = 0
        var remoteSavedOfflineCount = 0
        var remoteSkippedInvalidCount = 0

        if (backup.remotePlaylists.isNotEmpty()) {
            when (val res = iptvRepository.importRemotePlaylistLinks(backup.remotePlaylists)) {
                is IptvOperationResult.Success -> {
                    remoteSyncedCount = res.data.syncedCount
                    remoteSavedOfflineCount = res.data.savedOfflineCount
                    remoteSkippedInvalidCount = res.data.skippedInvalidCount
                }
                is IptvOperationResult.Failure -> {
                    remoteSkippedInvalidCount = backup.remotePlaylists.size
                }
            }
        }

        var localPlaylistsImported = 0
        var localChannelsImported = 0
        val existingIptv = iptvDao.getAllPlaylistsOnce().toMutableList()
        for (localPl in backup.localIptvPlaylists) {
            val match = existingIptv.firstOrNull { pl ->
                pl.sourceType == IptvSourceType.LOCAL_FILE && (
                    (localPl.sourceUri.isNotBlank() && pl.sourceUri.trim().equals(localPl.sourceUri.trim(), ignoreCase = true)) ||
                        pl.name.trim().equals(localPl.name.trim(), ignoreCase = true)
                    )
            }
            val playlistId = if (match != null) {
                iptvDao.renamePlaylist(match.id, localPl.name)
                iptvDao.updatePlaylistConfig(
                    playlistId = match.id,
                    userAgent = localPl.userAgent,
                    referer = localPl.referer,
                    authHeader = localPl.authHeader,
                    customHeadersRaw = localPl.customHeadersRaw,
                    epgUrl = localPl.epgUrl
                )
                if (localPl.isFavorite) {
                    iptvDao.setPlaylistFavorite(match.id, true)
                }
                match.id
            } else {
                val inserted = IptvPlaylistEntity(
                    name = localPl.name,
                    sourceType = IptvSourceType.LOCAL_FILE,
                    sourceUri = localPl.sourceUri,
                    userAgent = localPl.userAgent,
                    referer = localPl.referer,
                    authHeader = localPl.authHeader,
                    customHeadersRaw = localPl.customHeadersRaw,
                    epgUrl = localPl.epgUrl,
                    channelCount = localPl.channels.size,
                    isFavorite = localPl.isFavorite,
                    lastRefreshedAt = if (localPl.channels.isNotEmpty()) now else 0L,
                    createdAt = if (localPl.createdAt > 0L) localPl.createdAt else now
                )
                val newId = iptvDao.insertPlaylist(inserted)
                existingIptv.add(inserted.copy(id = newId))
                newId
            }

            if (localPl.channels.isNotEmpty()) {
                val entities = localPl.channels.mapIndexed { idx, ch ->
                    IptvChannelEntity(
                        playlistId = playlistId,
                        channelKey = ch.channelKey.ifBlank { ch.streamUrl },
                        name = ch.name.ifBlank { ch.streamUrl },
                        streamUrl = ch.streamUrl,
                        logoUrl = ch.logoUrl,
                        groupTitle = ch.groupTitle.ifBlank { "Uncategorized" },
                        tvgId = ch.tvgId,
                        tvgName = ch.tvgName,
                        country = ch.country,
                        language = ch.language,
                        vlcUserAgent = ch.vlcUserAgent,
                        vlcReferer = ch.vlcReferer,
                        vlcOrigin = ch.vlcOrigin,
                        drmLicenseType = ch.drmLicenseType,
                        drmLicenseKey = ch.drmLicenseKey,
                        orderIndex = if (ch.orderIndex >= 0) ch.orderIndex else idx
                    )
                }
                iptvDao.replaceChannelsForPlaylist(playlistId, entities)
                iptvDao.markPlaylistRefreshed(playlistId, entities.size, now)
                localChannelsImported += entities.size
            }
            localPlaylistsImported++
        }

        val playlistIdBySourceUri = iptvDao.getAllPlaylistsOnce()
            .filter { it.sourceUri.isNotBlank() }
            .associate { it.sourceUri.trim().lowercase() to it.id }

        var iptvFavoritesImported = 0
        for (fav in backup.iptvFavorites) {
            if (fav.streamUrl.isBlank()) continue
            val resolvedPlaylistId = fav.playlistSourceUri?.trim()?.lowercase()?.let { playlistIdBySourceUri[it] } ?: 0L
            iptvDao.upsertFavorite(
                IptvFavoriteEntity(
                    streamUrl = fav.streamUrl,
                    channelKey = fav.channelKey.ifBlank { fav.streamUrl },
                    playlistId = resolvedPlaylistId,
                    name = fav.name.ifBlank { fav.streamUrl },
                    logoUrl = fav.logoUrl,
                    groupTitle = fav.groupTitle.ifBlank { "Uncategorized" },
                    tvgId = fav.tvgId,
                    country = fav.country,
                    language = fav.language,
                    drmLicenseType = fav.drmLicenseType,
                    drmLicenseKey = fav.drmLicenseKey,
                    addedAt = if (fav.addedAt > 0L) fav.addedAt else now
                )
            )
            iptvFavoritesImported++
        }

        var iptvRecentsImported = 0
        for (rec in backup.iptvRecentChannels) {
            if (rec.streamUrl.isBlank()) continue
            val resolvedPlaylistId = rec.playlistSourceUri?.trim()?.lowercase()?.let { playlistIdBySourceUri[it] } ?: 0L
            iptvDao.upsertRecentChannel(
                IptvRecentChannelEntity(
                    streamUrl = rec.streamUrl,
                    channelKey = rec.channelKey.ifBlank { rec.streamUrl },
                    playlistId = resolvedPlaylistId,
                    name = rec.name.ifBlank { rec.streamUrl },
                    logoUrl = rec.logoUrl,
                    groupTitle = rec.groupTitle.ifBlank { "Uncategorized" },
                    tvgId = rec.tvgId,
                    country = rec.country,
                    language = rec.language,
                    drmLicenseType = rec.drmLicenseType,
                    drmLicenseKey = rec.drmLicenseKey,
                    watchedAt = if (rec.watchedAt > 0L) rec.watchedAt else now
                )
            )
            iptvRecentsImported++
        }

        var customPlaylistsImported = 0
        var customPlaylistItemsImported = 0
        val playlistDao = database.playlistDao()
        val existingCustomByName = playlistDao.getAllPlaylistsOnce()
            .associateBy { it.name.trim().lowercase() }
            .toMutableMap()

        for (pl in backup.customPlaylists) {
            val key = pl.name.trim().lowercase()
            if (key.isEmpty()) continue
            val existing = existingCustomByName[key]
            val playlistId = if (existing != null) {
                existing.id
            } else {
                val entity = PlaylistEntity(
                    name = pl.name.trim(),
                    createdAt = if (pl.createdAt > 0L) pl.createdAt else now
                )
                val newId = playlistDao.createPlaylist(entity)
                existingCustomByName[key] = entity.copy(id = newId)
                newId
            }
            val existingItems = playlistDao.getItemsForPlaylistOnce(playlistId)
            val existingUris = existingItems.map { it.uri }.toMutableSet()
            var nextOrder = (existingItems.maxOfOrNull { it.orderIndex } ?: -1) + 1
            for (item in pl.items.sortedBy { it.orderIndex }) {
                if (item.uri.isBlank() || item.uri in existingUris) continue
                playlistDao.insertItem(
                    PlaylistItemEntity(
                        playlistId = playlistId,
                        uri = item.uri,
                        title = item.title.ifBlank { item.uri },
                        durationMs = item.durationMs.coerceAtLeast(0L),
                        orderIndex = if (existingItems.isEmpty()) item.orderIndex else nextOrder++
                    )
                )
                existingUris.add(item.uri)
                customPlaylistItemsImported++
            }
            customPlaylistsImported++
        }

        var bookmarksImported = 0
        val bookmarkDao = database.streamBookmarkDao()
        for (bm in backup.streamBookmarks) {
            if (bm.url.isBlank()) continue
            bookmarkDao.insert(
                StreamBookmarkEntity(
                    url = bm.url,
                    title = bm.title.ifBlank { bm.url },
                    format = bm.format.ifBlank { "AUTO" },
                    userAgent = bm.userAgent,
                    referer = bm.referer,
                    authHeader = bm.authHeader,
                    createdAt = if (bm.createdAt > 0L) bm.createdAt else now
                )
            )
            bookmarksImported++
        }

        var favoritesImported = 0
        val favVideoDao = database.favoriteVideoDao()
        for (fv in backup.favoriteVideos) {
            if (fv.uri.isBlank()) continue
            favVideoDao.insert(
                FavoriteVideoEntity(
                    uri = fv.uri,
                    title = fv.title.ifBlank { fv.uri },
                    durationMs = fv.durationMs.coerceAtLeast(0L),
                    resolution = fv.resolution,
                    isStream = fv.isStream,
                    addedAt = if (fv.addedAt > 0L) fv.addedAt else now
                )
            )
            favoritesImported++
        }

        var historyImported = 0
        val historyDao = database.watchHistoryDao()
        for (h in backup.watchHistory) {
            if (h.uri.isBlank()) continue
            val existing = historyDao.getByUri(h.uri)
            if (existing == null || h.updatedAt >= existing.updatedAt) {
                historyDao.upsert(
                    WatchHistoryEntity(
                        id = existing?.id ?: 0L,
                        uri = h.uri,
                        title = h.title.ifBlank { existing?.title ?: "Media" },
                        durationMs = maxOf(h.durationMs, existing?.durationMs ?: 0L),
                        lastPositionMs = h.lastPositionMs.coerceAtLeast(0L),
                        updatedAt = if (h.updatedAt > 0L) h.updatedAt else now,
                        isCompleted = h.isCompleted,
                        mimeType = h.mimeType ?: existing?.mimeType,
                        thumbnailUri = h.thumbnailUri ?: existing?.thumbnailUri,
                        isStream = h.isStream
                    )
                )
                historyImported++
            }
        }

        LibraryBackupImportSummary(
            remoteSyncedCount = remoteSyncedCount,
            remoteSavedOfflineCount = remoteSavedOfflineCount,
            remoteSkippedInvalidCount = remoteSkippedInvalidCount,
            localPlaylistsImported = localPlaylistsImported,
            localChannelsImported = localChannelsImported,
            iptvFavoritesImported = iptvFavoritesImported,
            iptvRecentsImported = iptvRecentsImported,
            customPlaylistsImported = customPlaylistsImported,
            customPlaylistItemsImported = customPlaylistItemsImported,
            bookmarksImported = bookmarksImported,
            favoritesImported = favoritesImported,
            historyImported = historyImported
        )
    }

    // Setting delegates
    suspend fun setSpeed(speed: Float) = preferences.updateDefaultSpeed(speed)
    suspend fun setTempSpeed(speed: Float) = preferences.updateTemporarySpeed(speed)
    suspend fun setSeekDuration(seconds: Int) = preferences.updateSeekDuration(seconds)
    suspend fun setBrightnessGesture(enabled: Boolean) = preferences.updateGestureBrightness(enabled)
    suspend fun setVolumeGesture(enabled: Boolean) = preferences.updateGestureVolume(enabled)
    suspend fun setSeekGesture(enabled: Boolean) = preferences.updateGestureSeek(enabled)
    suspend fun setKeepAwake(enabled: Boolean) = preferences.updateKeepAwake(enabled)
    suspend fun setResumePlayback(enabled: Boolean) = preferences.updateResumePlayback(enabled)
    suspend fun setControlsTimeout(sec: Int) = preferences.updateControlsTimeout(sec)
    suspend fun setAspectRatio(ratio: String) = preferences.updateAspectRatio(ratio)
    suspend fun setVideoUnderNotch(enabled: Boolean) = preferences.updateVideoUnderNotch(enabled)
    suspend fun setSubtitleFontSize(size: Int) = preferences.updateSubtitleFontSize(size)
    suspend fun setSubtitleTextColor(color: String) = preferences.updateSubtitleTextColor(color)
    suspend fun setSubtitleBackgroundColor(bgColor: String) = preferences.updateSubtitleBackgroundColor(bgColor)
    suspend fun setSubtitlePosition(pos: String) = preferences.updateSubtitlePosition(pos)
    suspend fun setSubtitleEdgeType(edge: String) = preferences.updateSubtitleEdgeType(edge)
    suspend fun setSubtitleFont(fontId: String) = preferences.updateSubtitleFont(fontId)
    suspend fun setSubtitleFontWeight(weightMode: String) = preferences.updateSubtitleFontWeight(weightMode)
    suspend fun setSubtitleBackgroundOpacity(opacityPercent: Int) = preferences.updateSubtitleBackgroundOpacity(opacityPercent)
    suspend fun resetMainSubtitleDefaults() = preferences.resetMainSubtitleDefaults()
    suspend fun setPipSubtitleFont(fontId: String) = preferences.updatePipSubtitleFont(fontId)
    suspend fun setPipSubtitleFontSize(sizeSp: Int) = preferences.updatePipSubtitleFontSize(sizeSp)
    suspend fun setPipSubtitleTextColor(color: String) = preferences.updatePipSubtitleTextColor(color)
    suspend fun setPipSubtitleBackgroundColor(bgColor: String) = preferences.updatePipSubtitleBackgroundColor(bgColor)
    suspend fun setPipSubtitleBackgroundOpacity(opacityPercent: Int) = preferences.updatePipSubtitleBackgroundOpacity(opacityPercent)
    suspend fun setPipSubtitleEdgeType(edge: String) = preferences.updatePipSubtitleEdgeType(edge)
    suspend fun setPipSubtitlePosition(pos: String) = preferences.updatePipSubtitlePosition(pos)
    suspend fun setPipSubtitleFontWeight(weightMode: String) = preferences.updatePipSubtitleFontWeight(weightMode)
    suspend fun resetPipSubtitleDefaults() = preferences.resetPipSubtitleDefaults()
    suspend fun setThemeMode(mode: AppThemeMode) = preferences.updateThemeMode(mode)
    suspend fun setColorTheme(theme: PrismColorTheme) = preferences.updateColorTheme(theme)
    suspend fun setStreamBufferMode(mode: StreamBufferMode) = preferences.updateStreamBufferMode(mode)
    suspend fun setStreamingQualityLimit(limit: StreamingQualityLimit) = preferences.updateStreamingQualityLimit(limit)
    suspend fun setEnableScrubThumbnails(enabled: Boolean) = preferences.updateEnableScrubThumbnails(enabled)

    // Navigation setting delegates
    suspend fun setNavStyle(style: NavigationStyle) = preferences.updateNavStyle(style)
    suspend fun setSwipeScreenStyle(style: SwipeScreenStyle) = preferences.updateSwipeScreenStyle(style)
    suspend fun setNavPosition(position: NavigationPosition) = preferences.updateNavPosition(position)
    suspend fun setNavCompactMode(compact: Boolean) = preferences.updateNavCompactMode(compact)
    suspend fun setNavShowLabels(showLabels: Boolean) = preferences.updateNavShowLabels(showLabels)
    suspend fun setNavOrder(order: List<String>) = preferences.updateNavOrder(order)
    suspend fun setNavHiddenItems(hidden: Set<String>) = preferences.updateNavHiddenItems(hidden)
    suspend fun setEqualizerConfig(
        enabled: Boolean,
        presetId: String,
        bandLevelsDb: List<Float>,
        customBandLevelsDb: List<Float>,
        bassBoostPercent: Int
    ) = preferences.updateEqualizerConfig(
        enabled = enabled,
        presetId = presetId,
        bandLevelsDb = bandLevelsDb,
        customBandLevelsDb = customBandLevelsDb,
        bassBoostPercent = bassBoostPercent
    )
    suspend fun applyImportedSettings(imported: PlayerSettings) = preferences.applySettings(imported)

    // Advanced Player Customization delegates
    suspend fun setStatsVisibleFields(fields: Set<String>) = preferences.updateStatsVisibleFields(fields)
    suspend fun setStatsOverlayCompact(compact: Boolean) = preferences.updateStatsOverlayCompact(compact)
    suspend fun setVideoEnhancement(config: com.prismplay.player.VideoEnhancementConfig) = preferences.updateVideoEnhancement(config)
    suspend fun setRememberVideoAdjustments(remember: Boolean) = preferences.updateRememberVideoAdjustments(remember)
    suspend fun setLockUnlockMode(mode: com.prismplay.player.LockUnlockMode) = preferences.updateLockUnlockMode(mode)
    suspend fun setLockRequireConfirmation(requireConfirmation: Boolean) = preferences.updateLockRequireConfirmation(requireConfirmation)
    suspend fun setLockAllowedControls(allowed: Set<String>) = preferences.updateLockAllowedControls(allowed)
    suspend fun setHudPreset(preset: com.prismplay.player.HudPreset) = preferences.updateHudPreset(preset)
    suspend fun setHudDockOrder(order: List<String>) = preferences.updateHudDockOrder(order)
    suspend fun setHudHiddenControls(hidden: Set<String>) = preferences.updateHudHiddenControls(hidden)
    suspend fun setHudVisibleOptionalDockControls(visible: Set<String>) = preferences.updateHudVisibleOptionalDockControls(visible)
    suspend fun setQuickMenuHiddenControls(hidden: Set<String>) = preferences.updateQuickMenuHiddenControls(hidden)
    suspend fun setGestureActionMap(map: Map<String, String>) = preferences.updateGestureActionMap(map)
    suspend fun setGestureSensitivity(sensitivity: Float) = preferences.updateGestureSensitivity(sensitivity)
    suspend fun setGesturePinchZoom(enabled: Boolean) = preferences.updateGesturePinchZoom(enabled)
    suspend fun setGestureLongPress(enabled: Boolean) = preferences.updateGestureLongPress(enabled)
    suspend fun setGestureDoubleTap(enabled: Boolean) = preferences.updateGestureDoubleTap(enabled)
    suspend fun setDefaultAudioTrackMode(mode: com.prismplay.player.DefaultAudioTrackMode) = preferences.updateDefaultAudioTrackMode(mode)
    suspend fun setPreferredAudioLanguage(lang: String) = preferences.updatePreferredAudioLanguage(lang)
    suspend fun setLastSelectedAudioLanguage(lang: String) = preferences.updateLastSelectedAudioLanguage(lang)
    suspend fun setDefaultSubtitlesEnabled(enabled: Boolean) = preferences.updateDefaultSubtitlesEnabled(enabled)
    suspend fun setPreferredSubtitleLanguage(lang: String) = preferences.updatePreferredSubtitleLanguage(lang)
    suspend fun setDefaultSubtitleDelayMs(delayMs: Long) = preferences.updateDefaultSubtitleDelayMs(delayMs)
    suspend fun setDefaultPlayerBrightness(brightnessFraction: Float) = preferences.updateDefaultPlayerBrightness(brightnessFraction)
    suspend fun setPreferredZoomMode(mode: com.prismplay.player.PreferredZoomMode) = preferences.updatePreferredZoomMode(mode)
    suspend fun setLastVideoZoomScale(scale: Float) = preferences.updateLastVideoZoomScale(scale)
    suspend fun setDefaultOrientationMode(mode: com.prismplay.player.DefaultOrientationMode) = preferences.updateDefaultOrientationMode(mode)
    suspend fun setAutoResumeOnReopen(enabled: Boolean) = preferences.updateAutoResumeOnReopen(enabled)
    suspend fun setAutoPlayNextEnabled(enabled: Boolean) = preferences.updateAutoPlayNextEnabled(enabled)
    suspend fun setDecoderPreference(pref: com.prismplay.player.DecoderPreference) = preferences.updateDecoderPreference(pref)
    suspend fun setIptvSwipeChannelSwitch(enabled: Boolean) = preferences.updateIptvSwipeChannelSwitch(enabled)
    suspend fun setIptvChannelInfoDurationSec(durationSec: Int) = preferences.updateIptvChannelInfoDurationSec(durationSec)
    suspend fun setCastDiscoveryEnabled(enabled: Boolean) = preferences.updateCastDiscoveryEnabled(enabled)
    suspend fun setCastAutoDiscoverOnOpen(enabled: Boolean) = preferences.updateCastAutoDiscoverOnOpen(enabled)
    suspend fun setCastStopDiscoveryOnClose(enabled: Boolean) = preferences.updateCastStopDiscoveryOnClose(enabled)
    suspend fun setCastPreferredProtocol(pref: com.prismplay.cast.CastProtocolPreference) = preferences.updateCastPreferredProtocol(pref)
    suspend fun setCastDisconnectBehavior(behavior: com.prismplay.cast.CastDisconnectBehavior) = preferences.updateCastDisconnectBehavior(behavior)
    suspend fun resetCustomizationCategory(category: com.prismplay.player.CustomizationCategory, current: PlayerSettings) =
        preferences.resetCustomizationCategory(category, current)
    suspend fun resetAllCustomizationDefaults(current: PlayerSettings) =
        preferences.resetAllCustomizationDefaults(current)

    /**
     * Curated high-performance test streams for immediate out-of-the-box streaming testing.
     */
    fun getCuratedStreams(): List<MediaItemModel> {
        return listOf(
            MediaItemModel(
                uri = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
                title = "Big Buck Bunny (HLS Adaptive)",
                format = "HLS",
                durationMs = 596000L,
                isStream = true,
                resolution = "1080p",
                folderName = "Featured Streams"
            ),
            MediaItemModel(
                uri = "https://dash.akamaized.net/akamai/bbb_30fps/bbb_30fps.mpd",
                title = "Big Buck Bunny 30fps (DASH)",
                format = "DASH",
                durationMs = 596000L,
                isStream = true,
                resolution = "1080p",
                folderName = "Featured Streams"
            ),
            MediaItemModel(
                uri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                title = "Tears of Steel (VFX Cinema)",
                format = "MP4",
                durationMs = 734000L,
                isStream = true,
                resolution = "1080p",
                folderName = "Featured Streams"
            ),
            MediaItemModel(
                uri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
                title = "Sintel (Multi-Channel Audio)",
                format = "MP4",
                durationMs = 888000L,
                isStream = true,
                resolution = "720p",
                folderName = "Featured Streams"
            ),
            MediaItemModel(
                uri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
                title = "Elephants Dream (Animation)",
                format = "MP4",
                durationMs = 653000L,
                isStream = true,
                resolution = "1080p",
                folderName = "Featured Streams"
            )
        )
    }

    suspend fun scanLocalVideos(): List<MediaItemModel> = withContext(Dispatchers.IO) {
        val videoList = mutableListOf<MediaItemModel>()
        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                add(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Video.Media.DATA)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Video.Media.SIZE} > 0"
        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

        try {
            val queryUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            context.contentResolver.query(
                queryUri,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Video.Media._ID)
                if (idCol < 0) return@use
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val dateModifiedCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_MODIFIED)
                val bucketCol = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                } else -1
                val relPathCol = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "Video_$id" else "Video_$id"
                    val duration = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val dateAdded = when {
                        dateModifiedCol >= 0 -> cursor.getLong(dateModifiedCol)
                        dateAddedCol >= 0 -> cursor.getLong(dateAddedCol)
                        else -> 0L
                    }

                    val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val bucketName = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null

                    val folderName = bucketName?.takeIf { it.isNotBlank() }
                        ?: relPath?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                        ?: try {
                            if (!filePath.isNullOrBlank()) File(filePath).parentFile?.name else null
                        } catch (_: Exception) {
                            null
                        }

                    val resolution = if (width > 0 && height > 0) "${height}p" else null

                    videoList.add(
                        MediaItemModel(
                            uri = contentUri.toString(),
                            title = name,
                            durationMs = duration,
                            sizeBytes = size,
                            resolution = resolution,
                            folderName = folderName ?: "Device Videos",
                            isStream = false,
                            dateAddedSec = dateAdded
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Silently fall back to empty list on permission or SAF restriction
        }
        videoList
    }

    suspend fun scanLocalAudio(): List<MediaItemModel> = withContext(Dispatchers.IO) {
        val audioList = mutableListOf<MediaItemModel>()
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Audio.Media.DATA)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.SIZE} > 0"
        val sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"

        try {
            val queryUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            context.contentResolver.query(
                queryUri,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                if (idCol < 0) return@use
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val dateModifiedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val bucketCol = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                } else -1
                val relPathCol = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "Audio_$id" else "Audio_$id"
                    val duration = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else 0L
                    val album = if (albumCol >= 0) cursor.getString(albumCol) else null
                    val dateAdded = when {
                        dateModifiedCol >= 0 -> cursor.getLong(dateModifiedCol)
                        dateAddedCol >= 0 -> cursor.getLong(dateAddedCol)
                        else -> 0L
                    }

                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val bucketName = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                    val filePath = if (dataCol >= 0) cursor.getString(dataCol) else null

                    val folderName = bucketName?.takeIf { it.isNotBlank() }
                        ?: relPath?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                        ?: album?.takeIf { it.isNotBlank() }
                        ?: try {
                            if (!filePath.isNullOrBlank()) File(filePath).parentFile?.name else null
                        } catch (_: Exception) {
                            null
                        }
                    val extFormat = name.substringAfterLast(".", "").uppercase()
                        .ifBlank { mime?.substringAfter("/")?.uppercase() ?: "AUDIO" }

                    audioList.add(
                        MediaItemModel(
                            uri = contentUri.toString(),
                            title = name,
                            durationMs = duration,
                            sizeBytes = size,
                            resolution = extFormat,
                            folderName = folderName ?: "Device Audio",
                            isStream = false,
                            isAudio = true,
                            format = extFormat,
                            dateAddedSec = dateAdded,
                            albumId = albumId
                        )
                    )
                }
            }
        } catch (_: Exception) {
            // Silently fall back to empty list on permission or SAF restriction
        }
        audioList
    }
}
