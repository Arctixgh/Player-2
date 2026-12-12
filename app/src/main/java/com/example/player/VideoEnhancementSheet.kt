package com.example.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Deblur
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tonality
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PlusJakartaFontFamily
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Individual real-time video picture adjustment parameters supported by [VideoEnhancementEngine].
 */
enum class VideoEnhancementParameter(
    val id: String,
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
    val range: ClosedFloatingPointRange<Float>,
    val neutralValue: Float,
    val isBipolar: Boolean
) {
    BRIGHTNESS(
        id = "brightness",
        label = "Brightness",
        shortLabel = "Bright",
        icon = Icons.Filled.Brightness6,
        range = -0.50f..0.50f,
        neutralValue = 0f,
        isBipolar = true
    ),
    CONTRAST(
        id = "contrast",
        label = "Contrast",
        shortLabel = "Contrast",
        icon = Icons.Filled.Contrast,
        range = 0.50f..1.75f,
        neutralValue = 1.0f,
        isBipolar = true
    ),
    SATURATION(
        id = "saturation",
        label = "Saturation",
        shortLabel = "Color",
        icon = Icons.Filled.Palette,
        range = 0f..2.0f,
        neutralValue = 1.0f,
        isBipolar = true
    ),
    GAMMA(
        id = "gamma",
        label = "Gamma",
        shortLabel = "Gamma",
        icon = Icons.Filled.Tonality,
        range = 0.50f..2.00f,
        neutralValue = 1.0f,
        isBipolar = true
    ),
    TEMPERATURE(
        id = "temperature",
        label = "Color Temperature",
        shortLabel = "Temp",
        icon = Icons.Filled.WbSunny,
        range = -1.0f..1.0f,
        neutralValue = 0f,
        isBipolar = true
    ),
    SHARPENING(
        id = "sharpening",
        label = "Sharpening",
        shortLabel = "Sharp",
        icon = Icons.Filled.Deblur,
        range = 0f..1.0f,
        neutralValue = 0f,
        isBipolar = false
    );

    fun valueOf(config: VideoEnhancementConfig): Float = when (this) {
        BRIGHTNESS -> config.brightness
        CONTRAST -> config.contrast
        SATURATION -> config.saturation
        GAMMA -> config.gamma
        TEMPERATURE -> config.temperature
        SHARPENING -> config.sharpening
    }.coerceIn(range.start, range.endInclusive)

    fun applyTo(config: VideoEnhancementConfig, value: Float): VideoEnhancementConfig {
        val clamped = value.coerceIn(range.start, range.endInclusive)
        return when (this) {
            BRIGHTNESS -> config.withManualAdjustment(brightness = clamped)
            CONTRAST -> config.withManualAdjustment(contrast = clamped)
            SATURATION -> config.withManualAdjustment(saturation = clamped)
            GAMMA -> config.withManualAdjustment(gamma = clamped)
            TEMPERATURE -> config.withManualAdjustment(temperature = clamped)
            SHARPENING -> config.withManualAdjustment(sharpening = clamped)
        }
    }

    fun formatValue(value: Float, isSupported: Boolean = true): String {
        if (!isSupported) return "Unsupported"
        return when (this) {
            BRIGHTNESS -> formatSignedPercent(value * 100f)
            CONTRAST -> "${(value * 100f).roundToInt()}%"
            SATURATION -> "${(value * 100f).roundToInt()}%"
            GAMMA -> String.format(Locale.US, "%.2f", value)
            TEMPERATURE -> when {
                value > 0.02f -> "Warm +${(value * 100f).roundToInt()}"
                value < -0.02f -> "Cool ${(value * 100f).roundToInt()}"
                else -> "Neutral"
            }
            SHARPENING -> "${(value * 100f).roundToInt()}%"
        }
    }

    fun normalizedFraction(value: Float): Float {
        val span = (range.endInclusive - range.start).coerceAtLeast(0.001f)
        return ((value - range.start) / span).coerceIn(0f, 1f)
    }

    fun neutralFraction(): Float = normalizedFraction(neutralValue)
}

private sealed interface ActiveImmersiveControl {
    data class ColorParam(val parameter: VideoEnhancementParameter) : ActiveImmersiveControl
    data object NightModeIntensity : ActiveImmersiveControl
}

/**
 * Interactive real-time Video Enhancement controller with Immersive Floating Horizontal Slider Mode.
 *
 * - Displays the full controller (presets, horizontal sliders, independent Night Mode low-brightness
 *   filter with quick presets, reset, remember toggle) when opened.
 * - Immediately hides the entire controller and backdrop scrim the moment the user begins
 *   interacting with any slider, displaying ONLY a sleek floating horizontal slider over the
 *   unobstructed live video so changes can be judged in real time.
 * - Smoothly restores the complete controller as soon as the user releases the slider.
 */
@Composable
fun VideoEnhancementSheet(
    config: VideoEnhancementConfig,
    capability: VideoEnhancementCapability,
    rememberAdjustments: Boolean,
    onSelectPreset: (VideoEnhancementPreset) -> Unit,
    onUpdateConfig: (VideoEnhancementConfig) -> Unit,
    onReset: () -> Unit,
    onToggleRememberAdjustments: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onImmersiveSliderActiveChange: (Boolean) -> Unit = {}
) {
    val safeConfig = config.clamped()
    var activeImmersiveControl by remember { mutableStateOf<ActiveImmersiveControl?>(null) }
    var lastImmersiveControl by remember {
        mutableStateOf<ActiveImmersiveControl>(ActiveImmersiveControl.ColorParam(VideoEnhancementParameter.BRIGHTNESS))
    }

    val isImmersive = activeImmersiveControl != null
    LaunchedEffect(activeImmersiveControl) {
        activeImmersiveControl?.let { lastImmersiveControl = it }
        onImmersiveSliderActiveChange(activeImmersiveControl != null)
    }
    DisposableEffect(Unit) {
        onDispose { onImmersiveSliderActiveChange(false) }
    }

    BackHandler {
        if (activeImmersiveControl != null) {
            activeImmersiveControl = null
        } else {
            onDismiss()
        }
    }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (isImmersive) 0f else 0.56f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "video_enhance_scrim_alpha"
    )
    val sheetAlpha by animateFloatAsState(
        targetValue = if (isImmersive) 0f else 1f,
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "video_enhance_sheet_alpha"
    )
    val sheetScale by animateFloatAsState(
        targetValue = if (isImmersive) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "video_enhance_sheet_scale"
    )
    val sheetTranslationY by animateDpAsState(
        targetValue = if (isImmersive) 30.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "video_enhance_sheet_translation"
    )

    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val safeDrawingPadding = WindowInsets.safeDrawing.asPaddingValues()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val cutoutBottom = WindowInsets.displayCutout.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val topSafeInset = safeDrawingPadding.calculateTopPadding()
    val startSafeInset = safeDrawingPadding.calculateStartPadding(layoutDirection)
    val endSafeInset = safeDrawingPadding.calculateEndPadding(layoutDirection)
    val sheetBottomInset = (maxOf(navBottom, cutoutBottom) - imeBottom).coerceAtLeast(0.dp)

    // Smooth slide-down-to-dismiss matching PrismBottomSheet, disabled while dragging an immersive slider
    val sheetOffsetY = remember { Animatable(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(with(density) { 420.dp.toPx() }) }
    var lastDragVelocityPx by remember { mutableFloatStateOf(0f) }
    val baseDismissThresholdPx = with(density) { 88.dp.toPx() }
    val scrollState = rememberScrollState()
    val latestIsImmersive by rememberUpdatedState(isImmersive)
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    LaunchedEffect(isImmersive) {
        if (isImmersive && sheetOffsetY.value != 0f) {
            sheetOffsetY.snapTo(0f)
        }
    }

    fun settleOrDismissSheet(velocityY: Float = 0f) {
        if (latestIsImmersive) {
            coroutineScope.launch { sheetOffsetY.snapTo(0f) }
            return
        }
        val thresholdPx = minOf(
            baseDismissThresholdPx,
            (sheetHeightPx * 0.22f).coerceAtLeast(with(density) { 52.dp.toPx() })
        )
        val shouldDismiss = sheetOffsetY.value >= thresholdPx ||
            (sheetOffsetY.value >= with(density) { 24.dp.toPx() } && velocityY >= 780f)
        if (shouldDismiss) {
            coroutineScope.launch {
                sheetOffsetY.animateTo(
                    targetValue = sheetHeightPx.coerceAtLeast(320f),
                    animationSpec = tween(durationMillis = 165)
                )
                latestOnDismiss()
            }
        } else {
            coroutineScope.launch {
                sheetOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }
        }
    }

    val sheetNestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (latestIsImmersive) return Offset.Zero
                if (source == NestedScrollSource.UserInput && sheetOffsetY.value > 0f && available.y < 0f) {
                    val consumedY = maxOf(available.y, -sheetOffsetY.value)
                    coroutineScope.launch {
                        sheetOffsetY.snapTo((sheetOffsetY.value + consumedY).coerceAtLeast(0f))
                    }
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (latestIsImmersive) return Offset.Zero
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    coroutineScope.launch {
                        sheetOffsetY.snapTo((sheetOffsetY.value + available.y).coerceAtLeast(0f))
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!latestIsImmersive && sheetOffsetY.value > 0f) {
                    settleOrDismissSheet(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!latestIsImmersive && sheetOffsetY.value > 0f) {
                    settleOrDismissSheet(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val dragProgress = (sheetOffsetY.value / sheetHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val effectiveScrimAlpha = (scrimAlpha * (1f - dragProgress * 0.65f)).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
    ) {
        // Backdrop scrim — completely transparent during immersive slider mode so the live video stays 100% clear
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = effectiveScrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!isImmersive) onDismiss() }
                )
        )

        // Complete Video Enhancement controller — smoothly fades, scales & slides away during slider drag
        // while keeping the modifier hierarchy structurally stable so the active touch gesture never cancels.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topSafeInset, start = startSafeInset, end = endSafeInset)
                .imePadding()
                .graphicsLayer {
                    alpha = sheetAlpha
                    scaleX = sheetScale
                    scaleY = sheetScale
                    translationY = with(density) { sheetTranslationY.toPx() }
                }
        ) {
            val isLandscape = maxWidth > maxHeight
            val isWideSheet = maxWidth >= 520.dp && (isLandscape || maxWidth >= 600.dp)
            val maxSheetHeight = (maxHeight * if (isLandscape) 0.92f else 0.86f).coerceAtMost(maxHeight)
            val maxSheetWidth = if (isWideSheet) 720.dp else 560.dp
            val horizontalEdgeMargin = if (isWideSheet) 12.dp else 0.dp

            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { if (!isImmersive) onDismiss() }
                        )
                )

                Surface(
                    modifier = Modifier
                        .padding(horizontal = horizontalEdgeMargin)
                        .fillMaxWidth()
                        .widthIn(max = maxSheetWidth)
                        .heightIn(max = maxSheetHeight)
                        .onSizeChanged { size ->
                            if (size.height > 0) {
                                sheetHeightPx = size.height.toFloat()
                            }
                        }
                        .offset { IntOffset(0, sheetOffsetY.value.roundToInt()) }
                        .nestedScroll(sheetNestedScrollConnection)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    lastDragVelocityPx = 0f
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    if (latestIsImmersive) return@detectVerticalDragGestures
                                    val canDragSheet = scrollState.value == 0 || sheetOffsetY.value > 0f
                                    if (canDragSheet && (dragAmount > 0f || sheetOffsetY.value > 0f)) {
                                        change.consume()
                                        lastDragVelocityPx = dragAmount * 45f
                                        coroutineScope.launch {
                                            sheetOffsetY.snapTo((sheetOffsetY.value + dragAmount).coerceAtLeast(0f))
                                        }
                                    }
                                },
                                onDragEnd = {
                                    if (!latestIsImmersive && sheetOffsetY.value > 0f) {
                                        settleOrDismissSheet(lastDragVelocityPx)
                                    }
                                },
                                onDragCancel = {
                                    if (!latestIsImmersive && sheetOffsetY.value > 0f) {
                                        settleOrDismissSheet(0f)
                                    }
                                }
                            )
                        }
                        .testTag("prism_bottom_sheet_surface"),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = PlayerPalette.surface,
                    border = BorderStroke(1.dp, PlayerPalette.border),
                    shadowElevation = 16.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = sheetBottomInset)
                            .padding(
                                horizontal = if (isLandscape) 18.dp else 20.dp,
                                vertical = if (isLandscape) 10.dp else 14.dp
                            )
                    ) {
                        // Drag handle & sheet header (always draggable to dismiss)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onDragStart = {
                                            lastDragVelocityPx = 0f
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            if (!latestIsImmersive && (dragAmount > 0f || sheetOffsetY.value > 0f)) {
                                                change.consume()
                                                lastDragVelocityPx = dragAmount * 48f
                                                coroutineScope.launch {
                                                    sheetOffsetY.snapTo((sheetOffsetY.value + dragAmount).coerceAtLeast(0f))
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            if (!latestIsImmersive && sheetOffsetY.value > 0f) {
                                                settleOrDismissSheet(lastDragVelocityPx)
                                            }
                                        },
                                        onDragCancel = {
                                            if (!latestIsImmersive && sheetOffsetY.value > 0f) {
                                                settleOrDismissSheet(0f)
                                            }
                                        }
                                    )
                                }
                                .testTag("sheet_drag_header")
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .width(36.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(PlayerPalette.borderStrong)
                                    .testTag("video_enhancement_drag_handle")
                            )
                            Spacer(modifier = Modifier.height(if (isLandscape) 8.dp else 12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Video Enhancement",
                                        color = PlayerPalette.textPrimary,
                                        fontSize = if (isLandscape) 16.sp else 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Slide any control left or right for unobstructed live preview",
                                        color = PlayerPalette.textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = PlusJakartaFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(PlayerPalette.surfaceElevated)
                                        .clickable(enabled = !isImmersive, onClick = onDismiss)
                                        .testTag("sheet_close_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close video enhancement",
                                        tint = PlayerPalette.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(if (isLandscape) 8.dp else 12.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(scrollState)
                                .testTag("video_enhancement_sheet"),
                            verticalArrangement = Arrangement.spacedBy(11.dp)
                        ) {
                            // Pipeline status & quick reset row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(PlayerPalette.surfaceElevated)
                                        .border(1.dp, PlayerPalette.border, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoFixHigh,
                                        contentDescription = null,
                                        tint = if (capability.isPipelineSupported) PlayerPalette.accent else PlayerPalette.textMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = capability.pipelineLabel,
                                        color = PlayerPalette.textSecondary,
                                        fontFamily = OutfitFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(PlayerPalette.surfaceElevated)
                                        .border(1.dp, PlayerPalette.border, RoundedCornerShape(10.dp))
                                        .clickable(enabled = !isImmersive, onClick = onReset)
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .testTag("video_enhancement_reset_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.RestartAlt,
                                        contentDescription = "Reset video enhancements",
                                        tint = PlayerPalette.accent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Reset",
                                        color = PlayerPalette.textPrimary,
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            if (!capability.isPipelineSupported && !capability.unavailableReason.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PlayerPalette.warning.copy(alpha = 0.14f))
                                        .border(1.dp, PlayerPalette.warning.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .padding(10.dp)
                                        .testTag("video_enhancement_unsupported_banner"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Info,
                                        contentDescription = null,
                                        tint = PlayerPalette.warning,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = capability.unavailableReason,
                                        color = PlayerPalette.textPrimary,
                                        fontFamily = OutfitFontFamily,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            // Preset selector chips
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Preset",
                                    color = PlayerPalette.textSecondary,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    VideoEnhancementPreset.entries.forEach { preset ->
                                        val selected = safeConfig.preset == preset
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (selected) PlayerPalette.accent else PlayerPalette.surfaceElevated
                                                )
                                                .border(
                                                    1.dp,
                                                    if (selected) PlayerPalette.accent else PlayerPalette.border,
                                                    RoundedCornerShape(10.dp)
                                                )
                                                .clickable(enabled = capability.isPipelineSupported && !isImmersive) {
                                                    if (preset == VideoEnhancementPreset.CUSTOM) {
                                                        onUpdateConfig(safeConfig.copy(preset = VideoEnhancementPreset.CUSTOM))
                                                    } else {
                                                        onSelectPreset(preset)
                                                    }
                                                }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                                .testTag("video_preset_${preset.id}")
                                        ) {
                                            Text(
                                                text = preset.label,
                                                color = if (selected) PlayerPalette.onAccent else PlayerPalette.textPrimary,
                                                fontFamily = OutfitFontFamily,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }

                            // Independent enhancement controls — dragging any control activates Immersive Horizontal Slider Mode
                            VideoEnhancementParameter.entries.forEach { param ->
                                val isParamSupported = if (param == VideoEnhancementParameter.SHARPENING) {
                                    capability.isPipelineSupported && capability.isSharpeningSupported
                                } else {
                                    capability.isPipelineSupported
                                }
                                val currentValue = if (isParamSupported) param.valueOf(safeConfig) else param.neutralValue
                                val helperText = if (param == VideoEnhancementParameter.SHARPENING) {
                                    capability.sharpeningUnavailableReason
                                } else null

                                ImmersiveEnhancementSliderRow(
                                    parameter = param,
                                    config = safeConfig,
                                    value = currentValue,
                                    valueLabel = param.formatValue(currentValue, isSupported = isParamSupported),
                                    enabled = isParamSupported,
                                    helperText = helperText,
                                    onDragStarted = {
                                        activeImmersiveControl = ActiveImmersiveControl.ColorParam(param)
                                    },
                                    onUpdateConfig = onUpdateConfig,
                                    onDragEnded = {
                                        if (activeImmersiveControl == ActiveImmersiveControl.ColorParam(param)) {
                                            activeImmersiveControl = null
                                        }
                                    }
                                )
                            }

                            // Independent Night Mode (Low Brightness Video Filter)
                            NightModeEnhancementCard(
                                config = safeConfig,
                                enabled = capability.isNightModeSupported,
                                interactionBlocked = isImmersive,
                                onUpdateConfig = onUpdateConfig,
                                onDragStarted = {
                                    activeImmersiveControl = ActiveImmersiveControl.NightModeIntensity
                                },
                                onDragEnded = {
                                    if (activeImmersiveControl == ActiveImmersiveControl.NightModeIntensity) {
                                        activeImmersiveControl = null
                                    }
                                }
                            )

                            // Remember adjustments toggle
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(PlayerPalette.surfaceElevated)
                                    .border(1.dp, PlayerPalette.border, RoundedCornerShape(12.dp))
                                    .clickable(enabled = !isImmersive) {
                                        onToggleRememberAdjustments(!rememberAdjustments)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("video_enhancement_remember_toggle"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Remember Video Adjustments",
                                        color = PlayerPalette.textPrimary,
                                        fontFamily = OutfitFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "Keep color profile for future videos",
                                        color = PlayerPalette.textSecondary,
                                        fontFamily = OutfitFontFamily,
                                        fontSize = 11.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = rememberAdjustments,
                                    onCheckedChange = { if (!isImmersive) onToggleRememberAdjustments(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = PlayerPalette.onAccent,
                                        checkedTrackColor = PlayerPalette.accent
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                }
            }
        }

        // Floating Immersive Horizontal Slider Overlay — ONLY visible while interacting with an enhancement slider
        AnimatedVisibility(
            visible = isImmersive,
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.95f, animationSpec = tween(180, easing = FastOutSlowInEasing)) +
                slideInVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    initialOffsetY = { it / 3 }
                ),
            exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 0.95f, animationSpec = tween(150, easing = FastOutSlowInEasing)) +
                slideOutVertically(
                    animationSpec = tween(160, easing = FastOutSlowInEasing),
                    targetOffsetY = { it / 3 }
                ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            val activeControl = activeImmersiveControl ?: lastImmersiveControl
            FloatingHorizontalEnhancementSlider(
                control = activeControl,
                config = safeConfig,
                onUpdateConfig = onUpdateConfig,
                onRelease = { activeImmersiveControl = null }
            )
        }
    }
}

@Composable
private fun ImmersiveEnhancementSliderRow(
    parameter: VideoEnhancementParameter,
    config: VideoEnhancementConfig,
    value: Float,
    valueLabel: String,
    enabled: Boolean,
    helperText: String?,
    onDragStarted: () -> Unit,
    onUpdateConfig: (VideoEnhancementConfig) -> Unit,
    onDragEnded: () -> Unit
) {
    val latestConfig by rememberUpdatedState(config)
    val latestOnUpdate by rememberUpdatedState(onUpdateConfig)
    val latestOnDragStarted by rememberUpdatedState(onDragStarted)
    val latestOnDragEnded by rememberUpdatedState(onDragEnded)

    val fraction = parameter.normalizedFraction(value)
    val neutralFraction = parameter.neutralFraction()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = parameter.icon,
                    contentDescription = null,
                    tint = if (enabled) PlayerPalette.textSecondary else PlayerPalette.textMuted,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = parameter.label,
                    color = if (enabled) PlayerPalette.textPrimary else PlayerPalette.textMuted,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
            }
            Text(
                text = valueLabel,
                color = if (enabled) PlayerPalette.accent else PlayerPalette.textMuted,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        }

        // Interactive horizontal slider track: touching/dragging immediately transitions to the floating
        // horizontal slider overlay, tracks smooth left-to-right and right-to-left movement in root
        // coordinates (immune to hide/restore animation), and restores the full controller on release.
        var sliderCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .onGloballyPositioned { sliderCoords = it }
                .semantics(mergeDescendants = true) {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = value,
                        range = parameter.range
                    )
                    if (enabled) {
                        setProgress { target ->
                            latestOnUpdate(parameter.applyTo(latestConfig, target))
                            true
                        }
                    }
                }
                .pointerInput(enabled, parameter) {
                    if (!enabled) return@pointerInput
                    val rangeSpan = (parameter.range.endInclusive - parameter.range.start).coerceAtLeast(0.001f)
                    fun toRootSpace(localOffset: Offset): Offset {
                        val coords = sliderCoords
                        return if (coords != null && coords.isAttached) {
                            coords.localToRoot(localOffset)
                        } else {
                            localOffset
                        }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                        var liveValue = parameter.valueOf(latestConfig)
                        var lastRootPos = toRootSpace(down.position)
                        latestOnDragStarted()

                        try {
                            while (true) {
                                val event = awaitPointerEvent(pass = PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                    ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                val currentRootPos = toRootSpace(change.position)
                                val dx = currentRootPos.x - lastRootPos.x
                                lastRootPos = currentRootPos
                                change.consume()
                                if (abs(dx) > 0.1f) {
                                    val horizontalWidth = size.width.toFloat().coerceAtLeast(160f)
                                    val normalizedDelta = dx / horizontalWidth
                                    liveValue = (liveValue + normalizedDelta * rangeSpan)
                                        .coerceIn(parameter.range.start, parameter.range.endInclusive)
                                    latestOnUpdate(parameter.applyTo(latestConfig, liveValue))
                                }
                            }
                        } finally {
                            latestOnDragEnded()
                        }
                    }
                }
                .testTag("video_slider_${parameter.id}"),
            contentAlignment = Alignment.Center
        ) {
            HorizontalEnhancementTrackCanvas(
                fraction = fraction,
                neutralFraction = neutralFraction,
                isBipolar = parameter.isBipolar,
                enabled = enabled,
                accentColor = PlayerPalette.accent,
                inactiveTrackColor = PlayerPalette.border,
                disabledColor = PlayerPalette.textMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
            )
        }

        if (!helperText.isNullOrBlank()) {
            Text(
                text = helperText,
                color = PlayerPalette.textMuted,
                fontFamily = OutfitFontFamily,
                fontSize = 10.sp
            )
        }
    }
}

/**
 * Dedicated independent Night Mode (Low Brightness Video Filter) section inside Video Enhancement.
 * Features an ON/OFF toggle, 3 quick presets (Dim, Night, Deep Night), and a 0%-100% horizontal
 * intensity slider wired to the same Immersive Floating Horizontal Slider Mode.
 */
@Composable
private fun NightModeEnhancementCard(
    config: VideoEnhancementConfig,
    enabled: Boolean,
    interactionBlocked: Boolean,
    onUpdateConfig: (VideoEnhancementConfig) -> Unit,
    onDragStarted: () -> Unit,
    onDragEnded: () -> Unit
) {
    val latestConfig by rememberUpdatedState(config)
    val latestOnUpdate by rememberUpdatedState(onUpdateConfig)
    val latestOnDragStarted by rememberUpdatedState(onDragStarted)
    val latestOnDragEnded by rememberUpdatedState(onDragEnded)

    val intensity = config.nightModeIntensity.coerceIn(0f, 1f)
    val intensityPercent = (intensity * 100f).roundToInt()
    val matchingPreset = NightModePreset.matchingPreset(intensity)
    val isActive = enabled && config.nightModeEnabled

    val statusText = when {
        !enabled -> "Inactive in Audio-Only playback"
        !config.nightModeEnabled -> "Independent low-brightness video filter"
        matchingPreset != null -> "${matchingPreset.label} • $intensityPercent% video dimming"
        else -> "Custom • $intensityPercent% video dimming"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PlayerPalette.surfaceElevated)
            .border(
                width = 1.dp,
                color = if (isActive) PlayerPalette.accent.copy(alpha = 0.55f) else PlayerPalette.border,
                shape = RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag("video_night_mode_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header row with dedicated ON/OFF Switch
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled && !interactionBlocked) {
                    onUpdateConfig(config.withNightMode(enabled = !config.nightModeEnabled))
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) PlayerPalette.accent.copy(alpha = 0.20f)
                            else PlayerPalette.surface
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.NightsStay,
                        contentDescription = null,
                        tint = if (isActive) PlayerPalette.accent else PlayerPalette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Night Mode",
                        color = if (enabled) PlayerPalette.textPrimary else PlayerPalette.textMuted,
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusText,
                        color = if (isActive) PlayerPalette.accent else PlayerPalette.textSecondary,
                        fontFamily = PlusJakartaFontFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Switch(
                checked = isActive,
                enabled = enabled,
                onCheckedChange = { checked ->
                    if (!interactionBlocked) {
                        onUpdateConfig(config.withNightMode(enabled = checked))
                    }
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = PlayerPalette.onAccent,
                    checkedTrackColor = PlayerPalette.accent
                ),
                modifier = Modifier.testTag("video_night_mode_toggle")
            )
        }

        // Quick Presets Row (Dim, Night, Deep Night)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NightModePreset.entries.forEach { preset ->
                val selected = isActive && matchingPreset == preset
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (selected) PlayerPalette.accent else PlayerPalette.surface
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) PlayerPalette.accent else PlayerPalette.border,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable(enabled = enabled && !interactionBlocked) {
                            onUpdateConfig(config.withNightModePreset(preset))
                        }
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                        .testTag("video_night_preset_${preset.id}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = preset.label,
                        color = when {
                            !enabled -> PlayerPalette.textMuted
                            selected -> PlayerPalette.onAccent
                            else -> PlayerPalette.textPrimary
                        },
                        fontFamily = OutfitFontFamily,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${preset.intensityPercent}%",
                        color = when {
                            !enabled -> PlayerPalette.textMuted
                            selected -> PlayerPalette.onAccent.copy(alpha = 0.85f)
                            else -> PlayerPalette.textSecondary
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }
        }

        // Horizontal Intensity Slider (0% - 100%) with Immersive Floating Horizontal Slider Mode
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Dim Intensity",
                    color = if (enabled) PlayerPalette.textPrimary else PlayerPalette.textMuted,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp
                )
                Text(
                    text = if (isActive) "$intensityPercent%" else "Off ($intensityPercent%)",
                    color = if (isActive) PlayerPalette.accent else PlayerPalette.textSecondary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    modifier = Modifier.testTag("video_night_mode_value")
                )
            }

            var sliderCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .onGloballyPositioned { sliderCoords = it }
                    .semantics(mergeDescendants = true) {
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = intensity,
                            range = 0f..1f
                        )
                        if (enabled) {
                            setProgress { target ->
                                val clamped = target.coerceIn(0f, 1f)
                                latestOnUpdate(
                                    latestConfig.withNightMode(
                                        enabled = true,
                                        intensity = clamped
                                    )
                                )
                                true
                            }
                        }
                    }
                    .pointerInput(enabled) {
                        if (!enabled) return@pointerInput
                        fun toRootSpace(localOffset: Offset): Offset {
                            val coords = sliderCoords
                            return if (coords != null && coords.isAttached) {
                                coords.localToRoot(localOffset)
                            } else {
                                localOffset
                            }
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            down.consume()
                            var liveValue = latestConfig.nightModeIntensity.coerceIn(0f, 1f)
                            var lastRootPos = toRootSpace(down.position)
                            // Automatically enable Night Mode as soon as the user adjusts the intensity slider
                            if (!latestConfig.nightModeEnabled) {
                                latestOnUpdate(latestConfig.withNightMode(enabled = true, intensity = liveValue))
                            }
                            latestOnDragStarted()

                            try {
                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    val currentRootPos = toRootSpace(change.position)
                                    val dx = currentRootPos.x - lastRootPos.x
                                    lastRootPos = currentRootPos
                                    change.consume()
                                    if (abs(dx) > 0.25f) {
                                        val horizontalWidth = size.width.toFloat().coerceAtLeast(160f)
                                        val normalizedDelta = dx / horizontalWidth
                                        liveValue = (liveValue + normalizedDelta).coerceIn(0f, 1f)
                                        latestOnUpdate(
                                            latestConfig.withNightMode(
                                                enabled = true,
                                                intensity = liveValue
                                            )
                                        )
                                    }
                                }
                            } finally {
                                latestOnDragEnded()
                            }
                        }
                    }
                    .testTag("video_slider_night_mode"),
                contentAlignment = Alignment.Center
            ) {
                HorizontalEnhancementTrackCanvas(
                    fraction = intensity,
                    neutralFraction = 0f,
                    isBipolar = false,
                    enabled = enabled && config.nightModeEnabled,
                    accentColor = PlayerPalette.accent,
                    inactiveTrackColor = PlayerPalette.border,
                    disabledColor = PlayerPalette.textMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                )
            }
        }
    }
}

/**
 * Minimal floating horizontal slider pill displayed over the clear video during live adjustments,
 * preserving the exact horizontal slider orientation and visual design from the main controller.
 */
@Composable
private fun FloatingHorizontalEnhancementSlider(
    control: ActiveImmersiveControl,
    config: VideoEnhancementConfig,
    onUpdateConfig: (VideoEnhancementConfig) -> Unit,
    onRelease: () -> Unit
) {
    val latestConfig by rememberUpdatedState(config)
    val latestOnUpdate by rememberUpdatedState(onUpdateConfig)
    val latestOnRelease by rememberUpdatedState(onRelease)

    val label: String
    val icon: ImageVector
    val range: ClosedFloatingPointRange<Float>
    val value: Float
    val valueText: String
    val fraction: Float
    val neutralFraction: Float
    val isBipolar: Boolean

    when (control) {
        is ActiveImmersiveControl.ColorParam -> {
            val param = control.parameter
            label = param.label
            icon = param.icon
            range = param.range
            value = param.valueOf(config)
            valueText = param.formatValue(value)
            fraction = param.normalizedFraction(value)
            neutralFraction = param.neutralFraction()
            isBipolar = param.isBipolar
        }
        ActiveImmersiveControl.NightModeIntensity -> {
            label = "Night Mode"
            icon = Icons.Filled.NightsStay
            range = 0f..1f
            value = config.nightModeIntensity.coerceIn(0f, 1f)
            valueText = "${(value * 100f).roundToInt()}%"
            fraction = value
            neutralFraction = 0f
            isBipolar = false
        }
    }

    val accentColor = PlayerPalette.accent

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .testTag("video_enhancement_immersive_slider"),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xD40A0D14),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = label,
                        color = Color.White.copy(alpha = 0.94f),
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = valueText,
                    color = accentColor,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.testTag("video_enhancement_immersive_value")
                )
            }

            // Horizontal interactive bar — drag left-to-right to increase, right-to-left to decrease
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .pointerInput(control) {
                        val rangeSpan = (range.endInclusive - range.start).coerceAtLeast(0.001f)
                        fun applyTarget(target: Float) {
                            when (control) {
                                is ActiveImmersiveControl.ColorParam ->
                                    latestOnUpdate(control.parameter.applyTo(latestConfig, target))
                                ActiveImmersiveControl.NightModeIntensity ->
                                    latestOnUpdate(
                                        latestConfig.withNightMode(
                                            enabled = true,
                                            intensity = target.coerceIn(0f, 1f)
                                        )
                                    )
                            }
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val trackWidth = size.width.toFloat().coerceAtLeast(1f)
                            fun valueFromX(x: Float): Float {
                                val norm = (x / trackWidth).coerceIn(0f, 1f)
                                return (range.start + norm * rangeSpan)
                                    .coerceIn(range.start, range.endInclusive)
                            }
                            applyTarget(valueFromX(down.position.x))
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    applyTarget(valueFromX(change.position.x))
                                    change.consume()
                                }
                            } finally {
                                latestOnRelease()
                            }
                        }
                    }
                    .testTag("video_enhancement_horizontal_track"),
                contentAlignment = Alignment.Center
            ) {
                HorizontalEnhancementTrackCanvas(
                    fraction = fraction,
                    neutralFraction = neutralFraction,
                    isBipolar = isBipolar,
                    enabled = true,
                    accentColor = accentColor,
                    inactiveTrackColor = Color.White.copy(alpha = 0.24f),
                    disabledColor = PlayerPalette.textMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp)
                )
            }
        }
    }
}

@Composable
private fun HorizontalEnhancementTrackCanvas(
    fraction: Float,
    neutralFraction: Float,
    isBipolar: Boolean,
    enabled: Boolean,
    accentColor: Color,
    inactiveTrackColor: Color,
    disabledColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val trackHeight = 5.dp.toPx()
        val thumbRadius = 8.dp.toPx()
        val centerY = size.height / 2f
        val trackLeft = thumbRadius
        val trackRight = (size.width - thumbRadius).coerceAtLeast(trackLeft + 1f)
        val trackWidth = trackRight - trackLeft

        // Background track
        drawRoundRect(
            color = inactiveTrackColor,
            topLeft = Offset(trackLeft, centerY - trackHeight / 2f),
            size = Size(trackWidth, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        )

        // Neutral tick marker for bipolar adjustments
        if (isBipolar) {
            val neutralX = trackLeft + trackWidth * neutralFraction
            drawLine(
                color = Color.White.copy(alpha = 0.42f),
                start = Offset(neutralX, centerY - 6.dp.toPx()),
                end = Offset(neutralX, centerY + 6.dp.toPx()),
                strokeWidth = 1.5.dp.toPx()
            )
        }

        // Active fill segment
        val thumbX = trackLeft + trackWidth * fraction
        val fillStartX = if (isBipolar) {
            minOf(trackLeft + trackWidth * neutralFraction, thumbX)
        } else {
            trackLeft
        }
        val fillEndX = if (isBipolar) {
            maxOf(trackLeft + trackWidth * neutralFraction, thumbX)
        } else {
            thumbX
        }
        drawRoundRect(
            color = if (enabled) accentColor else disabledColor,
            topLeft = Offset(fillStartX, centerY - trackHeight / 2f),
            size = Size((fillEndX - fillStartX).coerceAtLeast(0f), trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        )

        // Thumb handle
        drawCircle(
            color = if (enabled) accentColor else disabledColor,
            radius = thumbRadius,
            center = Offset(thumbX, centerY)
        )
        drawCircle(
            color = Color.White.copy(alpha = if (enabled) 0.94f else 0.4f),
            radius = thumbRadius * 0.42f,
            center = Offset(thumbX, centerY)
        )
    }
}

private fun formatSignedPercent(value: Float): String {
    val rounded = value.roundToInt()
    return when {
        rounded > 0 -> "+$rounded%"
        else -> "$rounded%"
    }
}
