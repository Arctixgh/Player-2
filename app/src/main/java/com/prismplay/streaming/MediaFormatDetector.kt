package com.prismplay.streaming

import android.net.Uri
import androidx.media3.common.MimeTypes
import com.prismplay.deeplink.DeepLinkConfig
import com.prismplay.deeplink.DeepLinkParser
import com.prismplay.deeplink.ExternalMediaKind
import java.util.Locale

/**
 * Centralized, protocol-agnostic media format and playlist/manifest signature detector.
 *
 * Detection priority:
 * 1. Protocol & URL validation.
 * 2. Known URL path extensions and query format hints.
 * 3. HTTP response `Content-Type` header.
 * 4. Bounded response body signature inspection (text manifests & binary container headers).
 */
object MediaFormatDetector {

    private val HLS_STREAM_INF_REGEX = Regex("""(?im)^#EXT-X-STREAM-INF:""")
    private val HLS_SUBTITLE_MEDIA_REGEX = Regex(
        """(?im)^#EXT-X-MEDIA:[^\r\n]*TYPE=SUBTITLES[^\r\n]*$"""
    )
    private val HLS_AUDIO_MEDIA_REGEX = Regex(
        """(?im)^#EXT-X-MEDIA:[^\r\n]*TYPE=AUDIO[^\r\n]*$"""
    )
    private val HLS_ATTR_NAME_REGEX = Regex("""NAME="([^"]+)"""")
    private val HLS_ATTR_LANG_REGEX = Regex("""LANGUAGE="([^"]+)"""")
    private val DASH_TYPE_DYNAMIC_REGEX = Regex("""(?i)\btype\s*=\s*["']dynamic["']""")
    private val DASH_WIDEVINE_UUID_REGEX = Regex("""(?i)edef8ba9-79d6-4ace-a3c8-27dcd51d21ed""")
    private val DASH_PLAYREADY_UUID_REGEX = Regex("""(?i)9a04f079-9840-4286-ab92-e65be0885f95""")
    private val DASH_CLEARKEY_UUID_REGEX = Regex("""(?i)e2719d58-a985-b3c9-781a-b030af78d30e""")

    private val DIRECT_VIDEO_EXTENSIONS = setOf(
        "mp4", "m4v", "mkv", "webm", "mov", "avi", "3gp", "3g2", "flv", "ogv", "wmv"
    )
    private val DIRECT_AUDIO_EXTENSIONS = setOf(
        "mp3", "aac", "m4a", "flac", "wav", "ogg", "oga", "opus", "wma", "amr", "mka"
    )
    private val MPEG_TS_EXTENSIONS = setOf("ts", "m2ts", "mts")
    private val SUBTITLE_EXTENSIONS = setOf("srt", "vtt", "ttml", "dfxp", "ass", "ssa")

    /**
     * Quick format guess purely from URL (before any network probe).
     * Returns [DetectedMediaFormat.UNKNOWN] for extensionless or ambiguous URLs so they are probed.
     */
    fun detectFromUrlOnly(rawUrl: String): DetectedMediaFormat {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return DetectedMediaFormat.UNKNOWN
        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("rtsp://") || lower.startsWith("rtsps://")) {
            return DetectedMediaFormat.RTSP
        }

        val cleanPath = trimmed.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        val query = trimmed.substringAfter('?', "").substringBefore('#').lowercase(Locale.US)
        val fileName = cleanPath.substringAfterLast('/')
        val ext = fileName.substringAfterLast('.', "").takeIf { fileName.contains('.') }.orEmpty()

        return when {
            ext == "m3u8" || cleanPath.endsWith(".m3u8") ||
                cleanPath.contains("/.m3u8") ||
                query.contains("format=m3u8") || query.contains("format=hls") ->
                DetectedMediaFormat.HLS

            ext == "mpd" || cleanPath.contains(".mpd/") ||
                query.contains("format=mpd") || query.contains("manifest=mpd") || query.contains("type=mpd") ->
                DetectedMediaFormat.DASH

            cleanPath.endsWith(".ism/manifest") || cleanPath.contains(".ism/manifest(") ||
                cleanPath.endsWith(".isml/manifest") ->
                DetectedMediaFormat.SMOOTH_STREAMING

            ext == "m3u" -> DetectedMediaFormat.PLAYLIST_M3U
            ext in MPEG_TS_EXTENSIONS -> DetectedMediaFormat.MPEG_TS
            ext in DIRECT_VIDEO_EXTENSIONS -> DetectedMediaFormat.DIRECT_VIDEO
            ext in DIRECT_AUDIO_EXTENSIONS -> DetectedMediaFormat.DIRECT_AUDIO
            ext in SUBTITLE_EXTENSIONS -> DetectedMediaFormat.SUBTITLE
            else -> DetectedMediaFormat.UNKNOWN
        }
    }

    /**
     * Full format detection combining final resolved URL, response `Content-Type`, and a bounded
     * byte snippet (typically 8–16 KB).
     */
    fun detectFromResponse(
        finalUrl: String,
        contentType: String?,
        bodyBytes: ByteArray
    ): DetectionResult {
        val urlGuess = detectFromUrlOnly(finalUrl)
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        val textSnippet = decodeBoundedUtf8Prefix(bodyBytes)
        val trimmedText = textSnippet.trimStart('\uFEFF', ' ', '\t', '\r', '\n')

        // 1. Text manifest & playlist signatures have highest authority (even on extensionless URLs)
        if (trimmedText.startsWith("#EXTM3U", ignoreCase = true)) {
            val m3uKind = DeepLinkParser.classifyM3u8Content(trimmedText)
            if (m3uKind == ExternalMediaKind.PLAYLIST_M3U) {
                return DetectionResult(
                    format = DetectedMediaFormat.PLAYLIST_M3U,
                    explicitMimeType = null
                )
            }
            val hls = inspectHlsPlaylist(trimmedText, finalUrl)
            return DetectionResult(
                format = DetectedMediaFormat.HLS,
                explicitMimeType = MimeTypes.APPLICATION_M3U8,
                isLikelyLive = hls.isLikelyLive,
                hlsSummary = hls
            )
        }

        if (looksLikeDashMpd(trimmedText)) {
            val isLive = DASH_TYPE_DYNAMIC_REGEX.containsMatchIn(trimmedText)
            val drmHint = detectDashDrmHint(trimmedText)
            return DetectionResult(
                format = DetectedMediaFormat.DASH,
                explicitMimeType = MimeTypes.APPLICATION_MPD,
                isLikelyLive = isLive,
                detectedDrmHint = drmHint
            )
        }

        if (trimmedText.contains("<SmoothStreamingMedia", ignoreCase = true)) {
            val isLive = trimmedText.contains("""IsLive="TRUE"""", ignoreCase = true)
            return DetectionResult(
                format = DetectedMediaFormat.SMOOTH_STREAMING,
                explicitMimeType = MimeTypes.APPLICATION_SS,
                isLikelyLive = isLive
            )
        }

        // 2. Subtitle text signatures (SRT, WebVTT, TTML, ASS/SSA)
        val subtitleMime = detectSubtitleMime(finalUrl, mime, trimmedText)
        if (subtitleMime != null) {
            return DetectionResult(
                format = DetectedMediaFormat.SUBTITLE,
                explicitMimeType = subtitleMime
            )
        }

        // 3. Binary container header sniffing (MPEG-TS, MP4/M4V/MOV, MKV/WebM, OGG, FLAC, WAV, MP3)
        val binaryFormat = sniffBinaryContainer(bodyBytes)
        if (binaryFormat != null) {
            return DetectionResult(
                format = binaryFormat.first,
                explicitMimeType = binaryFormat.second,
                isLikelyLive = binaryFormat.first == DetectedMediaFormat.MPEG_TS && urlGuess != DetectedMediaFormat.DIRECT_VIDEO
            )
        }

        // 4. Content-Type header classification
        when {
            mime == "application/vnd.apple.mpegurl" ||
                mime == "application/x-mpegurl" ||
                mime == "audio/mpegurl" ||
                mime == "audio/x-mpegurl" -> {
                return DetectionResult(
                    format = DetectedMediaFormat.HLS,
                    explicitMimeType = MimeTypes.APPLICATION_M3U8
                )
            }

            mime == "application/dash+xml" -> {
                return DetectionResult(
                    format = DetectedMediaFormat.DASH,
                    explicitMimeType = MimeTypes.APPLICATION_MPD
                )
            }

            mime == "application/vnd.ms-sstr+xml" -> {
                return DetectionResult(
                    format = DetectedMediaFormat.SMOOTH_STREAMING,
                    explicitMimeType = MimeTypes.APPLICATION_SS
                )
            }

            mime == "video/mp2t" -> {
                return DetectionResult(
                    format = DetectedMediaFormat.MPEG_TS,
                    explicitMimeType = MimeTypes.VIDEO_MP2T
                )
            }

            mime.startsWith("video/") -> {
                return DetectionResult(
                    format = DetectedMediaFormat.DIRECT_VIDEO,
                    explicitMimeType = mime
                )
            }

            mime.startsWith("audio/") -> {
                return DetectionResult(
                    format = DetectedMediaFormat.DIRECT_AUDIO,
                    explicitMimeType = mime
                )
            }
        }

        // 5. Fallback to URL extension guess if response body was empty or opaque (e.g. HEAD response)
        if (urlGuess != DetectedMediaFormat.UNKNOWN) {
            return DetectionResult(
                format = urlGuess,
                explicitMimeType = urlGuess.media3MimeType
            )
        }

        // 6. Reject HTML web pages rather than feeding HTML into ExoPlayer's ProgressiveMediaSource
        if (looksLikeHtmlDocument(mime, trimmedText)) {
            return DetectionResult(
                format = DetectedMediaFormat.UNKNOWN,
                explicitMimeType = null,
                isHtmlPage = true
            )
        }

        return DetectionResult(
            format = DetectedMediaFormat.UNKNOWN,
            explicitMimeType = null
        )
    }

    fun inspectHlsPlaylist(content: String, finalUrl: String = ""): HlsInspectionSummary {
        val variants = HLS_STREAM_INF_REGEX.findAll(content).count()
        val isMaster = variants > 0 || content.contains("#EXT-X-MEDIA:", ignoreCase = true)
        val hasEndList = content.contains("#EXT-X-ENDLIST", ignoreCase = true)
        val isVod = content.contains("#EXT-X-PLAYLIST-TYPE:VOD", ignoreCase = true)
        val isMediaPlaylist = content.contains("#EXTINF:", ignoreCase = true) ||
            content.contains("#EXT-X-TARGETDURATION", ignoreCase = true)
        val isLikelyLive = when {
            isVod || hasEndList -> false
            isMediaPlaylist -> true
            // Master playlists for live FAST channels (e.g. Amagi / Samsung TV Plus) often use relative variant paths
            isMaster && (content.contains("playouts", ignoreCase = true) ||
                content.contains("live", ignoreCase = true) ||
                finalUrl.contains("playouts", ignoreCase = true) ||
                finalUrl.contains("/live/", ignoreCase = true)) -> true
            else -> false
        }

        val subtitles = HLS_SUBTITLE_MEDIA_REGEX.findAll(content).map { match ->
            val line = match.value
            val name = HLS_ATTR_NAME_REGEX.find(line)?.groupValues?.getOrNull(1)
            val lang = HLS_ATTR_LANG_REGEX.find(line)?.groupValues?.getOrNull(1)
            when {
                !name.isNullOrBlank() && !lang.isNullOrBlank() -> "$name ($lang)"
                !name.isNullOrBlank() -> name
                !lang.isNullOrBlank() -> lang
                else -> "Subtitle Track"
            }
        }.distinct().toList()

        val audios = HLS_AUDIO_MEDIA_REGEX.findAll(content).map { match ->
            val line = match.value
            val name = HLS_ATTR_NAME_REGEX.find(line)?.groupValues?.getOrNull(1)
            val lang = HLS_ATTR_LANG_REGEX.find(line)?.groupValues?.getOrNull(1)
            when {
                !name.isNullOrBlank() && !lang.isNullOrBlank() -> "$name ($lang)"
                !name.isNullOrBlank() -> name
                !lang.isNullOrBlank() -> lang
                else -> "Audio Track"
            }
        }.distinct().toList()

        val encrypted = content.contains("#EXT-X-KEY:", ignoreCase = true) &&
            !content.contains("METHOD=NONE", ignoreCase = true)

        return HlsInspectionSummary(
            isMasterPlaylist = isMaster,
            isLikelyLive = isLikelyLive,
            variantCount = variants,
            subtitleRenditions = subtitles,
            audioRenditions = audios,
            hasAesOrSampleEncryption = encrypted
        )
    }

    fun resolveSubtitleMimeType(uriString: String, fallbackMime: String? = null): String {
        val cleanPath = uriString.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        val ext = cleanPath.substringAfterLast('.', "")
        val byExt = when (ext) {
            "vtt", "webvtt" -> MimeTypes.TEXT_VTT
            "ttml", "dfxp", "xml" -> MimeTypes.APPLICATION_TTML
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "srt" -> MimeTypes.APPLICATION_SUBRIP
            else -> DeepLinkConfig.subtitleMimeTypeForExtension(ext)
        }
        return byExt
            ?: DeepLinkConfig.subtitleMimeTypeForMime(fallbackMime)
            ?: MimeTypes.APPLICATION_SUBRIP
    }

    private fun detectSubtitleMime(url: String, mime: String, text: String): String? {
        val byMime = when (mime) {
            "text/vtt", "text/webvtt" -> MimeTypes.TEXT_VTT
            "application/ttml+xml" -> MimeTypes.APPLICATION_TTML
            "application/x-subrip", "text/srt", "application/srt" -> MimeTypes.APPLICATION_SUBRIP
            "text/x-ssa", "text/x-ass", "application/x-ssa", "application/x-ass" -> MimeTypes.TEXT_SSA
            else -> null
        }
        if (byMime != null) return byMime

        val upper = text.take(1024).uppercase(Locale.US)
        return when {
            upper.startsWith("WEBVTT") -> MimeTypes.TEXT_VTT
            upper.contains("<TT ") || upper.contains("<TT:") || upper.contains("HTTP://WWW.W3.ORG/NS/TTML") ->
                MimeTypes.APPLICATION_TTML
            upper.contains("[SCRIPT INFO]") && upper.contains("DIALOGUE:") -> MimeTypes.TEXT_SSA
            text.take(256).contains("-->") && !upper.contains("<HTML") -> MimeTypes.APPLICATION_SUBRIP
            else -> {
                val ext = url.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.US)
                if (ext in SUBTITLE_EXTENSIONS) resolveSubtitleMimeType(url) else null
            }
        }
    }

    private fun looksLikeDashMpd(trimmedText: String): Boolean {
        val head = trimmedText.take(2048)
        return head.contains("<MPD", ignoreCase = true) &&
            (head.contains("urn:mpeg:dash:schema:mpd", ignoreCase = true) ||
                head.contains("<Period", ignoreCase = true) ||
                head.contains("<AdaptationSet", ignoreCase = true) ||
                head.contains("mediaPresentationDuration", ignoreCase = true) ||
                head.contains("minimumUpdatePeriod", ignoreCase = true))
    }

    private fun detectDashDrmHint(trimmedText: String): DrmSchemeType {
        return when {
            DASH_WIDEVINE_UUID_REGEX.containsMatchIn(trimmedText) -> DrmSchemeType.WIDEVINE
            DASH_CLEARKEY_UUID_REGEX.containsMatchIn(trimmedText) -> DrmSchemeType.CLEARKEY
            DASH_PLAYREADY_UUID_REGEX.containsMatchIn(trimmedText) -> DrmSchemeType.PLAYREADY
            else -> DrmSchemeType.NONE
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun sniffBinaryContainer(bytes: ByteArray): Pair<DetectedMediaFormat, String?>? {
        if (bytes.size < 4) return null

        // MPEG-TS: sync byte 0x47 at byte 0 and byte 188 (standard 188-byte TS packets)
        if (bytes.size >= 376 &&
            bytes[0] == 0x47.toByte() &&
            bytes[188] == 0x47.toByte()
        ) {
            return DetectedMediaFormat.MPEG_TS to MimeTypes.VIDEO_MP2T
        }

        // MP4 / MOV / M4V / M4A: ISO BMFF box 'ftyp' at offset 4..7
        if (bytes.size >= 12 &&
            bytes[4] == 'f'.code.toByte() &&
            bytes[5] == 't'.code.toByte() &&
            bytes[6] == 'y'.code.toByte() &&
            bytes[7] == 'p'.code.toByte()
        ) {
            val brand = String(bytes, 8, 4, Charsets.US_ASCII).lowercase(Locale.US)
            return if (brand.startsWith("m4a")) {
                DetectedMediaFormat.DIRECT_AUDIO to MimeTypes.AUDIO_MP4
            } else {
                DetectedMediaFormat.DIRECT_VIDEO to MimeTypes.VIDEO_MP4
            }
        }

        // Matroska / WebM: EBML magic 1A 45 DF A3
        if (bytes[0] == 0x1A.toByte() &&
            bytes[1] == 0x45.toByte() &&
            bytes[2] == 0xDF.toByte() &&
            bytes[3] == 0xA3.toByte()
        ) {
            val headerAscii = String(bytes, 0, minOf(bytes.size, 64), Charsets.ISO_8859_1)
            val mime = if (headerAscii.contains("webm", ignoreCase = true)) MimeTypes.VIDEO_WEBM else MimeTypes.VIDEO_MATROSKA
            return DetectedMediaFormat.DIRECT_VIDEO to mime
        }

        // FLAC: "fLaC"
        if (bytes[0] == 'f'.code.toByte() && bytes[1] == 'L'.code.toByte() &&
            bytes[2] == 'a'.code.toByte() && bytes[3] == 'C'.code.toByte()
        ) {
            return DetectedMediaFormat.DIRECT_AUDIO to MimeTypes.AUDIO_FLAC
        }

        // OGG: "OggS"
        if (bytes[0] == 'O'.code.toByte() && bytes[1] == 'g'.code.toByte() &&
            bytes[2] == 'g'.code.toByte() && bytes[3] == 'S'.code.toByte()
        ) {
            return DetectedMediaFormat.DIRECT_AUDIO to MimeTypes.AUDIO_OGG
        }

        // WAV: "RIFF"...."WAVE"
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() && bytes[11] == 'E'.code.toByte()
        ) {
            return DetectedMediaFormat.DIRECT_AUDIO to MimeTypes.AUDIO_WAV
        }

        // MP3: "ID3" tag
        if (bytes[0] == 'I'.code.toByte() && bytes[1] == 'D'.code.toByte() && bytes[2] == '3'.code.toByte()) {
            return DetectedMediaFormat.DIRECT_AUDIO to MimeTypes.AUDIO_MPEG
        }

        return null
    }

    private fun looksLikeHtmlDocument(mime: String, trimmedText: String): Boolean {
        if (mime == "text/html" || mime == "application/xhtml+xml") return true
        val prefix = trimmedText.take(256).lowercase(Locale.US)
        return prefix.startsWith("<!doctype html") ||
            prefix.startsWith("<html") ||
            prefix.contains("<head>")
    }

    private fun decodeBoundedUtf8Prefix(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val limit = minOf(bytes.size, 16_384)
        return String(bytes, 0, limit, Charsets.UTF_8)
    }

    fun inferFriendlyTitleFromUrl(url: String, fallback: String = "Network Stream"): String {
        return try {
            val uri = Uri.parse(url)
            val segments = uri.pathSegments.orEmpty().filter { it.isNotBlank() }
            val candidate = segments.lastOrNull()?.let { last ->
                val lower = last.lowercase(Locale.US)
                if (lower in setOf("playlist.m3u8", "master.m3u8", "index.m3u8", "manifest.mpd", "manifest") && segments.size >= 2) {
                    segments[segments.size - 2]
                } else {
                    last.substringBeforeLast('.')
                }
            }
            candidate
                ?.replace('_', ' ')
                ?.replace('-', ' ')
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                ?.takeIf { it.length >= 2 }
                ?: uri.host?.takeIf { it.isNotBlank() }
                ?: fallback
        } catch (_: Throwable) {
            fallback
        }
    }

    data class DetectionResult(
        val format: DetectedMediaFormat,
        val explicitMimeType: String?,
        val isLikelyLive: Boolean = false,
        val hlsSummary: HlsInspectionSummary? = null,
        val detectedDrmHint: DrmSchemeType = DrmSchemeType.NONE,
        val isHtmlPage: Boolean = false
    )
}
