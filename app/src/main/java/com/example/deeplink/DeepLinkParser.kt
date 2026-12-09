package com.example.deeplink

import android.content.Intent
import android.net.Uri
import android.os.Build
import com.example.diagnostics.UriSanitizer
import java.net.URLDecoder
import java.util.Locale

/**
 * Pure, security-first parser for PrismPlay custom deep links (`prismplay://`),
 * verified HTTPS Android App Links (`https://prismplay.arctixapis.workers.dev/open/...`),
 * and standard Android `ACTION_VIEW`, `ACTION_SEND`, and `ACTION_SEND_MULTIPLE` intents.
 */
object DeepLinkParser {

    private val URL_IN_TEXT_REGEX = Regex(
        """(?i)\b(?:https?|rtsps?|${DeepLinkConfig.CUSTOM_SCHEME})://[^\s<>"{}|\\^`\[\]]+"""
    )

    private val DURATION_HMS_REGEX = Regex(
        """^(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s?)?$""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Builds a stable, non-sensitive fingerprint for duplicate-intent suppression.
     */
    fun buildIntentFingerprint(intent: Intent?): String? {
        if (intent == null) return null
        val action = intent.action ?: return null
        if (action == Intent.ACTION_MAIN) return null
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return null

        val parts = mutableListOf(action)
        intent.dataString?.takeIf { it.isNotBlank() }?.let { parts.add("data=$it") }
        intent.type?.takeIf { it.isNotBlank() }?.let { parts.add("type=$it") }
        extractStreamUri(intent)?.let { parts.add("stream=$it") }
        extractMultipleStreamUris(intent).takeIf { it.isNotEmpty() }?.let { list ->
            parts.add("streams=${list.joinToString(",")}")
        }
        intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() }?.let {
            parts.add("text=$it")
        }
        return if (parts.size <= 1) null else parts.joinToString("|")
    }

    /**
     * Parses any incoming Android [Intent] into a validated [ParsedDeepLinkAction].
     */
    fun parseIntent(
        intent: Intent?,
        appPackageName: String = "com.aistudio.apexplayer.vqxlyt"
    ): ParsedDeepLinkAction {
        if (intent == null) return ParsedDeepLinkAction.Ignored
        if (intent.getBooleanExtra(DeepLinkConfig.EXTRA_INTENT_HANDLED, false)) {
            return ParsedDeepLinkAction.Ignored
        }
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            return ParsedDeepLinkAction.Ignored
        }

        val action = intent.action ?: return ParsedDeepLinkAction.Ignored
        return when (action) {
            Intent.ACTION_MAIN -> ParsedDeepLinkAction.Ignored

            Intent.ACTION_VIEW -> {
                val data = intent.data ?: return ParsedDeepLinkAction.Ignored
                parseUri(
                    uri = data,
                    declaredMimeType = intent.type,
                    fallbackTitle = intent.getStringExtra(Intent.EXTRA_TITLE)
                        ?: intent.getStringExtra(Intent.EXTRA_SUBJECT),
                    appPackageName = appPackageName
                )
            }

            Intent.ACTION_SEND -> parseSendIntent(intent, appPackageName)

            Intent.ACTION_SEND_MULTIPLE -> parseSendMultipleIntent(intent, appPackageName)

            else -> ParsedDeepLinkAction.Ignored
        }
    }

    /**
     * Parses a single URI (custom `prismplay://`, HTTPS App Link, direct stream URL, or local `content://`/`file://`).
     */
    fun parseUri(
        uri: Uri,
        declaredMimeType: String? = null,
        fallbackTitle: String? = null,
        appPackageName: String = "com.aistudio.apexplayer.vqxlyt"
    ): ParsedDeepLinkAction {
        val rawString = uri.toString().trim()
        if (rawString.isEmpty()) {
            return ParsedDeepLinkAction.Error(
                title = "Empty Media Link",
                message = "No URL or media file was provided in the link."
            )
        }

        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme.isEmpty()) {
            return ParsedDeepLinkAction.Error(
                title = "Invalid Link",
                message = "The incoming link is missing a valid URI scheme."
            )
        }

        // 1. Custom PrismPlay Deep Link: prismplay://<route>?...
        if (scheme == DeepLinkConfig.CUSTOM_SCHEME) {
            return parsePrismPlayRoute(
                route = uri.host?.lowercase(Locale.US).orEmpty().ifBlank {
                    uri.pathSegments.firstOrNull()?.lowercase(Locale.US).orEmpty()
                },
                uri = uri,
                appPackageName = appPackageName
            )
        }

        // 2. Verified HTTPS Android App Link: https://prismplay.arctixapis.workers.dev/open/<route>?...
        val normalizedPath = uri.path.orEmpty()
        if (scheme == "https" && uri.host.equals(DeepLinkConfig.APP_LINK_HOST, ignoreCase = true)) {
            val matchedPrefix = DeepLinkConfig.APP_LINK_SUPPORTED_PATH_PREFIXES.firstOrNull { prefix ->
                normalizedPath.equals(prefix, ignoreCase = true) ||
                    normalizedPath.startsWith("$prefix/", ignoreCase = true)
            }
            if (matchedPrefix != null) {
                val suffix = normalizedPath
                    .drop(matchedPrefix.length)
                    .trim('/')
                val route = suffix.substringBefore('/').lowercase(Locale.US).ifBlank { "play" }
                return parsePrismPlayRoute(
                    route = route,
                    uri = uri,
                    appPackageName = appPackageName
                )
            }
        }

        // 3. Generic external media URI (http, https, content, safe file)
        return classifyDirectMediaUri(
            uri = uri,
            declaredMimeType = declaredMimeType,
            fallbackTitle = fallbackTitle,
            startPositionMs = parseTimestampFromUri(uri),
            appPackageName = appPackageName
        )
    }

    private fun parsePrismPlayRoute(
        route: String,
        uri: Uri,
        appPackageName: String
    ): ParsedDeepLinkAction {
        val params = extractQueryParametersSafely(uri)
        return when (route) {
            "history" -> ParsedDeepLinkAction.OpenHistory
            "settings" -> ParsedDeepLinkAction.OpenSettings

            "play", "stream", "watch", "open", "queue" -> {
                val queueOnly = route == "queue"
                val rawTarget = params["url"]
                    ?: params["uri"]
                    ?: params["src"]
                    ?: params["video"]
                if (rawTarget.isNullOrBlank()) {
                    return ParsedDeepLinkAction.Error(
                        title = "Missing Media URL",
                        message = "The ${DeepLinkConfig.CUSTOM_SCHEME}://$route link is missing a required 'url' parameter."
                    )
                }

                val targetUri = parseSafeTargetUri(rawTarget, appPackageName)
                    ?: return buildUnsupportedUriError(rawTarget)

                val startPosMs = parseTimestampMs(
                    params["t"] ?: params["time"] ?: params["start"] ?: params["pos"]
                )
                val customTitle = params["title"]?.trim()?.takeIf { it.isNotEmpty() }

                val rawSubtitle = params["sub"] ?: params["subtitle"]
                var subUriStr: String? = null
                var subMime: String? = null
                if (!rawSubtitle.isNullOrBlank()) {
                    val parsedSub = parseSafeTargetUri(rawSubtitle, appPackageName)
                    if (parsedSub != null) {
                        val subExt = extractExtension(parsedSub)
                        val detectedSubMime = DeepLinkConfig.subtitleMimeTypeForExtension(subExt)
                            ?: androidx.media3.common.MimeTypes.APPLICATION_SUBRIP
                        subUriStr = parsedSub.toString()
                        subMime = detectedSubMime
                    }
                }

                val classified = classifyDirectMediaUri(
                    uri = targetUri,
                    declaredMimeType = null,
                    fallbackTitle = customTitle,
                    startPositionMs = startPosMs,
                    appPackageName = appPackageName
                )
                when (classified) {
                    is ParsedDeepLinkAction.PlayMedia -> {
                        val enriched = classified.items.map { item ->
                            item.copy(
                                externalSubtitleUri = subUriStr ?: item.externalSubtitleUri,
                                externalSubtitleMime = subMime ?: item.externalSubtitleMime
                            )
                        }
                        ParsedDeepLinkAction.PlayMedia(items = enriched, queueOnly = queueOnly)
                    }
                    is ParsedDeepLinkAction.ImportPlaylist -> {
                        if (queueOnly) {
                            ParsedDeepLinkAction.PlayMedia(
                                items = listOf(
                                    IncomingMediaItem(
                                        uri = targetUri.toString(),
                                        title = customTitle ?: classified.displayName,
                                        kind = ExternalMediaKind.STREAM_HLS,
                                        startPositionMs = startPosMs,
                                        isStream = classified.isRemote
                                    )
                                ),
                                queueOnly = true
                            )
                        } else {
                            classified
                        }
                    }
                    else -> classified
                }
            }

            "playlist", "iptv", "m3u" -> {
                val rawTarget = params["url"] ?: params["uri"] ?: params["src"]
                if (rawTarget.isNullOrBlank()) {
                    return ParsedDeepLinkAction.Error(
                        title = "Missing Playlist URL",
                        message = "The ${DeepLinkConfig.CUSTOM_SCHEME}://playlist link requires a 'url' parameter."
                    )
                }
                val targetUri = parseSafeTargetUri(rawTarget, appPackageName)
                    ?: return buildUnsupportedUriError(rawTarget)
                val isRemote = targetUri.scheme?.lowercase(Locale.US) in DeepLinkConfig.ALLOWED_NETWORK_SCHEMES
                val displayName = params["name"]?.trim()?.takeIf { it.isNotEmpty() }
                    ?: params["title"]?.trim()?.takeIf { it.isNotEmpty() }
                    ?: deriveDisplayName(targetUri, "External Playlist")
                ParsedDeepLinkAction.ImportPlaylist(
                    uri = targetUri.toString(),
                    displayName = displayName,
                    isRemote = isRemote,
                    canDirectPlayAsStream = extractExtension(targetUri) == "m3u8"
                )
            }

            "subtitle", "subtitles", "sub" -> {
                val rawTarget = params["url"] ?: params["uri"] ?: params["src"]
                if (rawTarget.isNullOrBlank()) {
                    return ParsedDeepLinkAction.Error(
                        title = "Missing Subtitle URL",
                        message = "The ${DeepLinkConfig.CUSTOM_SCHEME}://subtitle link requires a 'url' parameter."
                    )
                }
                val targetUri = parseSafeTargetUri(rawTarget, appPackageName)
                    ?: return buildUnsupportedUriError(rawTarget)
                val ext = extractExtension(targetUri)
                val mime = DeepLinkConfig.subtitleMimeTypeForExtension(ext)
                    ?: return ParsedDeepLinkAction.Error(
                        title = "Unsupported Subtitle Format",
                        message = "PrismPlay supports SRT, VTT, and ASS/SSA subtitle files.",
                        sanitizedTarget = UriSanitizer.sanitizeUrl(targetUri.toString())
                    )
                ParsedDeepLinkAction.AttachSubtitle(
                    uri = targetUri.toString(),
                    displayName = params["title"]?.trim()?.takeIf { it.isNotEmpty() }
                        ?: deriveDisplayName(targetUri, "External Subtitle"),
                    mimeType = mime
                )
            }

            else -> ParsedDeepLinkAction.Error(
                title = "Unknown Deep Link Route",
                message = "Unsupported PrismPlay route '$route'. Supported routes: play, playlist, queue, subtitle, history, settings."
            )
        }
    }

    private fun parseSendIntent(
        intent: Intent,
        appPackageName: String
    ): ParsedDeepLinkAction {
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()?.takeIf { it.isNotEmpty() }
        val streamUri = extractStreamUri(intent)
        if (streamUri != null) {
            return parseUri(
                uri = streamUri,
                declaredMimeType = intent.type,
                fallbackTitle = subject,
                appPackageName = appPackageName
            )
        }

        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (sharedText.isEmpty()) {
            return ParsedDeepLinkAction.Error(
                title = "Nothing Shared",
                message = "No playable video link, playlist, or media file was included in the share request."
            )
        }

        val extractedUrls = extractUrlsFromText(sharedText)
        if (extractedUrls.isEmpty()) {
            // Check if user shared a raw disallowed scheme like javascript:alert(1)
            val trimmedLower = sharedText.lowercase(Locale.US)
            if (DeepLinkConfig.BLOCKED_SCHEMES.any { trimmedLower.startsWith("$it:") }) {
                return buildUnsupportedUriError(sharedText)
            }
            return ParsedDeepLinkAction.Error(
                title = "No Playable Link Found",
                message = "The shared text did not contain a supported media URL or ${DeepLinkConfig.CUSTOM_SCHEME}:// link."
            )
        }

        if (extractedUrls.size == 1) {
            return parseUri(
                uri = Uri.parse(extractedUrls.first()),
                declaredMimeType = intent.type?.takeUnless { it.startsWith("text/", ignoreCase = true) },
                fallbackTitle = subject,
                appPackageName = appPackageName
            )
        }

        val items = mutableListOf<IncomingMediaItem>()
        for (url in extractedUrls) {
            val action = parseUri(
                uri = Uri.parse(url),
                declaredMimeType = null,
                fallbackTitle = null,
                appPackageName = appPackageName
            )
            if (action is ParsedDeepLinkAction.PlayMedia) {
                items.addAll(action.items)
            }
        }
        return if (items.isNotEmpty()) {
            ParsedDeepLinkAction.PlayMedia(items = items)
        } else {
            ParsedDeepLinkAction.Error(
                title = "Unsupported Shared Links",
                message = "None of the shared links pointed to a supported video or audio stream."
            )
        }
    }

    private fun parseSendMultipleIntent(
        intent: Intent,
        appPackageName: String
    ): ParsedDeepLinkAction {
        val uris = extractMultipleStreamUris(intent)
        val items = mutableListOf<IncomingMediaItem>()
        var firstError: ParsedDeepLinkAction.Error? = null

        for (uri in uris) {
            when (val parsed = parseUri(uri, declaredMimeType = intent.type, appPackageName = appPackageName)) {
                is ParsedDeepLinkAction.PlayMedia -> items.addAll(parsed.items)
                is ParsedDeepLinkAction.Error -> if (firstError == null) firstError = parsed
                else -> Unit
            }
        }

        if (items.isEmpty()) {
            val texts = intent.getStringArrayListExtra(Intent.EXTRA_TEXT).orEmpty()
            for (text in texts) {
                for (url in extractUrlsFromText(text)) {
                    val parsed = parseUri(Uri.parse(url), appPackageName = appPackageName)
                    if (parsed is ParsedDeepLinkAction.PlayMedia) {
                        items.addAll(parsed.items)
                    }
                }
            }
        }

        return when {
            items.isNotEmpty() -> ParsedDeepLinkAction.PlayMedia(items = items)
            firstError != null -> firstError
            else -> ParsedDeepLinkAction.Error(
                title = "No Supported Media Found",
                message = "None of the shared items could be opened by PrismPlay."
            )
        }
    }

    private fun classifyDirectMediaUri(
        uri: Uri,
        declaredMimeType: String?,
        fallbackTitle: String?,
        startPositionMs: Long,
        appPackageName: String
    ): ParsedDeepLinkAction {
        val validatedUri = validateExternalUri(uri, appPackageName)
            ?: return buildUnsupportedUriError(uri.toString())

        val uriStr = validatedUri.toString()
        val scheme = validatedUri.scheme?.lowercase(Locale.US).orEmpty()
        val isRemote = scheme in DeepLinkConfig.ALLOWED_NETWORK_SCHEMES
        val ext = extractExtension(validatedUri)
        val normalizedMime = declaredMimeType?.lowercase(Locale.US)?.substringBefore(';')?.trim()
        val title = fallbackTitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: deriveDisplayName(validatedUri, if (isRemote) "External Stream" else "Opened Media")

        // 1. Subtitle detection (by extension or MIME)
        val subtitleMime = DeepLinkConfig.subtitleMimeTypeForExtension(ext)
            ?: DeepLinkConfig.subtitleMimeTypeForMime(normalizedMime)
        if (subtitleMime != null) {
            return ParsedDeepLinkAction.AttachSubtitle(
                uri = uriStr,
                displayName = title,
                mimeType = subtitleMime
            )
        }

        // 2. Explicit M3U playlist detection (always treat .m3u or x-mpegurl without .m3u8 as playlist)
        val isM3uPlaylistMime = normalizedMime in setOf(
            "audio/x-mpegurl",
            "audio/mpegurl",
            "application/x-mpegurl",
            "application/vnd.apple.mpegurl"
        )
        if (ext == "m3u" || (isM3uPlaylistMime && ext != "m3u8" && ext !in DeepLinkConfig.VIDEO_EXTENSIONS)) {
            return ParsedDeepLinkAction.ImportPlaylist(
                uri = uriStr,
                displayName = title,
                isRemote = isRemote,
                canDirectPlayAsStream = false
            )
        }

        // 3. M3U8 can be either an HLS stream OR an IPTV playlist — mark for lightweight probe
        if (ext == "m3u8" || normalizedMime == "application/vnd.apple.mpegurl" || normalizedMime == "application/x-mpegurl") {
            return ParsedDeepLinkAction.PlayMedia(
                items = listOf(
                    IncomingMediaItem(
                        uri = uriStr,
                        title = title,
                        kind = ExternalMediaKind.STREAM_HLS,
                        startPositionMs = startPositionMs,
                        isStream = isRemote,
                        needsM3u8Probe = true
                    )
                )
            )
        }

        // 4. RTSP / SmoothStreaming / MPEG-DASH
        if (scheme == "rtsp" || scheme == "rtsps") {
            return ParsedDeepLinkAction.PlayMedia(
                items = listOf(
                    IncomingMediaItem(
                        uri = uriStr,
                        title = title,
                        kind = ExternalMediaKind.STREAM_RTSP,
                        startPositionMs = startPositionMs,
                        isStream = true
                    )
                )
            )
        }

        val lowerPath = validatedUri.path.orEmpty().lowercase(Locale.US)
        if (lowerPath.endsWith(".ism/manifest") || lowerPath.contains(".ism/manifest(") ||
            lowerPath.endsWith(".isml/manifest") || normalizedMime == "application/vnd.ms-sstr+xml"
        ) {
            return ParsedDeepLinkAction.PlayMedia(
                items = listOf(
                    IncomingMediaItem(
                        uri = uriStr,
                        title = title,
                        kind = ExternalMediaKind.STREAM_SMOOTH,
                        startPositionMs = startPositionMs,
                        isStream = isRemote
                    )
                )
            )
        }

        if (ext == "mpd" || normalizedMime == "application/dash+xml") {
            return ParsedDeepLinkAction.PlayMedia(
                items = listOf(
                    IncomingMediaItem(
                        uri = uriStr,
                        title = title,
                        kind = ExternalMediaKind.STREAM_DASH,
                        startPositionMs = startPositionMs,
                        isStream = isRemote
                    )
                )
            )
        }

        // 5. Audio files
        if (ext in DeepLinkConfig.AUDIO_EXTENSIONS || normalizedMime?.startsWith("audio/") == true) {
            return ParsedDeepLinkAction.PlayMedia(
                items = listOf(
                    IncomingMediaItem(
                        uri = uriStr,
                        title = title,
                        kind = ExternalMediaKind.AUDIO,
                        startPositionMs = startPositionMs,
                        isStream = isRemote
                    )
                )
            )
        }

        // 6. Video files or general HTTP/HTTPS media streams or content:// media URIs
        if (ext in DeepLinkConfig.VIDEO_EXTENSIONS ||
            normalizedMime?.startsWith("video/") == true ||
            isRemote ||
            scheme == "content"
        ) {
            // Extensionless or redirect-style HTTP(S) URLs (e.g. https://jmp2.uk/stvp-...)
            // must pass through UniversalStreamResolver so redirects and manifest types are detected.
            val isExtensionlessHttp = isRemote &&
                (scheme == "http" || scheme == "https") &&
                ext !in DeepLinkConfig.VIDEO_EXTENSIONS &&
                normalizedMime?.startsWith("video/") != true
            return ParsedDeepLinkAction.PlayMedia(
                items = listOf(
                    IncomingMediaItem(
                        uri = uriStr,
                        title = title,
                        kind = ExternalMediaKind.VIDEO,
                        startPositionMs = startPositionMs,
                        isStream = isRemote,
                        needsRemoteResolution = isExtensionlessHttp
                    )
                )
            )
        }

        return ParsedDeepLinkAction.Error(
            title = "Unsupported Media Format",
            message = "PrismPlay cannot play this file type. Supported formats include MP4, MKV, WebM, AVI, MOV, HLS (M3U8), DASH (MPD), M3U playlists, audio files, and SRT/VTT/ASS subtitles.",
            sanitizedTarget = UriSanitizer.sanitizeUrl(uriStr)
        )
    }

    /**
     * Validates that a target URI uses a permitted scheme, has a valid host for HTTP/HTTPS,
     * does not point to blocked Telegram navigation domains, and does not traverse into private app data.
     */
    fun validateExternalUri(uri: Uri, appPackageName: String = "com.aistudio.apexplayer.vqxlyt"): Uri? {
        val raw = uri.toString().trim()
        if (raw.isEmpty() || raw.length > 4096) return null
        if (raw.any { it == '\n' || it == '\r' || it == '\u0000' }) return null

        val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
        if (scheme in DeepLinkConfig.BLOCKED_SCHEMES) return null

        return when (scheme) {
            "http", "https", "rtsp", "rtsps" -> {
                val host = uri.host?.lowercase(Locale.US)?.trim().orEmpty()
                if (host.isEmpty()) return null
                if (host in DeepLinkConfig.BLOCKED_EXTERNAL_HOSTS) return null
                uri
            }
            "content" -> {
                val authority = uri.authority?.trim().orEmpty()
                if (authority.isEmpty()) return null
                uri
            }
            "file" -> {
                val path = uri.path?.trim().orEmpty()
                if (path.isEmpty() || path.contains("..")) return null
                val lowerPath = path.lowercase(Locale.US)
                // Block access to app's private internal storage directory via external file:// URIs
                if (lowerPath.startsWith("/data/data/$appPackageName") ||
                    lowerPath.startsWith("/data/user/") && lowerPath.contains("/$appPackageName/")
                ) {
                    return null
                }
                uri
            }
            else -> null
        }
    }

    private fun parseSafeTargetUri(raw: String, appPackageName: String): Uri? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parsed = try {
            Uri.parse(trimmed)
        } catch (_: Exception) {
            return null
        }
        return validateExternalUri(parsed, appPackageName)
    }

    /**
     * Safely parses query parameters from a deep link [Uri], preserving nested query parameters
     * inside URL-encoded `url=...` values as well as gracefully handling partially unencoded trailing URLs.
     */
    fun extractQueryParametersSafely(uri: Uri): Map<String, String> {
        val rawQuery = uri.encodedQuery ?: return emptyMap()
        if (rawQuery.isBlank()) return emptyMap()

        val result = linkedMapOf<String, String>()
        val knownParams = setOf("url", "uri", "src", "video", "t", "time", "start", "pos", "title", "name", "sub", "subtitle")

        val segments = rawQuery.split('&')
        var i = 0
        while (i < segments.size) {
            val part = segments[i]
            val eqIdx = part.indexOf('=')
            if (eqIdx > 0) {
                val rawKey = safeUrlDecode(part.substring(0, eqIdx)).lowercase(Locale.US).trim()
                val rawVal = part.substring(eqIdx + 1)
                var decodedVal = safeUrlDecode(rawVal)

                // If caller passed an unencoded nested URL with '&foo=bar' where 'foo' is not a known PrismPlay param,
                // re-attach those trailing query segments to the url parameter so nested query params stay intact.
                if (rawKey in setOf("url", "uri", "src", "video", "sub", "subtitle")) {
                    val sb = StringBuilder(decodedVal)
                    while (i + 1 < segments.size) {
                        val nextPart = segments[i + 1]
                        val nextKey = nextPart.substringBefore('=', "").lowercase(Locale.US).trim()
                        if (nextKey in knownParams) break
                        sb.append('&').append(safeUrlDecode(nextPart))
                        i++
                    }
                    decodedVal = sb.toString()
                }
                if (rawKey.isNotEmpty() && decodedVal.isNotEmpty()) {
                    result[rawKey] = decodedVal
                }
            }
            i++
        }
        return result
    }

    /**
     * Parses playback timestamps in seconds (`120`, `90s`), `1h2m30s`, or `MM:SS` / `HH:MM:SS` into milliseconds.
     */
    fun parseTimestampMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val trimmed = raw.trim()
        trimmed.toLongOrNull()?.let { sec ->
            return (sec.coerceAtLeast(0L) * 1000L).coerceAtMost(24L * 60L * 60L * 1000L)
        }

        if (trimmed.contains(':')) {
            val parts = trimmed.split(':').mapNotNull { it.trim().toLongOrNull() }
            val seconds = when (parts.size) {
                2 -> parts[0] * 60L + parts[1]
                3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
                else -> 0L
            }
            return (seconds.coerceAtLeast(0L) * 1000L).coerceAtMost(24L * 60L * 60L * 1000L)
        }

        val hms = DURATION_HMS_REGEX.matchEntire(trimmed)
        if (hms != null && (hms.groupValues[1].isNotEmpty() || hms.groupValues[2].isNotEmpty() || hms.groupValues[3].isNotEmpty())) {
            val h = hms.groupValues[1].toLongOrNull() ?: 0L
            val m = hms.groupValues[2].toLongOrNull() ?: 0L
            val s = hms.groupValues[3].toLongOrNull() ?: 0L
            val totalSec = (h * 3600L + m * 60L + s).coerceAtLeast(0L)
            return (totalSec * 1000L).coerceAtMost(24L * 60L * 60L * 1000L)
        }

        return 0L
    }

    private fun parseTimestampFromUri(uri: Uri): Long {
        val rawT = try {
            uri.getQueryParameter("t") ?: uri.getQueryParameter("start")
        } catch (_: Exception) {
            null
        }
        if (!rawT.isNullOrBlank()) return parseTimestampMs(rawT)
        val fragment = uri.fragment.orEmpty()
        if (fragment.startsWith("t=", ignoreCase = true)) {
            return parseTimestampMs(fragment.substring(2))
        }
        return 0L
    }

    /**
     * Classifies the first few kilobytes of an `.m3u8` payload to distinguish
     * an HLS media/master stream manifest from an IPTV multi-channel playlist.
     */
    fun classifyM3u8Content(contentSnippet: String): ExternalMediaKind {
        val lines = contentSnippet
            .replace("\r\n", "\n")
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val hasHlsTags = lines.any { line ->
            line.startsWith("#EXT-X-TARGETDURATION", ignoreCase = true) ||
                line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true) ||
                line.startsWith("#EXT-X-MEDIA-SEQUENCE", ignoreCase = true) ||
                line.startsWith("#EXT-X-ENDLIST", ignoreCase = true) ||
                line.startsWith("#EXT-X-PLAYLIST-TYPE", ignoreCase = true) ||
                line.startsWith("#EXT-X-VERSION", ignoreCase = true)
        }
        if (hasHlsTags) return ExternalMediaKind.STREAM_HLS

        val hasIptvExtInf = lines.any { line ->
            line.startsWith("#EXTINF:-1", ignoreCase = true) ||
                line.contains("tvg-id=", ignoreCase = true) ||
                line.contains("tvg-name=", ignoreCase = true) ||
                line.contains("group-title=", ignoreCase = true)
        }
        if (hasIptvExtInf) return ExternalMediaKind.PLAYLIST_M3U

        // Count HTTP stream entries following #EXTINF
        val streamUrlLines = lines.count {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        }
        val hasExtInf = lines.any { it.startsWith("#EXTINF:", ignoreCase = true) }
        return if (hasExtInf && streamUrlLines >= 2) {
            ExternalMediaKind.PLAYLIST_M3U
        } else {
            ExternalMediaKind.STREAM_HLS
        }
    }

    fun extractUrlsFromText(text: String): List<String> {
        return URL_IN_TEXT_REGEX.findAll(text)
            .map { it.value.trimEnd('.', ',', ')', ']', ';') }
            .distinct()
            .toList()
    }

    fun extractExtension(uri: Uri): String {
        val path = uri.path.orEmpty()
        val lastSegment = path.substringAfterLast('/').substringBefore('?').substringBefore('#')
        val dot = lastSegment.lastIndexOf('.')
        if (dot in 1 until lastSegment.length - 1) {
            return lastSegment.substring(dot + 1).lowercase(Locale.US)
        }
        val lastSegFallback = uri.lastPathSegment.orEmpty().substringAfterLast('/')
        val dot2 = lastSegFallback.lastIndexOf('.')
        return if (dot2 in 1 until lastSegFallback.length - 1) {
            lastSegFallback.substring(dot2 + 1).lowercase(Locale.US)
        } else {
            ""
        }
    }

    fun deriveDisplayName(uri: Uri, fallback: String): String {
        val rawSeg = uri.lastPathSegment?.substringAfterLast('/')?.substringBefore('?')?.trim().orEmpty()
        if (rawSeg.isNotEmpty() && rawSeg != "/" && !rawSeg.all { it.isDigit() }) {
            return safeUrlDecode(rawSeg).ifBlank { fallback }
        }
        val host = uri.host?.trim().orEmpty()
        return host.ifBlank { fallback }
    }

    private fun safeUrlDecode(value: String): String {
        return try {
            URLDecoder.decode(value, Charsets.UTF_8.name())
        } catch (_: Exception) {
            value
        }
    }

    private fun buildUnsupportedUriError(rawUri: String): ParsedDeepLinkAction.Error {
        val lower = rawUri.trim().lowercase(Locale.US)
        val reason = when {
            lower.startsWith("tg:") || lower.contains("t.me/") || lower.contains("telegram.me/") ->
                "Telegram channel or message links are not handled by PrismPlay's universal media intent handler."
            lower.startsWith("rtmp://") || lower.startsWith("rtmps://") ->
                "RTMP/RTMPS streams are not natively supported in this build of PrismPlay. Use an HLS (.m3u8), DASH (.mpd), RTSP, or HTTP stream link."
            DeepLinkConfig.BLOCKED_SCHEMES.any { lower.startsWith("$it:") } ->
                "Blocked unsafe or unsupported URI scheme. PrismPlay only opens HTTP, HTTPS, RTSP, local media, or ${DeepLinkConfig.CUSTOM_SCHEME}:// links."
            else ->
                "The provided URL is invalid or points to an unsupported source."
        }
        return ParsedDeepLinkAction.Error(
            title = "Unsupported Link",
            message = reason,
            sanitizedTarget = UriSanitizer.sanitizeUrl(rawUri)
        )
    }

    @Suppress("DEPRECATION")
    private fun extractStreamUri(intent: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractMultipleStreamUris(intent: Intent): List<Uri> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        }
    }
}

/**
 * Prevents duplicate intent execution when Android delivers the same external intent twice
 * within a short window or across configuration changes.
 */
class IntentDeduplicator(
    private val windowMs: Long = DeepLinkConfig.DUPLICATE_WINDOW_MS,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private var lastFingerprint: String? = null
    private var lastHandledAtMs: Long = 0L

    @Synchronized
    fun shouldProcess(fingerprint: String?): Boolean {
        if (fingerprint.isNullOrBlank()) return false
        val now = clockMs()
        if (fingerprint == lastFingerprint && (now - lastHandledAtMs) < windowMs) {
            return false
        }
        lastFingerprint = fingerprint
        lastHandledAtMs = now
        return true
    }

    @Synchronized
    fun reset() {
        lastFingerprint = null
        lastHandledAtMs = 0L
    }
}
