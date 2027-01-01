package com.prismplay.iptv

import android.util.Base64
import com.prismplay.data.model.IptvChannelEntity
import org.json.JSONArray
import org.json.JSONObject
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
        val channelIndexByDedupeKey = HashMap<String, Int>(256)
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
        var pendingDrmLicenseType: String? = null
        var pendingDrmLicenseKey: String? = null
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
            pendingDrmLicenseType = null
            pendingDrmLicenseKey = null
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

                    line.startsWith("#KODIPROP:", ignoreCase = true) -> {
                        val prop = line.substringAfter(":", "").trim()
                        val eqIdx = prop.indexOf('=')
                        if (eqIdx > 0) {
                            val key = prop.substring(0, eqIdx).trim().lowercase(Locale.US)
                            val value = prop.substring(eqIdx + 1).trim()
                            if (value.isNotEmpty()) {
                                when (key) {
                                    "inputstream.adaptive.license_type",
                                    "inputstreamaddon.license_type",
                                    "license_type" -> {
                                        pendingDrmLicenseType = normalizeDrmLicenseType(value)
                                    }
                                    "inputstream.adaptive.license_key",
                                    "inputstreamaddon.license_key",
                                    "license_key" -> {
                                        pendingDrmLicenseKey = value
                                    }
                                    "inputstream.adaptive.stream_headers",
                                    "stream_headers" -> {
                                        val (_, parsedHeaders) = splitInlinePipeHeaders("http://x|$value")
                                        parsedHeaders["user-agent"]?.let { pendingUserAgent = it }
                                        (parsedHeaders["referer"] ?: parsedHeaders["referrer"])?.let { pendingReferer = it }
                                        parsedHeaders["origin"]?.let { pendingOrigin = it }
                                    }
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

                        val (resolvedDrmType, resolvedDrmKey) = resolveChannelDrmConfig(
                            rawLicenseType = pendingDrmLicenseType,
                            rawLicenseKey = pendingDrmLicenseKey
                        )

                        val resolvedLanguage = IptvLanguageDetector.detectLanguage(
                            explicitLanguage = pendingLanguage,
                            groupTitle = resolvedGroup,
                            name = resolvedName,
                            tvgName = pendingTvgName,
                            tvgId = pendingTvgId
                        ).takeIf { it != IptvLanguageDetector.OTHER } ?: pendingLanguage

                        val keySeed = pendingTvgId?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
                            ?: cleanUrl.lowercase(Locale.US)

                        val dedupeKey = "${cleanUrl.trim()}|${resolvedName.trim().lowercase(Locale.US)}"
                        val existingIdx = channelIndexByDedupeKey[dedupeKey]
                        if (existingIdx != null) {
                            val prev = channels[existingIdx]
                            channels[existingIdx] = prev.copy(
                                logoUrl = prev.logoUrl ?: pendingLogo,
                                groupTitle = if (prev.groupTitle == "Uncategorized" && resolvedGroup != "Uncategorized") resolvedGroup else prev.groupTitle,
                                tvgId = prev.tvgId ?: pendingTvgId,
                                tvgName = prev.tvgName ?: pendingTvgName,
                                country = prev.country ?: pendingCountry,
                                language = prev.language ?: resolvedLanguage,
                                vlcUserAgent = prev.vlcUserAgent ?: resolvedUa,
                                vlcReferer = prev.vlcReferer ?: resolvedReferer,
                                vlcOrigin = prev.vlcOrigin ?: resolvedOrigin,
                                drmLicenseType = prev.drmLicenseType ?: resolvedDrmType,
                                drmLicenseKey = prev.drmLicenseKey ?: resolvedDrmKey
                            )
                        } else {
                            channelIndexByDedupeKey[dedupeKey] = channels.size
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
                                    language = resolvedLanguage,
                                    vlcUserAgent = resolvedUa,
                                    vlcReferer = resolvedReferer,
                                    vlcOrigin = resolvedOrigin,
                                    drmLicenseType = resolvedDrmType,
                                    drmLicenseKey = resolvedDrmKey,
                                    orderIndex = channels.size
                                )
                            )
                        }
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
    internal fun splitInlinePipeHeaders(
        rawUrl: String,
        preserveCase: Boolean = false
    ): Pair<String, Map<String, String>> {
        val pipeIdx = rawUrl.indexOf('|')
        if (pipeIdx <= 0) return rawUrl to emptyMap()

        val baseUrl = rawUrl.substring(0, pipeIdx).trim()
        val tail = rawUrl.substring(pipeIdx + 1).trim()
        if (tail.isEmpty()) return baseUrl to emptyMap()

        val headers = LinkedHashMap<String, String>()
        tail.split("&").forEach { pair ->
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0) {
                val rawKey = pair.substring(0, eqIdx).trim()
                val k = if (preserveCase) rawKey else rawKey.lowercase(Locale.US)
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

    /**
     * Normalizes #KODIPROP license_type values (e.g. "org.w3c.clearkey", "clearkey", "drm.clearkey")
     * into a canonical identifier ("clearkey" for W3C ClearKey).
     */
    internal fun normalizeDrmLicenseType(rawType: String?): String? {
        val cleaned = rawType?.trim()?.trim('"', '\'')?.lowercase(Locale.US)
            ?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            cleaned == "clearkey" ||
                cleaned == "org.w3c.clearkey" ||
                cleaned == "drm.clearkey" ||
                cleaned == "cenc-clearkey" ||
                cleaned.contains("clearkey") -> "clearkey"
            else -> cleaned
        }
    }

    internal fun isClearKeyLicenseType(licenseType: String?): Boolean {
        return normalizeDrmLicenseType(licenseType) == "clearkey"
    }

    /**
     * Resolves and validates the channel's DRM license type and key payload.
     * Supports:
     * 1. Explicit #KODIPROP license_type=clearkey / org.w3c.clearkey with hex kid:key pair(s),
     *    JWK JSON object, base64-encoded JWK JSON, or remote HTTP(S) ClearKey license URL.
     * 2. Implicit ClearKey when license_key is a valid hex kid:key or JWK JSON even if license_type was omitted.
     * Returns (null, null) safely when DRM metadata is missing or malformed.
     */
    internal fun resolveChannelDrmConfig(
        rawLicenseType: String?,
        rawLicenseKey: String?
    ): Pair<String?, String?> {
        val normalizedType = normalizeDrmLicenseType(rawLicenseType)
        val trimmedKey = rawLicenseKey?.trim()?.takeIf { it.isNotEmpty() } ?: return null to null

        if (normalizedType == null || normalizedType == "clearkey") {
            val normalizedClearKey = normalizeClearKeyLicenseKey(trimmedKey)
            if (normalizedClearKey != null) {
                return "clearkey" to normalizedClearKey
            }
            return null to null
        }

        // Preserve non-ClearKey schemes (e.g., widevine) if a valid license URL is provided
        val baseUrl = trimmedKey.substringBefore("|").trim()
        return if (isSafeHttpUrl(baseUrl)) {
            normalizedType to trimmedKey
        } else {
            null to null
        }
    }

    /**
     * Converts any valid ClearKey #KODIPROP license_key representation into either:
     * - A canonical W3C ClearKey JWK Set JSON string:
     *   `{"keys":[{"kty":"oct","k":"<base64url_unpadded>","kid":"<base64url_unpadded>"}],"type":"temporary"}`
     * - Or a valid `http(s)://` ClearKey license server URL.
     *
     * Returns null if the input is malformed or invalid.
     */
    internal fun normalizeClearKeyLicenseKey(rawKey: String?): String? {
        val trimmed = rawKey?.trim()?.trim('"', '\'')?.takeIf { it.isNotEmpty() } ?: return null

        // 1. Remote HTTP(S) ClearKey license server URL
        val urlCandidate = trimmed.substringBefore("|").trim()
        if (isSafeHttpUrl(urlCandidate)) {
            return trimmed
        }

        // 2. data: URI or Base64-encoded JWK JSON payload
        val jsonCandidate = when {
            trimmed.startsWith("data:", ignoreCase = true) && trimmed.contains("base64,", ignoreCase = true) -> {
                val b64Part = trimmed.substringAfter("base64,", "").trim()
                decodeBase64ToUtf8OrNull(b64Part)
            }
            trimmed.startsWith("{") -> trimmed
            trimmed.startsWith("eyJ") -> decodeBase64ToUtf8OrNull(trimmed)
            else -> null
        }

        if (jsonCandidate != null && jsonCandidate.trim().startsWith("{")) {
            return normalizeClearKeyJwkJson(jsonCandidate.trim())
        }

        // 3. Hex kid:key pair or comma/semicolon-separated list of kid:key pairs
        if (trimmed.contains(":")) {
            return convertHexKidKeyPairsToJwkJson(trimmed)
        }

        return null
    }

    private fun normalizeClearKeyJwkJson(rawJson: String): String? {
        return try {
            val root = JSONObject(rawJson)
            val keysArray = root.optJSONArray("keys") ?: return null
            if (keysArray.length() == 0) return null

            val normalizedKeys = JSONArray()
            for (i in 0 until keysArray.length()) {
                val keyObj = keysArray.optJSONObject(i) ?: continue
                val rawK = keyObj.optString("k", "").trim()
                val rawKid = keyObj.optString("kid", "").trim()
                val normK = normalizeJwkComponentToBase64Url(rawK) ?: return null
                val normKid = normalizeJwkComponentToBase64Url(rawKid) ?: return null

                val normalizedEntry = JSONObject()
                normalizedEntry.put("kty", "oct")
                normalizedEntry.put("k", normK)
                normalizedEntry.put("kid", normKid)
                normalizedKeys.put(normalizedEntry)
            }

            if (normalizedKeys.length() == 0) return null

            val result = JSONObject()
            result.put("keys", normalizedKeys)
            result.put("type", root.optString("type", "temporary").ifBlank { "temporary" })
            result.toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun convertHexKidKeyPairsToJwkJson(rawPairs: String): String? {
        val pairTokens = rawPairs.split(',', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (pairTokens.isEmpty()) return null

        val normalizedKeys = JSONArray()
        for (pair in pairTokens) {
            val parts = pair.split(':')
            if (parts.size != 2) return null
            val kidHex = parts[0].replace("-", "").trim()
            val keyHex = parts[1].replace("-", "").trim()

            val kidBytes = decodeHexBytesOrNull(kidHex) ?: return null
            val keyBytes = decodeHexBytesOrNull(keyHex) ?: return null

            val entry = JSONObject()
            entry.put("kty", "oct")
            entry.put("k", encodeBase64UrlUnpadded(keyBytes))
            entry.put("kid", encodeBase64UrlUnpadded(kidBytes))
            normalizedKeys.put(entry)
        }

        if (normalizedKeys.length() == 0) return null
        val root = JSONObject()
        root.put("keys", normalizedKeys)
        root.put("type", "temporary")
        return root.toString()
    }

    private fun normalizeJwkComponentToBase64Url(value: String): String? {
        if (value.isEmpty()) return null
        val strippedUuid = value.replace("-", "")
        // 32-char hex string inside JWK (common non-standard playlist quirk) -> convert to Base64URL
        if (strippedUuid.length == 32 && strippedUuid.all { isHexChar(it) }) {
            val bytes = decodeHexBytesOrNull(strippedUuid) ?: return null
            return encodeBase64UrlUnpadded(bytes)
        }
        // Standard Base64 or Base64URL string -> decode and re-encode to canonical unpadded Base64URL
        val bytes = decodeBase64BytesOrNull(value) ?: return null
        if (bytes.isEmpty()) return null
        return encodeBase64UrlUnpadded(bytes)
    }

    internal fun decodeHexBytesOrNull(hex: String): ByteArray? {
        if (hex.length < 16 || hex.length % 2 != 0) return null
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val hi = Character.digit(hex[i * 2], 16)
            val lo = Character.digit(hex[i * 2 + 1], 16)
            if (hi == -1 || lo == -1) return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    internal fun encodeBase64UrlUnpadded(bytes: ByteArray): String {
        return Base64.encodeToString(
            bytes,
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        ).trim()
    }

    private fun decodeBase64BytesOrNull(input: String): ByteArray? {
        return try {
            val normalizedUrlSafe = input.trim()
                .replace('+', '-')
                .replace('/', '_')
            Base64.decode(normalizedUrlSafe, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeBase64ToUtf8OrNull(input: String): String? {
        val bytes = decodeBase64BytesOrNull(input) ?: return null
        return try {
            String(bytes, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun isHexChar(c: Char): Boolean {
        return (c in '0'..'9') || (c in 'a'..'f') || (c in 'A'..'F')
    }
}
