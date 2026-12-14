package com.example.cast

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.example.R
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.player.formatDuration
import com.example.ui.components.LocalSheetWideLayout
import com.example.ui.components.PrismBottomSheet
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PlusJakartaFontFamily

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
    onDismiss: () -> Unit
) {
    val isWide = LocalSheetWideLayout.current
    val castDevices = castState.discoveredDevices.filter { it.protocol == CastProtocol.CHROMECAST }
    val dlnaDevices = castState.discoveredDevices.filter { it.protocol == CastProtocol.DLNA }
    val activeDevice = castState.activeDevice
    val mediaBlocked = compatibilityResult is CastCompatibilityResult.Blocked

    val protocolSections = if (preferredProtocol == CastProtocolPreference.DLNA_FIRST) {
        listOf(CastProtocol.DLNA, CastProtocol.CHROMECAST)
    } else {
        listOf(CastProtocol.CHROMECAST, CastProtocol.DLNA)
    }

    PrismBottomSheet(
        title = "Cast to TV",
        subtitle = mediaTitle.ifBlank { "Chromecast & DLNA / UPnP receivers on your Wi-Fi network" },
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
            // Top discovery & action toolbar
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PlayerPalette.surfaceElevated,
                border = BorderStroke(1.dp, PlayerPalette.border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (castState.isDiscovering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = PlayerPalette.accent,
                            strokeWidth = 2.2.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (castState.isCastingActive) ImageVector.vectorResource(R.drawable.ic_m_cast_connected) else ImageVector.vectorResource(R.drawable.ic_m_cast),
                            contentDescription = null,
                            tint = if (castState.isCastingActive) PlayerPalette.accent else PlayerPalette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !castState.wifiConnected -> "Wi-Fi Disconnected"
                                castState.isDiscovering -> "Scanning for TVs…"
                                castState.discoveredDevices.isEmpty() -> "No TVs found yet"
                                else -> "${castState.discoveredDevices.size} device(s) available"
                            },
                            color = PlayerPalette.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = PlusJakartaFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val lanLabel = castState.localHostIp?.let { "LAN $it" } ?: "Wi-Fi required"
                        Text(
                            text = "$lanLabel • ${castState.serverStatus.displaySummary()}",
                            color = PlayerPalette.textSecondary,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        onClick = onRefreshDiscovery,
                        shape = RoundedCornerShape(10.dp),
                        color = PlayerPalette.accentSoft,
                        border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("cast_picker_refresh_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh TV scan",
                                tint = PlayerPalette.accent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Scan",
                                color = PlayerPalette.accent,
                                fontSize = 11.5.sp,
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
            }

            // Active connected TV banner
            if (activeDevice != null && castState.isCastingActive) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PlayerPalette.accentSoft,
                    border = BorderStroke(1.2.dp, PlayerPalette.accent.copy(alpha = 0.72f)),
                    modifier = Modifier.testTag("cast_picker_active_device_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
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
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        PrismButton(
                            text = "Disconnect",
                            style = PrismButtonStyle.DESTRUCTIVE,
                            onClick = onDisconnect,
                            modifier = Modifier.testTag("cast_picker_disconnect_button")
                        )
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

            // Media compatibility check card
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
                            "Local HTTP stream ready • ${compatibilityResult.resolvedMimeType}"
                        dlnaOnlyPresent && !isAdaptive ->
                            "LAN HTTP relay ready for DLNA • ${compatibilityResult.resolvedMimeType}"
                        else ->
                            "Direct URL stream ready • ${compatibilityResult.resolvedMimeType}"
                    }
                    val warningLine = compatibilityResult.warnings.joinToString(" ")
                    CastFeedbackBanner(
                        icon = Icons.Default.CheckCircle,
                        title = deliveryText,
                        message = warningLine.ifBlank {
                            "Only non-DRM files and open network streams are streamed to your TV."
                        },
                        tint = if (warningLine.isBlank()) PlayerPalette.success else PlayerPalette.warning,
                        modifier = Modifier.testTag("cast_picker_compat_banner")
                    )
                }
                null -> Unit
            }

            // Discovered devices split by protocol
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    protocolSections.forEach { protocol ->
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
                protocolSections.forEach { protocol ->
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
                        imageVector = if (protocol == CastProtocol.CHROMECAST) ImageVector.vectorResource(R.drawable.ic_m_cast) else ImageVector.vectorResource(R.drawable.ic_m_tv),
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
                        fontSize = 13.5.sp,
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
                    fontSize = 11.5.sp,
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
                    lineHeight = 17.sp,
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
            .heightIn(min = 52.dp)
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

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    color = if (enabled) PlayerPalette.textPrimary else PlayerPalette.textMuted,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = PlusJakartaFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitleParts = buildList {
                    if (device.modelName.isNotBlank()) add(device.modelName)
                    if (device.hostAddress.isNotBlank()) add(device.hostAddress)
                    if (device.supportsVolume) add("Remote Volume")
                }
                Text(
                    text = subtitleParts.joinToString(" • ").ifBlank { device.protocol.label },
                    color = PlayerPalette.textSecondary,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isActive) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = PlayerPalette.accent.copy(alpha = 0.2f),
                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = "ACTIVE",
                        color = PlayerPalette.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = JetBrainsMonoFontFamily,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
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
private fun CastProtocolBadge(protocol: CastProtocol) {
    val tint = if (protocol == CastProtocol.CHROMECAST) PlayerPalette.accent else PlayerPalette.success
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = tint.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.45f))
    ) {
        Text(
            text = protocol.badge,
            color = tint,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = JetBrainsMonoFontFamily,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun CastFeedbackBanner(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(17.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = tint,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PlusJakartaFontFamily
                )
                Text(
                    text = message,
                    color = PlayerPalette.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    fontFamily = PlusJakartaFontFamily
                )
            }
            if (actionLabel != null && onAction != null) {
                Text(
                    text = actionLabel,
                    color = tint,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PlusJakartaFontFamily,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * Fullscreen TV-casting stage rendered above the paused local PlayerView and strictly beneath
 * PlayerControlsOverlay. Adapts layout cleanly when HUD controls are visible so it never overlaps
 * center transport controls or seekbar in portrait or landscape fullscreen.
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
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(1500, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cast_wave_scale"
        )

        val accentGlow = if (hasCastError) PlayerPalette.danger else PlayerPalette.accent
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF070A10))
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentGlow.copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.42f),
                            radius = size.maxDimension * 0.55f
                        ),
                        radius = size.maxDimension * 0.55f,
                        center = Offset(size.width * 0.5f, size.height * 0.42f)
                    )
                }
                .testTag("active_cast_surface_overlay")
        ) {
            val showCompactTopBanner = controlsVisible && !isLocked && !hasCastError && activeDevice != null
            if (showCompactTopBanner) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PlayerPalette.overlayPill,
                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.48f)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .safeDrawingPadding()
                        .padding(top = 64.dp, start = 16.dp, end = 16.dp)
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .testTag("active_cast_compact_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                                    fontSize = 12.5.sp,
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
                                fontSize = 10.5.sp,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            onClick = onDisconnect,
                            shape = RoundedCornerShape(9.dp),
                            color = PlayerPalette.danger.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, PlayerPalette.danger.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("cast_overlay_disconnect_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Disconnect",
                                    color = PlayerPalette.danger,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = PlusJakartaFontFamily
                                )
                            }
                        }
                    }
                }
            } else {
                val heroTopPad = if (controlsVisible && !isLocked) 62.dp else 20.dp
                val heroBottomPad = if (controlsVisible && !isLocked) 112.dp else 20.dp
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = PlayerPalette.surface.copy(alpha = 0.92f),
                    border = BorderStroke(
                        1.dp,
                        if (hasCastError) PlayerPalette.danger.copy(alpha = 0.55f) else PlayerPalette.borderStrong
                    ),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .safeDrawingPadding()
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = heroTopPad,
                            bottom = heroBottomPad
                        )
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .testTag("active_cast_hero_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .scale(if (castState.isPlaying && !hasCastError) waveScale else 1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier.size(68.dp),
                                shape = CircleShape,
                                color = accentGlow.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, accentGlow.copy(alpha = 0.45f))
                            ) {}
                            if (castState.isBuffering || castState.connectionState == CastConnectionState.CONNECTING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    color = PlayerPalette.accent,
                                    strokeWidth = 2.6.dp
                                )
                            } else {
                                Icon(
                                    imageVector = if (hasCastError) ImageVector.vectorResource(R.drawable.ic_m_warning_amber) else ImageVector.vectorResource(R.drawable.ic_m_cast_connected),
                                    contentDescription = if (hasCastError) "Cast error" else "Casting active",
                                    tint = accentGlow,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        if (activeDevice != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Casting to ${activeDevice.name}",
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 16.sp,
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
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily
                            )
                        }

                        if (castState.castMediaTitle.isNotBlank()) {
                            Text(
                                text = castState.castMediaTitle,
                                color = PlayerPalette.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = PlusJakartaFontFamily,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }

                        val statusText = when {
                            hasCastError -> castState.errorMessage.orEmpty()
                            castState.isLiveStream -> "LIVE TV • ${castState.connectionState.label}"
                            castState.durationMs > 0L ->
                                "${castState.connectionState.label} • ${formatDuration(castState.positionMs)} / ${formatDuration(castState.durationMs)}"
                            else ->
                                "${castState.connectionState.label} • ${formatDuration(castState.positionMs)}"
                        }

                        Text(
                            text = statusText,
                            color = if (hasCastError) PlayerPalette.danger else PlayerPalette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = if (hasCastError) PlusJakartaFontFamily else JetBrainsMonoFontFamily,
                            textAlign = TextAlign.Center
                        )

                        val extraNote = castState.subtitleNote ?: castState.compatibilityNote
                        if (!extraNote.isNullOrBlank() && !hasCastError) {
                            Text(
                                text = extraNote,
                                color = PlayerPalette.textMuted,
                                fontSize = 11.sp,
                                fontFamily = PlusJakartaFontFamily,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!isLocked) {
                            Spacer(modifier = Modifier.height(2.dp))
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
                }
            }
        }
    }
}
