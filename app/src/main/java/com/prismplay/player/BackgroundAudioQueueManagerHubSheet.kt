package com.prismplay.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.ui.components.LocalSheetWideLayout
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismDivider
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily

@Composable
fun BackgroundAudioQueueManagerHubSheet(
    settings: PlayerSettings,
    playerState: PlayerUiState,
    queueState: PlaybackQueueState,
    isInAppPip: Boolean,
    isMiniAudioActive: Boolean,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleInAppPip: () -> Unit,
    onEnterSystemPip: () -> Unit,
    onToggleAudioOnlyMode: () -> Unit,
    onMinimizeToMiniAudio: () -> Unit,
    onOpenPipSubtitleSettings: () -> Unit,
    onSelectQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onShuffleQueue: () -> Unit,
    onClearUpcomingQueue: () -> Unit,
    onDismiss: () -> Unit
) {
    val scrollState = rememberScrollState()
    val isWide = LocalSheetWideLayout.current
    val hasMedia = playerState.uri.isNotBlank()
    val canUseVideoPip = hasMedia && playerState.hasVideoTrack && !playerState.isAudioOnlyMode

    PrismBottomSheet(
        title = "PiP & Background Audio Hub",
        subtitle = "Floating PiP windows, background audio playback & live Up Next queue",
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true,
        scrollState = scrollState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("background_audio_queue_hub_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PlayerAdaptiveTwoPane(
                isWide = isWide,
                primaryWeight = 1f,
                secondaryWeight = 1f,
                primary = {
                    // Active Playback Card
                    PlayerSheetSectionLabel("Active Session & Multi-Window")
                    PlayerSheetCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(PlayerPalette.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(
                                        when {
                                            playerState.isAudioOnlyMode || isMiniAudioActive -> R.drawable.ic_m_headphones
                                            isInAppPip -> R.drawable.ic_m_picture_in_picture_alt
                                            hasMedia -> R.drawable.ic_m_videocam
                                            else -> R.drawable.ic_m_picture_in_picture_alt
                                        }
                                    ),
                                    contentDescription = null,
                                    tint = PlayerPalette.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (hasMedia) {
                                        playerState.title.ifBlank { "Active Media" }
                                    } else {
                                        "No active playback"
                                    },
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = OutfitFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val modeStatus = when {
                                    !hasMedia -> "Play any video or track to control PiP & queue"
                                    isInAppPip -> "Floating In-App PiP active"
                                    isMiniAudioActive -> "Mini Audio Bar active in background"
                                    playerState.isAudioOnlyMode -> "Audio-Only Background Mode"
                                    else -> "Fullscreen Player • ${playerState.playbackSpeed}x"
                                }
                                Text(
                                    text = modeStatus,
                                    color = PlayerPalette.textSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (hasMedia) {
                                PrismBadge(
                                    text = if (playerState.isPlaying) "PLAYING" else "PAUSED",
                                    color = if (playerState.isPlaying) PlayerPalette.success else PlayerPalette.textSecondary,
                                    containerColor = if (playerState.isPlaying) {
                                        PlayerPalette.success.copy(alpha = 0.16f)
                                    } else {
                                        PlayerPalette.surfaceElevated
                                    }
                                )
                            }
                        }

                        if (hasMedia) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PrismButton(
                                    text = "Prev",
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_skip_previous),
                                    style = PrismButtonStyle.TONAL,
                                    enabled = queueState.hasPrevious || playerState.currentPositionMs > PlaybackQueueLogic.RESTART_THRESHOLD_MS,
                                    onClick = onSkipPrevious,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hub_transport_prev")
                                )
                                PrismButton(
                                    text = if (playerState.isPlaying) "Pause" else "Play",
                                    icon = if (playerState.isPlaying) {
                                        ImageVector.vectorResource(R.drawable.ic_m_pause)
                                    } else {
                                        Icons.Default.PlayArrow
                                    },
                                    style = PrismButtonStyle.PRIMARY,
                                    onClick = onTogglePlayPause,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("hub_transport_play_pause")
                                )
                                PrismButton(
                                    text = "Next",
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_skip_next),
                                    style = PrismButtonStyle.TONAL,
                                    enabled = queueState.hasNext,
                                    onClick = onSkipNext,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("hub_transport_next")
                                )
                            }
                        }
                    }

                    // Multi-Window Floating PiP & Background Audio Controls
                    PlayerSheetSectionLabel("Floating PiP & Background Modes")
                    PlayerSheetCard {
                        // Row 1: In-App Floating PiP
                        HubModeActionRow(
                            title = if (isInAppPip) "Return to Full Player" else "Floating In-App PiP",
                            subtitle = if (canUseVideoPip) {
                                "Play in a draggable corner-snapping floating window inside PrismPlay"
                            } else {
                                "Available when an active video track is loaded"
                            },
                            icon = ImageVector.vectorResource(
                                if (isInAppPip) R.drawable.ic_m_open_in_full else R.drawable.ic_m_picture_in_picture_alt
                            ),
                            actionLabel = if (isInAppPip) "Expand" else "Float",
                            active = isInAppPip,
                            enabled = canUseVideoPip || isInAppPip,
                            onClick = {
                                onToggleInAppPip()
                                onDismiss()
                            },
                            testTag = "toggle_in_app_pip_button"
                        )

                        PrismDivider()

                        // Row 2: Native OS System PiP
                        HubModeActionRow(
                            title = "System Multi-Window PiP",
                            subtitle = "Float video above other apps on your home screen",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_picture_in_picture),
                            actionLabel = "System PiP",
                            active = false,
                            enabled = canUseVideoPip,
                            onClick = {
                                onDismiss()
                                onEnterSystemPip()
                            },
                            testTag = "enter_system_pip_button"
                        )

                        PrismDivider()

                        // Row 3: Background Audio-Only Mode
                        HubModeActionRow(
                            title = "Audio-Only Background Mode",
                            subtitle = if (playerState.isAudioOnlyMode) {
                                "Video renderer paused — streaming audio in background"
                            } else {
                                "Switch video to low-battery background audio playback"
                            },
                            icon = ImageVector.vectorResource(R.drawable.ic_m_headphones),
                            actionLabel = if (playerState.isAudioOnlyMode) "Audio On" else "Audio Only",
                            active = playerState.isAudioOnlyMode,
                            enabled = hasMedia,
                            onClick = onToggleAudioOnlyMode,
                            testTag = "toggle_background_audio_button"
                        )

                        PrismDivider()

                        // Row 4: Mini Audio Player Bar
                        HubModeActionRow(
                            title = "Dock Mini Audio Bar",
                            subtitle = "Keep controls docked above bottom nav while browsing library",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_music_note),
                            actionLabel = if (isMiniAudioActive) "Docked" else "Minimize",
                            active = isMiniAudioActive,
                            enabled = hasMedia && !isMiniAudioActive,
                            onClick = {
                                onMinimizeToMiniAudio()
                                onDismiss()
                            },
                            testTag = "minimize_to_mini_audio_button"
                        )

                        PrismDivider()

                        // Row 5: PiP Subtitles Styling Shortcut
                        HubModeActionRow(
                            title = "PiP Subtitle Appearance",
                            subtitle = "Font ${settings.pipSubtitleFontSize}sp • ${settings.pipSubtitleBackgroundOpacity}% backdrop",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_subtitles),
                            actionLabel = "Customize",
                            active = false,
                            enabled = true,
                            onClick = {
                                onDismiss()
                                onOpenPipSubtitleSettings()
                            },
                            testTag = "open_pip_subtitle_settings_button"
                        )
                    }
                },
                secondary = {
                    val upcomingCount = queueState.upcomingItems.size
                    val queueLabel = if (queueState.sourceLabel.isNotBlank()) {
                        "${queueState.sourceLabel} • ${queueState.items.size} items"
                    } else {
                        "${queueState.items.size} items"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerSheetSectionLabel("Background Queue ($queueLabel)")
                    }

                    PlayerSheetCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PrismButton(
                                text = "Shuffle Up Next",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_layers),
                                style = PrismButtonStyle.TONAL,
                                enabled = upcomingCount > 1,
                                onClick = onShuffleQueue,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("shuffle_queue_button")
                            )
                            PrismButton(
                                text = "Clear Up Next",
                                icon = ImageVector.vectorResource(R.drawable.ic_m_delete_sweep),
                                style = PrismButtonStyle.OUTLINED,
                                enabled = upcomingCount > 0,
                                onClick = onClearUpcomingQueue,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("clear_queue_button")
                            )
                        }

                        if (queueState.items.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No tracks queued yet. Play a folder, playlist, or media list to manage background playback order.",
                                    color = PlayerPalette.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 20.sp,
                                    fontFamily = PlusJakartaFontFamily
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                queueState.items.take(40).forEachIndexed { index, item ->
                                    val isCurrent = index == queueState.currentIndex
                                    Surface(
                                        onClick = { onSelectQueueItem(index) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isCurrent) PlayerPalette.accentSoft else PlayerPalette.surfaceElevated,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isCurrent) PlayerPalette.accent.copy(alpha = 0.7f) else PlayerPalette.border
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("queue_item_$index")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isCurrent) PlayerPalette.accent else PlayerPalette.surface
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isCurrent) {
                                                    Icon(
                                                        imageVector = Icons.Default.PlayArrow,
                                                        contentDescription = "Now playing",
                                                        tint = Color.Black,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                } else {
                                                    Text(
                                                        text = "${index + 1}",
                                                        color = PlayerPalette.textPrimary,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = JetBrainsMonoFontFamily
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.title.ifBlank { "Track ${index + 1}" },
                                                    color = if (isCurrent) PlayerPalette.accent else PlayerPalette.textPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                    fontFamily = PlusJakartaFontFamily,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val meta = buildString {
                                                    append(if (item.isAudio) "Audio" else if (item.isStream) "Stream" else "Video")
                                                    if (item.durationMs > 0L) {
                                                        append(" • ")
                                                        append(formatDuration(item.durationMs))
                                                    }
                                                }
                                                Text(
                                                    text = meta,
                                                    color = PlayerPalette.textSecondary,
                                                    fontSize = 12.sp,
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (!isCurrent) {
                                                IconButton(
                                                    onClick = { onRemoveQueueItem(index) },
                                                    modifier = Modifier.testTag("queue_remove_$index")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "Remove from queue",
                                                        tint = PlayerPalette.textSecondary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun HubModeActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    actionLabel: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (active) PlayerPalette.accentSoft else PlayerPalette.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) PlayerPalette.accent else PlayerPalette.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = PlayerPalette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = OutfitFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = PlayerPalette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        PrismButton(
            text = actionLabel,
            style = if (active) PrismButtonStyle.PRIMARY else PrismButtonStyle.TONAL,
            enabled = enabled,
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier.testTag(testTag)
        )
    }
}

