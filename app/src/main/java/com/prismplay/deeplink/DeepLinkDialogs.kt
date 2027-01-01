package com.prismplay.deeplink

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.diagnostics.UriSanitizer
import com.prismplay.player.formatDuration
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismDialog
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlusJakartaFontFamily
import com.prismplay.ui.theme.PrismTheme

@Composable
fun DeepLinkOverlayHost(
    event: DeepLinkUiEvent,
    feedbackBanner: String?,
    onPlayNow: (List<IncomingMediaItem>) -> Unit,
    onAddToQueue: (List<IncomingMediaItem>) -> Unit,
    onImportPlaylist: (uri: String, name: String, isRemote: Boolean) -> Unit,
    onDirectPlayPlaylistStream: (uri: String, name: String, isRemote: Boolean) -> Unit,
    onConfirmAttachSubtitle: (uri: String, name: String, mimeType: String) -> Unit,
    onRetryLastLink: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = PrismTheme.colors

    // Non-blocking resolving indicator pill
    if (event is DeepLinkUiEvent.Resolving) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 56.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceElevated,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                    .testTag("deep_link_resolving_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colors.accent
                    )
                    Column {
                        Text(
                            text = event.label,
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily
                        )
                        event.sanitizedTarget?.let { target ->
                            Text(
                                text = target,
                                color = colors.textMuted,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    // Brief confirmation banner (e.g., "Added to playback queue", "Subtitle loaded")
    if (!feedbackBanner.isNullOrBlank() && event is DeepLinkUiEvent.Idle) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 56.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceElevated,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .border(1.dp, colors.success.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .testTag("deep_link_feedback_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = colors.success,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = feedbackBanner,
                        color = colors.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = PlusJakartaFontFamily,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    when (event) {
        is DeepLinkUiEvent.ConfirmPlaybackOrQueue -> {
            val first = event.items.firstOrNull() ?: return
            PrismDialog(onDismissRequest = onDismiss) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("deep_link_playback_choice_dialog"),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.accentSoft)
                                .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_link),
                                contentDescription = "External Media",
                                tint = colors.accent,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (event.items.size > 1) {
                                    "${event.items.size} Media Items Received"
                                } else {
                                    "Incoming Media Ready"
                                },
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = OutfitFontFamily
                            )
                            Text(
                                text = "Currently playing: ${event.currentlyPlayingTitle}",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceSubtle)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = first.title,
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (first.startPositionMs > 0L) {
                                PrismBadge(
                                    text = "AT ${formatDuration(first.startPositionMs)}",
                                    color = colors.accent,
                                    containerColor = colors.accentSoft
                                )
                            }
                        }
                        Text(
                            text = UriSanitizer.sanitizeUrl(first.uri),
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    PrismButton(
                        text = if (event.items.size > 1) "Play All Now" else "Play Now",
                        icon = Icons.Default.PlayArrow,
                        style = PrismButtonStyle.PRIMARY,
                        onClick = { onPlayNow(event.items) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("deep_link_play_now_button")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrismButton(
                            text = "Cancel",
                            style = PrismButtonStyle.TONAL,
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deep_link_cancel_button")
                        )
                        PrismButton(
                            text = "Add to Queue",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                            style = PrismButtonStyle.TONAL,
                            onClick = { onAddToQueue(event.items) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deep_link_add_queue_button")
                        )
                    }
                }
            }
        }

        is DeepLinkUiEvent.ConfirmPlaylistAction -> {
            PrismDialog(onDismissRequest = onDismiss) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("deep_link_playlist_dialog"),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.accentSoft)
                                .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                contentDescription = "Playlist Detected",
                                tint = colors.accent,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "M3U Playlist Detected",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = OutfitFontFamily
                            )
                            Text(
                                text = if (event.isRemote) "Remote IPTV Playlist URL" else "Local Playlist File",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceSubtle)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = event.displayName,
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = UriSanitizer.sanitizeUrl(event.uri),
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    PrismButton(
                        text = "Import into IPTV",
                        icon = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                        style = PrismButtonStyle.PRIMARY,
                        onClick = { onImportPlaylist(event.uri, event.displayName, event.isRemote) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("deep_link_import_playlist_button")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrismButton(
                            text = "Cancel",
                            style = PrismButtonStyle.TONAL,
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deep_link_playlist_cancel_button")
                        )
                        if (event.canDirectPlayAsStream) {
                            PrismButton(
                                text = "Play Stream",
                                icon = Icons.Default.PlayArrow,
                                style = PrismButtonStyle.TONAL,
                                onClick = {
                                    onDirectPlayPlaylistStream(event.uri, event.displayName, event.isRemote)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("deep_link_direct_play_m3u8_button")
                            )
                        }
                    }
                }
            }
        }

        is DeepLinkUiEvent.ConfirmSubtitleAttach -> {
            PrismDialog(onDismissRequest = onDismiss) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("deep_link_subtitle_dialog"),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.accentSoft)
                                .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_subtitles),
                                contentDescription = "External Subtitle",
                                tint = colors.accent,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "External Subtitle Ready",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = OutfitFontFamily
                            )
                            Text(
                                text = event.displayName,
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = if (!event.activeVideoTitle.isNullOrBlank()) {
                            "Load \"${event.displayName}\" onto \"${event.activeVideoTitle}\"? Existing subtitle sync delay and font styling will be preserved."
                        } else {
                            "No video is currently playing. Save \"${event.displayName}\" to apply automatically to the next video you open."
                        },
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrismButton(
                            text = "Cancel",
                            style = PrismButtonStyle.TONAL,
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deep_link_subtitle_cancel_button")
                        )
                        PrismButton(
                            text = if (!event.activeVideoTitle.isNullOrBlank()) "Apply Now" else "Use Next",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_subtitles),
                            style = PrismButtonStyle.PRIMARY,
                            onClick = {
                                onConfirmAttachSubtitle(event.uri, event.displayName, event.mimeType)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deep_link_subtitle_apply_button")
                        )
                    }
                }
            }
        }

        is DeepLinkUiEvent.ErrorDialog -> {
            PrismDialog(onDismissRequest = onDismiss) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("deep_link_error_dialog"),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.dangerSoft)
                                .border(1.dp, colors.danger.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_error_outline),
                                contentDescription = "Link Error",
                                tint = colors.danger,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Text(
                            text = event.title,
                            color = colors.textPrimary,
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = OutfitFontFamily
                        )
                    }

                    Text(
                        text = event.message,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("deep_link_error_message")
                    )

                    if (!event.sanitizedTarget.isNullOrBlank()) {
                        Text(
                            text = event.sanitizedTarget,
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceSubtle)
                                .padding(10.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrismButton(
                            text = "Dismiss",
                            style = if (event.canRetry) PrismButtonStyle.TONAL else PrismButtonStyle.PRIMARY,
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("deep_link_error_dismiss_button")
                        )
                        if (event.canRetry) {
                            PrismButton(
                                text = "Retry",
                                icon = Icons.Default.Refresh,
                                style = PrismButtonStyle.PRIMARY,
                                onClick = onRetryLastLink,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("deep_link_error_retry_button")
                            )
                        }
                    }
                }
            }
        }

        else -> Unit
    }
}
