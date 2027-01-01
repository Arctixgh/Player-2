package com.prismplay.player

import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prismplay.ui.components.PrismSlider
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily

@Composable
fun PlayerControlsOverlay(
    visible: Boolean,
    state: PlayerUiState,
    isLandscape: Boolean,
    seekStepSec: Int,
    playerManager: ApexPlayerManager? = null,
    enableScrubThumbnails: Boolean = true,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleLock: () -> Unit,
    onToggleLockedFastSpeed: () -> Unit,
    onToggleOrientation: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onToggleNightMode: () -> Unit,
    onOpenAudioSheet: () -> Unit,
    onOpenEqualizerSheet: () -> Unit = {},
    onOpenSubtitleSheet: () -> Unit,
    onOpenQualitySheet: () -> Unit,
    onOpenSpeedSheet: () -> Unit,
    onOpenDisplaySheet: () -> Unit,
    onOpenToolsSheet: () -> Unit,
    onOpenOptionsSheet: () -> Unit,
    onOpenGuideSheet: () -> Unit,
    onEnterPiP: () -> Unit,
    onUserInteraction: () -> Unit,
    onScrubbingChange: (Boolean) -> Unit = {},
    onSeekToLiveEdge: () -> Unit = {},
    lockUnlockMode: LockUnlockMode = LockUnlockMode.TAP_BUTTON,
    lockRequireConfirmation: Boolean = false,
    lockAllowedControls: Set<String> = LockedAllowedControl.DEFAULT_ALLOWED_IDS,
    onAdjustLockedVolume: (Float) -> Unit = {},
    isStatsOverlayVisible: Boolean = false,
    onToggleStatsOverlay: () -> Unit = {},
    isVideoEnhancementActive: Boolean = false,
    onOpenVideoEnhancementSheet: () -> Unit = {},
    hudDockOrder: List<String> = HudControlId.DEFAULT_DOCK_ORDER,
    hudHiddenControls: Set<String> = emptySet(),
    hudVisibleOptionalDockControls: Set<String> = emptySet(),
    hasPrevious: Boolean = false,
    hasNext: Boolean = false,
    queueCount: Int = 0,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    onOpenQueueDrawer: () -> Unit = {},
    iptvSessionState: com.prismplay.iptv.IptvPlayerSessionState = com.prismplay.iptv.IptvPlayerSessionState(),
    iptvNowProgramTitle: String? = null,
    iptvNextProgramTitle: String? = null,
    onIptvChannelUp: () -> Unit = {},
    onIptvChannelDown: () -> Unit = {},
    onOpenChannelBrowser: () -> Unit = {},
    onOpenLiveEpgOverlay: () -> Unit = {},
    onRegisterTargetBounds: (WalkthroughTargetId, Rect) -> Unit = { _, _ -> },
    onClearTargetBounds: (WalkthroughTargetId) -> Unit = {},
    hideCenterTransportForWalkthrough: Boolean = false,
    castState: com.prismplay.cast.CastPlaybackUiState = com.prismplay.cast.CastPlaybackUiState(),
    onOpenCastPicker: () -> Unit = {},
    onCastPlayPause: () -> Unit = {},
    onCastSeekTo: (Long) -> Unit = {},
    onCastSeekBy: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showRemainingTime by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val latestOnScrubbingChange by androidx.compose.runtime.rememberUpdatedState(onScrubbingChange)

    val isRemoteCasting = castState.isCastingActive
    val hasCastError = castState.hasCastError
    val effectiveIsPlaying = if (isRemoteCasting) castState.isPlaying else state.isPlaying
    val effectiveIsBuffering = if (isRemoteCasting) castState.isBuffering else state.isBuffering
    val effectivePositionMs = if (isRemoteCasting) castState.positionMs else state.currentPositionMs
    val effectiveDurationMs = if (isRemoteCasting) {
        if (castState.durationMs > 0L) castState.durationMs else state.durationMs
    } else {
        state.durationMs
    }
    val effectiveBufferedMs = if (isRemoteCasting) effectivePositionMs else state.bufferedPositionMs
    val effectiveCanSeek = if (isRemoteCasting) castState.supportsSeek && !castState.isLiveStream else true

    LaunchedEffect(visible, state.uri, isRemoteCasting) {
        if (!visible || isScrubbing) {
            isScrubbing = false
        }
    }
    LaunchedEffect(isScrubbing) {
        latestOnScrubbingChange(isScrubbing)
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            latestOnScrubbingChange(false)
        }
    }

    val hasValidDuration = effectiveDurationMs > 0L
    val duration = if (hasValidDuration) effectiveDurationMs else 1L
    val liveProgress = if (hasValidDuration) {
        (effectivePositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val sliderValue = if (isScrubbing) scrubFraction else liveProgress
    val bufferedProgress = if (hasValidDuration) {
        (effectiveBufferedMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val displayedPositionMs = if (isScrubbing) {
        if (hasValidDuration) (scrubFraction * duration).toLong() else 0L
    } else {
        effectivePositionMs
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMillis = 240, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(durationMillis = 260, easing = FastOutSlowInEasing)),
        modifier = modifier.fillMaxSize()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val containerMaxWidth = maxWidth
            val isWideBounds = isLandscape || maxWidth > maxHeight || maxWidth >= 600.dp
            val isCompactHeight = maxHeight < 460.dp
            val horizontalPadding = if (isWideBounds) 20.dp else 14.dp
            val verticalPadding = if (isCompactHeight) 8.dp else 12.dp
            val barMaxWidth = if (isWideBounds) 920.dp else 640.dp

            Crossfade(
                targetState = state.isLocked,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "player_hud_lock_crossfade",
                modifier = Modifier.fillMaxSize()
            ) { locked ->
                if (locked) {
                val fastSpeedTarget = state.temporarySpeedValue.coerceAtLeast(1.5f)
                val isFastSpeedOn = state.isTemporarySpeedActive || state.isTemporarySpeedLocked || state.playbackSpeed >= fastSpeedTarget - 0.01f
                val compactSpeedLabel = formatCompactSpeedLabel(fastSpeedTarget)
                val coroutineScope = rememberCoroutineScope()
                var awaitingConfirmUnlock by remember(state.isLocked, lockUnlockMode, lockRequireConfirmation) {
                    mutableStateOf(false)
                }
                var lastUnlockTapMs by remember(state.isLocked, lockUnlockMode) { mutableLongStateOf(0L) }
                var doubleTapPromptActive by remember(state.isLocked, lockUnlockMode) { mutableStateOf(false) }
                var longPressProgress by remember(state.isLocked, lockUnlockMode) { mutableFloatStateOf(0f) }

                LaunchedEffect(awaitingConfirmUnlock) {
                    if (awaitingConfirmUnlock) {
                        delay(3500L)
                        awaitingConfirmUnlock = false
                    }
                }
                LaunchedEffect(doubleTapPromptActive) {
                    if (doubleTapPromptActive) {
                        delay(900L)
                        doubleTapPromptActive = false
                    }
                }

                val triggerUnlockStep = {
                    if (lockRequireConfirmation && !awaitingConfirmUnlock) {
                        awaitingConfirmUnlock = true
                        onUserInteraction()
                    } else {
                        awaitingConfirmUnlock = false
                        onToggleLock()
                        onUserInteraction()
                    }
                }

                val pulseTransition = rememberInfiniteTransition(label = "lock_badge_pulse")
                val badgeAlpha by pulseTransition.animateFloat(
                    initialValue = 0.68f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1300),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "lock_badge_alpha"
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(horizontal = horizontalPadding, vertical = if (isCompactHeight) 10.dp else 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Subtle minimal top lock indicator
                    Surface(
                        shape = CircleShape,
                        color = PlayerPalette.overlayPill.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, PlayerPalette.border),
                        modifier = Modifier
                            .alpha(badgeAlpha)
                            .testTag("locked_indicator_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Screen locked",
                                tint = PlayerPalette.accent,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Screen Locked",
                                color = PlayerPalette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = PlusJakartaFontFamily
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 420.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when {
                                awaitingConfirmUnlock -> "Tap Confirm Unlock to restore controls"
                                doubleTapPromptActive -> "Tap once more to unlock"
                                else -> lockUnlockMode.instruction
                            },
                            color = PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = PlusJakartaFontFamily,
                            modifier = Modifier.testTag("locked_unlock_instruction")
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            val unlockLabel = when {
                                awaitingConfirmUnlock -> "Confirm Unlock"
                                lockUnlockMode == LockUnlockMode.LONG_PRESS -> "Hold to Unlock"
                                lockUnlockMode == LockUnlockMode.DOUBLE_TAP -> "2x Tap Unlock"
                                else -> "Unlock"
                            }

                            val unlockModifier = when (lockUnlockMode) {
                                LockUnlockMode.LONG_PRESS -> Modifier
                                    .heightIn(min = 48.dp)
                                    .pointerInput(lockRequireConfirmation, awaitingConfirmUnlock) {
                                        detectTapGestures(
                                            onPress = {
                                                onUserInteraction()
                                                val holdJob = coroutineScope.launch {
                                                    val steps = 25
                                                    val totalMs = 750L
                                                    for (i in 1..steps) {
                                                        delay(totalMs / steps)
                                                        longPressProgress = i / steps.toFloat()
                                                    }
                                                    longPressProgress = 0f
                                                    triggerUnlockStep()
                                                }
                                                tryAwaitRelease()
                                                holdJob.cancel()
                                                longPressProgress = 0f
                                            }
                                        )
                                    }
                                    .testTag("unlock_screen_button")
                                LockUnlockMode.DOUBLE_TAP -> Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        val now = System.currentTimeMillis()
                                        if (awaitingConfirmUnlock) {
                                            triggerUnlockStep()
                                        } else if (now - lastUnlockTapMs <= 420L) {
                                            lastUnlockTapMs = 0L
                                            doubleTapPromptActive = false
                                            triggerUnlockStep()
                                        } else {
                                            lastUnlockTapMs = now
                                            doubleTapPromptActive = true
                                            onUserInteraction()
                                        }
                                    }
                                    .testTag("unlock_screen_button")
                                LockUnlockMode.TAP_BUTTON -> Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable { triggerUnlockStep() }
                                    .testTag("unlock_screen_button")
                            }

                            Surface(
                                modifier = unlockModifier,
                                shape = CircleShape,
                                color = if (awaitingConfirmUnlock) {
                                    PlayerPalette.accent.copy(alpha = 0.25f)
                                } else {
                                    PlayerPalette.overlayPill
                                },
                                border = BorderStroke(
                                    1.2.dp,
                                    if (awaitingConfirmUnlock || longPressProgress > 0f) PlayerPalette.accent else PlayerPalette.borderStrong
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (longPressProgress > 0f) {
                                            CircularProgressIndicator(
                                                progress = { longPressProgress },
                                                modifier = Modifier.size(22.dp),
                                                color = PlayerPalette.accent,
                                                strokeWidth = 2.dp
                                            )
                                        }
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_m_lock_open),
                                            contentDescription = "Unlock screen",
                                            tint = PlayerPalette.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(
                                        text = unlockLabel,
                                        color = PlayerPalette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = PlusJakartaFontFamily,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (LockedAllowedControl.FAST_SPEED.id in lockAllowedControls) {
                                Surface(
                                    onClick = {
                                        onToggleLockedFastSpeed()
                                        onUserInteraction()
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("locked_speed_toggle_button"),
                                    shape = CircleShape,
                                    color = if (isFastSpeedOn) {
                                        PlayerPalette.accent.copy(alpha = 0.24f)
                                    } else {
                                        PlayerPalette.overlayPill
                                    },
                                    border = BorderStroke(
                                        1.2.dp,
                                        if (isFastSpeedOn) PlayerPalette.accent else PlayerPalette.borderStrong
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = compactSpeedLabel,
                                            color = if (isFastSpeedOn) PlayerPalette.accent else PlayerPalette.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = OutfitFontFamily,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            if (LockedAllowedControl.PLAY_PAUSE.id in lockAllowedControls) {
                                PlayerCircleIconButton(
                                    icon = if (effectiveIsPlaying) ImageVector.vectorResource(R.drawable.ic_m_pause) else Icons.Default.PlayArrow,
                                    contentDescription = if (effectiveIsPlaying) "Pause" else "Play",
                                    size = 48.dp,
                                    iconSize = 22.dp,
                                    onClick = {
                                        if (isRemoteCasting) onCastPlayPause() else onPlayPause()
                                        onUserInteraction()
                                    },
                                    modifier = Modifier.testTag("locked_play_pause_button")
                                )
                            }

                            if (LockedAllowedControl.VOLUME_CONTROLS.id in lockAllowedControls) {
                                PlayerCircleIconButton(
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_volume_down),
                                    contentDescription = "Volume down",
                                    size = 44.dp,
                                    iconSize = 20.dp,
                                    onClick = {
                                        onAdjustLockedVolume((state.volumePercent - 0.1f).coerceIn(0f, 1f))
                                        onUserInteraction()
                                    },
                                    modifier = Modifier.testTag("locked_vol_down_button")
                                )
                                PlayerCircleIconButton(
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_volume_up),
                                    contentDescription = "Volume up",
                                    size = 44.dp,
                                    iconSize = 20.dp,
                                    onClick = {
                                        onAdjustLockedVolume((state.volumePercent + 0.1f).coerceIn(0f, 1f))
                                        onUserInteraction()
                                    },
                                    modifier = Modifier.testTag("locked_vol_up_button")
                                )
                            }

                            if (LockedAllowedControl.ROTATION.id in lockAllowedControls) {
                                PlayerCircleIconButton(
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_screen_rotation),
                                    contentDescription = "Rotate screen",
                                    size = 44.dp,
                                    iconSize = 19.dp,
                                    onClick = {
                                        onToggleOrientation()
                                        onUserInteraction()
                                    },
                                    modifier = Modifier.testTag("locked_rotate_button")
                                )
                            }

                            if (LockedAllowedControl.STATS_BADGE.id in lockAllowedControls) {
                                PlayerCircleIconButton(
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_analytics),
                                    contentDescription = "Toggle playback stats",
                                    size = 44.dp,
                                    iconSize = 19.dp,
                                    active = isStatsOverlayVisible,
                                    onClick = {
                                        onToggleStatsOverlay()
                                        onUserInteraction()
                                    },
                                    modifier = Modifier.testTag("locked_stats_button")
                                )
                            }
                        }
                    }
                }
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Proportional Top & Bottom Legibility Scrims (scale cleanly in landscape and portrait)
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(
                        when {
                            isCompactHeight -> 0.24f
                            !isWideBounds -> 0.18f
                            else -> 0.20f
                        }
                    )
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(PlayerPalette.scrimTop, Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(if (isCompactHeight) 0.44f else 0.34f)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, PlayerPalette.scrimBottom)
                        )
                    )
            )

            // Flexible 3-Region Weight-Based Overlay: Top Bar + Weighted Center Transport + Bottom Bar
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = horizontalPadding, vertical = verticalPadding),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. TOP BAR: Single Main Header Row + One Consolidated Secondary Strip
                val isIptvActive = state.isIptvLiveSession && iptvSessionState.isActive
                val topIconSize = when {
                    !isWideBounds -> 42.dp
                    isCompactHeight -> 40.dp
                    else -> 44.dp
                }
                val topGlyphSize = when {
                    !isWideBounds -> 20.dp
                    isCompactHeight -> 19.dp
                    else -> 21.dp
                }
                val topBarSpacing = if (isWideBounds) 8.dp else 4.dp
                // On genuinely narrow portrait widths, move secondary controls already reachable
                // from the overflow menu (Up Next Queue, and Cast when not actively casting) so the
                // video title stays readable without shrinking any 48dp touch targets.
                val showTopBarCast = HudControlId.CAST.id !in hudHiddenControls &&
                    (isWideBounds || containerMaxWidth >= 348.dp || castState.isCastingActive)
                val showTopBarQueue = !state.isStandaloneStreamOnly &&
                    !isIptvActive &&
                    HudControlId.UP_NEXT_QUEUE.id !in hudHiddenControls &&
                    (isWideBounds || containerMaxWidth >= 380.dp)
                val displayTitle = remember(state.title, state.uri) {
                    resolveDisplayTitle(state.title, state.uri)
                }
                val metaLine = remember(state.stats, state.playbackSpeed, state.isAudioOnlyMode) {
                    fun String.validMeta(): String? {
                        val trimmed = trim()
                        return trimmed.takeIf {
                            it.isNotEmpty() &&
                                it != "--" &&
                                !it.equals("N/A", ignoreCase = true) &&
                                !it.equals("Auto-Detect", ignoreCase = true) &&
                                !it.equals("Unknown", ignoreCase = true)
                        }
                    }
                    listOfNotNull(
                        state.stats.detectedFormat.validMeta(),
                        if (state.isAudioOnlyMode) "Audio Only" else state.stats.resolution.validMeta(),
                        state.stats.fps.validMeta(),
                        state.stats.audioFormat.validMeta(),
                        if (state.playbackSpeed != 1.0f) "${state.playbackSpeed}x" else null
                    ).joinToString(" • ")
                }
                val sleepRemainingMs = (state.sleepTimerRemainingSec ?: 0L) * 1000L
                val hasActiveBadges = state.isLiveStream ||
                    state.equalizer.enabled ||
                    state.audioBoostPercent > 100 ||
                    state.isNightMode ||
                    state.isRotationLocked ||
                    state.abRepeat.enabled ||
                    sleepRemainingMs > 0L
                val showLiveEpgSubtitle = isIptvActive &&
                    HudControlId.IPTV_LIVE_EPG.id !in hudHiddenControls &&
                    !iptvNowProgramTitle.isNullOrBlank()
                val showInlineMeta = isWideBounds && metaLine.isNotBlank()
                val hasSecondaryHeaderStrip = hasActiveBadges || showLiveEpgSubtitle || showInlineMeta

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = barMaxWidth),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(topBarSpacing)
                    ) {
                        PlayerCircleIconButton(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            size = topIconSize,
                            iconSize = topGlyphSize,
                            onClick = onBack,
                            modifier = Modifier.testTag("player_back_button")
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isIptvActive) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = PlayerPalette.accent.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = "CH ${iptvSessionState.currentChannelNumber}",
                                        color = PlayerPalette.accent,
                                        fontSize = if (isWideBounds) 10.sp else 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1
                                    )
                                }
                            }
                            Text(
                                text = displayTitle,
                                color = PlayerPalette.textPrimary,
                                fontSize = if (isWideBounds) 16.sp else 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = OutfitFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("player_title_text")
                            )
                        }

                        if (showTopBarCast) {
                            DisposableEffect(Unit) {
                                onDispose { onClearTargetBounds(WalkthroughTargetId.CAST_BUTTON) }
                            }
                            PlayerCircleIconButton(
                                icon = if (castState.isCastingActive) ImageVector.vectorResource(R.drawable.ic_m_cast_connected) else ImageVector.vectorResource(R.drawable.ic_m_cast),
                                contentDescription = if (castState.isCastingActive) "Casting to TV" else "Cast to TV",
                                size = topIconSize,
                                iconSize = topGlyphSize,
                                active = castState.isCastingActive,
                                onClick = {
                                    onOpenCastPicker()
                                    onUserInteraction()
                                },
                                modifier = Modifier
                                    .onGloballyPositioned {
                                        onRegisterTargetBounds(WalkthroughTargetId.CAST_BUTTON, it.boundsInWindow())
                                    }
                                    .testTag("player_cast_button")
                            )
                        }

                        if (HudControlId.LOCK.id !in hudHiddenControls) {
                            DisposableEffect(Unit) {
                                onDispose { onClearTargetBounds(WalkthroughTargetId.LOCK_BUTTON) }
                            }
                            PlayerCircleIconButton(
                                icon = Icons.Default.Lock,
                                contentDescription = "Lock controls",
                                size = topIconSize,
                                iconSize = topGlyphSize,
                                onClick = {
                                    onToggleLock()
                                    onUserInteraction()
                                },
                                modifier = Modifier
                                    .onGloballyPositioned { onRegisterTargetBounds(WalkthroughTargetId.LOCK_BUTTON, it.boundsInWindow()) }
                                    .testTag("player_lock_button")
                            )
                        }

                        if (!castState.isCastingActive && state.hasVideoTrack && !state.isAudioOnlyMode && HudControlId.PIP.id !in hudHiddenControls) {
                            DisposableEffect(Unit) {
                                onDispose { onClearTargetBounds(WalkthroughTargetId.PIP_BUTTON) }
                            }
                            PlayerCircleIconButton(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_picture_in_picture_alt),
                                contentDescription = "Picture in Picture",
                                size = topIconSize,
                                iconSize = topGlyphSize,
                                onClick = {
                                    onUserInteraction()
                                    onEnterPiP()
                                },
                                modifier = Modifier
                                    .onGloballyPositioned { onRegisterTargetBounds(WalkthroughTargetId.PIP_BUTTON, it.boundsInWindow()) }
                                    .testTag("player_pip_button")
                            )
                        }

                        if (showTopBarQueue) {
                            DisposableEffect(Unit) {
                                onDispose { onClearTargetBounds(WalkthroughTargetId.UP_NEXT_QUEUE_BUTTON) }
                            }
                            PlayerCircleIconButton(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_queue_music),
                                contentDescription = "Up Next Queue",
                                size = topIconSize,
                                iconSize = topGlyphSize,
                                active = queueCount > 1,
                                onClick = {
                                    onOpenQueueDrawer()
                                    onUserInteraction()
                                },
                                modifier = Modifier
                                    .onGloballyPositioned {
                                        onRegisterTargetBounds(WalkthroughTargetId.UP_NEXT_QUEUE_BUTTON, it.boundsInWindow())
                                    }
                                    .testTag("player_queue_button")
                            )
                        }

                        if (isWideBounds) {
                            PlayerCircleIconButton(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_help_outline),
                                contentDescription = "Player guide",
                                size = topIconSize,
                                iconSize = topGlyphSize,
                                onClick = {
                                    onOpenGuideSheet()
                                    onUserInteraction()
                                },
                                modifier = Modifier.testTag("player_guide_button")
                            )
                        }

                        if (HudControlId.TOP_OPTIONS.id !in hudHiddenControls) {
                            DisposableEffect(Unit) {
                                onDispose { onClearTargetBounds(WalkthroughTargetId.MORE_OPTIONS_BUTTON) }
                            }
                            PlayerCircleIconButton(
                                icon = Icons.Default.MoreVert,
                                contentDescription = "More options",
                                size = topIconSize,
                                iconSize = topGlyphSize,
                                onClick = {
                                    onOpenOptionsSheet()
                                    onUserInteraction()
                                },
                                modifier = Modifier
                                    .onGloballyPositioned { onRegisterTargetBounds(WalkthroughTargetId.MORE_OPTIONS_BUTTON, it.boundsInWindow()) }
                                    .testTag("player_more_button")
                            )
                        }
                    }

                    // Single Consolidated Secondary Header Strip (status pills + inline live EPG + landscape technical spec)
                    if (hasSecondaryHeaderStrip) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = if (isWideBounds) topIconSize + topBarSpacing else 0.dp,
                                    end = if (isWideBounds) 52.dp else 0.dp
                                )
                                .horizontalScroll(rememberScrollState())
                                .testTag("player_status_indicators_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ActiveFeatureStatusPills(
                                state = state,
                                sleepRemainingMs = sleepRemainingMs,
                                pillContainerColor = PlayerPalette.overlayPill,
                                onSeekToLiveEdge = onSeekToLiveEdge,
                                onOpenEqualizerSheet = onOpenEqualizerSheet,
                                onOpenAudioSheet = onOpenAudioSheet,
                                onToggleNightMode = onToggleNightMode,
                                onToggleRotationLock = onToggleRotationLock,
                                onOpenToolsSheet = onOpenToolsSheet,
                                onUserInteraction = onUserInteraction,
                                onRegisterTargetBounds = onRegisterTargetBounds,
                                onClearTargetBounds = onClearTargetBounds
                            )

                            if (showLiveEpgSubtitle) {
                                val epgSubtitle = buildString {
                                    append("Now: ")
                                    append(iptvNowProgramTitle)
                                    if (!iptvNextProgramTitle.isNullOrBlank() && isWideBounds) {
                                        append(" • Next: ")
                                        append(iptvNextProgramTitle)
                                    }
                                }
                                Surface(
                                    onClick = {
                                        onOpenLiveEpgOverlay()
                                        onUserInteraction()
                                    },
                                    shape = CircleShape,
                                    color = PlayerPalette.overlayPill,
                                    border = BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.42f)),
                                    modifier = Modifier.testTag("player_iptv_epg_subtitle")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = epgSubtitle,
                                            color = PlayerPalette.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFamily = PlusJakartaFontFamily,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = if (isWideBounds) 320.dp else 190.dp)
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = PlayerPalette.accent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }

                            if (showInlineMeta) {
                                Text(
                                    text = metaLine,
                                    color = PlayerPalette.textSecondary.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .padding(start = if (hasActiveBadges || showLiveEpgSubtitle) 4.dp else 0.dp)
                                        .testTag("player_meta_text")
                                )
                            }
                        }
                    }
                }

                // 2. WEIGHTED CENTER TRANSPORT CONTROLS (Always uncluttered & cleared from edge brightness/volume rails)
                val showPrevious = !state.isStandaloneStreamOnly && HudControlId.PREVIOUS_TRACK.id !in hudHiddenControls
                val showNext = !state.isStandaloneStreamOnly && HudControlId.NEXT_TRACK.id !in hudHiddenControls
                val sideControlSize = when {
                    !isWideBounds -> 44.dp
                    isCompactHeight -> 46.dp
                    else -> 50.dp
                }
                val playControlSize = when {
                    !isWideBounds -> 56.dp
                    isCompactHeight -> 56.dp
                    else -> 62.dp
                }
                val transportSpacing = if (isWideBounds) 20.dp else 10.dp
                val transportGlyphSize = when {
                    !isWideBounds -> 22.dp
                    isCompactHeight -> 22.dp
                    else -> 25.dp
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(
                            start = if (isWideBounds) 56.dp else 44.dp,
                            end = if (isWideBounds) 56.dp else 44.dp,
                            bottom = if (state.isAudioOnlyMode) (if (isCompactHeight) 6.dp else 12.dp) else 0.dp
                        ),
                    contentAlignment = if (state.isAudioOnlyMode) Alignment.BottomCenter else Alignment.Center
                ) {
                    if (!hideCenterTransportForWalkthrough && !hasCastError) {
                        DisposableEffect(Unit) {
                            onDispose { onClearTargetBounds(WalkthroughTargetId.TRANSPORT_CENTER) }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(transportSpacing),
                            modifier = Modifier.onGloballyPositioned {
                                onRegisterTargetBounds(WalkthroughTargetId.TRANSPORT_CENTER, it.boundsInWindow())
                            }
                        ) {
                            if (showPrevious) {
                                PlayerCircleIconButton(
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_skip_previous),
                                    contentDescription = "Previous video",
                                    size = sideControlSize,
                                    iconSize = transportGlyphSize,
                                    enabled = hasPrevious,
                                    onClick = {
                                        onPrevious()
                                        onUserInteraction()
                                    },
                                    modifier = Modifier.testTag("player_previous_button")
                                )
                            }

                            PlayerCircleIconButton(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_replay10),
                                contentDescription = "Rewind ${seekStepSec}s",
                                size = sideControlSize,
                                iconSize = transportGlyphSize,
                                enabled = effectiveCanSeek,
                                onClick = {
                                    if (isRemoteCasting) onCastSeekBy(-seekStepSec * 1000L) else onSeekBy(-seekStepSec * 1000L)
                                    onUserInteraction()
                                },
                                modifier = Modifier.testTag("player_rewind_button")
                            )

                            if (effectiveIsBuffering) {
                                Surface(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(playControlSize)
                                        .testTag("player_center_buffering_indicator"),
                                    shape = CircleShape,
                                    color = PlayerPalette.overlayPill,
                                    border = BorderStroke(1.dp, PlayerPalette.borderStrong)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(if (isWideBounds && !isCompactHeight) 26.dp else 22.dp),
                                            color = PlayerPalette.accent,
                                            strokeWidth = 2.5.dp
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    onClick = {
                                        if (isRemoteCasting) onCastPlayPause() else onPlayPause()
                                        onUserInteraction()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(playControlSize)
                                        .testTag("player_play_pause_button"),
                                    shape = CircleShape,
                                    color = PlayerPalette.accent
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (effectiveIsPlaying) ImageVector.vectorResource(R.drawable.ic_m_pause) else Icons.Default.PlayArrow,
                                            contentDescription = if (effectiveIsPlaying) "Pause" else "Play",
                                            tint = PlayerPalette.onAccent,
                                            modifier = Modifier.size(if (isWideBounds && !isCompactHeight) 32.dp else 27.dp)
                                        )
                                    }
                                }
                            }

                            PlayerCircleIconButton(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_forward10),
                                contentDescription = "Forward ${seekStepSec}s",
                                size = sideControlSize,
                                iconSize = transportGlyphSize,
                                enabled = effectiveCanSeek,
                                onClick = {
                                    if (isRemoteCasting) onCastSeekBy(seekStepSec * 1000L) else onSeekBy(seekStepSec * 1000L)
                                    onUserInteraction()
                                },
                                modifier = Modifier.testTag("player_forward_button")
                            )

                            if (showNext) {
                                PlayerCircleIconButton(
                                    icon = ImageVector.vectorResource(R.drawable.ic_m_skip_next),
                                    contentDescription = "Next video",
                                    size = sideControlSize,
                                    iconSize = transportGlyphSize,
                                    enabled = hasNext,
                                    onClick = {
                                        onNext()
                                        onUserInteraction()
                                    },
                                    modifier = Modifier.testTag("player_next_button")
                                )
                            }
                        }
                    }
                }

                // 3. BOTTOM BAR: Sleek IPTV Channel Strip (when active) + Timeline Scrubber + Adaptive Dock
                val showChDown = HudControlId.IPTV_CHANNEL_DOWN.id !in hudHiddenControls
                val showChUp = HudControlId.IPTV_CHANNEL_UP.id !in hudHiddenControls
                val showChBrowser = HudControlId.IPTV_CHANNEL_BROWSER.id !in hudHiddenControls
                val showLiveEpgBtn = HudControlId.IPTV_LIVE_EPG.id !in hudHiddenControls
                val showIptvZapperBar = isIptvActive && (showChDown || showChUp || showChBrowser || showLiveEpgBtn)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = barMaxWidth),
                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 5.dp else 7.dp)
                ) {
                    if (showIptvZapperBar) {
                        val channelsLabel = if (iptvSessionState.totalChannels > 1 && isWideBounds) {
                            "Channels ${iptvSessionState.currentIndex + 1}/${iptvSessionState.totalChannels}"
                        } else {
                            "Channels"
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = PlayerPalette.overlayPill,
                            border = BorderStroke(1.dp, PlayerPalette.borderStrong),
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .widthIn(max = if (isWideBounds) 460.dp else barMaxWidth)
                                .fillMaxWidth(if (isWideBounds) 0.72f else 1f)
                                .testTag("player_iptv_zapper_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (showChDown) {
                                    IptvZapperSegmentButton(
                                        icon = Icons.Default.KeyboardArrowDown,
                                        label = "CH-",
                                        enabled = iptvSessionState.hasPreviousChannel,
                                        compact = isCompactHeight,
                                        contentDescription = "Channel Down",
                                        onClick = {
                                            onIptvChannelDown()
                                            onUserInteraction()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("player_iptv_channel_down_button")
                                    )
                                }
                                if (showChDown && (showChBrowser || showLiveEpgBtn || showChUp)) {
                                    IptvBarDivider()
                                }
                                if (showChBrowser) {
                                    DisposableEffect(Unit) {
                                        onDispose { onClearTargetBounds(WalkthroughTargetId.IPTV_CHANNEL_BROWSER_BUTTON) }
                                    }
                                    IptvZapperSegmentButton(
                                        icon = ImageVector.vectorResource(R.drawable.ic_m_live_tv),
                                        label = channelsLabel,
                                        enabled = true,
                                        accent = true,
                                        compact = isCompactHeight,
                                        contentDescription = "Open Channel Browser",
                                        onClick = {
                                            onOpenChannelBrowser()
                                            onUserInteraction()
                                        },
                                        modifier = Modifier
                                            .weight(if (isWideBounds) 1.35f else 1.2f)
                                            .onGloballyPositioned {
                                                onRegisterTargetBounds(WalkthroughTargetId.IPTV_CHANNEL_BROWSER_BUTTON, it.boundsInWindow())
                                            }
                                            .testTag("player_iptv_channel_browser_button")
                                    )
                                }
                                if (showChBrowser && (showLiveEpgBtn || showChUp)) {
                                    IptvBarDivider()
                                }
                                if (showLiveEpgBtn) {
                                    DisposableEffect(Unit) {
                                        onDispose { onClearTargetBounds(WalkthroughTargetId.IPTV_LIVE_EPG_BUTTON) }
                                    }
                                    IptvZapperSegmentButton(
                                        icon = ImageVector.vectorResource(R.drawable.ic_m_schedule),
                                        label = "TV Guide",
                                        enabled = true,
                                        compact = isCompactHeight,
                                        contentDescription = "Open Live EPG Guide",
                                        onClick = {
                                            onOpenLiveEpgOverlay()
                                            onUserInteraction()
                                        },
                                        modifier = Modifier
                                            .weight(if (isWideBounds) 1.15f else 1.1f)
                                            .onGloballyPositioned {
                                                onRegisterTargetBounds(WalkthroughTargetId.IPTV_LIVE_EPG_BUTTON, it.boundsInWindow())
                                            }
                                            .testTag("player_iptv_live_epg_button")
                                    )
                                }
                                if (showLiveEpgBtn && showChUp) {
                                    IptvBarDivider()
                                }
                                if (showChUp) {
                                    IptvZapperSegmentButton(
                                        icon = Icons.Default.KeyboardArrowUp,
                                        label = "CH+",
                                        enabled = iptvSessionState.hasNextChannel,
                                        compact = isCompactHeight,
                                        contentDescription = "Channel Up",
                                        onClick = {
                                            onIptvChannelUp()
                                            onUserInteraction()
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("player_iptv_channel_up_button")
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isWideBounds) 10.dp else 8.dp)
                    ) {
                        Text(
                            text = formatDuration(displayedPositionMs),
                            color = PlayerPalette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1
                        )

                        DisposableEffect(Unit) {
                            onDispose { onClearTargetBounds(WalkthroughTargetId.SEEK_SLIDER) }
                        }
                        PrismSlider(
                            value = sliderValue,
                            bufferedValue = bufferedProgress,
                            accentColor = PlayerPalette.accent,
                            trackColor = PlayerPalette.trackInactive,
                            bufferedColor = PlayerPalette.trackBuffered,
                            thumbColor = Color.White,
                            onValueChange = { fraction ->
                                if (hasValidDuration && effectiveCanSeek) {
                                    isScrubbing = true
                                    scrubFraction = fraction
                                    onUserInteraction()
                                }
                            },
                            onValueChangeFinished = {
                                if (hasValidDuration && effectiveCanSeek) {
                                    val targetMs = (scrubFraction * duration).toLong()
                                    isScrubbing = false
                                    if (isRemoteCasting) onCastSeekTo(targetMs) else onSeekTo(targetMs)
                                    onUserInteraction()
                                } else {
                                    isScrubbing = false
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .onGloballyPositioned {
                                    onRegisterTargetBounds(WalkthroughTargetId.SEEK_SLIDER, it.boundsInWindow())
                                }
                                .testTag("player_seek_slider")
                        )

                        Text(
                            text = if (showRemainingTime && effectiveDurationMs > 0L) {
                                "-${formatDuration((effectiveDurationMs - displayedPositionMs).coerceAtLeast(0L))}"
                            } else {
                                formatDuration(effectiveDurationMs)
                            },
                            color = PlayerPalette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = JetBrainsMonoFontFamily,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    showRemainingTime = !showRemainingTime
                                    onUserInteraction()
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )

                        if (HudControlId.ROTATE.id !in hudHiddenControls) {
                            DisposableEffect(Unit) {
                                onDispose { onClearTargetBounds(WalkthroughTargetId.ROTATE_BUTTON) }
                            }
                            PlayerCircleIconButton(
                                icon = ImageVector.vectorResource(R.drawable.ic_m_screen_rotation),
                                contentDescription = "Rotate screen",
                                size = if (isCompactHeight) 38.dp else 40.dp,
                                iconSize = 18.dp,
                                enforceMinTouchTarget = true,
                                onClick = {
                                    onToggleOrientation()
                                    onUserInteraction()
                                },
                                modifier = Modifier
                                    .onGloballyPositioned {
                                        onRegisterTargetBounds(WalkthroughTargetId.ROTATE_BUTTON, it.boundsInWindow())
                                    }
                                    .testTag("btn_rotate_screen")
                            )
                        }
                    }

                    // Customizable Adaptive Control Dock (respects HUD ordering & visibility)
                    val visibleDockControls = remember(
                        hudDockOrder,
                        hudHiddenControls,
                        hudVisibleOptionalDockControls
                    ) {
                        val ordered = HudControlId.sanitizeDockOrder(hudDockOrder)
                            .mapNotNull { HudControlId.fromId(it) }
                            .filter { control ->
                                control.isDockControl && (
                                    if (control.defaultVisible) control.id !in hudHiddenControls
                                    else control.id in hudVisibleOptionalDockControls
                                )
                            }
                        if (ordered.isEmpty()) listOf(HudControlId.TOOLS) else ordered
                    }
                    val useHorizontalDockItem = isWideBounds && isCompactHeight
                    val useScrollableDock = (!isWideBounds && visibleDockControls.size > 6) ||
                        (isWideBounds && visibleDockControls.size > 8)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(if (useHorizontalDockItem) 14.dp else 16.dp),
                        color = PlayerPalette.overlayPill,
                        border = BorderStroke(1.dp, PlayerPalette.border)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (useScrollableDock) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                                .padding(
                                    horizontal = if (useHorizontalDockItem) 6.dp else 4.dp,
                                    vertical = if (useHorizontalDockItem) 4.dp else 6.dp
                                )
                                .testTag("player_bottom_dock"),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val hasSub = state.subtitleTracks.any { it.isSelected }
                            val isTopPipVisible = state.hasVideoTrack && !state.isAudioOnlyMode && HudControlId.PIP.id !in hudHiddenControls
                            visibleDockControls.forEach { control ->
                                val itemModifier = if (useScrollableDock) {
                                    Modifier.widthIn(min = if (useHorizontalDockItem) 72.dp else 56.dp)
                                } else {
                                    Modifier.weight(1f)
                                }
                                when (control) {
                                    HudControlId.AUDIO -> {
                                        DisposableEffect(Unit) {
                                            onDispose { onClearTargetBounds(WalkthroughTargetId.AUDIO_DOCK_BUTTON) }
                                        }
                                        PlayerDockAction(
                                            icon = when {
                                                state.isMuted -> ImageVector.vectorResource(R.drawable.ic_m_volume_off)
                                                state.audioBoostPercent > 100 -> ImageVector.vectorResource(R.drawable.ic_m_graphic_eq)
                                                else -> ImageVector.vectorResource(R.drawable.ic_m_audiotrack)
                                            },
                                            label = if (state.audioBoostPercent > 100) "${state.audioBoostPercent}%" else "Audio",
                                            active = state.isMuted || state.audioBoostPercent > 100,
                                            activeTint = if (state.audioBoostPercent > 100) PlayerPalette.warning else PlayerPalette.accent,
                                            horizontal = useHorizontalDockItem,
                                            onClick = {
                                                onOpenAudioSheet()
                                                onUserInteraction()
                                            },
                                            modifier = itemModifier
                                                .onGloballyPositioned {
                                                    onRegisterTargetBounds(WalkthroughTargetId.AUDIO_DOCK_BUTTON, it.boundsInWindow())
                                                }
                                                .testTag("player_dock_audio")
                                        )
                                    }
                                    HudControlId.SUBTITLES -> {
                                        DisposableEffect(Unit) {
                                            onDispose { onClearTargetBounds(WalkthroughTargetId.SUBTITLES_DOCK_BUTTON) }
                                        }
                                        PlayerDockAction(
                                            icon = ImageVector.vectorResource(R.drawable.ic_m_subtitles),
                                            label = "Subs",
                                            active = hasSub,
                                            horizontal = useHorizontalDockItem,
                                            onClick = {
                                                onOpenSubtitleSheet()
                                                onUserInteraction()
                                            },
                                            modifier = itemModifier
                                                .onGloballyPositioned {
                                                    onRegisterTargetBounds(WalkthroughTargetId.SUBTITLES_DOCK_BUTTON, it.boundsInWindow())
                                                }
                                                .testTag("player_dock_subtitles")
                                        )
                                    }
                                    HudControlId.SPEED -> {
                                        DisposableEffect(Unit) {
                                            onDispose { onClearTargetBounds(WalkthroughTargetId.SPEED_DOCK_BUTTON) }
                                        }
                                        PlayerDockAction(
                                            icon = ImageVector.vectorResource(R.drawable.ic_m_speed),
                                            label = if (state.playbackSpeed == 1.0f) "Speed" else "${state.playbackSpeed}x",
                                            active = state.playbackSpeed != 1.0f,
                                            horizontal = useHorizontalDockItem,
                                            onClick = {
                                                onOpenSpeedSheet()
                                                onUserInteraction()
                                            },
                                            modifier = itemModifier
                                                .onGloballyPositioned {
                                                    onRegisterTargetBounds(WalkthroughTargetId.SPEED_DOCK_BUTTON, it.boundsInWindow())
                                                }
                                                .testTag("player_dock_speed")
                                        )
                                    }
                                    HudControlId.QUALITY -> {
                                        DisposableEffect(Unit) {
                                            onDispose { onClearTargetBounds(WalkthroughTargetId.QUALITY_DOCK_BUTTON) }
                                        }
                                        PlayerDockAction(
                                            icon = ImageVector.vectorResource(R.drawable.ic_m_high_quality),
                                            label = if (state.isAutoQuality) "Quality" else state.videoTracks.firstOrNull { it.isSelected }?.let { "${it.height}p" } ?: "Quality",
                                            active = !state.isAutoQuality,
                                            horizontal = useHorizontalDockItem,
                                            onClick = {
                                                onOpenQualitySheet()
                                                onUserInteraction()
                                            },
                                            modifier = itemModifier
                                                .onGloballyPositioned {
                                                    onRegisterTargetBounds(WalkthroughTargetId.QUALITY_DOCK_BUTTON, it.boundsInWindow())
                                                }
                                                .testTag("player_dock_quality")
                                        )
                                    }
                                    HudControlId.ASPECT_RATIO -> {
                                        DisposableEffect(Unit) {
                                            onDispose { onClearTargetBounds(WalkthroughTargetId.DISPLAY_DOCK_BUTTON) }
                                        }
                                        PlayerDockAction(
                                            icon = ImageVector.vectorResource(R.drawable.ic_m_aspect_ratio),
                                            label = state.aspectRatio.shortLabel,
                                            active = state.aspectRatio != AspectRatioMode.BEST_FIT,
                                            horizontal = useHorizontalDockItem,
                                            onClick = {
                                                onOpenDisplaySheet()
                                                onUserInteraction()
                                            },
                                            modifier = itemModifier
                                                .onGloballyPositioned {
                                                    onRegisterTargetBounds(WalkthroughTargetId.DISPLAY_DOCK_BUTTON, it.boundsInWindow())
                                                }
                                                .testTag("player_dock_display")
                                        )
                                    }
                                    HudControlId.TOOLS -> {
                                        DisposableEffect(Unit) {
                                            onDispose { onClearTargetBounds(WalkthroughTargetId.TOOLS_DOCK_BUTTON) }
                                        }
                                        PlayerDockAction(
                                            icon = ImageVector.vectorResource(R.drawable.ic_m_tune),
                                            label = "Tools",
                                            active = state.isNightMode || state.abRepeat.enabled || (state.sleepTimerRemainingSec ?: 0L) > 0L,
                                            horizontal = useHorizontalDockItem,
                                            onClick = {
                                                onOpenToolsSheet()
                                                onUserInteraction()
                                            },
                                            modifier = itemModifier
                                                .onGloballyPositioned {
                                                    onRegisterTargetBounds(WalkthroughTargetId.TOOLS_DOCK_BUTTON, it.boundsInWindow())
                                                }
                                                .testTag("player_dock_tools")
                                        )
                                    }
                                    HudControlId.EQUALIZER -> {
                                        DisposableEffect(Unit) {
                                            onDispose { onClearTargetBounds(WalkthroughTargetId.EQUALIZER_BUTTON) }
                                        }
                                        PlayerDockAction(
                                            icon = ImageVector.vectorResource(R.drawable.ic_m_equalizer),
                                            label = "EQ",
                                            active = state.equalizer.enabled,
                                            horizontal = useHorizontalDockItem,
                                            onClick = {
                                                onOpenEqualizerSheet()
                                                onUserInteraction()
                                            },
                                            modifier = itemModifier
                                                .onGloballyPositioned {
                                                    onRegisterTargetBounds(WalkthroughTargetId.EQUALIZER_BUTTON, it.boundsInWindow())
                                                }
                                                .testTag("player_dock_equalizer")
                                        )
                                    }
                                    HudControlId.VIDEO_ENHANCEMENT -> {
                                        DisposableEffect(Unit) {
                                            onDispose { onClearTargetBounds(WalkthroughTargetId.VIDEO_ENHANCEMENT_DOCK_BUTTON) }
                                        }
                                        PlayerDockAction(
                                            icon = ImageVector.vectorResource(R.drawable.ic_m_auto_fix_high),
                                            label = "Enhance",
                                            active = isVideoEnhancementActive,
                                            horizontal = useHorizontalDockItem,
                                            onClick = {
                                                onOpenVideoEnhancementSheet()
                                                onUserInteraction()
                                            },
                                            modifier = itemModifier
                                                .onGloballyPositioned {
                                                    onRegisterTargetBounds(WalkthroughTargetId.VIDEO_ENHANCEMENT_DOCK_BUTTON, it.boundsInWindow())
                                                }
                                                .testTag("player_dock_enhance")
                                        )
                                    }
                                    HudControlId.PLAYBACK_STATS -> {
                                        DisposableEffect(Unit) {
                                            onDispose { onClearTargetBounds(WalkthroughTargetId.STATS_DOCK_BUTTON) }
                                        }
                                        PlayerDockAction(
                                            icon = ImageVector.vectorResource(R.drawable.ic_m_analytics),
                                            label = "Stats",
                                            active = isStatsOverlayVisible,
                                            horizontal = useHorizontalDockItem,
                                            onClick = {
                                                onToggleStatsOverlay()
                                                onUserInteraction()
                                            },
                                            modifier = itemModifier
                                                .onGloballyPositioned {
                                                    onRegisterTargetBounds(WalkthroughTargetId.STATS_DOCK_BUTTON, it.boundsInWindow())
                                                }
                                                .testTag("player_dock_stats")
                                        )
                                    }
                                    HudControlId.DOCK_PIP -> {
                                        if (!isTopPipVisible) {
                                            DisposableEffect(Unit) {
                                                onDispose { onClearTargetBounds(WalkthroughTargetId.PIP_BUTTON) }
                                            }
                                        }
                                        PlayerDockAction(
                                            icon = ImageVector.vectorResource(R.drawable.ic_m_picture_in_picture_alt),
                                            label = "PiP",
                                            active = false,
                                            horizontal = useHorizontalDockItem,
                                            onClick = {
                                                onUserInteraction()
                                                onEnterPiP()
                                            },
                                            modifier = itemModifier
                                                .then(
                                                    if (!isTopPipVisible) {
                                                        Modifier.onGloballyPositioned {
                                                            onRegisterTargetBounds(WalkthroughTargetId.PIP_BUTTON, it.boundsInWindow())
                                                        }
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .testTag("player_dock_pip")
                                        )
                                    }
                                    else -> Unit
                                }
                            }
                        }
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
private fun IptvBarDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(18.dp)
            .background(PlayerPalette.border.copy(alpha = 0.75f))
    )
}

@Composable
private fun IptvZapperSegmentButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    compact: Boolean = false
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = when {
            !enabled -> Color.Transparent
            accent -> PlayerPalette.accent.copy(alpha = 0.16f)
            else -> Color.Transparent
        },
        border = if (accent && enabled) {
            BorderStroke(1.dp, PlayerPalette.accent.copy(alpha = 0.45f))
        } else {
            null
        },
        modifier = modifier
            .heightIn(min = if (compact) 36.dp else 40.dp)
            .semantics { this.contentDescription = contentDescription }
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 6.dp else 8.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    !enabled -> PlayerPalette.textMuted.copy(alpha = 0.38f)
                    accent -> PlayerPalette.accent
                    else -> PlayerPalette.textPrimary
                },
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = when {
                    !enabled -> PlayerPalette.textMuted.copy(alpha = 0.38f)
                    accent -> PlayerPalette.accent
                    else -> PlayerPalette.textPrimary
                },
                fontSize = 12.sp,
                fontWeight = if (accent) FontWeight.Bold else FontWeight.SemiBold,
                fontFamily = OutfitFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PlayerCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    active: Boolean = false,
    enabled: Boolean = true,
    enforceMinTouchTarget: Boolean = true
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .alpha(if (enabled) 1f else 0.36f),
        shape = CircleShape,
        color = if (active) PlayerPalette.accentSoft else PlayerPalette.overlayPill,
        border = BorderStroke(
            1.dp,
            if (active) PlayerPalette.accent.copy(alpha = 0.7f) else PlayerPalette.border
        )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) PlayerPalette.accent else PlayerPalette.textPrimary,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
private fun PlayerDockAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeTint: Color = PlayerPalette.accent,
    horizontal: Boolean = false
) {
    val tint = if (active) activeTint else PlayerPalette.textPrimary
    val containerBg = if (active) activeTint.copy(alpha = 0.14f) else Color.Transparent

    if (horizontal) {
        Row(
            modifier = modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(containerBg)
                .clickable(onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.size(5.dp))
            Text(
                text = label,
                color = if (active) tint else PlayerPalette.textSecondary,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        Column(
            modifier = modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(containerBg)
                .clickable(onClick = onClick)
                .padding(vertical = 7.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = label,
                color = if (active) tint else PlayerPalette.textSecondary,
                fontSize = 12.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                fontFamily = PlusJakartaFontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun resolveDisplayTitle(title: String, uri: String): String {
    val cleanTitle = title.trim()
    if (cleanTitle.isNotBlank()) return cleanTitle
    if (uri.isNotBlank()) {
        val fromUri = resolveDisplayFileName(uri = uri, title = "")
        if (fromUri.isNotBlank()) return fromUri
    }
    return "Now Playing"
}

internal fun resolveDisplayFileName(
    uri: String,
    title: String,
    mediaSource: String = "--"
): String {
    val trimmedUri = uri.trim()
    val fromUri = if (trimmedUri.isNotBlank()) {
        val withoutQuery = trimmedUri.substringBefore('#').substringBefore('?')
        val decoded = runCatching {
            java.net.URLDecoder.decode(withoutQuery, "UTF-8")
        }.getOrDefault(withoutQuery)
        val rawSegment = decoded.substringAfterLast('/').trim()
        val colonIdx = rawSegment.indexOf(':')
        val cleanedSegment = if (colonIdx > 0) {
            val prefix = rawSegment.substring(0, colonIdx)
            val suffix = rawSegment.substring(colonIdx + 1)
            val isSafVolumePrefix = prefix.equals("primary", ignoreCase = true) ||
                prefix.equals("home", ignoreCase = true) ||
                prefix.equals("raw", ignoreCase = true) ||
                prefix.equals("msf", ignoreCase = true) ||
                prefix.equals("video", ignoreCase = true) ||
                prefix.equals("audio", ignoreCase = true) ||
                prefix.equals("image", ignoreCase = true) ||
                prefix.matches(Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}"))
            when {
                suffix.contains('/') -> suffix.substringAfterLast('/')
                suffix.all { it.isDigit() } -> ""
                isSafVolumePrefix -> suffix
                else -> rawSegment
            }
        } else {
            rawSegment
        }.trim()
        when {
            cleanedSegment.isNotBlank() && !cleanedSegment.all { it.isDigit() } -> cleanedSegment
            trimmedUri.startsWith("http://", ignoreCase = true) ||
                trimmedUri.startsWith("https://", ignoreCase = true) ||
                trimmedUri.startsWith("rtsp://", ignoreCase = true) ->
                runCatching { android.net.Uri.parse(trimmedUri).host.orEmpty().trim() }.getOrDefault("")
            else -> ""
        }
    } else {
        ""
    }
    return when {
        fromUri.isNotBlank() -> fromUri
        title.isNotBlank() -> title.trim()
        mediaSource.isNotBlank() && mediaSource != "--" -> mediaSource.trim()
        else -> "Direct Media"
    }
}

@Composable
private fun ActiveFeatureStatusPills(
    state: PlayerUiState,
    sleepRemainingMs: Long,
    pillContainerColor: Color,
    onSeekToLiveEdge: () -> Unit,
    onOpenEqualizerSheet: () -> Unit,
    onOpenAudioSheet: () -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleRotationLock: () -> Unit,
    onOpenToolsSheet: () -> Unit,
    onUserInteraction: () -> Unit,
    onRegisterTargetBounds: (WalkthroughTargetId, Rect) -> Unit,
    onClearTargetBounds: (WalkthroughTargetId) -> Unit
) {
    if (state.isLiveStream) {
        DisposableEffect(Unit) {
            onDispose { onClearTargetBounds(WalkthroughTargetId.LIVE_EDGE_PILL) }
        }
        PlayerStatusPill(
            text = if (state.isAtLiveEdge) "● LIVE" else "● LIVE • Catch up",
            tint = if (state.isAtLiveEdge) PlayerPalette.danger else PlayerPalette.warning,
            containerColor = pillContainerColor,
            onClick = {
                onSeekToLiveEdge()
                onUserInteraction()
            },
            modifier = Modifier
                .onGloballyPositioned {
                    onRegisterTargetBounds(WalkthroughTargetId.LIVE_EDGE_PILL, it.boundsInWindow())
                }
                .testTag("player_status_live_pill")
        )
    }
    if (state.equalizer.enabled) {
        val bassSuffix = if (state.equalizer.bassBoostPercent > 0) {
            " • Bass ${state.equalizer.bassBoostPercent}%"
        } else {
            ""
        }
        PlayerStatusPill(
            text = "EQ • ${state.equalizer.preset.label}$bassSuffix",
            tint = PlayerPalette.accent,
            containerColor = pillContainerColor,
            onClick = {
                onOpenEqualizerSheet()
                onUserInteraction()
            },
            modifier = Modifier.testTag("player_status_eq_pill")
        )
    }
    if (state.audioBoostPercent > 100) {
        PlayerStatusPill(
            text = "Boost ${state.audioBoostPercent}%",
            tint = PlayerPalette.warning,
            containerColor = pillContainerColor,
            onClick = onOpenAudioSheet,
            modifier = Modifier.testTag("player_status_boost_pill")
        )
    }
    if (state.isNightMode) {
        PlayerStatusPill(
            text = "Night Mode",
            tint = PlayerPalette.warning,
            containerColor = pillContainerColor,
            onClick = onToggleNightMode,
            modifier = Modifier.testTag("player_status_night_pill")
        )
    }
    if (state.isRotationLocked) {
        PlayerStatusPill(
            text = "Rotation Locked",
            tint = PlayerPalette.accent,
            containerColor = pillContainerColor,
            onClick = onToggleRotationLock,
            modifier = Modifier.testTag("player_status_rotation_pill")
        )
    }
    if (state.abRepeat.enabled) {
        PlayerStatusPill(
            text = "A-B Loop",
            tint = PlayerPalette.success,
            containerColor = pillContainerColor,
            onClick = onOpenToolsSheet,
            modifier = Modifier.testTag("player_status_ab_pill")
        )
    }
    val sleepPillLabel = formatSleepTimerPillLabel(state)
    if (sleepPillLabel != null) {
        val isWarningTint = state.sleepTimerIsPaused || state.isSleepTimerDimming || state.sleepTimerExpired
        PlayerStatusPill(
            text = "Sleep $sleepPillLabel",
            tint = if (isWarningTint) PlayerPalette.warning else PlayerPalette.accent,
            containerColor = pillContainerColor,
            onClick = onOpenToolsSheet,
            modifier = Modifier.testTag("player_status_sleep_pill")
        )
    }
}

@Composable
private fun PlayerStatusPill(
    text: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = PlayerPalette.overlayPill
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, tint.copy(alpha = 0.55f))
    ) {
        Text(
            text = text,
            color = tint,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = JetBrainsMonoFontFamily,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
internal fun TimelineScrubPreviewBubble(
    bitmap: Bitmap?,
    timestampMs: Long
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .background(Color(0xE6181820), RoundedCornerShape(12.dp))
            .border(1.dp, Color(0xFF3F3F50), RoundedCornerShape(12.dp))
            .padding(6.dp)
    ) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .size(width = 140.dp, height = 78.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(width = 140.dp, height = 78.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF252530)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = PlayerPalette.accent,
                    strokeWidth = 2.dp
                )
            }
        }
        Text(
            text = formatDuration(timestampMs),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = JetBrainsMonoFontFamily
        )
    }
}
