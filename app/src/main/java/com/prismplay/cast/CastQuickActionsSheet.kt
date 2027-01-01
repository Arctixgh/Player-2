package com.prismplay.cast

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.player.PlayerAdaptiveTwoPane
import com.prismplay.player.PlayerOptionChip
import com.prismplay.player.PlayerSheetCard
import com.prismplay.player.PlayerSheetSectionLabel
import com.prismplay.player.formatDuration
import com.prismplay.ui.components.LocalSheetWideLayout
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismSlider
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily
import kotlin.math.roundToInt

/**
 * Focused TV Casting & Wireless Sync quick-actions sheet designed for portrait & landscape phones.
 * Provides 1-tap remote playback transport, TV volume/mute control, protocol & disconnect mode
 * quick-switchers, and direct receiver scan/switch shortcuts.
 */
@Composable
fun CastQuickActionsSheet(
    castState: CastPlaybackUiState,
    preferredProtocol: CastProtocolPreference,
    disconnectBehavior: CastDisconnectBehavior,
    hasActiveMedia: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSelectPreferredProtocol: (CastProtocolPreference) -> Unit,
    onSelectDisconnectBehavior: (CastDisconnectBehavior) -> Unit,
    onRefreshDiscovery: () -> Unit,
    onOpenDevicePicker: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenDiagnostics: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val isWide = LocalSheetWideLayout.current
    val scrollState = rememberScrollState()
    val activeDevice = castState.activeDevice
    val isCasting = castState.isCastingActive && activeDevice != null

    var lastNonZeroVolume by remember { mutableFloatStateOf(0.75f) }
    val effectiveVolume = castState.volumePercent.coerceIn(0f, 1f)
    if (effectiveVolume > 0.02f && !castState.isMuted) {
        lastNonZeroVolume = effectiveVolume
    }
    val volumeMuted = castState.isMuted || effectiveVolume <= 0.01f

    val subtitleText = when {
        isCasting && activeDevice != null -> "${activeDevice.name} (${activeDevice.protocol.badge}) • ${castState.connectionState.label}"
        castState.wifiConnected -> "Wireless LAN ready • ${castState.discoveredDevices.size} TV(s) discovered"
        else -> "Connect to Wi-Fi to control Chromecast & DLNA receivers"
    }

    PrismBottomSheet(
        title = "Cast Quick Controls",
        subtitle = subtitleText,
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true,
        scrollState = scrollState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cast_quick_actions_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PlayerAdaptiveTwoPane(
                isWide = isWide,
                primaryWeight = 1f,
                secondaryWeight = 1f,
                primary = {
                    PlayerSheetSectionLabel("TV Session & Transport")
                    Box(modifier = Modifier.fillMaxWidth().testTag("cast_quick_session_card")) {
                        PlayerSheetCard(accentBorder = false) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isCasting) PlayerPalette.accentSoft
                                        else if (!castState.wifiConnected) PlayerPalette.warning.copy(alpha = 0.16f)
                                        else PlayerPalette.surfaceElevated
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(
                                        when {
                                            !castState.wifiConnected -> R.drawable.ic_m_wifi_off
                                            isCasting -> R.drawable.ic_m_cast_connected
                                            else -> R.drawable.ic_m_cast
                                        }
                                    ),
                                    contentDescription = null,
                                    tint = when {
                                        !castState.wifiConnected -> PlayerPalette.warning
                                        isCasting -> PlayerPalette.accent
                                        else -> PlayerPalette.textSecondary
                                    },
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeDevice?.name ?: if (castState.wifiConnected) "Standby on Wi-Fi" else "Wi-Fi Offline",
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = OutfitFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val netLine = buildString {
                                    append(castState.localHostIp?.let { "LAN $it" } ?: "No LAN IP")
                                    append(" • ")
                                    append(castState.serverStatus.displaySummary())
                                }
                                Text(
                                    text = netLine,
                                    color = PlayerPalette.textSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            PrismBadge(
                                text = when {
                                    !castState.wifiConnected -> "OFFLINE"
                                    isCasting -> activeDevice?.protocol?.badge ?: "CAST"
                                    castState.isDiscovering -> "SCAN"
                                    else -> "READY"
                                },
                                color = when {
                                    !castState.wifiConnected -> PlayerPalette.warning
                                    isCasting -> PlayerPalette.accent
                                    else -> PlayerPalette.success
                                },
                                containerColor = when {
                                    !castState.wifiConnected -> PlayerPalette.warning.copy(alpha = 0.16f)
                                    isCasting -> PlayerPalette.accentSoft
                                    else -> PlayerPalette.success.copy(alpha = 0.16f)
                                }
                            )
                        }

                        if (isCasting && castState.castMediaTitle.isNotBlank()) {
                            Text(
                                text = castState.castMediaTitle,
                                color = PlayerPalette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isCasting && !castState.isLiveStream && castState.durationMs > 0L) {
                            val progress = (castState.positionMs.toFloat() / castState.durationMs.toFloat()).coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = PlayerPalette.accent,
                                    trackColor = PlayerPalette.border,
                                    strokeCap = StrokeCap.Round
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = formatDuration(castState.positionMs),
                                        color = PlayerPalette.textSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                    Text(
                                        text = formatDuration(castState.durationMs),
                                        color = PlayerPalette.textMuted,
                                        fontSize = 12.sp,
                                        fontFamily = JetBrainsMonoFontFamily
                                    )
                                }
                            }
                        } else if (isCasting && castState.isLiveStream) {
                            Text(
                                text = "LIVE STREAM • ${castState.connectionState.label}",
                                color = PlayerPalette.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                        }
                    }

                    // Remote Transport Controls
                    Box(modifier = Modifier.fillMaxWidth().testTag("cast_quick_transport_card")) {
                        PlayerSheetCard {
                        if (isCasting) {
                            val seekEnabled = castState.supportsSeek && !castState.isLiveStream
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CastTransportPillButton(
                                    label = "-15s",
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_replay10),
                                    contentDescription = "Rewind 15 seconds on TV",
                                    enabled = seekEnabled,
                                    primary = false,
                                    onClick = { onSeekBy(-15_000L) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cast_quick_rewind_button")
                                )

                                CastTransportPillButton(
                                    label = if (castState.isPlaying) "Pause" else "Play",
                                    icon = if (castState.isPlaying) {
                                        ImageVector.vectorResource(R.drawable.ic_m_pause)
                                    } else {
                                        Icons.Default.PlayArrow
                                    },
                                    contentDescription = if (castState.isPlaying) "Pause TV playback" else "Resume TV playback",
                                    enabled = true,
                                    primary = true,
                                    onClick = onTogglePlayPause,
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("cast_quick_play_pause_button")
                                )

                                CastTransportPillButton(
                                    label = "+15s",
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_forward10),
                                    contentDescription = "Forward 15 seconds on TV",
                                    enabled = seekEnabled,
                                    primary = false,
                                    onClick = { onSeekBy(15_000L) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cast_quick_forward_button")
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (hasActiveMedia) "Ready to cast active media" else "Open any video or channel to cast",
                                        color = PlayerPalette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = PlusJakartaFontFamily
                                    )
                                    Text(
                                        text = "${castState.discoveredDevices.size} receiver(s) cached on Wi-Fi",
                                        color = PlayerPalette.textSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = PlusJakartaFontFamily
                                    )
                                }
                                PrismButton(
                                    text = "Pick TV",
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_cast),
                                    style = PrismButtonStyle.PRIMARY,
                                    onClick = {
                                        onDismiss()
                                        onOpenDevicePicker()
                                    },
                                    modifier = Modifier.testTag("cast_quick_pick_tv_idle_button")
                                )
                            }
                        }
                        }
                    }

                    // TV Audio & Remote Volume
                    PlayerSheetSectionLabel("TV Volume & Audio Sync")
                    Box(modifier = Modifier.fillMaxWidth().testTag("cast_quick_volume_card")) {
                        PlayerSheetCard {
                        val volumeInteractive = isCasting && castState.supportsRemoteVolume
                        val volPercentInt = (effectiveVolume * 100f).roundToInt().coerceIn(0, 100)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(
                                        if (volumeMuted) R.drawable.ic_m_volume_off else R.drawable.ic_m_volume_up
                                    ),
                                    contentDescription = null,
                                    tint = if (volumeInteractive && !volumeMuted) PlayerPalette.accent else PlayerPalette.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "TV Receiver Volume",
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = PlusJakartaFontFamily
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (volumeMuted) "MUTED" else "$volPercentInt%",
                                    color = if (volumeInteractive) PlayerPalette.accent else PlayerPalette.textMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                                Surface(
                                    onClick = {
                                        val targetVol = if (volumeMuted) {
                                            lastNonZeroVolume.coerceIn(0.25f, 1f)
                                        } else {
                                            0f
                                        }
                                        onVolumeChange(targetVol)
                                    },
                                    enabled = volumeInteractive,
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (volumeMuted && volumeInteractive) {
                                        PlayerPalette.warning.copy(alpha = 0.16f)
                                    } else {
                                        PlayerPalette.surfaceElevated
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (volumeMuted && volumeInteractive) {
                                            PlayerPalette.warning.copy(alpha = 0.5f)
                                        } else {
                                            PlayerPalette.border
                                        }
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("cast_quick_mute_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Text(
                                            text = if (volumeMuted) "Unmute" else "Mute",
                                            color = if (!volumeInteractive) {
                                                PlayerPalette.textMuted
                                            } else if (volumeMuted) {
                                                PlayerPalette.warning
                                            } else {
                                                PlayerPalette.textPrimary
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = PlusJakartaFontFamily
                                        )
                                    }
                                }
                            }
                        }

                        PrismSlider(
                            value = effectiveVolume,
                            onValueChange = { next ->
                                if (volumeInteractive) {
                                    onVolumeChange(next.coerceIn(0f, 1f))
                                }
                            },
                            accentColor = if (volumeInteractive) PlayerPalette.accent else PlayerPalette.textMuted,
                            trackColor = PlayerPalette.border,
                            modifier = Modifier.testTag("cast_quick_volume_slider")
                        )

                        if (!volumeInteractive) {
                            Text(
                                text = if (!isCasting) {
                                    "Connect to a Chromecast or RenderingControl-capable DLNA TV to adjust remote volume."
                                } else {
                                    "This receiver does not expose remote volume; use your TV remote."
                                },
                                color = PlayerPalette.textMuted,
                                fontSize = 12.sp,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                        }
                    }
                },
                secondary = {
                    PlayerSheetSectionLabel("Wireless Sync & Disconnect")
                    Box(modifier = Modifier.fillMaxWidth().testTag("cast_quick_protocol_card")) {
                        PlayerSheetCard {
                        Text(
                            text = "Discovery Priority",
                            color = PlayerPalette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CastProtocolPreference.entries.forEach { pref ->
                                PlayerOptionChip(
                                    label = pref.shortLabel,
                                    selected = preferredProtocol == pref,
                                    onClick = { onSelectPreferredProtocol(pref) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cast_quick_protocol_${pref.id}")
                                )
                            }
                        }
                        Text(
                            text = preferredProtocol.description,
                            color = PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily
                        )
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth().testTag("cast_quick_disconnect_mode_card")) {
                        PlayerSheetCard {
                        Text(
                            text = "On Disconnect Behavior",
                            color = PlayerPalette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = OutfitFontFamily
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CastDisconnectBehavior.entries.forEach { behavior ->
                                PlayerOptionChip(
                                    label = behavior.shortLabel,
                                    selected = disconnectBehavior == behavior,
                                    onClick = { onSelectDisconnectBehavior(behavior) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cast_quick_disconnect_behavior_${behavior.id}")
                                )
                            }
                        }
                        Text(
                            text = disconnectBehavior.description,
                            color = PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = PlusJakartaFontFamily
                        )
                        }
                    }

                    PlayerSheetSectionLabel("Quick Receiver Actions")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrismButton(
                            text = if (isCasting) "Switch TV" else "Devices",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_cast),
                            style = PrismButtonStyle.TONAL,
                            onClick = {
                                onDismiss()
                                onOpenDevicePicker()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cast_quick_switch_tv_button")
                        )
                        PrismButton(
                            text = if (castState.isDiscovering) "Scanning…" else "Scan Wi-Fi",
                            icon = Icons.Default.Refresh,
                            style = PrismButtonStyle.TONAL,
                            onClick = onRefreshDiscovery,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cast_quick_scan_button")
                        )
                    }

                    if (isCasting) {
                        PrismButton(
                            text = "Disconnect ${activeDevice?.name.orEmpty()}".trim(),
                            icon = ImageVector.vectorResource(R.drawable.ic_m_power_settings_new),
                            style = PrismButtonStyle.DESTRUCTIVE,
                            onClick = {
                                onDisconnect()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cast_quick_disconnect_button")
                        )
                    } else if (onOpenDiagnostics != null) {
                        PrismButton(
                            text = "Open Cast Diagnostics",
                            icon = ImageVector.vectorResource(R.drawable.ic_m_analytics),
                            style = PrismButtonStyle.OUTLINED,
                            onClick = {
                                onDismiss()
                                onOpenDiagnostics()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cast_quick_diagnostics_button")
                        )
                    }
                }
            )

            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun CastTransportPillButton(
    label: String,
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = when {
            !enabled -> PlayerPalette.surfaceElevated.copy(alpha = 0.45f)
            primary -> PlayerPalette.accent
            else -> PlayerPalette.surfaceElevated
        },
        border = BorderStroke(
            width = 1.dp,
            color = when {
                !enabled -> PlayerPalette.border.copy(alpha = 0.5f)
                primary -> PlayerPalette.accent
                else -> PlayerPalette.borderStrong
            }
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = when {
                    !enabled -> PlayerPalette.textMuted
                    primary -> PlayerPalette.onAccent
                    else -> PlayerPalette.textPrimary
                },
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = when {
                    !enabled -> PlayerPalette.textMuted
                    primary -> PlayerPalette.onAccent
                    else -> PlayerPalette.textPrimary
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
