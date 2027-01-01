package com.prismplay.cast

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class ResolvedByteSource(
    val totalBytes: Long,
    val openStreamAtOffset: (Long) -> InputStream,
    val openStreamRange: ((Long, Long) -> InputStream)? = null
)

interface CastMediaDataOpener {
    fun openSource(uriString: String): ResolvedByteSource?
    fun openSource(uriString: String, headers: Map<String, String>): ResolvedByteSource? = openSource(uriString)
    fun readSmallTextUtf8(uriString: String, maxBytes: Int = 2 * 1024 * 1024): String?
}

private data class CachedRemoteHttpMeta(
    val resolvedUrl: String,
    val totalBytes: Long,
    val cachedAtMs: Long
)

class AndroidCastMediaDataOpener(private val context: Context) : CastMediaDataOpener {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12_000, TimeUnit.MILLISECONDS)
            .readTimeout(25_000, TimeUnit.MILLISECONDS)
            .build()
    }

    private val remoteMetaCache = ConcurrentHashMap<String, CachedRemoteHttpMeta>()

    override fun openSource(uriString: String): ResolvedByteSource? =
        openSource(uriString, emptyMap())

    override fun openSource(uriString: String, headers: Map<String, String>): ResolvedByteSource? {
        val trimmed = uriString.trim()
        if (trimmed.isBlank()) return null

        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return openHttpSource(trimmed, headers)
        }

        val asFile = resolveDirectFile(trimmed)
        if (asFile != null && asFile.isFile && asFile.canRead()) {
            val size = asFile.length()
            if (size <= 0L) return null
            return ResolvedByteSource(
                totalBytes = size,
                openStreamAtOffset = { offset ->
                    val fis = FileInputStream(asFile)
                    if (offset > 0L) {
                        fis.channel.position(offset)
                    }
                    fis
                }
            )
        }

        val uri = try {
            Uri.parse(trimmed)
        } catch (_: Throwable) {
            return null
        }
        val resolver: ContentResolver = context.contentResolver
        val size = queryContentLength(resolver, uri) ?: return null
        if (size <= 0L) return null

        return ResolvedByteSource(
            totalBytes = size,
            openStreamAtOffset = { offset ->
                openContentStreamAtOffset(resolver, uri, offset)
            }
        )
    }

    override fun readSmallTextUtf8(uriString: String, maxBytes: Int): String? {
        val src = openSource(uriString) ?: return null
        if (src.totalBytes > maxBytes) return null
        return try {
            src.openStreamAtOffset(0L).use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) return null
                    out.write(buf, 0, read)
                }
                out.toString(StandardCharsets.UTF_8.name())
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun resolveDirectFile(uriString: String): File? {
        return when {
            uriString.startsWith("/") -> File(uriString)
            uriString.startsWith("file://", ignoreCase = true) -> {
                try {
                    File(Uri.parse(uriString).path.orEmpty())
                } catch (_: Throwable) {
                    null
                }
            }
            else -> null
        }
    }

    private fun queryContentLength(resolver: ContentResolver, uri: Uri): Long? {
        try {
            resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                val len = afd.length
                if (len > 0L) return len
            }
        } catch (_: Throwable) {
        }
        try {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        val size = cursor.getLong(idx)
                        if (size > 0L) return size
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return null
    }

    private fun openContentStreamAtOffset(resolver: ContentResolver, uri: Uri, offset: Long): InputStream {
        try {
            val afd = resolver.openAssetFileDescriptor(uri, "r")
            if (afd != null) {
                val fis = afd.createInputStream()
                if (offset > 0L) {
                    try {
                        val baseOffset = afd.startOffset.coerceAtLeast(0L)
                        fis.channel.position(baseOffset + offset)
                        return AssetWrappedInputStream(fis, afd)
                    } catch (_: Throwable) {
                        fis.close()
                        afd.close()
                    }
                } else {
                    return AssetWrappedInputStream(fis, afd)
                }
            }
        } catch (_: Throwable) {
        }

        val stream = resolver.openInputStream(uri)
            ?: throw EOFException("Unable to open content URI")
        if (offset > 0L) {
            LocalCastMediaServer.skipFully(stream, offset)
        }
        return stream
    }

    private fun openHttpSource(uriString: String, headers: Map<String, String>): ResolvedByteSource? {
        val now = System.currentTimeMillis()
        val cached = remoteMetaCache[uriString]?.takeIf { now - it.cachedAtMs < 5 * 60_000L }
        val meta = cached ?: resolveRemoteHttpMeta(uriString, headers)?.also { resolved ->
            remoteMetaCache[uriString] = resolved
            AppLogger.info(
                category = LogCategory.CAST,
                component = "CastHttpProxy",
                message = "Resolved remote HTTP media for LAN DLNA relay (${resolved.totalBytes} bytes)"
            )
        } ?: return null

        return ResolvedByteSource(
            totalBytes = meta.totalBytes,
            openStreamAtOffset = { offset ->
                openHttpRangeWithFallback(
                    originalUri = uriString,
                    targetUrl = meta.resolvedUrl,
                    headers = headers,
                    offset = offset,
                    endInclusive = (meta.totalBytes - 1L).coerceAtLeast(offset),
                    totalBytes = meta.totalBytes
                )
            },
            openStreamRange = { start, endInclusive ->
                openHttpRangeWithFallback(
                    originalUri = uriString,
                    targetUrl = meta.resolvedUrl,
                    headers = headers,
                    offset = start,
                    endInclusive = endInclusive,
                    totalBytes = meta.totalBytes
                )
            }
        )
    }

    private fun resolveRemoteHttpMeta(uriString: String, headers: Map<String, String>): CachedRemoteHttpMeta? {
        // 1. Try HEAD first (with Accept-Encoding: identity so Content-Length reflects raw bytes)
        try {
            val headReqBuilder = Request.Builder()
                .url(uriString)
                .header("Accept-Encoding", "identity")
                .head()
            applyCustomHeaders(headReqBuilder, headers)
            httpClient.newCall(headReqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    if (len > 0L) {
                        return CachedRemoteHttpMeta(
                            resolvedUrl = resp.request.url.toString(),
                            totalBytes = len,
                            cachedAtMs = System.currentTimeMillis()
                        )
                    }
                }
            }
        } catch (t: Throwable) {
            AppLogger.debug(
                category = LogCategory.CAST,
                component = "CastHttpProxy",
                message = "HEAD probe failed, trying byte-range GET: ${t.message ?: t.javaClass.simpleName}"
            )
        }

        // 2. Fallback to GET with Range: bytes=0-0 (works even when CDNs block HEAD or omit HEAD Content-Length)
        return try {
            val probeReqBuilder = Request.Builder()
                .url(uriString)
                .header("Accept-Encoding", "identity")
                .header("Range", "bytes=0-0")
                .get()
            applyCustomHeaders(probeReqBuilder, headers)
            httpClient.newCall(probeReqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    AppLogger.warn(
                        category = LogCategory.CAST,
                        component = "CastHttpProxy",
                        message = "Remote HTTP probe rejected with HTTP ${resp.code}"
                    )
                    return null
                }
                val finalUrl = resp.request.url.toString()
                val contentRangeTotal = parseTotalLengthFromContentRange(resp.header("Content-Range"))
                val totalBytes = contentRangeTotal
                    ?: resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 1L || resp.code == 200 }
                    ?: -1L
                if (totalBytes <= 0L) {
                    AppLogger.warn(
                        category = LogCategory.CAST,
                        component = "CastHttpProxy",
                        message = "Remote HTTP stream did not expose Content-Length for DLNA seeking"
                    )
                    return null
                }
                CachedRemoteHttpMeta(
                    resolvedUrl = finalUrl,
                    totalBytes = totalBytes,
                    cachedAtMs = System.currentTimeMillis()
                )
            }
        } catch (t: Throwable) {
            AppLogger.warn(
                category = LogCategory.CAST,
                component = "CastHttpProxy",
                message = "Remote HTTP probe error: ${t.message ?: t.javaClass.simpleName}"
            )
            null
        }
    }

    private class UpstreamHttpStatusException(val statusCode: Int) :
        IOException("Upstream HTTP $statusCode")

    private fun openHttpRangeWithFallback(
        originalUri: String,
        targetUrl: String,
        headers: Map<String, String>,
        offset: Long,
        endInclusive: Long,
        totalBytes: Long
    ): InputStream {
        return try {
            openHttpRange(targetUrl, headers, offset, endInclusive, totalBytes)
        } catch (err: UpstreamHttpStatusException) {
            if (targetUrl != originalUri && err.statusCode in setOf(401, 403, 404, 410)) {
                remoteMetaCache.remove(originalUri)
                openHttpRange(originalUri, headers, offset, endInclusive, totalBytes)
            } else {
                throw err
            }
        }
    }

    private fun openHttpRange(
        url: String,
        headers: Map<String, String>,
        offset: Long,
        endInclusive: Long,
        totalBytes: Long = Long.MAX_VALUE
    ): InputStream {
        val safeStart = offset.coerceAtLeast(0L)
        val safeEnd = endInclusive.coerceAtLeast(safeStart)
        val rangeHeaderValue = if (totalBytes in 1L until Long.MAX_VALUE && safeEnd >= totalBytes - 1L) {
            "bytes=$safeStart-"
        } else {
            "bytes=$safeStart-$safeEnd"
        }
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Accept-Encoding", "identity")
            .header("Range", rangeHeaderValue)
            .get()
        applyCustomHeaders(reqBuilder, headers)

        val response = httpClient.newCall(reqBuilder.build()).execute()
        if (!response.isSuccessful && response.code != 206) {
            val code = response.code
            response.close()
            throw UpstreamHttpStatusException(code)
        }
        val body = response.body
        if (body == null) {
            response.close()
            throw IOException("Empty upstream HTTP body")
        }
        val stream = body.byteStream()
        if (safeStart > 0L && response.code == 200) {
            // Upstream ignored Range header and returned from offset 0
            try {
                LocalCastMediaServer.skipFully(stream, safeStart)
            } catch (t: Throwable) {
                try { stream.close() } catch (_: Throwable) {}
                try { response.close() } catch (_: Throwable) {}
                throw t
            }
        }
        return HttpResponseInputStream(stream, response)
    }

    private fun applyCustomHeaders(builder: Request.Builder, headers: Map<String, String>) {
        var hasUserAgent = false
        headers.forEach { (k, v) ->
            val key = k.trim()
            if (key.isNotEmpty() && !key.equals("Range", ignoreCase = true) &&
                !key.equals("Accept-Encoding", ignoreCase = true)
            ) {
                if (key.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
                builder.header(key, v)
            }
        }
        if (!hasUserAgent) {
            builder.header("User-Agent", "PrismPlay/1.0 (Linux; Android)")
        }
    }

    private fun parseTotalLengthFromContentRange(headerValue: String?): Long? {
        val raw = headerValue?.trim().orEmpty()
        if (!raw.contains('/')) return null
        val totalPart = raw.substringAfter('/').trim()
        return totalPart.toLongOrNull()?.takeIf { it > 0L }
    }

    private class HttpResponseInputStream(
        private val delegate: InputStream,
        private val response: Response
    ) : InputStream() {
        override fun read(): Int = delegate.read()
        override fun read(b: ByteArray): Int = delegate.read(b)
        override fun read(b: ByteArray, off: Int, len: Int): Int = delegate.read(b, off, len)
        override fun skip(n: Long): Long = delegate.skip(n)
        override fun available(): Int = delegate.available()
        override fun close() {
            try {
                delegate.close()
            } finally {
                try {
                    response.close()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private class AssetWrappedInputStream(
        private val delegate: InputStream,
        private val closeableResource: AutoCloseable
    ) : InputStream() {
        override fun read(): Int = delegate.read()
        override fun read(b: ByteArray): Int = delegate.read(b)
        override fun read(b: ByteArray, off: Int, len: Int): Int = delegate.read(b, off, len)
        override fun skip(n: Long): Long = delegate.skip(n)
        override fun available(): Int = delegate.available()
        override fun close() {
            try {
                delegate.close()
            } finally {
                try {
                    closeableResource.close()
                } catch (_: Throwable) {
                }
            }
        }
    }
}

sealed class ParsedHttpRange {
    data class ValidRange(val start: Long, val endInclusive: Long, val isPartial: Boolean) : ParsedHttpRange()
    data class Unsatisfiable(val totalLength: Long) : ParsedHttpRange()
}

data class RegisteredCastEntry(
    val mediaId: String,
    val sourceUri: String,
    val mimeType: String,
    val headers: Map<String, String> = emptyMap(),
    val resolvedTotalBytes: Long? = null,
    val inlineBytes: ByteArray? = null
)

/**
 * Secure, LAN-bound HTTP/1.1 streaming server for casting local device videos/audio and subtitles.
 * - Never binds 0.0.0.0: binds strictly to the resolved active LAN/test InetAddress.
 * - Enforces a fresh per-session cryptographic token in every URL path.
 * - Serves only explicitly registered session media/subtitle entries (no directory traversal).
 * - Streams via 64KB chunked reads & HTTP 206 Byte-Range seeking without loading files into memory.
 */
class LocalCastMediaServer(
    private val dataOpener: CastMediaDataOpener
) {
    private val running = AtomicBoolean(false)
    private val secureRandom = SecureRandom()
    private val registeredEntries = ConcurrentHashMap<String, RegisteredCastEntry>()
    private val activeClientSockets = ConcurrentHashMap.newKeySet<Socket>()
    private val acceptedConnections = AtomicInteger(0)
    private val loggedRequestsThisSession = AtomicInteger(0)

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var acceptThread: Thread? = null

    @Volatile
    private var workerPool: ExecutorService? = null

    @Volatile
    private var boundHostAddress: String? = null

    @Volatile
    private var boundPort: Int = 0

    @Volatile
    private var sessionToken: String = ""

    @Synchronized
    fun start(bindAddress: InetAddress): LocalCastServerStatus {
        require(!bindAddress.isAnyLocalAddress) {
            "Wildcard 0.0.0.0 binding is prohibited for security"
        }

        val currentSocket = serverSocket
        if (running.get() &&
            currentSocket != null &&
            !currentSocket.isClosed &&
            boundHostAddress == bindAddress.hostAddress
        ) {
            return currentStatus()
        }

        stop()

        acceptedConnections.set(0)
        loggedRequestsThisSession.set(0)
        sessionToken = generateSessionToken()
        val socket = ServerSocket().apply {
            reuseAddress = true
            soTimeout = 1_000
            bind(InetSocketAddress(bindAddress, 0), 50)
        }
        serverSocket = socket
        boundHostAddress = bindAddress.hostAddress
        boundPort = socket.localPort
        running.set(true)

        val pool = Executors.newCachedThreadPool { r ->
            Thread(r, "PrismCastHttpWorker").apply { isDaemon = true }
        }
        workerPool = pool

        val loopThread = Thread({ acceptLoop(socket, pool) }, "PrismCastHttpAccept").apply {
            isDaemon = true
            start()
        }
        acceptThread = loopThread

        AppLogger.info(
            category = LogCategory.CAST,
            component = "LocalCastMediaServer",
            message = "Local cast HTTP server started on $boundHostAddress:$boundPort"
        )
        return currentStatus()
    }

    @Synchronized
    fun registerMedia(
        sourceUri: String,
        mimeType: String,
        preferredExtension: String? = null,
        headers: Map<String, String> = emptyMap()
    ): String? {
        val status = currentStatus()
        if (!status.isRunning || status.bindHost.isNullOrBlank() || status.port <= 0) return null
        val source = dataOpener.openSource(sourceUri, headers) ?: return null
        if (source.totalBytes <= 0L) return null

        val ext = (preferredExtension ?: guessExtensionFromMime(mimeType))
            .replace(Regex("[^a-zA-Z0-9]"), "")
            .lowercase(Locale.US)
            .ifBlank { "bin" }
        val mediaId = "media_${UUID.randomUUID().toString().replace("-", "").take(12)}.$ext"
        registeredEntries[mediaId] = RegisteredCastEntry(
            mediaId = mediaId,
            sourceUri = sourceUri,
            mimeType = mimeType,
            headers = headers,
            resolvedTotalBytes = source.totalBytes
        )
        return "http://${status.bindHost}:${status.port}/cast/$sessionToken/$mediaId"
    }

    fun resolveEntryTotalBytes(mediaUrlOrId: String): Long? {
        val mediaId = mediaUrlOrId.substringAfterLast('/').substringBefore('?')
        return registeredEntries[mediaId]?.resolvedTotalBytes
    }

    @Synchronized
    fun registerSubtitle(
        subtitleUri: String,
        subtitleMimeType: String?
    ): String? {
        val status = currentStatus()
        if (!status.isRunning || status.bindHost.isNullOrBlank() || status.port <= 0) return null
        val rawText = dataOpener.readSmallTextUtf8(subtitleUri) ?: return null
        val isSrt = subtitleMimeType.orEmpty().contains("subrip", ignoreCase = true) ||
            subtitleUri.substringBefore('?').lowercase(Locale.US).endsWith(".srt")
        val vttText = if (isSrt) convertSrtToWebVtt(rawText) else rawText
        val bytes = vttText.toByteArray(StandardCharsets.UTF_8)
        val mediaId = "sub_${UUID.randomUUID().toString().replace("-", "").take(10)}.vtt"
        registeredEntries[mediaId] = RegisteredCastEntry(
            mediaId = mediaId,
            sourceUri = subtitleUri,
            mimeType = "text/vtt",
            inlineBytes = bytes
        )
        return "http://${status.bindHost}:${status.port}/cast/$sessionToken/$mediaId"
    }

    @Synchronized
    fun clearRegisteredEntries() {
        registeredEntries.clear()
        acceptedConnections.set(0)
        loggedRequestsThisSession.set(0)
    }

    fun acceptedConnectionCount(): Int = acceptedConnections.get()

    fun currentStatus(): LocalCastServerStatus {
        val s = serverSocket
        val isActive = running.get() && s != null && !s.isClosed
        return LocalCastServerStatus(
            isRunning = isActive,
            bindHost = if (isActive) boundHostAddress else null,
            port = if (isActive) boundPort else 0,
            activeEntryCount = if (isActive) registeredEntries.size else 0
        )
    }

    @Synchronized
    fun stop() {
        val wasRunning = running.getAndSet(false)
        registeredEntries.clear()
        sessionToken = ""
        boundHostAddress = null
        boundPort = 0

        try {
            serverSocket?.close()
        } catch (_: Throwable) {
        }
        serverSocket = null

        activeClientSockets.forEach { client ->
            try {
                client.close()
            } catch (_: Throwable) {
            }
        }
        activeClientSockets.clear()

        try {
            acceptThread?.interrupt()
        } catch (_: Throwable) {
        }
        acceptThread = null

        try {
            workerPool?.shutdownNow()
        } catch (_: Throwable) {
        }
        workerPool = null

        if (wasRunning) {
            AppLogger.info(
                category = LogCategory.CAST,
                component = "LocalCastMediaServer",
                message = "Local cast HTTP server stopped cleanly"
            )
        }
    }

    private fun acceptLoop(socket: ServerSocket, pool: ExecutorService) {
        while (running.get() && !socket.isClosed) {
            try {
                val client = socket.accept()
                if (!running.get()) {
                    client.close()
                    break
                }
                acceptedConnections.incrementAndGet()
                client.soTimeout = 20_000
                activeClientSockets.add(client)
                pool.execute {
                    try {
                        handleClient(client)
                    } catch (t: Throwable) {
                        if (running.get()) {
                            AppLogger.warn(
                                category = LogCategory.CAST,
                                component = "LocalCastMediaServer",
                                message = "HTTP client handler error from ${client.inetAddress?.hostAddress ?: "unknown"}: ${t.message ?: t.javaClass.simpleName}"
                            )
                        }
                    } finally {
                        activeClientSockets.remove(client)
                        try {
                            client.close()
                        } catch (_: Throwable) {
                        }
                    }
                }
            } catch (_: SocketTimeoutException) {
                // Loop check
            } catch (_: Throwable) {
                if (!running.get() || socket.isClosed) break
            }
        }
    }

    private fun handleClient(client: Socket) {
        val remoteIp = client.inetAddress?.hostAddress ?: "unknown"
        val input = BufferedInputStream(client.getInputStream(), 8192)
        val output = BufferedOutputStream(client.getOutputStream(), STREAM_CHUNK_BYTES)

        val headerText = readHttpHeaderBlock(input)
        if (headerText == null) {
            AppLogger.debug(
                category = LogCategory.CAST,
                component = "LocalCastMediaServer",
                message = "Client $remoteIp closed connection before sending HTTP headers"
            )
            return
        }
        val lines = headerText.split("\r\n", "\n")
        val requestLine = lines.firstOrNull()?.trim().orEmpty()
        val parts = requestLine.split(Regex("\\s+"))
        if (parts.size < 2) {
            AppLogger.warn(
                category = LogCategory.CAST,
                component = "LocalCastMediaServer",
                message = "HTTP 400 Bad Request from $remoteIp"
            )
            writeErrorResponse(output, 400, "Bad Request")
            return
        }

        val method = parts[0].uppercase(Locale.US)
        if (method == "OPTIONS") {
            val sb = StringBuilder().apply {
                append("HTTP/1.1 200 OK\r\n")
                append("Date: ").append(formatHttpDate()).append("\r\n")
                append("Server: ").append(DLNA_SERVER_HEADER).append("\r\n")
                append("Allow: GET, HEAD, OPTIONS\r\n")
                append("Access-Control-Allow-Origin: *\r\n")
                append("Access-Control-Allow-Methods: GET, HEAD, OPTIONS\r\n")
                append("Access-Control-Allow-Headers: Range, Content-Type, getcontentFeatures.dlna.org, transferMode.dlna.org\r\n")
                append("Content-Length: 0\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
            output.flush()
            return
        }

        if (method != "GET" && method != "HEAD") {
            AppLogger.warn(
                category = LogCategory.CAST,
                component = "LocalCastMediaServer",
                message = "HTTP 405 Method Not Allowed ($method) from $remoteIp"
            )
            writeErrorResponse(output, 405, "Method Not Allowed", extraHeaders = listOf("Allow: GET, HEAD, OPTIONS"))
            return
        }

        val rawTarget = extractNormalizedPath(parts[1])
        val lowerTarget = rawTarget.lowercase(Locale.US)
        if (rawTarget.contains("..") ||
            lowerTarget.contains("%2e%2e") ||
            rawTarget.contains('\\') ||
            rawTarget.contains('\u0000')
        ) {
            AppLogger.warn(
                category = LogCategory.CAST,
                component = "LocalCastMediaServer",
                message = "HTTP 403 Forbidden (invalid path) from $remoteIp"
            )
            writeErrorResponse(output, 403, "Forbidden")
            return
        }

        // Expect /cast/<token>/<mediaId>
        val segments = rawTarget.trimStart('/').split('/')
        if (segments.size != 3 || segments[0] != "cast") {
            AppLogger.warn(
                category = LogCategory.CAST,
                component = "LocalCastMediaServer",
                message = "HTTP 403 Forbidden (unexpected route segments=${segments.size}) from $remoteIp"
            )
            writeErrorResponse(output, 403, "Forbidden")
            return
        }
        val providedToken = segments[1]
        val expectedToken = sessionToken
        if (expectedToken.isBlank() ||
            !MessageDigest.isEqual(
                providedToken.toByteArray(StandardCharsets.UTF_8),
                expectedToken.toByteArray(StandardCharsets.UTF_8)
            )
        ) {
            AppLogger.warn(
                category = LogCategory.CAST,
                component = "LocalCastMediaServer",
                message = "HTTP 403 Forbidden (token mismatch) from $remoteIp"
            )
            writeErrorResponse(output, 403, "Forbidden")
            return
        }

        val mediaId = segments[2]
        val entry = registeredEntries[mediaId]
        if (entry == null) {
            AppLogger.warn(
                category = LogCategory.CAST,
                component = "LocalCastMediaServer",
                message = "HTTP 404 Not Found ($mediaId not registered) from $remoteIp"
            )
            writeErrorResponse(output, 404, "Not Found")
            return
        }

        val headers = HashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase(Locale.US)
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
        }

        val inlineBytes = entry.inlineBytes
        if (inlineBytes != null) {
            serveByteSource(
                output = output,
                method = method,
                remoteIp = remoteIp,
                mediaId = mediaId,
                mimeType = entry.mimeType,
                totalBytes = inlineBytes.size.toLong(),
                rangeHeader = headers["range"],
                openAtOffset = { offset ->
                    val safeOff = offset.toInt().coerceIn(0, inlineBytes.size)
                    java.io.ByteArrayInputStream(inlineBytes, safeOff, inlineBytes.size - safeOff)
                }
            )
            return
        }

        val resolvedSource = dataOpener.openSource(entry.sourceUri, entry.headers)
        if (resolvedSource == null || resolvedSource.totalBytes <= 0L) {
            AppLogger.warn(
                category = LogCategory.CAST,
                component = "LocalCastMediaServer",
                message = "HTTP 404 Not Found (source unavailable for $mediaId) from $remoteIp"
            )
            writeErrorResponse(output, 404, "Not Found")
            return
        }

        serveByteSource(
            output = output,
            method = method,
            remoteIp = remoteIp,
            mediaId = mediaId,
            mimeType = entry.mimeType,
            totalBytes = resolvedSource.totalBytes,
            rangeHeader = headers["range"],
            openAtOffset = { offset -> resolvedSource.openStreamAtOffset(offset) },
            openRange = resolvedSource.openStreamRange
        )
    }

    private fun serveByteSource(
        output: OutputStream,
        method: String,
        remoteIp: String = "",
        mediaId: String = "",
        mimeType: String,
        totalBytes: Long,
        rangeHeader: String?,
        openAtOffset: (Long) -> InputStream,
        openRange: ((Long, Long) -> InputStream)? = null
    ) {
        when (val parsedRange = parseHttpRangeHeader(rangeHeader, totalBytes)) {
            is ParsedHttpRange.Unsatisfiable -> {
                AppLogger.warn(
                    category = LogCategory.CAST,
                    component = "LocalCastMediaServer",
                    message = "HTTP 416 Range Not Satisfiable from $remoteIp ($rangeHeader / $totalBytes)"
                )
                writeErrorResponse(
                    output = output,
                    statusCode = 416,
                    statusText = "Range Not Satisfiable",
                    extraHeaders = listOf("Content-Range: bytes */$totalBytes")
                )
            }
            is ParsedHttpRange.ValidRange -> {
                val lengthToSend = (parsedRange.endInclusive - parsedRange.start + 1L).coerceAtLeast(0L)
                val openStartedMs = System.currentTimeMillis()
                // Open stream BEFORE sending 200/206 headers so upstream failures cleanly return 502
                val openedStream: InputStream? = if (method == "HEAD" || lengthToSend == 0L) {
                    null
                } else {
                    try {
                        openRange?.invoke(parsedRange.start, parsedRange.endInclusive)
                            ?: openAtOffset(parsedRange.start)
                    } catch (t: Throwable) {
                        AppLogger.warn(
                            category = LogCategory.CAST,
                            component = "LocalCastMediaServer",
                            message = "Upstream open failed for $method $mediaId (${rangeHeader ?: "full"}): ${t.message ?: t.javaClass.simpleName}"
                        )
                        writeErrorResponse(output, 502, "Bad Gateway")
                        return
                    }
                }
                val openElapsedMs = System.currentTimeMillis() - openStartedMs

                val statusCode = if (parsedRange.isPartial) 206 else 200
                val statusLine = if (parsedRange.isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
                val headerBuilder = StringBuilder().apply {
                    append(statusLine).append("\r\n")
                    append("Date: ").append(formatHttpDate()).append("\r\n")
                    append("Server: ").append(DLNA_SERVER_HEADER).append("\r\n")
                    append("Content-Type: ").append(mimeType).append("\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: ").append(lengthToSend).append("\r\n")
                    if (parsedRange.isPartial) {
                        append("Content-Range: bytes ")
                            .append(parsedRange.start)
                            .append('-')
                            .append(parsedRange.endInclusive)
                            .append('/')
                            .append(totalBytes)
                            .append("\r\n")
                    }
                    if (!mimeType.startsWith("text/", ignoreCase = true)) {
                        append("transferMode.dlna.org: Streaming\r\n")
                        append("contentFeatures.dlna.org: DLNA.ORG_OP=01;DLNA.ORG_CI=0;DLNA.ORG_FLAGS=01700000000000000000000000000000\r\n")
                        append("realTimeInfo.dlna.org: DLNA.ORG_TLAG=*\r\n")
                        append("EXT:\r\n")
                    }
                    append("Access-Control-Allow-Origin: *\r\n")
                    append("Access-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges, Content-Type\r\n")
                    append("Cache-Control: no-store\r\n")
                    append("Connection: close\r\n\r\n")
                }

                val reqCount = loggedRequestsThisSession.incrementAndGet()
                val reqSummary = "TV ($remoteIp) $method $mediaId -> HTTP $statusCode (${rangeHeader ?: "full"}, len=$lengthToSend, open=${openElapsedMs}ms)"
                if (method == "HEAD" || reqCount <= 5) {
                    AppLogger.info(
                        category = LogCategory.CAST,
                        component = "LocalCastMediaServer",
                        message = reqSummary
                    )
                } else {
                    AppLogger.debug(
                        category = LogCategory.CAST,
                        component = "LocalCastMediaServer",
                        message = reqSummary
                    )
                }

                try {
                    output.write(headerBuilder.toString().toByteArray(StandardCharsets.US_ASCII))
                    output.flush()

                    if (openedStream == null) return

                    openedStream.use { input ->
                        val buffer = ByteArray(STREAM_CHUNK_BYTES)
                        var remaining = lengthToSend
                        while (remaining > 0L && running.get()) {
                            val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                            val read = input.read(buffer, 0, toRead)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            remaining -= read
                        }
                        output.flush()
                    }
                } catch (_: IOException) {
                    // Normal when TV cancels a metadata/seek probe socket early
                    try { openedStream?.close() } catch (_: Throwable) {}
                }
            }
        }
    }

    private fun readHttpHeaderBlock(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        var prev1 = -1
        var prev2 = -1
        var prev3 = -1
        var count = 0
        while (count < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b == -1) break
            buf.write(b)
            count++
            val isCrLfCrLf = prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code
            val isLfLf = prev1 == '\n'.code && b == '\n'.code
            if (isCrLfCrLf || isLfLf) {
                break
            }
            prev3 = prev2
            prev2 = prev1
            prev1 = b
        }
        return if (buf.size() == 0) null else buf.toString(StandardCharsets.US_ASCII.name())
    }

    private fun writeErrorResponse(
        output: OutputStream,
        statusCode: Int,
        statusText: String,
        extraHeaders: List<String> = emptyList()
    ) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(statusCode).append(' ').append(statusText).append("\r\n")
        sb.append("Content-Length: 0\r\n")
        sb.append("Access-Control-Allow-Origin: *\r\n")
        extraHeaders.forEach { sb.append(it).append("\r\n") }
        sb.append("Connection: close\r\n\r\n")
        try {
            output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
            output.flush()
        } catch (_: Throwable) {
        }
    }

    private fun generateSessionToken(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { b -> "%02x".format(b) }
    }

    private fun guessExtensionFromMime(mimeType: String): String = when (mimeType.lowercase(Locale.US)) {
        "video/mp4" -> "mp4"
        "video/x-matroska" -> "mkv"
        "video/webm" -> "webm"
        "video/mp2t" -> "ts"
        "video/3gpp" -> "3gp"
        "video/x-msvideo" -> "avi"
        "audio/mpeg" -> "mp3"
        "audio/mp4" -> "m4a"
        "audio/aac" -> "aac"
        "audio/flac" -> "flac"
        "audio/wav" -> "wav"
        "audio/ogg" -> "ogg"
        "text/vtt" -> "vtt"
        else -> "bin"
    }

    companion object {
        const val STREAM_CHUNK_BYTES = 64 * 1024
        private const val MAX_HEADER_BYTES = 32 * 1024
        private const val DLNA_SERVER_HEADER = "Android/15 UPnP/1.1 DLNADOC/1.50 PrismPlay/1.0"

        internal fun extractNormalizedPath(rawRequestTarget: String): String {
            val trimmed = rawRequestTarget.trim()
            val pathPart = if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                try {
                    URI(trimmed).rawPath.orEmpty()
                } catch (_: Throwable) {
                    val afterScheme = trimmed.substringAfter("://", "")
                    val slashIdx = afterScheme.indexOf('/')
                    if (slashIdx >= 0) afterScheme.substring(slashIdx) else ""
                }
            } else {
                trimmed
            }
            return pathPart.substringBefore('?').substringBefore('#')
        }

        private fun formatHttpDate(): String {
            val sdf = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("GMT")
            return sdf.format(Date())
        }

        fun parseHttpRangeHeader(rangeHeader: String?, totalLength: Long): ParsedHttpRange {
            if (totalLength <= 0L) {
                return ParsedHttpRange.Unsatisfiable(0L)
            }
            val raw = rangeHeader?.trim().orEmpty()
            if (raw.isEmpty()) {
                return ParsedHttpRange.ValidRange(0L, totalLength - 1L, isPartial = false)
            }
            if (!raw.startsWith("bytes=", ignoreCase = true)) {
                return ParsedHttpRange.Unsatisfiable(totalLength)
            }
            val spec = raw.substringAfter('=').trim()
            if (spec.contains(',')) {
                // Single-range streaming: fallback to first requested range cleanly
                return parseSingleRangeSpec(spec.substringBefore(',').trim(), totalLength)
            }
            return parseSingleRangeSpec(spec, totalLength)
        }

        private fun parseSingleRangeSpec(spec: String, totalLength: Long): ParsedHttpRange {
            val dashIdx = spec.indexOf('-')
            if (dashIdx < 0) {
                return ParsedHttpRange.Unsatisfiable(totalLength)
            }
            val startStr = spec.substring(0, dashIdx).trim()
            val endStr = spec.substring(dashIdx + 1).trim()

            return if (startStr.isEmpty()) {
                val suffixLength = endStr.toLongOrNull() ?: return ParsedHttpRange.Unsatisfiable(totalLength)
                if (suffixLength <= 0L) return ParsedHttpRange.Unsatisfiable(totalLength)
                val start = (totalLength - suffixLength).coerceAtLeast(0L)
                ParsedHttpRange.ValidRange(start, totalLength - 1L, isPartial = true)
            } else {
                val start = startStr.toLongOrNull() ?: return ParsedHttpRange.Unsatisfiable(totalLength)
                if (start < 0L || start >= totalLength) {
                    return ParsedHttpRange.Unsatisfiable(totalLength)
                }
                val end = if (endStr.isEmpty()) {
                    totalLength - 1L
                } else {
                    val parsedEnd = endStr.toLongOrNull() ?: return ParsedHttpRange.Unsatisfiable(totalLength)
                    if (parsedEnd < start) return ParsedHttpRange.Unsatisfiable(totalLength)
                    minOf(parsedEnd, totalLength - 1L)
                }
                ParsedHttpRange.ValidRange(start, end, isPartial = true)
            }
        }

        fun convertSrtToWebVtt(rawSrt: String): String {
            val normalized = rawSrt.removePrefix("\uFEFF").replace("\r\n", "\n").replace("\r", "\n")
            val sb = StringBuilder("WEBVTT\n\n")
            val timestampRegex = Regex("(\\d{2}:\\d{2}:\\d{2}),(\\d{3})\\s*-->\\s*(\\d{2}:\\d{2}:\\d{2}),(\\d{3})")
            normalized.lines().forEach { line ->
                val converted = timestampRegex.replace(line) { m ->
                    "${m.groupValues[1]}.${m.groupValues[2]} --> ${m.groupValues[3]}.${m.groupValues[4]}"
                }
                sb.append(converted).append('\n')
            }
            return sb.toString()
        }

        internal fun skipFully(input: InputStream, bytesToSkip: Long) {
            var remaining = bytesToSkip
            val skipBuf = ByteArray(16_384)
            while (remaining > 0L) {
                val skipped = input.skip(remaining)
                if (skipped > 0L) {
                    remaining -= skipped
                } else {
                    val toRead = minOf(remaining, skipBuf.size.toLong()).toInt()
                    val read = input.read(skipBuf, 0, toRead)
                    if (read == -1) throw EOFException("Unexpected EOF while seeking stream")
                    remaining -= read
                }
            }
        }
    }
}
