package com.prismplay.streaming

import androidx.annotation.OptIn
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.drm.DrmSession
import androidx.media3.exoplayer.drm.UnsupportedDrmException
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import androidx.media3.extractor.text.SubtitleDecoderException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

/**
 * Classifies Media3 [PlaybackException] and networking/DRM/parsing failures into structured
 * [ClassifiedPlaybackError] instances with user-friendly messages and diagnostic metadata.
 */
object PlaybackErrorClassifier {

    /**
     * Classifies an HTTP status code encountered during URL resolution or stream loading.
     */
    fun classifyHttpStatus(
        statusCode: Int,
        isLiveOrManifest: Boolean = false
    ): ClassifiedPlaybackError {
        return when (statusCode) {
            401 -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.AUTHENTICATION_FAILURE,
                title = "Authentication Required (HTTP 401)",
                userMessage = "The streaming server rejected this request (HTTP 401). The stream may require authentication headers, a fresh session token, or be restricted to a specific region.",
                httpStatus = 401,
                isRetryable = true
            )
            403 -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.AUTHENTICATION_FAILURE,
                title = "Access Denied (HTTP 403)",
                userMessage = "Access to this stream was forbidden (HTTP 403). It may be geo-restricted, token-expired, or require custom Referer, Origin, or User-Agent headers.",
                httpStatus = 403,
                isRetryable = true
            )
            404 -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.EXPIRED_STREAM_URL,
                title = "Stream Not Found (HTTP 404)",
                userMessage = "The media stream or playlist could not be found (HTTP 404). The link may have expired or been removed.",
                httpStatus = 404,
                isRetryable = false
            )
            410 -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.EXPIRED_STREAM_URL,
                title = "Stream Expired (HTTP 410)",
                userMessage = "This stream URL is no longer available (HTTP 410). Request a fresh link from the source.",
                httpStatus = 410,
                isRetryable = false
            )
            416 -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.SEGMENT_LOADING_FAILURE,
                title = "Range Request Rejected (HTTP 416)",
                userMessage = "The server rejected the byte range requested for this stream (HTTP 416).",
                httpStatus = 416,
                isRetryable = true
            )
            429 -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.HTTP_NETWORK_FAILURE,
                title = "Too Many Requests (HTTP 429)",
                userMessage = "The streaming server is rate-limiting requests (HTTP 429). Wait a moment and retry.",
                httpStatus = 429,
                isRetryable = true
            )
            in 500..599 -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.HTTP_NETWORK_FAILURE,
                title = "Streaming Server Error (HTTP $statusCode)",
                userMessage = "The remote streaming server returned an error (HTTP $statusCode). Try again shortly.",
                httpStatus = statusCode,
                isRetryable = true
            )
            else -> ClassifiedPlaybackError(
                category = if (isLiveOrManifest) {
                    PlaybackErrorCategory.SEGMENT_LOADING_FAILURE
                } else {
                    PlaybackErrorCategory.HTTP_NETWORK_FAILURE
                },
                title = "HTTP Error ($statusCode)",
                userMessage = "The server returned HTTP $statusCode while loading this stream.",
                httpStatus = statusCode,
                isRetryable = true
            )
        }
    }

    /**
     * Classifies a general network [Throwable] (DNS, timeout, TLS, connection refused).
     */
    fun classifyNetworkException(error: Throwable): ClassifiedPlaybackError {
        val chain = causeChain(error)
        val root = chain.lastOrNull() ?: error
        return when {
            chain.any { it is UnknownHostException } -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.HTTP_NETWORK_FAILURE,
                title = "Host Unreachable",
                userMessage = "Could not resolve the stream server address. Check your internet connection or verify the URL.",
                rootCauseSummary = root.javaClass.simpleName,
                isRetryable = true
            )
            chain.any { it is SocketTimeoutException } -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.HTTP_NETWORK_FAILURE,
                title = "Connection Timed Out",
                userMessage = "The streaming server took too long to respond. Retry or check your network stability.",
                rootCauseSummary = root.javaClass.simpleName,
                isRetryable = true
            )
            chain.any { it is SSLException } -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.HTTP_NETWORK_FAILURE,
                title = "Secure Connection (TLS) Error",
                userMessage = "Could not establish a secure HTTPS connection to the stream server.",
                rootCauseSummary = root.javaClass.simpleName,
                isRetryable = true
            )
            chain.any { it is ConnectException } -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.HTTP_NETWORK_FAILURE,
                title = "Connection Refused",
                userMessage = "The streaming server refused the connection or is currently offline.",
                rootCauseSummary = root.javaClass.simpleName,
                isRetryable = true
            )
            else -> ClassifiedPlaybackError(
                category = PlaybackErrorCategory.HTTP_NETWORK_FAILURE,
                title = "Network Error",
                userMessage = "Network error while loading the stream. Check your connection and retry.",
                rootCauseSummary = "${root.javaClass.simpleName}: ${root.message?.take(120).orEmpty()}",
                isRetryable = true
            )
        }
    }

    /**
     * Returns true when [error] originates strictly from subtitle decoding or external subtitle
     * loading so PrismPlay can disable text tracks and keep video/audio playback uninterrupted.
     */
    @OptIn(UnstableApi::class)
    fun isSubtitleOnlyError(error: Throwable): Boolean {
        val chain = causeChain(error)
        if (chain.any { it is SubtitleDecoderException }) return true
        val combinedText = chain.joinToString(" ") {
            "${it.javaClass.simpleName} ${it.message.orEmpty()}"
        }.lowercase(Locale.US)
        return combinedText.contains("subtitledecoder") ||
            combinedText.contains("webvtt") ||
            combinedText.contains("subrip") ||
            combinedText.contains("ttmldecoder") ||
            combinedText.contains("ssadecoder") ||
            (combinedText.contains("textrenderer") && combinedText.contains("subtitle"))
    }

    /**
     * Classifies a Media3 [PlaybackException] into a [ClassifiedPlaybackError].
     */
    @OptIn(UnstableApi::class)
    fun classifyPlaybackException(
        error: PlaybackException,
        isStream: Boolean,
        isLive: Boolean = false
    ): ClassifiedPlaybackError {
        val errorCodeName = error.errorCodeName
        val chain = causeChain(error)
        val root = chain.lastOrNull() ?: error
        val rootSummary = "${root.javaClass.simpleName}: ${root.message?.take(140).orEmpty()}"

        // 1. Subtitle-only error
        if (isSubtitleOnlyError(error)) {
            return ClassifiedPlaybackError(
                category = PlaybackErrorCategory.SUBTITLE_FAILURE,
                title = "Subtitle Track Error",
                userMessage = "Subtitles could not be loaded for this stream. Video playback can continue without subtitles.",
                media3ErrorCode = errorCodeName,
                rootCauseSummary = rootSummary,
                isRetryable = false
            )
        }

        // 2. HTTP Response Code errors (401, 403, 404, 410, 416, 429, 5xx)
        val httpCodeEx = chain.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        if (httpCodeEx != null) {
            return classifyHttpStatus(httpCodeEx.responseCode, isLiveOrManifest = isLive).copy(
                media3ErrorCode = errorCodeName,
                rootCauseSummary = rootSummary
            )
        }

        // 3. DRM errors
        val isDrmCode = error.errorCode in 6000..6999
        if (isDrmCode ||
            chain.any { it is DrmSession.DrmSessionException || it is UnsupportedDrmException }
        ) {
            val unsupported = chain.filterIsInstance<UnsupportedDrmException>().firstOrNull()
            val detail = when {
                unsupported != null ->
                    "This stream requires a DRM scheme that is not supported on this device."
                error.errorCode == PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED ->
                    "Failed to acquire the DRM playback license from the license server. Check your license URL, headers, or network."
                error.errorCode == PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED ->
                    "Device DRM provisioning failed. Ensure the device is online and try again."
                error.errorCode == PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION ||
                    chain.any { it is android.media.MediaCodec.CryptoException && it.message?.contains("ERROR_DRM_NO_LICENSE", ignoreCase = true) == true } ->
                    "DRM Key Mismatch: The ClearKey pair provided for this channel does not match the stream's current encryption key (ERROR_DRM_NO_LICENSE). The channel's key may have been rotated or expired."
                else ->
                    "DRM-protected stream failed to initialize or decrypt on this device."
            }
            return ClassifiedPlaybackError(
                category = PlaybackErrorCategory.DRM_FAILURE,
                title = "DRM Playback Error",
                userMessage = detail,
                media3ErrorCode = errorCodeName,
                rootCauseSummary = rootSummary,
                isRetryable = error.errorCode == PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED
            )
        }

        // 4. Codec / Decoder errors
        val codecInitEx = chain.filterIsInstance<MediaCodecRenderer.DecoderInitializationException>().firstOrNull()
        if (codecInitEx != null ||
            error.errorCode in listOf(
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
                PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
            )
        ) {
            val isUnsupportedCodec = error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES
            val mimeInfo = codecInitEx?.mimeType?.let { " ($it)" }.orEmpty()
            return ClassifiedPlaybackError(
                category = if (isUnsupportedCodec) {
                    PlaybackErrorCategory.UNSUPPORTED_CODEC
                } else {
                    PlaybackErrorCategory.DECODER_FAILURE
                },
                title = if (isUnsupportedCodec) "Unsupported Codec$mimeInfo" else "Decoder Error$mimeInfo",
                userMessage = if (isUnsupportedCodec) {
                    "This device's video/audio decoders do not support the media codec$mimeInfo used by this stream."
                } else {
                    "The device media decoder failed while rendering this stream$mimeInfo. Try lowering quality or retrying."
                },
                media3ErrorCode = errorCodeName,
                rootCauseSummary = rootSummary,
                isRetryable = !isUnsupportedCodec
            )
        }

        // 5. Manifest / Container parsing errors
        if (chain.any { it is UnrecognizedInputFormatException } ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
        ) {
            return ClassifiedPlaybackError(
                category = PlaybackErrorCategory.UNSUPPORTED_MEDIA_FORMAT,
                title = "Unsupported Media Format",
                userMessage = "PrismPlay could not recognize the media container or stream format returned by this source.",
                media3ErrorCode = errorCodeName,
                rootCauseSummary = rootSummary,
                isRetryable = false
            )
        }

        if (error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ||
            (chain.any { it is ParserException } && isStream)
        ) {
            return ClassifiedPlaybackError(
                category = PlaybackErrorCategory.MANIFEST_PARSING_FAILURE,
                title = "Stream Manifest Error",
                userMessage = "The HLS/DASH/SmoothStreaming manifest could not be parsed. The server may have returned malformed or non-standard playlist data.",
                media3ErrorCode = errorCodeName,
                rootCauseSummary = rootSummary,
                isRetryable = true
            )
        }

        // 6. Live behind window -> segment loading / live edge recovery
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            return ClassifiedPlaybackError(
                category = PlaybackErrorCategory.SEGMENT_LOADING_FAILURE,
                title = "Behind Live Edge",
                userMessage = "Playback fell behind the live stream window. Tap Retry to jump back to the live edge.",
                media3ErrorCode = errorCodeName,
                rootCauseSummary = rootSummary,
                isRetryable = true
            )
        }

        // 7. Network / Segment I/O errors
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            chain.any { it is HttpDataSource.HttpDataSourceException || it is IOException }
        ) {
            val net = classifyNetworkException(error)
            return if (isLive && net.category == PlaybackErrorCategory.HTTP_NETWORK_FAILURE &&
                error.errorCode != PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
            ) {
                net.copy(
                    category = PlaybackErrorCategory.SEGMENT_LOADING_FAILURE,
                    title = "Stream Segment Load Failed",
                    media3ErrorCode = errorCodeName,
                    rootCauseSummary = rootSummary
                )
            } else {
                net.copy(
                    media3ErrorCode = errorCodeName,
                    rootCauseSummary = rootSummary
                )
            }
        }

        // 8. Fallback
        return ClassifiedPlaybackError(
            category = if (isStream) {
                PlaybackErrorCategory.SEGMENT_LOADING_FAILURE
            } else {
                PlaybackErrorCategory.DECODER_FAILURE
            },
            title = "Playback Error",
            userMessage = error.message?.takeIf { it.isNotBlank() }
                ?: "Playback failed ($errorCodeName). Retry or check diagnostics for details.",
            media3ErrorCode = errorCodeName,
            rootCauseSummary = rootSummary,
            isRetryable = true
        )
    }

    private fun causeChain(error: Throwable): List<Throwable> {
        val list = mutableListOf<Throwable>()
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 12 && current !in list) {
            list.add(current)
            current = current.cause
            depth++
        }
        return list
    }
}
