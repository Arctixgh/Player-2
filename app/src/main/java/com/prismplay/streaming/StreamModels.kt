package com.prismplay.streaming

import androidx.media3.common.MimeTypes

/**
 * Detected streaming / container media format used to select the optimal Media3 MediaSource.
 */
enum class DetectedMediaFormat(
    val displayLabel: String,
    val media3MimeType: String?,
    val mediaSourceName: String
) {
    HLS("HLS", MimeTypes.APPLICATION_M3U8, "HlsMediaSource"),
    DASH("DASH", MimeTypes.APPLICATION_MPD, "DashMediaSource"),
    SMOOTH_STREAMING("SmoothStreaming", MimeTypes.APPLICATION_SS, "SsMediaSource"),
    RTSP("RTSP", MimeTypes.APPLICATION_RTSP, "RtspMediaSource"),
    MPEG_TS("MPEG-TS", MimeTypes.VIDEO_MP2T, "ProgressiveMediaSource"),
    DIRECT_VIDEO("Direct Video", null, "ProgressiveMediaSource"),
    DIRECT_AUDIO("Direct Audio", null, "ProgressiveMediaSource"),
    PLAYLIST_M3U("M3U Playlist", null, "IptvM3uParser"),
    SUBTITLE("Subtitle", null, "SubtitleConfiguration"),
    UNKNOWN("Auto-Detect", null, "DefaultMediaSourceFactory")
}

/**
 * Supported / detected DRM scheme classification.
 */
enum class DrmSchemeType(val displayLabel: String) {
    NONE("None"),
    CLEARKEY("ClearKey"),
    WIDEVINE("Widevine"),
    PLAYREADY("PlayReady"),
    FAIRPLAY("FairPlay"),
    UNSUPPORTED("Unsupported DRM")
}

/**
 * Structured playback and resolution error classification.
 */
enum class PlaybackErrorCategory(val label: String) {
    INVALID_URL("Invalid URL"),
    URL_RESOLUTION_FAILURE("URL Resolution Failed"),
    UNSUPPORTED_MEDIA_FORMAT("Unsupported Format"),
    UNSUPPORTED_CODEC("Unsupported Codec"),
    HTTP_NETWORK_FAILURE("Network Error"),
    EXPIRED_STREAM_URL("Expired Stream"),
    AUTHENTICATION_FAILURE("Authentication Required"),
    DRM_FAILURE("DRM Error"),
    MANIFEST_PARSING_FAILURE("Manifest Error"),
    SEGMENT_LOADING_FAILURE("Segment Load Error"),
    SUBTITLE_FAILURE("Subtitle Error"),
    DECODER_FAILURE("Decoder Failure"),
    UNSUPPORTED_PROTOCOL("Unsupported Protocol")
}

/**
 * Classified user-facing and diagnostic playback error.
 */
data class ClassifiedPlaybackError(
    val category: PlaybackErrorCategory,
    val title: String,
    val userMessage: String,
    val httpStatus: Int? = null,
    val media3ErrorCode: String? = null,
    val rootCauseSummary: String? = null,
    val isRetryable: Boolean = true
)

/**
 * Parsed HLS master or media playlist inspection metadata (from bounded snippet inspection).
 */
data class HlsInspectionSummary(
    val isMasterPlaylist: Boolean = false,
    val isLikelyLive: Boolean = false,
    val variantCount: Int = 0,
    val subtitleRenditions: List<String> = emptyList(),
    val audioRenditions: List<String> = emptyList(),
    val hasAesOrSampleEncryption: Boolean = false
)

/**
 * Complete output of PrismPlay's universal URL resolution and format detection pipeline.
 */
data class ResolvedStreamPlan(
    val originalUrl: String,
    val resolvedUrl: String,
    val redirectChain: List<String> = emptyList(),
    val detectedFormat: DetectedMediaFormat = DetectedMediaFormat.UNKNOWN,
    val explicitMimeType: String? = detectedFormat.media3MimeType,
    val mediaSourceName: String = detectedFormat.mediaSourceName,
    val httpStatus: Int? = null,
    val contentType: String? = null,
    val isLikelyLive: Boolean = false,
    val playlistVariantCount: Int = 0,
    val subtitleRenditions: List<String> = emptyList(),
    val audioRenditions: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    val drmScheme: DrmSchemeType = DrmSchemeType.NONE,
    val drmLicenseType: String? = null,
    val drmLicenseKeyOrUrl: String? = null,
    val drmLicenseHeaders: Map<String, String> = emptyMap(),
    val suggestedTitle: String? = null,
    val warnings: List<String> = emptyList()
)

/**
 * Outcome of [UniversalStreamResolver.resolve].
 */
sealed class StreamResolutionOutcome {
    data class Playable(val plan: ResolvedStreamPlan) : StreamResolutionOutcome()
    data class Playlist(
        val originalUrl: String,
        val resolvedUrl: String,
        val redirectChain: List<String>,
        val displayName: String,
        val canDirectPlayAsStream: Boolean
    ) : StreamResolutionOutcome()

    data class Subtitle(
        val originalUrl: String,
        val resolvedUrl: String,
        val displayName: String,
        val mimeType: String
    ) : StreamResolutionOutcome()

    data class Failed(
        val error: ClassifiedPlaybackError,
        val originalUrl: String,
        val resolvedUrl: String? = null,
        val redirectChain: List<String> = emptyList()
    ) : StreamResolutionOutcome()
}
