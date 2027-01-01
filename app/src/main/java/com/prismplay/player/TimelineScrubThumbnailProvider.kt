package com.prismplay.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import com.prismplay.BuildConfig
import com.prismplay.ui.components.VideoThumbnailLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * High-performance timeline scrub thumbnail extraction provider.
 * Extracts aspect-scaled keyframes (~200x112 RGB_565) using a single-threaded IO lane
 * and quantized LRU caching, with strict network timeouts and circuit breakers.
 */
object TimelineScrubThumbnailProvider {

    private val maxMemoryBytes = (Runtime.getRuntime().maxMemory() * 0.05).toInt().coerceIn(4 * 1024 * 1024, 12 * 1024 * 1024)
    private val cache = object : LruCache<String, Bitmap>(maxMemoryBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.byteCount
        }
    }

    private val failureCounts = ConcurrentHashMap<String, Int>()
    private const val MAX_CONSECUTIVE_FAILURES = 3

    private val extractionDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(extractionDispatcher + SupervisorJob())

    private var activeRetriever: MediaMetadataRetriever? = null
    private var activeRetrieverUri: String = ""
    private var activeRetrieverDurationMs: Long = 0L
    private var idleReleaseJob: Job? = null

    data class ScrubEligibility(
        val isEligible: Boolean,
        val reason: String = ""
    )

    fun evaluateEligibility(
        uriString: String,
        isStream: Boolean,
        isLiveStream: Boolean,
        isSeekable: Boolean,
        hasVideoTrack: Boolean,
        isAudioOnly: Boolean,
        durationMs: Long,
        drmStatus: String
    ): ScrubEligibility {
        if (uriString.isBlank()) return ScrubEligibility(false, "Blank URI")
        if (durationMs <= 0L) return ScrubEligibility(false, "Zero duration")
        if (isLiveStream) return ScrubEligibility(false, "Live stream")
        if (!isSeekable) return ScrubEligibility(false, "Not seekable")
        if (!hasVideoTrack || isAudioOnly) return ScrubEligibility(false, "Audio-only or no video")
        if (drmStatus.isNotBlank() && drmStatus != "None" && drmStatus != "N/A") {
            return ScrubEligibility(false, "DRM protected")
        }

        val lower = uriString.lowercase(java.util.Locale.US).substringBefore('?').substringBefore('#')
        val isHttp = lower.startsWith("http://") || lower.startsWith("https://")
        if (isHttp) {
            val isSupportedExt = lower.endsWith(".mp4") ||
                lower.endsWith(".m4v") ||
                lower.endsWith(".mov") ||
                lower.endsWith(".mkv") ||
                lower.endsWith(".webm") ||
                lower.endsWith(".ts")
            if (!isSupportedExt && !lower.contains("/mp4") && !lower.contains("/video")) {
                return ScrubEligibility(false, "Unsupported remote stream container")
            }
        }
        return ScrubEligibility(true, "Eligible")
    }

    fun quantizeTimestamp(positionMs: Long, durationMs: Long): Long {
        if (durationMs <= 0L) return positionMs
        val bucketMs = when {
            durationMs <= 120_000L -> 1_000L      // <= 2 min -> 1s buckets
            durationMs <= 900_000L -> 2_000L      // <= 15 min -> 2s buckets
            durationMs <= 3_600_000L -> 5_000L    // <= 60 min -> 5s buckets
            else -> (durationMs / 180L).coerceIn(5_000L, 15_000L)
        }
        return (positionMs / bucketMs) * bucketMs
    }

    suspend fun extractScrubThumbnail(
        context: Context,
        uriString: String,
        positionMs: Long,
        durationMs: Long,
        headers: Map<String, String> = emptyMap()
    ): Bitmap? {
        if (uriString.isBlank()) return null
        val quantizedMs = quantizeTimestamp(positionMs, durationMs)
        val cacheKey = "$uriString|$quantizedMs"

        cache.get(cacheKey)?.let { return it }

        val failCount = failureCounts[uriString] ?: 0
        if (failCount >= MAX_CONSECUTIVE_FAILURES) return null

        val isRemote = uriString.startsWith("http://", ignoreCase = true) ||
            uriString.startsWith("https://", ignoreCase = true)

        return withContext(extractionDispatcher) {
            // Timeout: 1.5s for local files, 2.5s for remote streams
            withTimeoutOrNull(if (isRemote) 2500L else 1500L) {
                try {
                    val retriever = getOrCreateRetriever(context, uriString, headers) ?: return@withTimeoutOrNull null
                    val effectiveDurationMs = if (activeRetrieverDurationMs > 0L) activeRetrieverDurationMs else durationMs
                    val timeUs = VideoThumbnailLoader.clampFrameTimeUs(quantizedMs * 1000L, effectiveDurationMs)
                    val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            200,
                            112
                        )
                    } else {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }

                    val finalBmp = bmp?.let {
                        val rgb565 = it.copy(Bitmap.Config.RGB_565, false)
                        if (rgb565 != it) it.recycle()
                        rgb565
                    }

                    if (finalBmp != null) {
                        failureCounts.remove(uriString)
                        cache.put(cacheKey, finalBmp)
                        scheduleIdleRelease()
                        finalBmp
                    } else {
                        incrementFailure(uriString)
                        null
                    }
                } catch (_: Throwable) {
                    incrementFailure(uriString)
                    null
                }
            }
        }
    }

    @Synchronized
    private fun getOrCreateRetriever(
        context: Context,
        uriString: String,
        headers: Map<String, String>
    ): MediaMetadataRetriever? {
        idleReleaseJob?.cancel()
        if (activeRetriever != null && activeRetrieverUri == uriString) {
            return activeRetriever
        }

        releaseActiveRetriever()

        var retriever = MediaMetadataRetriever()
        try {
            val parsed = Uri.parse(uriString)
            val isRemote = uriString.startsWith("http://", ignoreCase = true) ||
                uriString.startsWith("https://", ignoreCase = true)

            if (isRemote) {
                val fullHeaders = HashMap<String, String>().apply {
                    put("User-Agent", "PrismPlay/${BuildConfig.VERSION_NAME} (Android)")
                    putAll(headers)
                }
                retriever.setDataSource(uriString, fullHeaders)
            } else if (parsed.scheme == "file") {
                retriever.setDataSource(parsed.path ?: uriString)
            } else if (uriString.startsWith("/")) {
                retriever.setDataSource(uriString)
            } else {
                val attachedPrimary = try {
                    retriever.setDataSource(context, parsed)
                    true
                } catch (_: Throwable) {
                    false
                }
                if (!attachedPrimary) {
                    try { retriever.release() } catch (_: Throwable) {}
                    if (parsed.scheme != "content") {
                        failureCounts[uriString] = MAX_CONSECUTIVE_FAILURES
                        return null
                    }
                    retriever = MediaMetadataRetriever()
                    val attachedFallback = context.contentResolver.openFileDescriptor(parsed, "r")?.use { pfd ->
                        if (pfd.statSize == 0L) return@use false
                        retriever.setDataSource(pfd.fileDescriptor)
                        true
                    } ?: false
                    if (!attachedFallback) {
                        try { retriever.release() } catch (_: Throwable) {}
                        failureCounts[uriString] = MAX_CONSECUTIVE_FAILURES
                        return null
                    }
                }
            }

            val videoInfo = VideoThumbnailLoader.inspectVideoTrack(retriever)
            if (videoInfo == null) {
                try { retriever.release() } catch (_: Throwable) {}
                failureCounts[uriString] = MAX_CONSECUTIVE_FAILURES
                return null
            }

            activeRetriever = retriever
            activeRetrieverUri = uriString
            activeRetrieverDurationMs = videoInfo.durationMs
            return retriever
        } catch (_: Throwable) {
            try { retriever.release() } catch (_: Throwable) {}
            failureCounts[uriString] = MAX_CONSECUTIVE_FAILURES
            return null
        }
    }

    @Synchronized
    fun releaseActiveRetriever() {
        idleReleaseJob?.cancel()
        try {
            activeRetriever?.release()
        } catch (_: Throwable) {
        }
        activeRetriever = null
        activeRetrieverUri = ""
        activeRetrieverDurationMs = 0L
    }

    private fun scheduleIdleRelease() {
        idleReleaseJob?.cancel()
        idleReleaseJob = scope.launch {
            delay(3_000L)
            releaseActiveRetriever()
        }
    }

    private fun incrementFailure(uriString: String) {
        val current = failureCounts[uriString] ?: 0
        failureCounts[uriString] = current + 1
    }

    fun clearCache() {
        cache.evictAll()
        failureCounts.clear()
        releaseActiveRetriever()
    }

    fun trimCache(aggressive: Boolean) {
        if (aggressive) {
            clearCache()
        } else {
            cache.trimToSize(maxMemoryBytes / 2)
        }
    }
}
