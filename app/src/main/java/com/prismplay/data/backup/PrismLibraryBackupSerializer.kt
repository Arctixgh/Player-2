package com.prismplay.data.backup

import com.prismplay.BuildConfig
import com.prismplay.iptv.IptvM3uParser
import org.json.JSONArray
import org.json.JSONObject

data class CustomPlaylistItemBackup(
    val uri: String,
    val title: String,
    val durationMs: Long = 0L,
    val orderIndex: Int = 0
)

data class CustomPlaylistBackup(
    val name: String,
    val createdAt: Long = 0L,
    val items: List<CustomPlaylistItemBackup> = emptyList()
)

data class IptvChannelBackup(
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

data class LocalIptvPlaylistBackup(
    val name: String,
    val sourceUri: String,
    val epgUrl: String? = null,
    val userAgent: String? = null,
    val referer: String? = null,
    val authHeader: String? = null,
    val customHeadersRaw: String? = null,
    val isFavorite: Boolean = false,
    val createdAt: Long = 0L,
    val channels: List<IptvChannelBackup> = emptyList()
)

data class IptvFavoriteBackup(
    val streamUrl: String,
    val channelKey: String,
    val name: String,
    val playlistSourceUri: String? = null,
    val logoUrl: String? = null,
    val groupTitle: String = "Uncategorized",
    val tvgId: String? = null,
    val country: String? = null,
    val language: String? = null,
    val drmLicenseType: String? = null,
    val drmLicenseKey: String? = null,
    val addedAt: Long = 0L
)

data class IptvRecentChannelBackup(
    val streamUrl: String,
    val channelKey: String,
    val name: String,
    val playlistSourceUri: String? = null,
    val logoUrl: String? = null,
    val groupTitle: String = "Uncategorized",
    val tvgId: String? = null,
    val country: String? = null,
    val language: String? = null,
    val drmLicenseType: String? = null,
    val drmLicenseKey: String? = null,
    val watchedAt: Long = 0L
)

data class StreamBookmarkBackup(
    val url: String,
    val title: String,
    val format: String = "AUTO",
    val userAgent: String? = null,
    val referer: String? = null,
    val authHeader: String? = null,
    val createdAt: Long = 0L
)

data class FavoriteVideoBackup(
    val uri: String,
    val title: String,
    val durationMs: Long = 0L,
    val resolution: String? = null,
    val isStream: Boolean = false,
    val addedAt: Long = 0L
)

data class WatchHistoryBackup(
    val uri: String,
    val title: String,
    val durationMs: Long = 0L,
    val lastPositionMs: Long = 0L,
    val updatedAt: Long = 0L,
    val isCompleted: Boolean = false,
    val mimeType: String? = null,
    val thumbnailUri: String? = null,
    val isStream: Boolean = false
)

data class PrismLibraryBackup(
    val remotePlaylists: List<M3uPlaylistLinkBackup> = emptyList(),
    val localIptvPlaylists: List<LocalIptvPlaylistBackup> = emptyList(),
    val iptvFavorites: List<IptvFavoriteBackup> = emptyList(),
    val iptvRecentChannels: List<IptvRecentChannelBackup> = emptyList(),
    val customPlaylists: List<CustomPlaylistBackup> = emptyList(),
    val streamBookmarks: List<StreamBookmarkBackup> = emptyList(),
    val favoriteVideos: List<FavoriteVideoBackup> = emptyList(),
    val watchHistory: List<WatchHistoryBackup> = emptyList()
) {
    val totalItems: Int
        get() = remotePlaylists.size +
            localIptvPlaylists.size +
            iptvFavorites.size +
            iptvRecentChannels.size +
            customPlaylists.size +
            streamBookmarks.size +
            favoriteVideos.size +
            watchHistory.size

    fun isEmpty(): Boolean = totalItems == 0
}

data class LibraryBackupImportSummary(
    val remoteSyncedCount: Int = 0,
    val remoteSavedOfflineCount: Int = 0,
    val remoteSkippedInvalidCount: Int = 0,
    val localPlaylistsImported: Int = 0,
    val localChannelsImported: Int = 0,
    val iptvFavoritesImported: Int = 0,
    val iptvRecentsImported: Int = 0,
    val customPlaylistsImported: Int = 0,
    val customPlaylistItemsImported: Int = 0,
    val bookmarksImported: Int = 0,
    val favoritesImported: Int = 0,
    val historyImported: Int = 0
) {
    val totalImported: Int
        get() = remoteSyncedCount +
            remoteSavedOfflineCount +
            localPlaylistsImported +
            iptvFavoritesImported +
            iptvRecentsImported +
            customPlaylistsImported +
            bookmarksImported +
            favoritesImported +
            historyImported

    fun toUserMessage(): String {
        if (totalImported == 0) {
            return "No valid playlists, channels, bookmarks, favorites, or history found to import."
        }
        val parts = mutableListOf<String>()
        val remoteTotal = remoteSyncedCount + remoteSavedOfflineCount
        if (remoteTotal > 0) {
            parts.add(
                if (remoteSavedOfflineCount > 0) "$remoteTotal M3U ($remoteSyncedCount synced, $remoteSavedOfflineCount offline)"
                else "$remoteTotal M3U"
            )
        }
        if (localPlaylistsImported > 0) {
            parts.add("$localPlaylistsImported local IPTV ($localChannelsImported ch)")
        }
        if (iptvFavoritesImported > 0) parts.add("$iptvFavoritesImported IPTV fav")
        if (iptvRecentsImported > 0) parts.add("$iptvRecentsImported IPTV recent")
        if (customPlaylistsImported > 0) parts.add("$customPlaylistsImported playlist(s)")
        if (bookmarksImported > 0) parts.add("$bookmarksImported bookmark(s)")
        if (favoritesImported > 0) parts.add("$favoritesImported favorite(s)")
        if (historyImported > 0) parts.add("$historyImported history")
        return "Imported: ${parts.joinToString(", ")}."
    }
}

object PrismLibraryBackupSerializer {

    const val LIBRARY_SCHEMA_VERSION = 2
    const val TYPE_LIBRARY_BACKUP = "prismplay_library_backup"

    fun encodeLibraryBackupToJson(
        backup: PrismLibraryBackup,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val remoteArr = JSONArray()
        backup.remotePlaylists
            .filter { IptvM3uParser.isSafeHttpUrl(it.url.trim()) }
            .forEach { pl ->
                remoteArr.put(
                    JSONObject().apply {
                        put("name", pl.name)
                        put("url", pl.url.trim())
                        pl.epgUrl?.takeIf { it.isNotBlank() }?.let { put("epgUrl", it.trim()) }
                        pl.userAgent?.takeIf { it.isNotBlank() }?.let { put("userAgent", it.trim()) }
                        pl.referer?.takeIf { it.isNotBlank() }?.let { put("referer", it.trim()) }
                        pl.authHeader?.takeIf { it.isNotBlank() }?.let { put("authHeader", it.trim()) }
                        pl.customHeadersRaw?.takeIf { it.isNotBlank() }?.let { put("customHeadersRaw", it.trim()) }
                        put("isFavorite", pl.isFavorite)
                    }
                )
            }

        val localArr = JSONArray()
        backup.localIptvPlaylists.forEach { pl ->
            val channelsArr = JSONArray()
            pl.channels.forEach { ch ->
                channelsArr.put(
                    JSONObject().apply {
                        put("channelKey", ch.channelKey)
                        put("name", ch.name)
                        put("streamUrl", ch.streamUrl)
                        ch.logoUrl?.takeIf { it.isNotBlank() }?.let { put("logoUrl", it) }
                        put("groupTitle", ch.groupTitle)
                        ch.tvgId?.takeIf { it.isNotBlank() }?.let { put("tvgId", it) }
                        ch.tvgName?.takeIf { it.isNotBlank() }?.let { put("tvgName", it) }
                        ch.country?.takeIf { it.isNotBlank() }?.let { put("country", it) }
                        ch.language?.takeIf { it.isNotBlank() }?.let { put("language", it) }
                        ch.vlcUserAgent?.takeIf { it.isNotBlank() }?.let { put("vlcUserAgent", it) }
                        ch.vlcReferer?.takeIf { it.isNotBlank() }?.let { put("vlcReferer", it) }
                        ch.vlcOrigin?.takeIf { it.isNotBlank() }?.let { put("vlcOrigin", it) }
                        ch.drmLicenseType?.takeIf { it.isNotBlank() }?.let { put("drmLicenseType", it) }
                        ch.drmLicenseKey?.takeIf { it.isNotBlank() }?.let { put("drmLicenseKey", it) }
                        put("orderIndex", ch.orderIndex)
                    }
                )
            }
            localArr.put(
                JSONObject().apply {
                    put("name", pl.name)
                    put("sourceUri", pl.sourceUri)
                    pl.epgUrl?.takeIf { it.isNotBlank() }?.let { put("epgUrl", it) }
                    pl.userAgent?.takeIf { it.isNotBlank() }?.let { put("userAgent", it) }
                    pl.referer?.takeIf { it.isNotBlank() }?.let { put("referer", it) }
                    pl.authHeader?.takeIf { it.isNotBlank() }?.let { put("authHeader", it) }
                    pl.customHeadersRaw?.takeIf { it.isNotBlank() }?.let { put("customHeadersRaw", it) }
                    put("isFavorite", pl.isFavorite)
                    put("createdAt", pl.createdAt)
                    put("channels", channelsArr)
                }
            )
        }

        val iptvFavArr = JSONArray()
        backup.iptvFavorites.forEach { fav ->
            iptvFavArr.put(
                JSONObject().apply {
                    put("streamUrl", fav.streamUrl)
                    put("channelKey", fav.channelKey)
                    put("name", fav.name)
                    fav.playlistSourceUri?.takeIf { it.isNotBlank() }?.let { put("playlistSourceUri", it) }
                    fav.logoUrl?.takeIf { it.isNotBlank() }?.let { put("logoUrl", it) }
                    put("groupTitle", fav.groupTitle)
                    fav.tvgId?.takeIf { it.isNotBlank() }?.let { put("tvgId", it) }
                    fav.country?.takeIf { it.isNotBlank() }?.let { put("country", it) }
                    fav.language?.takeIf { it.isNotBlank() }?.let { put("language", it) }
                    fav.drmLicenseType?.takeIf { it.isNotBlank() }?.let { put("drmLicenseType", it) }
                    fav.drmLicenseKey?.takeIf { it.isNotBlank() }?.let { put("drmLicenseKey", it) }
                    put("addedAt", fav.addedAt)
                }
            )
        }

        val iptvRecentArr = JSONArray()
        backup.iptvRecentChannels.forEach { rec ->
            iptvRecentArr.put(
                JSONObject().apply {
                    put("streamUrl", rec.streamUrl)
                    put("channelKey", rec.channelKey)
                    put("name", rec.name)
                    rec.playlistSourceUri?.takeIf { it.isNotBlank() }?.let { put("playlistSourceUri", it) }
                    rec.logoUrl?.takeIf { it.isNotBlank() }?.let { put("logoUrl", it) }
                    put("groupTitle", rec.groupTitle)
                    rec.tvgId?.takeIf { it.isNotBlank() }?.let { put("tvgId", it) }
                    rec.country?.takeIf { it.isNotBlank() }?.let { put("country", it) }
                    rec.language?.takeIf { it.isNotBlank() }?.let { put("language", it) }
                    rec.drmLicenseType?.takeIf { it.isNotBlank() }?.let { put("drmLicenseType", it) }
                    rec.drmLicenseKey?.takeIf { it.isNotBlank() }?.let { put("drmLicenseKey", it) }
                    put("watchedAt", rec.watchedAt)
                }
            )
        }

        val customPlaylistsArr = JSONArray()
        backup.customPlaylists.forEach { pl ->
            val itemsArr = JSONArray()
            pl.items.forEach { item ->
                itemsArr.put(
                    JSONObject().apply {
                        put("uri", item.uri)
                        put("title", item.title)
                        put("durationMs", item.durationMs)
                        put("orderIndex", item.orderIndex)
                    }
                )
            }
            customPlaylistsArr.put(
                JSONObject().apply {
                    put("name", pl.name)
                    put("createdAt", pl.createdAt)
                    put("items", itemsArr)
                }
            )
        }

        val bookmarksArr = JSONArray()
        backup.streamBookmarks.forEach { bm ->
            bookmarksArr.put(
                JSONObject().apply {
                    put("url", bm.url)
                    put("title", bm.title)
                    put("format", bm.format)
                    bm.userAgent?.takeIf { it.isNotBlank() }?.let { put("userAgent", it) }
                    bm.referer?.takeIf { it.isNotBlank() }?.let { put("referer", it) }
                    bm.authHeader?.takeIf { it.isNotBlank() }?.let { put("authHeader", it) }
                    put("createdAt", bm.createdAt)
                }
            )
        }

        val favVideosArr = JSONArray()
        backup.favoriteVideos.forEach { fv ->
            favVideosArr.put(
                JSONObject().apply {
                    put("uri", fv.uri)
                    put("title", fv.title)
                    put("durationMs", fv.durationMs)
                    fv.resolution?.takeIf { it.isNotBlank() }?.let { put("resolution", it) }
                    put("isStream", fv.isStream)
                    put("addedAt", fv.addedAt)
                }
            )
        }

        val historyArr = JSONArray()
        backup.watchHistory.forEach { h ->
            historyArr.put(
                JSONObject().apply {
                    put("uri", h.uri)
                    put("title", h.title)
                    put("durationMs", h.durationMs)
                    put("lastPositionMs", h.lastPositionMs)
                    put("updatedAt", h.updatedAt)
                    put("isCompleted", h.isCompleted)
                    h.mimeType?.takeIf { it.isNotBlank() }?.let { put("mimeType", it) }
                    h.thumbnailUri?.takeIf { it.isNotBlank() }?.let { put("thumbnailUri", it) }
                    put("isStream", h.isStream)
                }
            )
        }

        val root = JSONObject().apply {
            put("schemaVersion", LIBRARY_SCHEMA_VERSION)
            put("type", TYPE_LIBRARY_BACKUP)
            put("appVersion", BuildConfig.VERSION_NAME)
            put("exportedAt", exportedAtMs)
            put("playlists", remoteArr)
            put("localIptvPlaylists", localArr)
            put("iptvFavorites", iptvFavArr)
            put("iptvRecentChannels", iptvRecentArr)
            put("customPlaylists", customPlaylistsArr)
            put("streamBookmarks", bookmarksArr)
            put("favoriteVideos", favVideosArr)
            put("watchHistory", historyArr)
        }
        return root.toString(2).replace("\\/", "/")
    }

    /**
     * Decodes a full v2 `prismplay_library_backup` JSON document, while remaining
     * backward compatible with v1 `prismplay_m3u_links` JSON, raw JSON arrays, and
     * plain-text URL lists.
     */
    fun decodeLibraryBackup(rawContent: String): Result<PrismLibraryBackup> {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Selected backup file is empty."))
        }

        if (trimmed.startsWith("{")) {
            val root = try {
                JSONObject(trimmed)
            } catch (e: Exception) {
                return Result.failure(
                    IllegalArgumentException("Invalid backup JSON format: ${e.message ?: "parse error"}")
                )
            }

            val isV2Library = root.optString("type") == TYPE_LIBRARY_BACKUP ||
                root.has("localIptvPlaylists") ||
                root.has("iptvFavorites") ||
                root.has("iptvRecentChannels") ||
                root.has("customPlaylists") ||
                root.has("streamBookmarks") ||
                root.has("favoriteVideos") ||
                root.has("watchHistory")

            if (isV2Library) {
                return try {
                    val backup = PrismLibraryBackup(
                        remotePlaylists = parseRemotePlaylists(root.optJSONArray("playlists")),
                        localIptvPlaylists = parseLocalIptvPlaylists(root.optJSONArray("localIptvPlaylists")),
                        iptvFavorites = parseIptvFavorites(root.optJSONArray("iptvFavorites")),
                        iptvRecentChannels = parseIptvRecents(root.optJSONArray("iptvRecentChannels")),
                        customPlaylists = parseCustomPlaylists(root.optJSONArray("customPlaylists")),
                        streamBookmarks = parseStreamBookmarks(root.optJSONArray("streamBookmarks")),
                        favoriteVideos = parseFavoriteVideos(root.optJSONArray("favoriteVideos")),
                        watchHistory = parseWatchHistory(root.optJSONArray("watchHistory"))
                    )
                    if (backup.isEmpty()) {
                        Result.failure(
                            IllegalArgumentException(
                                "No valid playlists, channels, bookmarks, favorites, or history found in backup file."
                            )
                        )
                    } else {
                        Result.success(backup)
                    }
                } catch (e: Exception) {
                    Result.failure(
                        IllegalArgumentException("Could not parse library backup file: ${e.message ?: "invalid JSON"}")
                    )
                }
            }
        }

        // Backward-compatible fallback for v1 prismplay_m3u_links JSON, raw arrays, or plain text
        return PrismBackupSerializer.decodeM3uLinks(rawContent)
            .map { links -> PrismLibraryBackup(remotePlaylists = links) }
    }

    private fun parseRemotePlaylists(arr: JSONArray?): List<M3uPlaylistLinkBackup> {
        if (arr == null) return emptyList()
        val out = mutableListOf<M3uPlaylistLinkBackup>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val url = item.optString("url", "")
                .ifBlank { item.optString("sourceUri", "") }
                .ifBlank { item.optString("link", "") }
                .trim()
            if (IptvM3uParser.isSafeHttpUrl(url)) {
                out.add(
                    M3uPlaylistLinkBackup(
                        name = item.optString("name", "").trim(),
                        url = url,
                        epgUrl = item.optNullableString("epgUrl"),
                        userAgent = item.optNullableString("userAgent"),
                        referer = item.optNullableString("referer"),
                        authHeader = item.optNullableString("authHeader"),
                        customHeadersRaw = item.optNullableString("customHeadersRaw"),
                        isFavorite = item.optBoolean("isFavorite", false)
                    )
                )
            }
        }
        return PrismBackupSerializer.deduplicateLinks(out)
    }

    private fun parseLocalIptvPlaylists(arr: JSONArray?): List<LocalIptvPlaylistBackup> {
        if (arr == null) return emptyList()
        val out = mutableListOf<LocalIptvPlaylistBackup>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            val sourceUri = obj.optString("sourceUri", "").trim()
            if (name.isEmpty() && sourceUri.isEmpty()) continue
            val channelsArr = obj.optJSONArray("channels")
            val channels = mutableListOf<IptvChannelBackup>()
            if (channelsArr != null) {
                for (j in 0 until channelsArr.length()) {
                    val ch = channelsArr.optJSONObject(j) ?: continue
                    val streamUrl = ch.optString("streamUrl", "").trim()
                    if (streamUrl.isEmpty()) continue
                    channels.add(
                        IptvChannelBackup(
                            channelKey = ch.optString("channelKey", "").trim().ifEmpty { streamUrl },
                            name = ch.optString("name", "").trim().ifEmpty { streamUrl },
                            streamUrl = streamUrl,
                            logoUrl = ch.optNullableString("logoUrl"),
                            groupTitle = ch.optString("groupTitle", "Uncategorized").trim().ifEmpty { "Uncategorized" },
                            tvgId = ch.optNullableString("tvgId"),
                            tvgName = ch.optNullableString("tvgName"),
                            country = ch.optNullableString("country"),
                            language = ch.optNullableString("language"),
                            vlcUserAgent = ch.optNullableString("vlcUserAgent"),
                            vlcReferer = ch.optNullableString("vlcReferer"),
                            vlcOrigin = ch.optNullableString("vlcOrigin"),
                            drmLicenseType = ch.optNullableString("drmLicenseType"),
                            drmLicenseKey = ch.optNullableString("drmLicenseKey"),
                            orderIndex = ch.optInt("orderIndex", j)
                        )
                    )
                }
            }
            out.add(
                LocalIptvPlaylistBackup(
                    name = name.ifEmpty { "Imported Local Playlist" },
                    sourceUri = sourceUri,
                    epgUrl = obj.optNullableString("epgUrl"),
                    userAgent = obj.optNullableString("userAgent"),
                    referer = obj.optNullableString("referer"),
                    authHeader = obj.optNullableString("authHeader"),
                    customHeadersRaw = obj.optNullableString("customHeadersRaw"),
                    isFavorite = obj.optBoolean("isFavorite", false),
                    createdAt = obj.optLong("createdAt", 0L),
                    channels = channels
                )
            )
        }
        return out
    }

    private fun parseIptvFavorites(arr: JSONArray?): List<IptvFavoriteBackup> {
        if (arr == null) return emptyList()
        val out = mutableListOf<IptvFavoriteBackup>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val streamUrl = obj.optString("streamUrl", "").trim()
            if (streamUrl.isEmpty()) continue
            out.add(
                IptvFavoriteBackup(
                    streamUrl = streamUrl,
                    channelKey = obj.optString("channelKey", "").trim().ifEmpty { streamUrl },
                    name = obj.optString("name", "").trim().ifEmpty { streamUrl },
                    playlistSourceUri = obj.optNullableString("playlistSourceUri"),
                    logoUrl = obj.optNullableString("logoUrl"),
                    groupTitle = obj.optString("groupTitle", "Uncategorized").trim().ifEmpty { "Uncategorized" },
                    tvgId = obj.optNullableString("tvgId"),
                    country = obj.optNullableString("country"),
                    language = obj.optNullableString("language"),
                    drmLicenseType = obj.optNullableString("drmLicenseType"),
                    drmLicenseKey = obj.optNullableString("drmLicenseKey"),
                    addedAt = obj.optLong("addedAt", 0L)
                )
            )
        }
        return out
    }

    private fun parseIptvRecents(arr: JSONArray?): List<IptvRecentChannelBackup> {
        if (arr == null) return emptyList()
        val out = mutableListOf<IptvRecentChannelBackup>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val streamUrl = obj.optString("streamUrl", "").trim()
            if (streamUrl.isEmpty()) continue
            out.add(
                IptvRecentChannelBackup(
                    streamUrl = streamUrl,
                    channelKey = obj.optString("channelKey", "").trim().ifEmpty { streamUrl },
                    name = obj.optString("name", "").trim().ifEmpty { streamUrl },
                    playlistSourceUri = obj.optNullableString("playlistSourceUri"),
                    logoUrl = obj.optNullableString("logoUrl"),
                    groupTitle = obj.optString("groupTitle", "Uncategorized").trim().ifEmpty { "Uncategorized" },
                    tvgId = obj.optNullableString("tvgId"),
                    country = obj.optNullableString("country"),
                    language = obj.optNullableString("language"),
                    drmLicenseType = obj.optNullableString("drmLicenseType"),
                    drmLicenseKey = obj.optNullableString("drmLicenseKey"),
                    watchedAt = obj.optLong("watchedAt", 0L)
                )
            )
        }
        return out
    }

    private fun parseCustomPlaylists(arr: JSONArray?): List<CustomPlaylistBackup> {
        if (arr == null) return emptyList()
        val out = mutableListOf<CustomPlaylistBackup>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            if (name.isEmpty()) continue
            val itemsArr = obj.optJSONArray("items")
            val items = mutableListOf<CustomPlaylistItemBackup>()
            if (itemsArr != null) {
                for (j in 0 until itemsArr.length()) {
                    val item = itemsArr.optJSONObject(j) ?: continue
                    val uri = item.optString("uri", "").trim()
                    if (uri.isEmpty()) continue
                    items.add(
                        CustomPlaylistItemBackup(
                            uri = uri,
                            title = item.optString("title", "").trim().ifEmpty { uri },
                            durationMs = item.optLong("durationMs", 0L).coerceAtLeast(0L),
                            orderIndex = item.optInt("orderIndex", j)
                        )
                    )
                }
            }
            out.add(
                CustomPlaylistBackup(
                    name = name,
                    createdAt = obj.optLong("createdAt", 0L),
                    items = items
                )
            )
        }
        return out
    }

    private fun parseStreamBookmarks(arr: JSONArray?): List<StreamBookmarkBackup> {
        if (arr == null) return emptyList()
        val out = mutableListOf<StreamBookmarkBackup>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url", "").trim()
            if (url.isEmpty()) continue
            out.add(
                StreamBookmarkBackup(
                    url = url,
                    title = obj.optString("title", "").trim().ifEmpty { url },
                    format = obj.optString("format", "AUTO").trim().ifEmpty { "AUTO" },
                    userAgent = obj.optNullableString("userAgent"),
                    referer = obj.optNullableString("referer"),
                    authHeader = obj.optNullableString("authHeader"),
                    createdAt = obj.optLong("createdAt", 0L)
                )
            )
        }
        return out
    }

    private fun parseFavoriteVideos(arr: JSONArray?): List<FavoriteVideoBackup> {
        if (arr == null) return emptyList()
        val out = mutableListOf<FavoriteVideoBackup>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val uri = obj.optString("uri", "").trim()
            if (uri.isEmpty()) continue
            out.add(
                FavoriteVideoBackup(
                    uri = uri,
                    title = obj.optString("title", "").trim().ifEmpty { uri },
                    durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                    resolution = obj.optNullableString("resolution"),
                    isStream = obj.optBoolean("isStream", false),
                    addedAt = obj.optLong("addedAt", 0L)
                )
            )
        }
        return out
    }

    private fun parseWatchHistory(arr: JSONArray?): List<WatchHistoryBackup> {
        if (arr == null) return emptyList()
        val out = mutableListOf<WatchHistoryBackup>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val uri = obj.optString("uri", "").trim()
            if (uri.isEmpty()) continue
            out.add(
                WatchHistoryBackup(
                    uri = uri,
                    title = obj.optString("title", "").trim().ifEmpty { uri },
                    durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                    lastPositionMs = obj.optLong("lastPositionMs", 0L).coerceAtLeast(0L),
                    updatedAt = obj.optLong("updatedAt", 0L),
                    isCompleted = obj.optBoolean("isCompleted", false),
                    mimeType = obj.optNullableString("mimeType"),
                    thumbnailUri = obj.optNullableString("thumbnailUri"),
                    isStream = obj.optBoolean("isStream", false)
                )
            )
        }
        return out
    }

    private fun JSONObject.optNullableString(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, "").trim().takeIf { it.isNotEmpty() }
    }
}
