package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.StreamBookmarkEntity
import com.example.data.model.WatchHistoryEntity
import com.example.player.formatDuration
import com.example.ui.components.GlassButton
import com.example.ui.components.GlassSurface
import com.example.ui.components.GlassURLInput
import com.example.ui.components.VideoThumbnailPreview
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.GlassFillMedium
import com.example.ui.theme.GlassFillSubtle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiquidAccent
import com.example.ui.theme.LiquidAccentBright
import com.example.ui.theme.LiquidCoral
import com.example.ui.theme.LiquidTextMuted
import com.example.ui.theme.LiquidTextPrimary
import com.example.ui.theme.LiquidTextSecondary
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismMagenta
import com.example.ui.theme.PrismMint

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OnlineStreamScreen(
    bookmarks: List<StreamBookmarkEntity>,
    history: List<WatchHistoryEntity>,
    topNavClearance: Dp,
    bottomNavClearance: Dp,
    onPlayStream: (url: String, title: String, headers: Map<String, String>) -> Unit,
    onAddBookmark: (url: String, title: String, userAgent: String?, referer: String?, auth: String?) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onDeleteHistoryItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current

    var urlInput by remember { mutableStateOf("") }
    var titleInput by remember { mutableStateOf("") }
    var showHeaders by remember { mutableStateOf(false) }
    var userAgent by remember { mutableStateOf("") }
    var referer by remember { mutableStateOf("") }
    var authorization by remember { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf("HLS, DASH, MKV & Hi-Res Audio Streams Ready") }

    val streamHistory = remember(history) { history.filter { it.isStream } }

    fun copyUrlToClipboard(url: String) {
        clipboard.setText(AnnotatedString(url))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        statusMessage = "Copied URL to clipboard"
        Toast.makeText(context, "URL copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    fun buildHeaders(): Map<String, String> {
        val headers = mutableMapOf<String, String>()
        if (userAgent.isNotBlank()) headers["User-Agent"] = userAgent.trim()
        if (referer.isNotBlank()) headers["Referer"] = referer.trim()
        if (authorization.isNotBlank()) headers["Authorization"] = authorization.trim()
        return headers
    }

    fun launchStream() {
        val cleanUrl = urlInput.trim()
        if (cleanUrl.isNotEmpty()) {
            val resolvedTitle = titleInput.trim().ifEmpty {
                cleanUrl.substringAfterLast("/").substringBefore("?").ifEmpty { "Network Stream" }
            }
            statusMessage = "Connecting to stream..."
            onPlayStream(cleanUrl, resolvedTitle, buildHeaders())
        } else {
            statusMessage = "Enter or paste a valid http/https stream URL first"
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("online_stream_screen"),
        contentPadding = PaddingValues(
            top = topNavClearance + 14.dp,
            bottom = bottomNavClearance + 24.dp,
            start = 20.dp,
            end = 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Studio Header
        item {
            Column {
                Text(
                    text = "Prism Stream Studio",
                    color = LiquidTextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = OutfitFontFamily
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(PrismMint)
                    )
                    Text(
                        text = statusMessage,
                        color = LiquidTextSecondary,
                        fontSize = 12.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            }
        }

        // URL Input & Action Glass Studio Card
        item {
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                fillColor = GlassFillLight,
                accentHighlight = true
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_default_video_thumb_1796633410732),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alpha = 0.34f,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color(0x44040A12), Color(0xEE071321))
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "NETWORK PLAYER FEED",
                                color = Color(0xFF7BF2FF),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                            Text(
                                text = "FFmpeg + Media3",
                                color = Color(0xFF14F195),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GlassURLInput(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            placeholder = "https://example.com/playlist.m3u8",
                            onPasteClick = {
                                val clip = clipboard.getText()?.text?.trim()
                                if (!clip.isNullOrBlank()) {
                                    urlInput = clip
                                    statusMessage = "URL pasted from clipboard"
                                }
                            }
                        )

                        GlassTextField(
                            value = titleInput,
                            onValueChange = { titleInput = it },
                            placeholder = "Stream Title (optional)"
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showHeaders = !showHeaders }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = LiquidAccentBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Custom HTTP Headers",
                                    color = LiquidTextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = OutfitFontFamily
                                )
                            }
                            Icon(
                                imageVector = if (showHeaders) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Toggle Headers",
                                tint = LiquidTextSecondary
                            )
                        }

                        AnimatedVisibility(visible = showHeaders) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassTextField(
                                    value = userAgent,
                                    onValueChange = { userAgent = it },
                                    placeholder = "User-Agent (e.g. PrismPlay/3.0)"
                                )
                                GlassTextField(
                                    value = referer,
                                    onValueChange = { referer = it },
                                    placeholder = "Referer (e.g. https://domain.com)"
                                )
                                GlassTextField(
                                    value = authorization,
                                    onValueChange = { authorization = it },
                                    placeholder = "Authorization (e.g. Bearer token)"
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GlassButton(
                                text = "Play Stream",
                                icon = Icons.Default.PlayArrow,
                                onClick = { launchStream() },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("play_stream_button")
                            )

                            GlassSurface(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable {
                                        val cleanUrl = urlInput.trim()
                                        if (cleanUrl.isNotEmpty()) {
                                            val cleanTitle = titleInput.trim().ifEmpty {
                                                cleanUrl.substringAfterLast("/").substringBefore("?").ifEmpty { "Bookmarked Stream" }
                                            }
                                            onAddBookmark(
                                                cleanUrl,
                                                cleanTitle,
                                                userAgent.ifBlank { null },
                                                referer.ifBlank { null },
                                                authorization.ifBlank { null }
                                            )
                                            statusMessage = "Stream saved to bookmarks"
                                        }
                                    }
                                    .testTag("bookmark_stream_button"),
                                shape = RoundedCornerShape(16.dp),
                                fillColor = GlassFillMedium
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BookmarkAdd,
                                    contentDescription = "Bookmark Stream",
                                    tint = LiquidAccentBright,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Test URLs 2x2 Crystal Grid
        item {
            Text(
                text = "Quick Stream Presets",
                color = LiquidTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily
            )
            Spacer(modifier = Modifier.height(8.dp))
            val presets = listOf(
                Triple("HLS", "Mux HLS", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"),
                Triple("DASH", "Akamai DASH", "https://dash.akamaized.net/akamai/bbb_30fps/bbb_30fps.mpd"),
                Triple("MP4", "Tears of Steel", "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4"),
                Triple("MP3", "Audio Stream", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3")
            )
            val protoColors = listOf(LiquidAccentBright, PrismMint, PrismMagenta, Color(0xFFFFB84D))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.chunked(2).forEachIndexed { rowIdx, rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowPresets.forEachIndexed { colIdx, (proto, title, presetUrl) ->
                            val chipColor = protoColors[(rowIdx * 2 + colIdx) % protoColors.size]
                            GlassSurface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        urlInput = presetUrl
                                        titleInput = title
                                        statusMessage = "$proto preset loaded"
                                    },
                                shape = RoundedCornerShape(16.dp),
                                fillColor = GlassFillSubtle
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(chipColor.copy(alpha = 0.16f))
                                            .border(0.6.dp, chipColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = proto,
                                            color = chipColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    }
                                    Text(
                                        text = title,
                                        color = LiquidTextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = OutfitFontFamily,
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

        // Bookmarked Streams
        item {
            Text(
                text = "Bookmarked Streams (${bookmarks.size})",
                color = LiquidTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily
            )
        }

        if (bookmarks.isEmpty()) {
            item {
                GlassSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    fillColor = GlassFillSubtle
                ) {
                    Text(
                        text = "No bookmarked URLs yet. Tap the bookmark icon next to Play Stream to save one.",
                        color = LiquidTextSecondary,
                        fontSize = 13.sp,
                        fontFamily = PlusJakartaFontFamily,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(bookmarks, key = { "bm_${it.id}" }) { bm ->
                val bmHeaders = remember(bm.userAgent, bm.referer, bm.authHeader) {
                    buildMap {
                        bm.userAgent?.let { put("User-Agent", it) }
                        bm.referer?.let { put("Referer", it) }
                        bm.authHeader?.let { put("Authorization", it) }
                    }
                }
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = {
                                onPlayStream(bm.url, bm.title, bmHeaders)
                            },
                            onLongClick = { copyUrlToClipboard(bm.url) }
                        ),
                    shape = RoundedCornerShape(18.dp),
                    fillColor = GlassFillSubtle
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 74.dp, height = 46.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .border(0.6.dp, GlassBorderTop, RoundedCornerShape(11.dp))
                        ) {
                            VideoThumbnailPreview(
                                uri = bm.url,
                                isStream = true,
                                headers = bmHeaders,
                                showFallbackBadge = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bm.title,
                                color = LiquidTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = bm.url,
                                color = LiquidTextSecondary,
                                fontSize = 11.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { copyUrlToClipboard(bm.url) },
                            modifier = Modifier.testTag("copy_bookmark_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy URL",
                                tint = PrismMint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete Bookmark",
                                tint = LiquidCoral,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Recently Played URLs
        if (streamHistory.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recently Played URLs",
                        color = LiquidTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    Text(
                        text = "Long-press or tap copy",
                        color = LiquidTextMuted,
                        fontSize = 11.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                }
            }
            items(streamHistory.take(10), key = { "sh_${it.uri}" }) { item ->
                GlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = { onPlayStream(item.uri, item.title, emptyMap()) },
                            onLongClick = { copyUrlToClipboard(item.uri) }
                        ),
                    shape = RoundedCornerShape(18.dp),
                    fillColor = GlassFillSubtle
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 74.dp, height = 46.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .border(0.6.dp, GlassBorderTop, RoundedCornerShape(11.dp))
                        ) {
                            VideoThumbnailPreview(
                                uri = item.uri,
                                isStream = true,
                                showFallbackBadge = false,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                color = LiquidTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.uri,
                                color = LiquidTextSecondary,
                                fontSize = 11.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.lastPositionMs > 0) {
                                Text(
                                    text = "Last position ${formatDuration(item.lastPositionMs)}",
                                    color = PrismMint,
                                    fontSize = 10.sp,
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            }
                        }
                        IconButton(
                            onClick = { copyUrlToClipboard(item.uri) },
                            modifier = Modifier.testTag("copy_recent_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy URL",
                                tint = LiquidAccentBright,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = { onDeleteHistoryItem(item.uri) }) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Remove History",
                                tint = LiquidTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        fillColor = GlassFillSubtle
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = LiquidTextMuted,
                    fontSize = 13.sp,
                    fontFamily = PlusJakartaFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = TextStyle(
                    color = LiquidTextPrimary,
                    fontSize = 13.sp,
                    fontFamily = PlusJakartaFontFamily
                ),
                cursorBrush = SolidColor(LiquidAccent),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
