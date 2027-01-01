package com.prismplay.diagnostics

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

enum class LogLevel(val label: String) {
    DEBUG("DEBUG"),
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERROR"),
    CRASH("CRASH")
}

enum class LogCategory(val label: String) {
    LIFECYCLE("Lifecycle"),
    PLAYER("Player"),
    BUFFER("Buffer"),
    STREAMING("Streaming"),
    NETWORK("Network"),
    TRACK("Tracks"),
    DECODER("Decoder"),
    CAST("Casting"),
    SYSTEM("System"),
    CRASH("Crash")
}

enum class LogViewerFilter(val label: String) {
    ALL("All Logs"),
    ERRORS("Error Logs"),
    WARNINGS("Warning Logs"),
    PLAYBACK("Playback Logs"),
    NETWORK("Network Logs"),
    CAST("Cast Logs"),
    CRASHES("Crash Reports")
}

data class DiagnosticLogEntry(
    val id: Long,
    val timestampMs: Long,
    val level: LogLevel,
    val category: LogCategory,
    val component: String,
    val message: String,
    val details: String = "",
    val protocol: String = "",
    val positionMs: Long = -1L,
    val bufferedMs: Long = -1L
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestampMs", timestampMs)
        put("level", level.name)
        put("category", category.name)
        put("component", component)
        put("message", message)
        put("details", details)
        put("protocol", protocol)
        put("positionMs", positionMs)
        put("bufferedMs", bufferedMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): DiagnosticLogEntry? {
            return try {
                DiagnosticLogEntry(
                    id = obj.optLong("id", System.nanoTime()),
                    timestampMs = obj.optLong("timestampMs", 0L),
                    level = LogLevel.entries.firstOrNull { it.name == obj.optString("level") } ?: LogLevel.INFO,
                    category = LogCategory.entries.firstOrNull { it.name == obj.optString("category") } ?: LogCategory.SYSTEM,
                    component = obj.optString("component", "App"),
                    message = obj.optString("message", ""),
                    details = obj.optString("details", ""),
                    protocol = obj.optString("protocol", ""),
                    positionMs = obj.optLong("positionMs", -1L),
                    bufferedMs = obj.optLong("bufferedMs", -1L)
                )
            } catch (_: Throwable) {
                null
            }
        }
    }
}

data class PlaybackDiagnosticSnapshot(
    val sanitizedUri: String = "",
    val mediaTitle: String = "",
    val protocol: String = "",
    val isStream: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val resolution: String = "--",
    val videoCodec: String = "--",
    val audioFormat: String = "--",
    val bufferMode: String = "BALANCED",
    val qualityLimit: String = "AUTO",
    val isAudioOnlyMode: Boolean = false,
    val lastError: String? = null
)

data class CrashReport(
    val id: String,
    val timestampMs: Long,
    val threadName: String,
    val exceptionType: String,
    val message: String,
    val stackTrace: String,
    val appVersion: String,
    val buildNumber: Int,
    val deviceModel: String,
    val androidVersion: String,
    val memorySummary: String,
    val playbackConfig: String,
    val streamingProtocol: String,
    val lastPlaybackState: String,
    val lastPlaybackError: String?,
    val recentLogs: List<DiagnosticLogEntry>
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestampMs", timestampMs)
        put("threadName", threadName)
        put("exceptionType", exceptionType)
        put("message", message)
        put("stackTrace", stackTrace)
        put("appVersion", appVersion)
        put("buildNumber", buildNumber)
        put("deviceModel", deviceModel)
        put("androidVersion", androidVersion)
        put("memorySummary", memorySummary)
        put("playbackConfig", playbackConfig)
        put("streamingProtocol", streamingProtocol)
        put("lastPlaybackState", lastPlaybackState)
        put("lastPlaybackError", lastPlaybackError ?: "")
        val logsArr = JSONArray()
        recentLogs.forEach { logsArr.put(it.toJson()) }
        put("recentLogs", logsArr)
    }

    companion object {
        fun fromJson(obj: JSONObject): CrashReport? {
            return try {
                val arr = obj.optJSONArray("recentLogs")
                val logs = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.let { DiagnosticLogEntry.fromJson(it) }?.let { add(it) }
                        }
                    }
                }
                CrashReport(
                    id = obj.optString("id", "crash_${System.currentTimeMillis()}"),
                    timestampMs = obj.optLong("timestampMs", 0L),
                    threadName = obj.optString("threadName", "main"),
                    exceptionType = obj.optString("exceptionType", "Throwable"),
                    message = obj.optString("message", ""),
                    stackTrace = obj.optString("stackTrace", ""),
                    appVersion = obj.optString("appVersion", ""),
                    buildNumber = obj.optInt("buildNumber", 0),
                    deviceModel = obj.optString("deviceModel", ""),
                    androidVersion = obj.optString("androidVersion", ""),
                    memorySummary = obj.optString("memorySummary", ""),
                    playbackConfig = obj.optString("playbackConfig", ""),
                    streamingProtocol = obj.optString("streamingProtocol", ""),
                    lastPlaybackState = obj.optString("lastPlaybackState", ""),
                    lastPlaybackError = obj.optString("lastPlaybackError", "").takeIf { it.isNotEmpty() },
                    recentLogs = logs
                )
            } catch (_: Throwable) {
                null
            }
        }
    }
}

object UriSanitizer {
    private val sensitiveKeys = setOf(
        "token", "access_token", "auth", "auth_token", "authorization", "key", "api_key",
        "apikey", "sig", "signature", "hdnts", "hmac", "policy", "expires", "expire",
        "pass", "password", "pwd", "secret", "session", "sessionid", "sid", "jwt",
        "cookie", "cookies", "credential", "x-amz-signature", "x-amz-credential",
        "x-amz-security-token", "x-goog-signature", "x-goog-credential", "user", "username"
    )

    private val sensitiveHeaders = setOf(
        "authorization", "proxy-authorization", "cookie", "set-cookie", "x-api-key",
        "x-auth-token", "x-access-token"
    )

    fun sanitizeUrl(rawUrl: String): String {
        if (rawUrl.isBlank()) return ""
        return try {
            val parsed = Uri.parse(rawUrl)
            val scheme = parsed.scheme?.lowercase() ?: ""
            if (scheme == "content") {
                val authority = parsed.authority ?: "local"
                val tail = parsed.lastPathSegment?.take(48) ?: "item"
                return "content://$authority/.../$tail"
            }
            if (scheme == "file" || rawUrl.startsWith("/")) {
                val fileName = rawUrl.substringAfterLast('/')
                return "file://.../$fileName"
            }
            if (scheme != "http" && scheme != "https") {
                return "${scheme.ifEmpty { "uri" }}://[SANITIZED]"
            }

            val host = parsed.host ?: return "http://[INVALID]"
            val port = if (parsed.port > 0) ":${parsed.port}" else ""
            val path = parsed.encodedPath.orEmpty()
            val queryNames = try {
                parsed.queryParameterNames
            } catch (_: Throwable) {
                emptySet()
            }

            val sanitizedQuery = if (queryNames.isEmpty()) {
                ""
            } else {
                queryNames.joinToString("&") { param ->
                    val lower = param.lowercase()
                    val isSensitive = sensitiveKeys.any { key ->
                        lower == key || lower.contains("token") || lower.contains("secret") ||
                            lower.contains("pass") || lower.contains("sig") || lower.contains("auth") ||
                            lower.contains("key") || lower.contains("cookie")
                    }
                    if (isSensitive) "$param=[REDACTED]" else "$param=<present>"
                }.let { "?$it" }
            }

            "$scheme://$host$port$path$sanitizedQuery"
        } catch (_: Throwable) {
            "[SANITIZED_URI]"
        }
    }

    fun detectProtocol(uriString: String): String {
        val clean = uriString.substringBefore("?").lowercase()
        return when {
            clean.contains(".m3u8") || clean.contains("/hls/") -> "HLS"
            clean.contains(".mpd") || clean.contains("/dash/") -> "DASH"
            clean.contains(".ism") -> "SmoothStreaming"
            uriString.startsWith("rtsp://", ignoreCase = true) -> "RTSP"
            uriString.startsWith("rtmp://", ignoreCase = true) -> "RTMP"
            uriString.startsWith("http://", ignoreCase = true) ||
                uriString.startsWith("https://", ignoreCase = true) -> "Progressive HTTP"
            uriString.startsWith("content://", ignoreCase = true) -> "Local Content"
            uriString.startsWith("file://", ignoreCase = true) || uriString.startsWith("/") -> "Local File"
            else -> "Unknown"
        }
    }

    fun summarizeHeaderNames(headers: Map<String, String>): String {
        if (headers.isEmpty()) return "none"
        return headers.keys.joinToString(",") { key ->
            if (key.lowercase() in sensitiveHeaders) "$key([REDACTED])" else key
        }
    }
}
