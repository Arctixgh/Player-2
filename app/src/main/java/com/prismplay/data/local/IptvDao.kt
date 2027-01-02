package com.prismplay.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.prismplay.data.model.IptvCategoryCount
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext

@Dao
interface IptvDao {

    companion object {
        const val SAFE_CURSOR_CHUNK_SIZE = 200
        const val CHANNEL_CURSOR_CHUNK_SIZE = 1000
        const val EPG_CURSOR_CHUNK_SIZE = 500
    }

    // ==========================================
    // Playlists
    // ==========================================

    @Query("SELECT * FROM iptv_playlists ORDER BY createdAt DESC")
    fun getAllPlaylists(): Flow<List<IptvPlaylistEntity>>

    @Query("SELECT * FROM iptv_playlists ORDER BY createdAt DESC")
    suspend fun getAllPlaylistsOnce(): List<IptvPlaylistEntity>

    @Query("SELECT * FROM iptv_playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: Long): IptvPlaylistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: IptvPlaylistEntity): Long

    @Query("SELECT * FROM iptv_playlists WHERE isFavorite = 1 ORDER BY createdAt DESC")
    fun getFavoritePlaylists(): Flow<List<IptvPlaylistEntity>>

    @Query("UPDATE iptv_playlists SET isFavorite = :isFavorite WHERE id = :playlistId")
    suspend fun setPlaylistFavorite(playlistId: Long, isFavorite: Boolean)

    @Query("UPDATE iptv_playlists SET name = :newName WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, newName: String)

    @Query("UPDATE iptv_playlists SET sourceUri = :newSourceUri, sourceType = :sourceType WHERE id = :playlistId")
    suspend fun updatePlaylistSourceUri(playlistId: Long, newSourceUri: String, sourceType: String)

    @Query(
        "UPDATE iptv_playlists SET userAgent = :userAgent, referer = :referer, " +
            "authHeader = :authHeader, customHeadersRaw = :customHeadersRaw, epgUrl = :epgUrl " +
            "WHERE id = :playlistId"
    )
    suspend fun updatePlaylistConfig(
        playlistId: Long,
        userAgent: String?,
        referer: String?,
        authHeader: String?,
        customHeadersRaw: String?,
        epgUrl: String?
    )

    @Query("UPDATE iptv_playlists SET epgUrl = :epgUrl WHERE id = :playlistId")
    suspend fun updatePlaylistEpgUrl(playlistId: Long, epgUrl: String?)

    @Query(
        "UPDATE iptv_playlists SET channelCount = :channelCount, lastRefreshedAt = :refreshedAt, " +
            "lastError = NULL WHERE id = :playlistId"
    )
    suspend fun markPlaylistRefreshed(playlistId: Long, channelCount: Int, refreshedAt: Long)

    @Query("UPDATE iptv_playlists SET lastError = :errorMessage WHERE id = :playlistId")
    suspend fun markPlaylistError(playlistId: Long, errorMessage: String?)

    @Query(
        "UPDATE iptv_playlists SET epgLastRefreshedAt = :refreshedAt, epgLastError = NULL " +
            "WHERE id = :playlistId"
    )
    suspend fun markEpgRefreshed(playlistId: Long, refreshedAt: Long)

    @Query("UPDATE iptv_playlists SET epgLastError = :errorMessage WHERE id = :playlistId")
    suspend fun markEpgError(playlistId: Long, errorMessage: String?)

    @Query("DELETE FROM iptv_playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    // ==========================================
    // Channels (chunked loading & replacement prevents CursorWindow overflow)
    // ==========================================

    @Query("SELECT * FROM iptv_channels WHERE playlistId = :playlistId ORDER BY orderIndex ASC")
    fun getChannelsForPlaylist(playlistId: Long): Flow<List<IptvChannelEntity>>

    @Query("SELECT * FROM iptv_channels ORDER BY playlistId ASC, orderIndex ASC")
    fun getAllChannels(): Flow<List<IptvChannelEntity>>

    @Query("SELECT CAST(COUNT(*) AS TEXT) || ':' || CAST(COALESCE(MAX(id), 0) AS TEXT) FROM iptv_channels")
    fun observeChannelsVersion(): Flow<String>

    @Query("SELECT * FROM iptv_channels WHERE id > :afterId ORDER BY id ASC LIMIT :limit")
    suspend fun getChannelsChunkAfterId(afterId: Long, limit: Int): List<IptvChannelEntity>

    @Query(
        "SELECT * FROM iptv_channels WHERE playlistId = :playlistId AND id > :afterId " +
            "ORDER BY id ASC LIMIT :limit"
    )
    suspend fun getChannelsForPlaylistChunkAfterId(
        playlistId: Long,
        afterId: Long,
        limit: Int
    ): List<IptvChannelEntity>

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllChannelsSafely(): Flow<List<IptvChannelEntity>> {
        return observeChannelsVersion()
            .distinctUntilChanged()
            .mapLatest {
                withContext(Dispatchers.IO) {
                    getAllChannelsChunked()
                }
            }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeChannelsForPlaylistSafely(playlistId: Long): Flow<List<IptvChannelEntity>> {
        return observeChannelsVersion()
            .distinctUntilChanged()
            .mapLatest {
                withContext(Dispatchers.IO) {
                    getChannelsForPlaylistOnce(playlistId)
                }
            }
    }

    suspend fun getAllChannelsChunked(chunkSize: Int = CHANNEL_CURSOR_CHUNK_SIZE): List<IptvChannelEntity> {
        val result = ArrayList<IptvChannelEntity>()
        var afterId = Long.MIN_VALUE
        while (true) {
            currentCoroutineContext().ensureActive()
            val chunk = getChannelsChunkAfterId(afterId = afterId, limit = chunkSize)
            if (chunk.isEmpty()) break
            result.addAll(chunk)
            afterId = chunk.last().id
            if (chunk.size < chunkSize) break
        }
        result.sortWith(compareBy<IptvChannelEntity> { it.playlistId }.thenBy { it.orderIndex })
        return result
    }

    suspend fun getChannelsForPlaylistOnce(playlistId: Long): List<IptvChannelEntity> {
        val result = ArrayList<IptvChannelEntity>()
        var afterId = Long.MIN_VALUE
        while (true) {
            currentCoroutineContext().ensureActive()
            val chunk = getChannelsForPlaylistChunkAfterId(
                playlistId = playlistId,
                afterId = afterId,
                limit = CHANNEL_CURSOR_CHUNK_SIZE
            )
            if (chunk.isEmpty()) break
            result.addAll(chunk)
            afterId = chunk.last().id
            if (chunk.size < CHANNEL_CURSOR_CHUNK_SIZE) break
        }
        result.sortBy { it.orderIndex }
        return result
    }

    @Query("SELECT * FROM iptv_channels WHERE streamUrl = :streamUrl LIMIT 1")
    suspend fun findChannelByStreamUrl(streamUrl: String): IptvChannelEntity?

    @Query(
        "SELECT groupTitle, COUNT(*) AS channelCount FROM iptv_channels " +
            "WHERE playlistId = :playlistId GROUP BY groupTitle ORDER BY groupTitle ASC"
    )
    fun getCategoriesForPlaylist(playlistId: Long): Flow<List<IptvCategoryCount>>

    @Query("DELETE FROM iptv_channels WHERE playlistId = :playlistId")
    suspend fun deleteChannelsForPlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<IptvChannelEntity>)

    @Transaction
    suspend fun replaceChannelsForPlaylist(playlistId: Long, channels: List<IptvChannelEntity>) {
        deleteChannelsForPlaylist(playlistId)
        if (channels.isNotEmpty()) {
            channels.chunked(500).forEach { chunk ->
                insertChannels(chunk)
            }
        }
    }

    @Query("DELETE FROM iptv_channels WHERE id IN (:channelIds)")
    suspend fun deleteChannelsByIds(channelIds: List<Long>)

    @Query(
        "UPDATE iptv_playlists SET channelCount = " +
            "(SELECT COUNT(*) FROM iptv_channels WHERE playlistId = :playlistId) " +
            "WHERE id = :playlistId"
    )
    suspend fun syncPlaylistChannelCount(playlistId: Long)

    @Transaction
    suspend fun ejectChannels(channelIdsByPlaylist: Map<Long, List<Long>>) {
        channelIdsByPlaylist.forEach { (playlistId, ids) ->
            if (ids.isNotEmpty()) {
                ids.chunked(500).forEach { chunk ->
                    deleteChannelsByIds(chunk)
                }
                syncPlaylistChannelCount(playlistId)
            }
        }
    }

    // ==========================================
    // Favorites (independent of channel cache refresh)
    // ==========================================

    @Query("SELECT * FROM iptv_favorites ORDER BY addedAt DESC")
    fun getAllFavorites(): Flow<List<IptvFavoriteEntity>>

    @Query("SELECT * FROM iptv_favorites ORDER BY addedAt DESC")
    suspend fun getAllFavoritesOnce(): List<IptvFavoriteEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM iptv_favorites WHERE streamUrl = :streamUrl)")
    suspend fun isFavorite(streamUrl: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorite(favorite: IptvFavoriteEntity)

    @Query("DELETE FROM iptv_favorites WHERE streamUrl = :streamUrl")
    suspend fun deleteFavoriteByUrl(streamUrl: String)

    // ==========================================
    // Recently Watched Channels
    // ==========================================

    @Query("SELECT * FROM iptv_recent_channels ORDER BY watchedAt DESC LIMIT 50")
    fun getRecentChannels(): Flow<List<IptvRecentChannelEntity>>

    @Query("SELECT * FROM iptv_recent_channels ORDER BY watchedAt DESC")
    suspend fun getAllRecentChannelsOnce(): List<IptvRecentChannelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentChannel(recent: IptvRecentChannelEntity)

    @Query("DELETE FROM iptv_recent_channels WHERE streamUrl = :streamUrl")
    suspend fun deleteRecentByUrl(streamUrl: String)

    @Query("DELETE FROM iptv_recent_channels")
    suspend fun clearRecentChannels()

    // ==========================================
    // EPG / XMLTV Programs
    // ==========================================

    @Query(
        "SELECT * FROM iptv_epg_programs " +
            "WHERE endTimeMs >= :fromTimeMs ORDER BY startTimeMs ASC"
    )
    fun getUpcomingEpgPrograms(fromTimeMs: Long): Flow<List<IptvEpgProgramEntity>>

    @Query("SELECT CAST(COUNT(*) AS TEXT) || ':' || CAST(COALESCE(MAX(id), 0) AS TEXT) FROM iptv_epg_programs")
    fun observeEpgVersion(): Flow<String>

    @Query(
        "SELECT * FROM iptv_epg_programs " +
            "WHERE endTimeMs >= :fromTimeMs AND id > :afterId ORDER BY id ASC LIMIT :limit"
    )
    suspend fun getUpcomingEpgChunkAfterId(
        fromTimeMs: Long,
        afterId: Long,
        limit: Int
    ): List<IptvEpgProgramEntity>

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeUpcomingEpgSafely(fromTimeMs: Long): Flow<List<IptvEpgProgramEntity>> {
        return observeEpgVersion()
            .distinctUntilChanged()
            .mapLatest {
                withContext(Dispatchers.IO) {
                    getUpcomingEpgChunked(fromTimeMs)
                }
            }
    }

    suspend fun getUpcomingEpgChunked(
        fromTimeMs: Long,
        chunkSize: Int = EPG_CURSOR_CHUNK_SIZE
    ): List<IptvEpgProgramEntity> {
        val result = ArrayList<IptvEpgProgramEntity>()
        var afterId = Long.MIN_VALUE
        while (true) {
            currentCoroutineContext().ensureActive()
            val chunk = getUpcomingEpgChunkAfterId(
                fromTimeMs = fromTimeMs,
                afterId = afterId,
                limit = chunkSize
            )
            if (chunk.isEmpty()) break
            result.addAll(chunk)
            afterId = chunk.last().id
            if (chunk.size < chunkSize) break
        }
        result.sortBy { it.startTimeMs }
        return result
    }

    @Query(
        "SELECT * FROM iptv_epg_programs " +
            "WHERE playlistId = :playlistId AND endTimeMs >= :fromTimeMs ORDER BY startTimeMs ASC"
    )
    fun getUpcomingEpgForPlaylist(playlistId: Long, fromTimeMs: Long): Flow<List<IptvEpgProgramEntity>>

    @Query("DELETE FROM iptv_epg_programs WHERE playlistId = :playlistId")
    suspend fun deleteEpgForPlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpgPrograms(programs: List<IptvEpgProgramEntity>)

    @Transaction
    suspend fun replaceEpgForPlaylist(playlistId: Long, programs: List<IptvEpgProgramEntity>) {
        deleteEpgForPlaylist(playlistId)
        if (programs.isNotEmpty()) {
            programs.chunked(500).forEach { chunk ->
                insertEpgPrograms(chunk)
            }
        }
    }
}
