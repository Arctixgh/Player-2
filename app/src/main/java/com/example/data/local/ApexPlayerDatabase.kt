package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.FavoriteVideoEntity
import com.example.data.model.PlaylistEntity
import com.example.data.model.PlaylistItemEntity
import com.example.data.model.StreamBookmarkEntity
import com.example.data.model.WatchHistoryEntity

@Database(
    entities = [
        WatchHistoryEntity::class,
        StreamBookmarkEntity::class,
        FavoriteVideoEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ApexPlayerDatabase : RoomDatabase() {
    abstract fun watchHistoryDao(): WatchHistoryDao
    abstract fun streamBookmarkDao(): StreamBookmarkDao
    abstract fun favoriteVideoDao(): FavoriteVideoDao
    abstract fun playlistDao(): PlaylistDao

    companion object {
        @Volatile
        private var INSTANCE: ApexPlayerDatabase? = null

        fun getDatabase(context: Context): ApexPlayerDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ApexPlayerDatabase::class.java,
                    "apex_player_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
