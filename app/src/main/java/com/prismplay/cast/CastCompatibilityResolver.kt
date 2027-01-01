package com.prismplay.cast

import com.prismplay.diagnostics.UriSanitizer
import com.prismplay.streaming.MediaFormatDetector
import java.net.URI
import java.util.Locale

object CastCompatibilityResolver {

    private val SENSITIVE_HEADER_KEYS = setOf(
        "authorization",
        "proxy-authorization",
        "cookie",
        "set-cookie",
        "x-api-key",
        "x-auth-token",
        "x-access-token",
        "x-session-token"
    )

    private val SUPPORTED_LOCAL_VIDEO_EXT = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mov" to "video/mp4",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "ts" to "video/mp2t",
        "mts" to "video/mp2t",
        "m2ts" to "video/mp2t",
        "3gp" to "video/3gpp",
        "avi" to "video/x-msvideo"
    )

    private val SUPPORTED_LOCAL_AUDIO_EXT = mapOf(
        "mp3" to "audio/mpeg",
        "aac" to "audio/aac",
        "m4a" to "audio/mp4",
        "flac" to "audio/flac",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "opus" to "audio/opus"
    )

    fun evaluate(
        source: CastMediaSource,
        targetProtocol: CastProtocol? = null
    ): CastCompatibilityResult {
        val rawUri = source.uri.trim()
        if (rawUri.isBlank()) {
            return CastCompatibilityResult.Blocked(
                reasonCode = "EMPTY_URI",
                userMessage = "No active video or audio is loaded to cast."
            )
        }

        val hasDrm = !source.drmLicenseType.isNullOrBlank() &&
            !source.drmLicenseType.equals("none", ignoreCase = true) ||
            !source.drmLicenseKey.isNullOrBlank()
        if (hasDrm) {
            return CastCompatibilityResult.Blocked(
                reasonCode = "DRM_PROTECTED",
                userMessage = "DRM-protected media (${source.drmLicenseType ?: "encrypted"}) cannot be cast to external TV receivers."
            )
        }

        val lower = rawUri.lowercase(Locale.US)
        val isLocal = source.isLocalContent ||
            lower.startsWith("content://") ||
            lower.startsWith("file://") ||
            rawUri.startsWith("/")

        val isHttp = lower.startsWith("http://") || lower.startsWith("https://")
        if (!isLocal && !isHttp) {
            val scheme = rawUri.substringBefore("://", "stream").uppercase(Locale.US)
            return CastCompatibilityResult.Blocked(
                reasonCode = "UNSUPPORTED_SCHEME",
                userMessage = "$scheme streams are not supported by Chromecast or DLNA HTTP TV receivers."
            )
        }

        if (isHttp && hasEmbeddedUserInfo(rawUri)) {
            return CastCompatibilityResult.Blocked(
                reasonCode = "EMBEDDED_CREDENTIALS",
                userMessage = "Streams with embedded username/password credentials in the URL cannot be safely sent to an external TV."
            )
        }

        if (isHttp) {
            val hasSensitiveHeaders = source.headers.keys.any { key ->
                val clean = key.trim().lowercase(Locale.US)
                clean in SENSITIVE_HEADER_KEYS ||
                    clean.contains("token") ||
                    clean.contains("secret") ||
                    clean.contains("auth") ||
                    clean.contains("cookie")
            }
            if (hasSensitiveHeaders) {
                return CastCompatibilityResult.Blocked(
                    reasonCode = "PRIVATE_AUTH_HEADERS",
                    userMessage = "This stream requires private authentication headers that cannot be securely forwarded to Chromecast or DLNA TVs."
                )
            }
        }

        val mime = resolveMimeType(source, isLocal)
        if (mime == null) {
            return CastCompatibilityResult.Blocked(
                reasonCode = "UNSUPPORTED_FORMAT",
                userMessage = "This media format is not compatible with external TV casting."
            )
        }

        val isAdaptiveManifest = mime == "application/x-mpegURL" || mime == "application/dash+xml"
        val needsDlnaHttpProxy = targetProtocol == CastProtocol.DLNA &&
            !isLocal &&
            !source.isLiveStream &&
            !isAdaptiveManifest
        val requiresProxy = isLocal || needsDlnaHttpProxy

        val warnings = mutableListOf<String>()
        if (isHttp && !needsDlnaHttpProxy && source.headers.isNotEmpty()) {
            warnings += "External TVs stream directly from the source URL and may ignore custom HTTP headers."
        }
        if (source.isIptv && targetProtocol == CastProtocol.DLNA && isAdaptiveManifest) {
            warnings += "Adaptive HLS/DASH IPTV streams depend on TV firmware support under DLNA; Chromecast is recommended if the TV fails to start."
        } else if (!isLocal && targetProtocol == CastProtocol.DLNA && isAdaptiveManifest) {
            warnings += "Some DLNA TVs only support progressive MP4/TS streams rather than adaptive HLS/DASH manifests."
        }
        if (source.audioTrackCount > 1) {
            warnings += "External TV plays the receiver's primary audio track (${source.audioTrackCount} tracks detected)."
        }

        val subtitleEval = evaluateExternalSubtitle(source.subtitleUri, source.subtitleMimeType)
        if (source.subtitleUri != null && !subtitleEval.first) {
            warnings += "Attached subtitle format is not web-castable (${subtitleEval.second}); video will cast without external subtitles."
        } else if (source.subtitleUri != null && targetProtocol == CastProtocol.DLNA) {
            warnings += "External subtitle tracks may not display on basic DLNA TVs."
        }

        val protocolInfo = buildDlnaProtocolInfo(mime)
        return CastCompatibilityResult.Compatible(
            resolvedMimeType = mime,
            dlnaProtocolInfo = protocolInfo,
            requiresLocalProxy = requiresProxy,
            subtitleCompatibleForCast = subtitleEval.first,
            subtitleCompatibleForDlna = false,
            warnings = warnings,
            sanitizedDisplaySource = UriSanitizer.sanitizeUrl(rawUri)
        )
    }

    fun resolveMimeType(source: CastMediaSource, isLocal: Boolean = source.isLocalContent): String? {
        val explicit = source.mimeType?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
        if (explicit != null && (explicit.startsWith("video/") || explicit.startsWith("audio/") ||
                explicit == "application/x-mpegurl" || explicit == "application/vnd.apple.mpegurl" ||
                explicit == "application/dash+xml")
        ) {
            return when (explicit) {
                "application/vnd.apple.mpegurl" -> "application/x-mpegURL"
                else -> explicit
            }
        }

        val cleanPath = source.uri.substringBefore("?").substringBefore("#").lowercase(Locale.US)
        val ext = cleanPath.substringAfterLast('.', "")
        if (ext.isNotEmpty() && ext.length <= 6) {
            SUPPORTED_LOCAL_VIDEO_EXT[ext]?.let { return it }
            SUPPORTED_LOCAL_AUDIO_EXT[ext]?.let { return it }
        }

        if (!isLocal) {
            val detected = MediaFormatDetector.detectFromUrlOnly(source.uri)
            when (detected.media3MimeType) {
                "application/x-mpegURL" -> return "application/x-mpegURL"
                "application/dash+xml" -> return "application/dash+xml"
                "video/mp4" -> return "video/mp4"
                "video/x-matroska" -> return "video/x-matroska"
                "video/webm" -> return "video/webm"
                "video/mp2t" -> return "video/mp2t"
            }
            if (cleanPath.contains(".m3u8") || cleanPath.contains("/hls/")) {
                return "application/x-mpegURL"
            }
            if (cleanPath.contains(".mpd") || cleanPath.contains("/dash/")) {
                return "application/dash+xml"
            }
            return if (source.isAudioOnly) "audio/mpeg" else "video/mp4"
        }

        // Local content:// URI without file extension in URI path (e.g., content://media/external/video/media/42)
        val lowerTitle = source.title.lowercase(Locale.US)
        val titleExt = lowerTitle.substringAfterLast('.', "")
        if (titleExt.isNotEmpty() && titleExt.length <= 6) {
            SUPPORTED_LOCAL_VIDEO_EXT[titleExt]?.let { return it }
            SUPPORTED_LOCAL_AUDIO_EXT[titleExt]?.let { return it }
        }

        return if (source.isAudioOnly) "audio/mpeg" else "video/mp4"
    }

    fun buildDlnaProtocolInfo(mimeType: String): String {
        val cleanMime = mimeType.substringBefore(';').trim().ifBlank { "video/mp4" }
        return "http-get:*:$cleanMime:DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000"
    }

    fun evaluateExternalSubtitle(uri: String?, mimeType: String?): Pair<Boolean, String> {
        if (uri.isNullOrBlank()) return false to "none"
        val lowerUri = uri.substringBefore("?").lowercase(Locale.US)
        val lowerMime = mimeType.orEmpty().lowercase(Locale.US)
        return when {
            lowerMime.contains("vtt") || lowerUri.endsWith(".vtt") -> true to "WebVTT"
            lowerMime.contains("subrip") || lowerUri.endsWith(".srt") -> true to "SRT→WebVTT"
            else -> false to (lowerUri.substringAfterLast('.', "unknown").uppercase(Locale.US))
        }
    }

    private fun hasEmbeddedUserInfo(rawUrl: String): Boolean {
        return try {
            !URI(rawUrl).userInfo.isNullOrBlank()
        } catch (_: Throwable) {
            val authority = rawUrl.substringAfter("://", "").substringBefore("/")
            authority.contains("@") && authority.substringBefore("@").contains(":")
        }
    }
}
