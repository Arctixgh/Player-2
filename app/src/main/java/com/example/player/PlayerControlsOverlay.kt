package com.example.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.GlassMenuItem
import com.example.ui.components.GlassPopupMenu
import com.example.ui.components.GlassSlider
import com.example.ui.components.GlassSurface
import com.example.ui.theme.GlassBorderTop
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiquidAccent
import com.example.ui.theme.LiquidAccentBright
import com.example.ui.theme.LiquidAccentSoft
import com.example.ui.theme.LiquidAmber
import com.example.ui.theme.LiquidTextPrimary
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.PrismMint

@Composable
fun PlayerControlsOverlay(
    visible: Boolean,
    state: PlayerUiState,
    isLandscape: Boolean,
    videoUnderNotch: Boolean,
    seekStepSec: Int,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onStepFrame: (Boolean) -> Unit,
    onToggleLock: () -> Unit,
    onToggleOrientation: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onToggleVideoUnderNotch: () -> Unit,
    onOpenAudioSheet: () -> Unit,
    onOpenSubtitleSheet: () -> Unit,
    onOpenQualitySheet: () -> Unit,
    onOpenSpeedSheet: () -> Unit,
    onOpenDisplaySheet: () -> Unit,
    onOpenToolsSheet: () -> Unit,
    onToggleRepeat: () -> Unit,
    onEnterPiP: () -> Unit,
    onUserInteraction: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubRatio by remember { mutableFloatStateOf(0f) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    val latestDurationMs by rememberUpdatedState(state.durationMs)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)

    val currentRatio = if (state.durationMs > 0) {
        (state.currentPositionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val bufferedRatio = if (state.durationMs > 0) {
        (state.bufferedPositionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    // LOCKED STATE: Frosted crystal unlock capsule
    if (state.isLocked) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.94f),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.94f),
            modifier = modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(24.dp)
            ) {
                GlassSurface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clickable { onToggleLock() }
                        .minimumInteractiveComponentSize()
                        .testTag("unlock_button"),
                    shape = CircleShape,
                    fillColor = Color(0xCC06111D),
                    accentHighlight = true
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Unlock Screen",
                            tint = LiquidAccentBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Locked • Tap to Unlock",
                            color = LiquidTextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = OutfitFontFamily
                        )
                    }
                }
            }
        }
        return
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xC4030810),
                            0.24f to Color(0x28030810),
                            0.52f to Color(0x00030810),
                            0.72f to Color(0x2A030810),
                            1.0f to Color(0xDF030810)
                        )
                    )
                )
        ) {
            // =====================================================
            // TOP PRISM HUD ISLAND
            // =====================================================
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(tween(240)) { -it / 2 } + fadeIn(tween(220)),
                exit = slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        fillColor = Color(0xA6061220),
                        accentHighlight = true
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            ) {
                                GlassIconPill(
                                    onClick = onBack,
                                    testTag = "back_button"
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Back",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = state.title.ifEmpty { "Media Playback" },
                                        color = LiquidTextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = OutfitFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(1.dp))
                                    val res = if (state.stats.resolution != "--") state.stats.resolution else "Auto"
                                    val audioTag = state.audioTracks.firstOrNull { it.isSelected }
                                        ?.let { formatAudioCodecLabel(it.format.sampleMimeType) }
                                        ?.takeIf { it != "--" }
                                    val kind = when {
                                        state.isAudioOnlyMode -> "AUDIO"
                                        state.isStream -> "STREAM"
                                        else -> "LOCAL"
                                    }
                                    val subtitleParts = listOfNotNull(kind, res, audioTag)
                                    Text(
                                        text = subtitleParts.joinToString(" • "),
                                        color = PrismMint,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                CapsuleActionIcon(
                                    onClick = { onToggleOrientation(); onUserInteraction() },
                                    testTag = "top_rotate_button"
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ScreenRotation,
                                        contentDescription = if (isLandscape) "Rotate Portrait" else "Rotate Landscape",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                CapsuleActionIcon(
                                    onClick = { onToggleRotationLock(); onUserInteraction() },
                                    testTag = "rotation_lock_button",
                                    highlighted = state.isRotationLocked
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ScreenLockRotation,
                                        contentDescription = if (state.isRotationLocked) "Unlock Rotation" else "Lock Rotation",
                                        tint = if (state.isRotationLocked) LiquidAccentBright else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                CapsuleActionIcon(
                                    onClick = { onToggleLock(); onUserInteraction() },
                                    testTag = "lock_button"
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LockOpen,
                                        contentDescription = "Lock Controls",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Box {
                                    CapsuleActionIcon(
                                        onClick = { showMoreMenu = true; onUserInteraction() },
                                        testTag = "more_options_button"
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = "More Options",
                                            tint = Color.White,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }

                                    GlassPopupMenu(
                                        expanded = showMoreMenu,
                                        onDismissRequest = { showMoreMenu = false },
                                        items = listOf(
                                            GlassMenuItem(
                                                label = if (state.isPlaying) "Pause Playback" else "Play Video",
                                                icon = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                onClick = onPlayPause
                                            ),
                                            GlassMenuItem(
                                                label = "Screen Rotate",
                                                icon = Icons.Default.ScreenRotation,
                                                onClick = onToggleOrientation
                                            ),
                                            GlassMenuItem(
                                                label = if (state.isRotationLocked) "Unlock Rotation" else "Screen Rotate Lock",
                                                icon = Icons.Default.ScreenLockRotation,
                                                onClick = onToggleRotationLock
                                            ),
                                            GlassMenuItem(
                                                label = "Fit & Notch (${state.aspectRatio.label})",
                                                icon = Icons.Default.AspectRatio,
                                                onClick = onOpenDisplaySheet
                                            ),
                                            GlassMenuItem(
                                                label = if (videoUnderNotch) "Notch: Video Under Notch ✓" else "Notch: Safe Below Notch",
                                                icon = Icons.Default.Smartphone,
                                                onClick = onToggleVideoUnderNotch
                                            ),
                                            GlassMenuItem(
                                                label = if (state.isAudioOnlyMode) "Switch to Video" else "Play as Audio",
                                                icon = if (state.isAudioOnlyMode) Icons.Default.Videocam else Icons.Default.Headphones,
                                                onClick = onToggleAudioOnly
                                            ),
                                            GlassMenuItem(
                                                label = if (state.isNightMode) "Night Mode: On ✓" else "Night Mode",
                                                icon = Icons.Default.Bedtime,
                                                onClick = onToggleNightMode
                                            ),
                                            GlassMenuItem(
                                                label = "Screenshot",
                                                icon = Icons.Default.CameraAlt,
                                                onClick = onTakeScreenshot
                                            ),
                                            GlassMenuItem(
                                                label = "Picture in Picture",
                                                icon = Icons.Default.PictureInPictureAlt,
                                                onClick = onEnterPiP
                                            ),
                                            GlassMenuItem(
                                                label = "Repeat: ${state.repeatOption.label}",
                                                icon = Icons.Default.Repeat,
                                                onClick = onToggleRepeat
                                            ),
                                            GlassMenuItem(
                                                label = "Frame Step (+1F / -1F)",
                                                icon = Icons.Default.LastPage,
                                                onClick = { onStepFrame(true) }
                                            ),
                                            GlassMenuItem(
                                                label = "Settings & Tools",
                                                icon = Icons.Default.Tune,
                                                onClick = onOpenToolsSheet
                                            )
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // Active Status Pills
                    if (state.abRepeat.enabled || state.sleepTimerRemainingSec != null || state.isNightMode || state.isRotationLocked || state.audioBoostPercent > 100) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            if (state.audioBoostPercent > 100) {
                                StatusMiniPill(
                                    label = "Boost ${state.audioBoostPercent}%",
                                    color = LiquidAmber,
                                    onClick = { onOpenAudioSheet(); onUserInteraction() }
                                )
                            }
                            if (state.isRotationLocked) {
                                StatusMiniPill(
                                    label = "Rotation Locked",
                                    color = LiquidAccentBright,
                                    onClick = { onToggleRotationLock(); onUserInteraction() }
                                )
                            }
                            if (state.isNightMode) {
                                StatusMiniPill(
                                    label = "Night Eye-Care",
                                    color = LiquidAmber,
                                    onClick = { onToggleNightMode(); onUserInteraction() }
                                )
                            }
                            if (state.abRepeat.enabled) {
                                val aStr = state.abRepeat.pointA?.let { formatDuration(it) } ?: "--:--"
                                val bStr = state.abRepeat.pointB?.let { formatDuration(it) } ?: "--:--"
                                StatusMiniPill(
                                    label = "Loop $aStr → $bStr",
                                    color = LiquidAmber,
                                    onClick = { onOpenToolsSheet(); onUserInteraction() }
                                )
                            }
                            state.sleepTimerRemainingSec?.let { sec ->
                                StatusMiniPill(
                                    label = "Sleep ${formatDuration(sec * 1000L)}",
                                    color = PrismMint,
                                    onClick = { onOpenToolsSheet(); onUserInteraction() }
                                )
                            }
                        }
                    }
                }
            }

            // =====================================================
            // CENTER PRISM TRANSPORT ORBS (Compact 52dp Crystal Play Medallion)
            // =====================================================
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (state.isBuffering) {
                    GlassSurface(
                        shape = CircleShape,
                        fillColor = Color(0xBA061220),
                        accentHighlight = true
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            CircularProgressIndicator(
                                color = LiquidAccentBright,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Buffering...",
                                color = LiquidTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = OutfitFontFamily
                            )
                        }
                    }
                } else {
                    val playScale by animateFloatAsState(
                        targetValue = if (state.isPlaying) 1f else 1.05f,
                        animationSpec = tween(180),
                        label = "prismPlayOrbScale"
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 36.dp else 26.dp)
                    ) {
                        CenterSeekButton(
                            icon = Icons.Default.Replay10,
                            contentDescription = "Rewind ${seekStepSec}s",
                            onClick = { onSeekBy(-(seekStepSec * 1000L)); onUserInteraction() },
                            testTag = "rewind_10s_button"
                        )

                        // Compact 52dp Frosted Crystal Play/Pause Medallion
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .scale(playScale)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Color(0xA600BFE8),
                                            Color(0x990D2B3E)
                                        )
                                    )
                                )
                                .border(
                                    width = 1.25.dp,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xB8FFFFFF),
                                            PrismMint.copy(alpha = 0.65f)
                                        )
                                    ),
                                    shape = CircleShape
                                )
                                .clickable { onPlayPause(); onUserInteraction() }
                                .testTag("play_pause_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(25.dp)
                            )
                        }

                        CenterSeekButton(
                            icon = Icons.Default.Forward10,
                            contentDescription = "Forward ${seekStepSec}s",
                            onClick = { onSeekBy(seekStepSec * 1000L); onUserInteraction() },
                            testTag = "forward_10s_button"
                        )
                    }
                }
            }

            // =====================================================
            // BOTTOM PRISM DECK: Timeline Scrubber + Frosted Dock
            // =====================================================
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(tween(240)) { it / 2 } + fadeIn(tween(220)),
                exit = slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                val displayRatio = if (isScrubbing) scrubRatio else currentRatio
                val displayMs = (displayRatio * state.durationMs).toLong()
                val rightLabel = if (showRemainingTime && state.durationMs > displayMs) {
                    "-${formatDuration(state.durationMs - displayMs)}"
                } else {
                    formatDuration(state.durationMs)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onUserInteraction() },
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isScrubbing) {
                        GlassSurface(
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            shape = CircleShape,
                            fillColor = Color(0xD4061220),
                            accentHighlight = true
                        ) {
                            Text(
                                text = "${formatDuration(displayMs)} / ${formatDuration(state.durationMs)}",
                                color = LiquidAccentBright,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // 1. Sleek Frosted Scrubber Strip
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        fillColor = Color(0x9E061220)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = formatDuration(displayMs),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily
                            )

                            GlassSlider(
                                value = displayRatio,
                                bufferedRatio = bufferedRatio,
                                onValueChange = { ratio ->
                                    isScrubbing = true
                                    scrubRatio = ratio
                                    onUserInteraction()
                                },
                                onValueChangeFinished = {
                                    isScrubbing = false
                                    if (latestDurationMs > 0L) {
                                        val targetMs = (scrubRatio * latestDurationMs).toLong().coerceIn(0L, latestDurationMs)
                                        latestOnSeekTo(targetMs)
                                    }
                                    onUserInteraction()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("timeline_slider")
                            )

                            Text(
                                text = rightLabel,
                                color = Color(0xCCFFFFFF),
                                fontSize = 11.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                modifier = Modifier.clickable {
                                    showRemainingTime = !showRemainingTime
                                    onUserInteraction()
                                }
                            )

                            GlassIconPill(
                                onClick = { onToggleOrientation(); onUserInteraction() },
                                testTag = "orientation_button",
                                fillColor = Color(0x880B1D2F)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ScreenRotation,
                                    contentDescription = if (isLandscape) "Rotate Portrait" else "Rotate Landscape",
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }

                    val selectedAudio = state.audioTracks.firstOrNull { it.isSelected }
                    val audioLabel = when {
                        state.isMuted -> "Muted"
                        state.audioBoostPercent > 100 -> "${state.audioBoostPercent}%"
                        selectedAudio?.language != null -> selectedAudio.language.uppercase()
                        else -> "Audio"
                    }
                    val audioActive = state.audioTracks.size > 1 || state.isMuted || state.audioBoostPercent > 100
                    val qLabel = if (state.isAutoQuality) "Auto" else {
                        state.videoTracks.firstOrNull { it.isSelected }?.let { "${it.height}p" } ?: "HD"
                    }

                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassSurface(
                                shape = RoundedCornerShape(20.dp),
                                fillColor = Color(0xA6061220)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    DockCompactItem(
                                        label = audioLabel,
                                        icon = Icons.Default.Audiotrack,
                                        active = audioActive,
                                        onClick = { onOpenAudioSheet(); onUserInteraction() },
                                        testTag = "audio_track_button"
                                    )
                                    DockCompactItem(
                                        label = "Sub",
                                        icon = Icons.Default.ClosedCaption,
                                        active = state.subtitleTracks.any { it.isSelected },
                                        onClick = { onOpenSubtitleSheet(); onUserInteraction() },
                                        testTag = "subtitle_button"
                                    )
                                    DockCompactItem(
                                        label = "${state.playbackSpeed}x",
                                        icon = Icons.Default.Speed,
                                        active = state.playbackSpeed != 1.0f,
                                        onClick = { onOpenSpeedSheet(); onUserInteraction() },
                                        testTag = "speed_button"
                                    )
                                    DockCompactItem(
                                        label = qLabel,
                                        icon = Icons.Default.HighQuality,
                                        active = !state.isAutoQuality,
                                        onClick = { onOpenQualitySheet(); onUserInteraction() },
                                        testTag = "quality_button"
                                    )
                                    DockCompactItem(
                                        label = state.aspectRatio.shortLabel,
                                        icon = Icons.Default.AspectRatio,
                                        active = state.aspectRatio != AspectRatioMode.BEST_FIT || videoUnderNotch,
                                        onClick = { onOpenDisplaySheet(); onUserInteraction() },
                                        testTag = "aspect_ratio_button"
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            GlassSurface(
                                shape = RoundedCornerShape(20.dp),
                                fillColor = Color(0xA6061220)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    DockCompactItem(
                                        label = if (state.isAudioOnlyMode) "Video" else "Audio Only",
                                        icon = if (state.isAudioOnlyMode) Icons.Default.Videocam else Icons.Default.Headphones,
                                        active = state.isAudioOnlyMode,
                                        onClick = { onToggleAudioOnly(); onUserInteraction() },
                                        testTag = "play_as_audio_button"
                                    )
                                    DockCompactItem(
                                        label = "Night",
                                        icon = Icons.Default.Bedtime,
                                        active = state.isNightMode,
                                        onClick = { onToggleNightMode(); onUserInteraction() },
                                        testTag = "night_mode_button"
                                    )
                                    DockCompactItem(
                                        label = "Shot",
                                        icon = Icons.Default.CameraAlt,
                                        active = false,
                                        onClick = { onTakeScreenshot(); onUserInteraction() },
                                        testTag = "screenshot_button"
                                    )
                                    DockCompactItem(
                                        label = "F-",
                                        icon = Icons.Default.FirstPage,
                                        active = false,
                                        onClick = { onStepFrame(false); onUserInteraction() },
                                        testTag = "step_frame_back_button"
                                    )
                                    DockCompactItem(
                                        label = "F+",
                                        icon = Icons.Default.LastPage,
                                        active = false,
                                        onClick = { onStepFrame(true); onUserInteraction() },
                                        testTag = "step_frame_fwd_button"
                                    )
                                    DockCompactItem(
                                        label = "PiP",
                                        icon = Icons.Default.PictureInPictureAlt,
                                        active = false,
                                        onClick = { onEnterPiP(); onUserInteraction() },
                                        testTag = "pip_quick_button"
                                    )
                                    DockCompactItem(
                                        label = "Tools",
                                        icon = Icons.Default.Tune,
                                        active = state.abRepeat.enabled || state.sleepTimerRemainingSec != null,
                                        onClick = { onOpenToolsSheet(); onUserInteraction() },
                                        testTag = "more_tools_button"
                                    )
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                fillColor = Color(0xA6061220)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 5.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    DockCompactItem(
                                        label = audioLabel,
                                        icon = Icons.Default.Audiotrack,
                                        active = audioActive,
                                        onClick = { onOpenAudioSheet(); onUserInteraction() },
                                        testTag = "audio_track_button"
                                    )
                                    DockCompactItem(
                                        label = "Sub",
                                        icon = Icons.Default.ClosedCaption,
                                        active = state.subtitleTracks.any { it.isSelected },
                                        onClick = { onOpenSubtitleSheet(); onUserInteraction() },
                                        testTag = "subtitle_button"
                                    )
                                    DockCompactItem(
                                        label = "${state.playbackSpeed}x",
                                        icon = Icons.Default.Speed,
                                        active = state.playbackSpeed != 1.0f,
                                        onClick = { onOpenSpeedSheet(); onUserInteraction() },
                                        testTag = "speed_button"
                                    )
                                    DockCompactItem(
                                        label = state.aspectRatio.shortLabel,
                                        icon = Icons.Default.AspectRatio,
                                        active = state.aspectRatio != AspectRatioMode.BEST_FIT || videoUnderNotch,
                                        onClick = { onOpenDisplaySheet(); onUserInteraction() },
                                        testTag = "aspect_ratio_button"
                                    )
                                    DockCompactItem(
                                        label = "Tools",
                                        icon = Icons.Default.Tune,
                                        active = state.abRepeat.enabled || state.sleepTimerRemainingSec != null,
                                        onClick = { onOpenToolsSheet(); onUserInteraction() },
                                        testTag = "more_tools_button"
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PlayerUtilityPill(
                                    label = if (state.isAudioOnlyMode) "Video" else "Audio Only",
                                    icon = if (state.isAudioOnlyMode) Icons.Default.Videocam else Icons.Default.Headphones,
                                    active = state.isAudioOnlyMode,
                                    onClick = { onToggleAudioOnly(); onUserInteraction() },
                                    testTag = "play_as_audio_button"
                                )
                                PlayerUtilityPill(
                                    label = "Night",
                                    icon = Icons.Default.Bedtime,
                                    active = state.isNightMode,
                                    onClick = { onToggleNightMode(); onUserInteraction() },
                                    testTag = "night_mode_button"
                                )
                                PlayerUtilityPill(
                                    label = "Shot",
                                    icon = Icons.Default.CameraAlt,
                                    active = false,
                                    onClick = { onTakeScreenshot(); onUserInteraction() },
                                    testTag = "screenshot_button"
                                )
                                PlayerUtilityPill(
                                    label = qLabel,
                                    icon = Icons.Default.HighQuality,
                                    active = !state.isAutoQuality,
                                    onClick = { onOpenQualitySheet(); onUserInteraction() },
                                    testTag = "quality_button"
                                )
                                PlayerUtilityPill(
                                    label = "Frame -",
                                    icon = Icons.Default.FirstPage,
                                    active = false,
                                    onClick = { onStepFrame(false); onUserInteraction() },
                                    testTag = "step_frame_back_button"
                                )
                                PlayerUtilityPill(
                                    label = "Frame +",
                                    icon = Icons.Default.LastPage,
                                    active = false,
                                    onClick = { onStepFrame(true); onUserInteraction() },
                                    testTag = "step_frame_fwd_button"
                                )
                                PlayerUtilityPill(
                                    label = state.repeatOption.shortLabel,
                                    icon = Icons.Default.Repeat,
                                    active = state.repeatOption != RepeatOption.OFF,
                                    onClick = { onToggleRepeat(); onUserInteraction() },
                                    testTag = "repeat_mode_button"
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
private fun GlassIconPill(
    onClick: () -> Unit,
    testTag: String,
    fillColor: Color = Color(0x88091726),
    content: @Composable () -> Unit
) {
    GlassSurface(
        modifier = Modifier
            .size(38.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        fillColor = fillColor
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            content()
        }
    }
}

@Composable
private fun CapsuleActionIcon(
    onClick: () -> Unit,
    testTag: String,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (highlighted) LiquidAccentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun StatusMiniPill(
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    GlassSurface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = CircleShape,
        fillColor = Color(0xB8061220)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun CenterSeekButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    GlassSurface(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        fillColor = Color(0x88061220)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(23.dp)
            )
        }
    }
}

@Composable
private fun DockCompactItem(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (active) Brush.linearGradient(listOf(Color(0x3800D4FF), Color(0x2814F195)))
                else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
            )
            .then(
                if (active) Modifier.border(0.6.dp, GlassBorderTop, RoundedCornerShape(14.dp))
                else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) LiquidAccentBright else Color(0xE6FFFFFF),
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = if (active) LiquidTextPrimary else Color(0xB3FFFFFF),
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            fontFamily = OutfitFontFamily,
            maxLines = 1
        )
    }
}

@Composable
private fun PlayerUtilityPill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    GlassSurface(
        modifier = Modifier
            .height(34.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = CircleShape,
        fillColor = if (active) LiquidAccentSoft else Color(0x96061220),
        accentHighlight = active
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .height(34.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) LiquidAccentBright else Color(0xCCFFFFFF),
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                color = if (active) LiquidTextPrimary else Color(0xCCFFFFFF),
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                fontFamily = OutfitFontFamily,
                maxLines = 1
            )
        }
    }
}
