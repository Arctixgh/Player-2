package com.example.ui.components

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
import com.example.BuildConfig
import com.example.streaming.StreamingHttpClientFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object VideoThumbnailLoader {
    private val maxMemoryBytes = (Runtime.getRuntime().maxMemory() * 0.12).toInt().coerceIn(8 * 1024 * 1024, 32 * 1024 * 1024)
    private val cache = object : LruCache<String, Bitmap>(maxMemoryBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.byteCount
        }
    }
    private val failedTimestamps = ConcurrentHashMap<String, Long>()
    private const val FAILURE_RETRY_COOLDOWN_MS = 12_000L

    @OptIn(ExperimentalCoroutinesApi::class)
    private val thumbDispatcher = Dispatchers.IO.limitedParallelism(3)

    private val httpClient: OkHttpClient by lazy {
        StreamingHttpClientFactory.baseClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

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

        val result = withContext(thumbDispatcher) {
            withTimeoutOrNull(if (isRemote) 4500L else 5500L) {
                try {
                    val bmp = when {
                        isAudio && !isRemote -> extractLocalAudioArt(context, uriString, albumId)
                        isAudio && isRemote -> null
                        isRemote -> extractRemoteVideoFrame(uriString, headers)
                        else -> extractLocalVideoFrame(context, uriString)
                    }
                    bmp?.let { scaleDownIfNeeded(it, 480, 270) }
                } catch (_: Throwable) {
                    null
                }
            }
        }

        if (result != null) {
            failedTimestamps.remove(key)
            cache.put(key, result)
        } else {
            failedTimestamps[key] = System.currentTimeMillis()
        }
        return result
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

        // 2. Embedded picture via MediaMetadataRetriever (direct + ParcelFileDescriptor fallback)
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
        val retriever = MediaMetadataRetriever()
        try {
            val attached = try {
                when {
                    parsed.scheme == "file" -> {
                        retriever.setDataSource(parsed.path ?: uriString)
                        true
                    }
                    uriString.startsWith("/") -> {
                        retriever.setDataSource(uriString)
                        true
                    }
                    else -> {
                        retriever.setDataSource(context, parsed)
                        true
                    }
                }
            } catch (_: Throwable) {
                false
            }

            if (!attached && parsed.scheme == "content") {
                try {
                    context.contentResolver.openFileDescriptor(parsed, "r")?.use { pfd ->
                        retriever.setDataSource(pfd.fileDescriptor)
                    }
                } catch (_: Throwable) {
                    return null
                }
            }

            val bytes = retriever.embeddedPicture ?: return null
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Throwable) {
            return null
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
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

        // 2. Universal extraction via MediaMetadataRetriever (direct URI + ParcelFileDescriptor fallback)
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
        val retriever = MediaMetadataRetriever()
        try {
            val attached = try {
                when {
                    parsed.scheme == "file" -> {
                        retriever.setDataSource(parsed.path ?: uriString)
                        true
                    }
                    uriString.startsWith("/") -> {
                        retriever.setDataSource(uriString)
                        true
                    }
                    else -> {
                        retriever.setDataSource(context, parsed)
                        true
                    }
                }
            } catch (_: Throwable) {
                false
            }

            if (attached) {
                extractScaledFrame(retriever)?.let { return it }
            }

            // Secondary attempt via FileDescriptor (essential for some SAF/Downloads/OEM URIs)
            if (parsed.scheme == "content") {
                try {
                    context.contentResolver.openFileDescriptor(parsed, "r")?.use { pfd ->
                        retriever.setDataSource(pfd.fileDescriptor)
                        extractScaledFrame(retriever)?.let { return it }
                    }
                } catch (_: Throwable) {
                }
            }
            return null
        } catch (_: Throwable) {
            return null
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun extractRemoteVideoFrame(
        url: String,
        customHeaders: Map<String, String>
    ): Bitmap? {
        val headers = HashMap<String, String>(customHeaders.size + 1).apply {
            put("User-Agent", "PrismPlay/${BuildConfig.VERSION_NAME} (Android)")
            putAll(customHeaders)
        }

        val lower = url.lowercase()
        val isM3u8 = lower.contains(".m3u8")
        val isMpd = lower.contains(".mpd")

        if (!isM3u8 && !isMpd) {
            extractFromRemoteDataSource(url, headers)?.let { return it }
        }

        if (isM3u8) {
            val firstSegmentUrl = resolveFirstHlsSegmentUrl(url, headers)
            if (firstSegmentUrl != null) {
                extractFromRemoteDataSource(firstSegmentUrl, headers)?.let { return it }
            }
        }

        return null
    }

    private fun extractFromRemoteDataSource(
        url: String,
        headers: Map<String, String>
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(url, headers)
            extractScaledFrame(retriever)
        } catch (_: Throwable) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun extractScaledFrame(retriever: MediaMetadataRetriever): Bitmap? {
        val timestampsUs = longArrayOf(4_500_000L, 1_500_000L, 500_000L, 0L)
        for (timeUs in timestampsUs) {
            try {
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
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
                if (bmp != null && !isMostlyBlackFrame(bmp)) return bmp
            } catch (_: Throwable) {
            }
        }
        // Fallback to unscaled default keyframe (works on codecs where getScaledFrameAtTime fails)
        for (timeUs in timestampsUs) {
            try {
                val bmp = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (bmp != null && !isMostlyBlackFrame(bmp)) return bmp
            } catch (_: Throwable) {
            }
        }
        return try {
            val bmp = retriever.frameAtTime
            if (bmp != null && !isMostlyBlackFrame(bmp)) bmp else null
        } catch (_: Throwable) {
            null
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

    private fun resolveFirstHlsSegmentUrl(
        playlistUrl: String,
        headers: Map<String, String>
    ): String? {
        val body = fetchText(playlistUrl, headers) ?: return null
        val lines = body.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
        val firstEntry = lines.firstOrNull() ?: return null
        val resolved = resolveUrl(playlistUrl, firstEntry) ?: return null

        if (resolved.contains(".m3u8", ignoreCase = true)) {
            val variantBody = fetchText(resolved, headers) ?: return null
            val firstSeg = variantBody.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                ?: return null
            return resolveUrl(resolved, firstSeg)
        }

        return resolved
    }

    private fun fetchText(url: String, headers: Map<String, String>): String? {
        return try {
            val reqBuilder = Request.Builder().url(url)
            headers.forEach { (k, v) -> reqBuilder.addHeader(k, v) }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun resolveUrl(baseUrl: String, relative: String): String? {
        return try {
            URI(baseUrl).resolve(relative).toString()
        } catch (_: Throwable) {
            null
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
