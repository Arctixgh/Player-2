package com.prismplay.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.prismplay.data.model.WatchHistoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchHistoryDao {
    @Query("SELECT * FROM watch_history ORDER BY updatedAt DESC")
    fun getAllHistory(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history ORDER BY updatedAt DESC")
    suspend fun getAllHistoryOnce(): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE isCompleted = 0 AND lastPositionMs > 1000 ORDER BY updatedAt DESC LIMIT 10")
    fun getContinueWatching(): Flow<List<WatchHistoryEntity>>

    @Query("SELECT * FROM watch_history WHERE uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): WatchHistoryEntity?

    @Query("SELECT * FROM watch_history WHERE uri = :uri LIMIT 1")
    fun observeByUri(uri: String): Flow<WatchHistoryEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchHistoryEntity)

    @Update
    suspend fun update(item: WatchHistoryEntity)

    @Query("UPDATE watch_history SET lastPositionMs = 0, isCompleted = 0 WHERE uri = :uri")
    suspend fun dismissFromContinueWatching(uri: String)

    @Query("UPDATE watch_history SET lastPositionMs = 0, isCompleted = 0 WHERE isCompleted = 0 AND lastPositionMs > 1000")
    suspend fun clearContinueWatching()

    @Query("DELETE FROM watch_history WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM watch_history")
    suspend fun clearAll()
}
