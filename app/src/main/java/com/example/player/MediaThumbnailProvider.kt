package com.example.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import com.example.R
import com.example.diagnostics.AppLogger
import com.example.diagnostics.LogCategory
import com.example.diagnostics.UriSanitizer
import com.example.ui.components.VideoThumbnailLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Thumbnail provider for PrismPlay using Coil and VideoThumbnailLoader.
 *
 * Provides synchronous immediate artwork for system notifications at playback start,
 * and asynchronous artwork extraction/fetching for online streaming URLs and local media.
 */
class MediaThumbnailProvider(
    private val context: Context,
    private val imageLoader: ImageLoader = Coil.imageLoader(context)
) {

    private val cachedDefaultArtworkBytes: ByteArray? by lazy {
        try {
            val bmp = BitmapFactory.decodeResource(
                context.resources,
                R.drawable.img_default_video_thumb_1796633410732
            )
            bmp?.let {
                val scaled = Bitmap.createScaledBitmap(it, 320, 180, true)
                val out = bitmapToJpegBytes(scaled)
                if (scaled !== it) scaled.recycle()
                it.recycle()
                out
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Synchronously returns artwork JPEG bytes for MediaItem construction and MediaSession startup.
     * Guaranteed to return a non-null poster for streaming links and cached items so that
     * the system media notification never starts with an empty icon.
     */
    fun getImmediateArtworkBytes(
        uriString: String,
        title: String,
        isStream: Boolean,
        isAudio: Boolean
    ): ByteArray? {
        if (uriString.isBlank()) return cachedDefaultArtworkBytes

        // 1. Return cached thumbnail if present
        val cached = VideoThumbnailLoader.getCached(uriString, isAudio)
        if (cached != null) {
            val bytes = bitmapToJpegBytes(cached)
            if (bytes != null && bytes.isNotEmpty()) return bytes
        }

        // 2. For streams, generate immediate stream poster card with title and protocol
        if (isStream) {
            val protocol = UriSanitizer.detectProtocol(uriString)
            val fallbackTitle = title.ifBlank {
                try {
                    Uri.parse(uriString).lastPathSegment?.substringAfterLast("/") ?: "Remote Stream"
                } catch (_: Throwable) {
                    "Remote Stream"
                }
            }
            val generatedPoster = VideoThumbnailLoader.generateStreamFallbackThumbnail(fallbackTitle, protocol)
            if (generatedPoster != null) {
                VideoThumbnailLoader.putCached(uriString, isAudio, generatedPoster)
                val bytes = bitmapToJpegBytes(generatedPoster)
                if (bytes != null && bytes.isNotEmpty()) return bytes
            }
        }

        // 3. Fallback to default cinema poster
        return cachedDefaultArtworkBytes
    }

    /**
     * Asynchronously fetches or extracts media artwork using Coil and VideoThumbnailLoader.
     * Returns compressed JPEG byte array suitable for MediaMetadata.setArtworkData.
     */
    suspend fun fetchArtwork(
        uriString: String,
        title: String,
        isStream: Boolean,
        isAudio: Boolean,
        headers: Map<String, String> = emptyMap()
    ): ByteArray? = withContext(Dispatchers.IO) {
        if (uriString.isBlank()) return@withContext null

        val key = "$uriString|$isAudio"

        // 1. Check if companion image / poster URL can be loaded via Coil
        val posterUrl = extractCompanionPosterUrl(uriString)
        if (!posterUrl.isNullOrBlank()) {
            val coilBitmap = loadBitmapWithCoil(posterUrl, headers)
            if (coilBitmap != null) {
                VideoThumbnailLoader.putCached(uriString, isAudio, coilBitmap)
                val bytes = bitmapToJpegBytes(coilBitmap)
                if (bytes != null && bytes.isNotEmpty()) {
                    AppLogger.debug(
                        category = LogCategory.STREAMING,
                        component = "ThumbnailProvider",
                        message = "Loaded remote poster via Coil",
                        details = "url=$posterUrl"
                    )
                    return@withContext bytes
                }
            }
        }

        // 2. Load frame or embedded artwork via VideoThumbnailLoader
        val loaded = VideoThumbnailLoader.loadThumbnail(
            context = context,
            uriString = uriString,
            isStream = isStream,
            isAudio = isAudio,
            headers = headers
        )

        if (loaded != null) {
            val bytes = bitmapToJpegBytes(loaded)
            if (bytes != null && bytes.isNotEmpty()) {
                return@withContext bytes
            }
        }

        // 3. If stream and no thumbnail extracted, ensure stream fallback card is cached and returned
        if (isStream) {
            val protocol = UriSanitizer.detectProtocol(uriString)
            val fallbackTitle = title.ifBlank { "Remote Stream" }
            val fallbackPoster = VideoThumbnailLoader.generateStreamFallbackThumbnail(fallbackTitle, protocol)
            if (fallbackPoster != null) {
                VideoThumbnailLoader.putCached(uriString, isAudio, fallbackPoster)
                return@withContext bitmapToJpegBytes(fallbackPoster)
            }
        }

        cachedDefaultArtworkBytes
    }

    /**
     * Use Coil to load an image URL with custom headers, memory cache, and automatic downsampling.
     */
    private suspend fun loadBitmapWithCoil(
        imageUrl: String,
        headers: Map<String, String>
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val reqBuilder = ImageRequest.Builder(context)
                .data(imageUrl)
                .size(480, 270)
                .scale(Scale.FIT)
                .precision(Precision.INEXACT)
                .allowHardware(false)

            headers.forEach { (k, v) ->
                reqBuilder.addHeader(k, v)
            }

            val result = imageLoader.execute(reqBuilder.build())
            if (result is SuccessResult) {
                val drawable = result.drawable
                (drawable as? BitmapDrawable)?.bitmap ?: drawable.toBitmap(480, 270, Bitmap.Config.ARGB_8888)
            } else {
                null
            }
        } catch (t: Throwable) {
            AppLogger.warn(
                category = LogCategory.STREAMING,
                component = "ThumbnailProvider",
                message = "Coil failed to load artwork: ${t.message}",
                details = imageUrl
            )
            null
        }
    }

    /**
     * Inspects query parameters or known patterns for companion poster images.
     */
    private fun extractCompanionPosterUrl(uriString: String): String? {
        val lower = uriString.lowercase()
        // If the URL itself is an image
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
            lower.endsWith(".webp") || lower.endsWith(".avif")
        ) {
            return uriString
        }

        // Check common URL query parameters for embedded poster artwork
        try {
            val parsed = Uri.parse(uriString)
            val posterParam = parsed.getQueryParameter("poster")
                ?: parsed.getQueryParameter("thumb")
                ?: parsed.getQueryParameter("thumbnail")
                ?: parsed.getQueryParameter("art")
                ?: parsed.getQueryParameter("artwork")
                ?: parsed.getQueryParameter("image")
            if (!posterParam.isNullOrBlank() && (posterParam.startsWith("http://") || posterParam.startsWith("https://"))) {
                return posterParam
            }
        } catch (_: Throwable) {
        }
        return null
    }

    fun bitmapToJpegBytes(bitmap: Bitmap): ByteArray? {
        return try {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        }
    }
}
