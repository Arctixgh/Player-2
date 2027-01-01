package com.prismplay.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.ImageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.prismplay.ui.components.MediaThumbnailKind
import com.prismplay.ui.components.VideoThumbnailLoader
import com.prismplay.ui.components.extractThumbnailMonogram
import com.prismplay.ui.components.resolveThumbnailSeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import kotlin.math.cos
import kotlin.math.sin

/**
 * Thumbnail provider for PrismPlay system media notifications & lockscreen controls.
 *
 * Supplies immediate, bespoke studio cover artwork differentiated for Music, Video,
 * and Live Streams (instead of the static app logo), and asynchronously enriches the
 * notification with extracted embedded album art or video keyframes when available.
 */
class MediaThumbnailProvider(
    private val context: Context,
    private val imageLoader: ImageLoader = Coil.imageLoader(context)
) {

    private val artworkBytesCache = object : LruCache<String, ByteArray>(32) {}
    private val channelArtworkCache = object : LruCache<String, ByteArray>(32) {}

    private data class NotificationArtPalette(
        val bgTop: Int,
        val bgMid: Int,
        val bgBottom: Int,
        val accentPrimary: Int,
        val accentSecondary: Int,
        val discSurface: Int
    )

    private val musicPalettes = listOf(
        NotificationArtPalette(0xFF281236.toInt(), 0xFF531B4B.toInt(), 0xFF170B22.toInt(), 0xFFFF6B9E.toInt(), 0xFFFFB86C.toInt(), 0xFF140D1B.toInt()),
        NotificationArtPalette(0xFF0E2538.toInt(), 0xFF164A5E.toInt(), 0xFF08141E.toInt(), 0xFF38F2D2.toInt(), 0xFF58A6FF.toInt(), 0xFF0B1822.toInt()),
        NotificationArtPalette(0xFF2E1A12.toInt(), 0xFF6A2E1B.toInt(), 0xFF170D0A.toInt(), 0xFFFF9F43.toInt(), 0xFFFF5E57.toInt(), 0xFF1A110E.toInt()),
        NotificationArtPalette(0xFF1B1942.toInt(), 0xFF362F7A.toInt(), 0xFF0E0D24.toInt(), 0xFF9E8CFF.toInt(), 0xFF42E2B8.toInt(), 0xFF12102B.toInt()),
        NotificationArtPalette(0xFF0E2D24.toInt(), 0xFF1A5745.toInt(), 0xFF071712.toInt(), 0xFF5CE1A0.toInt(), 0xFFA7F3D0.toInt(), 0xFF0A1D17.toInt()),
        NotificationArtPalette(0xFF341226.toInt(), 0xFF6F1F44.toInt(), 0xFF180912.toInt(), 0xFFF472B6.toInt(), 0xFF38BDF8.toInt(), 0xFF1B0C15.toInt())
    )

    private val videoPalettes = listOf(
        NotificationArtPalette(0xFF0A1A32.toInt(), 0xFF173A63.toInt(), 0xFF07101F.toInt(), 0xFF38BDF8.toInt(), 0xFF818CF8.toInt(), 0xFF0B1728.toInt()),
        NotificationArtPalette(0xFF23112D.toInt(), 0xFF4A1F5A.toInt(), 0xFF120818.toInt(), 0xFFC084FC.toInt(), 0xFFFB7185.toInt(), 0xFF1A0D22.toInt()),
        NotificationArtPalette(0xFF0C2629.toInt(), 0xFF164B50.toInt(), 0xFF061517.toInt(), 0xFF2DD4BF.toInt(), 0xFF60A5FA.toInt(), 0xFF091B1D.toInt()),
        NotificationArtPalette(0xFF2B1618.toInt(), 0xFF5D272D.toInt(), 0xFF160B0C.toInt(), 0xFFFB7185.toInt(), 0xFFFBBF24.toInt(), 0xFF1E1011.toInt()),
        NotificationArtPalette(0xFF161C34.toInt(), 0xFF2D3968.toInt(), 0xFF0C101E.toInt(), 0xFF60A5FA.toInt(), 0xFF34D399.toInt(), 0xFF12162A.toInt()),
        NotificationArtPalette(0xFF241E14.toInt(), 0xFF4D3B22.toInt(), 0xFF130F0A.toInt(), 0xFFFBBF24.toInt(), 0xFFF97316.toInt(), 0xFF1A150E.toInt())
    )

    private val streamPalettes = listOf(
        NotificationArtPalette(0xFF08192E.toInt(), 0xFF0E345A.toInt(), 0xFF050E1B.toInt(), 0xFF00E5FF.toInt(), 0xFF7C5CFF.toInt(), 0xFF0A1D33.toInt()),
        NotificationArtPalette(0xFF141132.toInt(), 0xFF292266.toInt(), 0xFF0A081C.toInt(), 0xFF38BDF8.toInt(), 0xFFE879F9.toInt(), 0xFF161238.toInt()),
        NotificationArtPalette(0xFF072227.toInt(), 0xFF0F4C54.toInt(), 0xFF041215.toInt(), 0xFF2CE6C8.toInt(), 0xFF38BDF8.toInt(), 0xFF09282D.toInt()),
        NotificationArtPalette(0xFF1F122A.toInt(), 0xFF45235C.toInt(), 0xFF110918.toInt(), 0xFFFF7AD9.toInt(), 0xFF00D2FF.toInt(), 0xFF231330.toInt())
    )

    /**
     * Synchronously returns immediate notification artwork bytes:
     * - Reuses already-cached IPTV channel logo/thumbnail bytes or Coil memory cache when present.
     * - Otherwise reuses cached extracted video frame or embedded album art when present.
     * - Otherwise renders clean, item-specific studio Music/Video/Stream cover artwork.
     */
    fun getImmediateArtworkBytes(
        uriString: String,
        title: String,
        isStream: Boolean,
        isAudio: Boolean,
        artworkUrl: String? = null
    ): ByteArray? {
        resolveCachedChannelArtworkBytes(artworkUrl)?.let { return it }

        if (uriString.isNotBlank()) {
            VideoThumbnailLoader.getCached(uriString, isAudio)?.let { cachedBmp ->
                encodeSquareNotificationBitmap(cachedBmp)?.let { return it }
            }
        }

        val kind = when {
            isAudio -> MediaThumbnailKind.MUSIC
            isStream -> MediaThumbnailKind.STREAM
            else -> MediaThumbnailKind.VIDEO
        }
        val cacheKey = "${uriString.trim()}|${title.trim()}|${kind.name}"
        artworkBytesCache.get(cacheKey)?.let { return it }

        val generated = renderProceduralNotificationArtwork(
            uriString = uriString,
            title = title,
            kind = kind
        )
        if (generated != null && generated.isNotEmpty()) {
            artworkBytesCache.put(cacheKey, generated)
        }
        return generated
    }

    /**
     * Asynchronously loads explicit channel artwork (IPTV `tvg-logo`), extracted embedded album art,
     * or a real video keyframe for the media notification, falling back to bespoke cover artwork.
     */
    suspend fun fetchArtwork(
        uriString: String,
        title: String,
        isStream: Boolean,
        isAudio: Boolean,
        headers: Map<String, String> = emptyMap(),
        artworkUrl: String? = null
    ): ByteArray? = withContext(Dispatchers.IO) {
        val cleanArtworkUrl = artworkUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanArtworkUrl != null) {
            resolveCachedChannelArtworkBytes(cleanArtworkUrl)?.let { return@withContext it }
            val channelBitmap = loadChannelArtworkBitmap(cleanArtworkUrl, headers)
            if (channelBitmap != null) {
                encodeChannelArtworkBitmap(channelBitmap)?.let { bytes ->
                    channelArtworkCache.put(cleanArtworkUrl, bytes)
                    return@withContext bytes
                }
            }
        }

        if (uriString.isNotBlank()) {
            val extracted = VideoThumbnailLoader.loadThumbnail(
                context = context,
                uriString = uriString,
                isStream = isStream,
                isAudio = isAudio,
                headers = headers
            )
            if (extracted != null) {
                encodeSquareNotificationBitmap(extracted)?.let { bytes ->
                    val kind = when {
                        isAudio -> MediaThumbnailKind.MUSIC
                        isStream -> MediaThumbnailKind.STREAM
                        else -> MediaThumbnailKind.VIDEO
                    }
                    artworkBytesCache.put("${uriString.trim()}|${title.trim()}|${kind.name}", bytes)
                    return@withContext bytes
                }
            }
        }
        getImmediateArtworkBytes(
            uriString = uriString,
            title = title,
            isStream = isStream,
            isAudio = isAudio,
            artworkUrl = null
        )
    }

    private fun resolveCachedChannelArtworkBytes(artworkUrl: String?): ByteArray? {
        val cleanUrl = artworkUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        channelArtworkCache.get(cleanUrl)?.let { return it }
        val memBitmap = try {
            imageLoader.memoryCache?.get(MemoryCache.Key(cleanUrl))?.bitmap
        } catch (_: Throwable) {
            null
        } ?: return null
        return encodeChannelArtworkBitmap(memBitmap)?.also { encoded ->
            channelArtworkCache.put(cleanUrl, encoded)
        }
    }

    private suspend fun loadChannelArtworkBitmap(
        artworkUrl: String,
        headers: Map<String, String>
    ): Bitmap? {
        executeCoilBitmapRequest(artworkUrl, emptyMap())?.let { return it }
        val safeHeaders = headers.filterKeys { key ->
            key.equals("User-Agent", ignoreCase = true) ||
                key.equals("Referer", ignoreCase = true)
        }
        if (safeHeaders.isNotEmpty()) {
            return executeCoilBitmapRequest(artworkUrl, safeHeaders)
        }
        return null
    }

    private suspend fun executeCoilBitmapRequest(
        artworkUrl: String,
        headers: Map<String, String>
    ): Bitmap? {
        return withTimeoutOrNull(4_500L) {
            try {
                val requestBuilder = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .allowHardware(false)
                    .size(320, 320)
                    .scale(Scale.FIT)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                headers.forEach { (k, v) ->
                    if (k.isNotBlank() && v.isNotBlank()) {
                        requestBuilder.addHeader(k, v)
                    }
                }
                val result = imageLoader.execute(requestBuilder.build())
                if (result !is SuccessResult) return@withTimeoutOrNull null
                val drawable = result.drawable
                when (drawable) {
                    is BitmapDrawable -> drawable.bitmap
                    else -> drawable.toBitmap()
                }
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun encodeChannelArtworkBitmap(source: Bitmap): ByteArray? {
        val targetSize = 320
        var copiedSoftware: Bitmap? = null
        return try {
            if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
            val softwareBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false).also { copiedSoftware = it }
            } else {
                source
            } ?: return null

            val sw = softwareBitmap.width
            val sh = softwareBitmap.height
            val aspectRatio = maxOf(sw, sh).toFloat() / minOf(sw, sh).coerceAtLeast(1).toFloat()
            val needsStudioStage = softwareBitmap.hasAlpha() || aspectRatio > 1.15f

            val outBitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(outBitmap)
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            if (needsStudioStage) {
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, targetSize.toFloat(), targetSize.toFloat(),
                        0xFF1B2436.toInt(),
                        0xFF0E1420.toInt(),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, targetSize.toFloat(), targetSize.toFloat(), bgPaint)

                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        targetSize * 0.5f, targetSize * 0.5f, targetSize * 0.55f,
                        intArrayOf(0x483B527A, Color.TRANSPARENT),
                        null,
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(targetSize * 0.5f, targetSize * 0.5f, targetSize * 0.55f, glowPaint)

                val padding = 24f
                val maxBox = targetSize - padding * 2f
                val scale = minOf(maxBox / sw.toFloat(), maxBox / sh.toFloat())
                val drawW = sw * scale
                val drawH = sh * scale
                val left = (targetSize - drawW) / 2f
                val top = (targetSize - drawH) / 2f
                val dstRect = RectF(left, top, left + drawW, top + drawH)
                canvas.drawBitmap(softwareBitmap, null, dstRect, bitmapPaint)
            } else {
                val srcSize = minOf(sw, sh)
                val left = (sw - srcSize) / 2
                val top = (sh - srcSize) / 2
                val srcRect = Rect(left, top, left + srcSize, top + srcSize)
                val dstRect = Rect(0, 0, targetSize, targetSize)
                canvas.drawBitmap(softwareBitmap, srcRect, dstRect, bitmapPaint)
            }

            val bytes = bitmapToJpegBytes(outBitmap) ?: bitmapToPngBytes(outBitmap)
            outBitmap.recycle()
            bytes
        } catch (_: Throwable) {
            null
        } finally {
            copiedSoftware?.let { copy ->
                if (!copy.isRecycled) copy.recycle()
            }
        }
    }

    private fun encodeSquareNotificationBitmap(source: Bitmap): ByteArray? {
        val targetSize = 320
        var copiedSoftware: Bitmap? = null
        return try {
            if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
            val softwareBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false).also { copiedSoftware = it }
            } else {
                source
            } ?: return null
            val outBitmap = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(outBitmap)
            val srcSize = minOf(softwareBitmap.width, softwareBitmap.height)
            val left = (softwareBitmap.width - srcSize) / 2
            val top = (softwareBitmap.height - srcSize) / 2
            val srcRect = Rect(left, top, left + srcSize, top + srcSize)
            val dstRect = Rect(0, 0, targetSize, targetSize)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(softwareBitmap, srcRect, dstRect, paint)
            val bytes = bitmapToJpegBytes(outBitmap) ?: bitmapToPngBytes(outBitmap)
            outBitmap.recycle()
            bytes
        } catch (_: Throwable) {
            null
        } finally {
            copiedSoftware?.let { copy ->
                if (!copy.isRecycled) copy.recycle()
            }
        }
    }

    private fun renderProceduralNotificationArtwork(
        uriString: String,
        title: String,
        kind: MediaThumbnailKind
    ): ByteArray? {
        val size = 320
        return try {
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)

            val seed = resolveThumbnailSeed(title, uriString)
            val palette = when (kind) {
                MediaThumbnailKind.MUSIC -> musicPalettes[seed % musicPalettes.size]
                MediaThumbnailKind.VIDEO -> videoPalettes[seed % videoPalettes.size]
                MediaThumbnailKind.STREAM -> streamPalettes[seed % streamPalettes.size]
            }
            val monogram = extractThumbnailMonogram(
                title = title,
                uriString = uriString,
                isAudio = kind == MediaThumbnailKind.MUSIC
            )

            // Studio gradient background
            paint.shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                intArrayOf(palette.bgTop, palette.bgMid, palette.bgBottom),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
            paint.shader = null

            when (kind) {
                MediaThumbnailKind.MUSIC -> drawMusicNotificationCover(canvas, size.toFloat(), palette, seed, monogram)
                MediaThumbnailKind.VIDEO -> drawVideoNotificationPoster(canvas, size.toFloat(), palette, seed, monogram)
                MediaThumbnailKind.STREAM -> drawStreamNotificationPoster(canvas, size.toFloat(), palette, seed, monogram)
            }

            val bytes = bitmapToPngBytes(bitmap) ?: bitmapToJpegBytes(bitmap)
            bitmap.recycle()
            bytes
        } catch (_: Throwable) {
            null
        }
    }

    private fun drawMusicNotificationCover(
        canvas: Canvas,
        s: Float,
        palette: NotificationArtPalette,
        seed: Int,
        monogram: String
    ) {
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                s * 0.25f, s * 0.25f, s * 0.65f,
                intArrayOf(withAlpha(palette.accentPrimary, 110), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(s * 0.25f, s * 0.25f, s * 0.65f, glowPaint)

        // Vinyl disc on upper-right
        val cx = s * 0.62f
        val cy = s * 0.44f
        val discR = s * 0.34f
        val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(palette.discSurface, 235)
        }
        canvas.drawCircle(cx, cy, discR, discPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = withAlpha(palette.accentSecondary, 120)
        }
        canvas.drawCircle(cx, cy, discR, ringPaint)

        ringPaint.strokeWidth = 1.6f
        ringPaint.color = withAlpha(Color.WHITE, 40)
        floatArrayOf(0.84f, 0.70f, 0.56f).forEach { frac ->
            canvas.drawCircle(cx, cy, discR * frac, ringPaint)
        }

        // Center record label + spindle
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - discR * 0.34f, cy - discR * 0.34f,
                cx + discR * 0.34f, cy + discR * 0.34f,
                palette.accentPrimary, palette.accentSecondary, Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, discR * 0.34f, labelPaint)
        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.bgBottom }
        canvas.drawCircle(cx, cy, discR * 0.10f, holePaint)

        // Seeded equalizer spectrum bars on lower-left
        val barCount = 7
        val barW = 9f
        val gap = 7f
        val startX = s * 0.10f
        val baseY = s * 0.66f
        val maxBarH = s * 0.32f
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until barCount) {
            val hFactor = (((seed shr (i % 16)) xor (i * 41)) and 0xFF) / 255f
            val bh = maxBarH * (0.28f + 0.72f * hFactor)
            val bx = startX + i * (barW + gap)
            barPaint.shader = LinearGradient(
                bx, baseY - bh, bx, baseY,
                palette.accentSecondary, palette.accentPrimary, Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(RectF(bx, baseY - bh, bx + barW, baseY), 4.5f, 4.5f, barPaint)
        }

        drawMonogramPill(canvas, s, monogram, palette.accentPrimary)
    }

    private fun drawVideoNotificationPoster(
        canvas: Canvas,
        s: Float,
        palette: NotificationArtPalette,
        seed: Int,
        monogram: String
    ) {
        val tiltShift = ((seed % 5) - 2) * s * 0.04f
        val plane = Path().apply {
            moveTo(s * 0.34f + tiltShift, 0f)
            lineTo(s * 0.80f + tiltShift, 0f)
            lineTo(s * 0.56f + tiltShift, s)
            lineTo(s * 0.12f + tiltShift, s)
            close()
        }
        val planePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, s, s,
                withAlpha(palette.accentPrimary, 72),
                withAlpha(palette.accentSecondary, 24),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(plane, planePaint)

        // Hexagonal cinema aperture emblem
        val cx = s * 0.54f
        val cy = s * 0.45f
        val r = s * 0.25f
        val hex = Path().apply {
            for (i in 0 until 6) {
                val angle = Math.toRadians((i * 60 - 30).toDouble())
                val px = cx + (r * cos(angle)).toFloat()
                val py = cy + (r * sin(angle)).toFloat()
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        val hexFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(palette.discSurface, 200) }
        val hexStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
            shader = LinearGradient(
                cx - r, cy - r, cx + r, cy + r,
                palette.accentPrimary, palette.accentSecondary, Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(hex, hexFill)
        canvas.drawPath(hex, hexStroke)

        val innerR = r * 0.48f
        val tri = Path().apply {
            moveTo(cx - innerR * 0.52f, cy - innerR * 0.72f)
            lineTo(cx + innerR * 0.92f, cy)
            lineTo(cx - innerR * 0.52f, cy + innerR * 0.72f)
            close()
        }
        val triPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - innerR, cy - innerR, cx + innerR, cy + innerR,
                palette.accentPrimary, palette.accentSecondary, Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(tri, triPaint)

        drawMonogramPill(canvas, s, monogram, palette.accentPrimary)
    }

    private fun drawStreamNotificationPoster(
        canvas: Canvas,
        s: Float,
        palette: NotificationArtPalette,
        seed: Int,
        monogram: String
    ) {
        val phaseShift = (seed % 7) * 0.45f
        val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (layer in 0..2) {
            val baseY = s * (0.44f + layer * 0.14f)
            val amp = s * (0.10f - layer * 0.02f)
            val path = Path().apply {
                moveTo(0f, s)
                lineTo(0f, baseY)
                for (i in 0..16) {
                    val frac = i / 16f
                    val wx = s * frac
                    val wy = baseY + sin((frac * Math.PI * 2.1 + phaseShift + layer * 0.9)).toFloat() * amp
                    lineTo(wx, wy)
                }
                lineTo(s, s)
                close()
            }
            val color = if (layer % 2 == 0) palette.accentPrimary else palette.accentSecondary
            wavePaint.color = withAlpha(color, 34 + layer * 14)
            canvas.drawPath(path, wavePaint)
        }

        // Broadcast beacon arcs + core diamond
        val cx = s * 0.56f
        val cy = s * 0.44f
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = 3.5f
        }
        floatArrayOf(s * 0.14f, s * 0.23f, s * 0.32f).forEachIndexed { idx, radius ->
            arcPaint.color = withAlpha(
                if (idx % 2 == 0) palette.accentPrimary else palette.accentSecondary,
                210 - idx * 50
            )
            val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
            canvas.drawArc(oval, -52f, 104f, false, arcPaint)
            canvas.drawArc(oval, 128f, 104f, false, arcPaint)
        }

        val coreR = s * 0.095f
        val diamond = Path().apply {
            moveTo(cx, cy - coreR)
            lineTo(cx + coreR, cy)
            lineTo(cx, cy + coreR)
            lineTo(cx - coreR, cy)
            close()
        }
        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - coreR, cy - coreR, cx + coreR, cy + coreR,
                palette.accentPrimary, palette.accentSecondary, Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(diamond, corePaint)

        drawMonogramPill(canvas, s, monogram, palette.accentPrimary)
    }

    private fun drawMonogramPill(
        canvas: Canvas,
        s: Float,
        monogram: String,
        accentColor: Int
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val label = monogram.take(4).ifBlank { "HD" }
        val textW = textPaint.measureText(label)
        val pillW = (textW + 30f).coerceAtLeast(60f)
        val pillH = 42f
        val left = s * 0.08f
        val bottom = s * 0.90f
        val rect = RectF(left, bottom - pillH, left + pillW, bottom)

        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 0, 0, 0)
        }
        val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = withAlpha(accentColor, 175)
        }
        canvas.drawRoundRect(rect, 12f, 12f, pillBg)
        canvas.drawRoundRect(rect, 12f, 12f, pillBorder)

        val fm = textPaint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, rect.centerX(), baseline, textPaint)
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(
            alpha.coerceIn(0, 255),
            Color.red(color),
            Color.green(color),
            Color.blue(color)
        )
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
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        }
    }
}
