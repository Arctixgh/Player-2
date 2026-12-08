package com.example.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import androidx.core.content.ContextCompat
import coil.Coil
import coil.ImageLoader
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Thumbnail provider for PrismPlay media notifications.
 *
 * Uses the PrismPlay app icon as a clean, consistent default thumbnail across
 * system media notifications instead of inconsistent extracted video frames.
 */
class MediaThumbnailProvider(
    private val context: Context,
    @Suppress("unused") private val imageLoader: ImageLoader = Coil.imageLoader(context)
) {

    private val cachedAppIconArtworkBytes: ByteArray? by lazy {
        renderAppIconArtworkBytes()
    }

    private fun renderAppIconArtworkBytes(): ByteArray? {
        val targetSize = 256
        try {
            val decoded = BitmapFactory.decodeResource(context.resources, R.drawable.ic_app_logo)
            if (decoded != null) {
                val outBitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(outBitmap)
                val srcRect = Rect(0, 0, decoded.width, decoded.height)
                val dstRect = Rect(0, 0, targetSize, targetSize)
                canvas.drawBitmap(decoded, srcRect, dstRect, null)
                val bytes = bitmapToPngBytes(outBitmap) ?: bitmapToJpegBytes(outBitmap)
                outBitmap.recycle()
                decoded.recycle()
                if (bytes != null && bytes.isNotEmpty()) return bytes
            }
        } catch (_: Throwable) {
        }

        return try {
            val drawable = ContextCompat.getDrawable(context, R.drawable.ic_app_logo)
                ?: ContextCompat.getDrawable(context, R.mipmap.ic_launcher)
            if (drawable != null) {
                val outBitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(outBitmap)
                drawable.setBounds(0, 0, targetSize, targetSize)
                drawable.draw(canvas)
                val bytes = bitmapToPngBytes(outBitmap) ?: bitmapToJpegBytes(outBitmap)
                outBitmap.recycle()
                bytes
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Synchronously returns the PrismPlay app icon artwork bytes for MediaItem
     * construction and MediaSession startup so notifications always show a clean icon.
     */
    fun getImmediateArtworkBytes(
        uriString: String,
        title: String,
        isStream: Boolean,
        isAudio: Boolean
    ): ByteArray? = cachedAppIconArtworkBytes

    /**
     * Asynchronously returns the default app icon notification artwork.
     */
    suspend fun fetchArtwork(
        uriString: String,
        title: String,
        isStream: Boolean,
        isAudio: Boolean,
        headers: Map<String, String> = emptyMap()
    ): ByteArray? = withContext(Dispatchers.IO) {
        cachedAppIconArtworkBytes
    }

    fun bitmapToPngBytes(bitmap: Bitmap): ByteArray? {
        return try {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun bitmapToJpegBytes(bitmap: Bitmap): ByteArray? {
        return try {
            ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        }
    }
}
