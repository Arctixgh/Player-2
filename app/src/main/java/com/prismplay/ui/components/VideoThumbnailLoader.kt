package com.prismplay.ui.components

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import com.prismplay.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object VideoThumbnailLoader {
    internal data class RetrieverVideoInfo(
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val mimeType: String
    )

    private val maxMemoryBytes = (Runtime.getRuntime().maxMemory() * 0.12).toInt().coerceIn(8 * 1024 * 1024, 32 * 1024 * 1024)
    private val cache = object : LruCache<String, Bitmap>(maxMemoryBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.byteCount
        }
    }
    private val failedTimestamps = ConcurrentHashMap<String, Long>()
    private val inFlightLoads = ConcurrentHashMap<String, Deferred<Bitmap?>>()
    private const val FAILURE_RETRY_COOLDOWN_MS = 60_000L
    private const val EOF_SAFETY_MARGIN_MS = 250L

    @OptIn(ExperimentalCoroutinesApi::class)
    private val thumbDispatcher = Dispatchers.IO.limitedParallelism(3)
    private val loaderScope = CoroutineScope(SupervisorJob() + thumbDispatcher)

    private val unsupportedRemoteExtensions = arrayOf(
        ".m3u8", ".mpd", ".m4s", ".mp4s", ".cmfv", ".ts", ".m2ts", ".mts",
        ".mp3", ".aac", ".m4a", ".ogg", ".opus", ".flac", ".wav", ".wma"
    )

    private val unsupportedRemotePathSegments = arrayOf("/live/", "/hls/", "/dash/")

    fun getCached(uri: String, isAudio: Boolean): Bitmap? {
        if (uri.isBlank()) return null
        return cache.get("$uri|$isAudio")
    }

    fun clearFailures() {
        failedTimestamps.clear()
    }

    fun trimCache(aggressive: Boolean) {
        if (aggressive) {
            cache.evictAll()
            failedTimestamps.clear()
        } else {
            cache.trimToSize(maxMemoryBytes / 2)
        }
    }

    /**
     * Checks whether a remote URL is a playlist, live stream, fragmented segment, or audio file
     * where MediaMetadataRetriever frame decoding routinely fails with NULL videoFrame pointers.
     */
    internal fun shouldSkipRemoteThumbnailExtraction(url: String): Boolean {
        val clean = url.trim().lowercase(Locale.US).substringBefore('?').substringBefore('#')
        if (clean.isEmpty()) return true
        if (unsupportedRemoteExtensions.any { clean.endsWith(it) }) return true
        if (unsupportedRemotePathSegments.any { clean.contains(it) }) return true
        return false
    }

    /**
     * Selects a single conservative frame timestamp guaranteed to stay within [0, durationMs - margin].
     */
    internal fun resolveSafeFrameTimeUs(durationMs: Long): Long {
        if (durationMs <= 2_000L) return 0L
        val targetMs = (durationMs / 4L).coerceIn(500L, 4_500L)
        return clampFrameTimeUs(targetMs * 1_000L, durationMs)
    }

    /**
     * Clamps any requested timestamp (in microseconds) to stay safely inside media duration.
     */
    internal fun clampFrameTimeUs(requestedTimeUs: Long, durationMs: Long): Long {
        val nonNegative = requestedTimeUs.coerceAtLeast(0L)
        if (durationMs <= 0L) return nonNegative
        val maxSafeMs = (durationMs - EOF_SAFETY_MARGIN_MS).coerceAtLeast(0L)
        return nonNegative.coerceAtMost(maxSafeMs * 1_000L)
    }

    /**
     * Validates that the attached MediaMetadataRetriever actually exposes a decodable video track
     * with positive dimensions before invoking native getFrameAtTime/getScaledFrameAtTime.
     */
    internal fun inspectVideoTrack(retriever: MediaMetadataRetriever): RetrieverVideoInfo? {
        return try {
            val hasVideoMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
            if (hasVideoMeta.equals("no", ignoreCase = true)) return null

            val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
            if (mimeType.startsWith("audio/", ignoreCase = true)) return null

            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L

            val isConfirmedVideo = hasVideoMeta.equals("yes", ignoreCase = true) ||
                mimeType.startsWith("video/", ignoreCase = true)

            if (!isConfirmedVideo || width <= 0 || height <= 0) {
                return null
            }

            RetrieverVideoInfo(
                width = width,
                height = height,
                durationMs = durationMs.coerceAtLeast(0L),
                mimeType = mimeType
            )
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun loadThumbnail(
        context: Context,
        uriString: String,
        isStream: Boolean,
        isAudio: Boolean,
        albumId: Long = 0L,
        headers: Map<String, String> = emptyMap()
    ): Bitmap? {
        if (uriString.isBlank()) return null
        val key = "$uriString|$isAudio"
        cache.get(key)?.let { return it }

        val lastFailedAt = failedTimestamps[key]
        if (lastFailedAt != null && (System.currentTimeMillis() - lastFailedAt) < FAILURE_RETRY_COOLDOWN_MS) {
            return null
        }

        val isRemote = isStream ||
            uriString.startsWith("http://", ignoreCase = true) ||
            uriString.startsWith("https://", ignoreCase = true)

        if (isRemote && (isAudio || shouldSkipRemoteThumbnailExtraction(uriString))) {
            failedTimestamps[key] = System.currentTimeMillis()
            return null
        }

        val appContext = context.applicationContext ?: context
        val deferred = inFlightLoads.computeIfAbsent(key) {
            loaderScope.async {
                try {
                    val result = withTimeoutOrNull(if (isRemote) 4500L else 5500L) {
                        try {
                            val bmp = when {
                                isAudio -> extractLocalAudioArt(appContext, uriString, albumId)
                                isRemote -> extractRemoteVideoFrame(uriString, headers)
                                else -> extractLocalVideoFrame(appContext, uriString)
                            }
                            bmp?.let { scaleDownIfNeeded(it, 480, 270) }
                        } catch (_: Throwable) {
                            null
                        }
                    }

                    if (result != null) {
                        failedTimestamps.remove(key)
                        cache.put(key, result)
                    } else {
                        failedTimestamps[key] = System.currentTimeMillis()
                    }
                    result
                } finally {
                    inFlightLoads.remove(key)
                }
            }
        }

        return deferred.await()
    }

    private fun extractLocalAudioArt(
        context: Context,
        uriString: String,
        albumIdHint: Long
    ): Bitmap? {
        val parsed = Uri.parse(uriString)

        // 1. Android 10+ ContentResolver.loadThumbnail supports audio album & embedded art directly
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && parsed.scheme == "content") {
            try {
                context.contentResolver.loadThumbnail(parsed, Size(480, 270), null)?.let {
                    return it
                }
            } catch (_: Throwable) {
            }
        }

        // 2. Embedded picture via MediaMetadataRetriever (direct + fresh ParcelFileDescriptor fallback)
        extractEmbeddedAudioPicture(context, uriString, parsed)?.let { return it }

        // 3. Album Art URI lookup via MediaStore Album ID
        val resolvedAlbumId = if (albumIdHint > 0L) albumIdHint else queryAudioAlbumId(context, parsed)
        if (resolvedAlbumId > 0L) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val albumContentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI,
                        resolvedAlbumId
                    )
                    context.contentResolver.loadThumbnail(albumContentUri, Size(480, 270), null)?.let {
                        return it
                    }
                } catch (_: Throwable) {
                }
            }
            try {
                val legacyAlbumArtUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    resolvedAlbumId
                )
                context.contentResolver.openInputStream(legacyAlbumArtUri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.let { return it }
                }
            } catch (_: Throwable) {
            }
        }

        return null
    }

    private fun extractEmbeddedAudioPicture(
        context: Context,
        uriString: String,
        parsed: Uri
    ): Bitmap? {
        val primary = MediaMetadataRetriever()
        val attachedPrimary = try {
            setLocalDataSource(primary, context, uriString, parsed)
            true
        } catch (_: Throwable) {
            false
        }

        if (attachedPrimary) {
            return try {
                val bytes = primary.embeddedPicture ?: return null
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (_: Throwable) {
                null
            } finally {
                safeRelease(primary)
            }
        }

        safeRelease(primary)
        if (parsed.scheme != "content") return null

        val fallback = MediaMetadataRetriever()
        return try {
            val bytes = context.contentResolver.openFileDescriptor(parsed, "r")?.use { pfd ->
                if (pfd.statSize == 0L) return null
                fallback.setDataSource(pfd.fileDescriptor)
                fallback.embeddedPicture
            } ?: return null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Throwable) {
            null
        } finally {
            safeRelease(fallback)
        }
    }

    private fun queryAudioAlbumId(context: Context, uri: Uri): Long {
        if (uri.scheme != "content" || uri.authority?.contains("media") != true) return 0L
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Audio.Media.ALBUM_ID),
                null,
                null,
                null
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getLong(idx) else 0L
            } ?: 0L
        } catch (_: Throwable) {
            0L
        }
    }

    private fun extractLocalVideoFrame(context: Context, uriString: String): Bitmap? {
        val parsed = Uri.parse(uriString)

        // 1. Try ContentResolver.loadThumbnail on Android 10+ for content:// URIs
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && parsed.scheme == "content") {
            try {
                context.contentResolver.loadThumbnail(parsed, Size(480, 270), null)?.let {
                    return it
                }
            } catch (_: Throwable) {
                // Fall back to MediaMetadataRetriever below
            }
        }

        // 2. Validated extraction via MediaMetadataRetriever
        extractVideoFrameWithRetriever(context, uriString, parsed)?.let { return it }

        // 3. Legacy MediaStore fallback for content://media URIs
        if (parsed.scheme == "content" && parsed.authority?.contains("media") == true) {
            try {
                val id = ContentUris.parseId(parsed)
                @Suppress("DEPRECATION")
                return MediaStore.Video.Thumbnails.getThumbnail(
                    context.contentResolver,
                    id,
                    MediaStore.Video.Thumbnails.MINI_KIND,
                    null
                )
            } catch (_: Throwable) {
            }
        }

        return null
    }

    private fun extractVideoFrameWithRetriever(
        context: Context,
        uriString: String,
        parsed: Uri
    ): Bitmap? {
        val primary = MediaMetadataRetriever()
        val attachedPrimary = try {
            setLocalDataSource(primary, context, uriString, parsed)
            true
        } catch (_: Throwable) {
            false
        }

        if (attachedPrimary) {
            return try {
                val info = inspectVideoTrack(primary) ?: return null
                extractScaledFrame(primary, info)
            } catch (_: Throwable) {
                null
            } finally {
                safeRelease(primary)
            }
        }

        safeRelease(primary)

        // Only fall back to ParcelFileDescriptor when direct setDataSource failed to attach
        if (parsed.scheme != "content") return null

        val fallback = MediaMetadataRetriever()
        return try {
            context.contentResolver.openFileDescriptor(parsed, "r")?.use { pfd ->
                if (pfd.statSize == 0L) return null
                fallback.setDataSource(pfd.fileDescriptor)
                val info = inspectVideoTrack(fallback) ?: return null
                extractScaledFrame(fallback, info)
            }
        } catch (_: Throwable) {
            null
        } finally {
            safeRelease(fallback)
        }
    }

    private fun setLocalDataSource(
        retriever: MediaMetadataRetriever,
        context: Context,
        uriString: String,
        parsed: Uri
    ) {
        when {
            parsed.scheme == "file" -> retriever.setDataSource(parsed.path ?: uriString)
            uriString.startsWith("/") -> retriever.setDataSource(uriString)
            else -> retriever.setDataSource(context, parsed)
        }
    }

    private fun extractRemoteVideoFrame(
        url: String,
        customHeaders: Map<String, String>
    ): Bitmap? {
        if (shouldSkipRemoteThumbnailExtraction(url)) return null

        val headers = HashMap<String, String>(customHeaders.size + 1).apply {
            put("User-Agent", "PrismPlay/${BuildConfig.VERSION_NAME} (Android)")
            putAll(customHeaders)
        }

        return extractFromRemoteDataSource(url, headers)
    }

    private fun extractFromRemoteDataSource(
        url: String,
        headers: Map<String, String>
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(url, headers)
            val info = inspectVideoTrack(retriever) ?: return null
            extractScaledFrame(retriever, info)
        } catch (_: Throwable) {
            null
        } finally {
            safeRelease(retriever)
        }
    }

    /**
     * Extracts at most one primary safe keyframe, aborting immediately if the native decoder
     * returns NULL so we never burst repeated MediaMetadataRetrieverJNI NULL pointer errors.
     * Only probes a second mid-video keyframe when the first decoded bitmap was non-null but dark.
     */
    private fun extractScaledFrame(
        retriever: MediaMetadataRetriever,
        info: RetrieverVideoInfo
    ): Bitmap? {
        val primaryTimeUs = resolveSafeFrameTimeUs(info.durationMs)
        val firstBitmap = decodeFrameSafely(retriever, primaryTimeUs) ?: return null

        if (!isMostlyBlackFrame(firstBitmap)) {
            return firstBitmap
        }

        if (info.durationMs > 4_000L) {
            val midTimeUs = clampFrameTimeUs(
                (info.durationMs / 2L).coerceIn(1_000L, 12_000L) * 1_000L,
                info.durationMs
            )
            if (kotlin.math.abs(midTimeUs - primaryTimeUs) >= 1_000_000L) {
                val secondBitmap = decodeFrameSafely(retriever, midTimeUs)
                if (secondBitmap != null) {
                    if (!isMostlyBlackFrame(secondBitmap)) {
                        if (!firstBitmap.isRecycled) firstBitmap.recycle()
                        return secondBitmap
                    } else if (!secondBitmap.isRecycled) {
                        secondBitmap.recycle()
                    }
                }
            }
        }

        return firstBitmap
    }

    private fun decodeFrameSafely(
        retriever: MediaMetadataRetriever,
        timeUs: Long
    ): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    480,
                    270
                )
            } else {
                retriever.getFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun safeRelease(retriever: MediaMetadataRetriever) {
        try {
            retriever.release()
        } catch (_: Throwable) {
        }
    }

    private fun isMostlyBlackFrame(bitmap: Bitmap): Boolean {
        return try {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return true
            var totalLuma = 0.0
            var sampleCount = 0
            for (row in 1..4) {
                val y = (h * row) / 5
                for (col in 1..4) {
                    val x = (w * col) / 5
                    val pixel = bitmap.getPixel(x, y)
                    val r = (pixel shr 16) and 0xFF
                    val g = (pixel shr 8) and 0xFF
                    val b = pixel and 0xFF
                    totalLuma += 0.299 * r + 0.587 * g + 0.114 * b
                    sampleCount++
                }
            }
            sampleCount > 0 && (totalLuma / sampleCount) < 16.0
        } catch (_: Throwable) {
            false
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxWidth && h <= maxHeight) return bitmap
        val ratio = minOf(maxWidth.toFloat() / w.toFloat(), maxHeight.toFloat() / h.toFloat())
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        return try {
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } catch (_: Throwable) {
            bitmap
        }
    }

    fun putCached(uri: String, isAudio: Boolean, bitmap: Bitmap) {
        if (uri.isNotBlank()) {
            cache.put("$uri|$isAudio", bitmap)
        }
    }

    fun generateStreamFallbackThumbnail(title: String, protocol: String): Bitmap? {
        return try {
            val width = 480
            val height = 270
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bitmap)
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                isDither = true
            }

            val seed = resolveThumbnailSeed(title, protocol)
            val gradientStops = when (seed % 3) {
                0 -> intArrayOf(0xFF08192E.toInt(), 0xFF0E345A.toInt(), 0xFF050E1B.toInt())
                1 -> intArrayOf(0xFF141132.toInt(), 0xFF292266.toInt(), 0xFF0A081C.toInt())
                else -> intArrayOf(0xFF072227.toInt(), 0xFF0F4C54.toInt(), 0xFF041215.toInt())
            }
            paint.shader = android.graphics.LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                gradientStops,
                floatArrayOf(0f, 0.55f, 1f),
                android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.shader = null

            // Layered aurora wave bands
            for (layer in 0..2) {
                val baseY = height * (0.45f + layer * 0.14f)
                val wavePath = android.graphics.Path().apply {
                    moveTo(0f, height.toFloat())
                    lineTo(0f, baseY)
                    for (step in 0..16) {
                        val frac = step / 16f
                        val wx = width * frac
                        val wy = baseY + kotlin.math.sin((frac * Math.PI * 2.0 + layer * 0.85)).toFloat() * 22f
                        lineTo(wx, wy)
                    }
                    lineTo(width.toFloat(), height.toFloat())
                    close()
                }
                paint.color = if (layer % 2 == 0) 0x2200E5FF.toInt() else 0x207C5CFF.toInt()
                canvas.drawPath(wavePath, paint)
            }

            // Broadcast signal arcs around prism core diamond
            val cx = width * 0.56f
            val cy = height * 0.45f
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeCap = android.graphics.Paint.Cap.ROUND
            paint.strokeWidth = 3.5f
            floatArrayOf(38f, 64f, 90f).forEachIndexed { idx, radius ->
                paint.color = if (idx % 2 == 0) 0xCC00E5FF.toInt() else 0x997C5CFF.toInt()
                val oval = android.graphics.RectF(cx - radius, cy - radius, cx + radius, cy + radius)
                canvas.drawArc(oval, -52f, 104f, false, paint)
                canvas.drawArc(oval, 128f, 104f, false, paint)
            }

            // Central prism diamond
            paint.style = android.graphics.Paint.Style.FILL
            paint.shader = android.graphics.LinearGradient(
                cx - 24f, cy - 24f, cx + 24f, cy + 24f,
                0xFF00E5FF.toInt(),
                0xFF7C5CFF.toInt(),
                android.graphics.Shader.TileMode.CLAMP
            )
            val core = android.graphics.Path().apply {
                moveTo(cx, cy - 24f)
                lineTo(cx + 24f, cy)
                lineTo(cx, cy + 24f)
                lineTo(cx - 24f, cy)
                close()
            }
            canvas.drawPath(core, paint)

            bitmap
        } catch (_: Throwable) {
            null
        }
    }
}
