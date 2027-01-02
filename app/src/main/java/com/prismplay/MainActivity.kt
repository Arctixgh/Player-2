
package com.prismplay

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import com.prismplay.ui.components.prismGlassBackdropBlur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import coil.Coil
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.prismplay.data.preferences.NavigationPosition
import com.prismplay.data.preferences.PlayerSettings
import com.prismplay.data.preferences.SwipeScreenStyle
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import com.prismplay.diagnostics.LogViewerFilter
import com.prismplay.player.ApexPlayerManager
import com.prismplay.player.ApexVideoPlayerView
import com.prismplay.player.AspectRatioMode
import com.prismplay.player.PlayerUiState
import com.prismplay.ui.components.InAppFloatingPipWindow
import com.prismplay.ui.components.LocalThemeRevealController
import com.prismplay.ui.components.MINI_AUDIO_BAR_CLEARANCE_DP
import com.prismplay.ui.components.MiniAudioPlayerBar
import com.prismplay.ui.components.PrismNavigationBar
import com.prismplay.ui.components.PrismSplashOverlay
import com.prismplay.ui.components.ThemeRevealController
import com.prismplay.ui.components.ThemeRevealHost
import com.prismplay.ui.components.VideoThumbnailLoader
import com.prismplay.ui.components.prismNavClearance
import com.prismplay.ui.components.resolveVisibleNavItems
import com.prismplay.ui.components.swipeScreenPageEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import com.prismplay.ui.theme.PrismTheme
import com.prismplay.ui.screens.AboutScreen
import com.prismplay.ui.screens.CloudSyncHubScreen
import com.prismplay.ui.screens.ColorThemeScreen
import com.prismplay.ui.screens.CustomThemeBuilderScreen
import com.prismplay.ui.screens.DEVELOPER_AVATAR_URL
import com.prismplay.ui.screens.DiagnosticsScreen
import com.prismplay.ui.screens.DiscoverScreen
import com.prismplay.ui.screens.FaqScreen
import com.prismplay.ui.screens.GestureTutorialWalkthroughScreen
import com.prismplay.ui.screens.HomeScreen
import com.prismplay.ui.screens.IptvScreen
import com.prismplay.ui.screens.MainSubtitleSettingsScreen
import com.prismplay.ui.screens.NavBarStyleScreen
import com.prismplay.ui.screens.OnlineStreamScreen
import com.prismplay.ui.screens.PipSubtitleSettingsScreen
import com.prismplay.ui.screens.PlayerCustomizationCallbacks
import com.prismplay.ui.screens.PlayerCustomizationScreen
import com.prismplay.ui.screens.PlaylistsScreen
import com.prismplay.ui.screens.SettingsScreen
import com.prismplay.ui.screens.VideoLibraryScreen
import com.prismplay.ui.theme.ApexPlayerTheme
import com.prismplay.ui.theme.PlayerPalette
import com.prismplay.ui.theme.PrismVisualStyle
import com.prismplay.ui.viewmodel.AppDestination
import com.prismplay.ui.viewmodel.PlayerViewModel
import com.prismplay.updater.AppUpdateNotificationDialog

internal fun isPiPAutoEnterEligible(
    dest: AppDestination,
    pState: PlayerUiState,
    isInAppPip: Boolean = false,
    isCastingActive: Boolean = false
): Boolean {
    return !isCastingActive &&
        (dest == AppDestination.PLAYER || isInAppPip) &&
        pState.uri.isNotBlank() &&
        !pState.isAudioOnlyMode &&
        (pState.hasVideoTrack || !com.prismplay.data.model.isAudioMediaRef(pState.uri, pState.title))
}

internal fun canEnterPiPManually(
    dest: AppDestination,
    pState: PlayerUiState,
    isInAppPip: Boolean = false,
    isCastingActive: Boolean = false
): Boolean {
    return !isCastingActive &&
        (dest == AppDestination.PLAYER || isInAppPip) &&
        pState.uri.isNotBlank() &&
        !pState.isAudioOnlyMode &&
        (pState.hasVideoTrack || !com.prismplay.data.model.isAudioMediaRef(pState.uri, pState.title))
}

internal fun shouldStopPlaybackOnPiPExit(
    isChangingConfigurations: Boolean,
    isFinishing: Boolean,
    isStoppedState: Boolean,
    isSwitchingToBackgroundAudio: Boolean
): Boolean {
    if (isChangingConfigurations || isSwitchingToBackgroundAudio) return false
    return isFinishing || isStoppedState
}

/**
 * Computes the actual rendered video content rectangle inside a [PlayerView] container
 * (in window coordinates) so Android 12+ PiP [sourceRectHint] excludes letterbox black bars.
 */
internal fun computeFittedVideoRectInWindow(
    containerRect: Rect,
    videoWidthPx: Int,
    videoHeightPx: Int,
    fitContent: Boolean
): Rect {
    if (containerRect.isEmpty || containerRect.width() <= 0 || containerRect.height() <= 0) {
        return containerRect
    }
    if (!fitContent || videoWidthPx <= 0 || videoHeightPx <= 0) {
        return Rect(containerRect)
    }
    val containerW = containerRect.width().toFloat()
    val containerH = containerRect.height().toFloat()
    val videoAspect = (videoWidthPx.toFloat() / videoHeightPx.toFloat()).coerceIn(0.42f, 2.39f)
    val containerAspect = containerW / containerH

    return if (videoAspect > containerAspect) {
        val fittedH = (containerW / videoAspect).roundToInt().coerceIn(1, containerRect.height())
        val top = containerRect.top + (containerRect.height() - fittedH) / 2
        Rect(containerRect.left, top, containerRect.right, top + fittedH)
    } else {
        val fittedW = (containerH * videoAspect).roundToInt().coerceIn(1, containerRect.width())
        val left = containerRect.left + (containerRect.width() - fittedW) / 2
        Rect(left, containerRect.top, left + fittedW, containerRect.bottom)
    }
}

/**
 * Clamps [rawRect] to the window bounds and guarantees its aspect ratio matches
 * [targetAspectRatio] so Android 12+ seamless PiP transitions never stretch or show letterboxes.
 */
internal fun resolvePiPSourceRectHint(
    rawRect: Rect?,
    targetAspectRatio: Float,
    maxWidth: Int,
    maxHeight: Int
): Rect? {
    if (rawRect == null || rawRect.isEmpty || maxWidth <= 0 || maxHeight <= 0) return null
    val clamped = Rect(
        rawRect.left.coerceIn(0, maxWidth),
        rawRect.top.coerceIn(0, maxHeight),
        rawRect.right.coerceIn(0, maxWidth),
        rawRect.bottom.coerceIn(0, maxHeight)
    )
    if (clamped.isEmpty || clamped.width() <= 0 || clamped.height() <= 0) return null

    val safeTargetAspect = targetAspectRatio.coerceIn(0.42f, 2.39f)
    val rectAspect = clamped.width().toFloat() / clamped.height().toFloat()
    val mismatch = abs(rectAspect - safeTargetAspect) / safeTargetAspect
    if (mismatch <= 0.08f) {
        return clamped
    }

    val cw = clamped.width().toFloat()
    val ch = clamped.height().toFloat()
    val fitted = if (safeTargetAspect > rectAspect) {
        val targetH = (cw / safeTargetAspect).roundToInt().coerceIn(1, clamped.height())
        val top = clamped.top + (clamped.height() - targetH) / 2
        Rect(clamped.left, top, clamped.right, top + targetH)
    } else {
        val targetW = (ch * safeTargetAspect).roundToInt().coerceIn(1, clamped.width())
        val left = clamped.left + (clamped.width() - targetW) / 2
        Rect(left, clamped.top, left + targetW, clamped.bottom)
    }
    return fitted.takeIf { !it.isEmpty && it.width() > 0 && it.height() > 0 }
}

private fun hasMeaningfulRectDelta(oldRect: Rect?, newRect: Rect, thresholdPx: Int = 2): Boolean {
    if (oldRect == null) return true
    return abs(oldRect.left - newRect.left) >= thresholdPx ||
        abs(oldRect.top - newRect.top) >= thresholdPx ||
        abs(oldRect.right - newRect.right) >= thresholdPx ||
        abs(oldRect.bottom - newRect.bottom) >= thresholdPx
}

private fun requiredMediaPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private fun requiredLaunchPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.POST_NOTIFICATIONS
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

internal fun hasAnyMediaReadPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }
}

class MainActivity : ComponentActivity() {

    companion object {
        internal const val ACTION_PIP_CONTROL = "com.prismplay.ACTION_PIP_CONTROL"
        internal const val EXTRA_PIP_ACTION = "extra_pip_action"
        internal const val PIP_PLAY_PAUSE = 1
        internal const val PIP_AUDIO_ONLY = 2
        internal const val PIP_CLOSE = 3
    }

    private val viewModel: PlayerViewModel by viewModels()
    private var isInPiPMode by mutableStateOf(false)
    private var isExitingToSystemPiP by mutableStateOf(false)
    private var suppressInAppPipControlsAfterSystemPiP by mutableStateOf(false)
    private var wasInPiPMode = false
    private var pipSwitchingToBackgroundAudio = false
    private var manualPiPEntryInProgressUntilMs: Long = 0L
    private var pipSourceRect: Rect? = null
    private var lastSubmittedPiPSourceRect: Rect? = null
    private var playbackStopRequested = false

    internal fun dismissSystemPiPWindowIfActive() {
        val inSystemPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (!inSystemPip && !isInPiPMode) return

        isInPiPMode = false
        wasInPiPMode = false
        manualPiPEntryInProgressUntilMs = 0L

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                setPictureInPictureParams(
                    PictureInPictureParams.Builder()
                        .setAutoEnterEnabled(false)
                        .build()
                )
            } catch (_: Throwable) {
            }
        }

        try {
            moveTaskToBack(true)
        } catch (_: Throwable) {
        }
    }

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_PIP_CONTROL) return

            when (intent.getIntExtra(EXTRA_PIP_ACTION, -1)) {
                PIP_PLAY_PAUSE -> {
                    val targetPlaying = !viewModel.playerState.value.isPlaying
                    viewModel.playerManager.togglePlayPause()
                    updatePiPParamsIfNeeded(targetPlaying)
                }

                PIP_AUDIO_ONLY -> {
                    val isCurrentlyAudioOnly =
                        viewModel.playerState.value.isAudioOnlyMode

                    if (isCurrentlyAudioOnly) {
                        pipSwitchingToBackgroundAudio = false
                        viewModel.playerManager.setAudioOnlyMode(false)
                        updatePiPParamsIfNeeded(viewModel.playerState.value.isPlaying)
                    } else {
                        pipSwitchingToBackgroundAudio = true
                        viewModel.playerManager.setAudioOnlyMode(true)
                        try {
                            moveTaskToBack(true)
                        } catch (_: Throwable) {
                        }
                    }
                }

                PIP_CLOSE -> {
                    viewModel.closeInAppPip()
                    dismissSystemPiPWindowIfActive()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLogger.init(applicationContext)
        val initialPalette = viewModel.selectedColorTheme.value.palette
        window.setBackgroundDrawable(ColorDrawable(initialPalette.background.toArgb()))
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !initialPalette.isDark
            isAppearanceLightNavigationBars = !initialPalette.isDark
        }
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

        com.prismplay.player.PrismMediaSessionBridge.setSystemPiPDismissCallback {
            dismissSystemPiPWindowIfActive()
        }

        ContextCompat.registerReceiver(
            this,
            pipReceiver,
            IntentFilter(ACTION_PIP_CONTROL),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.playerState.collect { state ->
                    val inSystemPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
                    if (isInPiPMode || inSystemPip) {
                        if (state.uri.isBlank()) {
                            dismissSystemPiPWindowIfActive()
                        } else {
                            updatePiPParamsIfNeeded(state.isPlaying)
                        }
                    }
                }
            }
        }

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }
        val isFreshLaunch = savedInstanceState == null

        setContent {
            val playerState by viewModel.playerState.collectAsState()
            val currentDest by viewModel.currentDestination.collectAsState()
            val selectedColorTheme by viewModel.selectedColorTheme.collectAsState()
            val selectedVisualStyle by viewModel.selectedVisualStyle.collectAsState()
            val isDarkTheme = selectedColorTheme.palette.isDark
            var showSplashOverlay by rememberSaveable {
                mutableStateOf(
                    isFreshLaunch && viewModel.currentDestination.value != AppDestination.PLAYER
                )
            }
            val useLightSystemBarIcons =
                showSplashOverlay || isDarkTheme || currentDest == AppDestination.PLAYER
            val view = LocalView.current

            LaunchedEffect(currentDest, isInPiPMode) {
                if (showSplashOverlay && (currentDest == AppDestination.PLAYER || isInPiPMode)) {
                    showSplashOverlay = false
                }
            }

            if (!view.isInEditMode) {
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !useLightSystemBarIcons
                    controller.isAppearanceLightNavigationBars = !useLightSystemBarIcons
                }
            }

            val context = LocalContext.current
            val lifecycleOwner = LocalLifecycleOwner.current
            var hasMediaPermission by remember {
                mutableStateOf(hasAnyMediaReadPermission(context))
            }
            var askedPermissionsOnLaunch by rememberSaveable {
                mutableStateOf(false)
            }

            var hasNotificationPermission by remember {
                mutableStateOf(com.prismplay.updater.AndroidAppUpdateNotifier.areNotificationsAllowed(context))
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) {
                val grantedNow = hasAnyMediaReadPermission(context)
                hasMediaPermission = grantedNow

                if (grantedNow) {
                    VideoThumbnailLoader.clearFailures()
                    viewModel.loadLocalVideos(force = true)
                }

                val notifGrantedNow = com.prismplay.updater.AndroidAppUpdateNotifier.areNotificationsAllowed(context)
                if (notifGrantedNow && !hasNotificationPermission) {
                    hasNotificationPermission = true
                    viewModel.updateManager.onNotificationPermissionGranted()
                } else {
                    hasNotificationPermission = notifGrantedNow
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        val grantedNow = hasAnyMediaReadPermission(context)

                        if (
                            grantedNow != hasMediaPermission ||
                            (grantedNow &&
                                !viewModel.isLocalMediaLoading.value &&
                                viewModel.localVideos.value.isEmpty() &&
                                viewModel.localAudio.value.isEmpty())
                        ) {
                            hasMediaPermission = grantedNow

                            if (grantedNow) {
                                VideoThumbnailLoader.clearFailures()
                                viewModel.loadLocalVideos(force = true)
                            }
                        }

                        val notifAllowedNow = com.prismplay.updater.AndroidAppUpdateNotifier.areNotificationsAllowed(context)
                        if (notifAllowedNow && !hasNotificationPermission) {
                            hasNotificationPermission = true
                            viewModel.updateManager.onNotificationPermissionGranted()
                        } else {
                            hasNotificationPermission = notifAllowedNow
                        }
                    }
                }

                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            LaunchedEffect(Unit) {
                viewModel.updateManager.onApplicationLaunch(isFreshLaunch = isFreshLaunch)
                viewModel.updateManager.ensureWhatsNewLoaded()
                launch(Dispatchers.IO) {
                    preloadDeveloperAvatar()
                }
                if (!askedPermissionsOnLaunch) {
                    askedPermissionsOnLaunch = true

                    val missing = requiredLaunchPermissions().filter { perm ->
                        ContextCompat.checkSelfPermission(
                            context,
                            perm
                        ) != PackageManager.PERMISSION_GRANTED
                    }

                    if (missing.isNotEmpty()) {
                        permissionLauncher.launch(missing.toTypedArray())
                    } else if (hasMediaPermission) {
                        viewModel.loadLocalVideos()
                    }
                }
            }

            val isInAppPip by viewModel.isInAppPip.collectAsState()

            LaunchedEffect(
                playerState.uri,
                playerState.isPlaying,
                playerState.isAudioOnlyMode,
                playerState.hasVideoTrack,
                playerState.videoWidthPx,
                playerState.videoHeightPx,
                currentDest,
                isInAppPip,
                isInPiPMode
            ) {
                if (currentDest != AppDestination.PLAYER && !isInAppPip) {
                    pipSourceRect = null
                    lastSubmittedPiPSourceRect = null
                    if (!isInPiPMode) {
                        suppressInAppPipControlsAfterSystemPiP = false
                    }
                }

                if (isInPiPMode && playerState.uri.isBlank()) {
                    dismissSystemPiPWindowIfActive()
                } else {
                    updatePiPParamsIfNeeded(playerState.isPlaying)
                }
            }

            val themeRevealController = remember { ThemeRevealController() }
            ApexPlayerTheme(
                colorTheme = selectedColorTheme,
                visualStyle = selectedVisualStyle,
                themeProvider = viewModel.themeProvider,
                forceDarkSystemBars = showSplashOverlay || currentDest == AppDestination.PLAYER
            ) {
                CompositionLocalProvider(LocalThemeRevealController provides themeRevealController) {
                    ThemeRevealHost(controller = themeRevealController) {
                        MainContent(
                            viewModel = viewModel,
                            isDarkTheme = isDarkTheme,
                            isInPiP = isInPiPMode,
                            isExitingToSystemPiP = isExitingToSystemPiP,
                            suppressInAppPipInitialControls = suppressInAppPipControlsAfterSystemPiP,
                            hasMediaPermission = hasMediaPermission,
                            onRequestMediaPermission = {
                                permissionLauncher.launch(requiredMediaPermissions())
                            },
                            onEnterPiP = { viewModel.enterInAppPip() },
                            onVideoBoundsChanged = { rect ->
                                val changed = hasMeaningfulRectDelta(lastSubmittedPiPSourceRect, rect)
                                pipSourceRect = rect
                                if (changed) {
                                    lastSubmittedPiPSourceRect = Rect(rect)
                                    updatePiPParamsIfNeeded(
                                        viewModel.playerState.value.isPlaying
                                    )
                                }
                            }
                        )
                        if (showSplashOverlay) {
                            PrismSplashOverlay(
                                onFinished = { showSplashOverlay = false }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        playbackStopRequested = false
        pipSwitchingToBackgroundAudio = false
        val inPipNow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (!inPipNow) {
            wasInPiPMode = false
        }
        viewModel.playerManager.onAppForegrounded()
    }

    private fun stopPlaybackNow() {
        if (playbackStopRequested) return
        playbackStopRequested = true
        viewModel.recordCurrentProgress()
        viewModel.playerManager.stopPlaybackAndNotification()
    }

    private fun stopPlaybackIfActivityFinishing() {
        if (!isFinishing) return
        stopPlaybackNow()
    }

    override fun onStop() {
        super.onStop()

        val inSystemPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            isInPictureInPictureMode
        val enteringManualPip = System.currentTimeMillis() < manualPiPEntryInProgressUntilMs
        val effectiveInPip = inSystemPip || isInPiPMode || enteringManualPip

        if (isFinishing) {
            wasInPiPMode = false
            manualPiPEntryInProgressUntilMs = 0L
            stopPlaybackNow()
        } else if (!isChangingConfigurations) {
            if (wasInPiPMode && !effectiveInPip && !pipSwitchingToBackgroundAudio) {
                wasInPiPMode = false
                stopPlaybackNow()
            } else {
                viewModel.recordCurrentProgress()
                viewModel.playerManager.onAppBackgrounded(effectiveInPip)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        viewModel.playerManager.onTrimMemory(level)
    }

    override fun onDestroy() {
        com.prismplay.player.PrismMediaSessionBridge.setSystemPiPDismissCallback(null)
        try {
            unregisterReceiver(pipReceiver)
        } catch (_: Exception) {
        }

        if (!isChangingConfigurations) {
            stopPlaybackNow()
        }

        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun preloadDeveloperAvatar() {
        val request = ImageRequest.Builder(applicationContext)
            .data(DEVELOPER_AVATAR_URL)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()

        Coil.imageLoader(applicationContext).enqueue(request)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == com.prismplay.updater.AppUpdateNotifier.ACTION_OPEN_APP_UPDATE) {
            val updateAction = intent.getStringExtra(com.prismplay.updater.AppUpdateNotifier.EXTRA_UPDATE_ACTION)
            viewModel.updateManager.handleNotificationAction(updateAction)
            return
        }
        viewModel.handleExternalIntent(intent)
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun createCrispPiPIcon(isPlaying: Boolean): Icon {
        val resId = if (isPlaying) {
            R.drawable.ic_pip_pause
        } else {
            R.drawable.ic_pip_play
        }

        val drawable = ContextCompat.getDrawable(this, resId)

        if (drawable != null) {
            val sizePx = 192
            val bitmap = Bitmap.createBitmap(
                sizePx,
                sizePx,
                Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            return Icon.createWithBitmap(bitmap)
        }

        return Icon.createWithResource(this, resId)
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun createHeadphonePiPIcon(): Icon {
        val resId = R.drawable.ic_pip_headphones
        val drawable = ContextCompat.getDrawable(this, resId)

        if (drawable != null) {
            val sizePx = 192
            val bitmap = Bitmap.createBitmap(
                sizePx,
                sizePx,
                Bitmap.Config.ARGB_8888
            )
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, sizePx, sizePx)
            drawable.draw(canvas)
            return Icon.createWithBitmap(bitmap)
        }

        return Icon.createWithResource(this, resId)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun buildPiPParams(
        isPlaying: Boolean,
        includeSourceRectHint: Boolean = true
    ): PictureInPictureParams {
        val playPauseIntent = PendingIntent.getBroadcast(
            this,
            PIP_PLAY_PAUSE,
            Intent(ACTION_PIP_CONTROL)
                .setPackage(packageName)
                .putExtra(EXTRA_PIP_ACTION, PIP_PLAY_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val audioOnlyIntent = PendingIntent.getBroadcast(
            this,
            PIP_AUDIO_ONLY,
            Intent(ACTION_PIP_CONTROL)
                .setPackage(packageName)
                .putExtra(EXTRA_PIP_ACTION, PIP_AUDIO_ONLY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isAudioOnly = viewModel.playerState.value.isAudioOnlyMode

        val actions = listOf(
            RemoteAction(
                createHeadphonePiPIcon(),
                if (isAudioOnly) "Video Mode" else "Background Audio",
                if (isAudioOnly) "Switch to Video" else "Play Background Audio",
                audioOnlyIntent
            ),
            RemoteAction(
                createCrispPiPIcon(isPlaying),
                if (isPlaying) "Pause" else "Play",
                if (isPlaying) "Pause" else "Play",
                playPauseIntent
            )
        )

        val currentDest = viewModel.currentDestination.value
        val pState = viewModel.playerState.value

        val aspectRatio =
            if (pState.videoWidthPx > 0 && pState.videoHeightPx > 0) {
                val raw =
                    pState.videoWidthPx.toFloat() / pState.videoHeightPx.toFloat()

                when {
                    raw < 0.42f -> Rational(42, 100)
                    raw > 2.39f -> Rational(239, 100)
                    else -> Rational(
                        pState.videoWidthPx,
                        pState.videoHeightPx
                    )
                }
            } else {
                Rational(16, 9)
            }

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(aspectRatio)
            .setActions(actions)

        val isInAppPip = viewModel.isInAppPip.value
        val shouldIncludeHint = includeSourceRectHint && (currentDest == AppDestination.PLAYER || isInAppPip)
        val aspectRatioFloat = aspectRatio.toFloat()
        var resolvedHint: Rect? = null

        if (shouldIncludeHint) {
            val decorView = window?.decorView
            val maxW = decorView?.width?.takeIf { it > 0 } ?: Int.MAX_VALUE
            val maxH = decorView?.height?.takeIf { it > 0 } ?: Int.MAX_VALUE
            resolvedHint = resolvePiPSourceRectHint(
                rawRect = pipSourceRect,
                targetAspectRatio = aspectRatioFloat,
                maxWidth = maxW,
                maxHeight = maxH
            )
            if (resolvedHint != null) {
                builder.setSourceRectHint(resolvedHint)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val isCasting = viewModel.castState.value.isCastingActive
            val canAutoEnter = isPiPAutoEnterEligible(
                currentDest,
                pState.copy(isPlaying = isPlaying),
                isInAppPip = isInAppPip,
                isCastingActive = isCasting
            )
            val canSeamlessResize = canEnterPiPManually(
                currentDest,
                pState,
                isInAppPip = isInAppPip,
                isCastingActive = isCasting
            ) && resolvedHint != null

            builder.setAutoEnterEnabled(canAutoEnter)
            builder.setSeamlessResizeEnabled(canSeamlessResize)
        }

        return builder.build()
    }

    private fun updatePiPParamsIfNeeded(isPlaying: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            try {
                setPictureInPictureParams(buildPiPParams(isPlaying))
            } catch (_: Exception) {
            }
        }
    }

    fun enterPiP() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            moveTaskToBack(true)
            return
        }
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            moveTaskToBack(true)
            return
        }
        if (isInPictureInPictureMode) return

        val currentDest = viewModel.currentDestination.value
        val pState = viewModel.playerState.value
        val isInAppPip = viewModel.isInAppPip.value
        val isCasting = viewModel.castState.value.isCastingActive

        if (!canEnterPiPManually(currentDest, pState, isInAppPip, isCasting)) {
            moveTaskToBack(true)
            return
        }

        manualPiPEntryInProgressUntilMs = System.currentTimeMillis() + 3000L
        playbackStopRequested = false
        isExitingToSystemPiP = true

        try {
            val entered = enterPictureInPictureMode(
                buildPiPParams(pState.isPlaying, includeSourceRectHint = true)
            )
            if (entered) {
                isInPiPMode = true
                wasInPiPMode = true
                suppressInAppPipControlsAfterSystemPiP = isInAppPip
            } else {
                isExitingToSystemPiP = false
                moveTaskToBack(true)
            }
        } catch (_: Exception) {
            try {
                val enteredFallback = enterPictureInPictureMode(
                    buildPiPParams(pState.isPlaying, includeSourceRectHint = false)
                )
                if (enteredFallback) {
                    isInPiPMode = true
                    wasInPiPMode = true
                    suppressInAppPipControlsAfterSystemPiP = isInAppPip
                } else {
                    isExitingToSystemPiP = false
                    moveTaskToBack(true)
                }
            } catch (e: Exception) {
                manualPiPEntryInProgressUntilMs = 0L
                isExitingToSystemPiP = false
                AppLogger.warn(LogCategory.PLAYER, "MainActivity", "Failed to enter Picture-in-Picture", e.message.orEmpty())
                moveTaskToBack(true)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()

        val alreadyInPiP =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                isInPictureInPictureMode

        val currentDest = viewModel.currentDestination.value
        val pState = viewModel.playerState.value
        val isInAppPip = viewModel.isInAppPip.value
        val isCasting = viewModel.castState.value.isCastingActive

        if (!alreadyInPiP && isPiPAutoEnterEligible(currentDest, pState, isInAppPip, isCasting)) {
            enterPiP()
        }
    }

    override fun onResume() {
        super.onResume()

        playbackStopRequested = false
        pipSwitchingToBackgroundAudio = false
        manualPiPEntryInProgressUntilMs = 0L
        isExitingToSystemPiP = false
        val inPipNow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (!inPipNow) {
            isInPiPMode = false
            wasInPiPMode = false
        }

        viewModel.playerManager.onAppForegrounded()

        val pState = viewModel.playerState.value
        val isExplicitAudio = com.prismplay.data.model.isAudioMediaRef(
            pState.uri,
            pState.title
        )

        if (!inPipNow && !isExplicitAudio && pState.isAudioOnlyMode) {
            viewModel.playerManager.setAudioOnlyMode(false)
        }
        viewModel.updateManager.onActivityResumed()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(
            isInPictureInPictureMode,
            newConfig
        )

        isInPiPMode = isInPictureInPictureMode
        isExitingToSystemPiP = false

        if (isInPictureInPictureMode) {
            wasInPiPMode = true
            manualPiPEntryInProgressUntilMs = 0L
            pipSwitchingToBackgroundAudio = false
            playbackStopRequested = false
            suppressInAppPipControlsAfterSystemPiP = viewModel.isInAppPip.value
            viewModel.playerManager.onAppForegrounded()
            updatePiPParamsIfNeeded(viewModel.playerState.value.isPlaying)
        } else {
            manualPiPEntryInProgressUntilMs = 0L
            val isStoppedState = lifecycle.currentState == Lifecycle.State.CREATED
            if (
                shouldStopPlaybackOnPiPExit(
                    isChangingConfigurations = isChangingConfigurations,
                    isFinishing = isFinishing,
                    isStoppedState = isStoppedState,
                    isSwitchingToBackgroundAudio = pipSwitchingToBackgroundAudio
                )
            ) {
                wasInPiPMode = false
                stopPlaybackNow()
            } else if (!pipSwitchingToBackgroundAudio && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                wasInPiPMode = false
                viewModel.playerManager.onAppForegrounded()
                val pState = viewModel.playerState.value
                val isExplicitAudio = com.prismplay.data.model.isAudioMediaRef(
                    pState.uri,
                    pState.title
                )
                if (!isExplicitAudio && pState.isAudioOnlyMode) {
                    viewModel.playerManager.setAudioOnlyMode(false)
                }
            }
        }
    }
}

@Composable
fun MainContent(
    viewModel: PlayerViewModel,
    isDarkTheme: Boolean,
    isInPiP: Boolean,
    isExitingToSystemPiP: Boolean = false,
    suppressInAppPipInitialControls: Boolean = false,
    hasMediaPermission: Boolean = true,
    onRequestMediaPermission: () -> Unit = {},
    onEnterPiP: () -> Unit,
    onVideoBoundsChanged: (Rect) -> Unit = {}
) {
    val currentDestination by viewModel.currentDestination.collectAsState()
    val continueWatching by viewModel.continueWatching.collectAsState()
    val history by viewModel.history.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val localVideos by viewModel.localVideos.collectAsState()
    val localAudio by viewModel.localAudio.collectAsState()
    val isLocalMediaLoading by viewModel.isLocalMediaLoading.collectAsState()
    val isContinueWatchingLoading by viewModel.isContinueWatchingLoading.collectAsState()
    val isHistoryLoading by viewModel.isHistoryLoading.collectAsState()
    val isBookmarksLoading by viewModel.isBookmarksLoading.collectAsState()
    val isFavoritesLoading by viewModel.isFavoritesLoading.collectAsState()
    val isVaultLoading by viewModel.isVaultLoading.collectAsState()
    val startupHints = remember { viewModel.startupUiHints }
    val selectedColorTheme by viewModel.selectedColorTheme.collectAsState()
    val userStoreTheme by viewModel.userStoreTheme.collectAsState()
    val selectedVisualStyle by viewModel.selectedVisualStyle.collectAsState()
    val themeError by viewModel.themeError.collectAsState()
    val diagnosticLogs by viewModel.diagnosticLogs.collectAsState()
    val crashReports by viewModel.crashReports.collectAsState()
    val diagnosticsFilter by viewModel.diagnosticsFilter.collectAsState()
    val playerCustomizationCategory by viewModel.playerCustomizationCategory.collectAsState()
    val playerCustomizationHighlightId by viewModel.playerCustomizationHighlightId.collectAsState()
    val isInAppPip by viewModel.isInAppPip.collectAsState()
    val isMiniAudioPlayerActive by viewModel.isMiniAudioPlayerActive.collectAsState()
    val queueState by viewModel.playbackQueueState.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val deepLinkEvent by viewModel.deepLinkEvent.collectAsState()
    val deepLinkFeedbackBanner by viewModel.deepLinkFeedbackBanner.collectAsState()
    val vaultTabRequest by viewModel.vaultTabRequest.collectAsState()
    val libraryFilterRequest by viewModel.libraryFilterRequest.collectAsState()
    val settingsPlayerState by viewModel.playerState.collectAsState()
    val castState by viewModel.castState.collectAsState()
    val hasCompletedWalkthrough by viewModel.hasCompletedWalkthrough.collectAsState()
    val iptvPlaylists by viewModel.iptv.playlists.collectAsState()
    val iptvFavorites by viewModel.iptv.favorites.collectAsState()
    val iptvRecentChannels by viewModel.iptv.recentChannels.collectAsState()
    val iptvChannels by viewModel.iptv.allChannels.collectAsState()
    val sessionVideoEnhancement by viewModel.sessionVideoEnhancement.collectAsState()
    val effectiveEnhancementConfig = if (settings.rememberVideoAdjustments) {
        settings.toVideoEnhancementConfig()
    } else {
        sessionVideoEnhancement
    }
    val pipNightModeDimAlpha = com.prismplay.player.VideoEnhancementEngine.computeNightModeDimAlpha(
        enabled = effectiveEnhancementConfig.nightModeEnabled,
        intensity = effectiveEnhancementConfig.nightModeIntensity
    )
    val remoteM3uPlaylistCount = remember(iptvPlaylists) {
        iptvPlaylists.count { it.sourceType == com.prismplay.data.model.IptvSourceType.REMOTE_URL }
    }
    val libraryBackupItemCount = remember(
        iptvPlaylists,
        iptvFavorites,
        iptvRecentChannels,
        playlists,
        bookmarks,
        favorites,
        history
    ) {
        iptvPlaylists.size +
            iptvFavorites.size +
            iptvRecentChannels.size +
            playlists.size +
            bookmarks.size +
            favorites.size +
            history.size
    }
    var showBackgroundQueueHub by remember { mutableStateOf(false) }
    var showGestureSpeedHub by remember { mutableStateOf(false) }
    var showCastQuickActionsHub by remember { mutableStateOf(false) }
    var showGlobalCastPicker by remember { mutableStateOf(false) }
    val themeRevealController = LocalThemeRevealController.current
    val themeRevealScope = rememberCoroutineScope()
    val prefersReducedMotion = PrismTheme.prefersReducedMotion
    val triggerThemeReveal: (Color?, () -> Unit) -> Unit = { accentColor, applyBlock ->
        if (themeRevealController != null) {
            val capturedOrigin = themeRevealController.consumePendingOrigin()
            themeRevealScope.launch {
                themeRevealController.triggerReveal(
                    origin = capturedOrigin,
                    prefersReducedMotion = prefersReducedMotion,
                    accentColor = accentColor,
                    applyTheme = applyBlock
                )
            }
        } else {
            applyBlock()
        }
    }
    LaunchedEffect(isInPiP) {
        if (isInPiP) {
            showBackgroundQueueHub = false
            showGestureSpeedHub = false
            showCastQuickActionsHub = false
            if (showGlobalCastPicker) {
                showGlobalCastPicker = false
                viewModel.closeCastDevicePicker()
            }
        }
    }

    val saveableStateHolder = rememberSaveableStateHolder()
    val context = LocalContext.current

    BackHandler(enabled = currentDestination == AppDestination.HOME && isInAppPip && !isInPiP) {
        (context as? MainActivity)?.enterPiP()
    }

    BackHandler(enabled = currentDestination != AppDestination.HOME && !isInPiP) {
        viewModel.navigateBack()
    }

    if (isInPiP) {
        NativePipVideoView(
            playerManager = viewModel.playerManager,
            pipSubtitleStyle = settings.toPipSubtitleStyle(),
            nightModeDimAlpha = pipNightModeDimAlpha,
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    val primaryTabs = remember(settings.navOrder, settings.navHiddenItems) {
        resolveVisibleNavItems(settings.navOrder, settings.navHiddenItems)
            .map { it.destination }
            .ifEmpty { listOf(AppDestination.HOME) }
    }
    val isPrimaryTab = currentDestination in primaryTabs

    val showFloatingNav =
        currentDestination != AppDestination.PLAYER &&
            currentDestination != AppDestination.SETTINGS &&
            (currentDestination != AppDestination.PLAYLISTS || isPrimaryTab) &&
            currentDestination != AppDestination.ABOUT &&
            currentDestination != AppDestination.FAQ &&
            currentDestination != AppDestination.DIAGNOSTICS &&
            currentDestination != AppDestination.COLOR_THEME &&
            currentDestination != AppDestination.NAV_BAR_STYLE &&
            currentDestination != AppDestination.MAIN_SUBTITLE_SETTINGS &&
            currentDestination != AppDestination.PIP_SUBTITLE_SETTINGS &&
            currentDestination != AppDestination.PLAYER_CUSTOMIZATION &&
            !isInPiP

    val navBarHeight = prismNavClearance(
        style = settings.navStyle,
        compactMode = settings.navCompactMode,
        showLabels = settings.navShowLabels
    )
    val systemBottomInset =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val topNavClearance = 0.dp

    val bottomNavClearance =
        if (showFloatingNav) {
            navBarHeight + systemBottomInset
        } else {
            systemBottomInset
        }

    val showMiniAudioBar =
        isMiniAudioPlayerActive &&
            !isInAppPip &&
            currentDestination != AppDestination.PLAYER &&
            !isInPiP &&
            settingsPlayerState.uri.isNotBlank()

    val contentBottomClearance =
        bottomNavClearance + if (showMiniAudioBar) MINI_AUDIO_BAR_CLEARANCE_DP else 0.dp

    val themeColors = PrismTheme.colors
    val rootBackground = if (currentDestination == AppDestination.PLAYER) {
        PlayerPalette.background
    } else {
        themeColors.background
    }
    val showGlassBackdrop = selectedVisualStyle == PrismVisualStyle.GLASSY &&
        currentDestination != AppDestination.PLAYER

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(rootBackground)
    ) {
        if (currentDestination != AppDestination.PLAYER) {
            val isDarkSurface = themeColors.isDark
            val intensity = if (showGlassBackdrop) 1.22f else 0.48f
            val keyGlow = themeColors.accent.copy(alpha = ((if (isDarkSurface) 0.18f else 0.14f) * intensity).coerceAtMost(0.28f))
            val zenithGlow = Color.White.copy(alpha = ((if (isDarkSurface) 0.055f else 0.26f) * intensity).coerceAtMost(0.34f))
            val rimGlow = themeColors.accent.copy(alpha = ((if (isDarkSurface) 0.09f else 0.065f) * intensity).coerceAtMost(0.18f))
            val counterGlow = themeColors.secondaryAccent.copy(alpha = ((if (isDarkSurface) 0.13f else 0.10f) * intensity).coerceAtMost(0.22f))
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .prismGlassBackdropBlur(radius = 72.dp)
                    .drawBehind {
                        // Primary ambient key light (top-left)
                        val keyRadius = size.maxDimension * 0.60f
                        val keyCenter = Offset(size.width * 0.12f, size.height * 0.08f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(keyGlow, keyGlow.copy(alpha = keyGlow.alpha * 0.35f), Color.Transparent),
                                center = keyCenter,
                                radius = keyRadius
                            ),
                            radius = keyRadius,
                            center = keyCenter
                        )
                        // Subtle zenith overhead light wash for vertical depth
                        val zenithRadius = size.maxDimension * 0.48f
                        val zenithCenter = Offset(size.width * 0.50f, -size.height * 0.06f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(zenithGlow, Color.Transparent),
                                center = zenithCenter,
                                radius = zenithRadius
                            ),
                            radius = zenithRadius,
                            center = zenithCenter
                        )
                        // Mid-edge diffused rim wash (right)
                        val rimRadius = size.maxDimension * 0.46f
                        val rimCenter = Offset(size.width * 0.92f, size.height * 0.38f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(rimGlow, Color.Transparent),
                                center = rimCenter,
                                radius = rimRadius
                            ),
                            radius = rimRadius,
                            center = rimCenter
                        )
                        // Secondary counter-glow (bottom-right)
                        val counterRadius = size.maxDimension * 0.58f
                        val counterCenter = Offset(size.width * 0.84f, size.height * 0.90f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(counterGlow, counterGlow.copy(alpha = counterGlow.alpha * 0.30f), Color.Transparent),
                                center = counterCenter,
                                radius = counterRadius
                            ),
                            radius = counterRadius,
                            center = counterCenter
                        )
                    }
            )
        }
        val isLandscapeCompact = maxHeight < 480.dp && maxWidth > maxHeight

        val pagerState = rememberPagerState(
            initialPage = maxOf(0, primaryTabs.indexOf(currentDestination))
        ) {
            primaryTabs.size
        }

        val latestPrimaryTabs by rememberUpdatedState(primaryTabs)
        val latestIsPrimaryTab by rememberUpdatedState(isPrimaryTab)
        val latestDestination by rememberUpdatedState(currentDestination)

        LaunchedEffect(currentDestination, primaryTabs) {
            if (isPrimaryTab) {
                val targetPageIndex = primaryTabs.indexOf(currentDestination)
                if (targetPageIndex >= 0 && targetPageIndex != pagerState.currentPage) {
                    pagerState.animateScrollToPage(
                        page = targetPageIndex,
                        animationSpec = androidx.compose.animation.core.spring(
                            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioLowBouncy,
                            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                        )
                    )
                }
            }
        }

        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.collect { settledPage ->
                if (latestIsPrimaryTab) {
                    val targetDest = latestPrimaryTabs.getOrNull(settledPage)
                    if (targetDest != null && targetDest != latestDestination) {
                        viewModel.navigateTo(targetDest)
                    }
                }
            }
        }

        val renderDestination: @Composable (AppDestination) -> Unit = { destination ->
            saveableStateHolder.SaveableStateProvider(key = destination.id) {
                when (destination) {
                    AppDestination.HOME -> {
                        HomeScreen(
                            continueWatching = continueWatching,
                            history = history,
                            localVideos = localVideos,
                            localAudio = localAudio,
                            favorites = favorites,
                            curatedStreams = viewModel.repository.getCuratedStreams(),
                            isDarkTheme = isDarkTheme,
                            topNavClearance = topNavClearance,
                            bottomNavClearance = contentBottomClearance,
                            hasMediaPermission = hasMediaPermission,
                            onRequestMediaPermission = onRequestMediaPermission,
                            onToggleTheme = {
                                val nextQuickTheme = when (com.prismplay.ui.theme.ThemeProvider.quickSlotForTheme(selectedColorTheme)) {
                                    com.prismplay.ui.theme.QuickThemeSlot.LIGHT -> com.prismplay.ui.theme.PrismColorTheme.ClassicDark
                                    com.prismplay.ui.theme.QuickThemeSlot.DARK -> com.prismplay.ui.theme.ThemeProvider.resolveStoreTheme(userStoreTheme)
                                    com.prismplay.ui.theme.QuickThemeSlot.CUSTOM -> com.prismplay.ui.theme.PrismColorTheme.MinimalWhite
                                }
                                triggerThemeReveal(nextQuickTheme.palette.accent) { viewModel.toggleThemeQuick() }
                            },
                            onPlayMedia = { uri, title, startPos, isStream, dur ->
                                viewModel.playMedia(
                                    uri,
                                    title,
                                    startPos,
                                    isStream = isStream,
                                    knownDurationMs = dur
                                )
                            },
                            onToggleFavorite = { uri, title, dur, res, isStream ->
                                viewModel.toggleFavorite(
                                    uri,
                                    title,
                                    dur,
                                    res,
                                    isStream
                                )
                            },
                            onNavigateToOnline = {
                                viewModel.navigateTo(AppDestination.ONLINE)
                            },
                            onNavigateToIptv = {
                                viewModel.navigateTo(AppDestination.IPTV)
                            },
                            onNavigateToLibrary = {
                                viewModel.openLibraryFilter(0)
                            },
                            onNavigateToVideos = {
                                viewModel.openLibraryFilter(1)
                            },
                            onNavigateToAudio = {
                                viewModel.openLibraryFilter(2)
                            },
                            onNavigateToPlaylists = {
                                viewModel.openVaultTab(0)
                            },
                            onNavigateToFavorites = {
                                viewModel.openVaultTab(1)
                            },
                            onNavigateToHistory = {
                                viewModel.openVaultTab(2)
                            },
                            onNavigateToSettings = {
                                viewModel.navigateTo(AppDestination.SETTINGS)
                            },
                            selectedColorTheme = selectedColorTheme,
                            userStoreTheme = userStoreTheme,
                            isLoadingMedia = isLocalMediaLoading,
                            isLoadingLibraryData = isContinueWatchingLoading || isFavoritesLoading || isHistoryLoading,
                            startupHints = startupHints,
                            onPlayFromQueue = { queue, idx, sourceType, sourceLabel, startPos ->
                                val target = queue.getOrNull(idx) ?: return@HomeScreen
                                val isIptvSource = sourceType == com.prismplay.player.QueueSourceType.IPTV
                                if (!isIptvSource && (target.isStream || sourceType == com.prismplay.player.QueueSourceType.ONLINE_STREAM)) {
                                    viewModel.resolveAndPlayStream(
                                        url = target.uri,
                                        title = target.title,
                                        headers = target.headers,
                                        drmLicenseType = target.drmLicenseType,
                                        drmLicenseKey = target.drmLicenseKey,
                                        startPosMs = startPos
                                    )
                                } else {
                                    viewModel.playMedia(
                                        uri = target.uri,
                                        title = target.title,
                                        startPosMs = startPos,
                                        headers = target.headers,
                                        drmLicenseType = target.drmLicenseType,
                                        drmLicenseKey = target.drmLicenseKey,
                                        isStream = target.isStream,
                                        queue = queue,
                                        queueIndex = idx,
                                        knownDurationMs = target.durationMs,
                                        queueSourceType = sourceType,
                                        queueSourceLabel = sourceLabel
                                    )
                                }
                            },
                            onDismissContinueWatching = { uri ->
                                viewModel.dismissContinueWatching(uri)
                            },
                            onRestartContinueWatching = { entry ->
                                viewModel.restartContinueWatchingEntry(entry)
                            },
                            onClearContinueWatching = {
                                viewModel.clearContinueWatching()
                            }
                        )
                    }

                    AppDestination.DISCOVER -> {
                        DiscoverScreen(
                            localVideos = localVideos,
                            localAudio = localAudio,
                            favorites = favorites,
                            playlists = playlists,
                            history = history,
                            bookmarks = bookmarks,
                            curatedStreams = viewModel.repository.getCuratedStreams(),
                            iptvChannels = iptvChannels,
                            topNavClearance = topNavClearance,
                            bottomNavClearance = contentBottomClearance,
                            onPlayQueue = { queue, idx, sourceType, sourceLabel, startPos ->
                                val target = queue.getOrNull(idx) ?: return@DiscoverScreen
                                viewModel.playMedia(
                                    uri = target.uri,
                                    title = target.title,
                                    startPosMs = startPos,
                                    isStream = target.isStream,
                                    queue = queue,
                                    queueIndex = idx,
                                    knownDurationMs = target.durationMs,
                                    queueSourceType = sourceType,
                                    queueSourceLabel = sourceLabel,
                                    allowSavedResume = startPos > 0L
                                )
                            },
                            onPlayStream = { url, title, headers, drmType, drmKey ->
                                viewModel.resolveAndPlayStream(
                                    url = url,
                                    title = title,
                                    headers = headers,
                                    drmLicenseType = drmType,
                                    drmLicenseKey = drmKey
                                )
                            },
                            onPlayIptvChannel = { channel ->
                                viewModel.iptv.playChannel(channel)
                            },
                            onToggleFavorite = { uri, title, dur, res, isStream ->
                                viewModel.toggleFavorite(uri, title, dur, res, isStream)
                            },
                            onAddToPlaylist = { playlistId, uri, title, dur ->
                                viewModel.addToPlaylist(playlistId, uri, title, dur)
                            },
                            onCreatePlaylist = { name ->
                                viewModel.createPlaylist(name)
                            },
                            onNavigateToLibrary = { viewModel.navigateTo(AppDestination.LIBRARY) },
                            onNavigateToVault = { viewModel.openVaultTab(0) },
                            onNavigateToOnline = { viewModel.navigateTo(AppDestination.ONLINE) },
                            onNavigateToIptv = { viewModel.navigateTo(AppDestination.IPTV) }
                        )
                    }

                    AppDestination.LIBRARY -> {
                        VideoLibraryScreen(
                            videos = localVideos,
                            audioItems = localAudio,
                            favorites = favorites,
                            playlists = playlists,
                            topNavClearance = topNavClearance,
                            bottomNavClearance = contentBottomClearance,
                            hasMediaPermission = hasMediaPermission,
                            onRequestMediaPermission = onRequestMediaPermission,
                            onPlayVideo = { uri, title, queue, idx ->
                                val dur = queue.getOrNull(idx)?.durationMs ?: 0L
                                viewModel.playMedia(
                                    uri = uri,
                                    title = title,
                                    startPosMs = 0L,
                                    isStream = false,
                                    queue = queue,
                                    queueIndex = idx,
                                    knownDurationMs = dur
                                )
                            },
                            onToggleFavorite = { video ->
                                viewModel.toggleFavorite(
                                    uri = video.uri,
                                    title = video.title,
                                    durationMs = video.durationMs,
                                    resolution = video.resolution,
                                    isStream = false
                                )
                            },
                            onAddToPlaylist = { playlistId, video ->
                                viewModel.addToPlaylist(
                                    playlistId,
                                    video.uri,
                                    video.title,
                                    video.durationMs
                                )
                            },
                            onCreatePlaylist = { name ->
                                viewModel.createPlaylist(name)
                            },
                            onRefresh = {
                                viewModel.loadLocalVideos(force = true)
                            },
                            onOpenVault = {
                                viewModel.openVaultTab(0)
                            },
                            requestedFilterIndex = libraryFilterRequest,
                            onFilterRequestConsumed = {
                                viewModel.consumeLibraryFilterRequest()
                            },
                            isLoadingMedia = isLocalMediaLoading,
                            onPlayQueue = { queue, idx, sourceType, sourceLabel ->
                                val target = queue.getOrNull(idx) ?: return@VideoLibraryScreen
                                viewModel.playMedia(
                                    uri = target.uri,
                                    title = target.title,
                                    startPosMs = 0L,
                                    isStream = false,
                                    queue = queue,
                                    queueIndex = idx,
                                    knownDurationMs = target.durationMs,
                                    queueSourceType = sourceType,
                                    queueSourceLabel = sourceLabel
                                )
                            },
                            watchHistory = history,
                            onResumeQueue = { queue, idx, sourceType, sourceLabel, startPosMs ->
                                val target = queue.getOrNull(idx) ?: return@VideoLibraryScreen
                                viewModel.playMedia(
                                    uri = target.uri,
                                    title = target.title,
                                    startPosMs = startPosMs,
                                    isStream = false,
                                    queue = queue,
                                    queueIndex = idx,
                                    knownDurationMs = target.durationMs,
                                    queueSourceType = sourceType,
                                    queueSourceLabel = sourceLabel,
                                    allowSavedResume = startPosMs > 0L
                                )
                            },
                            onMediaDeleted = { deletedUris ->
                                viewModel.onLocalMediaDeleted(deletedUris)
                            }
                        )
                    }

                    AppDestination.ONLINE -> {
                        OnlineStreamScreen(
                            bookmarks = bookmarks,
                            history = history,
                            topNavClearance = topNavClearance,
                            bottomNavClearance = contentBottomClearance,
                            onPlayStream = { url, title, headers ->
                                viewModel.resolveAndPlayStream(
                                    url = url,
                                    title = title,
                                    headers = headers
                                )
                            },
                            onPlayStreamWithDrm = { url, title, headers, drmType, drmKey ->
                                viewModel.resolveAndPlayStream(
                                    url = url,
                                    title = title,
                                    headers = headers,
                                    drmLicenseType = drmType,
                                    drmLicenseKey = drmKey
                                )
                            },
                            onAddBookmark = { url, title, ua, ref, auth ->
                                viewModel.addBookmark(url, title, ua, ref, auth)
                            },
                            onDeleteBookmark = { id ->
                                viewModel.deleteBookmark(id)
                            },
                            onDeleteHistoryItem = { uri ->
                                viewModel.deleteHistoryItem(uri)
                            },
                            isLoadingData = isBookmarksLoading || isHistoryLoading,
                            expectedBookmarksCount = startupHints.bookmarksCount,
                            expectedHistoryCount = startupHints.historyCount,
                            onPlayStreamQueue = { queue, idx, _ ->
                                val target = queue.getOrNull(idx) ?: return@OnlineStreamScreen
                                viewModel.resolveAndPlayStream(
                                    url = target.uri,
                                    title = target.title,
                                    headers = target.headers,
                                    drmLicenseType = target.drmLicenseType,
                                    drmLicenseKey = target.drmLicenseKey
                                )
                            }
                        )
                    }

                    AppDestination.IPTV -> {
                        IptvScreen(
                            controller = viewModel.iptv,
                            topNavClearance = topNavClearance,
                            bottomNavClearance = contentBottomClearance
                        )
                    }

                    AppDestination.PLAYLISTS -> {
                        PlaylistsScreen(
                            playlists = playlists,
                            favorites = favorites,
                            history = history,
                            localVideos = localVideos + localAudio,
                            curatedStreams = viewModel.repository.getCuratedStreams(),
                            topNavClearance = topNavClearance,
                            bottomNavClearance = contentBottomClearance,
                            getPlaylistItems = { id ->
                                viewModel.getPlaylistItems(id)
                            },
                            onCreatePlaylist = { name ->
                                viewModel.createPlaylist(name)
                            },
                            onDeletePlaylist = { id ->
                                viewModel.deletePlaylist(id)
                            },
                            onAddToPlaylist = { playlistId, uri, title, dur ->
                                viewModel.addToPlaylist(
                                    playlistId,
                                    uri,
                                    title,
                                    dur
                                )
                            },
                            onRemovePlaylistItem = { itemId ->
                                viewModel.removePlaylistItem(itemId)
                            },
                            onPlayMedia = {
                                    uri, title, startPos, isStream, queue, idx ->
                                val dur = queue.getOrNull(idx)?.durationMs ?: 0L
                                viewModel.playMedia(
                                    uri = uri,
                                    title = title,
                                    startPosMs = startPos,
                                    isStream = isStream,
                                    queue = queue,
                                    queueIndex = idx,
                                    knownDurationMs = dur
                                )
                            },
                            onToggleFavorite = { uri, title, dur, res, isStream ->
                                viewModel.toggleFavorite(
                                    uri,
                                    title,
                                    dur,
                                    res,
                                    isStream
                                )
                            },
                            onDeleteHistoryItem = { uri ->
                                viewModel.deleteHistoryItem(uri)
                            },
                            onClearAllHistory = {
                                viewModel.clearAllHistory()
                            },
                            bookmarks = bookmarks,
                            onDeleteBookmark = { id ->
                                viewModel.deleteBookmark(id)
                            },
                            showBackButton = !isPrimaryTab,
                            requestedTabIndex = vaultTabRequest,
                            onTabRequestConsumed = {
                                viewModel.consumeVaultTabRequest()
                            },
                            onBack = {
                                viewModel.navigateBack()
                            },
                            isLoadingData = isVaultLoading,
                            onPlayMediaWithSource = { uri, title, startPos, isStream, queue, idx, sourceType, sourceLabel ->
                                val dur = queue.getOrNull(idx)?.durationMs ?: 0L
                                viewModel.playMedia(
                                    uri = uri,
                                    title = title,
                                    startPosMs = startPos,
                                    isStream = isStream,
                                    queue = queue,
                                    queueIndex = idx,
                                    knownDurationMs = dur,
                                    queueSourceType = sourceType,
                                    queueSourceLabel = sourceLabel
                                )
                            }
                        )
                    }

                    AppDestination.SETTINGS -> {
                        SettingsScreen(
                            settings = settings,
                            selectedColorTheme = selectedColorTheme,
                            selectedVisualStyle = selectedVisualStyle,
                            topNavClearance = topNavClearance,
                            bottomNavClearance = contentBottomClearance,
                            onOpenColorThemes = {
                                viewModel.navigateTo(AppDestination.COLOR_THEME)
                            },
                            onOpenNavBarStyles = {
                                viewModel.navigateTo(AppDestination.NAV_BAR_STYLE)
                            },
                            onOpenPlayerCustomization = {
                                viewModel.openPlayerCustomization(com.prismplay.player.CustomizationCategory.HUD)
                            },
                            onUpdateNavStyle = {
                                viewModel.updateNavStyle(it)
                            },
                            onUpdateSwipeScreenStyle = {
                                viewModel.updateSwipeScreenStyle(it)
                            },
                            onUpdateNavCompactMode = {
                                viewModel.updateNavCompactMode(it)
                            },
                            onUpdateNavShowLabels = {
                                viewModel.updateNavShowLabels(it)
                            },
                            onMoveNavItem = { id, dir ->
                                viewModel.moveNavItem(id, dir)
                            },
                            onToggleNavItemVisibility = { id ->
                                viewModel.toggleNavItemVisibility(id)
                            },
                            onUpdateStreamBufferMode = {
                                viewModel.updateStreamBufferMode(it)
                            },
                            onUpdateSpeed = {
                                viewModel.updateDefaultSpeed(it)
                            },
                            onUpdateTempSpeed = {
                                viewModel.updateTempSpeed(it)
                            },
                            onUpdateSeekDuration = {
                                viewModel.updateSeekDuration(it)
                            },
                            onUpdateBrightnessGesture = {
                                viewModel.updateBrightnessGesture(it)
                            },
                            onUpdateVolumeGesture = {
                                viewModel.updateVolumeGesture(it)
                            },
                            onUpdateSeekGesture = {
                                viewModel.updateSeekGesture(it)
                            },
                            onUpdateKeepAwake = {
                                viewModel.updateKeepAwake(it)
                            },
                            onUpdateResumePlayback = {
                                viewModel.updateResumePlayback(it)
                            },
                            onUpdateControlsTimeout = {
                                viewModel.updateControlsTimeout(it)
                            },
                            onOpenMainSubtitleSettings = {
                                viewModel.navigateTo(AppDestination.MAIN_SUBTITLE_SETTINGS)
                            },
                            onOpenPipSubtitleSettings = {
                                viewModel.navigateTo(AppDestination.PIP_SUBTITLE_SETTINGS)
                            },
                            onUpdateAspectRatio = {
                                viewModel.updateAspectRatio(it)
                            },
                            onUpdateVideoUnderNotch = {
                                viewModel.updateVideoUnderNotch(it)
                            },
                            onUpdateStreamingQualityLimit = {
                                viewModel.updateStreamingQualityLimit(it)
                            },
                            logCount = diagnosticLogs.size,
                            crashReportCount = crashReports.size,
                            onOpenDiagnostics = {
                                viewModel.openDiagnostics(LogViewerFilter.ALL)
                            },
                            onOpenCrashReports = {
                                viewModel.openDiagnostics(LogViewerFilter.CRASHES)
                            },
                            onClearDiagnosticLogs = {
                                viewModel.clearDiagnosticLogs()
                            },
                            onNavigateToAbout = {
                                viewModel.navigateTo(AppDestination.ABOUT)
                            },
                            onNavigateToFaq = {
                                viewModel.navigateTo(AppDestination.FAQ)
                            },
                            updateState = updateState,
                            onCheckForUpdates = {
                                viewModel.updateManager.checkForUpdates(isManual = true)
                            },
                            onStartUpdateDownload = {
                                viewModel.updateManager.startUpdateDownloadAndInstall()
                            },
                            onOpenUpdateDialog = {
                                viewModel.updateManager.openUpdateDialog()
                            },
                            onOpenGitHubReleasePage = {
                                viewModel.updateManager.openGitHubReleaseInBrowser()
                            },
                            onToggleUpdateNotifications = { enabled ->
                                viewModel.updateManager.setUpdateNotificationsEnabled(enabled)
                            },
                            onNotifyLatestVersion = {
                                viewModel.updateManager.notifyAboutLatestVersion()
                            },
                            onCancelUpdateDownload = {
                                viewModel.updateManager.cancelActiveDownload()
                            },
                            onRestartFreshUpdateDownload = {
                                viewModel.updateManager.restartUpdateDownloadFromScratch()
                            },
                            onEnsureWhatsNewLoaded = {
                                viewModel.updateManager.ensureWhatsNewLoaded()
                            },
                            onRefreshWhatsNew = {
                                viewModel.updateManager.refreshWhatsNewCatalog(force = true)
                            },
                            onLoadMoreWhatsNew = {
                                viewModel.updateManager.loadMoreWhatsNewReleases()
                            },
                            onOpenWhatsNewReleaseUrl = { url ->
                                viewModel.updateManager.openGitHubReleaseInBrowser(url)
                            },
                            remoteM3uPlaylistCount = remoteM3uPlaylistCount,
                            libraryBackupItemCount = libraryBackupItemCount,
                            onExportSettings = { uri, callback ->
                                viewModel.exportSettingsToUri(context, uri, callback)
                            },
                            onImportSettings = { uri, callback ->
                                viewModel.importSettingsFromUri(context, uri, callback)
                            },
                            onExportM3uLinks = { uri, callback ->
                                viewModel.exportLibraryBackupToUri(context, uri, callback)
                            },
                            onImportM3uLinks = { uri, callback ->
                                viewModel.importLibraryBackupFromUri(context, uri, callback)
                            },
                            playerState = settingsPlayerState,
                            hasCompletedWalkthrough = hasCompletedWalkthrough,
                            onPlayWalkthrough = { startFeatureId ->
                                viewModel.launchInteractiveWalkthrough(startFeatureId)
                            },
                            castState = castState,
                            onUpdateCastDiscoveryEnabled = { viewModel.updateCastDiscoveryEnabled(it) },
                            onUpdateCastAutoDiscoverOnOpen = { viewModel.updateCastAutoDiscoverOnOpen(it) },
                            onUpdateCastStopDiscoveryOnClose = { viewModel.updateCastStopDiscoveryOnClose(it) },
                            onUpdateCastPreferredProtocol = { viewModel.updateCastPreferredProtocol(it) },
                            onUpdateCastDisconnectBehavior = { viewModel.updateCastDisconnectBehavior(it) },
                            onOpenCastDiagnostics = { viewModel.openDiagnostics(LogViewerFilter.CAST) },
                            onOpenCastQuickActions = { showCastQuickActionsHub = true },
                            onOpenCastDevicePicker = {
                                viewModel.openCastDevicePicker()
                                showGlobalCastPicker = true
                            },
                            onOpenPlayerCustomizationCategory = { category, highlightId ->
                                viewModel.openPlayerCustomization(category, highlightId)
                            },
                            onNavigateToOnlineStream = {
                                viewModel.navigateTo(AppDestination.ONLINE)
                            },
                            onNavigateToIptv = {
                                viewModel.navigateTo(AppDestination.IPTV)
                            },
                            onOpenBackgroundQueueHub = {
                                showBackgroundQueueHub = true
                            },
                            onOpenGestureSpeedHub = {
                                showGestureSpeedHub = true
                            },
                            onBack = {
                                viewModel.navigateBack()
                            }
                        )
                    }

                    AppDestination.DIAGNOSTICS -> {
                        DiagnosticsScreen(
                            logs = diagnosticLogs,
                            crashReports = crashReports,
                            selectedFilter = diagnosticsFilter,
                            onSelectFilter = {
                                viewModel.updateDiagnosticsFilter(it)
                            },
                            onClearLogs = {
                                viewModel.clearDiagnosticLogs()
                            },
                            onBack = {
                                viewModel.navigateBack()
                            },
                            bottomNavClearance = contentBottomClearance
                        )
                    }

                    AppDestination.COLOR_THEME -> {
                        ColorThemeScreen(
                            selectedTheme = selectedColorTheme,
                            selectedVisualStyle = selectedVisualStyle,
                            userStoreTheme = userStoreTheme,
                            themeError = themeError,
                            onDismissError = {
                                viewModel.clearThemeError()
                            },
                            onResetDefaults = {
                                triggerThemeReveal(com.prismplay.ui.theme.PrismColorTheme.default.palette.accent) {
                                    viewModel.resetThemeDefaults()
                                }
                            },
                            onSelectTheme = { theme ->
                                if (theme != selectedColorTheme) {
                                    triggerThemeReveal(theme.palette.accent) { viewModel.updateColorTheme(theme) }
                                }
                            },
                            onSelectVisualStyle = { style ->
                                if (style != selectedVisualStyle) {
                                    triggerThemeReveal(selectedColorTheme.palette.accent) { viewModel.updateVisualStyle(style) }
                                }
                            },
                            onOpenThemeBuilder = {
                                viewModel.navigateTo(AppDestination.CUSTOM_THEME_BUILDER)
                            },
                            onBack = {
                                viewModel.navigateBack()
                            }
                        )
                    }

                    AppDestination.CUSTOM_THEME_BUILDER -> {
                        CustomThemeBuilderScreen(
                            selectedTheme = selectedColorTheme,
                            selectedVisualStyle = selectedVisualStyle,
                            settings = settings,
                            onSelectTheme = { theme ->
                                if (theme != selectedColorTheme) {
                                    triggerThemeReveal(theme.palette.accent) { viewModel.updateColorTheme(theme) }
                                }
                            },
                            onUpdateSettings = {
                                // settings updates if needed
                            },
                            onSelectSwipeScreenStyle = {
                                viewModel.updateSwipeScreenStyle(it)
                            },
                            onBack = {
                                viewModel.navigateBack()
                            }
                        )
                    }

                    AppDestination.NAV_BAR_STYLE -> {
                        NavBarStyleScreen(
                            settings = settings,
                            onSelectNavStyle = {
                                viewModel.updateNavStyle(it)
                            },
                            onUpdateCompactMode = {
                                viewModel.updateNavCompactMode(it)
                            },
                            onUpdateShowLabels = {
                                viewModel.updateNavShowLabels(it)
                            },
                            onBack = {
                                viewModel.navigateBack()
                            }
                        )
                    }

                    AppDestination.MAIN_SUBTITLE_SETTINGS -> {
                        MainSubtitleSettingsScreen(
                            settings = settings,
                            onUpdateFont = { viewModel.updateSubtitleFont(it) },
                            onUpdateFontSize = { viewModel.updateSubtitleFontSize(it) },
                            onUpdateFontWeight = { viewModel.updateSubtitleFontWeight(it) },
                            onUpdateTextColor = { viewModel.updateSubtitleTextColor(it) },
                            onUpdateBackgroundColor = { viewModel.updateSubtitleBackgroundColor(it) },
                            onUpdateBackgroundOpacity = { viewModel.updateSubtitleBackgroundOpacity(it) },
                            onUpdateEdgeType = { viewModel.updateSubtitleEdgeType(it) },
                            onUpdatePosition = { viewModel.updateSubtitlePosition(it) },
                            onResetDefaults = { viewModel.resetMainSubtitleDefaults() },
                            onBack = { viewModel.navigateBack() }
                        )
                    }

                    AppDestination.PIP_SUBTITLE_SETTINGS -> {
                        PipSubtitleSettingsScreen(
                            settings = settings,
                            onUpdateFont = { viewModel.updatePipSubtitleFont(it) },
                            onUpdateFontSize = { viewModel.updatePipSubtitleFontSize(it) },
                            onUpdateTextColor = { viewModel.updatePipSubtitleTextColor(it) },
                            onUpdateBackgroundColor = { viewModel.updatePipSubtitleBackgroundColor(it) },
                            onUpdateBackgroundOpacity = { viewModel.updatePipSubtitleBackgroundOpacity(it) },
                            onUpdateEdgeType = { viewModel.updatePipSubtitleEdgeType(it) },
                            onUpdatePosition = { viewModel.updatePipSubtitlePosition(it) },
                            onUpdateFontWeight = { viewModel.updatePipSubtitleFontWeight(it) },
                            onResetDefaults = { viewModel.resetPipSubtitleDefaults() },
                            onBack = { viewModel.navigateBack() }
                        )
                    }

                    AppDestination.PLAYER_CUSTOMIZATION -> {
                        PlayerCustomizationScreen(
                            settings = settings,
                            callbacks = buildPlayerCustomizationCallbacks(viewModel, context),
                            bottomNavClearance = contentBottomClearance,
                            initialCategory = playerCustomizationCategory,
                            highlightSettingId = playerCustomizationHighlightId,
                            onClearHighlight = { viewModel.clearPlayerCustomizationHighlight() },
                            onBack = { viewModel.navigateBack() }
                        )
                    }

                    AppDestination.ABOUT -> {
                        AboutScreen(
                            onBack = {
                                viewModel.navigateBack()
                            }
                        )
                    }

                    AppDestination.FAQ -> {
                        FaqScreen(
                            onBack = {
                                viewModel.navigateBack()
                            }
                        )
                    }

                    AppDestination.CLOUD_SYNC_HUB -> {
                        CloudSyncHubScreen(
                            onBack = { viewModel.navigateBack() },
                            remoteM3uPlaylistCount = remoteM3uPlaylistCount,
                            libraryBackupItemCount = libraryBackupItemCount,
                            onExportSettings = { uri, callback ->
                                viewModel.exportSettingsToUri(context, uri, callback)
                            },
                            onImportSettings = { uri, callback ->
                                viewModel.importSettingsFromUri(context, uri, callback)
                            },
                            onExportM3uLinks = { uri, callback ->
                                viewModel.exportLibraryBackupToUri(context, uri, callback)
                            },
                            onImportM3uLinks = { uri, callback ->
                                viewModel.importLibraryBackupFromUri(context, uri, callback)
                            }
                        )
                    }

                    AppDestination.GESTURE_TUTORIAL -> {
                        GestureTutorialWalkthroughScreen(
                            onBack = { viewModel.navigateBack() }
                        )
                    }

                    AppDestination.PLAYER -> {
                        PlayerScreenDestination(
                            viewModel = viewModel,
                            settings = settings,
                            isInPiP = isInPiP,
                            suppressChromeForSystemPiP = isExitingToSystemPiP,
                            onEnterPiP = onEnterPiP,
                            onOpenBackgroundQueueHub = {
                                showBackgroundQueueHub = true
                            },
                            onVideoBoundsChanged = onVideoBoundsChanged
                        )
                    }
                }
            }
        }

        if (isPrimaryTab && !isInPiP) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                userScrollEnabled = settings.swipeScreenStyle != SwipeScreenStyle.TAP_ONLY
            ) { page ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .swipeScreenPageEffect(
                            style = settings.swipeScreenStyle,
                            pageOffsetProvider = {
                                (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            }
                        )
                ) {
                    renderDestination(primaryTabs[page])
                }
            }
        } else {
            AnimatedContent(
                targetState = currentDestination,
                transitionSpec = {
                    val initialOrder = navigationTransitionOrder(initialState, settings.navOrder)
                    val targetOrder = navigationTransitionOrder(targetState, settings.navOrder)
                    val isForward = targetOrder >= initialOrder
                    val springSpecFloat = spring<Float>(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                    val springSpecInt = spring<IntOffset>(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                    (slideInHorizontally(
                        animationSpec = springSpecInt,
                        initialOffsetX = { fullWidth ->
                            if (isForward) (fullWidth * 0.15f).toInt() else -(fullWidth * 0.15f).toInt()
                        }
                    ) + fadeIn(springSpecFloat) + scaleIn(
                        initialScale = 0.98f,
                        animationSpec = springSpecFloat
                    )).togetherWith(
                        slideOutHorizontally(
                            animationSpec = springSpecInt,
                            targetOffsetX = { fullWidth ->
                                if (isForward) -(fullWidth * 0.12f).toInt() else (fullWidth * 0.12f).toInt()
                            }
                        ) + fadeOut(springSpecFloat)
                    )
                },
                label = "mainDestinationTransition",
                modifier = Modifier.fillMaxSize()
            ) { destination ->
                renderDestination(destination)
            }
        }

        AnimatedVisibility(
            visible = showFloatingNav,
            enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { it },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            PrismNavigationBar(
                currentDestination = currentDestination,
                style = settings.navStyle,
                position = NavigationPosition.BOTTOM,
                compactMode = settings.navCompactMode,
                showLabels = settings.navShowLabels,
                navOrder = settings.navOrder,
                hiddenItems = settings.navHiddenItems,
                onSelectDestination = {
                    viewModel.navigateTo(it)
                }
            )
        }

        if (isInAppPip && currentDestination != AppDestination.PLAYER) {
            InAppFloatingPipHost(
                viewModel = viewModel,
                pipSubtitleStyle = settings.toPipSubtitleStyle(),
                nightModeDimAlpha = pipNightModeDimAlpha,
                bottomClearance = bottomNavClearance,
                suppressChrome = isExitingToSystemPiP,
                initialShowControls = !suppressInAppPipInitialControls,
                onOpenQueueHub = { showBackgroundQueueHub = true },
                onVideoBoundsChanged = onVideoBoundsChanged
            )
        }

        MiniAudioPlayerBar(
            visible = showMiniAudioBar,
            playerState = settingsPlayerState,
            hasNext = queueState.hasNext,
            isLandscapeCompact = isLandscapeCompact,
            bottomClearance = bottomNavClearance,
            onExpand = { viewModel.expandFromMiniAudioPlayer() },
            onPlayPause = { viewModel.playerManager.togglePlayPause() },
            onSkipNext = { viewModel.playNextInQueue() },
            onOpenQueueHub = { showBackgroundQueueHub = true },
            onClose = { viewModel.closeMiniAudioPlayer() },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (showBackgroundQueueHub && !isInPiP) {
            com.prismplay.player.BackgroundAudioQueueManagerHubSheet(
                settings = settings,
                playerState = settingsPlayerState,
                queueState = queueState,
                isInAppPip = isInAppPip,
                isMiniAudioActive = isMiniAudioPlayerActive,
                onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                onSkipPrevious = { viewModel.playPreviousInQueue() },
                onSkipNext = { viewModel.playNextInQueue() },
                onToggleInAppPip = {
                    if (isInAppPip) {
                        viewModel.expandFromInAppPip()
                    } else {
                        viewModel.enterInAppPip()
                    }
                },
                onEnterSystemPip = {
                    (context as? MainActivity)?.enterPiP()
                },
                onToggleAudioOnlyMode = {
                    viewModel.playerManager.toggleAudioOnlyMode()
                },
                onMinimizeToMiniAudio = {
                    viewModel.enterMiniAudioPlayer()
                },
                onOpenPipSubtitleSettings = {
                    viewModel.navigateTo(AppDestination.PIP_SUBTITLE_SETTINGS)
                },
                onSelectQueueItem = { idx -> viewModel.playQueueItemAt(idx) },
                onRemoveQueueItem = { idx -> viewModel.removeQueueItem(idx) },
                onShuffleQueue = { viewModel.shuffleUpcomingQueue() },
                onClearUpcomingQueue = { viewModel.clearUpcomingQueue() },
                onDismiss = { showBackgroundQueueHub = false }
            )
        }

        if (showGestureSpeedHub && !isInPiP) {
            val activeSpeed = if (settingsPlayerState.uri.isNotBlank()) {
                settingsPlayerState.playbackSpeed
            } else {
                settings.defaultSpeed
            }
            com.prismplay.player.PlayerGestureSpeedHubSheet(
                settings = settings,
                currentSpeed = activeSpeed,
                onSelectSpeed = { speed ->
                    viewModel.updateDefaultSpeed(speed)
                    if (settingsPlayerState.uri.isNotBlank()) {
                        viewModel.playerManager.setPlaybackSpeed(speed)
                    }
                },
                onUpdateSeekDuration = { sec -> viewModel.updateSeekDuration(sec) },
                onUpdateGestureSensitivity = { sens -> viewModel.updateGestureSensitivity(sens) },
                onToggleGestureSetting = { key, enabled ->
                    when (key) {
                        "double_tap" -> viewModel.updateDoubleTapGesture(enabled)
                        "brightness" -> viewModel.updateBrightnessGesture(enabled)
                        "volume" -> viewModel.updateVolumeGesture(enabled)
                        "zoom" -> viewModel.updatePinchZoomGesture(enabled)
                    }
                },
                onDismiss = { showGestureSpeedHub = false }
            )
        }

        if (showCastQuickActionsHub && !isInPiP) {
            com.prismplay.cast.CastQuickActionsSheet(
                castState = castState,
                preferredProtocol = settings.resolvedCastProtocolPreference(),
                disconnectBehavior = settings.resolvedCastDisconnectBehavior(),
                hasActiveMedia = settingsPlayerState.uri.isNotBlank(),
                onTogglePlayPause = { viewModel.toggleCastPlayPause() },
                onSeekBy = { delta -> viewModel.seekCastBy(delta) },
                onVolumeChange = { vol -> viewModel.setCastVolumePercent(vol) },
                onSelectPreferredProtocol = { pref -> viewModel.updateCastPreferredProtocol(pref) },
                onSelectDisconnectBehavior = { behavior -> viewModel.updateCastDisconnectBehavior(behavior) },
                onRefreshDiscovery = { viewModel.refreshCastDiscovery() },
                onOpenDevicePicker = {
                    showCastQuickActionsHub = false
                    viewModel.openCastDevicePicker()
                    showGlobalCastPicker = true
                },
                onDisconnect = { viewModel.disconnectCast() },
                onOpenDiagnostics = { viewModel.openDiagnostics(LogViewerFilter.CAST) },
                onDismiss = { showCastQuickActionsHub = false }
            )
        }

        if (showGlobalCastPicker && !isInPiP) {
            val compatPreview = remember(showGlobalCastPicker, settingsPlayerState.uri, castState.activeDevice) {
                if (showGlobalCastPicker && settingsPlayerState.uri.isNotBlank()) {
                    viewModel.evaluateCurrentMediaForCast()
                } else {
                    null
                }
            }
            com.prismplay.cast.CastDevicePickerDialog(
                castState = castState,
                preferredProtocol = settings.resolvedCastProtocolPreference(),
                compatibilityResult = compatPreview,
                mediaTitle = settingsPlayerState.title,
                onSelectDevice = { dev ->
                    if (settingsPlayerState.uri.isNotBlank()) {
                        viewModel.connectAndCastCurrentMedia(dev)
                    } else {
                        viewModel.clearCastError()
                    }
                },
                onDisconnect = { viewModel.disconnectCast() },
                onRefreshDiscovery = { viewModel.refreshCastDiscovery() },
                onClearError = { viewModel.clearCastError() },
                onOpenQuickActions = { showCastQuickActionsHub = true },
                onDismiss = {
                    showGlobalCastPicker = false
                    viewModel.closeCastDevicePicker()
                }
            )
        }

        if (updateState.showUpdatePromptDialog && updateState.latestRelease != null && !isInPiP) {
            AppUpdateNotificationDialog(
                updateState = updateState,
                onUpdateNow = {
                    viewModel.updateManager.startUpdateDownloadAndInstall()
                },
                onLater = {
                    viewModel.updateManager.dismissUpdateDialogForSession()
                },
                onRetryDownload = {
                    viewModel.updateManager.startUpdateDownloadAndInstall()
                },
                onCancelDownload = {
                    viewModel.updateManager.cancelActiveDownload()
                },
                onOpenInstallPermissionSettings = {
                    viewModel.updateManager.openUnknownAppSourcesSettings()
                },
                onOpenGitHubRelease = {
                    viewModel.updateManager.openGitHubReleaseInBrowser()
                },
                onRestartFreshDownload = {
                    viewModel.updateManager.restartUpdateDownloadFromScratch()
                }
            )
        }

        if (!isInPiP) {
            com.prismplay.deeplink.DeepLinkOverlayHost(
                event = deepLinkEvent,
                feedbackBanner = deepLinkFeedbackBanner,
                onPlayNow = { items ->
                    viewModel.playIncomingMediaNow(items)
                },
                onAddToQueue = { items ->
                    viewModel.enqueueIncomingMedia(items)
                },
                onImportPlaylist = { uri, name, isRemote ->
                    viewModel.confirmImportExternalPlaylist(uri, name, isRemote)
                },
                onDirectPlayPlaylistStream = { uri, name, isRemote ->
                    viewModel.confirmDirectPlayPlaylistStream(uri, name, isRemote)
                },
                onConfirmAttachSubtitle = { uri, name, mime ->
                    viewModel.confirmAttachExternalSubtitle(uri, name, mime)
                },
                onRetryLastLink = {
                    viewModel.retryLastDeepLink()
                },
                onDismiss = {
                    viewModel.dismissDeepLinkEvent()
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

/**
 * Dedicated full-bleed video surface used exclusively while the Activity is in
 * Android's native OS Picture-in-Picture mode.
 * Ensures the native PiP window displays 100% video fitted with the correct aspect ratio
 * and renders independent PiP subtitles synchronized across resizing and orientation changes.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun NativePipVideoView(
    playerManager: ApexPlayerManager,
    modifier: Modifier = Modifier,
    pipSubtitleStyle: com.prismplay.data.preferences.PipSubtitleStyle = com.prismplay.data.preferences.PipSubtitleStyle.DEFAULT,
    nightModeDimAlpha: Float = 0f
) {
    val playerState by playerManager.uiState.collectAsState()
    val isDrmProtected = playerState.stats.drmStatus != "None" &&
        playerState.stats.drmStatus.isNotBlank() &&
        playerState.stats.drmStatus != "N/A"
    val targetDimAlpha = if (!playerState.isAudioOnlyMode) {
        nightModeDimAlpha.coerceIn(0f, com.prismplay.player.VideoEnhancementEngine.MAX_NIGHT_MODE_REDUCTION)
    } else {
        0f
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("native_pip_video_view"),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.runtime.key(isDrmProtected) {
            AndroidView(
                factory = { ctx ->
                    val createdView = if (!isDrmProtected) {
                        runCatching {
                            LayoutInflater.from(ctx).inflate(
                                R.layout.prism_texture_player_view,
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
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        setShutterBackgroundColor(if (isDrmProtected) AndroidColor.BLACK else AndroidColor.TRANSPARENT)
                        player = playerManager.player
                        com.prismplay.player.configurePlayerViewSubtitles(
                            subtitleView = subtitleView,
                            isInPiP = true,
                            hasBitmapOnlyCues = playerState.hasBitmapSubtitleCues && playerState.currentSubtitleText.isBlank(),
                            pipStyle = pipSubtitleStyle,
                            context = ctx,
                            useComposeOverlayInPiP = playerState.currentSubtitleText.isNotBlank()
                        )
                    }
                },
                update = { pv ->
                    if (pv.player != playerManager.player) {
                        pv.player = playerManager.player
                    }
                    pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    com.prismplay.player.configurePlayerViewSubtitles(
                        subtitleView = pv.subtitleView,
                        isInPiP = true,
                        hasBitmapOnlyCues = playerState.hasBitmapSubtitleCues && playerState.currentSubtitleText.isBlank(),
                        pipStyle = pipSubtitleStyle,
                        context = pv.context,
                        useComposeOverlayInPiP = playerState.currentSubtitleText.isNotBlank()
                    )
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Hardware-composited Night Mode low-brightness filter in native System PiP (strictly beneath subtitles & progress bar)
        if (targetDimAlpha > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = targetDimAlpha))
                    .testTag("native_pip_night_mode_dim")
            )
        }

        if (playerState.currentSubtitleText.isNotBlank()) {
            com.prismplay.player.PipSubtitleOverlayHost(
                text = playerState.currentSubtitleText,
                styledText = playerState.currentSubtitleStyledText,
                pipStyle = pipSubtitleStyle
            )
        }

        com.prismplay.player.PipPlaybackProgressIndicator(
            positionMs = playerState.currentPositionMs,
            durationMs = playerState.durationMs,
            isLiveStream = playerState.isLiveStream,
            isPlaying = playerState.isPlaying,
            isBuffering = playerState.isBuffering,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

internal fun navigationTransitionOrder(
    destination: AppDestination,
    navOrder: List<String> = emptyList()
): Int {
    val tabIndex = navOrder.indexOf(destination.id)
    if (tabIndex >= 0) return tabIndex
    return when (destination) {
        AppDestination.HOME -> 0
        AppDestination.DISCOVER -> 1
        AppDestination.LIBRARY -> 2
        AppDestination.PLAYLISTS -> 3
        AppDestination.ONLINE -> 4
        AppDestination.IPTV -> 5
        AppDestination.SETTINGS -> 20
        AppDestination.NAV_BAR_STYLE -> 21
        AppDestination.COLOR_THEME -> 22
        AppDestination.CUSTOM_THEME_BUILDER -> 23
        AppDestination.DIAGNOSTICS -> 24
        AppDestination.ABOUT -> 25
        AppDestination.FAQ -> 26
        AppDestination.MAIN_SUBTITLE_SETTINGS -> 27
        AppDestination.PIP_SUBTITLE_SETTINGS -> 28
        AppDestination.PLAYER_CUSTOMIZATION -> 29
        AppDestination.CLOUD_SYNC_HUB -> 30
        AppDestination.GESTURE_TUTORIAL -> 31
        AppDestination.PLAYER -> 32
    }
}

private fun buildPlayerCustomizationCallbacks(
    viewModel: PlayerViewModel,
    context: Context
): PlayerCustomizationCallbacks = PlayerCustomizationCallbacks(
    onToggleStatsField = { viewModel.toggleStatsOverlayField(it) },
    onSelectVideoEnhancementPreset = { viewModel.selectVideoEnhancementPreset(it) },
    onUpdateVideoEnhancementConfig = { viewModel.updateVideoEnhancement(it) },
    onResetVideoEnhancement = { viewModel.resetVideoEnhancement() },
    onToggleRememberVideoAdjustments = { viewModel.updateRememberVideoAdjustments(it) },
    onUpdateLockUnlockMode = { viewModel.updateLockUnlockMode(it) },
    onUpdateLockRequireConfirmation = { viewModel.updateLockRequireConfirmation(it) },
    onToggleLockAllowedControl = { viewModel.toggleLockAllowedControl(it) },
    onSelectHudPreset = { viewModel.updateHudPreset(it) },
    onMoveHudDockControl = { id, dir -> viewModel.moveHudDockControl(id, dir) },
    onToggleHudControlVisibility = { viewModel.toggleHudControlVisibility(it) },
    onToggleQuickMenuControlVisibility = { viewModel.toggleQuickMenuControlVisibility(it) },
    onUpdateControlsTimeout = { viewModel.updateControlsTimeout(it) },
    onUpdateIptvChannelInfoDurationSec = { viewModel.updateIptvChannelInfoDurationSec(it) },
    onUpdateBrightnessGesture = { viewModel.updateBrightnessGesture(it) },
    onUpdateVolumeGesture = { viewModel.updateVolumeGesture(it) },
    onUpdateSeekGesture = { viewModel.updateSeekGesture(it) },
    onUpdateDoubleTapGesture = { viewModel.updateDoubleTapGesture(it) },
    onUpdatePinchZoomGesture = { viewModel.updatePinchZoomGesture(it) },
    onUpdateLongPressGesture = { viewModel.updateLongPressGesture(it) },
    onUpdateIptvSwipeChannelSwitch = { viewModel.updateIptvSwipeChannelSwitch(it) },
    onUpdateGestureSlotAction = { slot, action -> viewModel.updateGestureSlotAction(slot, action) },
    onUpdateGestureSensitivity = { viewModel.updateGestureSensitivity(it) },
    onUpdateSeekDuration = { viewModel.updateSeekDuration(it) },
    onUpdateDefaultPlayerBrightness = { viewModel.updateDefaultPlayerBrightness(it) },
    onUpdateAspectRatio = { viewModel.updateAspectRatio(it) },
    onUpdatePreferredZoomMode = { viewModel.updatePreferredZoomMode(it) },
    onUpdateDefaultOrientationMode = { viewModel.updateDefaultOrientationMode(it) },
    onUpdateVideoUnderNotch = { viewModel.updateVideoUnderNotch(it) },
    onSetEqualizerEnabled = { viewModel.setEqualizerEnabled(it) },
    onSelectEqualizerPreset = { viewModel.selectEqualizerPreset(it) },
    onSetBassBoostPercent = { viewModel.setBassBoostPercent(it) },
    onUpdateDefaultAudioTrackMode = { viewModel.updateDefaultAudioTrackMode(it) },
    onUpdatePreferredAudioLanguage = { viewModel.updatePreferredAudioLanguage(it) },
    onUpdateDefaultSubtitlesEnabled = { viewModel.updateDefaultSubtitlesEnabled(it) },
    onUpdatePreferredSubtitleLanguage = { viewModel.updatePreferredSubtitleLanguage(it) },
    onUpdateDefaultSubtitleDelayMs = { viewModel.updateDefaultSubtitleDelayMs(it) },
    onUpdateSubtitleFont = { viewModel.updateSubtitleFont(it) },
    onUpdateSubtitleFontSize = { viewModel.updateSubtitleFontSize(it) },
    onUpdateSubtitleTextColor = { viewModel.updateSubtitleTextColor(it) },
    onUpdateSubtitleBackgroundOpacity = { viewModel.updateSubtitleBackgroundOpacity(it) },
    onUpdateSubtitlePosition = { viewModel.updateSubtitlePosition(it) },
    onUpdateDefaultSpeed = { viewModel.updateDefaultSpeed(it) },
    onUpdateTempSpeed = { viewModel.updateTempSpeed(it) },
    onUpdateResumePlayback = { viewModel.updateResumePlayback(it) },
    onUpdateAutoResumeOnReopen = { viewModel.updateAutoResumeOnReopen(it) },
    onUpdateAutoPlayNextEnabled = { viewModel.updateAutoPlayNextEnabled(it) },
    onUpdateKeepAwake = { viewModel.updateKeepAwake(it) },
    onUpdateDecoderPreference = { viewModel.updateDecoderPreference(it) },
    onUpdateStreamBufferMode = { viewModel.updateStreamBufferMode(it) },
    onUpdateStreamingQualityLimit = { viewModel.updateStreamingQualityLimit(it) },
    onUpdateEnableScrubThumbnails = { viewModel.updateEnableScrubThumbnails(it) },
    onResetCategory = { viewModel.resetCustomizationCategory(it) },
    onResetAllDefaults = { viewModel.resetAllCustomizationDefaults() },
    onOpenMainSubtitles = { viewModel.navigateTo(AppDestination.MAIN_SUBTITLE_SETTINGS) },
    onOpenPipSubtitles = { viewModel.navigateTo(AppDestination.PIP_SUBTITLE_SETTINGS) },
    onExportSettings = { uri, cb -> viewModel.exportSettingsToUri(context, uri, cb) },
    onImportSettings = { uri, cb -> viewModel.importSettingsFromUri(context, uri, cb) }
)

@Composable
private fun PlayerScreenDestination(
    viewModel: PlayerViewModel,
    settings: PlayerSettings,
    isInPiP: Boolean,
    suppressChromeForSystemPiP: Boolean = false,
    onEnterPiP: () -> Unit,
    onOpenBackgroundQueueHub: () -> Unit,
    onVideoBoundsChanged: (Rect) -> Unit
) {
    val playerState by viewModel.playerState.collectAsState()
    val queueState by viewModel.playbackQueueState.collectAsState()
    val localVideos by viewModel.localVideos.collectAsState()
    val localAudio by viewModel.localAudio.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val sessionEnhancement by viewModel.sessionVideoEnhancement.collectAsState()
    val walkthroughLaunchRequest by viewModel.walkthroughLaunchRequest.collectAsState()
    val hasCompletedWalkthrough by viewModel.hasCompletedWalkthrough.collectAsState()
    val iptvSessionState by viewModel.iptv.activeIptvSession.collectAsState()
    val iptvAllChannels by viewModel.iptv.allChannels.collectAsState()
    val iptvFavorites by viewModel.iptv.favorites.collectAsState()
    val iptvRecentChannels by viewModel.iptv.recentChannels.collectAsState()
    val iptvEpgByTvgId by viewModel.iptv.epgByTvgId.collectAsState()
    val iptvPlaylists by viewModel.iptv.playlists.collectAsState()
    val isRefreshingIptvEpg by viewModel.iptv.isRefreshingActiveEpg.collectAsState()
    val castState by viewModel.castState.collectAsState()
    val context = LocalContext.current
    val customizationCallbacks = remember(viewModel, context) {
        buildPlayerCustomizationCallbacks(viewModel, context)
    }
    ApexVideoPlayerView(
        playerManager = viewModel.playerManager,
        state = playerState,
        settings = settings,
        isInPiP = isInPiP,
        suppressChromeForSystemPiP = suppressChromeForSystemPiP,
        onUpdateTempSpeed = { viewModel.updateTempSpeed(it) },
        onUpdateSubtitleFontSize = { viewModel.updateSubtitleFontSize(it) },
        onUpdateSubtitleTextColor = { viewModel.updateSubtitleTextColor(it) },
        onUpdateSubtitleBackgroundColor = { viewModel.updateSubtitleBackgroundColor(it) },
        onUpdateSubtitlePosition = { viewModel.updateSubtitlePosition(it) },
        onUpdateSubtitleEdgeType = { viewModel.updateSubtitleEdgeType(it) },
        onUpdateSubtitleFont = { viewModel.updateSubtitleFont(it) },
        onUpdateVideoUnderNotch = { viewModel.updateVideoUnderNotch(it) },
        onUpdateStreamBufferMode = { viewModel.updateStreamBufferMode(it) },
        onBack = { viewModel.navigateBack() },
        onEnterPiP = onEnterPiP,
        onMinimizeToMiniAudio = { viewModel.enterMiniAudioPlayer() },
        onOpenBackgroundQueueHub = onOpenBackgroundQueueHub,
        onVideoBoundsChanged = onVideoBoundsChanged,
        externalWalkthroughToken = walkthroughLaunchRequest?.token,
        externalWalkthroughFeatureId = walkthroughLaunchRequest?.startFeatureId,
        hasCompletedWalkthrough = hasCompletedWalkthrough,
        onWalkthroughLaunched = { viewModel.consumeWalkthroughLaunchRequest() },
        onWalkthroughCompleted = { viewModel.markWalkthroughCompleted() },
        onWalkthroughExitToCaller = { viewModel.exitWalkthroughSession() },
        customizationCallbacks = customizationCallbacks,
        onUpdateLastZoomScale = { viewModel.updateLastVideoZoomScale(it) },
        sessionEnhancementConfig = sessionEnhancement,
        onUpdateSessionEnhancementConfig = { viewModel.updateSessionVideoEnhancement(it) },
        queueState = queueState,
        localMediaItemsForQueue = localVideos + localAudio,
        playlistsForQueue = playlists,
        getPlaylistItemsForQueue = { id -> viewModel.getPlaylistItems(id) },
        bookmarksForQueue = bookmarks,
        onPreviousInQueue = { viewModel.playPreviousInQueue() },
        onNextInQueue = { viewModel.playNextInQueue() },
        onPlayQueueItemAt = { idx -> viewModel.playQueueItemAt(idx) },
        onReorderUpcomingQueueItem = { from, to -> viewModel.reorderUpcomingQueueItem(from, to) },
        onRemoveQueueItemAt = { idx -> viewModel.removeQueueItem(idx) },
        onClearUpcomingQueue = { viewModel.clearUpcomingQueue() },
        onAddItemsToQueue = { items -> viewModel.addItemsToQueue(items) },
        onAutoPlayNow = { viewModel.playAutoPlayNextNow() },
        onCancelAutoPlayCountdown = { viewModel.cancelAutoPlayCountdown("user_cancelled") },
        iptvSessionState = iptvSessionState,
        iptvAllChannels = iptvAllChannels,
        iptvFavorites = iptvFavorites,
        iptvRecentChannels = iptvRecentChannels,
        iptvEpgByTvgId = iptvEpgByTvgId,
        iptvPlaylists = iptvPlaylists,
        isRefreshingIptvEpg = isRefreshingIptvEpg,
        onIptvChannelUp = { source -> viewModel.iptv.switchChannelUp(triggerSource = source) },
        onIptvChannelDown = { source -> viewModel.iptv.switchChannelDown(triggerSource = source) },
        onIptvSelectChannel = { channel, list -> viewModel.iptv.switchToChannel(channel, list) },
        onIptvToggleFavorite = { channel -> viewModel.iptv.toggleFavorite(channel) },
        onIptvRefreshEpg = { viewModel.iptv.refreshActivePlaylistEpg() },
        onIptvLogBrowserEvent = { action, details -> viewModel.iptv.logChannelBrowserInteraction(action, details) },
        castState = castState,
        onOpenCastPicker = { viewModel.openCastDevicePicker() },
        onCloseCastPicker = { viewModel.closeCastDevicePicker() },
        onRefreshCastDiscovery = { viewModel.refreshCastDiscovery() },
        onEvaluateCastCompatibility = { viewModel.evaluateCurrentMediaForCast() },
        onSelectCastDevice = { dev -> viewModel.connectAndCastCurrentMedia(dev) },
        onDisconnectCast = { viewModel.disconnectCast() },
        onCastPlayPause = { viewModel.toggleCastPlayPause() },
        onCastSeekTo = { posMs -> viewModel.seekCastTo(posMs) },
        onCastSeekBy = { deltaMs -> viewModel.seekCastBy(deltaMs) },
        onCastVolumeChange = { vol -> viewModel.setCastVolumePercent(vol) },
        onClearCastError = { viewModel.clearCastError() },
        onResumeLocalFromCastError = {
            viewModel.disconnectCast(com.prismplay.cast.CastDisconnectBehavior.STOP_AND_RESUME_LOCAL)
        },
        onUpdateCastPreferredProtocol = { pref -> viewModel.updateCastPreferredProtocol(pref) },
        onUpdateCastDisconnectBehavior = { behavior -> viewModel.updateCastDisconnectBehavior(behavior) }
    )
}

@Composable
private fun InAppFloatingPipHost(
    viewModel: PlayerViewModel,
    pipSubtitleStyle: com.prismplay.data.preferences.PipSubtitleStyle,
    nightModeDimAlpha: Float,
    bottomClearance: Dp,
    suppressChrome: Boolean,
    initialShowControls: Boolean,
    onOpenQueueHub: () -> Unit,
    onVideoBoundsChanged: (Rect) -> Unit
) {
    val playerState by viewModel.playerState.collectAsState()
    val pipFloatingPosition by viewModel.pipFloatingPosition.collectAsState()
    if (playerState.uri.isNotBlank()) {
        InAppFloatingPipWindow(
            playerManager = viewModel.playerManager,
            state = playerState,
            bottomClearance = bottomClearance,
            onExpand = { viewModel.expandFromInAppPip() },
            onClose = { viewModel.closeInAppPip() },
            onOpenQueueHub = onOpenQueueHub,
            pipSubtitleStyle = pipSubtitleStyle,
            nightModeDimAlpha = nightModeDimAlpha,
            initialPosition = pipFloatingPosition,
            onPositionChanged = { viewModel.updatePipFloatingPosition(it) },
            onVideoBoundsChanged = onVideoBoundsChanged,
            suppressChrome = suppressChrome,
            initialShowControls = initialShowControls
        )
    }
}
