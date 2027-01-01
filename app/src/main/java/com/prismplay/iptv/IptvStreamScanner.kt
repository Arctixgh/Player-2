package com.prismplay.iptv

import com.prismplay.data.model.IptvChannelEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

enum class IptvStreamHealthStatus {
    ALIVE,
    HTTP_ERROR,
    TIMEOUT,
    UNREACHABLE,
    INVALID_URL
}

data class IptvStreamProbeResult(
    val status: IptvStreamHealthStatus,
    val httpCode: Int? = null,
    val reason: String? = null,
    val latencyMs: Long = 0L
) {
    val isAlive: Boolean get() = status == IptvStreamHealthStatus.ALIVE
    val isConnectionFailure: Boolean
        get() = status == IptvStreamHealthStatus.TIMEOUT || status == IptvStreamHealthStatus.UNREACHABLE
}

interface IptvStreamProber {
    fun probe(url: String, headers: Map<String, String>, timeoutMs: Long): IptvStreamProbeResult
}

/**
 * Lightweight, non-blocking-bounded OkHttp stream prober.
 * Attempts HEAD first; falls back to a 1 KB Range GET when a server rejects HEAD (403/405/501).
 */
class OkHttpIptvStreamProber(
    private val baseClient: OkHttpClient = com.prismplay.streaming.StreamingHttpClientFactory.baseClient
) : IptvStreamProber {

    override fun probe(
        url: String,
        headers: Map<String, String>,
        timeoutMs: Long
    ): IptvStreamProbeResult {
        val cleanUrl = url.trim()
        if (!IptvM3uParser.isSafeHttpUrl(cleanUrl)) {
            return IptvStreamProbeResult(
                status = IptvStreamHealthStatus.INVALID_URL,
                reason = "Unsupported or invalid stream URL"
            )
        }

        val boundedTimeoutMs = timeoutMs.coerceIn(1_000L, 15_000L)
        val client = baseClient.newBuilder()
            .connectTimeout(boundedTimeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(boundedTimeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(boundedTimeoutMs + 1_500L, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        val startMs = System.currentTimeMillis()
        val headResult = executeProbeCall(client, cleanUrl, headers, useRangeGet = false, startMs = startMs)
        if (headResult.isAlive) return headResult

        // Many IPTV servers reject HEAD with 403/405/501 while serving GET normally.
        if (headResult.status == IptvStreamHealthStatus.HTTP_ERROR && headResult.httpCode in setOf(400, 403, 405, 501)) {
            return executeProbeCall(client, cleanUrl, headers, useRangeGet = true, startMs = startMs)
        }
        return headResult
    }

    private fun executeProbeCall(
        client: OkHttpClient,
        url: String,
        headers: Map<String, String>,
        useRangeGet: Boolean,
        startMs: Long
    ): IptvStreamProbeResult {
        val reqBuilder = try {
            Request.Builder().url(url)
        } catch (_: IllegalArgumentException) {
            return IptvStreamProbeResult(
                status = IptvStreamHealthStatus.INVALID_URL,
                reason = "Malformed stream URL"
            )
        }

        var hasUserAgent = false
        headers.forEach { (k, v) ->
            val key = k.trim()
            val value = v.trim()
            if (
                key.isNotEmpty() &&
                value.isNotEmpty() &&
                !key.contains('\n') && !key.contains('\r') &&
                !value.contains('\n') && !value.contains('\r')
            ) {
                if (key.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
                reqBuilder.header(key, value)
            }
        }
        if (!hasUserAgent) {
            reqBuilder.header("User-Agent", "PrismPlay/${com.prismplay.BuildConfig.VERSION_NAME} (Android IPTV)")
        }

        if (useRangeGet) {
            reqBuilder.get()
            reqBuilder.header("Range", "bytes=0-1023")
        } else {
            reqBuilder.head()
        }

        val call = client.newCall(reqBuilder.build())
        return try {
            call.execute().use { response ->
                val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
                val code = response.code
                if (code in 200..399) {
                    if (useRangeGet) {
                        // Touching only the first byte confirms stream readability without buffering.
                        response.body?.byteStream()?.let { stream ->
                            stream.read()
                        }
                        call.cancel()
                    }
                    IptvStreamProbeResult(
                        status = IptvStreamHealthStatus.ALIVE,
                        httpCode = code,
                        latencyMs = latency
                    )
                } else {
                    IptvStreamProbeResult(
                        status = IptvStreamHealthStatus.HTTP_ERROR,
                        httpCode = code,
                        reason = "HTTP $code",
                        latencyMs = latency
                    )
                }
            }
        } catch (_: SocketTimeoutException) {
            IptvStreamProbeResult(
                status = IptvStreamHealthStatus.TIMEOUT,
                reason = "Connection timed out",
                latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            )
        } catch (e: InterruptedIOException) {
            IptvStreamProbeResult(
                status = IptvStreamHealthStatus.TIMEOUT,
                reason = e.message?.takeIf { it.isNotBlank() } ?: "Request timed out",
                latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            )
        } catch (_: UnknownHostException) {
            IptvStreamProbeResult(
                status = IptvStreamHealthStatus.UNREACHABLE,
                reason = "Host not found",
                latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            )
        } catch (e: IOException) {
            IptvStreamProbeResult(
                status = IptvStreamHealthStatus.UNREACHABLE,
                reason = e.message?.takeIf { it.isNotBlank() } ?: "Unable to connect",
                latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            )
        } catch (_: IllegalArgumentException) {
            IptvStreamProbeResult(
                status = IptvStreamHealthStatus.INVALID_URL,
                reason = "Malformed stream URL"
            )
        }
    }
}

data class IptvEjectedStreamRecord(
    val channelId: Long,
    val playlistId: Long,
    val playlistName: String,
    val channelName: String,
    val streamUrl: String,
    val reason: String,
    val status: IptvStreamHealthStatus
)

data class IptvScanProgress(
    val phase: String,
    val scanned: Int,
    val total: Int,
    val aliveCount: Int,
    val ejectedCount: Int,
    val currentItem: String = ""
)

data class IptvScanReport(
    val scopeLabel: String,
    val scannedCount: Int,
    val aliveCount: Int,
    val ejectedStreams: List<IptvEjectedStreamRecord> = emptyList(),
    val failedPlaylistNames: List<String> = emptyList(),
    val skippedCount: Int = 0,
    val autoEjected: Boolean = true,
    val wasCancelled: Boolean = false,
    val completedAtMs: Long = System.currentTimeMillis()
) {
    val ejectedCount: Int get() = ejectedStreams.size
    val hasIssues: Boolean get() = ejectedStreams.isNotEmpty() || failedPlaylistNames.isNotEmpty()

    fun summaryMessage(): String {
        val parts = mutableListOf<String>()
        if (wasCancelled) {
            parts.add("Scan stopped ($aliveCount alive / $scannedCount checked)")
        } else {
            parts.add("Verified $aliveCount/$scannedCount streams")
        }
        if (ejectedCount > 0) {
            parts.add(if (autoEjected) "$ejectedCount quarantined" else "$ejectedCount unresponsive")
        }
        if (failedPlaylistNames.isNotEmpty()) {
            val preview = failedPlaylistNames.take(2).joinToString(", ")
            val extra = if (failedPlaylistNames.size > 2) " +${failedPlaylistNames.size - 2}" else ""
            parts.add("${failedPlaylistNames.size} source(s) unreachable ($preview$extra)")
        }
        return parts.joinToString(" • ")
    }
}

/**
 * Fault-tolerant concurrent stream scanner with a per-host circuit breaker.
 * One unresponsive stream or dead host never blocks or stops verification of remaining streams.
 */
class IptvPlaylistScanEngine(
    private val prober: IptvStreamProber,
    private val hostFailureThreshold: Int = DEFAULT_HOST_FAILURE_THRESHOLD
) {
    companion object {
        const val DEFAULT_HOST_FAILURE_THRESHOLD = 3
        const val DEFAULT_TIMEOUT_MS = 4_500L
        const val DEFAULT_CONCURRENCY = 8

        internal fun extractNormalizedHostKey(url: String): String? {
            return try {
                val uri = URI(url.trim())
                val host = uri.host?.lowercase(Locale.US)?.takeIf { it.isNotBlank() } ?: return null
                val port = if (uri.port > 0) ":${uri.port}" else ""
                "$host$port"
            } catch (_: Exception) {
                null
            }
        }
    }

    data class ScanOutcome(
        val scannedCount: Int,
        val aliveCount: Int,
        val ejectedStreams: List<IptvEjectedStreamRecord>,
        val wasCancelled: Boolean
    )

    suspend fun scanChannels(
        channels: List<IptvChannelEntity>,
        playlistNames: Map<Long, String>,
        headersForChannel: (IptvChannelEntity) -> Map<String, String>,
        timeoutMs: Long = DEFAULT_TIMEOUT_MS,
        maxConcurrency: Int = DEFAULT_CONCURRENCY,
        onProgress: ((IptvScanProgress) -> Unit)? = null
    ): ScanOutcome {
        if (channels.isEmpty()) {
            return ScanOutcome(scannedCount = 0, aliveCount = 0, ejectedStreams = emptyList(), wasCancelled = false)
        }

        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 16))
        val scannedCounter = AtomicInteger(0)
        val aliveCounter = AtomicInteger(0)
        val ejectedCounter = AtomicInteger(0)
        val total = channels.size

        // Per-host circuit breaker state: trips only on consecutive connection/timeout failures,
        // never on single-channel HTTP 404/410 responses from an otherwise healthy host.
        val hostFailures = ConcurrentHashMap<String, AtomicInteger>()
        val hostHealthy = ConcurrentHashMap.newKeySet<String>()
        val trippedHosts = ConcurrentHashMap.newKeySet<String>()

        val results = supervisorScope {
            channels.map { channel ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val hostKey = extractNormalizedHostKey(channel.streamUrl)
                        val probeResult = if (hostKey != null && trippedHosts.contains(hostKey)) {
                            IptvStreamProbeResult(
                                status = IptvStreamHealthStatus.UNREACHABLE,
                                reason = "Host unreachable ($hostKey skipped)"
                            )
                        } else {
                            try {
                                prober.probe(
                                    url = channel.streamUrl,
                                    headers = headersForChannel(channel),
                                    timeoutMs = timeoutMs
                                )
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                IptvStreamProbeResult(
                                    status = IptvStreamHealthStatus.UNREACHABLE,
                                    reason = e.message?.takeIf { it.isNotBlank() } ?: "Probe error"
                                )
                            }
                        }

                        if (hostKey != null) {
                            if (probeResult.isAlive) {
                                hostHealthy.add(hostKey)
                                hostFailures.remove(hostKey)
                            } else if (probeResult.isConnectionFailure && !hostHealthy.contains(hostKey)) {
                                val count = hostFailures.computeIfAbsent(hostKey) { AtomicInteger(0) }.incrementAndGet()
                                if (count >= hostFailureThreshold) {
                                    trippedHosts.add(hostKey)
                                }
                            }
                        }

                        val ejectedRecord = if (probeResult.isAlive) {
                            aliveCounter.incrementAndGet()
                            null
                        } else {
                            ejectedCounter.incrementAndGet()
                            IptvEjectedStreamRecord(
                                channelId = channel.id,
                                playlistId = channel.playlistId,
                                playlistName = playlistNames[channel.playlistId] ?: "Playlist #${channel.playlistId}",
                                channelName = channel.name,
                                streamUrl = channel.streamUrl,
                                reason = probeResult.reason ?: probeResult.status.name,
                                status = probeResult.status
                            )
                        }

                        val done = scannedCounter.incrementAndGet()
                        onProgress?.invoke(
                            IptvScanProgress(
                                phase = "Verifying streams",
                                scanned = done,
                                total = total,
                                aliveCount = aliveCounter.get(),
                                ejectedCount = ejectedCounter.get(),
                                currentItem = channel.name
                            )
                        )
                        ejectedRecord
                    }
                }
            }.awaitAll()
        }

        val ejected = results.filterNotNull()
        return ScanOutcome(
            scannedCount = scannedCounter.get(),
            aliveCount = aliveCounter.get(),
            ejectedStreams = ejected,
            wasCancelled = false
        )
    }
}
