package com.example.ui.components

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.player.formatDuration
import com.example.ui.theme.GlassBorderBottom
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillLight
import com.example.ui.theme.GlassFillMedium
import com.example.ui.theme.GlassFillMenu
import com.example.ui.theme.GlassFillSheet
import com.example.ui.theme.GlassFillSubtle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiquidAccent
import com.example.ui.theme.LiquidAccentBright
import com.example.ui.theme.LiquidAccentSoft
import com.example.ui.theme.LiquidCoral
import com.example.ui.theme.LiquidOnAccent
import com.example.ui.theme.LiquidTextMuted
import com.example.ui.theme.LiquidTextPrimary
import com.example.ui.theme.LiquidTextSecondary
import com.example.ui.theme.LocalPrismColors
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.PrismMagenta
import com.example.ui.theme.PrismMint
import kotlin.math.cos
import kotlin.math.sin

/**
 * Checks whether hardware-accelerated RenderEffect blur is supported and device is not low-RAM.
 */
@Composable
fun rememberSupportsHardwareBlur(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            false
        } else {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.isLowRamDevice != true
        }
    }
}

/**
 * PrismPlay Aurora Mesh Backdrop (adapts cleanly to Dark and Light themes).
 */
@Composable
fun LiquidAmbientBackdrop(
    modifier: Modifier = Modifier
) {
    val palette = LocalPrismColors.current
    val supportsBlur = rememberSupportsHardwareBlur()
    val infiniteTransition = rememberInfiniteTransition(label = "prismAuroraDrift")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auroraPhase"
    )

    val isDark = palette.isDark

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        palette.bgTop,
                        palette.bgPrimary,
                        palette.bgBottom
                    )
                )
            )
    ) {
        val ambientModifier = if (supportsBlur) {
            Modifier
                .fillMaxSize()
                .blur(88.dp)
        } else {
            Modifier.fillMaxSize()
        }

        Canvas(modifier = ambientModifier) {
            val dx = cos(phase) * size.width * 0.06f
            val dy = sin(phase) * size.height * 0.04f

            val cyanCenter = Offset(size.width * 0.16f + dx, size.height * 0.11f + dy)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(Color(0x4200D4FF), Color(0x1400D4FF), Color(0x0000D4FF))
                    } else {
                        listOf(Color(0x521CCEFF), Color(0x201CCEFF), Color(0x001CCEFF))
                    },
                    center = cyanCenter,
                    radius = size.width * 0.68f
                ),
                radius = size.width * 0.68f,
                center = cyanCenter
            )

            val mintCenter = Offset(size.width * 0.88f - dx, size.height * 0.42f - dy)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(Color(0x3614F195), Color(0x1014F195), Color(0x0014F195))
                    } else {
                        listOf(Color(0x4210D995), Color(0x1610D995), Color(0x0010D995))
                    },
                    center = mintCenter,
                    radius = size.width * 0.62f
                ),
                radius = size.width * 0.62f,
                center = mintCenter
            )

            val roseCenter = Offset(size.width * 0.24f - dy, size.height * 0.84f + dx * 0.5f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDark) {
                        listOf(Color(0x2EFF4D8D), Color(0x00FF4D8D))
                    } else {
                        listOf(Color(0x30F472B6), Color(0x00F472B6))
                    },
                    center = roseCenter,
                    radius = size.width * 0.64f
                ),
                radius = size.width * 0.64f,
                center = roseCenter
            )

            val beamPath = Path().apply {
                moveTo(0f, size.height * 0.25f)
                lineTo(size.width, size.height * 0.05f)
                lineTo(size.width, size.height * 0.22f)
                lineTo(0f, size.height * 0.44f)
                close()
            }
            drawPath(
                path = beamPath,
                brush = Brush.linearGradient(
                    colors = if (isDark) {
                        listOf(Color(0x0000D4FF), Color(0x1800D4FF), Color(0x0C14F195), Color(0x0014F195))
                    } else {
                        listOf(Color(0x00FFFFFF), Color(0x4DFFFFFF), Color(0x2400B4D8), Color(0x00FFFFFF))
                    }
                )
            )
        }
    }
}

/**
 * Diagonal Prism Frosted Glass Container (Light & Dark aware).
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    fillColor: Color = GlassFillLight,
    accentHighlight: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalPrismColors.current
    val borderBrush = Brush.linearGradient(
        colors = if (accentHighlight) {
            listOf(
                if (palette.isDark) Color(0xAAFFFFFF) else Color(0xFFFFFFFF),
                palette.accent.copy(alpha = if (palette.isDark) 0.72f else 0.55f),
                palette.mint.copy(alpha = if (palette.isDark) 0.35f else 0.32f)
            )
        } else {
            listOf(
                palette.glassBorderTop,
                if (palette.isDark) Color(0x1EE0F7FF) else Color(0x88FFFFFF),
                palette.glassBorderBottom
            )
        },
        start = Offset.Zero,
        end = Offset(600f, 600f)
    )

    val fillBrush = Brush.linearGradient(
        colors = listOf(
            fillColor.copy(alpha = (fillColor.alpha + 0.08f).coerceAtMost(0.96f)),
            fillColor,
            fillColor.copy(alpha = (fillColor.alpha * 0.82f).coerceAtLeast(0.04f))
        ),
        start = Offset.Zero,
        end = Offset(700f, 700f)
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(brush = fillBrush, shape = shape)
            .border(width = 1.dp, brush = borderBrush, shape = shape),
        content = content
    )
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isPrimary: Boolean = true,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1f,
        animationSpec = tween(140),
        label = "prismButtonScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            !enabled -> GlassFillSubtle
            isPrimary -> LiquidAccent
            else -> GlassFillMedium
        },
        animationSpec = tween(200),
        label = "prismButtonBg"
    )

    val shape = RoundedCornerShape(16.dp)
    val primaryBrush = Brush.horizontalGradient(
        colors = listOf(
            LiquidAccent,
            PrismMint
        )
    )

    Box(
        modifier = modifier
            .scale(scale)
            .height(48.dp)
            .clip(shape)
            .then(
                if (isPrimary && enabled) {
                    Modifier.background(primaryBrush, shape)
                } else {
                    Modifier.background(bgColor, shape)
                }
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        if (isPrimary && enabled) Color(0xAAFFFFFF) else GlassBorderTop,
                        GlassBorderBottom
                    )
                ),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = when {
                        !enabled -> LiquidTextMuted
                        isPrimary -> LiquidOnAccent
                        else -> LiquidTextPrimary
                    },
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                color = when {
                    !enabled -> LiquidTextMuted
                    isPrimary -> LiquidOnAccent
                    else -> LiquidTextPrimary
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = OutfitFontFamily
            )
        }
    }
}

@Composable
fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
    bufferedRatio: Float = 0f,
    accentColor: Color = LiquidAccent
) {
    var isDragging by remember { mutableStateOf(false) }
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val mintColor = PrismMint
    val isDark = LocalPrismColors.current.isDark

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                    val ratio = (offset.x / widthPx).coerceIn(0f, 1f)
                    currentOnValueChange(ratio)
                    currentOnValueChangeFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val widthPx = size.width.toFloat().coerceAtLeast(1f)
                        val ratio = (offset.x / widthPx).coerceIn(0f, 1f)
                        currentOnValueChange(ratio)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val widthPx = size.width.toFloat().coerceAtLeast(1f)
                        val ratio = (change.position.x / widthPx).coerceIn(0f, 1f)
                        currentOnValueChange(ratio)
                    },
                    onDragEnd = {
                        isDragging = false
                        currentOnValueChangeFinished()
                    },
                    onDragCancel = {
                        isDragging = false
                        currentOnValueChangeFinished()
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
        ) {
            val trackH = if (isDragging) 6.dp.toPx() else 4.dp.toPx()
            val cy = size.height / 2f
            val topY = cy - trackH / 2f
            val corner = CornerRadius(trackH / 2f, trackH / 2f)

            drawRoundRect(
                color = if (isDark) Color(0x2EE0F7FF) else Color(0x330077A8),
                topLeft = Offset(0f, topY),
                size = Size(size.width, trackH),
                cornerRadius = corner
            )

            val bufW = size.width * bufferedRatio.coerceIn(0f, 1f)
            if (bufW > 0f) {
                drawRoundRect(
                    color = if (isDark) Color(0x55E0F7FF) else Color(0x550077A8),
                    topLeft = Offset(0f, topY),
                    size = Size(bufW, trackH),
                    cornerRadius = corner
                )
            }

            val activeW = size.width * value.coerceIn(0f, 1f)
            if (activeW > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(accentColor, mintColor)
                    ),
                    topLeft = Offset(0f, topY),
                    size = Size(activeW, trackH),
                    cornerRadius = corner
                )
            }

            val thumbRadius = if (isDragging) 9.dp.toPx() else 6.5.dp.toPx()
            val cx = activeW.coerceIn(thumbRadius, (size.width - thumbRadius).coerceAtLeast(thumbRadius))
            drawCircle(
                color = accentColor.copy(alpha = 0.36f),
                radius = thumbRadius * 1.55f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = Offset(cx, cy)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        dragHandle = null
    ) {
        GlassSurface(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            shape = RoundedCornerShape(28.dp),
            fillColor = GlassFillSheet,
            accentHighlight = true
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(44.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(LiquidAccent, PrismMint)
                            )
                        )
                )
                Spacer(modifier = Modifier.height(14.dp))
                content()
            }
        }
    }
}

@Composable
fun GlassDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest) {
        GlassSurface(
            modifier = modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            fillColor = GlassFillSheet,
            accentHighlight = true
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                content = content
            )
        }
    }
}

data class GlassMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun GlassPopupMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    items: List<GlassMenuItem>,
    modifier: Modifier = Modifier
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier
            .background(GlassFillMenu, RoundedCornerShape(18.dp))
            .border(1.dp, GlassBorderTop, RoundedCornerShape(18.dp))
    ) {
        items.forEach { item ->
            DropdownMenuItem(
                text = {
                    Text(
                        text = item.label,
                        color = if (item.isDestructive) LiquidCoral else LiquidTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = PlusJakartaFontFamily
                    )
                },
                leadingIcon = item.icon?.let { iconVec ->
                    {
                        Icon(
                            imageVector = iconVec,
                            contentDescription = null,
                            tint = if (item.isDestructive) LiquidCoral else LiquidAccentBright,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                onClick = {
                    onDismissRequest()
                    item.onClick()
                }
            )
        }
    }
}

@Composable
fun GlassControlPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    content: @Composable BoxScope.() -> Unit
) {
    GlassSurface(
        modifier = modifier,
        shape = shape,
        fillColor = GlassFillDark,
        content = content
    )
}

@Composable
fun GlassSettingsPanel(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier
    ) {
        Text(
            text = title,
            color = LiquidTextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = OutfitFontFamily
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                color = LiquidTextSecondary,
                fontSize = 12.sp,
                fontFamily = PlusJakartaFontFamily
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        content()
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
fun GlassURLInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onPasteClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "stream_url_input"
) {
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        fillColor = LiquidAccentSoft,
        accentHighlight = value.isNotEmpty()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(LiquidAccentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Public,
                    contentDescription = null,
                    tint = LiquidAccentBright,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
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
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    cursorBrush = SolidColor(LiquidAccent),
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear URL",
                        tint = LiquidTextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            IconButton(
                onClick = onPasteClick,
                modifier = Modifier
                    .size(34.dp)
                    .testTag("paste_url_button")
            ) {
                Icon(
                    imageVector = Icons.Default.ContentPaste,
                    contentDescription = "Paste URL",
                    tint = PrismMint,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

/**
 * Extracts thumbnails for both local videos (MediaStore + MediaMetadataRetriever fallback)
 * AND online video links (MP4/MKV/WebM + HLS .m3u8 first-segment frame extraction),
 * with a crisp bundled default cinema prism thumbnail if no frame is available.
 */
@Composable
fun VideoThumbnailPreview(
    uri: String,
    isStream: Boolean,
    modifier: Modifier = Modifier,
    isAudio: Boolean = false,
    albumId: Long = 0L,
    headers: Map<String, String> = emptyMap(),
    showFallbackBadge: Boolean = true
) {
    val context = LocalContext.current
    var bitmap by remember(uri, isAudio, albumId) {
        mutableStateOf(VideoThumbnailLoader.getCached(uri, isAudio))
    }

    LaunchedEffect(uri, isStream, isAudio, albumId, headers) {
        if (bitmap == null && uri.isNotBlank()) {
            val loaded = VideoThumbnailLoader.loadThumbnail(
                context = context,
                uriString = uri,
                isStream = isStream,
                isAudio = isAudio,
                albumId = albumId,
                headers = headers
            )
            if (loaded != null) {
                bitmap = loaded
            }
        }
    }

    Box(
        modifier = modifier.background(Color(0xFF07131F)),
        contentAlignment = Alignment.Center
    ) {
        val loadedBitmap = bitmap
        if (loadedBitmap != null) {
            Image(
                bitmap = loadedBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isAudio) {
            // Dedicated Prism Hi-Res Audio Album Art Cover when track has no embedded picture
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF0A2239),
                                Color(0xFF082E3A),
                                Color(0xFF151738)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxR = size.minDimension * 0.44f
                    drawCircle(
                        color = Color(0x2800D4FF),
                        radius = maxR * 1.18f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = Color(0xAA04111C),
                        radius = maxR * 0.86f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = Color(0x4414F195),
                        radius = maxR * 0.64f,
                        center = Offset(cx, cy)
                    )
                }
                if (showFallbackBadge) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xC0051624))
                            .border(1.dp, Color(0xAA14F195), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = "Audio Track",
                            tint = Color(0xFF14F195),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        } else {
            // Bundled default prism cinema thumbnail artwork
            Image(
                painter = painterResource(id = R.drawable.img_default_video_thumb_1796633410732),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.94f,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0x18040A12),
                                Color(0x6E040A12)
                            )
                        )
                    )
            )
        }
    }
}

@Composable
fun GlassVideoCard(
    title: String,
    uri: String,
    durationMs: Long,
    isStream: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progressPercent: Float = 0f,
    resolution: String? = null,
    isAudio: Boolean = false,
    albumId: Long = 0L,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    width: Dp = 212.dp,
    thumbnailHeight: Dp = 118.dp
) {
    GlassSurface(
        modifier = modifier
            .width(width)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        fillColor = GlassFillSubtle
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, top = 6.dp)
                    .height(thumbnailHeight)
                    .clip(RoundedCornerShape(15.dp))
            ) {
                VideoThumbnailPreview(
                    uri = uri,
                    isStream = isStream,
                    isAudio = isAudio,
                    albumId = albumId,
                    modifier = Modifier.fillMaxSize()
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0x00040A12),
                                    Color(0x88040A12)
                                )
                            )
                        )
                )

                if (!resolution.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xB805101B))
                            .border(0.6.dp, Color(0x66E6FAFF), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = resolution,
                            color = Color(0xFF7BF2FF),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }

                if (onToggleFavorite != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0xA605101B))
                            .border(0.5.dp, Color(0x66E6FAFF), CircleShape)
                            .clickable(onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) PrismMagenta else Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0x7000BFE8))
                            .border(0.75.dp, Color(0xB8FFFFFF), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    if (durationMs > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xBA05101B))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = formatDuration(durationMs),
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )
                        }
                    }
                }

                if (progressPercent > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color(0x44FFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progressPercent.coerceIn(0f, 1f))
                                .height(3.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(LiquidAccent, PrismMint)
                                    )
                                )
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = title,
                    color = LiquidTextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = OutfitFontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when {
                        isAudio && isStream -> "Audio Stream"
                        isAudio -> "Hi-Res Audio"
                        isStream -> "Network Stream"
                        else -> "Local Cinema"
                    },
                    color = LiquidTextSecondary,
                    fontSize = 11.sp,
                    fontFamily = PlusJakartaFontFamily,
                    maxLines = 1
                )
            }
        }
    }
}
