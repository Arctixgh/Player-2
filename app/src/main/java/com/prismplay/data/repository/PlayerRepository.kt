package com.prismplay.data.repository

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.prismplay.data.local.ApexPlayerDatabase
import com.prismplay.data.model.FavoriteVideoEntity
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.PlaylistEntity
import com.prismplay.data.model.PlaylistItemEntity
import com.prismplay.data.model.StreamBookmarkEntity
import com.prismplay.data.model.WatchHistoryEntity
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
