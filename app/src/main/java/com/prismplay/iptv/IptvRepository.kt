package com.prismplay.iptv

import android.content.Context
import android.net.Uri
import com.prismplay.data.backup.M3uLinksImportSummary
import com.prismplay.data.backup.M3uPlaylistLinkBackup
import com.prismplay.data.backup.PrismBackupSerializer
import com.prismplay.data.local.ApexPlayerDatabase
import com.prismplay.data.local.IptvDao
import com.prismplay.data.model.IptvCategoryCount
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.data.model.IptvSourceType
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import com.prismplay.diagnostics.UriSanitizer
import com.prismplay.streaming.StreamingHttpClientFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

sealed class IptvOperationResult<out T> {
    data class Success<T>(val data: T, val message: String? = null) : IptvOperationResult<T>()
    data class Failure(val errorMessage: String) : IptvOperationResult<Nothing>()
}

data class IptvBatchRefreshSummary(
    val totalCount: Int,
    val successCount: Int,
    val failedNames: List<String> = emptyList(),
    val firstErrorMessage: String? = null
) {
    val failedCount: Int get() = failedNames.size
}

sealed class IptvFetchResult {
    data class Success(val stream: InputStream, val closeable: AutoCloseable) : IptvFetchResult()
    data class HttpError(val code: Int, val message: String) : IptvFetchResult()
    data class NetworkError(val message: String) : IptvFetchResult()
}

interface IptvHttpFetcher {
    fun openStream(url: String, headers: Map<String, String>, maxBytes: Long): IptvFetchResult
}

class OkHttpIptvFetcher(
    private val client: OkHttpClient = StreamingHttpClientFactory.baseClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) : IptvHttpFetcher {

    override fun openStream(url: String, headers: Map<String, String>, maxBytes: Long): IptvFetchResult {
        if (!IptvM3uParser.isSafeHttpUrl(url)) {
            return IptvFetchResult.NetworkError("URL must start with http:// or https://")
        }
        val reqBuilder = Request.Builder().url(url)
        var hasUserAgent = false
        headers.forEach { (k, v) ->
            val key = k.trim()
            val value = v.trim()
            if (
                key.isNotEmpty() &&
                value.isNotEmpty() &&
                !key.contains('\n') && !key.contains('\r') &&
                !value.contains('\n') && !value.contains('\r')
            ) {
                if (key.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
                reqBuilder.header(key, value)
            }
        }
        if (!hasUserAgent) {
            reqBuilder.header("User-Agent", "PrismPlay/${com.prismplay.BuildConfig.VERSION_NAME} (Android IPTV)")
        }

        return try {
            val response = client.newCall(reqBuilder.build()).execute()
            if (!response.isSuccessful) {
                val code = response.code
                response.close()
                val msg = when {
                    code == 401 || code == 403 ->
                        "Authentication required or access denied (HTTP $code). Verify your headers or credentials."
                    code == 404 || code == 410 ->
                        "Playlist or EPG source not found or expired (HTTP $code)."
                    code in 500..599 ->
                        "Remote IPTV server error (HTTP $code). Please try again later."
                    else ->
                        "Server rejected request (HTTP $code)."
                }
                IptvFetchResult.HttpError(code, msg)
            } else {
                val body = response.body
                if (body == null) {
                    response.close()
                    IptvFetchResult.NetworkError("Server returned an empty response.")
                } else {
                    IptvFetchResult.Success(
                        stream = BoundedInputStream(body.byteStream(), maxBytes),
                        closeable = response
                    )
                }
            }
        } catch (_: UnknownHostException) {
            IptvFetchResult.NetworkError("Unable to resolve host. Check your internet connection and URL.")
        } catch (_: SocketTimeoutException) {
            IptvFetchResult.NetworkError("Connection timed out while contacting the IPTV server.")
        } catch (e: IOException) {
            IptvFetchResult.NetworkError("Network error: ${e.message ?: "unable to reach server"}.")
        } catch (e: IllegalArgumentException) {
            IptvFetchResult.NetworkError("Invalid URL format.")
        }
    }
}

private class BoundedInputStream(
    delegate: InputStream,
    private val maxBytes: Long
) : FilterInputStream(delegate) {
    private var bytesRead = 0L

    override fun read(): Int {
        if (bytesRead >= maxBytes) return -1
        val b = super.read()
        if (b != -1) bytesRead++
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (bytesRead >= maxBytes) return -1
        val allowed = minOf(len.toLong(), maxBytes - bytesRead).toInt()
        val count = super.read(b, off, allowed)
        if (count > 0) bytesRead += count
        return count
    }
}

class IptvRepository(
    private val context: Context,
    private val iptvDao: IptvDao = ApexPlayerDatabase.getDatabase(context).iptvDao(),
    private val httpFetcher: IptvHttpFetcher = OkHttpIptvFetcher(),
    private val streamProber: IptvStreamProber = OkHttpIptvStreamProber(),
    private val quarantineStore: IptvQuarantineStore = IptvQuarantineStore(context)
) {
    companion object {
        private const val MAX_M3U_BYTES = 35L * 1024L * 1024L // 35 MB
        private const val MAX_EPG_BYTES = 50L * 1024L * 1024L // 50 MB

        /**
         * Parses newline-separated `Header-Name: Value` lines safely.
         */
        fun parseCustomHeadersRaw(raw: String?): Map<String, String> {
            if (raw.isNullOrBlank()) return emptyMap()
            val result = LinkedHashMap<String, String>()
            raw.lineSequence().forEach { line ->
                val trimmed = line.trim()
                val colonIdx = trimmed.indexOf(':')
                if (colonIdx > 0) {
                    val key = trimmed.substring(0, colonIdx).trim()
                    val value = trimmed.substring(colonIdx + 1).trim()
                    if (key.isNotEmpty() && value.isNotEmpty()) {
                        result[key] = value
                    }
                }
            }
            return result
        }

        /**
         * Builds request headers for fetching a playlist or EPG feed.
         */
        fun buildRequestHeaders(
            userAgent: String? = null,
            referer: String? = null,
            authHeader: String? = null,
            customHeadersRaw: String? = null
        ): Map<String, String> {
            val headers = LinkedHashMap<String, String>()
            headers.putAll(parseCustomHeadersRaw(customHeadersRaw))
            if (!userAgent.isNullOrBlank()) headers["User-Agent"] = userAgent.trim()
            if (!referer.isNullOrBlank()) headers["Referer"] = referer.trim()
            if (!authHeader.isNullOrBlank()) headers["Authorization"] = authHeader.trim()
            return headers
        }

        /**
         * Merges playlist-level headers with channel-level #EXTVLCOPT / inline overrides
         * for playback via the existing Media3 player.
         */
        fun buildPlaybackHeaders(
            playlist: IptvPlaylistEntity?,
            channel: IptvChannelEntity?
        ): Map<String, String> {
            val merged = LinkedHashMap<String, String>()
            if (playlist != null) {
                merged.putAll(
                    buildRequestHeaders(
                        userAgent = playlist.userAgent,
                        referer = playlist.referer,
                        authHeader = playlist.authHeader,
                        customHeadersRaw = playlist.customHeadersRaw
                    )
                )
            }
            if (channel != null) {
                if (!channel.vlcUserAgent.isNullOrBlank()) {
                    merged["User-Agent"] = channel.vlcUserAgent.trim()
                }
                if (!channel.vlcReferer.isNullOrBlank()) {
                    merged["Referer"] = channel.vlcReferer.trim()
                }
                if (!channel.vlcOrigin.isNullOrBlank()) {
                    merged["Origin"] = channel.vlcOrigin.trim()
                }
            }
            return merged
        }
    }

    private val inFlightRefreshes = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
    private val inFlightEpgRefreshes = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()

    val playlists: Flow<List<IptvPlaylistEntity>> = iptvDao.getAllPlaylists()
    val favoritePlaylists: Flow<List<IptvPlaylistEntity>> = iptvDao.getFavoritePlaylists()
    val allChannels: Flow<List<IptvChannelEntity>> = iptvDao.observeAllChannelsSafely()
    val favorites: Flow<List<IptvFavoriteEntity>> = iptvDao.getAllFavorites()
    val recentChannels: Flow<List<IptvRecentChannelEntity>> = iptvDao.getRecentChannels()
    val quarantinedChannels: kotlinx.coroutines.flow.StateFlow<List<QuarantinedIptvChannel>> =
        quarantineStore.quarantinedChannels

    suspend fun setPlaylistFavorite(playlistId: Long, isFavorite: Boolean) {
        iptvDao.setPlaylistFavorite(playlistId, isFavorite)
    }

    fun getChannelsForPlaylist(playlistId: Long): Flow<List<IptvChannelEntity>> =
        iptvDao.observeChannelsForPlaylistSafely(playlistId)

    fun getCategoriesForPlaylist(playlistId: Long): Flow<List<IptvCategoryCount>> =
        iptvDao.getCategoriesForPlaylist(playlistId)

    fun getUpcomingEpgPrograms(fromTimeMs: Long): Flow<List<IptvEpgProgramEntity>> =
        iptvDao.observeUpcomingEpgSafely(fromTimeMs)

    suspend fun getPlaylistById(playlistId: Long): IptvPlaylistEntity? =
        iptvDao.getPlaylistById(playlistId)

    suspend fun getAllPlaylistsOnce(): List<IptvPlaylistEntity> =
        iptvDao.getAllPlaylistsOnce()

    suspend fun findChannelByStreamUrl(streamUrl: String): IptvChannelEntity? =
        iptvDao.findChannelByStreamUrl(streamUrl)

    /**
     * Adds a remote IPTV `.m3u` / `.m3u8` subscription URL, downloads and parses channels on Dispatchers.IO,
     * and persists the playlist and channels to Room.
     */
    suspend fun addRemotePlaylist(
        name: String,
        url: String,
        userAgent: String? = null,
        referer: String? = null,
        authHeader: String? = null,
        customHeadersRaw: String? = null,
        epgUrl: String? = null
    ): IptvOperationResult<IptvPlaylistEntity> = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (!IptvM3uParser.isSafeHttpUrl(cleanUrl)) {
            return@withContext IptvOperationResult.Failure("Enter a valid http:// or https:// playlist URL.")
        }

        val cleanName = name.trim().ifEmpty { derivePlaylistNameFromUrl(cleanUrl) }
        val cleanEpg = epgUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanEpg != null && !IptvM3uParser.isSafeHttpUrl(cleanEpg)) {
            return@withContext IptvOperationResult.Failure("EPG URL must start with http:// or https://.")
        }

        val headers = buildRequestHeaders(userAgent, referer, authHeader, customHeadersRaw)
        AppLogger.info(
            category = LogCategory.STREAMING,
            component = "IPTV",
            message = "Fetching remote IPTV playlist",
            details = "url=${UriSanitizer.sanitizeUrl(cleanUrl)}, headers=${UriSanitizer.summarizeHeaderNames(headers)}"
        )

        val fetchResult = httpFetcher.openStream(cleanUrl, headers, MAX_M3U_BYTES)
        val parsed = when (fetchResult) {
            is IptvFetchResult.HttpError -> return@withContext IptvOperationResult.Failure(fetchResult.message)
            is IptvFetchResult.NetworkError -> return@withContext IptvOperationResult.Failure(fetchResult.message)
            is IptvFetchResult.Success -> {
                fetchResult.closeable.use {
                    IptvM3uParser.parse(fetchResult.stream, playlistId = 0L)
                }
            }
        }

        when (parsed) {
            is IptvM3uParseResult.Error -> {
                IptvOperationResult.Failure(parsed.message)
            }

            is IptvM3uParseResult.Success -> {
                val now = System.currentTimeMillis()
                val resolvedEpg = cleanEpg ?: parsed.epgUrl
                val existingSameSource = iptvDao.getAllPlaylistsOnce().firstOrNull {
                    it.sourceType == IptvSourceType.REMOTE_URL &&
                        it.sourceUri.trim().equals(cleanUrl, ignoreCase = true)
                }
                val targetId: Long
                val saved: IptvPlaylistEntity
                if (existingSameSource != null) {
                    targetId = existingSameSource.id
                    iptvDao.renamePlaylist(targetId, cleanName)
                    iptvDao.updatePlaylistConfig(
                        playlistId = targetId,
                        userAgent = userAgent?.trim()?.takeIf { it.isNotEmpty() },
                        referer = referer?.trim()?.takeIf { it.isNotEmpty() },
                        authHeader = authHeader?.trim()?.takeIf { it.isNotEmpty() },
                        customHeadersRaw = customHeadersRaw?.trim()?.takeIf { it.isNotEmpty() },
                        epgUrl = resolvedEpg
                    )
                    val boundChannels = parsed.channels.map { it.copy(playlistId = targetId) }
                    iptvDao.replaceChannelsForPlaylist(targetId, boundChannels)
                    iptvDao.markPlaylistRefreshed(targetId, boundChannels.size, now)
                    saved = existingSameSource.copy(
                        name = cleanName,
                        userAgent = userAgent?.trim()?.takeIf { it.isNotEmpty() },
                        referer = referer?.trim()?.takeIf { it.isNotEmpty() },
                        authHeader = authHeader?.trim()?.takeIf { it.isNotEmpty() },
                        customHeadersRaw = customHeadersRaw?.trim()?.takeIf { it.isNotEmpty() },
                        epgUrl = resolvedEpg,
                        channelCount = boundChannels.size,
                        lastRefreshedAt = now,
                        lastError = null
                    )
                } else {
                    val entity = IptvPlaylistEntity(
                        name = cleanName,
                        sourceType = IptvSourceType.REMOTE_URL,
                        sourceUri = cleanUrl,
                        userAgent = userAgent?.trim()?.takeIf { it.isNotEmpty() },
                        referer = referer?.trim()?.takeIf { it.isNotEmpty() },
                        authHeader = authHeader?.trim()?.takeIf { it.isNotEmpty() },
                        customHeadersRaw = customHeadersRaw?.trim()?.takeIf { it.isNotEmpty() },
                        epgUrl = resolvedEpg,
                        channelCount = parsed.channels.size,
                        lastRefreshedAt = now,
                        lastError = null,
                        createdAt = now
                    )
                    targetId = iptvDao.insertPlaylist(entity)
                    val boundChannels = parsed.channels.map { it.copy(playlistId = targetId) }
                    iptvDao.replaceChannelsForPlaylist(targetId, boundChannels)
                    saved = entity.copy(id = targetId)
                }

                AppLogger.info(
                    category = LogCategory.STREAMING,
                    component = "IPTV",
                    message = "Imported remote IPTV playlist",
                    details = "channels=${parsed.channels.size}, hasEpg=${!resolvedEpg.isNullOrBlank()}"
                )
                IptvOperationResult.Success(
                    data = saved,
                    message = "Loaded ${parsed.channels.size} channels from \"$cleanName\""
                )
            }
        }
    }

    /**
     * Imports a local `.m3u` / `.m3u8` file selected via Storage Access Framework.
     */
    suspend fun importLocalPlaylist(
        name: String,
        contentUri: Uri,
        userAgent: String? = null,
        referer: String? = null,
        authHeader: String? = null,
        customHeadersRaw: String? = null,
        epgUrl: String? = null
    ): IptvOperationResult<IptvPlaylistEntity> = withContext(Dispatchers.IO) {
        val stream = try {
            context.contentResolver.openInputStream(contentUri)
        } catch (e: Exception) {
            null
        } ?: return@withContext IptvOperationResult.Failure(
            "Unable to open selected local playlist file. Please try selecting it again."
        )

        importFromStream(
            name = name,
            sourceType = IptvSourceType.LOCAL_FILE,
            sourceUri = contentUri.toString(),
            inputStream = stream,
            userAgent = userAgent,
            referer = referer,
            authHeader = authHeader,
            customHeadersRaw = customHeadersRaw,
            epgUrl = epgUrl
        )
    }

    /**
     * Imports an IPTV playlist directly from an [InputStream] (used by local file import and unit tests).
     */
    suspend fun importFromStream(
        name: String,
        sourceType: String,
        sourceUri: String,
        inputStream: InputStream,
        userAgent: String? = null,
        referer: String? = null,
        authHeader: String? = null,
        customHeadersRaw: String? = null,
        epgUrl: String? = null
    ): IptvOperationResult<IptvPlaylistEntity> = withContext(Dispatchers.IO) {
        val cleanName = name.trim().ifEmpty { derivePlaylistNameFromUrl(sourceUri) }
        val cleanEpg = epgUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanEpg != null && !IptvM3uParser.isSafeHttpUrl(cleanEpg)) {
            return@withContext IptvOperationResult.Failure("EPG URL must start with http:// or https://.")
        }

        val parsed = BoundedInputStream(inputStream, MAX_M3U_BYTES).use { stream ->
            IptvM3uParser.parse(stream, playlistId = 0L)
        }

        when (parsed) {
            is IptvM3uParseResult.Error -> IptvOperationResult.Failure(parsed.message)
            is IptvM3uParseResult.Success -> {
                val now = System.currentTimeMillis()
                val resolvedEpg = cleanEpg ?: parsed.epgUrl
                val existingSameSource = iptvDao.getAllPlaylistsOnce().firstOrNull {
                    it.sourceType == sourceType &&
                        it.sourceUri.trim().equals(sourceUri.trim(), ignoreCase = true)
                }
                if (existingSameSource != null) {
                    val targetId = existingSameSource.id
                    iptvDao.renamePlaylist(targetId, cleanName)
                    iptvDao.updatePlaylistConfig(
                        playlistId = targetId,
                        userAgent = userAgent?.trim()?.takeIf { it.isNotEmpty() },
                        referer = referer?.trim()?.takeIf { it.isNotEmpty() },
                        authHeader = authHeader?.trim()?.takeIf { it.isNotEmpty() },
                        customHeadersRaw = customHeadersRaw?.trim()?.takeIf { it.isNotEmpty() },
                        epgUrl = resolvedEpg
                    )
                    val boundChannels = parsed.channels.map { it.copy(playlistId = targetId) }
                    iptvDao.replaceChannelsForPlaylist(targetId, boundChannels)
                    iptvDao.markPlaylistRefreshed(targetId, boundChannels.size, now)
                    IptvOperationResult.Success(
                        data = existingSameSource.copy(
                            name = cleanName,
                            epgUrl = resolvedEpg,
                            channelCount = boundChannels.size,
                            lastRefreshedAt = now,
                            lastError = null
                        ),
                        message = "Updated ${boundChannels.size} channels in \"$cleanName\""
                    )
                } else {
                    val entity = IptvPlaylistEntity(
                        name = cleanName,
                        sourceType = sourceType,
                        sourceUri = sourceUri,
                        userAgent = userAgent?.trim()?.takeIf { it.isNotEmpty() },
                        referer = referer?.trim()?.takeIf { it.isNotEmpty() },
                        authHeader = authHeader?.trim()?.takeIf { it.isNotEmpty() },
                        customHeadersRaw = customHeadersRaw?.trim()?.takeIf { it.isNotEmpty() },
                        epgUrl = resolvedEpg,
                        channelCount = parsed.channels.size,
                        lastRefreshedAt = now,
                        lastError = null,
                        createdAt = now
                    )
                    val insertedId = iptvDao.insertPlaylist(entity)
                    val boundChannels = parsed.channels.map { it.copy(playlistId = insertedId) }
                    iptvDao.replaceChannelsForPlaylist(insertedId, boundChannels)
                    IptvOperationResult.Success(
                        data = entity.copy(id = insertedId),
                        message = "Imported ${boundChannels.size} channels into \"$cleanName\""
                    )
                }
            }
        }
    }

    /**
     * Automatically checks and refreshes all saved remote M3U/M3U8 playlists when the application starts.
     * Runs with bounded concurrency so a single unresponsive URL never stalls or blocks other sources.
     * Preserves previously cached playlists in Room if refreshing fails or the device is offline.
     */
    suspend fun refreshRemotePlaylistsOnStartup(
        minIntervalMs: Long = 30_000L,
        maxConcurrency: Int = 4
    ): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val duePlaylists = try {
            iptvDao.getAllPlaylistsOnce().filter { playlist ->
                if (playlist.sourceType != IptvSourceType.REMOTE_URL) return@filter false
                val lastRefreshed = playlist.lastRefreshedAt ?: 0L
                minIntervalMs <= 0L || lastRefreshed <= 0L || (now - lastRefreshed) >= minIntervalMs
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            emptyList()
        }
        if (duePlaylists.isEmpty()) return@withContext 0

        refreshPlaylistBatch(
            targets = duePlaylists,
            preserveErrorClearWhenCached = true,
            maxConcurrency = maxConcurrency,
            onProgress = null
        ).successCount
    }

    /**
     * Refreshes all saved playlists independently with bounded concurrency so one unresponsive
     * or failing URL never blocks or stops the remaining playlists from updating.
     */
    suspend fun refreshAllPlaylists(
        preserveErrorClearWhenCached: Boolean = false,
        maxConcurrency: Int = 4,
        onProgress: ((done: Int, total: Int, playlistName: String) -> Unit)? = null
    ): IptvBatchRefreshSummary = withContext(Dispatchers.IO) {
        val allPlaylists = try {
            iptvDao.getAllPlaylistsOnce()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            return@withContext IptvBatchRefreshSummary(
                totalCount = 0,
                successCount = 0,
                firstErrorMessage = e.message ?: "Unable to load playlists."
            )
        }
        refreshPlaylistBatch(
            targets = allPlaylists,
            preserveErrorClearWhenCached = preserveErrorClearWhenCached,
            maxConcurrency = maxConcurrency,
            onProgress = onProgress
        )
    }

    private suspend fun refreshPlaylistBatch(
        targets: List<IptvPlaylistEntity>,
        preserveErrorClearWhenCached: Boolean,
        maxConcurrency: Int,
        onProgress: ((done: Int, total: Int, playlistName: String) -> Unit)?
    ): IptvBatchRefreshSummary {
        if (targets.isEmpty()) {
            return IptvBatchRefreshSummary(totalCount = 0, successCount = 0)
        }
        val semaphore = Semaphore(maxConcurrency.coerceAtLeast(1))
        val completed = AtomicInteger(0)
        val total = targets.size

        val outcomes = supervisorScope {
            targets.map { playlist ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val res = try {
                            refreshPlaylist(
                                playlistId = playlist.id,
                                preserveErrorClearWhenCached = preserveErrorClearWhenCached
                            )
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            val err = "Sync failed: ${e.message ?: "unexpected error"}"
                            if (!preserveErrorClearWhenCached) {
                                try {
                                    iptvDao.markPlaylistError(playlist.id, err)
                                } catch (_: Exception) {
                                    // Ignore secondary DB error to keep remaining playlists syncing
                                }
                            }
                            IptvOperationResult.Failure(err)
                        }
                        val done = completed.incrementAndGet()
                        onProgress?.invoke(done, total, playlist.name)
                        playlist.name to res
                    }
                }
            }.awaitAll()
        }

        val successCount = outcomes.count { it.second is IptvOperationResult.Success }
        val failures = outcomes.mapNotNull { (name, res) ->
            if (res is IptvOperationResult.Failure) name to res.errorMessage else null
        }
        return IptvBatchRefreshSummary(
            totalCount = total,
            successCount = successCount,
            failedNames = failures.map { it.first },
            firstErrorMessage = failures.firstOrNull()?.second
        )
    }

    /**
     * Refreshes an existing playlist without losing user favorites, watch history, or cached channels on failure.
     */
    suspend fun refreshPlaylist(
        playlistId: Long,
        preserveErrorClearWhenCached: Boolean = false
    ): IptvOperationResult<Int> = withContext(Dispatchers.IO) {
        val playlist = iptvDao.getPlaylistById(playlistId)
            ?: return@withContext IptvOperationResult.Failure("Playlist no longer exists.")

        if (!inFlightRefreshes.add(playlistId)) {
            return@withContext IptvOperationResult.Success(
                data = playlist.channelCount,
                message = "Playlist refresh already in progress"
            )
        }

        try {
            val parsed: IptvM3uParseResult = if (playlist.sourceType == IptvSourceType.LOCAL_FILE) {
                val stream = try {
                    context.contentResolver.openInputStream(Uri.parse(playlist.sourceUri))
                } catch (_: Exception) {
                    null
                }
                if (stream == null) {
                    val err = "Local playlist file is no longer accessible. Re-import the file."
                    if (!preserveErrorClearWhenCached) {
                        iptvDao.markPlaylistError(playlistId, err)
                    }
                    return@withContext IptvOperationResult.Failure(err)
                }
                BoundedInputStream(stream, MAX_M3U_BYTES).use {
                    IptvM3uParser.parse(it, playlistId)
                }
            } else {
                val headers = buildRequestHeaders(
                    userAgent = playlist.userAgent,
                    referer = playlist.referer,
                    authHeader = playlist.authHeader,
                    customHeadersRaw = playlist.customHeadersRaw
                )
                AppLogger.info(
                    category = LogCategory.STREAMING,
                    component = "IPTV",
                    message = "Refreshing IPTV playlist",
                    details = "url=${UriSanitizer.sanitizeUrl(playlist.sourceUri)}, headers=${UriSanitizer.summarizeHeaderNames(headers)}"
                )
                when (val fetch = httpFetcher.openStream(playlist.sourceUri, headers, MAX_M3U_BYTES)) {
                    is IptvFetchResult.HttpError -> {
                        if (!preserveErrorClearWhenCached) {
                            iptvDao.markPlaylistError(playlistId, fetch.message)
                        }
                        return@withContext IptvOperationResult.Failure(fetch.message)
                    }
                    is IptvFetchResult.NetworkError -> {
                        if (!preserveErrorClearWhenCached) {
                            iptvDao.markPlaylistError(playlistId, fetch.message)
                        }
                        return@withContext IptvOperationResult.Failure(fetch.message)
                    }
                    is IptvFetchResult.Success -> {
                        fetch.closeable.use {
                            IptvM3uParser.parse(fetch.stream, playlistId)
                        }
                    }
                }
            }

            when (parsed) {
                is IptvM3uParseResult.Error -> {
                    if (!preserveErrorClearWhenCached) {
                        iptvDao.markPlaylistError(playlistId, parsed.message)
                    }
                    IptvOperationResult.Failure(parsed.message)
                }

                is IptvM3uParseResult.Success -> {
                    val existingChannels = iptvDao.getChannelsForPlaylistOnce(playlistId)
                    val isIdenticalToCache = existingChannels.size == parsed.channels.size &&
                        existingChannels.indices.all { idx ->
                            val oldCh = existingChannels[idx]
                            val newCh = parsed.channels[idx]
                            oldCh.name == newCh.name &&
                                oldCh.streamUrl == newCh.streamUrl &&
                                oldCh.logoUrl == newCh.logoUrl &&
                                oldCh.groupTitle == newCh.groupTitle &&
                                oldCh.tvgId == newCh.tvgId &&
                                oldCh.vlcUserAgent == newCh.vlcUserAgent &&
                                oldCh.vlcReferer == newCh.vlcReferer &&
                                oldCh.vlcOrigin == newCh.vlcOrigin &&
                                oldCh.drmLicenseType == newCh.drmLicenseType &&
                                oldCh.drmLicenseKey == newCh.drmLicenseKey
                        }
                    if (!isIdenticalToCache) {
                        iptvDao.replaceChannelsForPlaylist(playlistId, parsed.channels)
                    }
                    iptvDao.markPlaylistRefreshed(
                        playlistId = playlistId,
                        channelCount = parsed.channels.size,
                        refreshedAt = System.currentTimeMillis()
                    )
                    if (playlist.epgUrl.isNullOrBlank() && !parsed.epgUrl.isNullOrBlank()) {
                        iptvDao.updatePlaylistEpgUrl(playlistId, parsed.epgUrl)
                    }
                    IptvOperationResult.Success(
                        data = parsed.channels.size,
                        message = if (isIdenticalToCache) {
                            "Playlist is up to date (${parsed.channels.size} channels)"
                        } else {
                            "Refreshed ${parsed.channels.size} channels"
                        }
                    )
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val err = "Sync failed: ${e.message ?: "unexpected error"}"
            if (!preserveErrorClearWhenCached) {
                try {
                    iptvDao.markPlaylistError(playlistId, err)
                } catch (_: Exception) {
                    // Best effort error marker
                }
            }
            IptvOperationResult.Failure(err)
        } finally {
            inFlightRefreshes.remove(playlistId)
        }
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isNotEmpty()) {
            iptvDao.renamePlaylist(playlistId, clean)
        }
    }

    suspend fun updatePlaylistConfig(
        playlistId: Long,
        userAgent: String?,
        referer: String?,
        authHeader: String?,
        customHeadersRaw: String?,
        epgUrl: String?
    ) {
        iptvDao.updatePlaylistConfig(
            playlistId = playlistId,
            userAgent = userAgent?.trim()?.takeIf { it.isNotEmpty() },
            referer = referer?.trim()?.takeIf { it.isNotEmpty() },
            authHeader = authHeader?.trim()?.takeIf { it.isNotEmpty() },
            customHeadersRaw = customHeadersRaw?.trim()?.takeIf { it.isNotEmpty() },
            epgUrl = epgUrl?.trim()?.takeIf { it.isNotEmpty() }
        )
    }

    /**
     * Updates an existing playlist's remote M3U/M3U8 source URL while preserving its ID,
     * headers, EPG configuration, and saved favorite channels, optionally syncing immediately.
     */
    suspend fun updatePlaylistLink(
        playlistId: Long,
        newUrl: String,
        refreshNow: Boolean = true
    ): IptvOperationResult<Int> = withContext(Dispatchers.IO) {
        val cleanUrl = newUrl.trim()
        if (!IptvM3uParser.isSafeHttpUrl(cleanUrl)) {
            return@withContext IptvOperationResult.Failure("Enter a valid http:// or https:// M3U playlist URL.")
        }
        val playlist = iptvDao.getPlaylistById(playlistId)
            ?: return@withContext IptvOperationResult.Failure("Playlist no longer exists.")

        iptvDao.updatePlaylistSourceUri(
            playlistId = playlistId,
            newSourceUri = cleanUrl,
            sourceType = IptvSourceType.REMOTE_URL
        )
        AppLogger.info(
            category = LogCategory.STREAMING,
            component = "IPTV",
            message = "Updated IPTV playlist M3U link",
            details = "playlistId=$playlistId, url=${UriSanitizer.sanitizeUrl(cleanUrl)}"
        )

        if (!refreshNow) {
            return@withContext IptvOperationResult.Success(
                data = playlist.channelCount,
                message = "Updated M3U link for \"${playlist.name}\""
            )
        }

        when (val refreshRes = refreshPlaylist(playlistId)) {
            is IptvOperationResult.Success -> {
                IptvOperationResult.Success(
                    data = refreshRes.data,
                    message = "Updated M3U link and synced ${refreshRes.data} channels"
                )
            }
            is IptvOperationResult.Failure -> {
                IptvOperationResult.Failure(
                    "M3U link saved, but syncing failed: ${refreshRes.errorMessage}"
                )
            }
        }
    }

    /**
     * Serializes all saved remote M3U/M3U8 playlist links (with optional EPG & header settings) to JSON.
     */
    suspend fun exportRemotePlaylistLinksJson(): IptvOperationResult<String> = withContext(Dispatchers.IO) {
        val allPlaylists = iptvDao.getAllPlaylistsOnce()
        val remotePlaylists = allPlaylists.filter {
            it.sourceType == IptvSourceType.REMOTE_URL && IptvM3uParser.isSafeHttpUrl(it.sourceUri.trim())
        }
        if (remotePlaylists.isEmpty()) {
            return@withContext IptvOperationResult.Failure(
                "No remote M3U playlist links to export. Add an M3U URL first."
            )
        }
        val json = PrismBackupSerializer.encodeM3uLinksToJson(remotePlaylists)
        IptvOperationResult.Success(
            data = json,
            message = "Exported ${remotePlaylists.size} M3U playlist link(s)"
        )
    }

    /**
     * Imports a list of remote M3U/M3U8 playlist links. Attempts to fetch and sync each link,
     * and preserves the link entry in Room even if the server is temporarily unreachable/offline.
     */
    suspend fun importRemotePlaylistLinks(
        links: List<M3uPlaylistLinkBackup>
    ): IptvOperationResult<M3uLinksImportSummary> = withContext(Dispatchers.IO) {
        var syncedCount = 0
        var savedOfflineCount = 0
        var skippedInvalidCount = 0

        for (link in links) {
            val cleanUrl = link.url.trim()
            if (!IptvM3uParser.isSafeHttpUrl(cleanUrl)) {
                skippedInvalidCount++
                continue
            }
            val cleanName = link.name.trim().ifEmpty { derivePlaylistNameFromUrl(cleanUrl) }
            val cleanEpg = link.epgUrl?.trim()?.takeIf { it.isNotEmpty() && IptvM3uParser.isSafeHttpUrl(it) }

            val addResult = addRemotePlaylist(
                name = cleanName,
                url = cleanUrl,
                userAgent = link.userAgent,
                referer = link.referer,
                authHeader = link.authHeader,
                customHeadersRaw = link.customHeadersRaw,
                epgUrl = cleanEpg
            )
            when (addResult) {
                is IptvOperationResult.Success -> {
                    if (link.isFavorite) {
                        iptvDao.setPlaylistFavorite(addResult.data.id, true)
                    }
                    syncedCount++
                }
                is IptvOperationResult.Failure -> {
                    // Preserve imported link even if offline or server is temporarily unreachable
                    val now = System.currentTimeMillis()
                    val existing = iptvDao.getAllPlaylistsOnce().firstOrNull {
                        it.sourceType == IptvSourceType.REMOTE_URL &&
                            it.sourceUri.trim().equals(cleanUrl, ignoreCase = true)
                    }
                    if (existing != null) {
                        iptvDao.renamePlaylist(existing.id, cleanName)
                        iptvDao.updatePlaylistConfig(
                            playlistId = existing.id,
                            userAgent = link.userAgent?.trim()?.takeIf { it.isNotEmpty() },
                            referer = link.referer?.trim()?.takeIf { it.isNotEmpty() },
                            authHeader = link.authHeader?.trim()?.takeIf { it.isNotEmpty() },
                            customHeadersRaw = link.customHeadersRaw?.trim()?.takeIf { it.isNotEmpty() },
                            epgUrl = cleanEpg
                        )
                        if (link.isFavorite) {
                            iptvDao.setPlaylistFavorite(existing.id, true)
                        }
                        iptvDao.markPlaylistError(existing.id, addResult.errorMessage)
                    } else {
                        iptvDao.insertPlaylist(
                            IptvPlaylistEntity(
                                name = cleanName,
                                sourceType = IptvSourceType.REMOTE_URL,
                                sourceUri = cleanUrl,
                                userAgent = link.userAgent?.trim()?.takeIf { it.isNotEmpty() },
                                referer = link.referer?.trim()?.takeIf { it.isNotEmpty() },
                                authHeader = link.authHeader?.trim()?.takeIf { it.isNotEmpty() },
                                customHeadersRaw = link.customHeadersRaw?.trim()?.takeIf { it.isNotEmpty() },
                                epgUrl = cleanEpg,
                                channelCount = 0,
                                isFavorite = link.isFavorite,
                                lastRefreshedAt = 0L,
                                lastError = addResult.errorMessage,
                                createdAt = now
                            )
                        )
                    }
                    savedOfflineCount++
                }
            }
        }

        val summary = M3uLinksImportSummary(
            totalFound = links.size,
            syncedCount = syncedCount,
            savedOfflineCount = savedOfflineCount,
            skippedInvalidCount = skippedInvalidCount
        )
        if (summary.importedCount == 0) {
            IptvOperationResult.Failure(summary.toUserMessage())
        } else {
            IptvOperationResult.Success(summary, summary.toUserMessage())
        }
    }

    suspend fun deletePlaylist(playlistId: Long) {
        iptvDao.deletePlaylist(playlistId)
    }

    /**
     * Configures an optional XMLTV EPG URL on a playlist and fetches its guide data.
     */
    suspend fun saveAndRefreshEpg(playlistId: Long, epgUrl: String?): IptvOperationResult<Int> =
        withContext(Dispatchers.IO) {
            val clean = epgUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (clean == null) {
                iptvDao.updatePlaylistEpgUrl(playlistId, null)
                iptvDao.deleteEpgForPlaylist(playlistId)
                iptvDao.markEpgError(playlistId, null)
                return@withContext IptvOperationResult.Success(0, "EPG cleared")
            }
            if (!IptvM3uParser.isSafeHttpUrl(clean)) {
                return@withContext IptvOperationResult.Failure("EPG URL must start with http:// or https://.")
            }
            iptvDao.updatePlaylistEpgUrl(playlistId, clean)
            refreshEpg(playlistId)
        }

    /**
     * Refreshes all linked XMLTV EPG feeds independently with bounded concurrency so a single
     * unresponsive or failing guide URL never prevents other sources' guides from updating.
     */
    suspend fun refreshAllEpgFeeds(
        maxConcurrency: Int = 4,
        onProgress: ((done: Int, total: Int, playlistName: String) -> Unit)? = null
    ): IptvBatchRefreshSummary = withContext(Dispatchers.IO) {
        val targets = try {
            iptvDao.getAllPlaylistsOnce().filter { !it.epgUrl.isNullOrBlank() }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            return@withContext IptvBatchRefreshSummary(
                totalCount = 0,
                successCount = 0,
                firstErrorMessage = e.message ?: "Unable to load EPG feeds."
            )
        }
        if (targets.isEmpty()) {
            return@withContext IptvBatchRefreshSummary(totalCount = 0, successCount = 0)
        }

        val semaphore = Semaphore(maxConcurrency.coerceAtLeast(1))
        val completed = AtomicInteger(0)
        val total = targets.size

        val outcomes = supervisorScope {
            targets.map { playlist ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val res = try {
                            refreshEpg(playlist.id)
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            val err = "EPG sync failed: ${e.message ?: "unexpected error"}"
                            try {
                                iptvDao.markEpgError(playlist.id, err)
                            } catch (_: Exception) {
                                // Ignore secondary DB error to keep remaining guides syncing
                            }
                            IptvOperationResult.Failure(err)
                        }
                        val done = completed.incrementAndGet()
                        onProgress?.invoke(done, total, playlist.name)
                        playlist.name to res
                    }
                }
            }.awaitAll()
        }

        val successCount = outcomes.count { it.second is IptvOperationResult.Success }
        val failures = outcomes.mapNotNull { (name, res) ->
            if (res is IptvOperationResult.Failure) name to res.errorMessage else null
        }
        IptvBatchRefreshSummary(
            totalCount = total,
            successCount = successCount,
            failedNames = failures.map { it.first },
            firstErrorMessage = failures.firstOrNull()?.second
        )
    }

    /**
     * Fetches and parses XMLTV EPG data for a playlist, matching channels via `tvg-id`.
     */
    suspend fun refreshEpg(playlistId: Long): IptvOperationResult<Int> = withContext(Dispatchers.IO) {
        val playlist = iptvDao.getPlaylistById(playlistId)
            ?: return@withContext IptvOperationResult.Failure("Playlist no longer exists.")
        val epgUrl = playlist.epgUrl?.trim()?.takeIf { it.isNotEmpty() }
            ?: return@withContext IptvOperationResult.Failure("No EPG URL configured for this playlist.")

        if (!inFlightEpgRefreshes.add(playlistId)) {
            return@withContext IptvOperationResult.Success(
                data = 0,
                message = "TV guide refresh already in progress"
            )
        }

        try {
            val headers = buildRequestHeaders(
                userAgent = playlist.userAgent,
                referer = playlist.referer,
                authHeader = playlist.authHeader,
                customHeadersRaw = playlist.customHeadersRaw
            )
            AppLogger.info(
                category = LogCategory.STREAMING,
                component = "IPTV-EPG",
                message = "Fetching XMLTV EPG guide",
                details = "url=${UriSanitizer.sanitizeUrl(epgUrl)}, headers=${UriSanitizer.summarizeHeaderNames(headers)}"
            )

            val channels = iptvDao.getChannelsForPlaylistOnce(playlistId)
            val tvgIds = channels.mapNotNull { it.tvgId?.trim()?.takeIf { id -> id.isNotEmpty() } }.toSet()

            val programs = when (val fetch = httpFetcher.openStream(epgUrl, headers, MAX_EPG_BYTES)) {
                is IptvFetchResult.HttpError -> {
                    iptvDao.markEpgError(playlistId, fetch.message)
                    return@withContext IptvOperationResult.Failure(fetch.message)
                }
                is IptvFetchResult.NetworkError -> {
                    iptvDao.markEpgError(playlistId, fetch.message)
                    return@withContext IptvOperationResult.Failure(fetch.message)
                }
                is IptvFetchResult.Success -> {
                    try {
                        fetch.closeable.use {
                            IptvXmltvParser.parse(
                                inputStream = fetch.stream,
                                playlistId = playlistId,
                                allowedTvgIds = tvgIds.takeIf { it.isNotEmpty() }
                            )
                        }
                    } catch (e: Exception) {
                        val err = "Invalid XMLTV EPG format: ${e.message ?: "parse error"}"
                        iptvDao.markEpgError(playlistId, err)
                        return@withContext IptvOperationResult.Failure(err)
                    }
                }
            }

            iptvDao.replaceEpgForPlaylist(playlistId, programs)
            iptvDao.markEpgRefreshed(playlistId, System.currentTimeMillis())

            val message = if (programs.isEmpty()) {
                "EPG loaded, but no current/upcoming programs matched your channels' TVG IDs."
            } else {
                "Loaded ${programs.size} TV guide programs"
            }
            IptvOperationResult.Success(programs.size, message)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val err = "EPG sync failed: ${e.message ?: "unexpected error"}"
            try {
                iptvDao.markEpgError(playlistId, err)
            } catch (_: Exception) {
                // Best effort error marker
            }
            IptvOperationResult.Failure(err)
        } finally {
            inFlightEpgRefreshes.remove(playlistId)
        }
    }

    suspend fun toggleFavorite(channel: IptvChannelEntity) {
        val exists = iptvDao.isFavorite(channel.streamUrl)
        if (exists) {
            iptvDao.deleteFavoriteByUrl(channel.streamUrl)
        } else {
            iptvDao.upsertFavorite(
                IptvFavoriteEntity(
                    streamUrl = channel.streamUrl,
                    channelKey = channel.channelKey,
                    playlistId = channel.playlistId,
                    name = channel.name,
                    logoUrl = channel.logoUrl,
                    groupTitle = channel.groupTitle,
                    tvgId = channel.tvgId,
                    country = channel.country,
                    language = channel.language,
                    drmLicenseType = channel.drmLicenseType,
                    drmLicenseKey = channel.drmLicenseKey,
                    addedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun removeFavorite(streamUrl: String) {
        iptvDao.deleteFavoriteByUrl(streamUrl)
    }

    suspend fun recordWatchedChannel(channel: IptvChannelEntity) {
        iptvDao.upsertRecentChannel(
            IptvRecentChannelEntity(
                streamUrl = channel.streamUrl,
                channelKey = channel.channelKey,
                playlistId = channel.playlistId,
                name = channel.name,
                logoUrl = channel.logoUrl,
                groupTitle = channel.groupTitle,
                tvgId = channel.tvgId,
                country = channel.country,
                language = channel.language,
                drmLicenseType = channel.drmLicenseType,
                drmLicenseKey = channel.drmLicenseKey,
                watchedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeRecentChannel(streamUrl: String) {
        iptvDao.deleteRecentByUrl(streamUrl)
    }

    suspend fun clearRecentChannels() {
        iptvDao.clearRecentChannels()
    }

    /**
     * Runs a fault-tolerant verification scan across playlists and channels:
     * 1. Refreshes target playlist(s) independently so one unreachable URL never blocks others.
     * 2. Probes channels concurrently with a per-host circuit breaker so dead hosts fail fast.
     * 3. Automatically ejects unresponsive channels from `iptv_channels` (when [autoEject] is true)
     *    while keeping favorites and watch history intact and resyncing each playlist's channelCount.
     */
    suspend fun verifyAndEjectStreams(
        playlistId: Long? = null,
        refreshSourcesFirst: Boolean = true,
        timeoutMs: Long = IptvPlaylistScanEngine.DEFAULT_TIMEOUT_MS,
        maxConcurrency: Int = IptvPlaylistScanEngine.DEFAULT_CONCURRENCY,
        autoEject: Boolean = true,
        maxChannelsPerScan: Int = 400,
        hostFailureThreshold: Int = IptvPlaylistScanEngine.DEFAULT_HOST_FAILURE_THRESHOLD,
        onProgress: ((IptvScanProgress) -> Unit)? = null
    ): IptvScanReport = withContext(Dispatchers.IO) {
        val allPlaylists = try {
            iptvDao.getAllPlaylistsOnce()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            emptyList()
        }

        val targetPlaylists = if (playlistId != null) {
            allPlaylists.filter { it.id == playlistId }
        } else {
            allPlaylists
        }
        val scopeLabel = if (playlistId != null) {
            targetPlaylists.firstOrNull()?.name ?: "Selected Playlist"
        } else {
            "All Sources (${targetPlaylists.size})"
        }

        if (targetPlaylists.isEmpty()) {
            return@withContext IptvScanReport(
                scopeLabel = scopeLabel,
                scannedCount = 0,
                aliveCount = 0,
                autoEjected = autoEject
            )
        }

        val failedPlaylistNames = mutableListOf<String>()
        if (refreshSourcesFirst) {
            onProgress?.invoke(
                IptvScanProgress(
                    phase = "Checking playlist sources",
                    scanned = 0,
                    total = targetPlaylists.size,
                    aliveCount = 0,
                    ejectedCount = 0
                )
            )
            if (playlistId != null) {
                val res = refreshPlaylist(playlistId, preserveErrorClearWhenCached = false)
                if (res is IptvOperationResult.Failure) {
                    failedPlaylistNames.add(scopeLabel)
                }
            } else {
                val batch = refreshAllPlaylists(preserveErrorClearWhenCached = false) { done, total, name ->
                    onProgress?.invoke(
                        IptvScanProgress(
                            phase = "Checking playlist sources",
                            scanned = done,
                            total = total,
                            aliveCount = done,
                            ejectedCount = 0,
                            currentItem = name
                        )
                    )
                }
                failedPlaylistNames.addAll(batch.failedNames)
            }
        }

        val playlistsById = targetPlaylists.associateBy { it.id }
        val playlistNames = playlistsById.mapValues { it.value.name }

        val allTargetChannels = if (playlistId != null) {
            iptvDao.getChannelsForPlaylistOnce(playlistId)
        } else {
            targetPlaylists.flatMap { iptvDao.getChannelsForPlaylistOnce(it.id) }
        }
        val limit = maxChannelsPerScan.takeIf { it > 0 } ?: allTargetChannels.size
        val channelsToScan = allTargetChannels.take(limit)
        val skippedCount = (allTargetChannels.size - channelsToScan.size).coerceAtLeast(0)

        val scanEngine = IptvPlaylistScanEngine(
            prober = streamProber,
            hostFailureThreshold = hostFailureThreshold
        )
        val outcome = scanEngine.scanChannels(
            channels = channelsToScan,
            playlistNames = playlistNames,
            headersForChannel = { channel ->
                buildPlaybackHeaders(playlistsById[channel.playlistId], channel)
            },
            timeoutMs = timeoutMs,
            maxConcurrency = maxConcurrency,
            onProgress = onProgress
        )

        if (autoEject && outcome.ejectedStreams.isNotEmpty()) {
            val channelsById = channelsToScan.associateBy { it.id }
            val quarantinedSnapshots = outcome.ejectedStreams.mapNotNull { record ->
                val entity = channelsById[record.channelId] ?: return@mapNotNull null
                QuarantinedIptvChannel.fromChannel(
                    channel = entity,
                    playlistName = record.playlistName,
                    reason = record.reason,
                    status = record.status
                )
            }
            quarantineStore.quarantine(quarantinedSnapshots)

            val groupedIds = outcome.ejectedStreams.groupBy(
                keySelector = { it.playlistId },
                valueTransform = { it.channelId }
            )
            iptvDao.ejectChannels(groupedIds)
            AppLogger.info(
                category = LogCategory.STREAMING,
                component = "IPTV-SCAN",
                message = "Quarantined ${outcome.ejectedStreams.size} unresponsive stream(s)",
                details = "scope=$scopeLabel, alive=${outcome.aliveCount}, scanned=${outcome.scannedCount}"
            )
        }

        IptvScanReport(
            scopeLabel = scopeLabel,
            scannedCount = outcome.scannedCount,
            aliveCount = outcome.aliveCount,
            ejectedStreams = outcome.ejectedStreams,
            failedPlaylistNames = failedPlaylistNames,
            skippedCount = skippedCount,
            autoEjected = autoEject,
            wasCancelled = outcome.wasCancelled
        )
    }

    suspend fun restoreQuarantinedChannel(quarantineKey: String): IptvOperationResult<Int> =
        restoreQuarantinedByKeys(setOf(quarantineKey))

    suspend fun restoreAllQuarantinedChannels(): IptvOperationResult<Int> =
        restoreQuarantinedByKeys(quarantineStore.snapshot().map { it.quarantineKey }.toSet())

    suspend fun restoreQuarantinedByKeys(keys: Set<String>): IptvOperationResult<Int> =
        withContext(Dispatchers.IO) {
            if (keys.isEmpty()) {
                return@withContext IptvOperationResult.Success(0, "No quarantined streams to restore")
            }
            try {
                val targets = quarantineStore.snapshot().filter { it.quarantineKey in keys }
                if (targets.isEmpty()) {
                    return@withContext IptvOperationResult.Success(0, "Selected stream is no longer quarantined")
                }

                val existingPlaylistIds = iptvDao.getAllPlaylistsOnce().map { it.id }.toSet()
                val grouped = targets.groupBy { it.playlistId }
                val restoredEntitiesByPlaylist = LinkedHashMap<Long, List<IptvChannelEntity>>()
                val handledKeys = mutableSetOf<String>()
                var skippedDeletedPlaylists = 0

                for ((playlistId, items) in grouped) {
                    if (playlistId !in existingPlaylistIds) {
                        skippedDeletedPlaylists += items.size
                        items.forEach { handledKeys.add(it.quarantineKey) }
                        continue
                    }
                    val existingUrls = iptvDao.getChannelsForPlaylistOnce(playlistId)
                        .map { it.streamUrl.trim().lowercase(Locale.US) }
                        .toHashSet()
                    val toInsert = ArrayList<IptvChannelEntity>(items.size)
                    for (item in items) {
                        val normUrl = item.streamUrl.trim().lowercase(Locale.US)
                        if (existingUrls.add(normUrl)) {
                            toInsert.add(item.toChannelEntity())
                        }
                        handledKeys.add(item.quarantineKey)
                    }
                    if (toInsert.isNotEmpty()) {
                        restoredEntitiesByPlaylist[playlistId] = toInsert
                    }
                }

                var restoredCount = 0
                for ((playlistId, entities) in restoredEntitiesByPlaylist) {
                    entities.chunked(500).forEach { chunk ->
                        iptvDao.insertChannels(chunk)
                    }
                    iptvDao.syncPlaylistChannelCount(playlistId)
                    restoredCount += entities.size
                }
                quarantineStore.removeByKeys(handledKeys)

                val message = when {
                    restoredCount > 0 && skippedDeletedPlaylists > 0 ->
                        "Restored $restoredCount stream(s) ($skippedDeletedPlaylists skipped from removed sources)"
                    restoredCount > 0 ->
                        "Restored $restoredCount stream(s) back to Live TV"
                    skippedDeletedPlaylists > 0 ->
                        "Removed $skippedDeletedPlaylists orphaned entry(s) from deleted sources"
                    else ->
                        "Selected stream(s) already active in your playlists"
                }
                IptvOperationResult.Success(restoredCount, message)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                IptvOperationResult.Failure("Failed to restore quarantined streams: ${e.message ?: "unexpected error"}")
            }
        }

    fun clearQuarantinedChannels() {
        quarantineStore.clearAll()
    }

    suspend fun mergePlaylistsAndDeduplicate(targetPlaylistId: Long, sourcePlaylistIds: List<Long>): IptvOperationResult<Int> = withContext(Dispatchers.IO) {
        try {
            val allSourceChannels = mutableListOf<IptvChannelEntity>()
            for (id in sourcePlaylistIds) {
                val channels = iptvDao.getChannelsForPlaylistOnce(id)
                allSourceChannels.addAll(channels)
            }
            val seenUrls = HashSet<String>()
            val uniqueChannels = mutableListOf<IptvChannelEntity>()
            for (ch in allSourceChannels) {
                val normUrl = ch.streamUrl.trim().lowercase(Locale.US)
                if (normUrl.isNotBlank() && seenUrls.add(normUrl)) {
                    uniqueChannels.add(ch.copy(playlistId = targetPlaylistId))
                }
            }
            iptvDao.replaceChannelsForPlaylist(targetPlaylistId, uniqueChannels)
            iptvDao.markPlaylistRefreshed(targetPlaylistId, uniqueChannels.size, System.currentTimeMillis())
            IptvOperationResult.Success(uniqueChannels.size, "Merged ${uniqueChannels.size} unique channels successfully")
        } catch (e: Exception) {
            IptvOperationResult.Failure("Failed merging playlists: ${e.message}")
        }
    }

    private fun derivePlaylistNameFromUrl(url: String): String {
        val cleaned = url.substringBefore("?").substringBefore("#").trimEnd('/')
        val segment = cleaned.substringAfterLast("/", "")
            .substringBeforeLast(".")
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
        return segment.takeIf { it.isNotBlank() && !it.lowercase(Locale.US).startsWith("http") }
            ?: "IPTV Playlist"
    }
}
