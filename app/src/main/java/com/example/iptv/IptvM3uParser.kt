package com.example.iptv

import com.example.data.model.IptvChannelEntity
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.StringReader
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class IptvParseErrorType {
    SINGLE_HLS_STREAM,
    INVALID_FORMAT,
    EMPTY_PLAYLIST
}

sealed class IptvM3uParseResult {
    data class Success(
        val channels: List<IptvChannelEntity>,
        val epgUrl: String?
    ) : IptvM3uParseResult()

    data class Error(
        val type: IptvParseErrorType,
        val message: String
    ) : IptvM3uParseResult()
}

/**
 * Streaming, fault-tolerant IPTV M3U / M3U8 playlist parser.
 *
 * Properly distinguishes multi-channel IPTV playlists from single-stream HLS media or master manifests,
 * and parses #EXTM3U, #EXTINF attributes (tvg-id, tvg-name, tvg-logo, group-title, tvg-country,
 * tvg-language), #EXTGRP, #EXTVLCOPT, and inline pipe headers without blocking the UI thread.
 */
object IptvM3uParser {

    private val ALLOWED_STREAM_SCHEMES = setOf("http", "https", "rtsp", "rtmp", "rtmps", "mms", "udp", "rtp")
    private val HLS_SEGMENT_EXTENSIONS = listOf(".ts", ".m4s", ".m4f", ".cmfv", ".cmfa", ".aac", ".vtt", ".webvtt")

    fun parse(content: String, playlistId: Long): IptvM3uParseResult {
        return parse(BufferedReader(StringReader(content)), playlistId)
    }

    fun parse(inputStream: InputStream, playlistId: Long): IptvM3uParseResult {
        val reader = BufferedReader(InputStreamReader(inputStream, StandardCharsets.UTF_8))
        return parse(reader, playlistId)
    }

    fun parse(reader: BufferedReader, playlistId: Long): IptvM3uParseResult {
        val channels = ArrayList<IptvChannelEntity>(256)
        var detectedEpgUrl: String? = null
        var sawExtM3u = false
        var sawHlsManifestDirective = false
        var sawHlsStreamInf = false
        var sawHtmlMarkup = false
        var sawAnyExtInf = false

        // Pending channel state accumulated between directives and the stream URL line
        var pendingName: String? = null
        var pendingTvgId: String? = null
        var pendingTvgName: String? = null
        var pendingLogo: String? = null
        var pendingGroup: String? = null
        var pendingCountry: String? = null
        var pendingLanguage: String? = null
        var pendingUserAgent: String? = null
        var pendingReferer: String? = null
        var pendingOrigin: String? = null
        var pendingExtInfDurationPositive = false
        var hasPendingExtInf = false

        fun clearPending() {
            pendingName = null
            pendingTvgId = null
            pendingTvgName = null
            pendingLogo = null
            pendingGroup = null
            pendingCountry = null
            pendingLanguage = null
            pendingUserAgent = null
            pendingReferer = null
            pendingOrigin = null
            pendingExtInfDurationPositive = false
            hasPendingExtInf = false
        }

        var lineNumber = 0
        reader.useLines { sequence ->
            for (rawLine in sequence) {
                lineNumber++
                val line = if (lineNumber == 1) {
                    rawLine.removePrefix("\uFEFF").trim()
                } else {
                    rawLine.trim()
                }
                if (line.isEmpty()) continue

                if (lineNumber <= 5) {
                    val lower = line.lowercase(Locale.US)
                    if (lower.startsWith("<!doctype html") || lower.startsWith("<html")) {
                        sawHtmlMarkup = true
                        break
                    }
                }

                when {
                    line.startsWith("#EXTM3U", ignoreCase = true) -> {
                        sawExtM3u = true
                        val headerAttrs = parseAttributes(line.substringAfter("#EXTM3U", ""))
                        val epgCandidate = headerAttrs["url-tvg"]
                            ?: headerAttrs["x-tvg-url"]
                            ?: headerAttrs["tvg-url"]
                        if (!epgCandidate.isNullOrBlank()) {
                            // Some headers list multiple comma-separated EPG URLs; take the first valid http(s) URL
                            val firstUrl = epgCandidate.split(",").map { it.trim() }
                                .firstOrNull { isSafeHttpUrl(it) }
                            if (firstUrl != null) {
                                detectedEpgUrl = firstUrl
                            }
                        }
                    }

                    line.startsWith("#EXT-X-TARGETDURATION", ignoreCase = true) ||
                        line.startsWith("#EXT-X-MEDIA-SEQUENCE", ignoreCase = true) ||
                        line.startsWith("#EXT-X-PLAYLIST-TYPE", ignoreCase = true) ||
                        line.startsWith("#EXT-X-ENDLIST", ignoreCase = true) -> {
                        sawHlsManifestDirective = true
                    }

                    line.startsWith("#EXT-X-STREAM-INF", ignoreCase = true) -> {
                        sawHlsStreamInf = true
                        sawHlsManifestDirective = true
                        clearPending()
                    }

                    line.startsWith("#EXTINF:", ignoreCase = true) -> {
                        sawAnyExtInf = true
                        hasPendingExtInf = true
                        val body = line.substringAfter(":", "")
                        val splitIndex = findDisplayTitleCommaIndex(body)
                        val metaPart = if (splitIndex >= 0) body.substring(0, splitIndex) else body
                        val titlePart = if (splitIndex >= 0) body.substring(splitIndex + 1).trim() else ""

                        val durationToken = metaPart.trim().takeWhile {
                            it.isDigit() || it == '-' || it == '.'
                        }
                        val parsedDur = durationToken.toDoubleOrNull()
                        pendingExtInfDurationPositive = parsedDur != null && parsedDur > 0.0 && titlePart.isEmpty()

                        val attrs = parseAttributes(metaPart)
                        pendingTvgId = attrs["tvg-id"]?.trim()?.takeIf { it.isNotEmpty() }
                        pendingTvgName = attrs["tvg-name"]?.trim()?.takeIf { it.isNotEmpty() }
                        pendingLogo = attrs["tvg-logo"]?.trim()?.takeIf { isSafeHttpUrl(it) }
                        pendingGroup = attrs["group-title"]?.trim()?.takeIf { it.isNotEmpty() }
                        pendingCountry = (attrs["tvg-country"] ?: attrs["country"])?.trim()?.takeIf { it.isNotEmpty() }
                        pendingLanguage = (attrs["tvg-language"] ?: attrs["language"])?.trim()?.takeIf { it.isNotEmpty() }
                        pendingName = titlePart.takeIf { it.isNotEmpty() } ?: pendingTvgName
                    }

                    line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                        val grp = line.substringAfter(":", "").trim()
                        if (grp.isNotEmpty()) {
                            pendingGroup = grp
                        }
                    }

                    line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                        val opt = line.substringAfter(":", "").trim()
                        val eqIdx = opt.indexOf('=')
                        if (eqIdx > 0) {
                            val key = opt.substring(0, eqIdx).trim().lowercase(Locale.US)
                            val value = opt.substring(eqIdx + 1).trim()
                            if (value.isNotEmpty()) {
                                when (key) {
                                    "http-user-agent" -> pendingUserAgent = value
                                    "http-referrer", "http-referer" -> pendingReferer = value
                                    "http-origin" -> pendingOrigin = value
                                }
                            }
                        }
                    }

                    line.startsWith("#") -> {
                        // Ignore other comments or directives safely
                    }

                    else -> {
                        // Stream URL candidate
                        val (cleanUrl, inlineHeaders) = splitInlinePipeHeaders(line)
                        val lowerClean = cleanUrl.substringBefore("?").lowercase(Locale.US)

                        // Skip HLS media segment files when this is an HLS media manifest
                        val looksLikeHlsSegment = sawHlsManifestDirective &&
                            (pendingExtInfDurationPositive || HLS_SEGMENT_EXTENSIONS.any { lowerClean.endsWith(it) })
                        if (looksLikeHlsSegment || (sawHlsStreamInf && !hasPendingExtInf)) {
                            clearPending()
                            continue
                        }

                        if (!isAllowedStreamUrl(cleanUrl)) {
                            clearPending()
                            continue
                        }

                        val resolvedName = pendingName
                            ?.takeIf { it.isNotBlank() }
                            ?: pendingTvgName?.takeIf { it.isNotBlank() }
                            ?: deriveNameFromUrl(cleanUrl)

                        val resolvedGroup = pendingGroup
                            ?.takeIf { it.isNotBlank() }
                            ?: "Uncategorized"

                        val resolvedUa = pendingUserAgent ?: inlineHeaders["user-agent"]
                        val resolvedReferer = pendingReferer ?: inlineHeaders["referer"] ?: inlineHeaders["referrer"]
                        val resolvedOrigin = pendingOrigin ?: inlineHeaders["origin"]

                        val keySeed = pendingTvgId?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
                            ?: cleanUrl.lowercase(Locale.US)

                        channels.add(
                            IptvChannelEntity(
                                playlistId = playlistId,
                                channelKey = keySeed,
                                name = resolvedName,
                                streamUrl = cleanUrl,
                                logoUrl = pendingLogo,
                                groupTitle = resolvedGroup,
                                tvgId = pendingTvgId,
                                tvgName = pendingTvgName,
                                country = pendingCountry,
                                language = pendingLanguage,
                                vlcUserAgent = resolvedUa,
                                vlcReferer = resolvedReferer,
                                vlcOrigin = resolvedOrigin,
                                orderIndex = channels.size
                            )
                        )
                        clearPending()
                    }
                }
            }
        }

        if (sawHtmlMarkup) {
            return IptvM3uParseResult.Error(
                type = IptvParseErrorType.INVALID_FORMAT,
                message = "The source returned a web page instead of an M3U/M3U8 playlist."
            )
        }

        if (channels.isEmpty()) {
            if (sawHlsManifestDirective || sawHlsStreamInf) {
                return IptvM3uParseResult.Error(
                    type = IptvParseErrorType.SINGLE_HLS_STREAM,
                    message = "This URL is a single HLS video stream manifest, not an IPTV channel playlist. Open it in the Online Stream tab to play directly."
                )
            }
            if (!sawExtM3u && !sawAnyExtInf) {
                return IptvM3uParseResult.Error(
                    type = IptvParseErrorType.INVALID_FORMAT,
                    message = "Invalid or unsupported playlist format. Provide a valid IPTV .m3u or .m3u8 playlist."
                )
            }
            return IptvM3uParseResult.Error(
                type = IptvParseErrorType.EMPTY_PLAYLIST,
                message = "No playable IPTV channels were found in this playlist."
            )
        }

        return IptvM3uParseResult.Success(
            channels = channels,
            epgUrl = detectedEpgUrl
        )
    }

    /**
     * Finds the comma separating #EXTINF attributes from the channel display title,
     * ignoring commas inside single or double quoted attribute values.
     */
    internal fun findDisplayTitleCommaIndex(body: String): Int {
        var inDoubleQuotes = false
        var inSingleQuotes = false
        var firstCommaOutsideQuotes = -1
        for (i in body.indices) {
            when (val ch = body[i]) {
                '"' -> if (!inSingleQuotes) inDoubleQuotes = !inDoubleQuotes
                '\'' -> if (!inDoubleQuotes) inSingleQuotes = !inSingleQuotes
                ',' -> if (!inDoubleQuotes && !inSingleQuotes) {
                    firstCommaOutsideQuotes = i
                    break
                }
            }
        }
        return firstCommaOutsideQuotes
    }

    /**
     * Fault-tolerant attribute parser supporting key="value", key='value', and unquoted key=value pairs.
     */
    internal fun parseAttributes(input: String): Map<String, String> {
        val result = HashMap<String, String>(8)
        var i = 0
        val n = input.length
        while (i < n) {
            while (i < n && input[i].isWhitespace()) i++
            if (i >= n) break

            val keyStart = i
            while (i < n && input[i] != '=' && !input[i].isWhitespace()) i++
            if (i >= n || input[i] != '=') {
                // Skip non-attribute tokens (e.g., duration "-1")
                while (i < n && !input[i].isWhitespace()) i++
                continue
            }

            val key = input.substring(keyStart, i).trim().lowercase(Locale.US)
            i++ // skip '='
            while (i < n && input[i].isWhitespace()) i++
            if (i >= n) break

            val value = when (val quote = input[i]) {
                '"', '\'' -> {
                    i++
                    val valStart = i
                    while (i < n && input[i] != quote) i++
                    val v = input.substring(valStart, i)
                    if (i < n) i++ // consume closing quote if present
                    v
                }
                else -> {
                    val valStart = i
                    while (i < n && !input[i].isWhitespace()) i++
                    input.substring(valStart, i)
                }
            }

            if (key.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    /**
     * Splits Kodi/IPTV pipe-delimited inline HTTP headers:
     * e.g. https://example.com/live.m3u8|User-Agent=CustomUA&Referer=https://ref.example/
     */
    internal fun splitInlinePipeHeaders(rawUrl: String): Pair<String, Map<String, String>> {
        val pipeIdx = rawUrl.indexOf('|')
        if (pipeIdx <= 0) return rawUrl to emptyMap()

        val baseUrl = rawUrl.substring(0, pipeIdx).trim()
        val tail = rawUrl.substring(pipeIdx + 1).trim()
        if (tail.isEmpty()) return baseUrl to emptyMap()

        val headers = HashMap<String, String>()
        tail.split("&").forEach { pair ->
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0) {
                val k = pair.substring(0, eqIdx).trim().lowercase(Locale.US)
                val rawV = pair.substring(eqIdx + 1).trim()
                val decoded = try {
                    URLDecoder.decode(rawV, "UTF-8")
                } catch (_: Exception) {
                    rawV
                }
                if (k.isNotEmpty() && decoded.isNotEmpty()) {
                    headers[k] = decoded
                }
            }
        }
        return baseUrl to headers
    }

    internal fun isSafeHttpUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.US)
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    internal fun isAllowedStreamUrl(url: String): Boolean {
        val trimmed = url.trim()
        val schemeIdx = trimmed.indexOf("://")
        if (schemeIdx <= 0) return false
        val scheme = trimmed.substring(0, schemeIdx).lowercase(Locale.US)
        return scheme in ALLOWED_STREAM_SCHEMES && trimmed.length > schemeIdx + 3
    }

    private fun deriveNameFromUrl(url: String): String {
        val path = url.substringBefore("?").substringBefore("#").trimEnd('/')
        val segment = path.substringAfterLast("/", "")
            .substringBeforeLast(".")
            .replace('_', ' ')
            .replace('-', ' ')
            .trim()
        return segment.takeIf { it.isNotBlank() } ?: "Live Channel"
    }
}
