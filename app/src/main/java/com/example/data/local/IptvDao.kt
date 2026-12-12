package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.model.IptvCategoryCount
import com.example.data.model.IptvChannelEntity
import com.example.data.model.IptvEpgProgramEntity
import com.example.data.model.IptvFavoriteEntity
import com.example.data.model.IptvPlaylistEntity
import com.example.data.model.IptvRecentChannelEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface IptvDao {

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
    // Channels (chunked replacement preserves favorites & history)
    // ==========================================

    @Query("SELECT * FROM iptv_channels WHERE playlistId = :playlistId ORDER BY orderIndex ASC")
    fun getChannelsForPlaylist(playlistId: Long): Flow<List<IptvChannelEntity>>

    @Query("SELECT * FROM iptv_channels ORDER BY playlistId ASC, orderIndex ASC LIMIT 3000")
    fun getAllChannels(): Flow<List<IptvChannelEntity>>

    @Query("SELECT * FROM iptv_channels WHERE playlistId = :playlistId ORDER BY orderIndex ASC")
    suspend fun getChannelsForPlaylistOnce(playlistId: Long): List<IptvChannelEntity>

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

    // ==========================================
    // Favorites (independent of channel cache refresh)
    // ==========================================

    @Query("SELECT * FROM iptv_favorites ORDER BY addedAt DESC")
    fun getAllFavorites(): Flow<List<IptvFavoriteEntity>>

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
            "WHERE endTimeMs >= :fromTimeMs ORDER BY startTimeMs ASC LIMIT 1500"
    )
    fun getUpcomingEpgPrograms(fromTimeMs: Long): Flow<List<IptvEpgProgramEntity>>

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
