package com.prismplay.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.prismplay.data.model.StreamBookmarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StreamBookmarkDao {
    @Query("SELECT * FROM stream_bookmarks ORDER BY createdAt DESC")
    fun getAllBookmarks(): Flow<List<StreamBookmarkEntity>>

    @Query("SELECT * FROM stream_bookmarks ORDER BY createdAt DESC")
    suspend fun getAllBookmarksOnce(): List<StreamBookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: StreamBookmarkEntity): Long

    @Query("DELETE FROM stream_bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM stream_bookmarks WHERE url = :url")
    suspend fun deleteByUrl(url: String)

    @Query("SELECT EXISTS(SELECT 1 FROM stream_bookmarks WHERE url = :url)")
    fun isBookmarked(url: String): Flow<Boolean>
}
