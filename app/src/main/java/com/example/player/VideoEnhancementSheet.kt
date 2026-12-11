package com.example.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PlayerPalette
import com.example.ui.theme.PlusJakartaFontFamily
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

/**
 * Interactive real-time Video Enhancement controller with Immersive Live Vertical Slider Mode.
 *
 * - Displays the full controller (presets, sliders, reset, remember toggle) when opened.
 * - Immediately hides the entire controller and backdrop scrim the moment the user begins
 *   interacting with any slider, displaying ONLY a sleek floating vertical slider over the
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
    var activeImmersiveParam by remember { mutableStateOf<VideoEnhancementParameter?>(null) }
    var lastImmersiveParam by remember { mutableStateOf(VideoEnhancementParameter.BRIGHTNESS) }

    val isImmersive = activeImmersiveParam != null
    LaunchedEffect(activeImmersiveParam) {
        activeImmersiveParam?.let { lastImmersiveParam = it }
        onImmersiveSliderActiveChange(activeImmersiveParam != null)
    }
    DisposableEffect(Unit) {
        onDispose { onImmersiveSliderActiveChange(false) }
    }

    BackHandler {
        if (activeImmersiveParam != null) {
            activeImmersiveParam = null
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
    val safeDrawingPadding = WindowInsets.safeDrawing.asPaddingValues()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val cutoutBottom = WindowInsets.displayCutout.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val topSafeInset = safeDrawingPadding.calculateTopPadding()
    val startSafeInset = safeDrawingPadding.calculateStartPadding(layoutDirection)
    val endSafeInset = safeDrawingPadding.calculateEndPadding(layoutDirection)
    val sheetBottomInset = (maxOf(navBottom, cutoutBottom) - imeBottom).coerceAtLeast(0.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
    ) {
        // Backdrop scrim — completely transparent during immersive slider mode so the live video stays 100% clear
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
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
                )

                Surface(
                    modifier = Modifier
                        .padding(horizontal = horizontalEdgeMargin)
                        .fillMaxWidth()
                        .widthIn(max = maxSheetWidth)
                        .heightIn(max = maxSheetHeight)
                        .pointerInput(Unit) {
                            detectTapGestures { /* absorb stray taps so sheet does not dismiss */ }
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
                        // Drag handle & sheet header
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(PlayerPalette.borderStrong)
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
                                    text = "Slide any control vertically for unobstructed live preview",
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

                        Spacer(modifier = Modifier.height(if (isLandscape) 8.dp else 12.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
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

                            // Independent enhancement controls — dragging any control activates Immersive Vertical Slider Mode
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
                                    onDragStarted = { activeImmersiveParam = param },
                                    onUpdateConfig = onUpdateConfig,
                                    onDragEnded = {
                                        if (activeImmersiveParam == param) {
                                            activeImmersiveParam = null
                                        }
                                    }
                                )
                            }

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

        // Floating Immersive Vertical Slider Overlay — ONLY visible while interacting with an enhancement slider
        AnimatedVisibility(
            visible = isImmersive,
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.92f, animationSpec = tween(180, easing = FastOutSlowInEasing)) +
                slideInHorizontally(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    initialOffsetX = { it / 2 }
                ),
            exit = fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                scaleOut(targetScale = 0.92f, animationSpec = tween(150, easing = FastOutSlowInEasing)) +
                slideOutHorizontally(
                    animationSpec = tween(160, easing = FastOutSlowInEasing),
                    targetOffsetX = { it / 2 }
                ),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .safeDrawingPadding()
                .padding(end = 14.dp)
        ) {
            val activeParam = activeImmersiveParam ?: lastImmersiveParam
            val currentVal = activeParam.valueOf(safeConfig)
            FloatingVerticalEnhancementSlider(
                parameter = activeParam,
                config = safeConfig,
                value = currentVal,
                onUpdateConfig = onUpdateConfig,
                onRelease = { activeImmersiveParam = null }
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
    val density = LocalDensity.current

    val fraction = parameter.normalizedFraction(value)
    val neutralFraction = parameter.neutralFraction()
    val accentColor = PlayerPalette.accent
    val inactiveTrackColor = PlayerPalette.border
    val disabledColor = PlayerPalette.textMuted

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

        // Interactive slider track: touching/dragging immediately transitions to the floating vertical slider,
        // captures events in PointerEventPass.Initial so parent verticalScroll never steals vertical drags,
        // and uses root-space coordinates so the sheet's smooth hide animation never introduces drag drift.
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
                    val verticalSpanPx = with(density) { 210.dp.toPx() }.coerceAtLeast(120f)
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
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        down.consume()
                        var liveValue = parameter.valueOf(latestConfig)
                        var lastRootPos = toRootSpace(down.position)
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
                                val dy = currentRootPos.y - lastRootPos.y
                                lastRootPos = currentRootPos
                                change.consume()
                                if (abs(dx) > 0.25f || abs(dy) > 0.25f) {
                                    // Vertical drag (up = increase, down = decrease) takes priority;
                                    // horizontal slides also respond smoothly for effortless adjustment.
                                    val normalizedDelta = if (abs(dy) >= abs(dx) * 0.55f) {
                                        -dy / verticalSpanPx
                                    } else {
                                        val horizontalWidth = size.width.toFloat().coerceAtLeast(160f)
                                        dx / horizontalWidth
                                    }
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
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(20.dp)
            ) {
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
                if (parameter.isBipolar) {
                    val neutralX = trackLeft + trackWidth * neutralFraction
                    drawLine(
                        color = Color.White.copy(alpha = 0.35f),
                        start = Offset(neutralX, centerY - 6.dp.toPx()),
                        end = Offset(neutralX, centerY + 6.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }

                // Active fill segment
                val thumbX = trackLeft + trackWidth * fraction
                val fillStartX = if (parameter.isBipolar) {
                    minOf(trackLeft + trackWidth * neutralFraction, thumbX)
                } else {
                    trackLeft
                }
                val fillEndX = if (parameter.isBipolar) {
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
                    color = Color.White.copy(alpha = if (enabled) 0.92f else 0.4f),
                    radius = thumbRadius * 0.42f,
                    center = Offset(thumbX, centerY)
                )
            }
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
 * Minimal floating vertical slider pill displayed over the clear video during live adjustments.
 */
@Composable
private fun FloatingVerticalEnhancementSlider(
    parameter: VideoEnhancementParameter,
    config: VideoEnhancementConfig,
    value: Float,
    onUpdateConfig: (VideoEnhancementConfig) -> Unit,
    onRelease: () -> Unit
) {
    val latestConfig by rememberUpdatedState(config)
    val latestOnUpdate by rememberUpdatedState(onUpdateConfig)
    val latestOnRelease by rememberUpdatedState(onRelease)

    val fraction = parameter.normalizedFraction(value)
    val neutralFraction = parameter.neutralFraction()
    val accentColor = PlayerPalette.accent

    Surface(
        modifier = Modifier
            .width(64.dp)
            .testTag("video_enhancement_immersive_slider"),
        shape = RoundedCornerShape(28.dp),
        color = Color(0xCC0A0D14),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        shadowElevation = 10.dp
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = parameter.icon,
                contentDescription = parameter.label,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )

            Text(
                text = parameter.shortLabel,
                color = Color.White.copy(alpha = 0.9f),
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            // Vertical interactive bar — drag up to increase, drag down to decrease
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(176.dp)
                    .pointerInput(parameter) {
                        val rangeSpan = (parameter.range.endInclusive - parameter.range.start).coerceAtLeast(0.001f)
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val trackHeight = size.height.toFloat().coerceAtLeast(1f)
                            fun valueFromY(y: Float): Float {
                                val norm = (1f - (y / trackHeight)).coerceIn(0f, 1f)
                                return (parameter.range.start + norm * rangeSpan)
                                    .coerceIn(parameter.range.start, parameter.range.endInclusive)
                            }
                            latestOnUpdate(parameter.applyTo(latestConfig, valueFromY(down.position.y)))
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
                                    latestOnUpdate(parameter.applyTo(latestConfig, valueFromY(change.position.y)))
                                    change.consume()
                                }
                            } finally {
                                latestOnRelease()
                            }
                        }
                    }
                    .testTag("video_enhancement_vertical_track"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .width(24.dp)
                        .height(176.dp)
                ) {
                    val trackWidth = 6.dp.toPx()
                    val thumbRadius = 8.5.dp.toPx()
                    val centerX = size.width / 2f
                    val trackTop = thumbRadius
                    val trackBottom = (size.height - thumbRadius).coerceAtLeast(trackTop + 1f)
                    val trackLen = trackBottom - trackTop

                    // Full vertical track backdrop
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(centerX - trackWidth / 2f, trackTop),
                        size = Size(trackWidth, trackLen),
                        cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
                    )

                    // Neutral reference tick mark for bipolar controls
                    if (parameter.isBipolar) {
                        val neutralY = trackBottom - trackLen * neutralFraction
                        drawLine(
                            color = Color.White.copy(alpha = 0.45f),
                            start = Offset(centerX - 7.dp.toPx(), neutralY),
                            end = Offset(centerX + 7.dp.toPx(), neutralY),
                            strokeWidth = 1.5.dp.toPx()
                        )
                    }

                    // Filled progress segment
                    val thumbY = trackBottom - trackLen * fraction
                    val fillTop = if (parameter.isBipolar) {
                        minOf(trackBottom - trackLen * neutralFraction, thumbY)
                    } else {
                        thumbY
                    }
                    val fillBottom = if (parameter.isBipolar) {
                        maxOf(trackBottom - trackLen * neutralFraction, thumbY)
                    } else {
                        trackBottom
                    }
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset(centerX - trackWidth / 2f, fillTop),
                        size = Size(trackWidth, (fillBottom - fillTop).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
                    )

                    // Glowing circular thumb
                    drawCircle(
                        color = accentColor,
                        radius = thumbRadius,
                        center = Offset(centerX, thumbY)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = thumbRadius * 0.42f,
                        center = Offset(centerX, thumbY)
                    )
                }
            }

            Text(
                text = parameter.formatValue(value),
                color = accentColor,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("video_enhancement_immersive_value")
            )
        }
    }
}

private fun formatSignedPercent(value: Float): String {
    val rounded = value.roundToInt()
    return when {
        rounded > 0 -> "+$rounded%"
        else -> "$rounded%"
    }
}
