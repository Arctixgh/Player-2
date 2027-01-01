package com.prismplay.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.streaming.MediaFormatDetector
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PrismTheme
import java.util.Locale

internal data class ParsedClipboardStream(
    val url: String,
    val protocolLabel: String,
    val suggestedTitle: String
)

private val STREAM_URL_EXTRACT_REGEX =
    Regex("""(?i)\b((?:https?|rtsp|rtmp|mms|udp|rtp)://[^\s<>"'\[\]{}|\\^`]+)""")

private val SUPPORTED_STREAM_SCHEMES =
    setOf("http", "https", "rtsp", "rtmp", "mms", "udp", "rtp")

/**
 * Extracts and validates the first stream URL candidate from raw clipboard text.
 * Handles copied messages with surrounding text, whitespace, or trailing punctuation.
 */
internal fun parseClipboardStreamCandidate(rawText: String?): ParsedClipboardStream? {
    if (rawText.isNullOrBlank()) return null
    val match = STREAM_URL_EXTRACT_REGEX.find(rawText.trim()) ?: return null
    val cleanUrl = match.groupValues[1]
        .trimEnd('.', ',', ';', ')', ']', '"', '\'', '!')
    if (cleanUrl.length < 8) return null

    val parsedUri = runCatching { Uri.parse(cleanUrl) }.getOrNull() ?: return null
    val scheme = parsedUri.scheme?.lowercase(Locale.US) ?: return null
    if (scheme !in SUPPORTED_STREAM_SCHEMES) return null

    val hasValidTarget = !parsedUri.host.isNullOrBlank() ||
        ((scheme == "udp" || scheme == "rtp") && !parsedUri.authority.isNullOrBlank())
    if (!hasValidTarget) return null

    val protocol = resolveStreamProtocolLabel(cleanUrl)
    val inferredTitle = MediaFormatDetector.inferFriendlyTitleFromUrl(
        url = cleanUrl,
        fallback = "Network Stream"
    )
    return ParsedClipboardStream(
        url = cleanUrl,
        protocolLabel = protocol,
        suggestedTitle = inferredTitle
    )
}

/**
 * Resolves the stream protocol badge label from a clipboard URL or current input string.
 */
internal fun resolveStreamProtocolLabel(url: String): String {
    val trimmed = url.trim().lowercase(Locale.US)
    return when {
        trimmed.contains(".m3u8") || trimmed.contains("hls") -> "HLS"
        trimmed.contains(".mpd") || trimmed.contains("dash") -> "DASH"
        trimmed.contains(".ism") -> "SMOOTH"
        trimmed.startsWith("rtsp://") || trimmed.contains("rtsp://") -> "RTSP"
        trimmed.startsWith("rtmp://") || trimmed.contains("rtmp://") -> "RTMP"
        trimmed.startsWith("mms://") || trimmed.contains("mms://") -> "MMS"
        trimmed.startsWith("udp://") -> "UDP"
        trimmed.startsWith("rtp://") -> "RTP"
        trimmed.contains(".mp4") -> "MP4"
        trimmed.contains(".mkv") -> "MKV"
        trimmed.contains(".ts") -> "MPEG-TS"
        trimmed.contains("http") -> "STREAM"
        else -> "URL"
    }
}

/**
 * Produces a concise single-line URL label (host + tail path) for compact recent chips.
 */
internal fun formatCompactStreamUrl(url: String): String {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return ""
    val withoutScheme = trimmed.substringAfter("://", trimmed)
    val parsed = runCatching { Uri.parse(trimmed) }.getOrNull()
    val host = parsed?.host?.takeIf { it.isNotBlank() }
    val path = parsed?.path?.takeIf { it.isNotBlank() && it != "/" }
    val compact = when {
        host != null && path != null -> {
            if (host.length + path.length <= 34) {
                "$host$path"
            } else {
                val tail = path.substringAfterLast('/')
                if (tail.isNotBlank() && host.length + tail.length + 5 <= 38) {
                    "$host/.../$tail"
                } else {
                    withoutScheme
                }
            }
        }
        else -> withoutScheme
    }
    return compact
}

/**
 * Smart Paste-and-Play banner card that appears whenever the clipboard contains
 * a valid network URL, allowing instant one-tap paste and play with an animated
 * protocol badge (fade-in + smooth pulse).
 */
@Composable
internal fun SmartPastePlayCard(
    clipboardText: String,
    onPlayClipboard: (ParsedClipboardStream) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val reducedMotion = PrismTheme.prefersReducedMotion
    val parsed = remember(clipboardText) { parseClipboardStreamCandidate(clipboardText) }
    var lastDetected by remember { mutableStateOf<ParsedClipboardStream?>(null) }
    if (parsed != null) {
        lastDetected = parsed
    }
    val displayStream = parsed ?: lastDetected

    AnimatedVisibility(
        visible = parsed != null,
        enter = fadeIn(
            animationSpec = tween(
                durationMillis = PrismTheme.motion.duration(PrismTheme.motion.EmphasizedMs, reducedMotion),
                easing = FastOutSlowInEasing
            )
        ) + expandVertically(
            animationSpec = tween(
                durationMillis = PrismTheme.motion.duration(PrismTheme.motion.EmphasizedMs, reducedMotion),
                easing = FastOutSlowInEasing
            )
        ),
        exit = fadeOut(
            animationSpec = tween(
                durationMillis = PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion)
            )
        ) + shrinkVertically(
            animationSpec = tween(
                durationMillis = PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion)
            )
        ),
        modifier = modifier
    ) {
        val activeStream = displayStream ?: return@AnimatedVisibility

        val badgeRevealState = remember(activeStream.url) {
            MutableTransitionState(reducedMotion).apply { targetState = true }
        }

        val pulseAlpha: Float
        val pulseScale: Float
        if (reducedMotion) {
            pulseAlpha = 1f
            pulseScale = 1f
        } else {
            val pulseTransition = rememberInfiniteTransition(label = "protocol_badge_pulse")
            val animatedAlpha by pulseTransition.animateFloat(
                initialValue = 0.45f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "protocol_badge_pulse_alpha"
            )
            val animatedScale by pulseTransition.animateFloat(
                initialValue = 1.0f,
                targetValue = 1.045f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "protocol_badge_pulse_scale"
            )
            pulseAlpha = animatedAlpha
            pulseScale = animatedScale
        }

        Surface(
            onClick = { onPlayClipboard(activeStream) },
            shape = RoundedCornerShape(16.dp),
            color = colors.surfaceElevated,
            border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("smart_paste_play_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.accentSoft,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_content_paste),
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AnimatedVisibility(
                            visibleState = badgeRevealState,
                            enter = fadeIn(
                                animationSpec = tween(
                                    durationMillis = PrismTheme.motion.duration(PrismTheme.motion.EmphasizedMs, reducedMotion),
                                    easing = FastOutSlowInEasing
                                )
                            ) + scaleIn(
                                initialScale = if (reducedMotion) 1f else 0.86f,
                                animationSpec = tween(
                                    durationMillis = PrismTheme.motion.duration(PrismTheme.motion.EmphasizedMs, reducedMotion),
                                    easing = FastOutSlowInEasing
                                )
                            ),
                            exit = fadeOut(
                                animationSpec = tween(
                                    durationMillis = PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion)
                                )
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .graphicsLayer {
                                        scaleX = pulseScale
                                        scaleY = pulseScale
                                    }
                                    .clip(RoundedCornerShape(7.dp))
                                    .border(
                                        width = 1.dp,
                                        color = colors.accent.copy(alpha = 0.55f * pulseAlpha),
                                        shape = RoundedCornerShape(7.dp)
                                    )
                                    .testTag("smart_paste_protocol_badge")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .background(colors.accentSoft)
                                        .padding(start = 6.dp, end = 2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(colors.accent.copy(alpha = pulseAlpha))
                                    )
                                    PrismBadge(
                                        text = activeStream.protocolLabel,
                                        color = colors.accent,
                                        containerColor = colors.accentSoft
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Clipboard Stream Ready",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = formatCompactStreamUrl(activeStream.url),
                        color = colors.textPrimary,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Paste and Play",
                            tint = colors.onAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Play",
                            color = colors.onAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OutfitFontFamily
                        )
                    }
                }
            }
        }
    }
}
