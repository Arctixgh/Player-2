package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.PrismBadge
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PrismTheme

/**
 * Resolves the stream protocol badge label from a clipboard URL or current input string.
 */
internal fun resolveStreamProtocolLabel(url: String): String {
    val trimmed = url.trim().lowercase(java.util.Locale.US)
    return when {
        trimmed.contains(".m3u8") || trimmed.contains("hls") -> "HLS"
        trimmed.contains(".mpd") || trimmed.contains("dash") -> "DASH"
        trimmed.contains("rtsp://") -> "RTSP"
        trimmed.contains(".mp4") -> "MP4"
        trimmed.contains(".mkv") -> "MKV"
        trimmed.contains(".ts") -> "MPEG-TS"
        trimmed.contains("rtmp://") -> "RTMP"
        trimmed.contains("http") -> "STREAM"
        else -> "URL"
    }
}

/**
 * Smart Paste-and-Play banner card that appears whenever the clipboard contains
 * a valid network URL, allowing instant one-tap paste and play with protocol badge.
 */
@Composable
internal fun SmartPastePlayCard(
    clipboardText: String,
    onPlayClipboard: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors
    val trimmed = clipboardText.trim()
    if (trimmed.length < 8 || (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true) && !trimmed.startsWith("rtsp://", ignoreCase = true) && !trimmed.startsWith("rtmp://", ignoreCase = true))) {
        return
    }

    val protocolLabel = rememberStreamProtocolLabel(trimmed)
    val displayTitle = trimmed.substringAfterLast("/").substringBefore("?").ifBlank { trimmed }

    Surface(
        onClick = { onPlayClipboard(trimmed) },
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceElevated,
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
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
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PrismBadge(
                        text = protocolLabel,
                        color = colors.accent,
                        containerColor = colors.accentSoft
                    )
                    Text(
                        text = "Clipboard Stream Ready",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = OutfitFontFamily
                    )
                }
                Text(
                    text = displayTitle,
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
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

private fun rememberStreamProtocolLabel(url: String): String = resolveStreamProtocolLabel(url)
