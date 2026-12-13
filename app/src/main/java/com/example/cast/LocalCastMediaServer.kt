package com.example.cast

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.diagnostics.AppLogger
import com.example.diagnostics.LogCategory
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class ResolvedByteSource(
    val totalBytes: Long,
    val openStreamAtOffset: (Long) -> InputStream
)

interface CastMediaDataOpener {
    fun openSource(uriString: String): ResolvedByteSource?
    fun readSmallTextUtf8(uriString: String, maxBytes: Int = 2 * 1024 * 1024): String?
}

class AndroidCastMediaDataOpener(private val context: Context) : CastMediaDataOpener {
    override fun openSource(uriString: String): ResolvedByteSource? {
        val trimmed = uriString.trim()
        if (trimmed.isBlank()) return null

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
        preferredExtension: String? = null
    ): String? {
        val status = currentStatus()
        if (!status.isRunning || status.bindHost.isNullOrBlank() || status.port <= 0) return null
        val source = dataOpener.openSource(sourceUri) ?: return null
        if (source.totalBytes <= 0L) return null

        val ext = (preferredExtension ?: guessExtensionFromMime(mimeType))
            .replace(Regex("[^a-zA-Z0-9]"), "")
            .lowercase(Locale.US)
            .ifBlank { "bin" }
        val mediaId = "media_${UUID.randomUUID().toString().replace("-", "").take(12)}.$ext"
        registeredEntries[mediaId] = RegisteredCastEntry(
            mediaId = mediaId,
            sourceUri = sourceUri,
            mimeType = mimeType
        )
        return "http://${status.bindHost}:${status.port}/cast/$sessionToken/$mediaId"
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
    }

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
                client.soTimeout = 20_000
                activeClientSockets.add(client)
                pool.execute {
                    try {
                        handleClient(client)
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
        val input = BufferedInputStream(client.getInputStream(), 8192)
        val output = BufferedOutputStream(client.getOutputStream(), STREAM_CHUNK_BYTES)

        val headerText = readHttpHeaderBlock(input) ?: return
        val lines = headerText.split("\r\n", "\n")
        val requestLine = lines.firstOrNull()?.trim().orEmpty()
        val parts = requestLine.split(' ')
        if (parts.size < 2) {
            writeErrorResponse(output, 400, "Bad Request")
            return
        }

        val method = parts[0].uppercase(Locale.US)
        if (method != "GET" && method != "HEAD") {
            writeErrorResponse(output, 405, "Method Not Allowed", extraHeaders = listOf("Allow: GET, HEAD"))
            return
        }

        val rawTarget = parts[1].substringBefore('?')
        val lowerTarget = rawTarget.lowercase(Locale.US)
        if (rawTarget.contains("..") ||
            lowerTarget.contains("%2e%2e") ||
            rawTarget.contains('\\') ||
            rawTarget.contains('\u0000')
        ) {
            writeErrorResponse(output, 403, "Forbidden")
            return
        }

        // Expect /cast/<token>/<mediaId>
        val segments = rawTarget.trimStart('/').split('/')
        if (segments.size != 3 || segments[0] != "cast") {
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
            writeErrorResponse(output, 403, "Forbidden")
            return
        }

        val mediaId = segments[2]
        val entry = registeredEntries[mediaId]
        if (entry == null) {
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

        val resolvedSource = dataOpener.openSource(entry.sourceUri)
        if (resolvedSource == null || resolvedSource.totalBytes <= 0L) {
            writeErrorResponse(output, 404, "Not Found")
            return
        }

        serveByteSource(
            output = output,
            method = method,
            mimeType = entry.mimeType,
            totalBytes = resolvedSource.totalBytes,
            rangeHeader = headers["range"],
            openAtOffset = resolvedSource.openStreamAtOffset
        )
    }

    private fun serveByteSource(
        output: OutputStream,
        method: String,
        mimeType: String,
        totalBytes: Long,
        rangeHeader: String?,
        openAtOffset: (Long) -> InputStream
    ) {
        when (val parsedRange = parseHttpRangeHeader(rangeHeader, totalBytes)) {
            is ParsedHttpRange.Unsatisfiable -> {
                writeErrorResponse(
                    output = output,
                    statusCode = 416,
                    statusText = "Range Not Satisfiable",
                    extraHeaders = listOf("Content-Range: bytes */$totalBytes")
                )
            }
            is ParsedHttpRange.ValidRange -> {
                val lengthToSend = (parsedRange.endInclusive - parsedRange.start + 1L).coerceAtLeast(0L)
                val statusLine = if (parsedRange.isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
                val headerBuilder = StringBuilder().apply {
                    append(statusLine).append("\r\n")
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
                    append("Access-Control-Allow-Origin: *\r\n")
                    append("Access-Control-Expose-Headers: Content-Length, Content-Range, Accept-Ranges, Content-Type\r\n")
                    append("Cache-Control: no-store\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(headerBuilder.toString().toByteArray(StandardCharsets.US_ASCII))
                output.flush()

                if (method == "HEAD" || lengthToSend == 0L) return

                openAtOffset(parsedRange.start).use { input ->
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
            if ((prev2 == '\r'.code && prev1 == '\n'.code && prev3 == '\r'.code && b == '\n'.code) ||
                (prev3 == '\n'.code && b == '\n'.code)
            ) {
                break
            }
            if (prev2 == '\r'.code && prev1 == '\n'.code && b == '\n'.code) {
                break
            }
            prev3 = prev2
            prev2 = prev1
            prev1 = b
            if (buf.size() >= 4) {
                val arr = buf.toByteArray()
                val n = arr.size
                if (arr[n - 4] == '\r'.code.toByte() &&
                    arr[n - 3] == '\n'.code.toByte() &&
                    arr[n - 2] == '\r'.code.toByte() &&
                    arr[n - 1] == '\n'.code.toByte()
                ) {
                    break
                }
            }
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
