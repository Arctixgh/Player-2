package com.example.deeplink

import androidx.media3.common.MimeTypes
import com.example.streaming.ResolvedStreamPlan

/**
 * Central configuration for PrismPlay's universal deep link scheme, verified HTTPS App Links,
 * and supported external media formats.
 */
object DeepLinkConfig {
    /** Unique lowercase custom URI scheme aligned with the PrismPlay brand identity. */
    const val CUSTOM_SCHEME = "prismplay"

    /** Verified HTTPS domain for Android App Links (Cloudflare Workers static assets). */
    const val APP_LINK_HOST = "prismplay.arctixapis.workers.dev"
    const val APP_LINK_PATH_PREFIX = "/open"
    val APP_LINK_SUPPORTED_PATH_PREFIXES = listOf("/open", "/PrismPlay/open", "/prismplay/open")
    const val ASSET_LINKS_URL = "https://prismplay.arctixapis.workers.dev/.well-known/assetlinks.json"

    fun buildAppLinkUrl(route: String, query: String? = null): String {
        val cleanRoute = route.trim().trim('/')
        val base = if (cleanRoute.isEmpty()) {
            "https://$APP_LINK_HOST$APP_LINK_PATH_PREFIX"
        } else {
            "https://$APP_LINK_HOST$APP_LINK_PATH_PREFIX/$cleanRoute"
        }
        return if (query.isNullOrBlank()) base else "$base?${query.removePrefix("?")}"
    }

    /** Extra marker placed on Intents after dispatch to prevent duplicate processing. */
    const val EXTRA_INTENT_HANDLED = "com.aistudio.apexplayer.vqxlyt.EXTRA_DEEP_LINK_HANDLED"

    /** Deduplication window for rapid duplicate external intent deliveries (milliseconds). */
    const val DUPLICATE_WINDOW_MS = 2_500L

    val VIDEO_EXTENSIONS = setOf(
        "mp4", "m4v", "mkv", "webm", "avi", "mov", "3gp", "3g2", "ts", "m2ts", "mts", "flv", "ogv", "wmv"
    )

    val AUDIO_EXTENSIONS = setOf(
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus", "wma", "amr"
    )

    val STREAM_MANIFEST_EXTENSIONS = setOf("m3u8", "mpd")

    val PLAYLIST_EXTENSIONS = setOf("m3u", "m3u8")

    val SUBTITLE_EXTENSIONS = setOf("srt", "vtt", "ttml", "dfxp", "ass", "ssa")

    val ALLOWED_NETWORK_SCHEMES = setOf("http", "https", "rtsp", "rtsps")

    val BLOCKED_SCHEMES = setOf(
        "javascript", "data", "vbscript", "intent", "android-app",
        "tel", "sms", "smsto", "mailto", "geo", "market", "blob",
        "tg", "ftp", "ftps", "ssh", "adb"
    )

    val BLOCKED_EXTERNAL_HOSTS = setOf(
        "t.me", "telegram.me", "telegram.dog", "web.telegram.org"
    )

    fun subtitleMimeTypeForExtension(ext: String): String? = when (ext.lowercase()) {
        "srt" -> MimeTypes.APPLICATION_SUBRIP
        "vtt" -> MimeTypes.TEXT_VTT
        "ttml", "dfxp" -> MimeTypes.APPLICATION_TTML
        "ass", "ssa" -> MimeTypes.TEXT_SSA
        else -> null
    }

    fun subtitleMimeTypeForMime(mimeType: String?): String? {
        val lower = mimeType?.lowercase()?.substringBefore(';')?.trim() ?: return null
        return when (lower) {
            "application/x-subrip", "text/srt", "application/srt" -> MimeTypes.APPLICATION_SUBRIP
            "text/vtt", "text/webvtt" -> MimeTypes.TEXT_VTT
            "application/ttml+xml" -> MimeTypes.APPLICATION_TTML
            "text/x-ssa", "text/x-ass", "application/x-ssa", "application/x-ass" -> MimeTypes.TEXT_SSA
            else -> null
        }
    }
}

enum class ExternalMediaKind {
    VIDEO,
    AUDIO,
    STREAM_HLS,
    STREAM_DASH,
    STREAM_SMOOTH,
    STREAM_RTSP,
    PLAYLIST_M3U,
    SUBTITLE
}

data class IncomingMediaItem(
    val uri: String,
    val title: String,
    val kind: ExternalMediaKind,
    val startPositionMs: Long = 0L,
    val isStream: Boolean = uri.startsWith("http://", ignoreCase = true) ||
        uri.startsWith("https://", ignoreCase = true) ||
        uri.startsWith("rtsp://", ignoreCase = true) ||
        uri.startsWith("rtsps://", ignoreCase = true),
    val externalSubtitleUri: String? = null,
    val externalSubtitleMime: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val needsM3u8Probe: Boolean = false,
    val needsRemoteResolution: Boolean = false,
    val resolvedPlan: ResolvedStreamPlan? = null
)

sealed class ParsedDeepLinkAction {
    data class PlayMedia(
        val items: List<IncomingMediaItem>,
        val queueOnly: Boolean = false
    ) : ParsedDeepLinkAction()

    data class ImportPlaylist(
        val uri: String,
        val displayName: String,
        val isRemote: Boolean,
        val canDirectPlayAsStream: Boolean = false
    ) : ParsedDeepLinkAction()

    data class AttachSubtitle(
        val uri: String,
        val displayName: String,
        val mimeType: String
    ) : ParsedDeepLinkAction()

    data object OpenHistory : ParsedDeepLinkAction()
    data object OpenSettings : ParsedDeepLinkAction()

    data class Error(
        val title: String,
        val message: String,
        val sanitizedTarget: String? = null,
        val retryable: Boolean = false
    ) : ParsedDeepLinkAction()

    data object Ignored : ParsedDeepLinkAction()
}

sealed class DeepLinkUiEvent {
    data object Idle : DeepLinkUiEvent()

    data class Resolving(
        val label: String,
        val sanitizedTarget: String? = null
    ) : DeepLinkUiEvent()

    data class ConfirmPlaybackOrQueue(
        val items: List<IncomingMediaItem>,
        val currentlyPlayingTitle: String
    ) : DeepLinkUiEvent()

    data class ConfirmPlaylistAction(
        val uri: String,
        val displayName: String,
        val isRemote: Boolean,
        val canDirectPlayAsStream: Boolean
    ) : DeepLinkUiEvent()

    data class ConfirmSubtitleAttach(
        val uri: String,
        val displayName: String,
        val mimeType: String,
        val activeVideoTitle: String?
    ) : DeepLinkUiEvent()

    data class ErrorDialog(
        val title: String,
        val message: String,
        val sanitizedTarget: String? = null,
        val canRetry: Boolean = false
    ) : DeepLinkUiEvent()
}

data class PendingExternalSubtitle(
    val uri: String,
    val displayName: String,
    val mimeType: String
)
