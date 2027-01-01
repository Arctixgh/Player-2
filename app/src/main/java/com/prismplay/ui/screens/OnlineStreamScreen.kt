package com.prismplay.ui.screens

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.StreamBookmarkEntity
import com.prismplay.data.model.WatchHistoryEntity
import com.prismplay.streaming.StreamingHttpClientFactory
import com.prismplay.ui.components.PrismBadge
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismCard
import com.prismplay.ui.components.PrismDivider
import com.prismplay.ui.components.PrismEmptyState
import com.prismplay.ui.components.PrismSectionHeader
import com.prismplay.ui.components.PrismStreamListCardShimmer
import com.prismplay.ui.components.PrismTextField
import com.prismplay.ui.components.PrismTopBar
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PrismTheme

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
    val lifecycleOwner = LocalLifecycleOwner.current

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

    var clipboardText by remember { mutableStateOf(clipboard.getText()?.text.orEmpty()) }
    var lastAutoAppliedUrl by remember { mutableStateOf<String?>(null) }
    var userEditedComposer by remember { mutableStateOf(false) }

    val parsedClipboardStream = remember(clipboardText) {
        parseClipboardStreamCandidate(clipboardText)
    }

    LaunchedEffect(Unit) {
        val latest = clipboard.getText()?.text.orEmpty()
        if (latest != clipboardText) {
            clipboardText = latest
        }
    }

    DisposableEffect(lifecycleOwner, clipboard) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                clipboardText = clipboard.getText()?.text.orEmpty()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(parsedClipboardStream) {
        val detected = parsedClipboardStream ?: return@LaunchedEffect
        val canAutoPopulate = !userEditedComposer && (
            streamUrl.isBlank() ||
                (lastAutoAppliedUrl != null && streamUrl == lastAutoAppliedUrl && detected.url != lastAutoAppliedUrl)
            )
        if (canAutoPopulate) {
            streamUrl = detected.url
            if (streamTitle.isBlank() && detected.suggestedTitle != "Network Stream") {
                streamTitle = detected.suggestedTitle
            }
            lastAutoAppliedUrl = detected.url
            feedbackMessage = "Detected ${detected.protocolLabel} stream URL from clipboard"
        }
    }

    val streamHistory = remember(history) { history.filter { it.isStream } }
    val recentStripEntries = remember(streamHistory) {
        streamHistory.distinctBy { it.uri }.take(12)
    }

    fun buildHeaders(): Map<String, String> = buildMap {
        putAll(StreamingHttpClientFactory.parseCustomHeaderLines(extraHeadersText))
        if (userAgent.isNotBlank()) put("User-Agent", userAgent.trim())
        if (referer.isNotBlank()) put("Referer", referer.trim())
        if (originHeader.isNotBlank()) put("Origin", originHeader.trim())
        if (cookieHeader.isNotBlank()) put("Cookie", cookieHeader.trim())
        if (authHeader.isNotBlank()) put("Authorization", authHeader.trim())
    }

    fun launchStreamPlayback(url: String, title: String, headers: Map<String, String> = emptyMap()) {
        val resolvedTitle = title.trim().ifBlank {
            com.prismplay.streaming.MediaFormatDetector.inferFriendlyTitleFromUrl(url)
        }
        if (onPlayStreamWithDrm != null) {
            onPlayStreamWithDrm(url, resolvedTitle, headers, null, null)
        } else {
            onPlayStream(url, resolvedTitle, headers)
        }
    }

    val isImeVisible = WindowInsets.ime.asPaddingValues().calculateBottomPadding() > 0.dp

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .testTag("online_stream_screen"),
        contentPadding = PaddingValues(
            top = topNavClearance + 8.dp,
            bottom = if (isImeVisible) 16.dp else bottomNavClearance + 40.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            PrismTopBar(
                title = "Network Stream",
                subtitle = "HLS, DASH, RTSP & direct video URLs",
                applyStatusBarPadding = false
            )
        }

        item {
            SmartPastePlayCard(
                clipboardText = clipboardText,
                onPlayClipboard = { parsed ->
                    streamUrl = parsed.url
                    streamTitle = parsed.suggestedTitle
                    userEditedComposer = true
                    feedbackMessage = null
                    launchStreamPlayback(parsed.url, parsed.suggestedTitle)
                },
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        if (recentStripEntries.isNotEmpty()) {
            item {
                RecentStreamUrlsStrip(
                    entries = recentStripEntries,
                    activeUrl = streamUrl,
                    onSelectAndReload = { entry ->
                        streamUrl = entry.uri
                        streamTitle = entry.title
                        userEditedComposer = true
                        feedbackMessage = null
                        launchStreamPlayback(entry.uri, entry.title)
                    }
                )
            }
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
                            userEditedComposer = true
                            feedbackMessage = null
                        },
                        placeholder = "https://example.com/stream.m3u8",
                        leadingIcon = ImageVector.vectorResource(R.drawable.ic_m_link),
                        useMonospace = true,
                        modifier = Modifier.testTag("stream_url_input"),
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (streamUrl.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                streamUrl = ""
                                                userEditedComposer = true
                                                feedbackMessage = null
                                            }
                                            .testTag("online_clear_url_button"),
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
                                        .minimumInteractiveComponentSize()
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val rawClip = clipboard.getText()?.text.orEmpty()
                                            clipboardText = rawClip
                                            val parsed = parseClipboardStreamCandidate(rawClip)
                                            val resolved = parsed?.url ?: rawClip.trim()
                                            if (resolved.isNotEmpty()) {
                                                streamUrl = resolved
                                                if (streamTitle.isBlank() && parsed != null && parsed.suggestedTitle != "Network Stream") {
                                                    streamTitle = parsed.suggestedTitle
                                                }
                                                userEditedComposer = true
                                                feedbackMessage = if (parsed != null) {
                                                    "Pasted ${parsed.protocolLabel} stream URL from clipboard"
                                                } else {
                                                    "URL pasted from clipboard"
                                                }
                                            }
                                        }
                                        .testTag("online_paste_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_m_content_paste),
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
                                imageVector = ImageVector.vectorResource(R.drawable.ic_m_tune),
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
                            imageVector = if (showHeaders) ImageVector.vectorResource(R.drawable.ic_m_expand_less) else ImageVector.vectorResource(R.drawable.ic_m_expand_more),
                            contentDescription = "Toggle custom headers and DRM",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    val reducedMotion = PrismTheme.prefersReducedMotion
                    AnimatedVisibility(
                        visible = showHeaders,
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
                            icon = ImageVector.vectorResource(R.drawable.ic_m_bookmark_add),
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
                                    onPlayStream(preset.url, preset.title, emptyMap())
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
                        icon = ImageVector.vectorResource(R.drawable.ic_m_public),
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
                                    onPlayStream(bookmark.url, bookmark.title, hdrs)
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
                                        onPlayStream(entry.uri, entry.title, emptyMap())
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
                fontSize = 12.sp,
                fontFamily = JetBrainsMonoFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(38.dp)
                .clip(CircleShape)
                .clickable(onClick = onCopy),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_m_content_copy),
                contentDescription = "Copy URL",
                tint = colors.textSecondary,
                modifier = Modifier.size(17.dp)
            )
        }
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(38.dp)
                .clip(CircleShape)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_m_delete_outline),
                contentDescription = "Delete",
                tint = colors.danger,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RecentStreamUrlsStrip(
    entries: List<WatchHistoryEntity>,
    activeUrl: String,
    onSelectAndReload: (WatchHistoryEntity) -> Unit
) {
    val colors = PrismTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("recent_stream_urls_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_m_history),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Recent Stream URLs",
                    color = colors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = OutfitFontFamily
                )
            }
            Text(
                text = "Tap to reload",
                color = colors.textSecondary.copy(alpha = 0.78f),
                fontSize = 12.sp,
                fontFamily = OutfitFontFamily
            )
        }

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("recent_stream_urls_strip"),
            contentPadding = PaddingValues(horizontal = 0.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                items = entries,
                key = { _, item -> item.uri }
            ) { index, entry ->
                val isSelected = activeUrl.trim() == entry.uri.trim()
                val protocolLabel = remember(entry.uri) { resolveStreamProtocolLabel(entry.uri) }
                val compactUrl = remember(entry.uri) { formatCompactStreamUrl(entry.uri) }
                Surface(
                    onClick = { onSelectAndReload(entry) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) colors.accentSoft else colors.surfaceElevated,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isSelected) colors.accent.copy(alpha = 0.72f) else colors.borderSubtle
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 136.dp, max = 244.dp)
                        .testTag("recent_stream_url_chip_$index")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        PrismBadge(
                            text = protocolLabel,
                            color = colors.accent,
                            containerColor = if (isSelected) colors.surfaceElevated else colors.accentSoft
                        )
                        Text(
                            text = compactUrl,
                            color = if (isSelected) colors.textPrimary else colors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Reload ${entry.uri}",
                            tint = colors.accent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

