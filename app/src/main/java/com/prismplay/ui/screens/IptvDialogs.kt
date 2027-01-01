package com.prismplay.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvPlaylistEntity
import com.prismplay.data.model.IptvSourceType
import com.prismplay.diagnostics.UriSanitizer
import com.prismplay.iptv.IptvM3uParser
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismBottomSheet
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismDialog
import com.prismplay.ui.components.PrismDivider
import com.prismplay.ui.components.PrismSearchField
import com.prismplay.ui.components.PrismSegmentedControl
import com.prismplay.ui.components.PrismTextField
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.PrismTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AddPlaylistSourceTab(val label: String) {
    REMOTE_URL("Remote URL"),
    LOCAL_FILE("Local File")
}

@Composable
fun AddIptvPlaylistDialog(
    isBusy: Boolean,
    busyLabel: String?,
    errorMessage: String?,
    onAddRemote: (
        name: String,
        url: String,
        userAgent: String?,
        referer: String?,
        authHeader: String?,
        customHeadersRaw: String?,
        epgUrl: String?
    ) -> Unit,
    onImportLocal: (
        name: String,
        uri: Uri,
        userAgent: String?,
        referer: String?,
        authHeader: String?,
        customHeadersRaw: String?,
        epgUrl: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = PrismTheme.colors

    var sourceTab by remember { mutableStateOf(AddPlaylistSourceTab.REMOTE_URL) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var localUri by remember { mutableStateOf<Uri?>(null) }
    var localFileName by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }
    var userAgent by remember { mutableStateOf("") }
    var referer by remember { mutableStateOf("") }
    var authHeader by remember { mutableStateOf("") }
    var customHeadersRaw by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            localUri = uri
            val fileLabel = uri.lastPathSegment?.substringAfterLast("/") ?: "playlist.m3u"
            localFileName = fileLabel
            if (name.isBlank()) {
                name = fileLabel.substringBeforeLast(".").ifBlank { "Local IPTV" }
            }
        }
    }

    PrismDialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .testTag("add_iptv_playlist_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.accentSoft)
                        .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Connect IPTV Source",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Import M3U / M3U8 channels via URL or local storage.",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            PrismSegmentedControl(
                items = AddPlaylistSourceTab.entries,
                selectedItem = sourceTab,
                labelProvider = { it.label },
                onSelect = { sourceTab = it },
                testTagPrefix = "iptv_source_tab"
            )

            PrismTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = "Source label (e.g. Sports HD, Global Live)",
                leadingIcon = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                modifier = Modifier.testTag("iptv_playlist_name_input")
            )

            if (sourceTab == AddPlaylistSourceTab.REMOTE_URL) {
                PrismTextField(
                    value = url,
                    onValueChange = { url = it },
                    placeholder = "https://example.com/playlist.m3u8",
                    leadingIcon = ImageVector.vectorResource(R.drawable.ic_m_link),
                    useMonospace = true,
                    modifier = Modifier.testTag("iptv_playlist_url_input")
                )
            } else {
                PrismCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("iptv_pick_local_file_button"),
                    shape = RoundedCornerShape(14.dp),
                    containerColor = colors.surfaceSubtle,
                    borderColor = if (localUri != null) colors.accent else colors.border,
                    onClick = {
                        filePicker.launch(
                            arrayOf(
                                "audio/x-mpegurl",
                                "application/vnd.apple.mpegurl",
                                "application/x-mpegurl",
                                "text/plain",
                                "*/*"
                            )
                        )
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_folder_open),
                                contentDescription = "Choose M3U file",
                                tint = colors.accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (localFileName.isNotBlank()) localFileName else "Select .m3u / .m3u8 Playlist File",
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (localUri != null) "Tap to replace file" else "Browse device storage via system file picker",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            PrismTextField(
                value = epgUrl,
                onValueChange = { epgUrl = it },
                placeholder = "XMLTV Guide URL (.xml / .xml.gz, optional)",
                leadingIcon = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                useMonospace = true,
                modifier = Modifier.testTag("iptv_epg_url_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainer.copy(alpha = 0.6f))
                    .clickable { showAdvanced = !showAdvanced }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("iptv_advanced_headers_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_tune),
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Custom HTTP Headers (Optional)",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = if (showAdvanced) ImageVector.vectorResource(R.drawable.ic_m_expand_less) else ImageVector.vectorResource(R.drawable.ic_m_expand_more),
                    contentDescription = null,
                    tint = colors.textSecondary
                )
            }

            val reducedMotion = PrismTheme.prefersReducedMotion
            AnimatedVisibility(
                visible = showAdvanced,
                enter = expandVertically(
                    tween(PrismTheme.motion.duration(PrismTheme.motion.StandardMs, reducedMotion))
                ) + fadeIn(
                    tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                ),
                exit = shrinkVertically(
                    tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                ) + fadeOut(
                    tween(PrismTheme.motion.duration(PrismTheme.motion.FastMs, reducedMotion))
                )
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrismTextField(
                        value = userAgent,
                        onValueChange = { userAgent = it },
                        placeholder = "User-Agent",
                        leadingIcon = ImageVector.vectorResource(R.drawable.ic_m_http),
                        useMonospace = true
                    )
                    PrismTextField(
                        value = referer,
                        onValueChange = { referer = it },
                        placeholder = "Referer URL",
                        useMonospace = true
                    )
                    PrismTextField(
                        value = authHeader,
                        onValueChange = { authHeader = it },
                        placeholder = "Authorization (e.g. Bearer ...)",
                        useMonospace = true
                    )
                    PrismTextField(
                        value = customHeadersRaw,
                        onValueChange = { customHeadersRaw = it },
                        placeholder = "Extra headers (Key: Value per line)",
                        singleLine = false,
                        useMonospace = true
                    )
                }
            }

            if (isBusy) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = busyLabel ?: "Importing IPTV playlist...",
                        color = colors.accent,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = colors.accent,
                        trackColor = colors.accent.copy(alpha = 0.2f)
                    )
                }
            } else if (!errorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.dangerSoft)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_error_outline),
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = errorMessage,
                        color = colors.danger,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    style = PrismButtonStyle.OUTLINED,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                )
                val canSubmit = !isBusy && when (sourceTab) {
                    AddPlaylistSourceTab.REMOTE_URL -> url.trim().isNotEmpty()
                    AddPlaylistSourceTab.LOCAL_FILE -> localUri != null
                }
                PrismButton(
                    text = if (isBusy) "Connecting..." else "Connect Source",
                    onClick = {
                        when (sourceTab) {
                            AddPlaylistSourceTab.REMOTE_URL -> onAddRemote(
                                name,
                                url,
                                userAgent,
                                referer,
                                authHeader,
                                customHeadersRaw,
                                epgUrl
                            )
                            AddPlaylistSourceTab.LOCAL_FILE -> localUri?.let { uri ->
                                onImportLocal(
                                    name,
                                    uri,
                                    userAgent,
                                    referer,
                                    authHeader,
                                    customHeadersRaw,
                                    epgUrl
                                )
                            }
                        }
                    },
                    enabled = canSubmit,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("iptv_confirm_import_button")
                )
            }
        }
    }
}

/**
 * Redesigned Source Tuner Switcher Bottom Sheet.
 */
@Composable
fun IptvPlaylistSwitcherSheet(
    playlists: List<IptvPlaylistEntity>,
    selectedPlaylistId: Long?,
    totalChannelCount: Int,
    isBusy: Boolean,
    onSelectPlaylist: (Long?) -> Unit,
    onRefreshPlaylist: (Long) -> Unit,
    onToggleFavorite: (IptvPlaylistEntity) -> Unit = {},
    onOpenPlaylistDetails: (IptvPlaylistEntity) -> Unit,
    onAddPlaylist: () -> Unit,
    onManageAllPlaylists: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    val favoritePlaylists = remember(playlists) { playlists.filter { it.isFavorite } }
    val regularPlaylists = remember(playlists) { playlists.filter { !it.isFavorite } }

    PrismBottomSheet(
        title = "Select Active IPTV Source",
        subtitle = "${playlists.size} connected sources • $totalChannelCount total channels",
        onDismiss = onDismiss,
        scrollable = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PlaylistSwitcherRow(
                title = "All Combined Sources",
                subtitle = "$totalChannelCount channels merged across ${playlists.size} playlists",
                badgeText = "MULTI",
                isSelected = selectedPlaylistId == null,
                onClick = {
                    onSelectPlaylist(null)
                    onDismiss()
                }
            )

            if (favoritePlaylists.isNotEmpty()) {
                HorizontalDivider(color = colors.borderSubtle)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "FAVOURITE PLAYLISTS (${favoritePlaylists.size})",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                favoritePlaylists.forEach { pl ->
                    val isSelected = selectedPlaylistId == pl.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) colors.accentSoft else colors.surfaceContainer.copy(alpha = 0.4f))
                            .border(
                                1.dp,
                                if (isSelected) colors.accent else colors.borderSubtle,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                onSelectPlaylist(pl.id)
                                onDismiss()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) colors.accent else colors.surfaceContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Default.Check else ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                contentDescription = null,
                                tint = if (isSelected) colors.onAccent else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = pl.name,
                                    color = if (isSelected) colors.accent else colors.textPrimary,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                PrismBadge(
                                    text = "FAV",
                                    color = colors.danger,
                                    containerColor = colors.danger.copy(alpha = 0.16f)
                                )
                            }
                            Text(
                                text = buildString {
                                    append("${pl.channelCount} channels")
                                    if (pl.lastRefreshedAt > 0L) {
                                        append(" • ${formatIptvTimestamp(pl.lastRefreshedAt)}")
                                    }
                                },
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onToggleFavorite(pl) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = "Unfavorite ${pl.name}",
                                tint = colors.danger,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onRefreshPlaylist(pl.id) },
                            enabled = !isBusy,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh ${pl.name}",
                                tint = colors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                onDismiss()
                                onOpenPlaylistDetails(pl)
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_tune),
                                contentDescription = "Playlist settings for ${pl.name}",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (regularPlaylists.isNotEmpty()) {
                HorizontalDivider(color = colors.borderSubtle)
                if (favoritePlaylists.isNotEmpty()) {
                    Text(
                        text = "ALL OTHER SOURCES (${regularPlaylists.size})",
                        color = colors.textMuted,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            regularPlaylists.forEach { pl ->
                val isSelected = selectedPlaylistId == pl.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) colors.accentSoft else colors.surfaceContainer.copy(alpha = 0.4f))
                        .border(
                            1.dp,
                            if (isSelected) colors.accent else colors.borderSubtle,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            onSelectPlaylist(pl.id)
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) colors.accent else colors.surfaceContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Default.Check else ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                            contentDescription = null,
                            tint = if (isSelected) colors.onAccent else colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = pl.name,
                            color = if (isSelected) colors.accent else colors.textPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("${pl.channelCount} channels")
                                if (pl.lastRefreshedAt > 0L) {
                                    append(" • ${formatIptvTimestamp(pl.lastRefreshedAt)}")
                                }
                            },
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { onToggleFavorite(pl) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.FavoriteBorder,
                            contentDescription = "Mark ${pl.name} as favourite",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { onRefreshPlaylist(pl.id) },
                        enabled = !isBusy,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh ${pl.name}",
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            onDismiss()
                            onOpenPlaylistDetails(pl)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_tune),
                            contentDescription = "Playlist settings for ${pl.name}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Source Hub",
                    onClick = {
                        onDismiss()
                        onManageAllPlaylists()
                    },
                    style = PrismButtonStyle.OUTLINED,
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Add Source",
                    icon = Icons.Default.Add,
                    onClick = {
                        onDismiss()
                        onAddPlaylist()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PlaylistSwitcherRow(
    title: String,
    subtitle: String,
    badgeText: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) colors.accentSoft else colors.surfaceContainer.copy(alpha = 0.4f))
            .border(
                1.dp,
                if (isSelected) colors.accent else colors.borderSubtle,
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isSelected) colors.accent else colors.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Default.Check else ImageVector.vectorResource(R.drawable.ic_m_cloud_queue),
                contentDescription = null,
                tint = if (isSelected) colors.onAccent else colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (isSelected) colors.accent else colors.textPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                style = MaterialTheme.typography.labelSmall
            )
        }
        PrismBadge(
            text = badgeText,
            color = colors.accent,
            containerColor = colors.accentSoft
        )
    }
}

/**
 * Searchable Category Matrix Sheet with visual channel distribution bars.
 */
@Composable
fun IptvCategoryDrawerSheet(
    categories: List<Map.Entry<String, Int>>,
    totalChannelCount: Int,
    selectedCategory: String?,
    onSelectCategory: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    var filterQuery by remember { mutableStateOf("") }

    val visibleCategories = remember(categories, filterQuery) {
        val q = filterQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) categories else categories.filter { it.key.lowercase(Locale.US).contains(q) }
    }
    val maxCatCount = remember(categories) {
        categories.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
    }

    PrismBottomSheet(
        title = "Channel Category Matrix",
        subtitle = "${categories.size} groups • $totalChannelCount total channels",
        onDismiss = onDismiss,
        scrollable = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (categories.size > 4) {
                PrismSearchField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = "Search channel groups...",
                    modifier = Modifier.fillMaxWidth()
                )
            }

            CategorySheetRow(
                label = "All Channel Groups",
                count = totalChannelCount,
                fraction = 1f,
                selected = selectedCategory == null,
                onClick = {
                    onSelectCategory(null)
                    onDismiss()
                }
            )

            HorizontalDivider(color = colors.borderSubtle)

            val displayedCategories = remember(visibleCategories) { visibleCategories.take(120) }
            displayedCategories.forEach { (group, count) ->
                val share = (count.toFloat() / maxCatCount.toFloat()).coerceIn(0.06f, 1f)
                CategorySheetRow(
                    label = group,
                    count = count,
                    fraction = share,
                    selected = selectedCategory == group,
                    onClick = {
                        onSelectCategory(group)
                        onDismiss()
                    }
                )
            }
            if (visibleCategories.size > 120) {
                Text(
                    text = "Showing 120 of ${visibleCategories.size} groups — search above to narrow results",
                    color = colors.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun CategorySheetRow(
    label: String,
    count: Int,
    fraction: Float,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = PrismTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.accentSoft else colors.surfaceContainer.copy(alpha = 0.45f))
            .border(
                1.dp,
                if (selected) colors.accent else colors.borderSubtle,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = label,
                    color = if (selected) colors.accent else colors.textPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "$count CH",
                color = if (selected) colors.accent else colors.textSecondary,
                fontSize = 12.sp,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(colors.surfaceContainer)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(3.dp)
                    .background(if (selected) colors.accent else colors.accent.copy(alpha = 0.55f))
            )
        }
    }
}

/**
 * Bottom sheet matrix for sorting and filtering IPTV channels by their detected language
 * (e.g. Hindi, English, Odia, Tamil, Telugu, Malayalam, Bengali, etc.).
 */
@Composable
fun IptvLanguageDrawerSheet(
    languages: List<Map.Entry<String, Int>>,
    totalChannelCount: Int,
    selectedLanguage: String?,
    onSelectLanguage: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    var filterQuery by remember { mutableStateOf("") }

    val visibleLanguages = remember(languages, filterQuery) {
        val q = filterQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) languages else languages.filter { it.key.lowercase(Locale.US).contains(q) }
    }
    val maxLangCount = remember(languages) {
        languages.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
    }

    PrismBottomSheet(
        title = "Channel Language Filter",
        subtitle = "${languages.size} detected languages • $totalChannelCount total channels",
        onDismiss = onDismiss,
        scrollable = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (languages.size > 4) {
                PrismSearchField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = "Search languages (Hindi, Odia, Tamil...)",
                    modifier = Modifier.fillMaxWidth()
                )
            }

            CategorySheetRow(
                label = "All Languages",
                count = totalChannelCount,
                fraction = 1f,
                selected = selectedLanguage == null,
                onClick = {
                    onSelectLanguage(null)
                    onDismiss()
                }
            )

            HorizontalDivider(color = colors.borderSubtle)

            val displayedLanguages = remember(visibleLanguages) { visibleLanguages.take(120) }
            displayedLanguages.forEach { (language, count) ->
                val share = (count.toFloat() / maxLangCount.toFloat()).coerceIn(0.06f, 1f)
                CategorySheetRow(
                    label = language,
                    count = count,
                    fraction = share,
                    selected = selectedLanguage == language,
                    onClick = {
                        onSelectLanguage(language)
                        onDismiss()
                    }
                )
            }
            if (visibleLanguages.size > 120) {
                Text(
                    text = "Showing 120 of ${visibleLanguages.size} languages — search above to narrow results",
                    color = colors.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        }
    }
}


@Composable
fun DeleteIptvPlaylistDialog(
    playlist: IptvPlaylistEntity,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    PrismDialog(onDismissRequest = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Remove IPTV Source?",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "\"${playlist.name}\" (${playlist.channelCount} channels) and its cached EPG guide will be removed. Your pinned Favorite channels will remain saved.",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    style = PrismButtonStyle.OUTLINED,
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Remove",
                    icon = Icons.Default.Delete,
                    onClick = {
                        onConfirmDelete()
                        onDismiss()
                    },
                    style = PrismButtonStyle.DESTRUCTIVE,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("iptv_confirm_delete_button")
                )
            }
        }
    }
}

@Composable
fun RenameIptvPlaylistDialog(
    playlist: IptvPlaylistEntity,
    onRename: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    var name by remember(playlist.id) { mutableStateOf(playlist.name) }

    PrismDialog(onDismissRequest = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Rename IPTV Source",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            PrismTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = "Source name",
                modifier = Modifier.testTag("iptv_rename_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    style = PrismButtonStyle.OUTLINED,
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Save",
                    onClick = {
                        if (name.trim().isNotEmpty()) {
                            onRename(name.trim())
                            onDismiss()
                        }
                    },
                    enabled = name.trim().isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("iptv_rename_save_button")
                )
            }
        }
    }
}

@Composable
fun IptvEpgConfigDialog(
    playlist: IptvPlaylistEntity,
    onSaveAndRefresh: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    var epgUrl by remember(playlist.id) { mutableStateOf(playlist.epgUrl.orEmpty()) }

    PrismDialog(onDismissRequest = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "XMLTV Guide Feed",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Link an optional XMLTV (.xml or .xml.gz) schedule URL for \"${playlist.name}\". Channels match automatically via tvg-id.",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall
            )
            PrismTextField(
                value = epgUrl,
                onValueChange = { epgUrl = it },
                placeholder = "https://example.com/epg.xml.gz",
                leadingIcon = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                useMonospace = true,
                modifier = Modifier.testTag("iptv_epg_dialog_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!playlist.epgUrl.isNullOrBlank()) {
                    PrismButton(
                        text = "Unlink",
                        onClick = {
                            onSaveAndRefresh(null)
                            onDismiss()
                        },
                        style = PrismButtonStyle.OUTLINED,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    PrismButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        style = PrismButtonStyle.OUTLINED,
                        modifier = Modifier.weight(1f)
                    )
                }
                PrismButton(
                    text = "Save & Sync",
                    onClick = {
                        onSaveAndRefresh(epgUrl.trim().takeIf { it.isNotEmpty() })
                        onDismiss()
                    },
                    enabled = epgUrl.trim().isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("iptv_epg_save_button")
                )
            }
        }
    }
}

@Composable
fun UpdateIptvPlaylistLinkDialog(
    playlist: IptvPlaylistEntity,
    isBusy: Boolean,
    errorMessage: String?,
    onUpdateLink: (newUrl: String, refreshNow: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    var url by remember(playlist.id) {
        mutableStateOf(
            if (playlist.sourceType == IptvSourceType.REMOTE_URL) playlist.sourceUri else ""
        )
    }
    var refreshNow by remember(playlist.id) { mutableStateOf(true) }
    val trimmedUrl = url.trim()
    val isUrlValid = IptvM3uParser.isSafeHttpUrl(trimmedUrl)

    PrismDialog(onDismissRequest = { if (!isBusy) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("iptv_update_link_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_link),
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Update M3U Playlist Link",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = playlist.name,
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = "Replace the M3U / M3U8 URL without losing your playlist settings, EPG link, or pinned favorites.",
                color = colors.textSecondary,
                style = MaterialTheme.typography.bodySmall
            )

            PrismTextField(
                value = url,
                onValueChange = { url = it },
                placeholder = "https://example.com/updated-playlist.m3u8",
                leadingIcon = ImageVector.vectorResource(R.drawable.ic_m_link),
                useMonospace = true,
                modifier = Modifier.testTag("iptv_update_link_input")
            )

            if (trimmedUrl.isNotEmpty() && !isUrlValid) {
                Text(
                    text = "URL must start with http:// or https://",
                    color = colors.danger,
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceContainer.copy(alpha = 0.55f))
                    .clickable(enabled = !isBusy) { refreshNow = !refreshNow }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sync channels immediately",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Fetch updated channels from the new link right away",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = refreshNow,
                    onCheckedChange = { if (!isBusy) refreshNow = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent,
                        uncheckedThumbColor = colors.textSecondary,
                        uncheckedTrackColor = colors.surfaceContainer,
                        uncheckedBorderColor = colors.border
                    )
                )
            }

            if (isBusy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = colors.accent,
                    trackColor = colors.accent.copy(alpha = 0.2f)
                )
            } else if (!errorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.dangerSoft)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_error_outline),
                        contentDescription = null,
                        tint = colors.danger,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = errorMessage,
                        color = colors.danger,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Cancel",
                    onClick = onDismiss,
                    style = PrismButtonStyle.OUTLINED,
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = if (isBusy) "Updating..." else if (refreshNow) "Save & Sync" else "Save Link",
                    onClick = { onUpdateLink(trimmedUrl, refreshNow) },
                    enabled = !isBusy && isUrlValid,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("iptv_update_link_save_button")
                )
            }
        }
    }
}

@Composable
fun IptvPlaylistDetailSheet(
    playlist: IptvPlaylistEntity,
    onRefresh: () -> Unit,
    onRenameClick: () -> Unit,
    onSaveConfig: (
        userAgent: String?,
        referer: String?,
        authHeader: String?,
        customHeadersRaw: String?,
        epgUrl: String?,
        refreshEpgNow: Boolean,
        sourceUri: String?
    ) -> Unit,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    var sourceUri by remember(playlist.id) {
        mutableStateOf(
            if (playlist.sourceType == IptvSourceType.REMOTE_URL) playlist.sourceUri else ""
        )
    }
    var userAgent by remember(playlist.id) { mutableStateOf(playlist.userAgent.orEmpty()) }
    var referer by remember(playlist.id) { mutableStateOf(playlist.referer.orEmpty()) }
    var authHeader by remember(playlist.id) { mutableStateOf(playlist.authHeader.orEmpty()) }
    var customHeadersRaw by remember(playlist.id) { mutableStateOf(playlist.customHeadersRaw.orEmpty()) }
    var epgUrl by remember(playlist.id) { mutableStateOf(playlist.epgUrl.orEmpty()) }

    val trimmedSourceUri = sourceUri.trim()
    val sourceUriValidOrEmpty = trimmedSourceUri.isEmpty() || IptvM3uParser.isSafeHttpUrl(trimmedSourceUri)

    PrismBottomSheet(
        title = playlist.name,
        subtitle = "${playlist.channelCount} channels • ${if (playlist.sourceType == IptvSourceType.LOCAL_FILE) "Local M3U File" else "Remote M3U8 URL"}",
        onDismiss = onDismiss,
        scrollable = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PrismCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                containerColor = colors.surfaceSubtle
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailInfoLine("Endpoint", UriSanitizer.sanitizeUrl(playlist.sourceUri))
                    DetailInfoLine("Channel Count", "${playlist.channelCount} live streams")
                    DetailInfoLine(
                        "Playlist Synced",
                        if (playlist.lastRefreshedAt > 0L) formatIptvTimestamp(playlist.lastRefreshedAt) else "Never"
                    )
                    if (playlist.epgLastRefreshedAt > 0L) {
                        DetailInfoLine("XMLTV Synced", formatIptvTimestamp(playlist.epgLastRefreshedAt))
                    }
                    if (!playlist.lastError.isNullOrBlank()) {
                        Text(
                            text = playlist.lastError,
                            color = colors.danger,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PrismButton(
                    text = "Sync Channels",
                    icon = Icons.Default.Refresh,
                    onClick = {
                        onRefresh()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
                PrismButton(
                    text = "Rename",
                    icon = Icons.Default.Edit,
                    onClick = {
                        onDismiss()
                        onRenameClick()
                    },
                    style = PrismButtonStyle.TONAL,
                    modifier = Modifier.weight(1f)
                )
            }

            PrismDivider()

            Text(
                text = "M3U / M3U8 Playlist Link",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            PrismTextField(
                value = sourceUri,
                onValueChange = { sourceUri = it },
                placeholder = "https://example.com/playlist.m3u8",
                leadingIcon = ImageVector.vectorResource(R.drawable.ic_m_link),
                useMonospace = true,
                modifier = Modifier.testTag("iptv_detail_source_url_input")
            )
            if (!sourceUriValidOrEmpty) {
                Text(
                    text = "Playlist link must start with http:// or https://",
                    color = colors.danger,
                    style = MaterialTheme.typography.labelSmall
                )
            }

            Text(
                text = "XMLTV Guide & Stream Request Headers",
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            PrismTextField(
                value = epgUrl,
                onValueChange = { epgUrl = it },
                placeholder = "XMLTV EPG URL (optional)",
                leadingIcon = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                useMonospace = true
            )
            PrismTextField(
                value = userAgent,
                onValueChange = { userAgent = it },
                placeholder = "User-Agent (optional)",
                useMonospace = true
            )
            PrismTextField(
                value = referer,
                onValueChange = { referer = it },
                placeholder = "Referer (optional)",
                useMonospace = true
            )
            PrismTextField(
                value = authHeader,
                onValueChange = { authHeader = it },
                placeholder = "Authorization header (optional)",
                useMonospace = true
            )
            PrismTextField(
                value = customHeadersRaw,
                onValueChange = { customHeadersRaw = it },
                placeholder = "Extra HTTP headers (Key: Value per line)",
                singleLine = false,
                useMonospace = true
            )

            PrismButton(
                text = "Save Source Configuration",
                enabled = sourceUriValidOrEmpty,
                onClick = {
                    onSaveConfig(
                        userAgent,
                        referer,
                        authHeader,
                        customHeadersRaw,
                        epgUrl,
                        epgUrl.trim().isNotEmpty() && epgUrl.trim() != playlist.epgUrl.orEmpty(),
                        trimmedSourceUri.takeIf { it.isNotEmpty() }
                    )
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            )

            PrismButton(
                text = "Remove Source",
                icon = Icons.Default.Delete,
                onClick = {
                    onDismiss()
                    onRequestDelete()
                },
                style = PrismButtonStyle.OUTLINED,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Redesigned Broadcast Channel Inspector & EPG Timeline Bottom Sheet.
 */
@Composable
fun IptvChannelDetailSheet(
    channel: IptvChannelEntity,
    isFavorite: Boolean,
    sourcePlaylistName: String? = null,
    epgPrograms: List<IptvEpgProgramEntity>,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = PrismTheme.colors
    val nowMs = remember { System.currentTimeMillis() }
    val relevantPrograms = remember(epgPrograms, nowMs) {
        epgPrograms.filter { it.endTimeMs >= nowMs }.take(8)
    }
    val qualityBadge = remember(channel.name) { extractChannelQualityBadge(channel.name) }
    val hasDrm = !channel.drmLicenseType.isNullOrBlank()

    PrismBottomSheet(
        title = channel.name,
        subtitle = channel.groupTitle,
        onDismiss = onDismiss,
        scrollable = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Studio Monitor Header Card
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                IptvChannelArtwork(
                    logoUrl = channel.logoUrl,
                    channelName = channel.name,
                    width = 104.dp,
                    height = 76.dp,
                    cornerRadius = 16.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PrismBadge(text = channel.groupTitle)
                        if (isFavorite && !sourcePlaylistName.isNullOrBlank()) {
                            PrismBadge(
                                text = "From: $sourcePlaylistName",
                                color = colors.danger,
                                containerColor = colors.danger.copy(alpha = 0.16f)
                            )
                        }
                        if (qualityBadge != null) {
                            PrismBadge(
                                text = qualityBadge,
                                color = colors.accent,
                                containerColor = colors.accentSoft
                            )
                        }
                        if (hasDrm) {
                            PrismBadge(
                                text = "ClearKey DRM",
                                color = colors.warning,
                                containerColor = colors.warningSoft
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        channel.country?.takeIf { it.isNotBlank() }?.let {
                            PrismBadge(
                                text = it,
                                color = colors.textSecondary,
                                containerColor = colors.surfaceContainer
                            )
                        }
                        channel.language?.takeIf { it.isNotBlank() }?.let {
                            PrismBadge(
                                text = it,
                                color = colors.textSecondary,
                                containerColor = colors.surfaceContainer
                            )
                        }
                    }

                    if (!channel.tvgId.isNullOrBlank()) {
                        Text(
                            text = "TVG-ID: ${channel.tvgId}",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Stream Technical Specs Card
            PrismCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                containerColor = colors.surfaceSubtle
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailInfoLine("Stream URL", UriSanitizer.sanitizeUrl(channel.streamUrl))
                    if (!sourcePlaylistName.isNullOrBlank()) {
                        DetailInfoLine(
                            if (isFavorite) "Favourite Source Playlist" else "Source Playlist",
                            sourcePlaylistName
                        )
                    }
                    if (hasDrm) {
                        DetailInfoLine("Encryption", "W3C ClearKey (${channel.drmLicenseType})")
                    }
                    if (!channel.vlcUserAgent.isNullOrBlank() ||
                        !channel.vlcReferer.isNullOrBlank()
                    ) {
                        DetailInfoLine("HTTP Headers", "Channel-level custom headers enabled")
                    }
                }
            }

            // Primary Launch & Favorite Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismButton(
                    text = "Watch Live Stream",
                    icon = Icons.Default.PlayArrow,
                    onClick = {
                        onDismiss()
                        onPlay()
                    },
                    modifier = Modifier.weight(1.35f)
                )
                PrismButton(
                    text = if (isFavorite) "Pinned" else "Favorite",
                    icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    onClick = onToggleFavorite,
                    style = PrismButtonStyle.TONAL,
                    modifier = Modifier.weight(1f)
                )
            }

            // Chronological EPG Schedule Timeline
            if (relevantPrograms.isNotEmpty()) {
                PrismDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Broadcast Schedule Timeline",
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${relevantPrograms.size} slots",
                        color = colors.textMuted,
                        fontSize = 12.sp,
                        fontFamily = JetBrainsMonoFontFamily
                    )
                }

                relevantPrograms.forEach { prog ->
                    val isLive = prog.startTimeMs <= nowMs && prog.endTimeMs > nowMs
                    val liveFraction = if (isLive && prog.endTimeMs > prog.startTimeMs) {
                        ((nowMs - prog.startTimeMs).toFloat() / (prog.endTimeMs - prog.startTimeMs).toFloat()).coerceIn(0.04f, 1f)
                    } else 0f

                    PrismCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        containerColor = if (isLive) colors.accentSoft.copy(alpha = 0.45f) else colors.surfaceSubtle,
                        borderColor = if (isLive) colors.accent else colors.borderSubtle
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isLive) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(colors.success)
                                        )
                                    }
                                    Text(
                                        text = "${formatEpgTime(prog.startTimeMs)} – ${formatEpgTime(prog.endTimeMs)}",
                                        color = if (isLive) colors.accent else colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (isLive) {
                                    PrismBadge(
                                        text = "ON AIR",
                                        color = colors.success,
                                        containerColor = colors.successSoft
                                    )
                                }
                            }
                            Text(
                                text = prog.title,
                                color = colors.textPrimary,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!prog.description.isNullOrBlank()) {
                                Text(
                                    text = prog.description,
                                    color = colors.textSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isLive && liveFraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(colors.surfaceContainer)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(liveFraction)
                                            .height(3.dp)
                                            .background(colors.accent)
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

@Composable
private fun DetailInfoLine(label: String, value: String) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = colors.textMuted,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.width(104.dp)
        )
        Text(
            text = value,
            color = colors.textPrimary,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

internal fun formatEpgTime(epochMs: Long): String {
    return try {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))
    } catch (_: Exception) {
        "--:--"
    }
}

internal fun formatIptvTimestamp(epochMs: Long): String {
    return try {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(epochMs))
    } catch (_: Exception) {
        "Unknown"
    }
}
