package com.prismplay.deeplink

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.prismplay.BuildConfig
import com.prismplay.diagnostics.UriSanitizer
import com.prismplay.streaming.DetectedMediaFormat
import com.prismplay.streaming.StreamResolutionOutcome
import com.prismplay.streaming.StreamingHttpClientFactory
import com.prismplay.streaming.UniversalStreamResolver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class LinkProbeResult {
    data class Success(
        val contentType: String?,
        val snippet: String
    ) : LinkProbeResult()

    data class HttpFailure(
        val code: Int,
        val message: String
    ) : LinkProbeResult()

    data class NetworkFailure(val message: String) : LinkProbeResult()
}

interface LinkProbeClient {
    suspend fun probeTextSnippet(url: String, maxBytes: Int = 8192): LinkProbeResult
}

class OkHttpLinkProbeClient(
    private val client: OkHttpClient = StreamingHttpClientFactory.baseClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()
) : LinkProbeClient {

    override suspend fun probeTextSnippet(url: String, maxBytes: Int): LinkProbeResult =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "PrismPlay/${BuildConfig.VERSION_NAME} (Android)")
                    .header("Range", "bytes=0-${(maxBytes - 1).coerceAtLeast(1023)}")
                    .build()

                client.newCall(request).execute().use { response ->
                    val code = response.code
                    if (code == 401 || code == 403) {
                        return@withContext LinkProbeResult.HttpFailure(
                            code = code,
                            message = "This media link requires authentication or has expired (HTTP $code)."
                        )
                    }
                    if (code == 404 || code == 410) {
                        return@withContext LinkProbeResult.HttpFailure(
                            code = code,
                            message = "The media link could not be found or is no longer available (HTTP $code)."
                        )
                    }
                    if (code !in 200..299 && code != 206) {
                        return@withContext LinkProbeResult.HttpFailure(
                            code = code,
                            message = "The remote server rejected the media link (HTTP $code)."
                        )
                    }

                    val contentType = response.header("Content-Type")
                    val bodyStream = response.body?.byteStream()
                        ?: return@withContext LinkProbeResult.Success(contentType, "")

                    val buffer = ByteArray(maxBytes)
                    var total = 0
                    while (total < maxBytes) {
                        val read = bodyStream.read(buffer, total, maxBytes - total)
                        if (read <= 0) break
                        total += read
                    }
                    val snippet = String(buffer, 0, total, Charsets.UTF_8)
                    LinkProbeResult.Success(contentType = contentType, snippet = snippet)
                }
            } catch (e: Exception) {
                LinkProbeResult.NetworkFailure(
                    e.message?.takeIf { it.isNotBlank() }
                        ?: "Network interrupted while resolving the external link. Check your connection and try again."
                )
            }
        }
}

/**
 * Resolves metadata for incoming external links and content URIs:
 * - Reads real filenames and MIME types from Android's [ContentResolver] for `content://` URIs.
 * - Probes `.m3u8` URLs safely to distinguish HLS live/VOD streams from IPTV M3U8 playlists.
 * - Validates external subtitle files so corrupted or unreadable files fail with a clear error.
 */
class ExternalLinkResolver(
    private val context: Context,
    private val probeClient: LinkProbeClient = OkHttpLinkProbeClient(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val streamResolver: UniversalStreamResolver = UniversalStreamResolver()
) {

    suspend fun resolveAction(parsed: ParsedDeepLinkAction): ParsedDeepLinkAction = withContext(ioDispatcher) {
        when (parsed) {
            is ParsedDeepLinkAction.PlayMedia -> resolvePlayMedia(parsed)
            is ParsedDeepLinkAction.ImportPlaylist -> resolvePlaylistDisplayName(parsed)
            is ParsedDeepLinkAction.AttachSubtitle -> validateSubtitle(parsed)
            else -> parsed
        }
    }

    private suspend fun resolvePlayMedia(action: ParsedDeepLinkAction.PlayMedia): ParsedDeepLinkAction {
        // Single .m3u8 item may be either an HLS stream or an IPTV playlist
        if (action.items.size == 1 && action.items.first().needsM3u8Probe && !action.queueOnly) {
            val item = action.items.first()
            if (item.isStream) {
                return when (val probe = probeClient.probeTextSnippet(item.uri)) {
                    is LinkProbeResult.HttpFailure -> ParsedDeepLinkAction.Error(
                        title = if (probe.code == 401 || probe.code == 403) "Authorization Required" else "Unable to Open Link",
                        message = probe.message,
                        sanitizedTarget = UriSanitizer.sanitizeUrl(item.uri),
                        retryable = probe.code in 500..599
                    )
                    is LinkProbeResult.NetworkFailure -> ParsedDeepLinkAction.Error(
                        title = "Network Interrupted",
                        message = probe.message,
                        sanitizedTarget = UriSanitizer.sanitizeUrl(item.uri),
                        retryable = true
                    )
                    is LinkProbeResult.Success -> {
                        val kind = DeepLinkParser.classifyM3u8Content(probe.snippet)
                        if (kind == ExternalMediaKind.PLAYLIST_M3U) {
                            ParsedDeepLinkAction.ImportPlaylist(
                                uri = item.uri,
                                displayName = item.title,
                                isRemote = true,
                                canDirectPlayAsStream = true
                            )
                        } else {
                            ParsedDeepLinkAction.PlayMedia(
                                items = listOf(item.copy(kind = ExternalMediaKind.STREAM_HLS, needsM3u8Probe = false)),
                                queueOnly = false
                            )
                        }
                    }
                }
            } else {
                // Local content:// or file:// .m3u8 file
                val contentUri = Uri.parse(item.uri)
                val localDisplayName = queryContentDisplayName(contentUri) ?: item.title
                val snippet = readLocalSnippet(contentUri)
                if (snippet != null && DeepLinkParser.classifyM3u8Content(snippet) == ExternalMediaKind.PLAYLIST_M3U) {
                    return ParsedDeepLinkAction.ImportPlaylist(
                        uri = item.uri,
                        displayName = localDisplayName,
                        isRemote = false,
                        canDirectPlayAsStream = true
                    )
                }
                return ParsedDeepLinkAction.PlayMedia(
                    items = listOf(item.copy(title = localDisplayName, needsM3u8Probe = false)),
                    queueOnly = false
                )
            }
        }

        // Extensionless / redirect HTTP(S) streams (e.g. https://jmp2.uk/stvp-IN3000010V5)
        if (action.items.size == 1 && action.items.first().needsRemoteResolution && action.items.first().isStream) {
            val item = action.items.first()
            return when (val outcome = streamResolver.resolve(
                rawUrl = item.uri,
                customHeaders = item.headers,
                suggestedTitle = item.title.takeUnless { it == "External Stream" || it == "Opened Media" }
            )) {
                is StreamResolutionOutcome.Playable -> {
                    val plan = outcome.plan
                    val mappedKind = when (plan.detectedFormat) {
                        DetectedMediaFormat.HLS -> ExternalMediaKind.STREAM_HLS
                        DetectedMediaFormat.DASH -> ExternalMediaKind.STREAM_DASH
                        DetectedMediaFormat.SMOOTH_STREAMING -> ExternalMediaKind.STREAM_SMOOTH
                        DetectedMediaFormat.RTSP -> ExternalMediaKind.STREAM_RTSP
                        DetectedMediaFormat.DIRECT_AUDIO -> ExternalMediaKind.AUDIO
                        else -> ExternalMediaKind.VIDEO
                    }
                    ParsedDeepLinkAction.PlayMedia(
                        items = listOf(
                            item.copy(
                                uri = plan.resolvedUrl,
                                title = plan.suggestedTitle?.takeIf { it.isNotBlank() } ?: item.title,
                                kind = mappedKind,
                                headers = plan.headers,
                                needsM3u8Probe = false,
                                needsRemoteResolution = false,
                                resolvedPlan = plan
                            )
                        ),
                        queueOnly = action.queueOnly
                    )
                }
                is StreamResolutionOutcome.Playlist -> ParsedDeepLinkAction.ImportPlaylist(
                    uri = outcome.resolvedUrl,
                    displayName = outcome.displayName,
                    isRemote = true,
                    canDirectPlayAsStream = outcome.canDirectPlayAsStream
                )
                is StreamResolutionOutcome.Subtitle -> ParsedDeepLinkAction.AttachSubtitle(
                    uri = outcome.resolvedUrl,
                    displayName = outcome.displayName,
                    mimeType = outcome.mimeType
                )
                is StreamResolutionOutcome.Failed -> ParsedDeepLinkAction.Error(
                    title = outcome.error.title,
                    message = outcome.error.userMessage,
                    sanitizedTarget = UriSanitizer.sanitizeUrl(item.uri),
                    retryable = outcome.error.isRetryable
                )
            }
        }

        // Enrich local content:// items with their real filename and detect subtitle/playlist if MIME was generic
        val enriched = mutableListOf<IncomingMediaItem>()
        for (item in action.items) {
            if (!item.isStream && item.uri.startsWith("content://", ignoreCase = true)) {
                val contentUri = Uri.parse(item.uri)
                tryTakeReadPermission(contentUri)
                val displayName = queryContentDisplayName(contentUri) ?: item.title
                val detectedMime = try {
                    context.contentResolver.getType(contentUri)
                } catch (_: Exception) {
                    null
                }
                val nameExt = displayName.substringAfterLast('.', "").lowercase(Locale.US)

                // If Android file manager passed generic */* MIME for a subtitle or playlist file
                if (action.items.size == 1) {
                    val subMime = DeepLinkConfig.subtitleMimeTypeForExtension(nameExt)
                        ?: DeepLinkConfig.subtitleMimeTypeForMime(detectedMime)
                    if (subMime != null) {
                        return validateSubtitle(
                            ParsedDeepLinkAction.AttachSubtitle(
                                uri = item.uri,
                                displayName = displayName,
                                mimeType = subMime
                            )
                        )
                    }
                    if (nameExt == "m3u") {
                        return ParsedDeepLinkAction.ImportPlaylist(
                            uri = item.uri,
                            displayName = displayName,
                            isRemote = false,
                            canDirectPlayAsStream = false
                        )
                    }
                    if (nameExt == "m3u8") {
                        val snippet = readLocalSnippet(contentUri)
                        if (snippet != null && DeepLinkParser.classifyM3u8Content(snippet) == ExternalMediaKind.PLAYLIST_M3U) {
                            return ParsedDeepLinkAction.ImportPlaylist(
                                uri = item.uri,
                                displayName = displayName,
                                isRemote = false,
                                canDirectPlayAsStream = true
                            )
                        }
                    }
                }

                val refinedKind = when {
                    nameExt in DeepLinkConfig.AUDIO_EXTENSIONS || detectedMime?.startsWith("audio/", ignoreCase = true) == true ->
                        ExternalMediaKind.AUDIO
                    else -> item.kind
                }
                enriched.add(item.copy(title = displayName, kind = refinedKind, needsM3u8Probe = false))
            } else {
                enriched.add(item.copy(needsM3u8Probe = false))
            }
        }
        return action.copy(items = enriched)
    }

    private fun resolvePlaylistDisplayName(action: ParsedDeepLinkAction.ImportPlaylist): ParsedDeepLinkAction {
        if (!action.isRemote && action.uri.startsWith("content://", ignoreCase = true)) {
            val contentUri = Uri.parse(action.uri)
            tryTakeReadPermission(contentUri)
            val realName = queryContentDisplayName(contentUri)
            if (!realName.isNullOrBlank()) {
                return action.copy(displayName = realName)
            }
        }
        return action
    }

    private suspend fun validateSubtitle(action: ParsedDeepLinkAction.AttachSubtitle): ParsedDeepLinkAction {
        val uri = Uri.parse(action.uri)
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme == "http" || scheme == "https") {
            return when (val probe = probeClient.probeTextSnippet(action.uri, maxBytes = 4096)) {
                is LinkProbeResult.HttpFailure -> ParsedDeepLinkAction.Error(
                    title = "Subtitle Unavailable",
                    message = probe.message,
                    sanitizedTarget = UriSanitizer.sanitizeUrl(action.uri),
                    retryable = probe.code in 500..599
                )
                is LinkProbeResult.NetworkFailure -> ParsedDeepLinkAction.Error(
                    title = "Subtitle Download Failed",
                    message = probe.message,
                    sanitizedTarget = UriSanitizer.sanitizeUrl(action.uri),
                    retryable = true
                )
                is LinkProbeResult.Success -> {
                    if (!looksLikeValidSubtitleText(probe.snippet)) {
                        ParsedDeepLinkAction.Error(
                            title = "Corrupted or Unsupported Subtitle",
                            message = "The subtitle file does not appear to contain valid SRT, WebVTT, or ASS/SSA cue data.",
                            sanitizedTarget = UriSanitizer.sanitizeUrl(action.uri)
                        )
                    } else {
                        action
                    }
                }
            }
        }

        if (scheme == "content") {
            tryTakeReadPermission(uri)
        }
        val displayName = if (scheme == "content") {
            queryContentDisplayName(uri) ?: action.displayName
        } else {
            action.displayName
        }
        val snippet = readLocalSnippet(uri, maxChars = 4096)
            ?: return ParsedDeepLinkAction.Error(
                title = "Cannot Read Subtitle File",
                message = "PrismPlay could not read the selected subtitle file. Storage access may have expired.",
                sanitizedTarget = displayName
            )
        if (!looksLikeValidSubtitleText(snippet)) {
            return ParsedDeepLinkAction.Error(
                title = "Corrupted or Unsupported Subtitle",
                message = "\"$displayName\" does not contain valid SRT, VTT, or ASS/SSA subtitle formatting.",
                sanitizedTarget = displayName
            )
        }
        return action.copy(displayName = displayName)
    }

    private fun queryContentDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.trim()?.takeIf { it.isNotEmpty() } else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readLocalSnippet(uri: Uri, maxChars: Int = 8192): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
                val buffer = CharArray(maxChars)
                val count = reader.read(buffer, 0, maxChars)
                if (count > 0) String(buffer, 0, count) else ""
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun tryTakeReadPermission(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Transient READ_URI_PERMISSION grant from the sender is still valid for the current session
        }
    }

    companion object {
        fun looksLikeValidSubtitleText(snippet: String): Boolean {
            val clean = snippet.trimStart('\uFEFF').trim()
            if (clean.isEmpty()) return false
            // Reject binary archives/images masquerading as subtitles
            if (clean.startsWith("PK\u0003\u0004") || clean.startsWith("\u0089PNG") || clean.startsWith("%PDF")) {
                return false
            }
            val upper = clean.uppercase(Locale.US)
            return upper.contains("-->") ||
                upper.startsWith("WEBVTT") ||
                upper.contains("<TT ") ||
                upper.contains("<TT:") ||
                upper.contains("WWW.W3.ORG/NS/TTML") ||
                upper.contains("[SCRIPT INFO]") ||
                upper.contains("DIALOGUE:")
        }
    }
}
