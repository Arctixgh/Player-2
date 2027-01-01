package com.prismplay.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object IptvSourceType {
    const val REMOTE_URL = "REMOTE_URL"
    const val LOCAL_FILE = "LOCAL_FILE"
}

/**
 * Saved IPTV M3U/M3U8 playlist subscription (remote URL or imported local file).
 */
@Entity(tableName = "iptv_playlists")
data class IptvPlaylistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val sourceType: String = IptvSourceType.REMOTE_URL,
    val sourceUri: String,
    val userAgent: String? = null,
    val referer: String? = null,
    val authHeader: String? = null,
    val customHeadersRaw: String? = null,
    val epgUrl: String? = null,
    val channelCount: Int = 0,
    val isFavorite: Boolean = false,
    val lastRefreshedAt: Long = 0L,
    val lastError: String? = null,
    val epgLastRefreshedAt: Long = 0L,
    val epgLastError: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Cached parsed IPTV channel belonging to an [IptvPlaylistEntity].
 */
@Entity(
    tableName = "iptv_channels",
    foreignKeys = [
        ForeignKey(
            entity = IptvPlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["playlistId"]),
        Index(value = ["playlistId", "groupTitle"]),
        Index(value = ["tvgId"]),
        Index(value = ["streamUrl"])
    ]
)
data class IptvChannelEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val playlistId: Long,
    val channelKey: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val groupTitle: String = "Uncategorized",
    val tvgId: String? = null,
    val tvgName: String? = null,
    val country: String? = null,
    val language: String? = null,
    val vlcUserAgent: String? = null,
    val vlcReferer: String? = null,
    val vlcOrigin: String? = null,
    val drmLicenseType: String? = null,
    val drmLicenseKey: String? = null,
    val orderIndex: Int = 0
)

/**
 * Favorite IPTV channel stored independently by streamUrl so playlist refreshes never erase favorites.
 */
@Entity(
    tableName = "iptv_favorites",
    indices = [Index(value = ["streamUrl"], unique = true)]
)
data class IptvFavoriteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val streamUrl: String,
    val channelKey: String,
    val playlistId: Long,
    val name: String,
    val logoUrl: String? = null,
    val groupTitle: String = "Uncategorized",
    val tvgId: String? = null,
    val country: String? = null,
    val language: String? = null,
    val drmLicenseType: String? = null,
    val drmLicenseKey: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

/**
 * Recently watched IPTV channel history stored independently by streamUrl.
 */
@Entity(
    tableName = "iptv_recent_channels",
    indices = [Index(value = ["streamUrl"], unique = true)]
)
data class IptvRecentChannelEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val streamUrl: String,
    val channelKey: String,
    val playlistId: Long,
    val name: String,
    val logoUrl: String? = null,
    val groupTitle: String = "Uncategorized",
    val tvgId: String? = null,
    val country: String? = null,
    val language: String? = null,
    val drmLicenseType: String? = null,
    val drmLicenseKey: String? = null,
    val watchedAt: Long = System.currentTimeMillis()
)

/**
 * Cached XMLTV EPG program entry linked to a playlist and matched to channels via [channelTvgId].
 */
@Entity(
    tableName = "iptv_epg_programs",
    foreignKeys = [
        ForeignKey(
            entity = IptvPlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["playlistId"]),
        Index(value = ["channelTvgId", "startTimeMs"])
    ]
)
data class IptvEpgProgramEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val playlistId: Long,
    val channelTvgId: String,
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val startTimeMs: Long,
    val endTimeMs: Long
)

data class IptvCategoryCount(
    val groupTitle: String,
    val channelCount: Int
)

enum class IptvChannelSort(val label: String) {
    DEFAULT("Default"),
    NAME_ASC("Name A–Z"),
    NAME_DESC("Name Z–A"),
    CATEGORY("Category"),
    LANGUAGE("Language")
}

enum class IptvViewMode(val label: String) {
    COMPACT("Compact"),
    GRID("Grid")
}

enum class IptvSectionTab(val label: String) {
    PLAYLISTS("Playlists"),
    CHANNELS("Channels"),
    FAVORITES("Favorites"),
    RECENT("Recent"),
    GUIDE("TV Guide")
}

/**
 * Resolves the channel's display language from metadata or automatic detection.
 */
fun IptvChannelEntity.detectedLanguage(): String {
    return com.prismplay.iptv.IptvLanguageDetector.detectLanguage(
        explicitLanguage = this.language,
        groupTitle = this.groupTitle,
        name = this.name,
        tvgName = this.tvgName,
        tvgId = this.tvgId
    )
}

fun IptvFavoriteEntity.detectedLanguage(): String {
    return com.prismplay.iptv.IptvLanguageDetector.detectLanguage(
        explicitLanguage = this.language,
        groupTitle = this.groupTitle,
        name = this.name,
        tvgId = this.tvgId
    )
}

fun IptvRecentChannelEntity.detectedLanguage(): String {
    return com.prismplay.iptv.IptvLanguageDetector.detectLanguage(
        explicitLanguage = this.language,
        groupTitle = this.groupTitle,
        name = this.name,
        tvgId = this.tvgId
    )
}

