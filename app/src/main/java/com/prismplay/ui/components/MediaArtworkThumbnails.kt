package com.prismplay.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class MediaThumbnailKind {
    MUSIC,
    VIDEO,
    STREAM
}

internal data class ArtworkPaletteSpec(
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val discSurface: Color
)

private val MUSIC_ARTWORK_PALETTES = listOf(
    ArtworkPaletteSpec(
        bgTop = Color(0xFF281236),
        bgMid = Color(0xFF531B4B),
        bgBottom = Color(0xFF170B22),
        accentPrimary = Color(0xFFFF6B9E),
        accentSecondary = Color(0xFFFFB86C),
        discSurface = Color(0xFF140D1B)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF0E2538),
        bgMid = Color(0xFF164A5E),
        bgBottom = Color(0xFF08141E),
        accentPrimary = Color(0xFF38F2D2),
        accentSecondary = Color(0xFF58A6FF),
        discSurface = Color(0xFF0B1822)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF2E1A12),
        bgMid = Color(0xFF6A2E1B),
        bgBottom = Color(0xFF170D0A),
        accentPrimary = Color(0xFFFF9F43),
        accentSecondary = Color(0xFFFF5E57),
        discSurface = Color(0xFF1A110E)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF1B1942),
        bgMid = Color(0xFF362F7A),
        bgBottom = Color(0xFF0E0D24),
        accentPrimary = Color(0xFF9E8CFF),
        accentSecondary = Color(0xFF42E2B8),
        discSurface = Color(0xFF12102B)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF0E2D24),
        bgMid = Color(0xFF1A5745),
        bgBottom = Color(0xFF071712),
        accentPrimary = Color(0xFF5CE1A0),
        accentSecondary = Color(0xFFA7F3D0),
        discSurface = Color(0xFF0A1D17)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF341226),
        bgMid = Color(0xFF6F1F44),
        bgBottom = Color(0xFF180912),
        accentPrimary = Color(0xFFF472B6),
        accentSecondary = Color(0xFF38BDF8),
        discSurface = Color(0xFF1B0C15)
    )
)

private val VIDEO_ARTWORK_PALETTES = listOf(
    ArtworkPaletteSpec(
        bgTop = Color(0xFF0A1A32),
        bgMid = Color(0xFF173A63),
        bgBottom = Color(0xFF07101F),
        accentPrimary = Color(0xFF38BDF8),
        accentSecondary = Color(0xFF818CF8),
        discSurface = Color(0xFF0B1728)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF23112D),
        bgMid = Color(0xFF4A1F5A),
        bgBottom = Color(0xFF120818),
        accentPrimary = Color(0xFFC084FC),
        accentSecondary = Color(0xFFFB7185),
        discSurface = Color(0xFF1A0D22)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF0C2629),
        bgMid = Color(0xFF164B50),
        bgBottom = Color(0xFF061517),
        accentPrimary = Color(0xFF2DD4BF),
        accentSecondary = Color(0xFF60A5FA),
        discSurface = Color(0xFF091B1D)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF2B1618),
        bgMid = Color(0xFF5D272D),
        bgBottom = Color(0xFF160B0C),
        accentPrimary = Color(0xFFFB7185),
        accentSecondary = Color(0xFFFBBF24),
        discSurface = Color(0xFF1E1011)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF161C34),
        bgMid = Color(0xFF2D3968),
        bgBottom = Color(0xFF0C101E),
        accentPrimary = Color(0xFF60A5FA),
        accentSecondary = Color(0xFF34D399),
        discSurface = Color(0xFF12162A)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF241E14),
        bgMid = Color(0xFF4D3B22),
        bgBottom = Color(0xFF130F0A),
        accentPrimary = Color(0xFFFBBF24),
        accentSecondary = Color(0xFFF97316),
        discSurface = Color(0xFF1A150E)
    )
)

private val STREAM_ARTWORK_PALETTES = listOf(
    ArtworkPaletteSpec(
        bgTop = Color(0xFF08192E),
        bgMid = Color(0xFF0E345A),
        bgBottom = Color(0xFF050E1B),
        accentPrimary = Color(0xFF00E5FF),
        accentSecondary = Color(0xFF7C5CFF),
        discSurface = Color(0xFF0A1D33)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF141132),
        bgMid = Color(0xFF292266),
        bgBottom = Color(0xFF0A081C),
        accentPrimary = Color(0xFF38BDF8),
        accentSecondary = Color(0xFFE879F9),
        discSurface = Color(0xFF161238)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF072227),
        bgMid = Color(0xFF0F4C54),
        bgBottom = Color(0xFF041215),
        accentPrimary = Color(0xFF2CE6C8),
        accentSecondary = Color(0xFF38BDF8),
        discSurface = Color(0xFF09282D)
    ),
    ArtworkPaletteSpec(
        bgTop = Color(0xFF1F122A),
        bgMid = Color(0xFF45235C),
        bgBottom = Color(0xFF110918),
        accentPrimary = Color(0xFFFF7AD9),
        accentSecondary = Color(0xFF00D2FF),
        discSurface = Color(0xFF231330)
    )
)

internal fun resolveThumbnailSeed(title: String, uriString: String): Int {
    val raw = "${title.trim().lowercase()}|${uriString.substringBefore('?').trim().lowercase()}"
    var hash = 0x811C9DC5.toInt()
    for (ch in raw) {
        hash = hash xor ch.code
        hash *= 0x01000193
    }
    return abs(hash)
}

internal fun extractThumbnailMonogram(title: String, uriString: String, isAudio: Boolean): String {
    val candidate = title.ifBlank {
        uriString.substringAfterLast('/').substringBefore('?').substringBeforeLast('.')
    }
    val tokens = candidate
        .replace('_', ' ')
        .replace('-', ' ')
        .replace('.', ' ')
        .split(' ')
        .map { word -> word.filter { it.isLetterOrDigit() } }
        .filter { it.isNotEmpty() }

    return when {
        tokens.size >= 2 -> "${tokens[0].first().uppercaseChar()}${tokens[1].first().uppercaseChar()}"
        tokens.size == 1 && tokens[0].length >= 2 -> tokens[0].take(2).uppercase()
        tokens.size == 1 -> tokens[0].take(1).uppercase()
        isAudio -> "HI-FI"
        else -> "HD"
    }
}

@Composable
fun PrismProceduralThumbnail(
    title: String,
    uriString: String,
    kind: MediaThumbnailKind,
    modifier: Modifier = Modifier,
    showMonogramBadge: Boolean = true
) {
    val seed = remember(title, uriString) { resolveThumbnailSeed(title, uriString) }
    val palette = remember(kind, seed) {
        val list = when (kind) {
            MediaThumbnailKind.MUSIC -> MUSIC_ARTWORK_PALETTES
            MediaThumbnailKind.VIDEO -> VIDEO_ARTWORK_PALETTES
            MediaThumbnailKind.STREAM -> STREAM_ARTWORK_PALETTES
        }
        list[seed % list.size]
    }
    val monogram = remember(title, uriString, kind) {
        extractThumbnailMonogram(title, uriString, isAudio = kind == MediaThumbnailKind.MUSIC)
    }

    BoxWithConstraints(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.bgTop, palette.bgMid, palette.bgBottom)
                )
            )
            .testTag("thumb_artwork_${kind.name.lowercase()}")
    ) {
        val isCompact = maxWidth < 120.dp || maxHeight < 78.dp

        when (kind) {
            MediaThumbnailKind.MUSIC -> {
                MusicStudioCoverCanvas(
                    palette = palette,
                    seed = seed,
                    isCompact = isCompact,
                    modifier = Modifier.fillMaxSize()
                )
                if (!isCompact && showMonogramBadge) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.28f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = monogram,
                                color = Color.White,
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                letterSpacing = 0.8.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "AUDIO TRACK",
                            color = palette.accentPrimary.copy(alpha = 0.92f),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }

            MediaThumbnailKind.VIDEO -> {
                VideoCinemaPosterCanvas(
                    palette = palette,
                    seed = seed,
                    isCompact = isCompact,
                    modifier = Modifier.fillMaxSize()
                )
                if (!isCompact && showMonogramBadge) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.34f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = monogram,
                            color = Color.White.copy(alpha = 0.95f),
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }

            MediaThumbnailKind.STREAM -> {
                StreamBroadcastPosterCanvas(
                    palette = palette,
                    seed = seed,
                    isCompact = isCompact,
                    modifier = Modifier.fillMaxSize()
                )
                if (!isCompact && showMonogramBadge) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 10.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.32f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = monogram,
                            color = Color.White.copy(alpha = 0.95f),
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicStudioCoverCanvas(
    palette: ArtworkPaletteSpec,
    seed: Int,
    isCompact: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Ambient studio light bloom
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.accentPrimary.copy(alpha = 0.42f), Color.Transparent),
                center = Offset(w * 0.22f, h * 0.26f),
                radius = maxOf(w, h) * 0.62f
            ),
            radius = maxOf(w, h) * 0.62f,
            center = Offset(w * 0.22f, h * 0.26f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.accentSecondary.copy(alpha = 0.30f), Color.Transparent),
                center = Offset(w * 0.82f, h * 0.80f),
                radius = maxOf(w, h) * 0.55f
            ),
            radius = maxOf(w, h) * 0.55f,
            center = Offset(w * 0.82f, h * 0.80f)
        )

        // Stylized vinyl record disc resting inside the sleeve
        val discRadius = if (isCompact) minOf(w, h) * 0.38f else minOf(w, h) * 0.42f
        val discCenter = if (isCompact) Offset(w * 0.60f, h * 0.50f) else Offset(w * 0.68f, h * 0.48f)

        drawCircle(
            color = palette.discSurface.copy(alpha = 0.92f),
            radius = discRadius,
            center = discCenter
        )
        drawCircle(
            color = palette.accentSecondary.copy(alpha = 0.42f),
            radius = discRadius,
            center = discCenter,
            style = Stroke(width = 1.6.dp.toPx())
        )

        // Concentric vinyl grooves
        val grooveFractions = floatArrayOf(0.84f, 0.70f, 0.56f)
        grooveFractions.forEach { frac ->
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = discRadius * frac,
                center = discCenter,
                style = Stroke(width = 0.9.dp.toPx())
            )
        }

        // Specular sheen highlight arc on vinyl
        drawArc(
            color = palette.accentPrimary.copy(alpha = 0.45f),
            startAngle = -55f,
            sweepAngle = 48f,
            useCenter = false,
            topLeft = Offset(discCenter.x - discRadius * 0.76f, discCenter.y - discRadius * 0.76f),
            size = Size(discRadius * 1.52f, discRadius * 1.52f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )

        // Inner colored record label & spindle hole
        drawCircle(
            brush = Brush.linearGradient(listOf(palette.accentPrimary, palette.accentSecondary)),
            radius = discRadius * 0.34f,
            center = discCenter
        )
        drawCircle(
            color = palette.bgBottom,
            radius = discRadius * 0.10f,
            center = discCenter
        )

        // Seeded equalizer spectrum bars on the left / lower-left
        val barCount = if (isCompact) 5 else 9
        val barWidth = (w * if (isCompact) 0.055f else 0.028f).coerceAtLeast(2.dp.toPx())
        val barGap = barWidth * 0.75f
        val startX = if (isCompact) w * 0.12f else w * 0.08f
        val baselineY = if (isCompact) h * 0.78f else h * 0.56f
        val maxBarH = if (isCompact) h * 0.44f else h * 0.30f

        for (i in 0 until barCount) {
            val hashFactor = (((seed shr (i % 16)) xor (i * 37)) and 0xFF) / 255f
            val barH = maxBarH * (0.28f + 0.72f * hashFactor)
            val x = startX + i * (barWidth + barGap)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(palette.accentSecondary, palette.accentPrimary),
                    startY = baselineY - barH,
                    endY = baselineY
                ),
                topLeft = Offset(x, baselineY - barH),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
private fun VideoCinemaPosterCanvas(
    palette: ArtworkPaletteSpec,
    seed: Int,
    isCompact: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Diagonal prism light planes
        val tiltShift = ((seed % 5) - 2) * w * 0.04f
        val prismPlane = Path().apply {
            moveTo(w * 0.34f + tiltShift, 0f)
            lineTo(w * 0.78f + tiltShift, 0f)
            lineTo(w * 0.54f + tiltShift, h)
            lineTo(w * 0.14f + tiltShift, h)
            close()
        }
        drawPath(
            path = prismPlane,
            brush = Brush.linearGradient(
                colors = listOf(
                    palette.accentPrimary.copy(alpha = 0.24f),
                    palette.accentSecondary.copy(alpha = 0.08f)
                )
            )
        )

        // Stage spotlight glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.accentSecondary.copy(alpha = 0.34f), Color.Transparent),
                center = Offset(w * 0.62f, h * 0.44f),
                radius = maxOf(w, h) * 0.52f
            ),
            radius = maxOf(w, h) * 0.52f,
            center = Offset(w * 0.62f, h * 0.44f)
        )

        // Cinema aperture prism emblem (distinct from generic circle play button)
        val cx = w * (if (isCompact) 0.5f else 0.58f)
        val cy = h * 0.47f
        val r = minOf(w, h) * (if (isCompact) 0.27f else 0.26f)
        val outerHex = Path().apply {
            for (i in 0 until 6) {
                val angle = Math.toRadians((i * 60 - 30).toDouble())
                val px = cx + (r * cos(angle)).toFloat()
                val py = cy + (r * sin(angle)).toFloat()
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        drawPath(
            path = outerHex,
            color = palette.discSurface.copy(alpha = 0.74f)
        )
        drawPath(
            path = outerHex,
            brush = Brush.linearGradient(listOf(palette.accentPrimary, palette.accentSecondary)),
            style = Stroke(width = 1.8.dp.toPx())
        )

        // Inner prism facet triangle
        val innerR = r * 0.48f
        val innerPrism = Path().apply {
            moveTo(cx - innerR * 0.55f, cy - innerR * 0.72f)
            lineTo(cx + innerR * 0.92f, cy)
            lineTo(cx - innerR * 0.55f, cy + innerR * 0.72f)
            close()
        }
        drawPath(
            path = innerPrism,
            brush = Brush.linearGradient(listOf(palette.accentPrimary, palette.accentSecondary))
        )

        // Subtle widescreen cinema viewfinder brackets (bottom-left & top-center safe inset)
        if (!isCompact) {
            val insetX = w * 0.06f
            val insetY = h * 0.14f
            val bracketLen = minOf(w, h) * 0.09f
            val strokeColor = Color.White.copy(alpha = 0.26f)
            val stroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)

            // Bottom-left bracket
            drawLine(strokeColor, Offset(insetX, h - insetY - bracketLen), Offset(insetX, h - insetY), strokeWidth = stroke.width)
            drawLine(strokeColor, Offset(insetX, h - insetY), Offset(insetX + bracketLen, h - insetY), strokeWidth = stroke.width)

            // Subtle film frame tick marks along bottom edge
            val tickCount = 6
            for (t in 0 until tickCount) {
                val tx = w * (0.28f + t * 0.085f)
                drawLine(
                    color = palette.accentPrimary.copy(alpha = 0.30f),
                    start = Offset(tx, h - 6.dp.toPx()),
                    end = Offset(tx + 8.dp.toPx(), h - 6.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun StreamBroadcastPosterCanvas(
    palette: ArtworkPaletteSpec,
    seed: Int,
    isCompact: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Aurora horizon glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.accentPrimary.copy(alpha = 0.32f), Color.Transparent),
                center = Offset(w * 0.72f, h * 0.35f),
                radius = maxOf(w, h) * 0.56f
            ),
            radius = maxOf(w, h) * 0.56f,
            center = Offset(w * 0.72f, h * 0.35f)
        )

        // Layered smooth aurora wave ribbons across the frame
        val phaseShift = (seed % 7) * 0.45f
        for (layer in 0..2) {
            val baseY = h * (0.42f + layer * 0.14f)
            val amp = h * (0.10f - layer * 0.02f)
            val wavePath = Path().apply {
                moveTo(0f, h)
                lineTo(0f, baseY)
                val steps = 16
                for (i in 0..steps) {
                    val frac = i / steps.toFloat()
                    val x = w * frac
                    val y = baseY + sin((frac * Math.PI * 2.1 + phaseShift + layer * 0.9).toDouble()).toFloat() * amp
                    lineTo(x, y)
                }
                lineTo(w, h)
                close()
            }
            val waveColor = if (layer % 2 == 0) palette.accentPrimary else palette.accentSecondary
            drawPath(
                path = wavePath,
                color = waveColor.copy(alpha = 0.10f + layer * 0.04f)
            )
        }

        // Crisp broadcast beacon & signal arcs positioned clear of corner badges
        val beaconCenter = Offset(w * if (isCompact) 0.50f else 0.58f, h * 0.45f)
        val arcRadii = floatArrayOf(0.14f, 0.25f, 0.36f)
        arcRadii.forEachIndexed { idx, frac ->
            val r = minOf(w, h) * frac
            val alpha = 0.78f - idx * 0.22f
            drawArc(
                color = palette.accentPrimary.copy(alpha = alpha),
                startAngle = -52f,
                sweepAngle = 104f,
                useCenter = false,
                topLeft = Offset(beaconCenter.x - r, beaconCenter.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = palette.accentSecondary.copy(alpha = alpha),
                startAngle = 128f,
                sweepAngle = 104f,
                useCenter = false,
                topLeft = Offset(beaconCenter.x - r, beaconCenter.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Central prism stream core diamond
        val coreR = minOf(w, h) * (if (isCompact) 0.13f else 0.11f)
        val coreDiamond = Path().apply {
            moveTo(beaconCenter.x, beaconCenter.y - coreR)
            lineTo(beaconCenter.x + coreR, beaconCenter.y)
            lineTo(beaconCenter.x, beaconCenter.y + coreR)
            lineTo(beaconCenter.x - coreR, beaconCenter.y)
            close()
        }
        drawPath(
            path = coreDiamond,
            brush = Brush.linearGradient(listOf(palette.accentPrimary, palette.accentSecondary))
        )
    }
}
