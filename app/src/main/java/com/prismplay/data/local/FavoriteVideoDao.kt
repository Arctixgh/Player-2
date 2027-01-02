package com.prismplay.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.prismplay.data.model.FavoriteVideoEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteVideoDao {
    @Query("SELECT * FROM favorite_videos ORDER BY addedAt DESC")
    fun getAllFavorites(): Flow<List<FavoriteVideoEntity>>

    @Query("SELECT * FROM favorite_videos ORDER BY addedAt DESC")
    suspend fun getAllFavoritesOnce(): List<FavoriteVideoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favorite: FavoriteVideoEntity)

    @Query("DELETE FROM favorite_videos WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_videos WHERE uri = :uri)")
    suspend fun isFavorite(uri: String): Boolean
}
