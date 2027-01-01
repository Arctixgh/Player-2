package com.prismplay.streaming

import androidx.media3.common.MimeTypes
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import com.prismplay.diagnostics.UriSanitizer
import com.prismplay.iptv.IptvM3uParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Single HTTP probe hop response returned by [StreamHttpProbe].
 */
data class StreamHttpProbeResponse(
    val statusCode: Int,
    val contentType: String? = null,
    val location: String? = null,
    val bodyBytes: ByteArray = ByteArray(0)
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StreamHttpProbeResponse) return false
        return statusCode == other.statusCode &&
            contentType == other.contentType &&
            location == other.location &&
            bodyBytes.contentEquals(other.bodyBytes)
    }

    override fun hashCode(): Int {
        var result = statusCode
        result = 31 * result + (contentType?.hashCode() ?: 0)
        result = 31 * result + (location?.hashCode() ?: 0)
        result = 31 * result + bodyBytes.contentHashCode()
        return result
    }
}

/**
 * Injectable HTTP probe interface so redirect resolution and media inspection are fully testable
 * offline with deterministic fake servers.
 */
interface StreamHttpProbe {
    suspend fun probe(
        url: String,
        headers: Map<String, String>,
        rangeEndBytes: Int?
    ): StreamHttpProbeResponse
}

/**
 * Production [StreamHttpProbe] backed by [StreamingHttpClientFactory.manualRedirectProbeClient].
 * Performs a bounded `GET` (preferring `Range: bytes=0-16383`) and closes the stream immediately
 * after reading at most [MAX_INSPECT_BYTES] bytes so large MP4/MKV/live streams are never buffered.
 */
class OkHttpStreamHttpProbe(
    private val client: OkHttpClient = StreamingHttpClientFactory.manualRedirectProbeClient
) : StreamHttpProbe {

    override suspend fun probe(
        url: String,
        headers: Map<String, String>,
        rangeEndBytes: Int?
    ): StreamHttpProbeResponse = withContext(Dispatchers.IO) {
        val firstResponse = executeBoundedGet(url, headers, rangeEndBytes)
        // Some HLS/DASH/live endpoints reject Range headers with 416, 405, or 501 — retry once without Range
        if (rangeEndBytes != null && firstResponse.statusCode in setOf(416, 405, 501)) {
            return@withContext executeBoundedGet(url, headers, null)
        }
        firstResponse
    }

    private fun executeBoundedGet(
        url: String,
        headers: Map<String, String>,
        rangeEndBytes: Int?
    ): StreamHttpProbeResponse {
        val requestBuilder = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "*/*")

        var hasUserAgent = false
        headers.forEach { (k, v) ->
            val key = k.trim()
            val value = v.trim()
            if (key.isNotEmpty() && value.isNotEmpty()) {
                if (key.equals("User-Agent", ignoreCase = true)) {
                    hasUserAgent = true
                }
                requestBuilder.header(key, value)
            }
        }
        if (!hasUserAgent) {
            requestBuilder.header("User-Agent", StreamingHttpClientFactory.DEFAULT_USER_AGENT)
        }
        if (rangeEndBytes != null && rangeEndBytes > 0) {
            requestBuilder.header("Range", "bytes=0-$rangeEndBytes")
        }

        val call = client.newCall(requestBuilder.build())
        call.execute().use { response ->
            val statusCode = response.code
            val contentType = response.header("Content-Type")
            val location = response.header("Location")
            val isRedirect = statusCode in REDIRECT_STATUS_CODES

            val bodyBytes = if (!isRedirect && statusCode in 200..299) {
                readUpToBytes(response.body?.byteStream(), MAX_INSPECT_BYTES)
            } else {
                ByteArray(0)
            }

            // Cancel call before closing if there is more unread stream data (e.g. infinite live MPEG-TS)
            if (bodyBytes.size >= MAX_INSPECT_BYTES) {
                call.cancel()
            }

            return StreamHttpProbeResponse(
                statusCode = statusCode,
                contentType = contentType,
                location = location,
                bodyBytes = bodyBytes
            )
        }
    }

    private fun readUpToBytes(input: java.io.InputStream?, limit: Int): ByteArray {
        if (input == null || limit <= 0) return ByteArray(0)
        val out = ByteArrayOutputStream(minOf(limit, 4096))
        val buffer = ByteArray(4096)
        var remaining = limit
        while (remaining > 0) {
            val read = try {
                input.read(buffer, 0, minOf(buffer.size, remaining))
            } catch (_: Throwable) {
                break
            }
            if (read <= 0) break
            out.write(buffer, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    companion object {
        const val MAX_INSPECT_BYTES = 16_384
        val REDIRECT_STATUS_CODES = setOf(301, 302, 303, 307, 308)
    }
}

/**
 * Universal streaming URL resolution, redirect following, header protection, and format detection
 * pipeline for PrismPlay.
 *
 * Handles:
 * - Multi-hop HTTP redirects (301/302/303/307/308), relative `Location` headers, and redirect loop detection
 * - Extensionless / shortened / tokenized streaming URLs (e.g. `https://jmp2.uk/stvp-IN3000010V5`)
 * - Bounded body signature sniffing (HLS master/media, DASH MPD, SmoothStreaming, MPEG-TS, MP4/MKV/WebM,
 *   audio containers, SRT/VTT/TTML/ASS subtitles, IPTV M3U playlists, and HTML page rejection)
 * - Host-scoped sensitive header protection (`Authorization`/`Cookie` never leak across unrelated redirect hosts)
 * - RTSP direct planning, honest RTMP unsupported-protocol classification, and DRM capability validation
 */
class UniversalStreamResolver(
    private val probe: StreamHttpProbe = OkHttpStreamHttpProbe(),
    private val drmCapabilityChecker: DrmCapabilityChecker = DefaultDrmCapabilityChecker
) {

    suspend fun resolve(
        rawUrl: String,
        customHeaders: Map<String, String> = emptyMap(),
        drmLicenseType: String? = null,
        drmLicenseKeyOrUrl: String? = null,
        drmLicenseHeaders: Map<String, String> = emptyMap(),
        suggestedTitle: String? = null
    ): StreamResolutionOutcome {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return failed(
                originalUrl = rawUrl,
                error = ClassifiedPlaybackError(
                    category = PlaybackErrorCategory.INVALID_URL,
                    title = "Empty Stream URL",
                    userMessage = "Enter or paste a valid media stream URL to start playback.",
                    isRetryable = false
                )
            )
        }

        // Preserve Kodi/IPTV inline pipe headers (e.g. https://host/stream.m3u8|Referer=...)
        val (cleanUrl, inlineHeaders) = IptvM3uParser.splitInlinePipeHeaders(trimmed, preserveCase = true)
        val mergedHeaders = LinkedHashMap<String, String>().apply {
            putAll(inlineHeaders)
            putAll(customHeaders)
        }

        val scheme = extractScheme(cleanUrl)
        if (scheme == null) {
            return failed(
                originalUrl = cleanUrl,
                error = ClassifiedPlaybackError(
                    category = PlaybackErrorCategory.INVALID_URL,
                    title = "Invalid URL",
                    userMessage = "The link must start with http://, https://, or rtsp://.",
                    isRetryable = false
                )
            )
        }

        // Block dangerous or non-media schemes explicitly
        if (scheme in BLOCKED_SCHEMES) {
            return failed(
                originalUrl = cleanUrl,
                error = ClassifiedPlaybackError(
                    category = PlaybackErrorCategory.INVALID_URL,
                    title = "Unsupported Link Scheme",
                    userMessage = "Links using '$scheme://' cannot be opened as media streams.",
                    isRetryable = false
                )
            )
        }

        // Honest classification for RTMP/RTMPS (not bundled in Media3 by default)
        if (scheme == "rtmp" || scheme == "rtmps") {
            return failed(
                originalUrl = cleanUrl,
                error = ClassifiedPlaybackError(
                    category = PlaybackErrorCategory.UNSUPPORTED_PROTOCOL,
                    title = "RTMP Protocol Not Supported",
                    userMessage = "RTMP/RTMPS streams are not natively supported in this build of PrismPlay. Use an HLS (.m3u8), DASH (.mpd), RTSP, or HTTP stream URL instead.",
                    isRetryable = false
                )
            )
        }

        // Direct RTSP / RTSPS handling via Media3 RtspMediaSource (no HTTP probe)
        if (scheme == "rtsp" || scheme == "rtsps") {
            val title = suggestedTitle?.takeIf { it.isNotBlank() }
                ?: MediaFormatDetector.inferFriendlyTitleFromUrl(cleanUrl, "RTSP Stream")
            val plan = ResolvedStreamPlan(
                originalUrl = cleanUrl,
                resolvedUrl = cleanUrl,
                detectedFormat = DetectedMediaFormat.RTSP,
                explicitMimeType = MimeTypes.APPLICATION_RTSP,
                mediaSourceName = DetectedMediaFormat.RTSP.mediaSourceName,
                isLikelyLive = true,
                headers = mergedHeaders,
                suggestedTitle = title
            )
            logResolvedPlan(plan)
            return StreamResolutionOutcome.Playable(plan)
        }

        // Local file / content URI pass-through
        if (scheme == "content" || scheme == "file") {
            val localFormat = MediaFormatDetector.detectFromUrlOnly(cleanUrl)
            if (localFormat == DetectedMediaFormat.SUBTITLE) {
                return StreamResolutionOutcome.Subtitle(
                    originalUrl = cleanUrl,
                    resolvedUrl = cleanUrl,
                    displayName = suggestedTitle?.takeIf { it.isNotBlank() }
                        ?: MediaFormatDetector.inferFriendlyTitleFromUrl(cleanUrl, "Subtitle"),
                    mimeType = MediaFormatDetector.resolveSubtitleMimeType(cleanUrl)
                )
            }
            val plan = ResolvedStreamPlan(
                originalUrl = cleanUrl,
                resolvedUrl = cleanUrl,
                detectedFormat = localFormat,
                explicitMimeType = localFormat.media3MimeType,
                mediaSourceName = localFormat.mediaSourceName,
                suggestedTitle = suggestedTitle
            )
            return StreamResolutionOutcome.Playable(plan)
        }

        if (scheme != "http" && scheme != "https") {
            return failed(
                originalUrl = cleanUrl,
                error = ClassifiedPlaybackError(
                    category = PlaybackErrorCategory.UNSUPPORTED_PROTOCOL,
                    title = "Unsupported Protocol ($scheme)",
                    userMessage = "PrismPlay supports HTTP, HTTPS, and RTSP network streams. '$scheme://' is not supported.",
                    isRetryable = false
                )
            )
        }

        val initialHttpUrl = cleanUrl.toHttpUrlOrNull()
        if (initialHttpUrl == null || initialHttpUrl.host.isBlank()) {
            return failed(
                originalUrl = cleanUrl,
                error = ClassifiedPlaybackError(
                    category = PlaybackErrorCategory.INVALID_URL,
                    title = "Malformed Stream URL",
                    userMessage = "The streaming URL could not be parsed. Verify there are no invalid characters or missing hostnames.",
                    isRetryable = false
                )
            )
        }

        // Multi-hop manual redirect resolution + bounded media inspection
        val originHost = initialHttpUrl.host
        val visited = LinkedHashSet<String>()
        val redirectChain = mutableListOf<String>()
        var currentHttpUrl: okhttp3.HttpUrl = initialHttpUrl
        var currentUrl = cleanUrl
        var finalResponse: StreamHttpProbeResponse? = null

        for (hop in 0..MAX_REDIRECT_HOPS) {
            if (!visited.add(currentUrl)) {
                return failed(
                    originalUrl = cleanUrl,
                    resolvedUrl = currentUrl,
                    redirectChain = redirectChain,
                    error = ClassifiedPlaybackError(
                        category = PlaybackErrorCategory.URL_RESOLUTION_FAILURE,
                        title = "Redirect Loop Detected",
                        userMessage = "The stream link redirected in a loop and could not be resolved.",
                        isRetryable = false
                    )
                )
            }

            val hopHeaders = StreamingHttpClientFactory.filterHeadersForHost(
                headers = mergedHeaders,
                originHost = originHost,
                targetHost = currentHttpUrl.host
            )

            val response = try {
                probe.probe(
                    url = currentUrl,
                    headers = hopHeaders,
                    rangeEndBytes = OkHttpStreamHttpProbe.MAX_INSPECT_BYTES - 1
                )
            } catch (e: Throwable) {
                val netErr = PlaybackErrorClassifier.classifyNetworkException(e)
                logResolutionFailure(cleanUrl, currentUrl, redirectChain, netErr)
                return failed(
                    originalUrl = cleanUrl,
                    resolvedUrl = currentUrl,
                    redirectChain = redirectChain,
                    error = netErr
                )
            }

            if (response.statusCode in OkHttpStreamHttpProbe.REDIRECT_STATUS_CODES) {
                if (hop == MAX_REDIRECT_HOPS) {
                    val err = ClassifiedPlaybackError(
                        category = PlaybackErrorCategory.URL_RESOLUTION_FAILURE,
                        title = "Too Many Redirects",
                        userMessage = "The stream URL exceeded the maximum of $MAX_REDIRECT_HOPS redirects.",
                        httpStatus = response.statusCode,
                        isRetryable = false
                    )
                    logResolutionFailure(cleanUrl, currentUrl, redirectChain, err)
                    return failed(cleanUrl, currentUrl, redirectChain, err)
                }

                val location = response.location?.trim()?.takeIf { it.isNotEmpty() }
                if (location == null) {
                    val err = ClassifiedPlaybackError(
                        category = PlaybackErrorCategory.URL_RESOLUTION_FAILURE,
                        title = "Invalid Redirect Response",
                        userMessage = "The server returned HTTP ${response.statusCode} without a target Location header.",
                        httpStatus = response.statusCode,
                        isRetryable = false
                    )
                    logResolutionFailure(cleanUrl, currentUrl, redirectChain, err)
                    return failed(cleanUrl, currentUrl, redirectChain, err)
                }

                val resolvedNext = currentHttpUrl.resolve(location)
                if (resolvedNext == null || resolvedNext.scheme !in setOf("http", "https")) {
                    val err = ClassifiedPlaybackError(
                        category = PlaybackErrorCategory.URL_RESOLUTION_FAILURE,
                        title = "Unsafe Redirect Target",
                        userMessage = "The stream redirected to an unsupported or malformed URL.",
                        httpStatus = response.statusCode,
                        isRetryable = false
                    )
                    logResolutionFailure(cleanUrl, currentUrl, redirectChain, err)
                    return failed(cleanUrl, currentUrl, redirectChain, err)
                }

                currentHttpUrl = resolvedNext
                currentUrl = resolvedNext.toString()
                redirectChain.add(currentUrl)
                continue
            }

            finalResponse = response
            break
        }

        val response = finalResponse ?: return failed(
            originalUrl = cleanUrl,
            resolvedUrl = currentUrl,
            redirectChain = redirectChain,
            error = ClassifiedPlaybackError(
                category = PlaybackErrorCategory.URL_RESOLUTION_FAILURE,
                title = "Resolution Failed",
                userMessage = "The streaming URL could not be resolved.",
                isRetryable = true
            )
        )

        if (response.statusCode !in 200..299) {
            val httpErr = PlaybackErrorClassifier.classifyHttpStatus(
                statusCode = response.statusCode,
                isLiveOrManifest = MediaFormatDetector.detectFromUrlOnly(currentUrl) in setOf(
                    DetectedMediaFormat.HLS,
                    DetectedMediaFormat.DASH,
                    DetectedMediaFormat.SMOOTH_STREAMING
                )
            )
            logResolutionFailure(cleanUrl, currentUrl, redirectChain, httpErr)
            return failed(cleanUrl, currentUrl, redirectChain, httpErr)
        }

        val detection = MediaFormatDetector.detectFromResponse(
            finalUrl = currentUrl,
            contentType = response.contentType,
            bodyBytes = response.bodyBytes
        )

        if (detection.isHtmlPage) {
            val htmlErr = ClassifiedPlaybackError(
                category = PlaybackErrorCategory.UNSUPPORTED_MEDIA_FORMAT,
                title = "Web Page, Not a Direct Stream",
                userMessage = "This URL returned an HTML web page instead of a playable media stream or playlist. Paste a direct stream link (.m3u8, .mpd, .mp4, etc.).",
                httpStatus = response.statusCode,
                isRetryable = false
            )
            logResolutionFailure(cleanUrl, currentUrl, redirectChain, htmlErr)
            return failed(cleanUrl, currentUrl, redirectChain, htmlErr)
        }

        val displayTitle = suggestedTitle?.takeIf { it.isNotBlank() }
            ?: MediaFormatDetector.inferFriendlyTitleFromUrl(currentUrl)

        if (detection.format == DetectedMediaFormat.PLAYLIST_M3U) {
            AppLogger.info(
                category = LogCategory.STREAMING,
                component = "UniversalStreamResolver",
                message = "Resolved IPTV M3U playlist (${redirectChain.size} redirects)",
                details = "original=${UriSanitizer.sanitizeUrl(cleanUrl)}, resolved=${UriSanitizer.sanitizeUrl(currentUrl)}, http=${response.statusCode}"
            )
            return StreamResolutionOutcome.Playlist(
                originalUrl = cleanUrl,
                resolvedUrl = currentUrl,
                redirectChain = redirectChain,
                displayName = displayTitle,
                canDirectPlayAsStream = false
            )
        }

        if (detection.format == DetectedMediaFormat.SUBTITLE) {
            val subMime = detection.explicitMimeType ?: MediaFormatDetector.resolveSubtitleMimeType(currentUrl)
            AppLogger.info(
                category = LogCategory.STREAMING,
                component = "UniversalStreamResolver",
                message = "Resolved external subtitle ($subMime)",
                details = "original=${UriSanitizer.sanitizeUrl(cleanUrl)}, resolved=${UriSanitizer.sanitizeUrl(currentUrl)}"
            )
            return StreamResolutionOutcome.Subtitle(
                originalUrl = cleanUrl,
                resolvedUrl = currentUrl,
                displayName = displayTitle,
                mimeType = subMime
            )
        }

        // Validate DRM capability and configuration if provided or detected
        val drmResult = DrmSupportManager.prepare(
            rawLicenseType = drmLicenseType,
            rawLicenseKeyOrUrl = drmLicenseKeyOrUrl,
            explicitLicenseHeaders = drmLicenseHeaders,
            manifestDrmHint = detection.detectedDrmHint,
            capabilityChecker = drmCapabilityChecker
        )
        if (drmResult is DrmPreparationResult.Unsupported) {
            logResolutionFailure(cleanUrl, currentUrl, redirectChain, drmResult.error)
            return failed(cleanUrl, currentUrl, redirectChain, drmResult.error)
        }

        val finalHeaders = StreamingHttpClientFactory.filterHeadersForHost(
            headers = mergedHeaders,
            originHost = originHost,
            targetHost = currentHttpUrl.host
        )

        val warnings = mutableListOf<String>()
        if (detection.hlsSummary?.hasAesOrSampleEncryption == true && drmResult is DrmPreparationResult.None) {
            warnings.add("Stream manifest declares segment encryption (#EXT-X-KEY).")
        }
        if (detection.detectedDrmHint != DrmSchemeType.NONE && drmResult is DrmPreparationResult.None) {
            warnings.add("Manifest signals ${detection.detectedDrmHint.displayLabel} DRM without a configured license URL.")
        }

        val readySpec = (drmResult as? DrmPreparationResult.Ready)?.spec
        val effectiveDrmScheme = readySpec?.scheme ?: detection.detectedDrmHint

        val plan = ResolvedStreamPlan(
            originalUrl = cleanUrl,
            resolvedUrl = currentUrl,
            redirectChain = redirectChain,
            detectedFormat = detection.format,
            explicitMimeType = detection.explicitMimeType,
            mediaSourceName = detection.format.mediaSourceName,
            httpStatus = response.statusCode,
            contentType = response.contentType,
            isLikelyLive = detection.isLikelyLive,
            playlistVariantCount = detection.hlsSummary?.variantCount ?: 0,
            subtitleRenditions = detection.hlsSummary?.subtitleRenditions.orEmpty(),
            audioRenditions = detection.hlsSummary?.audioRenditions.orEmpty(),
            headers = finalHeaders,
            drmScheme = effectiveDrmScheme,
            drmLicenseType = readySpec?.scheme?.name?.lowercase(Locale.US) ?: drmLicenseType,
            drmLicenseKeyOrUrl = readySpec?.localClearKeyJwkJson ?: readySpec?.licenseUrl ?: drmLicenseKeyOrUrl,
            drmLicenseHeaders = readySpec?.licenseHeaders ?: drmLicenseHeaders,
            suggestedTitle = displayTitle,
            warnings = warnings
        )

        logResolvedPlan(plan)
        return StreamResolutionOutcome.Playable(plan)
    }

    private fun extractScheme(url: String): String? {
        val idx = url.indexOf("://")
        if (idx <= 0) {
            val colonIdx = url.indexOf(':')
            if (colonIdx > 0) {
                val candidate = url.substring(0, colonIdx).lowercase(Locale.US)
                if (candidate in BLOCKED_SCHEMES) return candidate
            }
            return null
        }
        return url.substring(0, idx).lowercase(Locale.US)
    }

    private fun failed(
        originalUrl: String,
        resolvedUrl: String? = null,
        redirectChain: List<String> = emptyList(),
        error: ClassifiedPlaybackError
    ): StreamResolutionOutcome.Failed = StreamResolutionOutcome.Failed(
        error = error,
        originalUrl = originalUrl,
        resolvedUrl = resolvedUrl,
        redirectChain = redirectChain
    )

    private fun logResolvedPlan(plan: ResolvedStreamPlan) {
        val sanitizedChain = plan.redirectChain.joinToString(" -> ") { UriSanitizer.sanitizeUrl(it) }
        AppLogger.info(
            category = LogCategory.STREAMING,
            component = "UniversalStreamResolver",
            message = "Resolved ${plan.detectedFormat.displayLabel} stream via ${plan.mediaSourceName}",
            details = buildString {
                append("original=${UriSanitizer.sanitizeUrl(plan.originalUrl)}")
                append(", resolved=${UriSanitizer.sanitizeUrl(plan.resolvedUrl)}")
                if (plan.redirectChain.isNotEmpty()) {
                    append(", redirects=${plan.redirectChain.size} [$sanitizedChain]")
                }
                plan.httpStatus?.let { append(", http=$it") }
                plan.contentType?.let { append(", contentType=$it") }
                plan.explicitMimeType?.let { append(", mime=$it") }
                append(", live=${plan.isLikelyLive}")
                if (plan.playlistVariantCount > 0) append(", variants=${plan.playlistVariantCount}")
                if (plan.subtitleRenditions.isNotEmpty()) append(", subRenditions=${plan.subtitleRenditions.size}")
                if (plan.audioRenditions.isNotEmpty()) append(", audioRenditions=${plan.audioRenditions.size}")
                append(", drm=${plan.drmScheme.displayLabel}")
                append(", headers=${UriSanitizer.summarizeHeaderNames(plan.headers)}")
            },
            protocol = plan.detectedFormat.displayLabel
        )
    }

    private fun logResolutionFailure(
        originalUrl: String,
        resolvedUrl: String,
        redirectChain: List<String>,
        error: ClassifiedPlaybackError
    ) {
        AppLogger.warn(
            category = LogCategory.NETWORK,
            component = "UniversalStreamResolver",
            message = "Stream resolution failed [${error.category.label}]: ${error.title}",
            details = buildString {
                append("original=${UriSanitizer.sanitizeUrl(originalUrl)}")
                if (resolvedUrl != originalUrl) {
                    append(", lastUrl=${UriSanitizer.sanitizeUrl(resolvedUrl)}")
                }
                if (redirectChain.isNotEmpty()) {
                    append(", redirects=${redirectChain.size}")
                }
                error.httpStatus?.let { append(", http=$it") }
                error.rootCauseSummary?.let { append(", cause=$it") }
            }
        )
    }

    companion object {
        const val MAX_REDIRECT_HOPS = 10
        private val BLOCKED_SCHEMES = setOf(
            "javascript", "data", "blob", "intent", "mailto", "tel", "sms", "tg", "about"
        )
    }
}
