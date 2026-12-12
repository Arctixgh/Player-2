package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.MediaItemModel
import com.example.data.model.StreamBookmarkEntity
import com.example.data.model.WatchHistoryEntity
import com.example.streaming.StreamingHttpClientFactory
import com.example.ui.components.PrismBadge
import com.example.ui.components.PrismButton
import com.example.ui.components.PrismButtonStyle
import com.example.ui.components.PrismCard
import com.example.ui.components.PrismDivider
import com.example.ui.components.PrismEmptyState
import com.example.ui.components.PrismSectionHeader
import com.example.ui.components.PrismStreamListCardShimmer
import com.example.ui.components.PrismTextField
import com.example.ui.components.PrismTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PrismTheme

private data class QuickStreamPreset(
    val title: String,
    val protocol: String,
    val url: String
)

private val QUICK_STREAM_PRESETS = listOf(
    QuickStreamPreset(
        title = "Tears of Steel",
        protocol = "HLS",
        url = "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8"
    ),
    QuickStreamPreset(
        title = "Bipbop Multi-Track",
        protocol = "HLS",
        url = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8"
    ),
    QuickStreamPreset(
        title = "Big Buck Bunny",
        protocol = "DASH",
        url = "https://dash.akamaized.net/akamai/bbb_30fps/bbb_30fps.mpd"
    ),
    QuickStreamPreset(
        title = "Sintel Cinema",
        protocol = "MP4",
        url = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4"
    )
)

@Composable
fun OnlineStreamScreen(
    bookmarks: List<StreamBookmarkEntity>,
    history: List<WatchHistoryEntity>,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    onPlayStream: (String, String, Map<String, String>) -> Unit,
    onAddBookmark: (String, String, String, String, String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    onPlayStreamWithDrm: ((String, String, Map<String, String>, String?, String?) -> Unit)? = null,
    isLoadingData: Boolean = false,
    expectedBookmarksCount: Int = 0,
    expectedHistoryCount: Int = 0,
    onPlayStreamQueue: ((List<MediaItemModel>, Int, String) -> Unit)? = null
) {
    val colors = PrismTheme.colors
    val clipboard = LocalClipboardManager.current

    var streamUrl by remember { mutableStateOf("") }
    var streamTitle by remember { mutableStateOf("") }
    var showHeaders by remember { mutableStateOf(false) }
    var userAgent by remember { mutableStateOf("") }
    var referer by remember { mutableStateOf("") }
    var originHeader by remember { mutableStateOf("") }
    var cookieHeader by remember { mutableStateOf("") }
    var authHeader by remember { mutableStateOf("") }
    var extraHeadersText by remember { mutableStateOf("") }
    var drmType by remember { mutableStateOf("") }
    var drmLicenseUrlOrKey by remember { mutableStateOf("") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val streamHistory = remember(history) { history.filter { it.isStream } }

    fun buildHeaders(): Map<String, String> = buildMap {
        putAll(StreamingHttpClientFactory.parseCustomHeaderLines(extraHeadersText))
        if (userAgent.isNotBlank()) put("User-Agent", userAgent.trim())
        if (referer.isNotBlank()) put("Referer", referer.trim())
        if (originHeader.isNotBlank()) put("Origin", originHeader.trim())
        if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader.trim())
        if (authHeader.isNotBlank()) put("Authorization", authHeader.trim())
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("online_stream_screen"),
        contentPadding = PaddingValues(
            top = topNavClearance + 4.dp,
            bottom = bottomNavClearance + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item {
            PrismTopBar(
                title = "Network Stream",
                subtitle = "Auto-resolves HLS, DASH, RTSP, SmoothStreaming, MP4 & redirects",
                applyStatusBarPadding = false
            )
        }

        // 1. Stream Composer Card
        item {
            PrismCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PrismTextField(
                        value = streamUrl,
                        onValueChange = {
                            streamUrl = it
                            feedbackMessage = null
                        },
                        placeholder = "https://example.com/stream.m3u8",
                        leadingIcon = Icons.Default.Link,
                        useMonospace = true,
                        modifier = Modifier.testTag("stream_url_input"),
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (streamUrl.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .clickable { streamUrl = "" },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Clear URL",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val clip = clipboard.getText()?.text?.trim().orEmpty()
                                            if (clip.isNotEmpty()) {
                                                streamUrl = clip
                                                feedbackMessage = "URL pasted from clipboard"
                                            }
                                        }
                                        .testTag("online_paste_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentPaste,
                                        contentDescription = "Paste URL",
                                        tint = colors.accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    )

                    PrismTextField(
                        value = streamTitle,
                        onValueChange = { streamTitle = it },
                        placeholder = "Optional stream title",
                        modifier = Modifier.testTag("stream_title_input")
                    )

                    // Collapsible Custom HTTP Headers & DRM
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showHeaders = !showHeaders }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "Custom HTTP Headers & DRM",
                                color = colors.textSecondary,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Icon(
                            imageVector = if (showHeaders) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle custom headers and DRM",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    AnimatedVisibility(visible = showHeaders) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            PrismTextField(
                                value = userAgent,
                                onValueChange = { userAgent = it },
                                placeholder = "User-Agent",
                                useMonospace = true
                            )
                            PrismTextField(
                                value = referer,
                                onValueChange = { referer = it },
                                placeholder = "Referer",
                                useMonospace = true
                            )
                            PrismTextField(
                                value = originHeader,
                                onValueChange = { originHeader = it },
                                placeholder = "Origin (e.g. https://site.example)",
                                useMonospace = true
                            )
                            PrismTextField(
                                value = authHeader,
                                onValueChange = { authHeader = it },
                                placeholder = "Authorization (e.g. Bearer ...)",
                                useMonospace = true
                            )
                            PrismTextField(
                                value = cookieHeader,
                                onValueChange = { cookieHeader = it },
                                placeholder = "Cookie (origin host only)",
                                useMonospace = true
                            )
                            PrismTextField(
                                value = extraHeadersText,
                                onValueChange = { extraHeadersText = it },
                                placeholder = "Extra Headers (Header-Name: Value)",
                                useMonospace = true
                            )
                            PrismTextField(
                                value = drmType,
                                onValueChange = { drmType = it },
                                placeholder = "DRM Type (optional: widevine or clearkey)",
                                useMonospace = true
                            )
                            PrismTextField(
                                value = drmLicenseUrlOrKey,
                                onValueChange = { drmLicenseUrlOrKey = it },
                                placeholder = "DRM License URL or ClearKey kid:key / JWK",
                                useMonospace = true
                            )
                        }
                    }

                    if (feedbackMessage != null) {
                        Text(
                            text = feedbackMessage.orEmpty(),
                            color = colors.accent,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrismButton(
                            text = "Play Stream",
                            icon = Icons.Default.PlayArrow,
                            onClick = {
                                val trimmed = streamUrl.trim()
                                if (trimmed.isEmpty()) {
                                    feedbackMessage = "Enter a valid stream URL to play."
                                } else {
                                    val resolvedTitle = streamTitle.trim()
                                    val headers = buildHeaders()
                                    val cleanDrmType = drmType.trim().takeIf { it.isNotEmpty() }
                                    val cleanDrmKey = drmLicenseUrlOrKey.trim().takeIf { it.isNotEmpty() }
                                    if (onPlayStreamWithDrm != null) {
                                        onPlayStreamWithDrm(trimmed, resolvedTitle, headers, cleanDrmType, cleanDrmKey)
                                    } else {
                                        onPlayStream(
                                            trimmed,
                                            resolvedTitle.ifBlank {
                                                trimmed.substringAfterLast("/").substringBefore("?").ifBlank { "Network Stream" }
                                            },
                                            headers
                                        )
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1.4f)
                                .testTag("online_play_button")
                        )
                        PrismButton(
                            text = "Bookmark",
                            icon = Icons.Default.BookmarkAdd,
                            style = PrismButtonStyle.TONAL,
                            onClick = {
                                val trimmed = streamUrl.trim()
                                if (trimmed.isEmpty()) {
                                    feedbackMessage = "Enter a stream URL before bookmarking."
                                } else {
                                    val resolvedTitle = streamTitle.trim().ifBlank {
                                        trimmed.substringAfterLast("/").substringBefore("?").ifBlank { "Saved Stream" }
                                    }
                                    onAddBookmark(trimmed, resolvedTitle, userAgent.trim(), referer.trim(), authHeader.trim())
                                    feedbackMessage = "Saved to Bookmarks"
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("online_bookmark_button")
                        )
                    }
                }
            }
        }

        // 2. Quick Reference Presets (Clean 2x2 Grid)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismSectionHeader(title = "Quick Test Streams")
                QUICK_STREAM_PRESETS.chunked(2).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            PrismCard(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                onClick = {
                                    streamUrl = preset.url
                                    streamTitle = preset.title
                                    if (onPlayStreamQueue != null) {
                                        val presetQueue = QUICK_STREAM_PRESETS.map {
                                            MediaItemModel(
                                                uri = it.url,
                                                title = it.title,
                                                isStream = true,
                                                format = it.protocol
                                            )
                                        }
                                        val idx = QUICK_STREAM_PRESETS.indexOfFirst { it.url == preset.url }.coerceAtLeast(0)
                                        onPlayStreamQueue(presetQueue, idx, "Quick Test Streams")
                                    } else {
                                        onPlayStream(preset.url, preset.title, emptyMap())
                                    }
                                }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PrismBadge(text = preset.protocol)
                                    Text(
                                        text = preset.title,
                                        color = colors.textPrimary,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Bookmarked Streams
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrismSectionHeader(
                    title = "Bookmarks",
                    subtitle = if (bookmarks.isNotEmpty()) "${bookmarks.size} saved" else null
                )

                if (bookmarks.isEmpty() && isLoadingData) {
                    PrismStreamListCardShimmer(
                        rowCount = if (expectedBookmarksCount > 0) expectedBookmarksCount.coerceIn(1, 3) else 2,
                        modifier = Modifier.testTag("online_loading_bookmarks")
                    )
                } else if (bookmarks.isEmpty()) {
                    PrismEmptyState(
                        icon = Icons.Default.Public,
                        title = "No Saved Bookmarks",
                        description = "Bookmark frequently watched HLS, DASH, or direct streams along with their custom HTTP headers."
                    )
                } else {
                    PrismCard(shape = RoundedCornerShape(16.dp)) {
                        bookmarks.forEachIndexed { idx, bookmark ->
                            val hasHeaders = !bookmark.userAgent.isNullOrBlank() ||
                                !bookmark.referer.isNullOrBlank() ||
                                !bookmark.authHeader.isNullOrBlank()
                            StreamEntryRow(
                                title = bookmark.title,
                                url = bookmark.url,
                                badge = if (hasHeaders) "HDR" else null,
                                onPlay = {
                                    val hdrs = buildMap<String, String> {
                                        bookmark.userAgent?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
                                        bookmark.referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
                                        bookmark.authHeader?.takeIf { it.isNotBlank() }?.let { put("Authorization", it) }
                                    }
                                    if (onPlayStreamQueue != null) {
                                        val bookmarkQueue = bookmarks.map { bm ->
                                            val bmHeaders = buildMap<String, String> {
                                                bm.userAgent?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
                                                bm.referer?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
                                                bm.authHeader?.takeIf { it.isNotBlank() }?.let { put("Authorization", it) }
                                            }
                                            MediaItemModel(
                                                uri = bm.url,
                                                title = bm.title,
                                                isStream = true,
                                                headers = bmHeaders
                                            )
                                        }
                                        onPlayStreamQueue(bookmarkQueue, idx, "Bookmarks")
                                    } else {
                                        onPlayStream(bookmark.url, bookmark.title, hdrs)
                                    }
                                },
                                onCopy = {
                                    clipboard.setText(AnnotatedString(bookmark.url))
                                    feedbackMessage = "Copied URL to clipboard"
                                },
                                onDelete = { onDeleteBookmark(bookmark.id) }
                            )
                            if (idx < bookmarks.lastIndex) {
                                PrismDivider(modifier = Modifier.padding(horizontal = 14.dp))
                            }
                        }
                    }
                }
            }
        }

        // 4. Recent Network Streams
        val showHistoryShimmer = streamHistory.isEmpty() && isLoadingData && expectedHistoryCount > 0
        if (streamHistory.isNotEmpty() || showHistoryShimmer) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PrismSectionHeader(title = "Recent Streams")
                    if (showHistoryShimmer) {
                        PrismStreamListCardShimmer(
                            rowCount = expectedHistoryCount.coerceIn(1, 3),
                            modifier = Modifier.testTag("online_loading_history")
                        )
                    } else {
                        PrismCard(shape = RoundedCornerShape(16.dp)) {
                            val recentItems = streamHistory.take(10)
                            recentItems.forEachIndexed { idx, entry ->
                                StreamEntryRow(
                                    title = entry.title,
                                    url = entry.uri,
                                    badge = null,
                                    onPlay = {
                                        if (onPlayStreamQueue != null) {
                                            val recentQueue = recentItems.map { item ->
                                                MediaItemModel(
                                                    uri = item.uri,
                                                    title = item.title,
                                                    durationMs = item.durationMs,
                                                    isStream = true
                                                )
                                            }
                                            onPlayStreamQueue(recentQueue, idx, "Recent Streams")
                                        } else {
                                            onPlayStream(entry.uri, entry.title, emptyMap())
                                        }
                                    },
                                    onCopy = {
                                        clipboard.setText(AnnotatedString(entry.uri))
                                        feedbackMessage = "Copied URL to clipboard"
                                    },
                                    onDelete = { onDeleteHistoryItem(entry.uri) }
                                )
                                if (idx < streamHistory.take(10).lastIndex) {
                                    PrismDivider(modifier = Modifier.padding(horizontal = 14.dp))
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
private fun StreamEntryRow(
    title: String,
    url: String,
    badge: String?,
    onPlay: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = PrismTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OutfitFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (badge != null) {
                    PrismBadge(text = badge)
                }
            }
            Text(
                text = url,
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontFamily = JetBrainsMonoFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .clickable(onClick = onCopy),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = "Copy URL",
                tint = colors.textSecondary,
                modifier = Modifier.size(17.dp)
            )
        }
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Delete",
                tint = colors.danger,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
