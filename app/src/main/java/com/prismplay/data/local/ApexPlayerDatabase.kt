package com.prismplay.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.prismplay.data.model.FavoriteVideoEntity
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.data.model.PlaylistEntity
import com.prismplay.data.model.PlaylistItemEntity
import com.prismplay.data.model.StreamBookmarkEntity
import com.prismplay.data.model.WatchHistoryEntity

@Database(
    entities = [
        WatchHistoryEntity::class,
        StreamBookmarkEntity::class,
        FavoriteVideoEntity::class,
        PlaylistEntity::class,
        PlaylistItemEntity::class,
        IptvPlaylistEntity::class,
        IptvChannelEntity::class,
        IptvFavoriteEntity::class,
        IptvRecentChannelEntity::class,
        IptvEpgProgramEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class ApexPlayerDatabase : RoomDatabase() {
    abstract fun watchHistoryDao(): WatchHistoryDao
    abstract fun streamBookmarkDao(): StreamBookmarkDao
    abstract fun favoriteVideoDao(): FavoriteVideoDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun iptvDao(): IptvDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `iptv_playlists` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `sourceType` TEXT NOT NULL,
                        `sourceUri` TEXT NOT NULL,
                        `userAgent` TEXT,
                        `referer` TEXT,
                        `authHeader` TEXT,
                        `customHeadersRaw` TEXT,
                        `epgUrl` TEXT,
                        `channelCount` INTEGER NOT NULL,
                        `lastRefreshedAt` INTEGER NOT NULL,
                        `lastError` TEXT,
                        `epgLastRefreshedAt` INTEGER NOT NULL,
                        `epgLastError` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `iptv_channels` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `playlistId` INTEGER NOT NULL,
                        `channelKey` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `streamUrl` TEXT NOT NULL,
                        `logoUrl` TEXT,
                        `groupTitle` TEXT NOT NULL,
                        `tvgId` TEXT,
                        `tvgName` TEXT,
                        `country` TEXT,
                        `language` TEXT,
                        `vlcUserAgent` TEXT,
                        `vlcReferer` TEXT,
                        `vlcOrigin` TEXT,
                        `orderIndex` INTEGER NOT NULL,
                        FOREIGN KEY(`playlistId`) REFERENCES `iptv_playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_iptv_channels_playlistId` ON `iptv_channels` (`playlistId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_iptv_channels_playlistId_groupTitle` ON `iptv_channels` (`playlistId`, `groupTitle`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_iptv_channels_tvgId` ON `iptv_channels` (`tvgId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_iptv_channels_streamUrl` ON `iptv_channels` (`streamUrl`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `iptv_favorites` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `streamUrl` TEXT NOT NULL,
                        `channelKey` TEXT NOT NULL,
                        `playlistId` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `logoUrl` TEXT,
                        `groupTitle` TEXT NOT NULL,
                        `tvgId` TEXT,
                        `country` TEXT,
                        `language` TEXT,
                        `addedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_iptv_favorites_streamUrl` ON `iptv_favorites` (`streamUrl`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `iptv_recent_channels` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `streamUrl` TEXT NOT NULL,
                        `channelKey` TEXT NOT NULL,
                        `playlistId` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `logoUrl` TEXT,
                        `groupTitle` TEXT NOT NULL,
                        `tvgId` TEXT,
                        `country` TEXT,
                        `language` TEXT,
                        `watchedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_iptv_recent_channels_streamUrl` ON `iptv_recent_channels` (`streamUrl`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `iptv_epg_programs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `playlistId` INTEGER NOT NULL,
                        `channelTvgId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT,
                        `category` TEXT,
                        `startTimeMs` INTEGER NOT NULL,
                        `endTimeMs` INTEGER NOT NULL,
                        FOREIGN KEY(`playlistId`) REFERENCES `iptv_playlists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_iptv_epg_programs_playlistId` ON `iptv_epg_programs` (`playlistId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_iptv_epg_programs_channelTvgId_startTimeMs` ON `iptv_epg_programs` (`channelTvgId`, `startTimeMs`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `iptv_channels` ADD COLUMN `drmLicenseType` TEXT")
                db.execSQL("ALTER TABLE `iptv_channels` ADD COLUMN `drmLicenseKey` TEXT")
                db.execSQL("ALTER TABLE `iptv_favorites` ADD COLUMN `drmLicenseType` TEXT")
                db.execSQL("ALTER TABLE `iptv_favorites` ADD COLUMN `drmLicenseKey` TEXT")
                db.execSQL("ALTER TABLE `iptv_recent_channels` ADD COLUMN `drmLicenseType` TEXT")
                db.execSQL("ALTER TABLE `iptv_recent_channels` ADD COLUMN `drmLicenseKey` TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `iptv_playlists` ADD COLUMN `isFavorite` INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: ApexPlayerDatabase? = null

        fun getDatabase(context: Context): ApexPlayerDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ApexPlayerDatabase::class.java,
                    "apex_player_database"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
