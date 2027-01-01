package com.prismplay.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Entity tracking playback progress, watch history, and resume positions.
 */
@Entity(
    tableName = "watch_history",
    indices = [Index(value = ["uri"], unique = true)]
)
data class WatchHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val uri: String,
    val title: String,
    val durationMs: Long = 0L,
    val lastPositionMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false,
    val mimeType: String? = null,
    val thumbnailUri: String? = null,
    val isStream: Boolean = false
) {
    val progressPercent: Float
        get() = if (durationMs > 0) (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Saved stream bookmarks for quick access.
 */
@Entity(
    tableName = "stream_bookmarks",
    indices = [Index(value = ["url"], unique = true)]
)
data class StreamBookmarkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val url: String,
    val title: String,
    val format: String = "AUTO", // HLS, DASH, MP4, AUTO
    val userAgent: String? = null,
    val referer: String? = null,
    val authHeader: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Favorite videos (local or stream) for quick Home carousel & Favorites view.
 */
@Entity(
    tableName = "favorite_videos",
    indices = [Index(value = ["uri"], unique = true)]
)
data class FavoriteVideoEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val uri: String,
    val title: String,
    val durationMs: Long = 0L,
    val resolution: String? = null,
    val isStream: Boolean = false,
    val addedAt: Long = System.currentTimeMillis()
)

/**
 * User-created playlists.
 */
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Items within a playlist.
 */
@Entity(
    tableName = "playlist_items",
    indices = [Index(value = ["playlistId"])]
)
data class PlaylistItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val playlistId: Long,
    val uri: String,
    val title: String,
    val durationMs: Long = 0L,
    val orderIndex: Int = 0
)

/**
 * Unified representation of any video source (local file or remote stream).
 */
data class MediaItemModel(
    val uri: String,
    val title: String,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val resolution: String? = null,
    val folderName: String? = null,
    val isStream: Boolean = false,
    val isAudio: Boolean = false,
    val format: String = "AUTO",
    val headers: Map<String, String> = emptyMap(),
    val drmLicenseType: String? = null,
    val drmLicenseKey: String? = null,
    val resumePositionMs: Long = 0L,
    val dateAddedSec: Long = 0L,
    val albumId: Long = 0L,
    val artworkUrl: String? = null
)

fun isAudioMediaRef(uriString: String, title: String = ""): Boolean {
    val lowerUri = uriString.substringBefore("?").lowercase()
    val lowerTitle = title.lowercase()
    val audioExtensions = listOf(
        ".mp3", ".aac", ".m4a", ".flac", ".wav", ".ogg", ".oga",
        ".opus", ".wma", ".amr", ".aiff", ".aif", ".alac", ".mka",
        ".weba", ".ac3", ".eac3", ".ec3", ".dts", ".mid", ".midi", ".spx"
    )
    if (audioExtensions.any { lowerUri.endsWith(it) || lowerTitle.endsWith(it) }) {
        return true
    }
    return lowerUri.contains("/audio/")
}
