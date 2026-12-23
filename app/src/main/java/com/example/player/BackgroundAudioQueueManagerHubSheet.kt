package com.example.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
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
import com.example.data.preferences.PlayerSettings
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismBottomSheet
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismDivider
import com.example.ui.components.PrismSlider
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismTheme

@Composable
fun BackgroundAudioQueueManagerHubSheet(
    settings: PlayerSettings,
    queueItems: List<String> = emptyList(),
    currentQueueIndex: Int = 0,
    isPipActive: Boolean = false,
    onToggleBackgroundAudio: (Boolean) -> Unit,
    onToggleInAppPip: (Boolean) -> Unit,
    onSelectQueueItem: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onShuffleQueue: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    val scrollState = rememberScrollState()

    PrismBottomSheet(
        title = "Background Audio & PiP Queue Hub",
        subtitle = "Multi-window floating PiP, background queue & audio persistence",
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
            // Mode Status Section
            PlayerSheetSectionLabel("Playback Persistence & PiP Modes")
            PrismCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Background Audio Service",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = OutfitFontFamily
                            )
                            Text(
                                text = "Keep playing audio when switching apps or locking screen",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                        PrismButton(
                            text = if (settings.keepScreenAwake) "Enabled" else "Standard",
                            style = if (settings.keepScreenAwake) PrismButtonStyle.PRIMARY else PrismButtonStyle.TONAL,
                            onClick = { onToggleBackgroundAudio(!settings.keepScreenAwake) },
                            modifier = Modifier.testTag("toggle_background_audio_button")
                        )
                    }

                    PrismDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Floating In-App PiP Window",
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = OutfitFontFamily
                            )
                            Text(
                                text = "Minimize video into floating draggable window on back press",
                                color = colors.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                        PrismButton(
                            text = if (isPipActive) "Active" else "Ready",
                            style = PrismButtonStyle.TONAL,
                            onClick = { onToggleInAppPip(!isPipActive) },
                            modifier = Modifier.testTag("toggle_in_app_pip_button")
                        )
                    }
                }
            }

            // Queue Management Section
            PlayerSheetSectionLabel("Background Queue Management (${queueItems.size} tracks)")
            PrismCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Up Next Playback Queue",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OutfitFontFamily
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrismButton(
                                text = "Shuffle",
                                style = PrismButtonStyle.OUTLINED,
                                onClick = onShuffleQueue,
                                modifier = Modifier.testTag("shuffle_queue_button")
                            )
                            PrismButton(
                                text = "Clear",
                                style = PrismButtonStyle.TONAL,
                                onClick = onClearQueue,
                                modifier = Modifier.testTag("clear_queue_button")
                            )
                        }
                    }

                    if (queueItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No items currently queued in background",
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            queueItems.forEachIndexed { index, itemTitle ->
                                val isCurrent = index == currentQueueIndex
                                Surface(
                                    onClick = { onSelectQueueItem(index) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isCurrent) colors.accentSoft else colors.surfaceSubtle,
                                    border = BorderStroke(1.dp, if (isCurrent) colors.accent else colors.borderSubtle),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("queue_item_$index")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(if (isCurrent) colors.accent else colors.surfaceElevated),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isCurrent) {
                                                Icon(
                                                    imageVector = Icons.Default.PlayArrow,
                                                    contentDescription = null,
                                                    tint = colors.surfaceElevated,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = "${index + 1}",
                                                    color = colors.textPrimary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = JetBrainsMonoFontFamily
                                                )
                                            }
                                        }
                                        Text(
                                            text = itemTitle,
                                            color = if (isCurrent) colors.accent else colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                            fontFamily = PlusJakartaFontFamily,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
