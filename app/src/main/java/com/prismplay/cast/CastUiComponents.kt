package com.prismplay.cast

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.player.PlayerOptionChip
import com.prismplay.player.formatDuration
import com.prismplay.ui.components.LocalSheetWideLayout
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily

private enum class CastPickerFilter(val id: String, val label: String) {
    ALL("all", "All TVs"),
    CHROMECAST("chromecast", "Chromecast"),
    DLNA("dlna", "DLNA / UPnP")
}

@Composable
fun CastDevicePickerDialog(
    castState: CastPlaybackUiState,
    preferredProtocol: CastProtocolPreference,
    compatibilityResult: CastCompatibilityResult?,
    mediaTitle: String,
    onSelectDevice: (CastDevice) -> Unit,
    onDisconnect: () -> Unit,
    onRefreshDiscovery: () -> Unit,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onOpenQuickActions: (() -> Unit)? = null
) {
    val isWide = LocalSheetWideLayout.current
    val castDevices = castState.discoveredDevices.filter { it.protocol == CastProtocol.CHROMECAST }
    val dlnaDevices = castState.discoveredDevices.filter { it.protocol == CastProtocol.DLNA }
    val activeDevice = castState.activeDevice
    val mediaBlocked = compatibilityResult is CastCompatibilityResult.Blocked
    var selectedFilterId by rememberSaveable { mutableStateOf(CastPickerFilter.ALL.id) }
    val selectedFilter = CastPickerFilter.entries.firstOrNull { it.id == selectedFilterId } ?: CastPickerFilter.ALL

    val orderedProtocols = if (preferredProtocol == CastProtocolPreference.DLNA_FIRST) {
        listOf(CastProtocol.DLNA, CastProtocol.CHROMECAST)
    } else {
        listOf(CastProtocol.CHROMECAST, CastProtocol.DLNA)
    }
    val visibleProtocols = when (selectedFilter) {
        CastPickerFilter.ALL -> orderedProtocols
        CastPickerFilter.CHROMECAST -> listOf(CastProtocol.CHROMECAST)
        CastPickerFilter.DLNA -> listOf(CastProtocol.DLNA)
    }

    PrismBottomSheet(
        title = "Cast to TV",
        subtitle = mediaTitle.ifBlank { "Chromecast & DLNA receivers on your Wi-Fi" },
        onDismiss = onDismiss,
        darkSurface = true,
        scrollable = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cast_device_picker_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Streamlined Wireless Discovery Header Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PlayerPalette.surfaceElevated,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (castState.isCastingActive) {
                        PlayerPalette.accent.copy(alpha = 0.5f)
                    } else {
                        PlayerPalette.borderStrong
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cast_picker_header_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    PlayerPalette.accentSoft.copy(alpha = 0.55f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (castState.isCastingActive) {
                                PlayerPalette.accent.copy(alpha = 0.22f)
                            } else {
                                PlayerPalette.surface
                            },
                            border = BorderStroke(
                                1.dp,
                                if (castState.isCastingActive) PlayerPalette.accent.copy(alpha = 0.55f) else PlayerPalette.border
                            ),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (castState.isDiscovering) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = PlayerPalette.accent,
                                        strokeWidth = 2.2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(
                                            when {
                                                !castState.wifiConnected -> R.drawable.ic_m_wifi_off
                                                castState.isCastingActive -> R.drawable.ic_m_cast_connected
                                                else -> R.drawable.ic_m_cast
                                            }
                                        ),
                                        contentDescription = null,
                                        tint = when {
                                            !castState.wifiConnected -> PlayerPalette.warning
                                            castState.isCastingActive -> PlayerPalette.accent
                                            else -> PlayerPalette.textSecondary
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    !castState.wifiConnected -> "Wi-Fi Disconnected"
                                    castState.isDiscovering -> "Scanning Wi-Fi for TVs…"
                                    castState.discoveredDevices.isEmpty() -> "No Receivers Found"
                                    else -> "${castState.discoveredDevices.size} TV Receiver(s) Ready"
                                },
                                color = PlayerPalette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val lanLabel = castState.localHostIp?.let { "LAN $it" } ?: "Wi-Fi Required"
                            Text(
                                text = "$lanLabel • ${castState.serverStatus.displaySummary()}",
                                color = PlayerPalette.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            onClick = onRefreshDiscovery,
                            shape = RoundedCornerShape(12.dp),
                            color = PlayerPalette.accentSoft,
                            border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cast_picker_refresh_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh TV scan",
                                    tint = PlayerPalette.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (castState.isDiscovering) "Scanning" else "Scan",
                                    color = PlayerPalette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = PlusJakartaFontFamily
                                )
                            }
                        }

                        Surface(
                            onClick = onDismiss,
                            shape = CircleShape,
                            color = PlayerPalette.overlayPill,
                            border = BorderStroke(1.dp, PlayerPalette.border),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(40.dp)
                                .testTag("cast_picker_close_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Cast picker",
                                    tint = PlayerPalette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Protocol filter chips + optional Quick Controls pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CastPickerFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                CastPickerFilter.ALL -> castState.discoveredDevices.size
                                CastPickerFilter.CHROMECAST -> castDevices.size
                                CastPickerFilter.DLNA -> dlnaDevices.size
                            }
                            val label = if (count > 0) "${filter.label} ($count)" else filter.label
                            PlayerOptionChip(
                                label = label,
                                selected = selectedFilter == filter,
                                onClick = { selectedFilterId = filter.id },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cast_picker_filter_${filter.id}")
                            )
                        }

                        if (onOpenQuickActions != null) {
                            Surface(
                                onClick = {
                                    onDismiss()
                                    onOpenQuickActions()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = PlayerPalette.surface,
                                border = BorderStroke(1.dp, PlayerPalette.borderStrong),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("cast_picker_quick_actions_button")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_tune),
                                        contentDescription = "Open Cast quick controls",
                                        tint = PlayerPalette.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active connected TV banner
            if (activeDevice != null && castState.isCastingActive) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PlayerPalette.accentSoft,
                    border = BorderStroke(1.2.dp, PlayerPalette.accent.copy(alpha = 0.72f)),
                    modifier = Modifier.testTag("cast_picker_active_device_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = PlayerPalette.accent.copy(alpha = 0.22f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_cast_connected),
                                        contentDescription = "Connected TV",
                                        tint = PlayerPalette.accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = activeDevice.name,
                                        color = PlayerPalette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    CastProtocolBadge(protocol = activeDevice.protocol)
                                }
                                Text(
                                    text = "${castState.connectionState.label} • ${castState.castMediaTitle.ifBlank { mediaTitle }}",
                                    color = PlayerPalette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onOpenQuickActions != null) {
                                PrismButton(
                                    text = "Quick Controls",
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_tune),
                                    style = PrismButtonStyle.TONAL,
                                    onClick = {
                                        onDismiss()
                                        onOpenQuickActions()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cast_picker_active_controls_button")
                                )
                            }
                            PrismButton(
                                text = "Disconnect",
                                style = PrismButtonStyle.DESTRUCTIVE,
                                onClick = onDisconnect,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cast_picker_disconnect_button")
                            )
                        }
                    }
                }
            }

            // Wi-Fi offline warning
            if (!castState.wifiConnected) {
                CastFeedbackBanner(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_wifi_off),
                    title = "Wi-Fi Network Required",
                    message = "Connect your Android device and TV to the same Wi-Fi network to discover Chromecast and DLNA receivers.",
                    tint = PlayerPalette.warning,
                    modifier = Modifier.testTag("cast_picker_wifi_warning")
                )
            }

            // Error / notice banner
            if (!castState.errorMessage.isNullOrBlank()) {
                CastFeedbackBanner(
                    icon = ImageVector.vectorResource(R.drawable.ic_m_warning_amber),
                    title = "Casting Issue",
                    message = castState.errorMessage,
                    tint = PlayerPalette.danger,
                    actionLabel = "Dismiss",
                    onAction = onClearError,
                    modifier = Modifier.testTag("cast_picker_error_banner")
                )
            } else if (!castState.noticeMessage.isNullOrBlank()) {
                CastFeedbackBanner(
                    icon = Icons.Default.Info,
                    title = "Notice",
                    message = castState.noticeMessage,
                    tint = PlayerPalette.warning,
                    actionLabel = "Dismiss",
                    onAction = onClearError,
                    modifier = Modifier.testTag("cast_picker_notice_banner")
                )
            }

            // Media compatibility summary
            when (compatibilityResult) {
                is CastCompatibilityResult.Blocked -> {
                    CastFeedbackBanner(
                        icon = ImageVector.vectorResource(R.drawable.ic_m_warning_amber),
                        title = "Media Cannot Be Cast",
                        message = compatibilityResult.userMessage,
                        tint = PlayerPalette.danger,
                        modifier = Modifier.testTag("cast_picker_blocked_banner")
                    )
                }
                is CastCompatibilityResult.Compatible -> {
                    val isAdaptive = compatibilityResult.resolvedMimeType == "application/x-mpegURL" ||
                        compatibilityResult.resolvedMimeType == "application/dash+xml"
                    val dlnaOnlyPresent = castDevices.isEmpty() && dlnaDevices.isNotEmpty()
                    val deliveryText = when {
                        compatibilityResult.requiresLocalProxy ->
                            "Local HTTP relay ready • ${compatibilityResult.resolvedMimeType}"
                        dlnaOnlyPresent && !isAdaptive ->
                            "LAN relay ready for DLNA • ${compatibilityResult.resolvedMimeType}"
                        else ->
                            "Direct stream ready • ${compatibilityResult.resolvedMimeType}"
                    }
                    val warningLine = compatibilityResult.warnings.joinToString(" ")
                    CastCompatibilityStrip(
                        title = deliveryText,
                        detail = warningLine.ifBlank { null },
                        isWarning = warningLine.isNotBlank(),
                        modifier = Modifier.testTag("cast_picker_compat_banner")
                    )
                }
                null -> Unit
            }

            // Discovered devices split cleanly by protocol & form factor
            if (isWide && visibleProtocols.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    visibleProtocols.forEach { protocol ->
                        Box(modifier = Modifier.weight(1f)) {
                            CastProtocolSectionCard(
                                protocol = protocol,
                                devices = if (protocol == CastProtocol.CHROMECAST) castDevices else dlnaDevices,
                                activeDeviceId = activeDevice?.id,
                                isDiscovering = castState.isDiscovering,
                                googleCastAvailable = castState.googleCastAvailable,
                                mediaBlocked = mediaBlocked,
                                onSelectDevice = { dev ->
                                    onSelectDevice(dev)
                                    if (!mediaBlocked) onDismiss()
                                }
                            )
                        }
                    }
                }
            } else {
                visibleProtocols.forEach { protocol ->
                    CastProtocolSectionCard(
                        protocol = protocol,
                        devices = if (protocol == CastProtocol.CHROMECAST) castDevices else dlnaDevices,
                        activeDeviceId = activeDevice?.id,
                        isDiscovering = castState.isDiscovering,
                        googleCastAvailable = castState.googleCastAvailable,
                        mediaBlocked = mediaBlocked,
                        onSelectDevice = { dev ->
                            onSelectDevice(dev)
                            if (!mediaBlocked) onDismiss()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CastCompatibilityStrip(
    title: String,
    detail: String?,
    isWarning: Boolean,
    modifier: Modifier = Modifier
) {
    val tint = if (isWarning) PlayerPalette.warning else PlayerPalette.success
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.36f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isWarning) {
                    ImageVector.vectorResource(R.drawable.ic_m_warning_amber)
                } else {
                    Icons.Default.CheckCircle
                },
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = PlusJakartaFontFamily
                )
                if (!detail.isNullOrBlank()) {
                    Text(
                        text = detail,
                        color = PlayerPalette.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            }
        }
    }
}

@Composable
private fun CastProtocolSectionCard(
    protocol: CastProtocol,
    devices: List<CastDevice>,
    activeDeviceId: String?,
    isDiscovering: Boolean,
    googleCastAvailable: Boolean,
    mediaBlocked: Boolean,
    onSelectDevice: (CastDevice) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = PlayerPalette.surfaceElevated,
        border = BorderStroke(1.dp, PlayerPalette.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cast_section_${protocol.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
                        imageVector = if (protocol == CastProtocol.CHROMECAST) {
                            ImageVector.vectorResource(R.drawable.ic_m_cast)
                        } else {
                            ImageVector.vectorResource(R.drawable.ic_m_tv)
                        },
                        contentDescription = null,
                        tint = PlayerPalette.accent,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = if (protocol == CastProtocol.CHROMECAST) {
                            "Chromecast & Google Cast"
                        } else {
                            "DLNA / UPnP Smart TVs"
                        },
                        color = PlayerPalette.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                }
                CastProtocolBadge(protocol = protocol)
            }

            if (protocol == CastProtocol.CHROMECAST && !googleCastAvailable) {
                Text(
                    text = "Google Play Services Cast is unavailable on this device. DLNA Smart TVs still work over LAN.",
                    color = PlayerPalette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontFamily = PlusJakartaFontFamily
                )
            } else if (devices.isEmpty()) {
                Text(
                    text = when {
                        isDiscovering && protocol == CastProtocol.CHROMECAST ->
                            "Searching for nearby Chromecast devices…"
                        isDiscovering && protocol == CastProtocol.DLNA ->
                            "Listening for DLNA media renderers on LAN…"
                        protocol == CastProtocol.CHROMECAST ->
                            "No Chromecast devices found. Tap Scan to retry."
                        else ->
                            "No DLNA TVs found. Ensure TV DLNA / Screen Share is enabled on the same Wi-Fi."
                    },
                    color = PlayerPalette.textMuted,
                    fontSize = 12.sp,
                    lineHeight = 20.sp,
                    fontFamily = PlusJakartaFontFamily,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                devices.forEach { device ->
                    CastDeviceRow(
                        device = device,
                        isActive = device.id == activeDeviceId,
                        enabled = !mediaBlocked,
                        onClick = { onSelectDevice(device) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CastDeviceRow(
    device: CastDevice,
    isActive: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (isActive) PlayerPalette.accentSoft else PlayerPalette.surface,
        border = BorderStroke(
            width = if (isActive) 1.2.dp else 1.dp,
            color = if (isActive) PlayerPalette.accent else PlayerPalette.border
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .testTag("cast_device_item_${device.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (isActive) PlayerPalette.accent.copy(alpha = 0.2f) else PlayerPalette.overlayPill,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when {
                            isActive -> ImageVector.vectorResource(R.drawable.ic_m_cast_connected)
                            device.protocol == CastProtocol.CHROMECAST -> ImageVector.vectorResource(R.drawable.ic_m_cast)
                            else -> ImageVector.vectorResource(R.drawable.ic_m_tv)
                        },
                        contentDescription = "${device.protocol.label} device",
                        tint = if (isActive) PlayerPalette.accent else PlayerPalette.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = device.name,
                    color = if (enabled) PlayerPalette.textPrimary else PlayerPalette.textMuted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = PlusJakartaFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitleParts = buildList {
                    if (device.modelName.isNotBlank()) add(device.modelName)
                    if (device.hostAddress.isNotBlank()) add(device.hostAddress)
                }
                Text(
                    text = subtitleParts.joinToString(" • ").ifBlank { device.protocol.label },
                    color = PlayerPalette.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (device.supportsVolume && !isActive) {
                PrismBadge(
                    text = "VOL",
                    color = PlayerPalette.textSecondary,
                    containerColor = PlayerPalette.surfaceElevated
                )
            }

            if (isActive) {
                PrismBadge(
                    text = "ACTIVE",
                    color = PlayerPalette.accent,
                    containerColor = PlayerPalette.accent.copy(alpha = 0.2f)
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Connect to ${device.name}",
                    tint = if (enabled) PlayerPalette.textSecondary else PlayerPalette.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun CastProtocolBadge(protocol: CastProtocol) {
    val tint = if (protocol == CastProtocol.CHROMECAST) PlayerPalette.accent else PlayerPalette.success
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = tint.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f))
    ) {
        Text(
            text = protocol.badge,
            color = tint,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = JetBrainsMonoFontFamily,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CastFeedbackBanner(
    icon: ImageVector,
    title: String,
    message: String,
    tint: Color,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.42f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = tint,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PlusJakartaFontFamily
                )
                Text(
                    text = message,
                    color = PlayerPalette.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontFamily = PlusJakartaFontFamily
                )
            }
            if (actionLabel != null && onAction != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = actionLabel,
                        color = tint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            }
        }
    }
}

/**
 * Fullscreen TV-casting stage rendered above the paused local PlayerView and strictly beneath
 * PlayerControlsOverlay. Adapts cleanly for portrait and landscape phones without crowding HUD controls.
 */
@Composable
fun ActiveCastSurfaceOverlay(
    castState: CastPlaybackUiState,
    controlsVisible: Boolean,
    isLocked: Boolean,
    onOpenDevicePicker: () -> Unit,
    onDisconnect: () -> Unit,
    onDismissError: () -> Unit,
    onResumeLocal: () -> Unit = onDisconnect,
    onOpenQuickActions: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val activeDevice = castState.activeDevice
    val hasCastError = castState.hasCastError
    val showStage = castState.isCastingActive || hasCastError

    AnimatedVisibility(
        visible = showStage,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(200)),
        modifier = modifier.fillMaxSize()
    ) {
        val pulseTransition = rememberInfiniteTransition(label = "cast_wave_pulse")
        val waveScale by pulseTransition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(1500, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cast_wave_scale"
        )

        val accentGlow = if (hasCastError) PlayerPalette.danger else PlayerPalette.accent
        val backdropColor = PlayerPalette.background

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropColor)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentGlow.copy(alpha = 0.18f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.42f),
                            radius = size.maxDimension * 0.58f
                        ),
                        radius = size.maxDimension * 0.58f,
                        center = Offset(size.width * 0.5f, size.height * 0.42f)
                    )
                }
                .testTag("active_cast_surface_overlay")
        ) {
            val isCompactLandscape = maxWidth > maxHeight && maxHeight < 520.dp
            val showCompactTopBanner = controlsVisible && !isLocked && !hasCastError && activeDevice != null

            if (showCompactTopBanner) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PlayerPalette.overlayPill,
                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.48f)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .safeDrawingPadding()
                        .padding(
                            top = if (isCompactLandscape) 52.dp else 64.dp,
                            start = 16.dp,
                            end = 16.dp
                        )
                        .widthIn(max = if (isCompactLandscape) 600.dp else 520.dp)
                        .fillMaxWidth()
                        .testTag("active_cast_compact_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (castState.isBuffering || castState.connectionState == CastConnectionState.CONNECTING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = PlayerPalette.accent,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_cast_connected),
                                contentDescription = "Casting to ${activeDevice.name}",
                                tint = PlayerPalette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Casting to ${activeDevice.name}",
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = OutfitFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                CastProtocolBadge(protocol = activeDevice.protocol)
                            }
                            val subline = listOfNotNull(
                                castState.connectionState.label,
                                castState.compatibilityNote ?: castState.subtitleNote
                            ).joinToString(" • ")
                            Text(
                                text = subline,
                                color = PlayerPalette.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (onOpenQuickActions != null) {
                            Surface(
                                onClick = onOpenQuickActions,
                                shape = RoundedCornerShape(10.dp),
                                color = PlayerPalette.accentSoft,
                                border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("cast_overlay_quick_controls_button")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_tune),
                                        contentDescription = "Cast quick controls",
                                        tint = PlayerPalette.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Controls",
                                        color = PlayerPalette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = PlusJakartaFontFamily
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = onDisconnect,
                            shape = RoundedCornerShape(10.dp),
                            color = PlayerPalette.danger.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, PlayerPalette.danger.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cast_overlay_disconnect_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            ) {
                                Text(
                                    text = "Disconnect",
                                    color = PlayerPalette.danger,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = PlusJakartaFontFamily
                                )
                            }
                        }
                    }
                }
            } else {
                val heroTopPad = if (controlsVisible && !isLocked) {
                    if (isCompactLandscape) 48.dp else 62.dp
                } else {
                    16.dp
                }
                val heroBottomPad = if (controlsVisible && !isLocked) {
                    if (isCompactLandscape) 86.dp else 112.dp
                } else {
                    16.dp
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = PlayerPalette.surface.copy(alpha = 0.94f),
                    border = BorderStroke(
                        1.dp,
                        if (hasCastError) PlayerPalette.danger.copy(alpha = 0.55f) else PlayerPalette.borderStrong
                    ),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .safeDrawingPadding()
                        .padding(
                            start = 18.dp,
                            end = 18.dp,
                            top = heroTopPad,
                            bottom = heroBottomPad
                        )
                        .widthIn(max = if (isCompactLandscape) 620.dp else 420.dp)
                        .fillMaxWidth()
                        .testTag("active_cast_hero_card")
                ) {
                    val statusText = when {
                        hasCastError -> castState.errorMessage.orEmpty()
                        castState.isLiveStream -> "LIVE TV • ${castState.connectionState.label}"
                        castState.durationMs > 0L ->
                            "${castState.connectionState.label} • ${formatDuration(castState.positionMs)} / ${formatDuration(castState.durationMs)}"
                        else ->
                            "${castState.connectionState.label} • ${formatDuration(castState.positionMs)}"
                    }
                    val extraNote = castState.subtitleNote ?: castState.compatibilityNote

                    if (isCompactLandscape) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(0.9f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CastStagePulseBadge(
                                    castState = castState,
                                    hasCastError = hasCastError,
                                    waveScale = waveScale,
                                    accentGlow = accentGlow
                                )
                                CastHeroIdentityHeader(
                                    activeDevice = activeDevice,
                                    castState = castState,
                                    hasCastError = hasCastError
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1.1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CastHeroTelemetryBlock(
                                    castState = castState,
                                    hasCastError = hasCastError,
                                    statusText = statusText,
                                    extraNote = extraNote
                                )
                                if (!isLocked) {
                                    CastHeroActionButtons(
                                        castState = castState,
                                        hasCastError = hasCastError,
                                        activeDevice = activeDevice,
                                        onOpenQuickActions = onOpenQuickActions,
                                        onOpenDevicePicker = onOpenDevicePicker,
                                        onDisconnect = onDisconnect,
                                        onDismissError = onDismissError,
                                        onResumeLocal = onResumeLocal
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CastStagePulseBadge(
                                castState = castState,
                                hasCastError = hasCastError,
                                waveScale = waveScale,
                                accentGlow = accentGlow
                            )

                            CastHeroIdentityHeader(
                                activeDevice = activeDevice,
                                castState = castState,
                                hasCastError = hasCastError
                            )

                            CastHeroTelemetryBlock(
                                castState = castState,
                                hasCastError = hasCastError,
                                statusText = statusText,
                                extraNote = extraNote
                            )

                            if (!isLocked) {
                                CastHeroActionButtons(
                                    castState = castState,
                                    hasCastError = hasCastError,
                                    activeDevice = activeDevice,
                                    onOpenQuickActions = onOpenQuickActions,
                                    onOpenDevicePicker = onOpenDevicePicker,
                                    onDisconnect = onDisconnect,
                                    onDismissError = onDismissError,
                                    onResumeLocal = onResumeLocal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CastStagePulseBadge(
    castState: CastPlaybackUiState,
    hasCastError: Boolean,
    waveScale: Float,
    accentGlow: Color
) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .scale(if (castState.isPlaying && !hasCastError) waveScale else 1f),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(72.dp),
            shape = CircleShape,
            color = accentGlow.copy(alpha = 0.14f),
            border = BorderStroke(1.2.dp, accentGlow.copy(alpha = 0.48f))
        ) {}
        if (castState.isBuffering || castState.connectionState == CastConnectionState.CONNECTING) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = PlayerPalette.accent,
                strokeWidth = 2.6.dp
            )
        } else {
            Icon(
                imageVector = if (hasCastError) {
                    ImageVector.vectorResource(R.drawable.ic_m_warning_amber)
                } else {
                    ImageVector.vectorResource(R.drawable.ic_m_cast_connected)
                },
                contentDescription = if (hasCastError) "Cast error" else "Casting active",
                tint = accentGlow,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
private fun CastHeroIdentityHeader(
    activeDevice: CastDevice?,
    castState: CastPlaybackUiState,
    hasCastError: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (activeDevice != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Casting to ${activeDevice.name}",
                    color = PlayerPalette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = OutfitFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                CastProtocolBadge(protocol = activeDevice.protocol)
            }
        } else {
            Text(
                text = "TV Casting Interrupted",
                color = PlayerPalette.danger,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily
            )
        }

        if (castState.castMediaTitle.isNotBlank()) {
            Text(
                text = castState.castMediaTitle,
                color = PlayerPalette.textSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun CastHeroTelemetryBlock(
    castState: CastPlaybackUiState,
    hasCastError: Boolean,
    statusText: String,
    extraNote: String?
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (hasCastError) {
                PlayerPalette.danger.copy(alpha = 0.12f)
            } else {
                PlayerPalette.surfaceElevated
            },
            border = BorderStroke(
                1.dp,
                if (hasCastError) PlayerPalette.danger.copy(alpha = 0.35f) else PlayerPalette.border
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = statusText,
                    color = if (hasCastError) PlayerPalette.danger else PlayerPalette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = if (hasCastError) PlusJakartaFontFamily else JetBrainsMonoFontFamily,
                    textAlign = TextAlign.Center
                )
                if (!hasCastError && !castState.isLiveStream && castState.durationMs > 0L) {
                    val progress = (castState.positionMs.toFloat() / castState.durationMs.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = PlayerPalette.accent,
                        trackColor = PlayerPalette.border,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }

        if (!extraNote.isNullOrBlank() && !hasCastError) {
            Text(
                text = extraNote,
                color = PlayerPalette.textMuted,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CastHeroActionButtons(
    castState: CastPlaybackUiState,
    hasCastError: Boolean,
    activeDevice: CastDevice?,
    onOpenQuickActions: (() -> Unit)?,
    onOpenDevicePicker: () -> Unit,
    onDisconnect: () -> Unit,
    onDismissError: () -> Unit,
    onResumeLocal: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!hasCastError && castState.isCastingActive && onOpenQuickActions != null) {
            PrismButton(
                text = "Quick Controls & Volume",
                icon = ImageVector.vectorResource(R.drawable.ic_m_tune),
                style = PrismButtonStyle.PRIMARY,
                onClick = onOpenQuickActions,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cast_overlay_quick_controls_button")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PrismButton(
                text = "Devices",
                icon = ImageVector.vectorResource(R.drawable.ic_m_cast),
                style = PrismButtonStyle.TONAL,
                onClick = onOpenDevicePicker,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cast_overlay_devices_button")
            )
            PrismButton(
                text = if (hasCastError && activeDevice == null) "Resume Local" else "Disconnect",
                style = PrismButtonStyle.DESTRUCTIVE,
                onClick = {
                    if (hasCastError && activeDevice == null) {
                        onDismissError()
                        onResumeLocal()
                    } else {
                        onDisconnect()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("cast_overlay_disconnect_button")
            )
        }
    }
}
