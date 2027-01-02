package com.prismplay.player

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.prismplay.R
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.prismplay.ui.components.VideoThumbnailLoader
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.LayoutInflater
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Surface
import com.prismplay.data.model.MediaItemModel
import com.prismplay.data.model.PlaylistEntity
import com.prismplay.data.model.PlaylistItemEntity
import com.prismplay.data.model.StreamBookmarkEntity
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.StreamBufferMode
import com.prismplay.ui.components.LocalUseInWindowSheetOverlay
import com.prismplay.ui.components.PrismButton
import com.prismplay.ui.components.PrismButtonStyle
import com.prismplay.ui.components.PrismDialog
import com.prismplay.ui.screens.PlayerCustomizationCallbacks
import com.prismplay.ui.screens.PlayerCustomizationSheet
import com.prismplay.ui.theme.JetBrainsMonoFontFamily
import com.prismplay.ui.theme.OutfitFontFamily
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PlusJakartaFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

@OptIn(UnstableApi::class)
@Composable
fun ApexVideoPlayerView(
    playerManager: ApexPlayerManager,
    state: PlayerUiState,
    settings: PlayerSettings,
    isInPiP: Boolean,
    onUpdateTempSpeed: (Float) -> Unit,
    onUpdateSubtitleFontSize: (Int) -> Unit,
    onUpdateSubtitleTextColor: (String) -> Unit,
    onUpdateSubtitleBackgroundColor: (String) -> Unit,
    onUpdateSubtitlePosition: (String) -> Unit,
    onUpdateSubtitleEdgeType: (String) -> Unit,
    onUpdateSubtitleFont: (String) -> Unit,
    onUpdateVideoUnderNotch: (Boolean) -> Unit,
    onUpdateStreamBufferMode: (StreamBufferMode) -> Unit,
    onBack: () -> Unit,
    onEnterPiP: () -> Unit,
    suppressChromeForSystemPiP: Boolean = false,
    onVideoBoundsChanged: ((android.graphics.Rect) -> Unit)? = null,
    externalWalkthroughToken: Long? = null,
    externalWalkthroughFeatureId: String? = null,
    hasCompletedWalkthrough: Boolean = false,
    onWalkthroughLaunched: () -> Unit = {},
    onWalkthroughCompleted: () -> Unit = {},
    onWalkthroughExitToCaller: () -> Unit = {},
    customizationCallbacks: PlayerCustomizationCallbacks = PlayerCustomizationCallbacks(),
    onUpdateLastZoomScale: (Float) -> Unit = {},
    sessionEnhancementConfig: VideoEnhancementConfig? = null,
    onUpdateSessionEnhancementConfig: ((VideoEnhancementConfig) -> Unit)? = null,
    queueState: PlaybackQueueState = PlaybackQueueState(),
    localMediaItemsForQueue: List<MediaItemModel> = emptyList(),
    playlistsForQueue: List<PlaylistEntity> = emptyList(),
    getPlaylistItemsForQueue: (Long) -> Flow<List<PlaylistItemEntity>> = { emptyFlow() },
    bookmarksForQueue: List<StreamBookmarkEntity> = emptyList(),
    onPreviousInQueue: () -> Unit = {},
    onNextInQueue: () -> Unit = {},
    onPlayQueueItemAt: (Int) -> Unit = {},
    onReorderUpcomingQueueItem: (Int, Int) -> Unit = { _, _ -> },
    onRemoveQueueItemAt: (Int) -> Unit = {},
    onClearUpcomingQueue: () -> Unit = {},
    onAddItemsToQueue: (List<MediaItemModel>) -> Unit = {},
    onAutoPlayNow: () -> Unit = {},
    onCancelAutoPlayCountdown: () -> Unit = {},
    iptvSessionState: com.prismplay.iptv.IptvPlayerSessionState = com.prismplay.iptv.IptvPlayerSessionState(),
    iptvAllChannels: List<com.prismplay.data.model.IptvChannelEntity> = emptyList(),
    iptvFavorites: List<com.prismplay.data.model.IptvFavoriteEntity> = emptyList(),
    iptvRecentChannels: List<com.prismplay.data.model.IptvRecentChannelEntity> = emptyList(),
    iptvEpgByTvgId: Map<String, List<com.prismplay.data.model.IptvEpgProgramEntity>> = emptyMap(),
    iptvPlaylists: List<com.prismplay.data.model.IptvPlaylistEntity> = emptyList(),
    isRefreshingIptvEpg: Boolean = false,
    onIptvChannelUp: (String) -> Unit = {},
    onIptvChannelDown: (String) -> Unit = {},
    onIptvSelectChannel: (com.prismplay.data.model.IptvChannelEntity, List<com.prismplay.data.model.IptvChannelEntity>) -> Unit = { _, _ -> },
    onIptvToggleFavorite: (com.prismplay.data.model.IptvChannelEntity) -> Unit = {},
    onIptvRefreshEpg: () -> Unit = {},
    onIptvLogBrowserEvent: (String, String) -> Unit = { _, _ -> },
    castState: com.prismplay.cast.CastPlaybackUiState = com.prismplay.cast.CastPlaybackUiState(),
    onOpenCastPicker: () -> Unit = {},
    onCloseCastPicker: () -> Unit = {},
    onRefreshCastDiscovery: () -> Unit = {},
    onEvaluateCastCompatibility: () -> com.prismplay.cast.CastCompatibilityResult? = { null },
    onSelectCastDevice: (com.prismplay.cast.CastDevice) -> Unit = {},
    onDisconnectCast: () -> Unit = {},
    onCastPlayPause: () -> Unit = {},
    onCastSeekTo: (Long) -> Unit = {},
    onCastSeekBy: (Long) -> Unit = {},
    onCastVolumeChange: (Float) -> Unit = {},
    onClearCastError: () -> Unit = {},
    onResumeLocalFromCastError: () -> Unit = onDisconnectCast,
    onUpdateCastPreferredProtocol: (com.prismplay.cast.CastProtocolPreference) -> Unit = {},
    onUpdateCastDisconnectBehavior: (com.prismplay.cast.CastDisconnectBehavior) -> Unit = {},
    onMinimizeToMiniAudio: () -> Unit = {},
    onOpenBackgroundQueueHub: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val coroutineScope = rememberCoroutineScope()

    var controlsVisible by remember { mutableStateOf(true) }
    var autoHideResetToken by remember { mutableLongStateOf(0L) }
    var isGestureInteracting by remember { mutableStateOf(false) }
    var isSeekBarScrubbing by remember { mutableStateOf(false) }
    fun resetAutoHideTimer() {
        autoHideResetToken++
    }

    var activeMenuTab by remember { mutableStateOf<PlayerMenuTab?>(null) }
    var lastMenuTab by remember { mutableStateOf(PlayerMenuTab.AUDIO) }
    var activeVideoSection by remember { mutableStateOf(VideoMenuSection.SPEED) }
    var menuNavigationToken by remember { mutableLongStateOf(0L) }
    fun openMenuTab(tab: PlayerMenuTab, videoSection: VideoMenuSection? = null) {
        lastMenuTab = tab
        if (videoSection != null) {
            activeVideoSection = videoSection
        }
        activeMenuTab = tab
        menuNavigationToken++
        resetAutoHideTimer()
    }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showGuideSheet by remember { mutableStateOf(false) }
    var showVideoEnhancementSheet by remember { mutableStateOf(false) }
    var isVideoEnhancementImmersive by remember { mutableStateOf(false) }
    var showCustomizationSheet by remember { mutableStateOf(false) }
    var showQueueDrawer by remember { mutableStateOf(false) }
    var showChannelBrowser by remember { mutableStateOf(false) }
    var showLiveEpgOverlay by remember { mutableStateOf(false) }
    var showChannelInfoOverlay by remember { mutableStateOf(false) }
    var showGestureSpeedHub by remember { mutableStateOf(false) }
    var showIptvZapperHub by remember { mutableStateOf(false) }
    var showCastPicker by remember { mutableStateOf(false) }
    var showCastQuickActions by remember { mutableStateOf(false) }
    fun openCastPickerSheet() {
        showCastPicker = true
        onOpenCastPicker()
        resetAutoHideTimer()
    }
    fun closeCastPickerSheet() {
        if (showCastPicker) {
            showCastPicker = false
            onCloseCastPicker()
            resetAutoHideTimer()
        }
    }
    val isRemoteCasting = castState.isCastingActive
    val effectiveIsPlaying = if (isRemoteCasting) castState.isPlaying else state.isPlaying
    val isStandaloneStream = state.isStandaloneStreamOnly
    val isIptvLiveActive = state.isIptvLiveSession && iptvSessionState.isActive
    LaunchedEffect(isStandaloneStream, isIptvLiveActive) {
        if (isStandaloneStream) {
            showQueueDrawer = false
        }
        if (!isIptvLiveActive) {
            showChannelBrowser = false
            showLiveEpgOverlay = false
            showChannelInfoOverlay = false
            showIptvZapperHub = false
        }
    }
    val allowChannelInfoBanner = settings.isHudControlVisible(HudControlId.IPTV_CHANNEL_INFO_OVERLAY)
    LaunchedEffect(iptvSessionState.channelInfoToken, isIptvLiveActive, allowChannelInfoBanner) {
        if (isIptvLiveActive && iptvSessionState.channelInfoToken > 0L && allowChannelInfoBanner) {
            showChannelInfoOverlay = true
            val durationMs = settings.iptvChannelInfoDurationSec.coerceIn(2, 10) * 1000L
            delay(durationMs)
            showChannelInfoOverlay = false
        } else {
            showChannelInfoOverlay = false
        }
    }
    var liveEpgTickMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isIptvLiveActive) {
        if (!isIptvLiveActive) return@LaunchedEffect
        while (true) {
            liveEpgTickMs = System.currentTimeMillis()
            delay(30_000L)
        }
    }
    val activeIptvEpg = remember(iptvSessionState.currentChannel, iptvEpgByTvgId, liveEpgTickMs) {
        com.prismplay.iptv.IptvZapperLogic.resolveEpgForChannel(
            channel = iptvSessionState.currentChannel,
            epgByTvgId = iptvEpgByTvgId,
            nowMs = liveEpgTickMs
        )
    }
    var showStatsOverlay by remember { mutableStateOf(false) }

    val isDrmProtected = state.stats.drmStatus != "None" &&
        state.stats.drmStatus.isNotBlank() &&
        state.stats.drmStatus != "N/A"
    var localSessionEnhancement by remember { mutableStateOf(VideoEnhancementConfig.NORMAL) }
    val effectiveSessionEnhancement = sessionEnhancementConfig ?: localSessionEnhancement
    fun updateSessionEnhancement(next: VideoEnhancementConfig) {
        val clamped = next.clamped()
        localSessionEnhancement = clamped
        onUpdateSessionEnhancementConfig?.invoke(clamped)
    }
    var liveDragEnhancementConfig by remember { mutableStateOf<VideoEnhancementConfig?>(null) }
    val activeEnhancementConfig = liveDragEnhancementConfig ?: if (settings.rememberVideoAdjustments) {
        settings.toVideoEnhancementConfig()
    } else {
        effectiveSessionEnhancement
    }
    val enhancementCapability = remember(isDrmProtected, state.isAudioOnlyMode) {
        VideoEnhancementEngine.detectCapability(
            isDrmProtected = isDrmProtected,
            isAudioOnly = state.isAudioOnlyMode
        )
    }

    // Independent Night Mode (Low Brightness Filter): smooth transitions for toggle/presets,
    // zero-latency instantaneous updates while dragging the horizontal intensity slider.
    val targetNightDimGain = if (!state.isAudioOnlyMode) {
        VideoEnhancementEngine.computeNightModeGain(
            enabled = activeEnhancementConfig.nightModeEnabled,
            intensity = activeEnhancementConfig.nightModeIntensity
        )
    } else {
        1.0f
    }
    val animatedNightDimGain by animateFloatAsState(
        targetValue = targetNightDimGain,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "videoEnhancementNightDimGain"
    )
    val effectiveNightDimGain = if (isVideoEnhancementImmersive) targetNightDimGain else animatedNightDimGain
    val effectiveNightDimAlpha = (1f - effectiveNightDimGain).coerceIn(0f, VideoEnhancementEngine.MAX_NIGHT_MODE_REDUCTION)

    val anySheetOpen = activeMenuTab != null ||
        showEqualizerSheet ||
        showGuideSheet ||
        showVideoEnhancementSheet ||
        showCustomizationSheet ||
        showQueueDrawer ||
        showChannelBrowser ||
        showLiveEpgOverlay ||
        showGestureSpeedHub ||
        showIptvZapperHub ||
        showCastPicker ||
        showCastQuickActions

    var walkthroughController by remember { mutableStateOf<WalkthroughSessionController?>(null) }
    var walkthroughSnapshot by remember { mutableStateOf<WalkthroughPlayerSnapshot?>(null) }
    var walkthroughUiTick by remember { mutableIntStateOf(0) }
    var launchedFromExternalCaller by remember { mutableStateOf(false) }
    val isWalkthroughActive = walkthroughController != null

    val targetBoundsMap = remember { mutableStateMapOf<WalkthroughTargetId, Rect>() }

    fun registerTargetBounds(targetId: WalkthroughTargetId, windowRect: Rect) {
        if (windowRect.width > 1f && windowRect.height > 1f) {
            targetBoundsMap[targetId] = windowRect
        }
    }

    fun clearTargetBounds(targetId: WalkthroughTargetId) {
        targetBoundsMap.remove(targetId)
    }

    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var screenshotMessage by remember { mutableStateOf<String?>(null) }
    var screenshotPreview by remember { mutableStateOf<Bitmap?>(null) }

    // Pinch-to-Zoom & Pan Transform State (uniform scaleX == scaleY preserves video aspect ratio)
    var videoContainerWidthPx by remember { mutableFloatStateOf(0f) }
    var videoContainerHeightPx by remember { mutableFloatStateOf(0f) }
    val liveZoomStateRef = remember { arrayOf(VideoZoomState.DEFAULT) }
    val zoomScaleAnim = remember { Animatable(VideoZoomState.MIN_ZOOM_SCALE) }
    val zoomOffsetXAnim = remember { Animatable(0f) }
    val zoomOffsetYAnim = remember { Animatable(0f) }
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }

    fun applySurfaceZoomTransform(
        pv: PlayerView?,
        scale: Float,
        offsetX: Float,
        offsetY: Float
    ) {
        val targetView = pv?.findViewById<View>(androidx.media3.ui.R.id.exo_content_frame)
            ?: pv?.videoSurfaceView
            ?: return
        targetView.scaleX = scale
        targetView.scaleY = scale
        targetView.translationX = offsetX
        targetView.translationY = offsetY
    }

    fun currentVisualZoomState(): VideoZoomState = liveZoomStateRef[0]

    fun applyZoomImmediate(next: VideoZoomState) {
        zoomAnimJob?.cancel()
        liveZoomStateRef[0] = next
        applySurfaceZoomTransform(playerViewRef, next.scale, next.offsetX, next.offsetY)
        zoomAnimJob = coroutineScope.launch {
            zoomScaleAnim.snapTo(next.scale)
            zoomOffsetXAnim.snapTo(next.offsetX)
            zoomOffsetYAnim.snapTo(next.offsetY)
        }
    }

    fun animateZoomTo(next: VideoZoomState) {
        val zoomSpring = spring<Float>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
        val start = liveZoomStateRef[0]
        zoomAnimJob?.cancel()
        zoomAnimJob = coroutineScope.launch {
            zoomScaleAnim.snapTo(start.scale)
            zoomOffsetXAnim.snapTo(start.offsetX)
            zoomOffsetYAnim.snapTo(start.offsetY)
            launch {
                zoomScaleAnim.animateTo(next.scale, zoomSpring) {
                    liveZoomStateRef[0] = liveZoomStateRef[0].copy(scale = value)
                }
            }
            launch {
                zoomOffsetXAnim.animateTo(next.offsetX, zoomSpring) {
                    liveZoomStateRef[0] = liveZoomStateRef[0].copy(offsetX = value)
                }
            }
            launch {
                zoomOffsetYAnim.animateTo(next.offsetY, zoomSpring) {
                    liveZoomStateRef[0] = liveZoomStateRef[0].copy(offsetY = value)
                }
            }
        }
    }

    fun closeAllPlayerSheets() {
        activeMenuTab = null
        showEqualizerSheet = false
        showGuideSheet = false
        showVideoEnhancementSheet = false
        isVideoEnhancementImmersive = false
        liveDragEnhancementConfig = null
        showCustomizationSheet = false
        showChannelBrowser = false
        showLiveEpgOverlay = false
        if (showCastPicker) {
            showCastPicker = false
            onCloseCastPicker()
        }
        showCastQuickActions = false
    }

    fun startWalkthrough(startFeatureId: String? = null, fromExternalCaller: Boolean = false) {
        if (walkthroughSnapshot == null) {
            walkthroughSnapshot = WalkthroughPlayerSnapshot(
                controlsVisible = controlsVisible,
                isLocked = state.isLocked,
                isNightMode = state.isNightMode,
                playbackSpeed = state.playbackSpeed,
                isTemporarySpeedActive = state.isTemporarySpeedActive,
                isTemporarySpeedLocked = state.isTemporarySpeedLocked,
                brightnessPercent = state.brightnessPercent,
                nightModeBrightness = state.nightModeBrightness,
                volumePercent = state.volumePercent,
                audioBoostPercent = state.audioBoostPercent,
                aspectRatio = state.aspectRatio,
                equalizerState = state.equalizer,
                zoomState = currentVisualZoomState()
            )
        }
        launchedFromExternalCaller = launchedFromExternalCaller || fromExternalCaller
        closeAllPlayerSheets()
        if (state.isLocked) {
            playerManager.setLocked(false)
        }
        controlsVisible = true
        resetAutoHideTimer()
        val auditCtx = FeatureAuditContext.from(
            context = context,
            playerState = playerManager.uiState.value,
            settings = settings,
            isInteractivePreview = playerManager.uiState.value.uri.isBlank(),
            castState = castState
        )
        val steps = PlayerFeatureRegistry.buildWalkthroughSteps(auditCtx)
        walkthroughController = WalkthroughSessionController(steps = steps, initialFeatureId = startFeatureId)
        walkthroughUiTick++
    }

    fun endWalkthroughAndRestore() {
        val snap = walkthroughSnapshot
        val shouldExitCaller = launchedFromExternalCaller
        walkthroughController = null
        walkthroughSnapshot = null
        launchedFromExternalCaller = false
        walkthroughUiTick++
        closeAllPlayerSheets()

        if (snap != null) {
            playerManager.setLocked(snap.isLocked)
            if (playerManager.uiState.value.isNightMode != snap.isNightMode) {
                playerManager.toggleNightMode()
            }
            if (snap.isNightMode) {
                playerManager.setBrightnessPercent(snap.nightModeBrightness)
            } else {
                playerManager.setBrightnessPercent(snap.brightnessPercent)
            }
            playerManager.setVolumePercent(snap.volumePercent)
            playerManager.setAudioBoostPercent(snap.audioBoostPercent)
            playerManager.setAspectRatio(snap.aspectRatio)
            playerManager.setTemporarySpeedLocked(snap.isTemporarySpeedLocked, state.temporarySpeedValue)
            playerManager.setPlaybackSpeed(snap.playbackSpeed)
            playerManager.restoreEqualizerState(snap.equalizerState)
            applyZoomImmediate(snap.zoomState)
            controlsVisible = snap.controlsVisible
        }
        resetAutoHideTimer()
        if (shouldExitCaller) {
            onWalkthroughExitToCaller()
        }
    }

    LaunchedEffect(externalWalkthroughToken) {
        if (externalWalkthroughToken != null) {
            startWalkthrough(
                startFeatureId = externalWalkthroughFeatureId,
                fromExternalCaller = true
            )
            onWalkthroughLaunched()
        }
    }

    BackHandler(
        enabled = isWalkthroughActive ||
            showEqualizerSheet ||
            showGuideSheet ||
            showVideoEnhancementSheet ||
            showCustomizationSheet ||
            showCastPicker ||
            showCastQuickActions
    ) {
        when {
            showCastQuickActions -> showCastQuickActions = false
            showCastPicker -> closeCastPickerSheet()
            showCustomizationSheet -> showCustomizationSheet = false
            showVideoEnhancementSheet -> showVideoEnhancementSheet = false
            showEqualizerSheet -> showEqualizerSheet = false
            showGuideSheet -> showGuideSheet = false
            isWalkthroughActive -> endWalkthroughAndRestore()
        }
    }

    fun resetZoomImmediate() {
        applyZoomImmediate(VideoZoomState.DEFAULT)
    }

    // Apply RenderNode transform directly on exo_content_frame so subtitles stay unscaled
    // and SurfaceView/DRM playback continues with zero frame drops or re-initialization.
    LaunchedEffect(
        playerViewRef,
        zoomScaleAnim.value,
        zoomOffsetXAnim.value,
        zoomOffsetYAnim.value
    ) {
        applySurfaceZoomTransform(
            pv = playerViewRef,
            scale = zoomScaleAnim.value,
            offsetX = zoomOffsetXAnim.value,
            offsetY = zoomOffsetYAnim.value
        )
    }

    // Apply preferred zoom mode when switching videos or updating preferred zoom setting
    LaunchedEffect(state.uri, settings.preferredZoomMode) {
        if (isInPiP || state.isAudioOnlyMode) {
            resetZoomImmediate()
        } else {
            val targetScale = when (settings.resolvedPreferredZoomMode()) {
                PreferredZoomMode.DEFAULT_1X -> VideoZoomState.MIN_ZOOM_SCALE
                PreferredZoomMode.ZOOM_115 -> 1.15f
                PreferredZoomMode.ZOOM_135 -> 1.35f
                PreferredZoomMode.REMEMBER_LAST -> settings.lastVideoZoomScale.coerceIn(
                    VideoZoomState.MIN_ZOOM_SCALE,
                    VideoZoomState.MAX_ZOOM_SCALE
                )
            }
            if (targetScale > VideoZoomState.ZOOM_ACTIVE_THRESHOLD) {
                applyZoomImmediate(VideoZoomState(scale = targetScale))
            } else {
                resetZoomImmediate()
            }
        }
    }

    // Apply GPU video enhancement & independent Night Mode whenever view, config, animated gain, DRM, or audio-only changes
    LaunchedEffect(playerViewRef, activeEnhancementConfig, effectiveNightDimGain, isDrmProtected, state.isAudioOnlyMode) {
        playerViewRef?.let { pv ->
            VideoEnhancementEngine.applyToPlayerView(
                playerView = pv,
                config = activeEnhancementConfig,
                isDrmProtected = isDrmProtected,
                isAudioOnly = state.isAudioOnlyMode,
                nightDimGainOverride = effectiveNightDimGain
            )
        }
    }

    // Reset zoom cleanly when entering PiP, switching to audio-only, or actively changing aspect ratio
    var lastObservedAspectRatio by remember { mutableStateOf(state.aspectRatio) }
    LaunchedEffect(isInPiP, state.isAudioOnlyMode, state.aspectRatio) {
        val aspectRatioChanged = state.aspectRatio != lastObservedAspectRatio
        lastObservedAspectRatio = state.aspectRatio
        if (isInPiP || state.isAudioOnlyMode || aspectRatioChanged) {
            resetZoomImmediate()
        }
    }

    // Re-clamp zoom offsets smoothly across portrait <-> landscape rotations and resolution shifts
    LaunchedEffect(
        videoContainerWidthPx,
        videoContainerHeightPx,
        state.videoWidthPx,
        state.videoHeightPx
    ) {
        val current = currentVisualZoomState()
        if (current.isZoomed && videoContainerWidthPx > 1f && videoContainerHeightPx > 1f) {
            val reclamped = VideoZoomMath.reclampForContainer(
                current = current,
                containerWidth = videoContainerWidthPx,
                containerHeight = videoContainerHeightPx,
                videoWidthPx = state.videoWidthPx,
                videoHeightPx = state.videoHeightPx,
                aspectRatioMode = state.aspectRatio
            )
            if (reclamped != current) {
                applyZoomImmediate(reclamped)
            }
        }
    }

    val triggerPiP = {
        controlsVisible = false
        closeAllPlayerSheets()
        showStatsOverlay = false
        onEnterPiP()
    }

    LaunchedEffect(isInPiP, suppressChromeForSystemPiP) {
        if (isInPiP || suppressChromeForSystemPiP) {
            controlsVisible = false
            closeAllPlayerSheets()
            showStatsOverlay = false
        }
    }

    var lastVideoContainerRect by remember { mutableStateOf<android.graphics.Rect?>(null) }
    val latestOnVideoBoundsChanged by androidx.compose.runtime.rememberUpdatedState(onVideoBoundsChanged)
    LaunchedEffect(state.videoWidthPx, state.videoHeightPx, state.aspectRatio, isInPiP, lastVideoContainerRect) {
        val rect = lastVideoContainerRect ?: return@LaunchedEffect
        val callback = latestOnVideoBoundsChanged ?: return@LaunchedEffect
        if (!isInPiP && !rect.isEmpty) {
            val shouldFit = state.aspectRatio == AspectRatioMode.BEST_FIT ||
                state.aspectRatio == AspectRatioMode.CENTER
            callback(
                com.prismplay.computeFittedVideoRectInWindow(
                    containerRect = rect,
                    videoWidthPx = state.videoWidthPx,
                    videoHeightPx = state.videoHeightPx,
                    fitContent = shouldFit
                )
            )
        }
    }

    LaunchedEffect(settings.subtitleFontSize) {
        if (state.subtitleFontSizeSp != settings.subtitleFontSize) {
            playerManager.setSubtitleFontSize(settings.subtitleFontSize)
        }
    }

    LaunchedEffect(screenshotMessage) {
        if (screenshotMessage != null) {
            delay(2400L)
            screenshotMessage = null
            screenshotPreview = null
        }
    }

    LaunchedEffect(state.nonFatalNotice) {
        if (state.nonFatalNotice != null) {
            delay(3600L)
            playerManager.clearNonFatalNotice()
        }
    }

    LaunchedEffect(isInPiP, state.isLocked, anySheetOpen, configuration.orientation) {
        if (isInPiP || state.isLocked || anySheetOpen) {
            isGestureInteracting = false
            isSeekBarScrubbing = false
        } else {
            // Rotating mid-drag cancels transient pointer state; clear flag so auto-hide resumes cleanly
            isGestureInteracting = false
        }
    }

    LaunchedEffect(
        controlsVisible,
        autoHideResetToken,
        effectiveIsPlaying,
        state.isLocked,
        settings.controlsTimeoutSec,
        anySheetOpen,
        isWalkthroughActive,
        isGestureInteracting,
        isSeekBarScrubbing
    ) {
        if (PlayerAutoHidePolicy.shouldScheduleAutoHide(
                controlsVisible = controlsVisible,
                isPlaying = effectiveIsPlaying,
                isLocked = state.isLocked,
                anySheetOpen = anySheetOpen,
                isWalkthroughActive = isWalkthroughActive,
                isGestureInteracting = isGestureInteracting,
                isSeekBarScrubbing = isSeekBarScrubbing
            )
        ) {
            val effectiveTimeoutMs = PlayerAutoHidePolicy.resolveTimeoutMs(
                controlsTimeoutSec = settings.controlsTimeoutSec,
                isLocked = state.isLocked
            )
            delay(effectiveTimeoutMs)
            controlsVisible = false
        }
    }

    DisposableEffect(effectiveIsPlaying, settings.keepScreenAwake) {
        val window = activity?.window
        if (effectiveIsPlaying && settings.keepScreenAwake) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Keep the Activity window extending behind top and side notches in every orientation so
    // player scrims and bottom sheets always cover the cutout seamlessly; videoUnderNotch is
    // enforced cleanly via cutoutContainerModifier on the video surface alone.
    DisposableEffect(Unit) {
        val window = activity?.window
        if (window != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        onDispose { }
    }

    // Apply Screen Rotation Lock without racing DefaultOrientationMode on mount
    // or clobbering an explicit manual rotateScreen() call that also unlocks rotation.
    var previousRotationLocked by remember { mutableStateOf<Boolean?>(null) }
    var skipNextUnlockReset by remember { mutableStateOf(false) }
    LaunchedEffect(state.isRotationLocked) {
        val prev = previousRotationLocked
        previousRotationLocked = state.isRotationLocked
        activity?.let { act ->
            val nextRequested = resolveRotationLockOrientation(
                previousLocked = prev,
                isLocked = state.isRotationLocked,
                skipUnlockReset = skipNextUnlockReset
            )
            skipNextUnlockReset = false
            if (nextRequested != null) {
                act.requestedOrientation = nextRequested
            }
        }
    }

    LaunchedEffect(Unit) {
        if (settings.defaultPlayerBrightness >= 0f) {
            val targetBrightness = settings.defaultPlayerBrightness.coerceIn(0.05f, 1f)
            playerManager.setBrightnessPercent(targetBrightness)
            activity?.window?.attributes = activity?.window?.attributes?.apply {
                screenBrightness = targetBrightness
            }
        } else {
            try {
                val sysRaw = Settings.System.getInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS,
                    128
                )
                playerManager.syncInitialSystemBrightnessIfUnset((sysRaw / 255f).coerceIn(0.01f, 1f))
            } catch (_: Throwable) {
            }
        }
        when (settings.resolvedDefaultOrientation()) {
            DefaultOrientationMode.PORTRAIT -> activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            DefaultOrientationMode.LANDSCAPE -> activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            DefaultOrientationMode.SENSOR_LANDSCAPE -> activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            DefaultOrientationMode.AUTO -> Unit
        }
        playerManager.syncSystemVolumeFromHardware()
    }

    var lastSystemBrightness by remember { mutableFloatStateOf(-1f) }
    var initializedBrightnessAnchor by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                playerManager.syncSystemVolumeFromHardware()
            }
        }
        try {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                observer
            )
        } catch (_: Throwable) {
        }
        onDispose {
            try {
                context.contentResolver.unregisterContentObserver(observer)
            } catch (_: Throwable) {
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.attributes = activity?.window?.attributes?.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }

    var preSleepWindowBrightness by remember { mutableFloatStateOf(-1f) }
    var isSleepBrightnessApplied by remember { mutableStateOf(false) }

    LaunchedEffect(state.brightnessPercent, state.isNightMode, state.sleepTimerDimFactor) {
        if (!initializedBrightnessAnchor) {
            initializedBrightnessAnchor = true
            lastSystemBrightness = state.brightnessPercent
        }
        val dimFactor = state.sleepTimerDimFactor.coerceIn(0f, 1f)
        if (dimFactor > 0.01f) {
            if (!isSleepBrightnessApplied) {
                val currentWin = activity?.window?.attributes?.screenBrightness ?: -1f
                preSleepWindowBrightness = if (currentWin > 0f) currentWin else state.brightnessPercent.coerceIn(0.01f, 1f)
                isSleepBrightnessApplied = true
            }
            val baseBrightness = preSleepWindowBrightness.takeIf { it > 0f } ?: state.brightnessPercent.coerceIn(0.05f, 1f)
            val dimmedBrightness = (baseBrightness * (1f - dimFactor)).coerceIn(0.01f, 1f)
            activity?.window?.attributes = activity?.window?.attributes?.apply {
                screenBrightness = dimmedBrightness
            }
        } else if (isSleepBrightnessApplied) {
            isSleepBrightnessApplied = false
            val restoreBrightness = if (!state.isNightMode) {
                state.brightnessPercent.coerceIn(0.01f, 1f)
            } else {
                preSleepWindowBrightness.takeIf { it > 0f } ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            lastSystemBrightness = state.brightnessPercent
            activity?.window?.attributes = activity?.window?.attributes?.apply {
                screenBrightness = restoreBrightness
            }
        } else if (!state.isNightMode && state.brightnessPercent != lastSystemBrightness) {
            lastSystemBrightness = state.brightnessPercent
            activity?.window?.attributes = activity?.window?.attributes?.apply {
                screenBrightness = state.brightnessPercent.coerceIn(0.01f, 1f)
            }
        }
    }

    fun rotateScreen() {
        val wasLocked = state.isRotationLocked
        val nextOrientation = if (isLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        if (wasLocked) {
            skipNextUnlockReset = true
            playerManager.setRotationLocked(false)
        }
        activity?.requestedOrientation = nextOrientation
        resetAutoHideTimer()
    }

    fun copyCurrentUrlToClipboard() {
        val currentUrl = state.uri.trim()
        if (currentUrl.isBlank()) {
            screenshotPreview = null
            screenshotMessage = "No active media link to copy"
            return
        }
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("PrismPlay URL", currentUrl))
            screenshotPreview = null
            screenshotMessage = "Link copied to clipboard"
        } catch (_: Throwable) {
            screenshotPreview = null
            screenshotMessage = "Could not copy link"
        }
    }

    fun captureAndSaveScreenshot() {
        val pv = playerViewRef
        coroutineScope.launch {
            val captured = captureVideoFrame(context, pv, state.uri, state.currentPositionMs)
            if (captured != null) {
                val savedOk = saveBitmapToGallery(context, captured)
                if (savedOk) {
                    screenshotPreview = captured
                    screenshotMessage = "Screenshot saved to Pictures/PrismPlay"
                } else {
                    screenshotPreview = null
                    screenshotMessage = "Could not save screenshot to storage"
                }
            } else {
                screenshotPreview = null
                screenshotMessage = "No active video frame to capture"
            }
        }
    }

    val cutoutContainerModifier = if (settings.videoUnderNotch || isInPiP) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxSize()
            .displayCutoutPadding()
    }

    var rootTopLeftInWindow by remember { mutableStateOf(Offset.Zero) }
    var returnToVideoSlotInWindow by remember { mutableStateOf<Offset?>(null) }
    var returnToVideoButtonSize by remember { mutableStateOf(IntSize.Zero) }
    var quickControlsSlotInWindow by remember { mutableStateOf<Offset?>(null) }
    var quickControlsSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PlayerPalette.background)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val pos = coords.positionInWindow()
                    if ((pos - rootTopLeftInWindow).getDistanceSquared() > 0.25f) {
                        rootTopLeftInWindow = pos
                    }
                }
            }
            .testTag("player_screen_root")
    ) {
        // VIDEO SURFACE CONTAINER (with Aspect Ratio, Pinch-to-Zoom clipping & Notch Display handling)
        BoxWithConstraints(
            modifier = cutoutContainerModifier
                .clipToBounds()
                .onSizeChanged { size ->
                    videoContainerWidthPx = size.width.toFloat()
                    videoContainerHeightPx = size.height.toFloat()
                },
            contentAlignment = Alignment.Center
        ) {
            val density = LocalDensity.current
            val videoSurfaceModifier = when (state.aspectRatio) {
                AspectRatioMode.BEST_FIT,
                AspectRatioMode.FIT_SCREEN,
                AspectRatioMode.FILL -> Modifier.fillMaxSize()
                AspectRatioMode.RATIO_16_9 -> Modifier.aspectRatio(16f / 9f)
                AspectRatioMode.RATIO_4_3 -> Modifier.aspectRatio(4f / 3f)
                AspectRatioMode.CENTER -> {
                    val wDp = if (state.videoWidthPx > 0) {
                        with(density) { state.videoWidthPx.toDp() }.coerceAtMost(maxWidth)
                    } else {
                        maxWidth * 0.72f
                    }
                    val hDp = if (state.videoHeightPx > 0) {
                        with(density) { state.videoHeightPx.toDp() }.coerceAtMost(maxHeight)
                    } else {
                        maxHeight * 0.72f
                    }
                    Modifier.size(width = wDp, height = hDp)
                }
            }

            key(isDrmProtected) {
                AndroidView(
                    factory = { ctx ->
                        val createdView = if (!isDrmProtected) {
                            runCatching {
                                LayoutInflater.from(ctx).inflate(
                                    com.prismplay.R.layout.prism_texture_player_view,
                                    null,
                                    false
                                ) as? PlayerView
                            }.getOrNull() ?: PlayerView(ctx)
                        } else {
                            PlayerView(ctx)
                        }
                        createdView.apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            clipChildren = true
                            clipToPadding = true
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                            player = playerManager.player

                            configurePlayerViewSubtitles(
                                subtitleView = subtitleView,
                                isInPiP = isInPiP,
                                hasBitmapOnlyCues = state.hasBitmapSubtitleCues && state.currentSubtitleText.isBlank(),
                                pipStyle = settings.toPipSubtitleStyle(),
                                context = ctx,
                                useComposeOverlayInPiP = state.currentSubtitleText.isNotBlank()
                            )
                            VideoEnhancementEngine.applyToPlayerView(
                                playerView = this,
                                config = activeEnhancementConfig,
                                isDrmProtected = isDrmProtected,
                                isAudioOnly = state.isAudioOnlyMode,
                                nightDimGainOverride = effectiveNightDimGain
                            )
                            playerViewRef = this
                        }
                    },
                    update = { playerView ->
                        playerViewRef = playerView
                        if (playerView.player != playerManager.player) {
                            playerView.player = playerManager.player
                        }
                        playerView.resizeMode = when (state.aspectRatio) {
                            AspectRatioMode.BEST_FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            AspectRatioMode.FIT_SCREEN -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            AspectRatioMode.RATIO_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            AspectRatioMode.RATIO_4_3 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            AspectRatioMode.CENTER -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        configurePlayerViewSubtitles(
                            subtitleView = playerView.subtitleView,
                            isInPiP = isInPiP,
                            hasBitmapOnlyCues = state.hasBitmapSubtitleCues && state.currentSubtitleText.isBlank(),
                            pipStyle = settings.toPipSubtitleStyle(),
                            context = playerView.context,
                            useComposeOverlayInPiP = state.currentSubtitleText.isNotBlank()
                        )
                        VideoEnhancementEngine.applyToPlayerView(
                            playerView = playerView,
                            config = activeEnhancementConfig,
                            isDrmProtected = isDrmProtected,
                            isAudioOnly = state.isAudioOnlyMode,
                            nightDimGainOverride = effectiveNightDimGain
                        )
                    },
                    modifier = videoSurfaceModifier.onGloballyPositioned { coords ->
                        if (!isInPiP && onVideoBoundsChanged != null) {
                            val b = coords.boundsInWindow()
                            if (b.width > 0f && b.height > 0f) {
                                val containerRect = android.graphics.Rect(
                                    b.left.roundToInt(),
                                    b.top.roundToInt(),
                                    b.right.roundToInt(),
                                    b.bottom.roundToInt()
                                )
                                val shouldFit = state.aspectRatio == AspectRatioMode.BEST_FIT ||
                                    state.aspectRatio == AspectRatioMode.CENTER
                                lastVideoContainerRect = containerRect
                                onVideoBoundsChanged(
                                    com.prismplay.computeFittedVideoRectInWindow(
                                        containerRect = containerRect,
                                        videoWidthPx = state.videoWidthPx,
                                        videoHeightPx = state.videoHeightPx,
                                        fitContent = shouldFit
                                    )
                                )
                            }
                        }
                    }
                )
            }

            // DRM secure SurfaceView fallback for independent Night Mode low-brightness filter
            // (Non-DRM TextureView playback applies this directly in the GPU AGSL/ColorMatrix pipeline.)
            if (isDrmProtected && !state.isAudioOnlyMode && effectiveNightDimAlpha > 0.001f) {
                Box(
                    modifier = videoSurfaceModifier
                        .background(Color.Black.copy(alpha = effectiveNightDimAlpha))
                        .testTag("video_night_mode_drm_dim_overlay")
                )
            }

            // NIGHT MODE: Dynamic software video dimming independent of system brightness (video surface only)
            val targetNightDim = if (state.isNightMode && !state.isAudioOnlyMode) {
                (1f - state.nightModeBrightness).coerceIn(0.12f, 0.88f)
            } else {
                0f
            }
            val nightDimAlpha by animateFloatAsState(
                targetValue = targetNightDim,
                animationSpec = tween(durationMillis = 120),
                label = "nightModeVideoDim"
            )
            if (nightDimAlpha > 0.001f) {
                Box(
                    modifier = videoSurfaceModifier
                        .background(Color.Black.copy(alpha = nightDimAlpha))
                        .background(Color(0xFFFF8F24).copy(alpha = (nightDimAlpha * 0.12f).coerceIn(0f, 0.09f)))
                )
            }
        }

        // SLEEP TIMER DIMMING: Soft window-scoped overlay fade during final 30s and after expiration
        val sleepDimAlpha by animateFloatAsState(
            targetValue = state.sleepTimerDimFactor.coerceIn(0f, 0.82f),
            animationSpec = tween(durationMillis = 350),
            label = "sleepTimerScreenDim"
        )
        if (sleepDimAlpha > 0.01f && !isInPiP) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = sleepDimAlpha))
                    .testTag("player_sleep_timer_dim_overlay")
            )
        }

        // PLAY AS AUDIO (AUDIO-ONLY) VISUALIZER SURFACE
        val showReturnToVideoAction = state.isAudioOnlyMode &&
            state.hasVideoTrack &&
            !isInPiP &&
            !state.isLocked &&
            state.errorMessage == null &&
            !castState.hasCastError &&
            !anySheetOpen &&
            !isVideoEnhancementImmersive &&
            !isWalkthroughActive

        val showAudioQuickControls = state.isAudioOnlyMode &&
            !isInPiP &&
            !state.isLocked &&
            state.errorMessage == null &&
            !castState.hasCastError &&
            !anySheetOpen &&
            !isVideoEnhancementImmersive &&
            !isWalkthroughActive &&
            !isIptvLiveActive

        if (state.isAudioOnlyMode) {
            AudioOnlyPlayerBackdrop(
                title = state.title,
                isPlaying = state.isPlaying,
                audioFormat = state.stats.audioFormat,
                hasVideoTrack = state.hasVideoTrack,
                controlsVisible = controlsVisible && !isVideoEnhancementImmersive,
                isLocked = state.isLocked,
                isIptvLiveSession = isIptvLiveActive,
                reserveReturnToVideoSlot = state.hasVideoTrack && !isInPiP && !state.isLocked,
                returnToVideoButtonSize = returnToVideoButtonSize,
                onReturnToVideoSlotPositioned = { pos ->
                    val current = returnToVideoSlotInWindow
                    val changed = when {
                        pos == null && current != null -> true
                        pos != null && current == null -> true
                        pos != null && current != null -> (pos - current).getDistanceSquared() > 0.25f
                        else -> false
                    }
                    if (changed) {
                        returnToVideoSlotInWindow = pos
                    }
                },
                reserveQuickControlsSlot = showAudioQuickControls,
                quickControlsSize = quickControlsSize,
                onQuickControlsSlotPositioned = { pos ->
                    val current = quickControlsSlotInWindow
                    val changed = when {
                        pos == null && current != null -> true
                        pos != null && current == null -> true
                        pos != null && current != null -> (pos - current).getDistanceSquared() > 0.25f
                        else -> false
                    }
                    if (changed) {
                        quickControlsSlotInWindow = pos
                    }
                }
            )
        }

        if (!isInPiP) {
            PlayerGestureOverlay(
                isLocked = state.isLocked,
                isPlaying = effectiveIsPlaying,
                currentPositionMs = if (isRemoteCasting) castState.positionMs else state.currentPositionMs,
                durationMs = if (isRemoteCasting) {
                    castState.durationMs.takeIf { it > 0L } ?: state.durationMs
                } else {
                    state.durationMs
                },
                isTemporarySpeedActive = state.isTemporarySpeedActive,
                isTemporarySpeedLocked = state.isTemporarySpeedLocked,
                temporarySpeedValue = state.temporarySpeedValue,
                volumePercent = if (isRemoteCasting && castState.supportsRemoteVolume) {
                    castState.volumePercent
                } else if (state.audioBoostPercent > 100) {
                    1f + ((state.audioBoostPercent - 100) / 100f)
                } else {
                    state.volumePercent
                },
                brightnessPercent = if (state.isNightMode) state.nightModeBrightness else state.brightnessPercent,
                seekStepSec = settings.seekDurationSec,
                enableBrightnessGesture = settings.gestureBrightness,
                enableVolumeGesture = settings.gestureVolume && !castState.hasCastError && (!isRemoteCasting || castState.supportsRemoteVolume),
                enableSeekGesture = settings.gestureSeek && !castState.hasCastError && (!isRemoteCasting || castState.supportsSeek),
                enableZoomGesture = settings.gesturePinchZoom && !state.isAudioOnlyMode && !isInPiP && !castState.isCastingActive && !castState.hasCastError,
                zoomScale = zoomScaleAnim.value,
                controlsVisible = controlsVisible && !isVideoEnhancementImmersive,
                controlsTimeoutSec = settings.controlsTimeoutSec,
                isNightMode = state.isNightMode,
                isAudioOnlyMode = state.isAudioOnlyMode,
                onToggleControls = {
                    controlsVisible = !controlsVisible
                    resetAutoHideTimer()
                },
                onDoubleTapSeek = { delta ->
                    if (isRemoteCasting) onCastSeekBy(delta) else playerManager.seekBy(delta)
                    resetAutoHideTimer()
                },
                onDoubleTapPlayPause = {
                    if (isRemoteCasting) onCastPlayPause() else playerManager.togglePlayPause()
                    resetAutoHideTimer()
                },
                onTemporarySpeed = { active ->
                    playerManager.setTemporarySpeedActive(active, state.temporarySpeedValue)
                },
                onLockTemporarySpeed = { locked ->
                    playerManager.setTemporarySpeedLocked(locked, state.temporarySpeedValue)
                },
                onAdjustBrightness = { newBrightness ->
                    playerManager.setBrightnessPercent(newBrightness)
                },
                onAdjustVolume = { newVolume ->
                    if (isRemoteCasting && castState.supportsRemoteVolume) {
                        onCastVolumeChange(newVolume.coerceIn(0f, 1f))
                    } else {
                        playerManager.setVolumePercent(newVolume)
                    }
                },
                onSeekConfirm = { targetMs ->
                    if (isRemoteCasting) onCastSeekTo(targetMs) else playerManager.seekTo(targetMs)
                    resetAutoHideTimer()
                },
                onPinchZoom = { scaleFactor, focusX, focusY, panDx, panDy ->
                    if (videoContainerWidthPx > 1f && videoContainerHeightPx > 1f) {
                        val next = VideoZoomMath.applyPinchZoom(
                            current = currentVisualZoomState(),
                            scaleFactor = scaleFactor,
                            focusX = focusX,
                            focusY = focusY,
                            panDx = panDx,
                            panDy = panDy,
                            containerWidth = videoContainerWidthPx,
                            containerHeight = videoContainerHeightPx,
                            videoWidthPx = state.videoWidthPx,
                            videoHeightPx = state.videoHeightPx,
                            aspectRatioMode = state.aspectRatio
                        )
                        applyZoomImmediate(next)
                    }
                },
                onPinchEnd = {
                    val current = currentVisualZoomState()
                    val finalized = VideoZoomMath.finalizeAfterPinch(current)
                    if (finalized != current) {
                        animateZoomTo(finalized)
                    }
                    onUpdateLastZoomScale(finalized.scale)
                    resetAutoHideTimer()
                },
                onPanZoom = { panDx, panDy ->
                    if (videoContainerWidthPx > 1f && videoContainerHeightPx > 1f) {
                        val next = VideoZoomMath.applyPan(
                            current = currentVisualZoomState(),
                            panDx = panDx,
                            panDy = panDy,
                            containerWidth = videoContainerWidthPx,
                            containerHeight = videoContainerHeightPx,
                            videoWidthPx = state.videoWidthPx,
                            videoHeightPx = state.videoHeightPx,
                            aspectRatioMode = state.aspectRatio
                        )
                        applyZoomImmediate(next)
                    }
                },
                onDoubleTapZoomToggle = { tapX, tapY ->
                    if (videoContainerWidthPx > 1f && videoContainerHeightPx > 1f) {
                        val next = VideoZoomMath.toggleDoubleTapZoom(
                            current = currentVisualZoomState(),
                            tapX = tapX,
                            tapY = tapY,
                            containerWidth = videoContainerWidthPx,
                            containerHeight = videoContainerHeightPx,
                            videoWidthPx = state.videoWidthPx,
                            videoHeightPx = state.videoHeightPx,
                            aspectRatioMode = state.aspectRatio
                        )
                        animateZoomTo(next)
                        onUpdateLastZoomScale(next.scale)
                        resetAutoHideTimer()
                    }
                },
                onResetZoom = {
                    animateZoomTo(VideoZoomState.DEFAULT)
                    onUpdateLastZoomScale(VideoZoomState.MIN_ZOOM_SCALE)
                    resetAutoHideTimer()
                },
                onGestureInteraction = {
                    if (PlayerAutoHidePolicy.shouldBumpTokenOnGestureInteraction(
                            controlsVisible = controlsVisible,
                            isGestureInteracting = isGestureInteracting
                        )
                    ) {
                        resetAutoHideTimer()
                    }
                },
                onGestureActiveChange = { active ->
                    val wasActive = isGestureInteracting
                    isGestureInteracting = active
                    if (PlayerAutoHidePolicy.shouldBumpTokenOnActiveStateChange(
                            wasActive = wasActive,
                            isActive = active,
                            controlsVisible = controlsVisible
                        )
                    ) {
                        resetAutoHideTimer()
                    }
                },
                gestureSensitivity = settings.gestureSensitivity,
                allowLockedFastSpeed = settings.isLockedControlAllowed(LockedAllowedControl.FAST_SPEED),
                doubleTapLeftAction = if (settings.gestureDoubleTap) settings.resolvedGestureAction(GestureSlot.DOUBLE_TAP_LEFT) else GestureAction.NONE,
                doubleTapCenterAction = if (settings.gestureDoubleTap) settings.resolvedGestureAction(GestureSlot.DOUBLE_TAP_CENTER) else GestureAction.NONE,
                doubleTapRightAction = if (settings.gestureDoubleTap) settings.resolvedGestureAction(GestureSlot.DOUBLE_TAP_RIGHT) else GestureAction.NONE,
                verticalLeftAction = settings.resolvedGestureAction(GestureSlot.VERTICAL_SWIPE_LEFT),
                verticalRightAction = settings.resolvedGestureAction(GestureSlot.VERTICAL_SWIPE_RIGHT),
                longPressAction = if (settings.gestureLongPress) settings.resolvedGestureAction(GestureSlot.LONG_PRESS) else GestureAction.NONE,
                showSideBrightnessPill = settings.isHudControlVisible(HudControlId.SIDE_BRIGHTNESS),
                showSideVolumePill = settings.isHudControlVisible(HudControlId.SIDE_VOLUME),
                onToggleMute = {
                    playerManager.toggleMute()
                    resetAutoHideTimer()
                },
                onToggleLock = {
                    playerManager.setLocked(!state.isLocked)
                    controlsVisible = true
                    resetAutoHideTimer()
                },
                isIptvLiveSession = isIptvLiveActive,
                enableIptvChannelSwipe = com.prismplay.iptv.IptvZapperLogic.shouldEnableChannelSwipe(
                    isIptvLiveSession = isIptvLiveActive,
                    swipeEnabled = settings.iptvSwipeChannelSwitch,
                    isLocked = state.isLocked,
                    anySheetOpen = anySheetOpen,
                    isZoomed = zoomScaleAnim.value > VideoZoomState.ZOOM_ACTIVE_THRESHOLD
                ),
                iptvHasNextChannel = iptvSessionState.hasNextChannel,
                iptvHasPreviousChannel = iptvSessionState.hasPreviousChannel,
                iptvNextChannelLabel = iptvSessionState.nextChannel?.let { ch ->
                    val nextNum = com.prismplay.iptv.IptvZapperLogic.resolveChannelNumber(ch, iptvSessionState.currentIndex + 1)
                    "#$nextNum ${ch.name}"
                },
                iptvPreviousChannelLabel = iptvSessionState.previousChannel?.let { ch ->
                    val prevNum = com.prismplay.iptv.IptvZapperLogic.resolveChannelNumber(ch, iptvSessionState.currentIndex - 1)
                    "#$prevNum ${ch.name}"
                },
                onIptvChannelUp = {
                    onIptvChannelUp("gesture_swipe")
                    resetAutoHideTimer()
                },
                onIptvChannelDown = {
                    onIptvChannelDown("gesture_swipe")
                    resetAutoHideTimer()
                },
                activeWalkthroughTargetId = walkthroughController?.takeIf { !anySheetOpen && !it.isCompleted }?.currentFeature?.targetId,
                activeWalkthroughFeatureId = walkthroughController?.takeIf { !anySheetOpen && !it.isCompleted }?.currentFeature?.id,
                onRegisterTargetBounds = { id, rect -> registerTargetBounds(id, rect) },
                onClearTargetBounds = { id -> clearTargetBounds(id) }
            )

            // UNIFIED SUBTITLES (Portrait & Fullscreen Landscape, plus independent PiP style when in PiP)
            if (state.currentSubtitleText.isNotBlank()) {
                if (isInPiP) {
                    PipSubtitleOverlayHost(
                        text = state.currentSubtitleText,
                        styledText = state.currentSubtitleStyledText,
                        pipStyle = settings.toPipSubtitleStyle()
                    )
                } else {
                    PlayerSubtitleOverlay(
                        text = state.currentSubtitleText,
                        styledText = state.currentSubtitleStyledText,
                        fontSizeSp = settings.subtitleFontSize,
                        textColorHex = settings.subtitleTextColor,
                        backgroundColorHex = settings.subtitleBackgroundColor,
                        edgeType = settings.subtitleEdgeType,
                        position = settings.subtitlePosition,
                        subtitleFontId = settings.subtitleFont,
                        fontWeightOverride = settings.effectiveMainSubtitleFontWeight(),
                        backgroundOpacityPercent = settings.effectiveMainBackgroundOpacityPercent(),
                        controlsVisible = controlsVisible,
                        isLandscape = isLandscape,
                        modifier = Modifier
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                    )
                }
            }

            if (isInPiP) {
                PipPlaybackProgressIndicator(
                    positionMs = state.currentPositionMs,
                    durationMs = state.durationMs,
                    isLiveStream = state.isLiveStream,
                    isPlaying = state.isPlaying,
                    isBuffering = state.isBuffering,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                )
            }

            com.prismplay.cast.ActiveCastSurfaceOverlay(
                castState = castState,
                controlsVisible = controlsVisible && !isVideoEnhancementImmersive,
                isLocked = state.isLocked,
                onOpenDevicePicker = { openCastPickerSheet() },
                onDisconnect = {
                    onDisconnectCast()
                    resetAutoHideTimer()
                },
                onDismissError = {
                    onClearCastError()
                    resetAutoHideTimer()
                },
                onResumeLocal = {
                    onResumeLocalFromCastError()
                    resetAutoHideTimer()
                },
                onOpenQuickActions = {
                    showCastQuickActions = true
                    resetAutoHideTimer()
                }
            )

            // Single standalone buffering indicator shown ONLY when center transport controls are hidden/locked
            val controlsShowingCenterTransport = controlsVisible && !state.isLocked && !isInPiP
            val showStandaloneBuffering = state.uri.isNotBlank() &&
                !castState.isCastingActive &&
                !state.isAudioOnlyMode &&
                state.errorMessage == null &&
                !controlsShowingCenterTransport &&
                (state.isBuffering || (state.videoWidthPx == 0 && state.isPlaying))

            AnimatedVisibility(
                visible = showStandaloneBuffering,
                enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .testTag("player_standalone_buffering_indicator")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isInPiP) {
                        androidx.compose.material3.CircularProgressIndicator(
                            color = PlayerPalette.accent,
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = PlayerPalette.overlayPill,
                            border = BorderStroke(1.dp, PlayerPalette.borderStrong)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    color = PlayerPalette.accent,
                                    modifier = Modifier.size(34.dp),
                                    strokeWidth = 3.dp
                                )
                                Text(
                                    text = if (state.isBuffering) "Buffering…" else "Loading…",
                                    color = PlayerPalette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = PlusJakartaFontFamily,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            PlayerControlsOverlay(
                visible = controlsVisible && !isVideoEnhancementImmersive && !suppressChromeForSystemPiP,
                state = state,
                isLandscape = isLandscape,
                seekStepSec = settings.seekDurationSec,
                playerManager = playerManager,
                enableScrubThumbnails = settings.enableScrubThumbnails,
                onBack = {
                    if (isWalkthroughActive) {
                        endWalkthroughAndRestore()
                    } else {
                        onBack()
                    }
                },
                onPlayPause = {
                    playerManager.togglePlayPause()
                    resetAutoHideTimer()
                },
                onSeekTo = { pos ->
                    playerManager.seekTo(pos)
                    resetAutoHideTimer()
                },
                onSeekBy = { delta ->
                    playerManager.seekBy(delta)
                    resetAutoHideTimer()
                },
                onToggleLock = {
                    val lockingNow = !state.isLocked
                    playerManager.setLocked(lockingNow)
                    controlsVisible = true
                    resetAutoHideTimer()
                },
                onToggleLockedFastSpeed = {
                    val fastTarget = state.temporarySpeedValue.coerceAtLeast(1.5f)
                    if (state.isTemporarySpeedActive || state.isTemporarySpeedLocked) {
                        playerManager.setTemporarySpeedLocked(false, fastTarget)
                    } else if (state.playbackSpeed >= fastTarget - 0.01f) {
                        playerManager.setPlaybackSpeed(1.0f)
                    } else {
                        playerManager.setTemporarySpeedLocked(true, fastTarget)
                    }
                    resetAutoHideTimer()
                },
                onToggleOrientation = { rotateScreen() },
                onToggleRotationLock = {
                    playerManager.toggleRotationLocked()
                    resetAutoHideTimer()
                },
                onToggleNightMode = {
                    playerManager.toggleNightMode()
                    resetAutoHideTimer()
                },
                onOpenAudioSheet = { openMenuTab(PlayerMenuTab.AUDIO) },
                onOpenEqualizerSheet = { showEqualizerSheet = true },
                onOpenSubtitleSheet = { openMenuTab(PlayerMenuTab.SUBTITLES) },
                onOpenQualitySheet = { openMenuTab(PlayerMenuTab.VIDEO, VideoMenuSection.QUALITY) },
                onOpenSpeedSheet = { openMenuTab(PlayerMenuTab.VIDEO, VideoMenuSection.SPEED) },
                onOpenDisplaySheet = { openMenuTab(PlayerMenuTab.VIDEO, VideoMenuSection.DISPLAY) },
                onOpenToolsSheet = { openMenuTab(PlayerMenuTab.TOOLS) },
                onOpenOptionsSheet = { openMenuTab(PlayerMenuTab.TOOLS) },
                onOpenGuideSheet = { showGuideSheet = true },
                onEnterPiP = triggerPiP,
                onUserInteraction = { resetAutoHideTimer() },
                onScrubbingChange = { scrubbing ->
                    val wasScrubbing = isSeekBarScrubbing
                    isSeekBarScrubbing = scrubbing
                    if (PlayerAutoHidePolicy.shouldBumpTokenOnActiveStateChange(
                            wasActive = wasScrubbing,
                            isActive = scrubbing,
                            controlsVisible = controlsVisible
                        )
                    ) {
                        resetAutoHideTimer()
                    }
                },
                onSeekToLiveEdge = {
                    playerManager.seekToLiveEdge()
                    resetAutoHideTimer()
                },
                lockUnlockMode = settings.resolvedLockUnlockMode(),
                lockRequireConfirmation = settings.lockRequireConfirmation,
                lockAllowedControls = settings.lockAllowedControls,
                onAdjustLockedVolume = { delta ->
                    val currentVol = if (state.audioBoostPercent > 100) {
                        1f + ((state.audioBoostPercent - 100) / 100f)
                    } else {
                        state.volumePercent
                    }
                    playerManager.setVolumePercent((currentVol + delta).coerceIn(0f, 2f))
                    resetAutoHideTimer()
                },
                isStatsOverlayVisible = showStatsOverlay,
                onToggleStatsOverlay = {
                    showStatsOverlay = !showStatsOverlay
                    resetAutoHideTimer()
                },
                isVideoEnhancementActive = !activeEnhancementConfig.isNeutral(),
                onOpenVideoEnhancementSheet = {
                    showVideoEnhancementSheet = true
                    resetAutoHideTimer()
                },
                hudDockOrder = settings.hudDockOrder,
                hudHiddenControls = settings.hudHiddenControls,
                hudVisibleOptionalDockControls = settings.hudVisibleOptionalDockControls,
                hasPrevious = !isStandaloneStream && PlaybackQueueLogic.resolvePreviousAction(
                    state = queueState,
                    currentPositionMs = state.currentPositionMs
                ) != PreviousButtonAction.DISABLED,
                hasNext = !isStandaloneStream && queueState.hasNext,
                queueCount = if (isStandaloneStream) 0 else queueState.items.size,
                onPrevious = {
                    onPreviousInQueue()
                    resetAutoHideTimer()
                },
                onNext = {
                    onNextInQueue()
                    resetAutoHideTimer()
                },
                onOpenQueueDrawer = {
                    if (isIptvLiveActive) {
                        showChannelBrowser = true
                    } else if (!isStandaloneStream) {
                        showQueueDrawer = true
                    }
                    resetAutoHideTimer()
                },
                iptvSessionState = iptvSessionState,
                iptvNowProgramTitle = activeIptvEpg.nowNext.current?.title,
                iptvNextProgramTitle = activeIptvEpg.nowNext.next?.title,
                onIptvChannelUp = {
                    onIptvChannelUp("zapper_up")
                    resetAutoHideTimer()
                },
                onIptvChannelDown = {
                    onIptvChannelDown("zapper_down")
                    resetAutoHideTimer()
                },
                onOpenChannelBrowser = {
                    showChannelInfoOverlay = false
                    showChannelBrowser = true
                    resetAutoHideTimer()
                },
                onOpenLiveEpgOverlay = {
                    showChannelInfoOverlay = false
                    showLiveEpgOverlay = true
                    resetAutoHideTimer()
                },
                onRegisterTargetBounds = { id, rect -> registerTargetBounds(id, rect) },
                onClearTargetBounds = { id -> clearTargetBounds(id) },
                hideCenterTransportForWalkthrough = walkthroughController
                    ?.takeIf { !anySheetOpen && !it.isCompleted }
                    ?.currentFeature
                    ?.targetId == WalkthroughTargetId.CENTER_GESTURE_ZONE,
                castState = castState,
                onOpenCastPicker = { openCastPickerSheet() },
                onCastPlayPause = {
                    onCastPlayPause()
                    resetAutoHideTimer()
                },
                onCastSeekTo = { posMs ->
                    onCastSeekTo(posMs)
                    resetAutoHideTimer()
                },
                onCastSeekBy = { deltaMs ->
                    onCastSeekBy(deltaMs)
                    resetAutoHideTimer()
                }
            )

            // Interactive "Return to Video" layer positioned above gesture & HUD overlays
            // so taps convert back from audio-only to video reliably whether controls are shown or hidden.
            AudioOnlyReturnToVideoOverlay(
                visible = showReturnToVideoAction,
                rootTopLeftInWindow = rootTopLeftInWindow,
                slotTopLeftInWindow = returnToVideoSlotInWindow,
                onMeasuredSize = { size ->
                    if (size != returnToVideoButtonSize) {
                        returnToVideoButtonSize = size
                    }
                },
                onSwitchToVideo = {
                    playerManager.setAudioOnlyMode(false)
                    resetAutoHideTimer()
                }
            )

            AudioOnlyQuickControlsOverlay(
                visible = showAudioQuickControls,
                rootTopLeftInWindow = rootTopLeftInWindow,
                slotTopLeftInWindow = quickControlsSlotInWindow,
                playbackSpeed = state.playbackSpeed,
                sleepTimerRemainingSec = state.sleepTimerRemainingSec,
                sleepTimerMode = state.sleepTimerMode,
                repeatOption = state.repeatOption,
                onMeasuredSize = { size ->
                    if (size != quickControlsSize) {
                        quickControlsSize = size
                    }
                },
                onCycleSpeed = {
                    playerManager.setPlaybackSpeed(nextQuickAudioSpeed(state.playbackSpeed))
                    resetAutoHideTimer()
                },
                onCycleSleepTimer = {
                    when (state.sleepTimerMode) {
                        SleepTimerMode.END_OF_TRACK -> playerManager.cancelSleepTimer()
                        SleepTimerMode.COUNTDOWN -> {
                            val nextMins = nextQuickSleepMinutes(state.sleepTimerRemainingSec)
                            if (nextMins == 0 && !state.isLiveStream) {
                                playerManager.setSleepTimerEndOfTrack()
                            } else {
                                playerManager.setSleepTimer(nextMins)
                            }
                        }
                        SleepTimerMode.OFF -> playerManager.setSleepTimer(15)
                    }
                    resetAutoHideTimer()
                },
                onCycleRepeat = {
                    playerManager.setRepeatOption(nextQuickRepeatOption(state.repeatOption))
                    resetAutoHideTimer()
                },
                onMinimizeToMiniBar = {
                    onMinimizeToMiniAudio()
                },
                onOpenQueueHub = {
                    onOpenBackgroundQueueHub()
                    resetAutoHideTimer()
                },
                audioDetails = AudioTrackQuickDetails(
                    audioFormat = state.stats.audioFormat,
                    audioCodec = state.stats.audioCodec,
                    audioBitrateKbps = state.stats.audioBitrateKbps,
                    audioSampleRateHz = state.stats.audioSampleRateHz,
                    audioChannelConfig = state.stats.audioChannelConfig,
                    isStream = state.isStream,
                    durationMs = state.durationMs
                )
            )

            // Temporary TV-style Channel Information Overlay (shown during immersive viewing/zapping so it never overlaps open controls)
            IptvChannelInfoOverlay(
                visible = !isInPiP &&
                    isIptvLiveActive &&
                    showChannelInfoOverlay &&
                    !controlsVisible &&
                    !anySheetOpen &&
                    !isVideoEnhancementImmersive &&
                    state.errorMessage == null,
                sessionState = iptvSessionState,
                epgByTvgId = iptvEpgByTvgId,
                onOpenFullEpg = {
                    showChannelInfoOverlay = false
                    showLiveEpgOverlay = true
                    resetAutoHideTimer()
                },
                onDismiss = { showChannelInfoOverlay = false },
                modifier = Modifier
                    .align(if (isLandscape) Alignment.TopStart else Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(
                        start = 14.dp,
                        end = 14.dp,
                        top = 16.dp
                    )
            )

            // Lightweight Channel Switching Indicator Pill
            IptvChannelSwitchLoadingPill(
                visible = !isInPiP &&
                    isIptvLiveActive &&
                    iptvSessionState.isSwitching &&
                    state.errorMessage == null &&
                    !showChannelBrowser &&
                    !showLiveEpgOverlay,
                channelNumber = iptvSessionState.switchingTargetNumber,
                channelName = iptvSessionState.switchingTargetName,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = if (controlsVisible && !state.isLocked) 80.dp else 16.dp)
            )

            // Non-obstructive Auto-Play Next 10s Countdown Overlay
            val showCountdownCard = !isInPiP &&
                !isStandaloneStream &&
                !state.isLocked &&
                state.errorMessage == null &&
                !isVideoEnhancementImmersive &&
                !anySheetOpen
            AutoPlayCountdownOverlay(
                countdown = if (showCountdownCard) queueState.autoPlayCountdown else null,
                onPlayNow = {
                    onAutoPlayNow()
                    resetAutoHideTimer()
                },
                onCancel = {
                    onCancelAutoPlayCountdown()
                    resetAutoHideTimer()
                },
                modifier = Modifier
                    .align(if (isLandscape) Alignment.BottomEnd else Alignment.BottomCenter)
                    .safeDrawingPadding()
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = if (controlsVisible) 136.dp else 24.dp
                    )
            )

            // Real-Time Playback Statistics Overlay (compact minimal corner HUD avoiding notches & system bars)
            PlaybackStatsOverlay(
                visible = showStatsOverlay && !isVideoEnhancementImmersive,
                state = state,
                visibleFieldIds = settings.statsVisibleFields,
                onToggleField = { field -> customizationCallbacks.onToggleStatsField(field.id) },
                onClose = { showStatsOverlay = false },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(top = 56.dp, end = 12.dp, start = 12.dp)
            )

            // Screenshot Saved Toast Pill
            AnimatedVisibility(
                visible = screenshotMessage != null,
                enter = fadeIn() + scaleIn(initialScale = 0.94f),
                exit = fadeOut() + scaleOut(targetScale = 0.94f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 80.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PlayerPalette.overlayPill,
                    border = BorderStroke(1.dp, PlayerPalette.border),
                    shadowElevation = 8.dp
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        val bmp = screenshotPreview
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Screenshot Preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 48.dp, height = 30.dp)
                                    .clip(RoundedCornerShape(6.dp))
                            )
                        } else {
                            val isCopyToast = screenshotMessage?.contains("copied", ignoreCase = true) == true
                            Icon(
                                imageVector = if (isCopyToast) Icons.Default.CheckCircle else ImageVector.vectorResource(R.drawable.ic_m_camera_alt),
                                contentDescription = null,
                                tint = PlayerPalette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = screenshotMessage.orEmpty(),
                            color = PlayerPalette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = PlusJakartaFontFamily
                        )
                    }
                }
            }

            // Non-fatal streaming/subtitle notice pill (does not interrupt playback)
            AnimatedVisibility(
                visible = state.nonFatalNotice != null && screenshotMessage == null,
                enter = fadeIn() + scaleIn(initialScale = 0.94f),
                exit = fadeOut() + scaleOut(targetScale = 0.94f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 80.dp, start = 16.dp, end = 16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PlayerPalette.overlayPill,
                    border = BorderStroke(1.dp, PlayerPalette.warning.copy(alpha = 0.55f)),
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = state.nonFatalNotice.orEmpty(),
                        color = PlayerPalette.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = PlusJakartaFontFamily,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }

            if (state.errorMessage != null) {
                val classified = state.classifiedError
                PrismDialog(
                    onDismissRequest = { playerManager.clearErrorMessage() },
                    darkSurface = true
                ) {
                    Text(
                        text = classified?.title ?: "Playback Interrupted",
                        color = PlayerPalette.danger,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = OutfitFontFamily
                    )
                    if (classified != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        val badgeLine = buildString {
                            append(classified.category.label)
                            classified.httpStatus?.let { append(" • HTTP $it") }
                            classified.media3ErrorCode?.let { append(" • $it") }
                        }
                        Text(
                            text = badgeLine,
                            color = PlayerPalette.warning,
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = state.errorMessage,
                        color = PlayerPalette.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontFamily = PlusJakartaFontFamily
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PrismButton(
                            text = "Exit",
                            style = PrismButtonStyle.TONAL,
                            onClick = {
                                playerManager.clearErrorMessage()
                                onBack()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (classified?.isRetryable != false) {
                            PrismButton(
                                text = "Retry",
                                onClick = { playerManager.retryPlayback() },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (isIptvLiveActive) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PrismButton(
                                text = "Browse Channels",
                                style = PrismButtonStyle.TONAL,
                                onClick = {
                                    playerManager.clearErrorMessage()
                                    showChannelBrowser = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("iptv_error_browse_channels")
                            )
                            if (iptvSessionState.hasNextChannel || iptvSessionState.hasPreviousChannel) {
                                val switchNext = iptvSessionState.hasNextChannel
                                PrismButton(
                                    text = if (switchNext) "Next Channel" else "Prev Channel",
                                    style = PrismButtonStyle.TONAL,
                                    onClick = {
                                        playerManager.clearErrorMessage()
                                        if (switchNext) {
                                            onIptvChannelUp("error_recovery")
                                        } else {
                                            onIptvChannelDown("error_recovery")
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("iptv_error_switch_channel")
                                )
                            }
                        }
                    }
                }
            }

            // In-Player IPTV Live EPG Overlay
            val activeChannelIsFav = remember(iptvSessionState.currentChannel?.streamUrl, iptvFavorites) {
                val url = iptvSessionState.currentChannel?.streamUrl
                url != null && iptvFavorites.any { it.streamUrl == url }
            }
            val activePlaylistHasEpg = remember(iptvSessionState.playlistId, iptvPlaylists) {
                !iptvPlaylists.firstOrNull { it.id == iptvSessionState.playlistId }?.epgUrl.isNullOrBlank()
            }
            IptvLiveEpgOverlay(
                visible = !isInPiP && isIptvLiveActive && showLiveEpgOverlay,
                sessionState = iptvSessionState,
                epgByTvgId = iptvEpgByTvgId,
                isFavorite = activeChannelIsFav,
                isRefreshingEpg = isRefreshingIptvEpg,
                hasConfiguredEpgUrl = activePlaylistHasEpg,
                onToggleFavorite = onIptvToggleFavorite,
                onRefreshEpg = onIptvRefreshEpg,
                onOpenChannelBrowser = {
                    showLiveEpgOverlay = false
                    showChannelBrowser = true
                    resetAutoHideTimer()
                },
                onDismiss = {
                    showLiveEpgOverlay = false
                    resetAutoHideTimer()
                },
                modifier = Modifier.zIndex(100f)
            )

            // In-Player IPTV Channel Browser Drawer
            IptvChannelBrowserDrawer(
                visible = !isInPiP && isIptvLiveActive && showChannelBrowser,
                isLandscape = isLandscape,
                sessionState = iptvSessionState,
                allChannels = iptvAllChannels,
                favorites = iptvFavorites,
                recentChannels = iptvRecentChannels,
                epgByTvgId = iptvEpgByTvgId,
                onSelectChannel = { channel, list ->
                    onIptvSelectChannel(channel, list)
                    resetAutoHideTimer()
                },
                onToggleFavorite = onIptvToggleFavorite,
                onLogInteraction = onIptvLogBrowserEvent,
                onDismiss = {
                    showChannelBrowser = false
                    resetAutoHideTimer()
                },
                modifier = Modifier.zIndex(100f)
            )
            CompositionLocalProvider(LocalUseInWindowSheetOverlay provides true) {
                PlayerOverlayFadeHost(visible = activeMenuTab != null) {
                    val displayedTab = activeMenuTab ?: lastMenuTab
                    UnifiedPlayerMenuSheet(
                        activeTab = displayedTab,
                        onSelectTab = { tab -> openMenuTab(tab) },
                        activeVideoSection = activeVideoSection,
                        navigationToken = menuNavigationToken,
                        onSelectVideoSection = { section ->
                            activeVideoSection = section
                            menuNavigationToken++
                            resetAutoHideTimer()
                        },
                        state = state,
                        hudPreset = settings.resolvedHudPreset(),
                        quickMenuHiddenControls = settings.quickMenuHiddenControls,
                        videoUnderNotch = settings.videoUnderNotch,
                        streamBufferMode = settings.streamBufferMode,
                        subtitleFontSize = settings.subtitleFontSize,
                        subtitleTextColor = settings.subtitleTextColor,
                        subtitleBackgroundColor = settings.subtitleBackgroundColor,
                        subtitlePosition = settings.subtitlePosition,
                        subtitleEdgeType = settings.subtitleEdgeType,
                        subtitleFont = settings.subtitleFont,
                        currentZoomScale = zoomScaleAnim.value,
                        isStatsOverlayVisible = showStatsOverlay,
                        isVideoEnhancementActive = !activeEnhancementConfig.isNeutral(),
                        queueCount = if (isStandaloneStream) 0 else queueState.items.size,
                        onSelectHudPreset = { preset ->
                            customizationCallbacks.onSelectHudPreset(preset)
                            resetAutoHideTimer()
                        },
                        onSelectAudioTrack = { playerManager.selectAudioTrack(it) },
                        onToggleMute = { playerManager.toggleMute() },
                        onAdjustAudioDelay = { playerManager.adjustAudioDelay(it) },
                        onChangeAudioBoost = { playerManager.setAudioBoostPercent(it) },
                        onOpenEqualizerSheet = { showEqualizerSheet = true },
                        onSelectSubtitleTrack = { playerManager.selectSubtitleTrack(it) },
                        onLoadExternalSubtitle = { uri -> playerManager.addExternalSubtitle(uri) },
                        onLoadUrlSubtitle = { url -> playerManager.addExternalSubtitle(Uri.parse(url)) },
                        onAdjustSubtitleDelay = { playerManager.adjustSubtitleDelay(it) },
                        onChangeSubtitleFontSize = onUpdateSubtitleFontSize,
                        onChangeSubtitleTextColor = onUpdateSubtitleTextColor,
                        onChangeSubtitleBackgroundColor = onUpdateSubtitleBackgroundColor,
                        onChangeSubtitlePosition = onUpdateSubtitlePosition,
                        onChangeSubtitleEdgeType = onUpdateSubtitleEdgeType,
                        onChangeSubtitleFont = onUpdateSubtitleFont,
                        onSelectSpeed = { playerManager.setPlaybackSpeed(it) },
                        onSelectTempSpeed = onUpdateTempSpeed,
                        onSelectQuality = { playerManager.selectVideoQuality(it) },
                        onSelectBufferMode = onUpdateStreamBufferMode,
                        onSelectAspectRatio = { playerManager.setAspectRatio(it) },
                        onToggleVideoUnderNotch = onUpdateVideoUnderNotch,
                        onRotateScreen = { rotateScreen() },
                        onToggleRotationLock = { playerManager.toggleRotationLocked() },
                        onResetZoom = {
                            animateZoomTo(VideoZoomState.DEFAULT)
                            resetAutoHideTimer()
                        },
                        onToggleStatsOverlay = {
                            showStatsOverlay = !showStatsOverlay
                            resetAutoHideTimer()
                        },
                        onOpenVideoEnhancementSheet = {
                            showVideoEnhancementSheet = true
                            resetAutoHideTimer()
                        },
                        onOpenCustomizationCenter = {
                            showCustomizationSheet = true
                            resetAutoHideTimer()
                        },
                        onOpenQueueDrawer = {
                            if (!isStandaloneStream) {
                                showQueueDrawer = true
                            }
                            resetAutoHideTimer()
                        },
                        onToggleNightMode = {
                            playerManager.toggleNightMode()
                            resetAutoHideTimer()
                        },
                        onToggleAudioOnly = {
                            playerManager.toggleAudioOnlyMode()
                            resetAutoHideTimer()
                        },
                        onTakeScreenshot = {
                            captureAndSaveScreenshot()
                            resetAutoHideTimer()
                        },
                        onToggleRepeat = {
                            val options = RepeatOption.entries
                            val nextIndex = (state.repeatOption.ordinal + 1) % options.size
                            playerManager.setRepeatOption(options[nextIndex])
                            resetAutoHideTimer()
                        },
                        onToggleLockScreen = {
                            playerManager.setLocked(!state.isLocked)
                            controlsVisible = true
                            resetAutoHideTimer()
                        },
                        onCopyUrl = {
                            copyCurrentUrlToClipboard()
                            resetAutoHideTimer()
                        },
                        onOpenGuide = {
                            showGuideSheet = true
                            resetAutoHideTimer()
                        },
                        onStepFrame = { forward ->
                            playerManager.stepFrame(forward)
                            resetAutoHideTimer()
                        },
                        onSetPointA = { playerManager.setPointA() },
                        onSetPointB = { playerManager.setPointB() },
                        onClearABRepeat = { playerManager.clearABRepeat() },
                        onSetSleepTimer = { playerManager.setSleepTimer(it) },
                        onStartCustomSleepTimer = { h, m -> playerManager.startCustomSleepTimer(h, m) },
                        onTogglePauseSleepTimer = { playerManager.togglePauseSleepTimer() },
                        onResetSleepTimer = { playerManager.resetSleepTimer() },
                        onCancelSleepTimer = { playerManager.cancelSleepTimer() },
                        onSetSleepTimerEndOfTrack = { playerManager.setSleepTimerEndOfTrack() },
                        onJumpToTimestamp = { playerManager.seekTo(it) },
                        onOpenBackgroundQueueHub = {
                            onOpenBackgroundQueueHub()
                            resetAutoHideTimer()
                        },
                        onOpenGestureSpeedHub = {
                            showGestureSpeedHub = true
                            resetAutoHideTimer()
                        },
                        onOpenIptvZapperHub = if (isIptvLiveActive) {
                            {
                                showIptvZapperHub = true
                                resetAutoHideTimer()
                            }
                        } else null,
                        isCastingActive = castState.isCastingActive,
                        onOpenCastQuickActions = {
                            showCastQuickActions = true
                            resetAutoHideTimer()
                        },
                        onDismiss = {
                            activeMenuTab = null
                            resetAutoHideTimer()
                        }
                    )
                }

                PlayerOverlayFadeHost(visible = showGestureSpeedHub) {
                    PlayerGestureSpeedHubSheet(
                        settings = settings,
                        currentSpeed = state.playbackSpeed,
                        onSelectSpeed = { speed ->
                            playerManager.setPlaybackSpeed(speed)
                            customizationCallbacks.onUpdateDefaultSpeed(speed)
                            resetAutoHideTimer()
                        },
                        onUpdateSeekDuration = { sec ->
                            customizationCallbacks.onUpdateSeekDuration(sec)
                            resetAutoHideTimer()
                        },
                        onUpdateGestureSensitivity = { sensitivity ->
                            customizationCallbacks.onUpdateGestureSensitivity(sensitivity)
                            resetAutoHideTimer()
                        },
                        onToggleGestureSetting = { key, enabled ->
                            when (key) {
                                "double_tap" -> customizationCallbacks.onUpdateDoubleTapGesture(enabled)
                                "brightness" -> customizationCallbacks.onUpdateBrightnessGesture(enabled)
                                "volume" -> customizationCallbacks.onUpdateVolumeGesture(enabled)
                                "zoom" -> customizationCallbacks.onUpdatePinchZoomGesture(enabled)
                            }
                            resetAutoHideTimer()
                        },
                        onDismiss = {
                            showGestureSpeedHub = false
                            resetAutoHideTimer()
                        }
                    )
                }

                PlayerOverlayFadeHost(visible = showIptvZapperHub && isIptvLiveActive) {
                    val zapperFavUrls = remember(iptvFavorites) {
                        iptvFavorites.map { it.streamUrl }.toSet()
                    }
                    val zapperRecentUrls = remember(iptvRecentChannels) {
                        iptvRecentChannels.map { it.streamUrl }.toSet()
                    }
                    com.prismplay.iptv.IptvZapperDiscoveryHubSheet(
                        channels = iptvAllChannels,
                        favoriteStreamUrls = zapperFavUrls,
                        recentStreamUrls = zapperRecentUrls,
                        epgByTvgId = iptvEpgByTvgId,
                        darkSurface = true,
                        onSelectChannel = { channel ->
                            onIptvSelectChannel(channel, iptvAllChannels)
                            resetAutoHideTimer()
                        },
                        onToggleFavorite = { channel ->
                            onIptvToggleFavorite(channel)
                            resetAutoHideTimer()
                        },
                        onDismiss = {
                            showIptvZapperHub = false
                            resetAutoHideTimer()
                        }
                    )
                }

                PlayerOverlayFadeHost(visible = showEqualizerSheet) {
                    AudioEqualizerSheet(
                        equalizerState = state.equalizer,
                        isMuted = state.isMuted,
                        onToggleEnabled = { playerManager.setEqualizerEnabled(it) },
                        onSelectPreset = { playerManager.selectEqualizerPreset(it) },
                        onChangeBandGain = { idx, db -> playerManager.setEqualizerBandGain(idx, db) },
                        onChangeBassBoost = { playerManager.setBassBoostPercent(it) },
                        onReset = { playerManager.resetEqualizer() },
                        onDismiss = { showEqualizerSheet = false }
                    )
                }

                PlayerOverlayFadeHost(visible = showVideoEnhancementSheet) {
                    VideoEnhancementSheet(
                        config = activeEnhancementConfig,
                        capability = enhancementCapability,
                        rememberAdjustments = settings.rememberVideoAdjustments,
                        onSelectPreset = { preset ->
                            liveDragEnhancementConfig = null
                            val next = activeEnhancementConfig.withColorPreset(preset)
                            if (settings.rememberVideoAdjustments) {
                                customizationCallbacks.onSelectVideoEnhancementPreset(preset)
                            } else {
                                updateSessionEnhancement(next)
                            }
                            resetAutoHideTimer()
                        },
                        onUpdateConfig = { next ->
                            val clamped = next.clamped()
                            if (isVideoEnhancementImmersive) {
                                // Immediate 60fps local GPU preview without DataStore write lag during drag
                                liveDragEnhancementConfig = clamped
                                if (!settings.rememberVideoAdjustments) {
                                    updateSessionEnhancement(clamped)
                                }
                            } else {
                                liveDragEnhancementConfig = null
                                if (settings.rememberVideoAdjustments) {
                                    customizationCallbacks.onUpdateVideoEnhancementConfig(clamped)
                                } else {
                                    updateSessionEnhancement(clamped)
                                }
                            }
                            resetAutoHideTimer()
                        },
                        onReset = {
                            liveDragEnhancementConfig = null
                            updateSessionEnhancement(VideoEnhancementConfig.NORMAL)
                            customizationCallbacks.onResetVideoEnhancement()
                            resetAutoHideTimer()
                        },
                        onToggleRememberAdjustments = { rememberAdj ->
                            val effective = liveDragEnhancementConfig ?: activeEnhancementConfig
                            liveDragEnhancementConfig = null
                            if (rememberAdj && !settings.rememberVideoAdjustments) {
                                customizationCallbacks.onUpdateVideoEnhancementConfig(effective)
                            } else if (!rememberAdj && settings.rememberVideoAdjustments) {
                                updateSessionEnhancement(effective)
                            }
                            customizationCallbacks.onToggleRememberVideoAdjustments(rememberAdj)
                            resetAutoHideTimer()
                        },
                        onImmersiveSliderActiveChange = { active ->
                            isVideoEnhancementImmersive = active
                            if (!active) {
                                val committed = liveDragEnhancementConfig
                                liveDragEnhancementConfig = null
                                if (committed != null) {
                                    if (settings.rememberVideoAdjustments) {
                                        customizationCallbacks.onUpdateVideoEnhancementConfig(committed)
                                    } else {
                                        updateSessionEnhancement(committed)
                                    }
                                }
                            } else {
                                resetAutoHideTimer()
                            }
                        },
                        onDismiss = {
                            val committed = liveDragEnhancementConfig
                            liveDragEnhancementConfig = null
                            if (committed != null) {
                                if (settings.rememberVideoAdjustments) {
                                    customizationCallbacks.onUpdateVideoEnhancementConfig(committed)
                                } else {
                                    updateSessionEnhancement(committed)
                                }
                            }
                            isVideoEnhancementImmersive = false
                            showVideoEnhancementSheet = false
                            resetAutoHideTimer()
                        }
                    )
                }

                PlayerOverlayFadeHost(visible = showCustomizationSheet) {
                    PlayerCustomizationSheet(
                        settings = settings,
                        callbacks = customizationCallbacks.copy(
                            onOpenVideoEnhancementSheet = {
                                showCustomizationSheet = false
                                showVideoEnhancementSheet = true
                            },
                            onOpenAudioEqualizerSheet = {
                                showCustomizationSheet = false
                                showEqualizerSheet = true
                            }
                        ),
                        onDismiss = {
                            showCustomizationSheet = false
                            resetAutoHideTimer()
                        }
                    )
                }

                PlayerOverlayFadeHost(visible = showGuideSheet) {
                    PlayerGuideSheet(
                        playerState = state,
                        settings = settings,
                        isInteractivePreviewFallback = state.uri.isBlank(),
                        hasCompletedWalkthrough = hasCompletedWalkthrough,
                        castState = castState,
                        onPlayWalkthrough = { startFeatureId ->
                            startWalkthrough(startFeatureId = startFeatureId)
                        },
                        onDismiss = {
                            showGuideSheet = false
                            resetAutoHideTimer()
                        }
                    )
                }

                PlayerOverlayFadeHost(visible = showQueueDrawer && !isStandaloneStream) {
                    UpNextQueueDrawer(
                        queueState = queueState,
                        currentPositionMs = state.currentPositionMs,
                        currentDurationMs = state.durationMs,
                        localMediaItems = localMediaItemsForQueue,
                        playlists = playlistsForQueue,
                        getPlaylistItems = getPlaylistItemsForQueue,
                        bookmarks = bookmarksForQueue,
                        onPlayItemAt = { idx ->
                            onPlayQueueItemAt(idx)
                            resetAutoHideTimer()
                        },
                        onReorderUpcoming = { fromIdx, toIdx ->
                            onReorderUpcomingQueueItem(fromIdx, toIdx)
                            resetAutoHideTimer()
                        },
                        onRemoveItemAt = { idx ->
                            onRemoveQueueItemAt(idx)
                            resetAutoHideTimer()
                        },
                        onClearUpcoming = {
                            onClearUpcomingQueue()
                            resetAutoHideTimer()
                        },
                        onAddItemsToQueue = { items ->
                            onAddItemsToQueue(items)
                            resetAutoHideTimer()
                        },
                        onDismiss = {
                            showQueueDrawer = false
                            resetAutoHideTimer()
                        }
                    )
                }

                PlayerOverlayFadeHost(visible = showCastPicker) {
                    val compatPreview = remember(showCastPicker, state.uri, castState.activeDevice) {
                        if (showCastPicker) onEvaluateCastCompatibility() else null
                    }
                    com.prismplay.cast.CastDevicePickerDialog(
                        castState = castState,
                        preferredProtocol = settings.resolvedCastProtocolPreference(),
                        compatibilityResult = compatPreview,
                        mediaTitle = state.title,
                        onSelectDevice = { dev ->
                            onSelectCastDevice(dev)
                            resetAutoHideTimer()
                        },
                        onDisconnect = {
                            onDisconnectCast()
                            resetAutoHideTimer()
                        },
                        onRefreshDiscovery = {
                            onRefreshCastDiscovery()
                            resetAutoHideTimer()
                        },
                        onClearError = {
                            onClearCastError()
                            resetAutoHideTimer()
                        },
                        onOpenQuickActions = {
                            showCastQuickActions = true
                            resetAutoHideTimer()
                        },
                        onDismiss = { closeCastPickerSheet() }
                    )
                }

                PlayerOverlayFadeHost(visible = showCastQuickActions) {
                    com.prismplay.cast.CastQuickActionsSheet(
                        castState = castState,
                        preferredProtocol = settings.resolvedCastProtocolPreference(),
                        disconnectBehavior = settings.resolvedCastDisconnectBehavior(),
                        hasActiveMedia = state.uri.isNotBlank(),
                        onTogglePlayPause = {
                            onCastPlayPause()
                            resetAutoHideTimer()
                        },
                        onSeekBy = { delta ->
                            onCastSeekBy(delta)
                            resetAutoHideTimer()
                        },
                        onVolumeChange = { vol ->
                            onCastVolumeChange(vol)
                            resetAutoHideTimer()
                        },
                        onSelectPreferredProtocol = { pref ->
                            onUpdateCastPreferredProtocol(pref)
                            resetAutoHideTimer()
                        },
                        onSelectDisconnectBehavior = { behavior ->
                            onUpdateCastDisconnectBehavior(behavior)
                            resetAutoHideTimer()
                        },
                        onRefreshDiscovery = {
                            onRefreshCastDiscovery()
                            resetAutoHideTimer()
                        },
                        onOpenDevicePicker = {
                            showCastQuickActions = false
                            openCastPickerSheet()
                        },
                        onDisconnect = {
                            onDisconnectCast()
                            resetAutoHideTimer()
                        },
                        onDismiss = {
                            showCastQuickActions = false
                            resetAutoHideTimer()
                        }
                    )
                }
            }

            LaunchedEffect(isWalkthroughActive, walkthroughUiTick, anySheetOpen) {
                if (isWalkthroughActive && !anySheetOpen) {
                    if (state.isLocked) {
                        playerManager.setLocked(false)
                    }
                    controlsVisible = true
                    resetAutoHideTimer()
                }
            }

            val activeWalkthrough = walkthroughController
            if (activeWalkthrough != null) {
                @Suppress("UNUSED_EXPRESSION")
                walkthroughUiTick
                InteractiveWalkthroughOverlay(
                    steps = activeWalkthrough.allSteps,
                    currentIndex = activeWalkthrough.currentIndex,
                    isCompleted = activeWalkthrough.isCompleted,
                    skippedIds = activeWalkthrough.skippedFeatureIds,
                    completedCount = activeWalkthrough.completedCount,
                    targetBounds = targetBoundsMap,
                    targetBoundsAreWindowCoords = true,
                    isSubSheetOpen = anySheetOpen,
                    onPrevious = {
                        controlsVisible = true
                        activeWalkthrough.previous()
                        walkthroughUiTick++
                    },
                    onNext = {
                        controlsVisible = true
                        activeWalkthrough.next()
                        walkthroughUiTick++
                    },
                    onSkip = {
                        controlsVisible = true
                        activeWalkthrough.skip()
                        walkthroughUiTick++
                    },
                    onFinish = {
                        activeWalkthrough.finish()
                        onWalkthroughCompleted()
                        walkthroughUiTick++
                    },
                    onCancel = {
                        endWalkthroughAndRestore()
                    },
                    onReplay = {
                        controlsVisible = true
                        activeWalkthrough.replay()
                        walkthroughUiTick++
                    },
                    onRunFeatureDemo = { feature ->
                        controlsVisible = true
                        resetAutoHideTimer()
                        when (feature.demoType) {
                            FeatureDemoType.BRIGHTNESS_INTERACTIVE -> {
                                val nextB = if (state.brightnessPercent < 0.7f) {
                                    (state.brightnessPercent + 0.15f).coerceIn(0.05f, 0.95f)
                                } else {
                                    (state.brightnessPercent - 0.15f).coerceIn(0.05f, 0.95f)
                                }
                                playerManager.setBrightnessPercent(nextB)
                            }
                            FeatureDemoType.VOLUME_INTERACTIVE, FeatureDemoType.OPEN_AUDIO_SHEET -> {
                                openMenuTab(PlayerMenuTab.AUDIO)
                            }
                            FeatureDemoType.OPEN_EQUALIZER -> {
                                showEqualizerSheet = true
                            }
                            FeatureDemoType.OPEN_SUBTITLE_SHEET -> {
                                openMenuTab(PlayerMenuTab.SUBTITLES)
                            }
                            FeatureDemoType.OPEN_SPEED_SHEET -> {
                                openMenuTab(PlayerMenuTab.VIDEO, VideoMenuSection.SPEED)
                            }
                            FeatureDemoType.TOGGLE_ROTATION -> {
                                rotateScreen()
                            }
                            FeatureDemoType.OPEN_DISPLAY_SHEET -> {
                                openMenuTab(PlayerMenuTab.VIDEO, VideoMenuSection.DISPLAY)
                            }
                            FeatureDemoType.ZOOM_PINCH_DEMO -> {
                                val nextScale = if (currentVisualZoomState().scale > 1.2f) {
                                    VideoZoomState.DEFAULT
                                } else {
                                    VideoZoomState(scale = 1.6f, offsetX = 0f, offsetY = 0f)
                                }
                                animateZoomTo(nextScale)
                            }
                            FeatureDemoType.OPEN_QUALITY_SHEET -> {
                                openMenuTab(PlayerMenuTab.VIDEO, VideoMenuSection.QUALITY)
                            }
                            FeatureDemoType.OPEN_TOOLS_SHEET -> {
                                openMenuTab(PlayerMenuTab.TOOLS)
                            }
                            FeatureDemoType.OPEN_OPTIONS_SHEET -> {
                                openMenuTab(PlayerMenuTab.TOOLS)
                            }
                            FeatureDemoType.TRANSPORT_SEEK_DEMO -> {
                                playerManager.togglePlayPause()
                            }
                            FeatureDemoType.LIVE_CATCHUP_DEMO -> {
                                playerManager.seekToLiveEdge()
                            }
                            FeatureDemoType.OPEN_VIDEO_ENHANCEMENT -> {
                                showVideoEnhancementSheet = true
                            }
                            FeatureDemoType.TOGGLE_PLAYBACK_STATS -> {
                                showStatsOverlay = !showStatsOverlay
                            }
                            FeatureDemoType.OPEN_CUSTOMIZATION_CENTER -> {
                                showCustomizationSheet = true
                            }
                            FeatureDemoType.OPEN_QUEUE_DRAWER -> {
                                if (isIptvLiveActive) {
                                    showChannelBrowser = true
                                } else if (!isStandaloneStream) {
                                    showQueueDrawer = true
                                }
                            }
                            FeatureDemoType.OPEN_CAST_PICKER -> {
                                openCastPickerSheet()
                            }
                            FeatureDemoType.OPEN_LIVE_EPG -> {
                                if (isIptvLiveActive) {
                                    showLiveEpgOverlay = true
                                }
                            }
                            else -> Unit
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PlayerOverlayFadeHost(
    visible: Boolean,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(durationMillis = 190, easing = FastOutSlowInEasing)),
        modifier = Modifier
            .fillMaxSize()
            .zIndex(100f)
    ) {
        content()
    }
}


@OptIn(UnstableApi::class)
private suspend fun captureVideoFrame(
    context: Context,
    playerView: PlayerView?,
    uriString: String,
    positionMs: Long
): Bitmap? {
    val videoSurface = playerView?.videoSurfaceView
    if (videoSurface is TextureView) {
        videoSurface.bitmap?.let { return it }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && videoSurface is SurfaceView) {
        val w = videoSurface.width
        val h = videoSurface.height
        if (w > 0 && h > 0 && videoSurface.holder.surface.isValid) {
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val result = suspendCancellableCoroutine<Bitmap?> { cont ->
                try {
                    PixelCopy.request(
                        videoSurface,
                        bitmap,
                        { copyResult ->
                            if (cont.isActive) {
                                if (copyResult == PixelCopy.SUCCESS) cont.resume(bitmap)
                                else cont.resume(null)
                            }
                        },
                        Handler(Looper.getMainLooper())
                    )
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
            if (result != null) return result
        }
    }

    // Fallback via MediaMetadataRetriever for local media
    return withContext(Dispatchers.IO) {
        if (uriString.isBlank() || uriString.startsWith("http", ignoreCase = true)) return@withContext null
        val retriever = MediaMetadataRetriever()
        try {
            val parsed = Uri.parse(uriString)
            when {
                parsed.scheme == "file" -> retriever.setDataSource(parsed.path ?: uriString)
                uriString.startsWith("/") -> retriever.setDataSource(uriString)
                else -> retriever.setDataSource(context, parsed)
            }
            val info = VideoThumbnailLoader.inspectVideoTrack(retriever) ?: return@withContext null
            val safeTimeUs = VideoThumbnailLoader.clampFrameTimeUs(positionMs * 1000L, info.durationMs)
            retriever.getFrameAtTime(safeTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }
}

private suspend fun saveBitmapToGallery(context: Context, bitmap: Bitmap): Boolean =
    withContext(Dispatchers.IO) {
        val fileName = "PrismPlay_${System.currentTimeMillis()}.png"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PrismPlay")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    values
                ) ?: return@withContext false
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
                true
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                    "PrismPlay"
                )
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                true
            }
        } catch (_: Exception) {
            false
        }
    }
