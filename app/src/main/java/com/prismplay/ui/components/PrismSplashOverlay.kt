package com.prismplay.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.R
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PrismPlayBrandPalette
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-bleed startup splash overlay displaying the PrismPlay geometric brand emblem with a smooth
 * spring scale-in, dual cyan/violet startup pulse rings, and seamless fade reveal into the app.
 */
@Composable
fun PrismSplashOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = PrismPlayBrandPalette
    val logoEntryScale = remember { Animatable(0.72f) }
    val logoPulseScale = remember { Animatable(1f) }
    val logoAlpha = remember { Animatable(0f) }
    val glowAlpha = remember { Animatable(0.14f) }
    val cyanRingProgress = remember { Animatable(0f) }
    val violetRingProgress = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleTranslationY = remember { Animatable(16f) }
    val overlayAlpha = remember { Animatable(1f) }
    val overlayScale = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            // Phase 1: Crisp logo fade & bouncy spring scale-in
            launch {
                logoAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                )
            }
            launch {
                logoEntryScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.62f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
            }

            // Phase 2: Brand wordmark reveal synced just after logo pop
            launch {
                delay(160L)
                coroutineScope {
                    launch {
                        titleAlpha.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                        )
                    }
                    launch {
                        titleTranslationY.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)
                        )
                    }
                }
            }

            // Phase 3: Rhythmic startup pulse waves & subtle emblem breathing pulse
            launch {
                delay(200L)
                coroutineScope {
                    launch {
                        glowAlpha.animateTo(
                            targetValue = 0.42f,
                            animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                        )
                        glowAlpha.animateTo(
                            targetValue = 0.16f,
                            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
                        )
                    }
                    launch {
                        logoPulseScale.animateTo(
                            targetValue = 1.07f,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                        )
                        logoPulseScale.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
                        )
                    }
                    launch {
                        cyanRingProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing)
                        )
                    }
                    launch {
                        delay(130L)
                        violetRingProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing)
                        )
                    }
                }
            }
        }

        // Brief hold at peak clarity, then smooth lift & fade into Home
        delay(80L)
        coroutineScope {
            launch {
                overlayAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                )
            }
            launch {
                overlayScale.animateTo(
                    targetValue = 1.04f,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                )
            }
        }
        onFinished()
    }

    val combinedLogoScale = logoEntryScale.value * logoPulseScale.value

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha.value
                scaleX = overlayScale.value
                scaleY = overlayScale.value
            }
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        palette.background,
                        palette.secondaryBackground,
                        palette.background
                    )
                )
            )
            .safeDrawingPadding()
            .padding(24.dp)
            .testTag("prism_splash_overlay"),
        contentAlignment = Alignment.Center
    ) {
        val minDimension = minOf(maxWidth, maxHeight)
        val logoSize = when {
            minDimension < 320.dp -> 88.dp
            minDimension > 600.dp -> 128.dp
            else -> 110.dp
        }
        val haloStageSize = logoSize * 2.15f
        val cornerRadius = logoSize * 0.255f

        // Subtle ambient dual-tone backdrop glow matching the PrismPlay cyan/violet logo
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.46f)
            val ambientRadius = size.minDimension * 0.52f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.accent.copy(alpha = glowAlpha.value * 0.34f),
                        palette.secondaryAccent.copy(alpha = glowAlpha.value * 0.18f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = ambientRadius
                ),
                radius = ambientRadius,
                center = center
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(haloStageSize),
                contentAlignment = Alignment.Center
            ) {
                // Expanding concentric squircle pulse rings
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val baseSizePx = logoSize.toPx()
                    val baseCornerPx = cornerRadius.toPx()

                    fun drawPulseRing(progress: Float, color: Color, maxScale: Float, strokeDp: Float) {
                        if (progress <= 0.01f || progress >= 0.995f) return
                        val ringScale = 0.92f + (maxScale - 0.92f) * progress
                        val ringAlpha = (1f - progress) * (1f - progress) * 0.58f
                        val ringSide = baseSizePx * ringScale
                        val ringCorner = baseCornerPx * ringScale
                        val topLeft = Offset(
                            x = (size.width - ringSide) * 0.5f,
                            y = (size.height - ringSide) * 0.5f
                        )
                        drawRoundRect(
                            color = color.copy(alpha = ringAlpha),
                            topLeft = topLeft,
                            size = Size(ringSide, ringSide),
                            cornerRadius = CornerRadius(ringCorner, ringCorner),
                            style = Stroke(width = strokeDp.dp.toPx() * (1f - progress * 0.45f))
                        )
                    }

                    drawPulseRing(
                        progress = cyanRingProgress.value,
                        color = palette.accent,
                        maxScale = 1.78f,
                        strokeDp = 2.6f
                    )
                    drawPulseRing(
                        progress = violetRingProgress.value,
                        color = palette.secondaryAccent,
                        maxScale = 1.62f,
                        strokeDp = 2.0f
                    )
                }

                Box(
                    modifier = Modifier
                        .size(logoSize)
                        .graphicsLayer {
                            scaleX = combinedLogoScale
                            scaleY = combinedLogoScale
                            alpha = logoAlpha.value
                        }
                        .clip(RoundedCornerShape(cornerRadius))
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    palette.accent.copy(alpha = 0.42f),
                                    palette.secondaryAccent.copy(alpha = 0.34f)
                                )
                            ),
                            shape = RoundedCornerShape(cornerRadius)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_app_logo),
                        contentDescription = stringResource(R.string.splash_logo_description),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("prism_splash_logo")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value * overlayAlpha.value
                    translationY = titleTranslationY.value
                }
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    color = palette.textPrimary,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                    letterSpacing = (-0.4).sp,
                    modifier = Modifier.testTag("prism_splash_title")
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.splash_tagline),
                    color = palette.textSecondary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    letterSpacing = 1.8.sp
                )
            }
        }
    }
}
