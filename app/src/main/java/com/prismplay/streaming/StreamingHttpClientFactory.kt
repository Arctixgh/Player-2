package com.prismplay.streaming

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.prismplay.BuildConfig
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Shared OkHttp networking layer for both URL resolution probes and Media3/ExoPlayer streaming.
 *
 * Key properties:
 * - Reuses a single HTTP/2 connection pool across manifest, segment, and probe calls.
 * - Maintains domain/path-scoped session cookies for redirects and CDN session handshakes.
 * - Prevents leaking sensitive `Authorization` / explicit `Cookie` headers to unrelated third-party hosts
 *   when following cross-host redirects or loading segments from a different host.
 */
object StreamingHttpClientFactory {

    val DEFAULT_USER_AGENT: String =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36 PrismPlay/${BuildConfig.VERSION_NAME}"

    private val SENSITIVE_CROSS_HOST_HEADERS = setOf(
        "authorization",
        "proxy-authorization",
        "cookie"
    )

    private val sharedConnectionPool = ConnectionPool(8, 5, TimeUnit.MINUTES)

    val sessionCookieJar: InMemorySessionCookieJar = InMemorySessionCookieJar()

    /**
     * Base shared OkHttpClient (do not duplicate pools; use [newBuilder] for per-session customization).
     */
    val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .cookieJar(sessionCookieJar)
            .connectTimeout(18, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(18, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /**
     * Client used by [UniversalStreamResolver] with manual redirect following so redirect chains,
     * loop detection, relative `Location` resolution, and cross-host header scrubbing are strictly enforced.
     */
    val manualRedirectProbeClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Builds a Media3 [OkHttpDataSource.Factory] backed by the shared [baseClient], preserving
     * `User-Agent`, `Referer`, `Origin`, and custom headers while restricting sensitive `Authorization`
     * and `Cookie` headers strictly to the origin host (or its same registrable site).
     */
    @OptIn(UnstableApi::class)
    fun createMedia3DataSourceFactory(
        originUrl: String,
        customHeaders: Map<String, String> = emptyMap(),
        connectTimeoutMs: Long = 18_000L,
        readTimeoutMs: Long = 25_000L
    ): HttpDataSource.Factory {
        val originHost = originUrl.toHttpUrlOrNull()?.host?.lowercase(Locale.US)
        val userAgent = customHeaders.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value?.trim()?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_USER_AGENT

        val nonSensitiveHeaders = LinkedHashMap<String, String>()
        val sensitiveHeaders = LinkedHashMap<String, String>()
        customHeaders.forEach { (rawKey, rawVal) ->
            val key = rawKey.trim()
            val value = rawVal.trim()
            if (key.isEmpty() || value.isEmpty() || key.equals("User-Agent", ignoreCase = true)) {
                return@forEach
            }
            if (key.lowercase(Locale.US) in SENSITIVE_CROSS_HOST_HEADERS) {
                sensitiveHeaders[key] = value
            } else {
                nonSensitiveHeaders[key] = value
            }
        }

        val sessionClient = baseClient.newBuilder()
            .connectTimeout(connectTimeoutMs.coerceIn(5_000L, 60_000L), TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs.coerceIn(5_000L, 90_000L), TimeUnit.MILLISECONDS)
            .addNetworkInterceptor(
                HostScopedSensitiveHeaderInterceptor(
                    allowedOriginHost = originHost,
                    sensitiveHeaders = sensitiveHeaders
                )
            )
            .build()

        val factory = OkHttpDataSource.Factory(sessionClient)
            .setUserAgent(userAgent)

        if (nonSensitiveHeaders.isNotEmpty()) {
            factory.setDefaultRequestProperties(nonSensitiveHeaders)
        }
        return factory
    }

    /**
     * Checks whether [targetHost] is the same host or shares the same registrable parent domain as [originHost]
     * (so CDN subdomains like `cdn.example.com` and `auth.example.com` can share auth safely, while an
     * unrelated redirect target like `other-cdn.net` never receives leaked credentials).
     */
    fun isSameOriginOrSite(originHost: String?, targetHost: String?): Boolean {
        val a = originHost?.trim()?.lowercase(Locale.US)?.trimEnd('.') ?: return false
        val b = targetHost?.trim()?.lowercase(Locale.US)?.trimEnd('.') ?: return false
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        // Never treat raw IP addresses or localhost as sharing a parent suffix
        if (a.all { it.isDigit() || it == '.' || it == ':' } || b.all { it.isDigit() || it == '.' || it == ':' }) {
            return false
        }
        val aParts = a.split('.')
        val bParts = b.split('.')
        if (aParts.size < 2 || bParts.size < 2) return false
        val aSite = "${aParts[aParts.size - 2]}.${aParts[aParts.size - 1]}"
        val bSite = "${bParts[bParts.size - 2]}.${bParts[bParts.size - 1]}"
        // Guard against two-part public suffixes like co.uk / com.au / workers.dev / github.io
        val multiPartPublicSuffixes = setOf("co.uk", "com.au", "co.in", "org.uk", "workers.dev", "pages.dev", "github.io")
        if (aSite in multiPartPublicSuffixes) {
            if (aParts.size < 3 || bParts.size < 3) return false
            val aSite3 = "${aParts[aParts.size - 3]}.$aSite"
            val bSite3 = "${bParts[bParts.size - 3]}.$bSite"
            return aSite3 == bSite3
        }
        return aSite == bSite
    }

    /**
     * Filters [headers] for a specific request host so sensitive credentials are never sent to unrelated hosts.
     */
    fun filterHeadersForHost(
        headers: Map<String, String>,
        originHost: String?,
        targetHost: String?
    ): Map<String, String> {
        if (headers.isEmpty()) return emptyMap()
        val allowSensitive = originHost == null || isSameOriginOrSite(originHost, targetHost)
        val filtered = LinkedHashMap<String, String>()
        headers.forEach { (k, v) ->
            val key = k.trim()
            val value = v.trim()
            if (key.isEmpty() || value.isEmpty()) return@forEach
            val isSensitive = key.lowercase(Locale.US) in SENSITIVE_CROSS_HOST_HEADERS
            if (!isSensitive || allowSensitive) {
                filtered[key] = value
            }
        }
        return filtered
    }

    /**
     * Parses multi-line `Header-Name: Value` user input into a clean header map.
     */
    fun parseCustomHeaderLines(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || !trimmed.contains(':')) return@forEach
            val key = trimmed.substringBefore(':').trim()
            val value = trimmed.substringAfter(':').trim()
            if (key.isNotEmpty() && value.isNotEmpty() && !key.any { it.isWhitespace() || it.isISOControl() }) {
                out[key] = value
            }
        }
        return out
    }
}

/**
 * Network interceptor that attaches explicit sensitive headers (`Authorization`, `Cookie`) ONLY when
 * the request target matches the allowed origin host/site, and strips them if an upstream redirect
 * transitions to an unrelated host.
 */
internal class HostScopedSensitiveHeaderInterceptor(
    private val allowedOriginHost: String?,
    private val sensitiveHeaders: Map<String, String>
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (sensitiveHeaders.isEmpty()) {
            return chain.proceed(request)
        }
        val targetHost = request.url.host
        val allowed = StreamingHttpClientFactory.isSameOriginOrSite(allowedOriginHost, targetHost)
        val builder = request.newBuilder()
        if (allowed) {
            sensitiveHeaders.forEach { (k, v) ->
                if (request.header(k) == null) {
                    builder.header(k, v)
                }
            }
        } else {
            sensitiveHeaders.keys.forEach { k ->
                builder.removeHeader(k)
            }
        }
        return chain.proceed(builder.build())
    }
}

/**
 * Thread-safe in-memory [CookieJar] preserving session cookies per domain/path without persisting
 * credentials to disk or logging cookie values.
 */
class InMemorySessionCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val key = url.host.lowercase(Locale.US)
        val bucket = store.computeIfAbsent(key) { mutableListOf() }
        synchronized(bucket) {
            val now = System.currentTimeMillis()
            bucket.removeAll { it.expiresAt < now }
            for (cookie in cookies) {
                bucket.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
                if (cookie.expiresAt >= now) {
                    bucket.add(cookie)
                }
            }
            // Cap stored cookies per host to prevent unbounded memory growth
            while (bucket.size > 40) {
                bucket.removeAt(0)
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val matched = mutableListOf<Cookie>()
        for ((_, bucket) in store) {
            synchronized(bucket) {
                bucket.removeAll { it.expiresAt < now }
                for (cookie in bucket) {
                    if (cookie.matches(url)) {
                        matched.add(cookie)
                    }
                }
            }
        }
        return matched
    }

    fun clear() {
        store.clear()
    }
}
