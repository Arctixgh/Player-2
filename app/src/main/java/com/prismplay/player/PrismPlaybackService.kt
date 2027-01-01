package com.prismplay.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaController
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.prismplay.MainActivity
import com.prismplay.R
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

interface PrismQueueNavigator {
    fun hasNextMediaItem(): Boolean
    fun hasPreviousMediaItem(): Boolean
    fun seekToNextMediaItem()
    fun seekToPreviousMediaItem()
}

@OptIn(UnstableApi::class)
internal class PrismSessionPlayer(
    wrapped: Player,
    private val navigatorProvider: () -> PrismQueueNavigator?
) : ForwardingPlayer(wrapped) {

    override fun getAvailableCommands(): Player.Commands {
        val base = super.getAvailableCommands()
        val nav = navigatorProvider()
        val builder = base.buildUpon()
            .add(Player.COMMAND_PLAY_PAUSE)
            .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_DEFAULT_POSITION)
            .add(Player.COMMAND_SEEK_BACK)
            .add(Player.COMMAND_SEEK_FORWARD)
            .add(Player.COMMAND_STOP)
            .add(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)
            .add(Player.COMMAND_GET_METADATA)
            .add(Player.COMMAND_GET_TIMELINE)

        if (nav?.hasNextMediaItem() == true || super.hasNextMediaItem()) {
            builder.add(Player.COMMAND_SEEK_TO_NEXT)
            builder.add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
        }
        if (nav?.hasPreviousMediaItem() == true || super.hasPreviousMediaItem()) {
            builder.add(Player.COMMAND_SEEK_TO_PREVIOUS)
            builder.add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
        }
        return builder.build()
    }

    override fun isCommandAvailable(command: Int): Boolean {
        return availableCommands.contains(command)
    }

    override fun getMediaMetadata(): MediaMetadata {
        val base = super.getMediaMetadata()
        val override = PrismMediaSessionBridge.currentMediaMetadata() ?: return base
        val builder = base.buildUpon()
        if (!override.title.isNullOrBlank()) {
            builder.setTitle(override.title)
        }
        if (!override.displayTitle.isNullOrBlank()) {
            builder.setDisplayTitle(override.displayTitle)
        }
        if (!override.artist.isNullOrBlank()) {
            builder.setArtist(override.artist)
        }
        if (!override.subtitle.isNullOrBlank()) {
            builder.setSubtitle(override.subtitle)
        }
        val artwork = override.artworkData
        if (artwork != null && artwork.isNotEmpty()) {
            builder.setArtworkData(
                artwork,
                override.artworkDataType ?: MediaMetadata.PICTURE_TYPE_FRONT_COVER
            )
        }
        return builder.build()
    }

    override fun getPlaylistMetadata(): MediaMetadata {
        return PrismMediaSessionBridge.currentMediaMetadata() ?: super.getPlaylistMetadata()
    }

    override fun hasNextMediaItem(): Boolean {
        return navigatorProvider()?.hasNextMediaItem() == true || super.hasNextMediaItem()
    }

    override fun hasPreviousMediaItem(): Boolean {
        return navigatorProvider()?.hasPreviousMediaItem() == true || super.hasPreviousMediaItem()
    }

    override fun seekToNext() {
        val nav = navigatorProvider()
        if (nav != null && nav.hasNextMediaItem()) {
            nav.seekToNextMediaItem()
        } else {
            super.seekToNext()
        }
    }

    override fun seekToNextMediaItem() {
        val nav = navigatorProvider()
        if (nav != null && nav.hasNextMediaItem()) {
            nav.seekToNextMediaItem()
        } else {
            super.seekToNextMediaItem()
        }
    }

    override fun seekToPrevious() {
        val nav = navigatorProvider()
        if (nav != null && nav.hasPreviousMediaItem()) {
            nav.seekToPreviousMediaItem()
        } else {
            super.seekToPrevious()
        }
    }

    override fun seekToPreviousMediaItem() {
        val nav = navigatorProvider()
        if (nav != null && nav.hasPreviousMediaItem()) {
            nav.seekToPreviousMediaItem()
        } else {
            super.seekToPreviousMediaItem()
        }
    }

    override fun stop() {
        super.stop()
        PrismMediaSessionBridge.notifyExternalStop()
    }
}

@OptIn(UnstableApi::class)
object PrismMediaSessionBridge {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var attachedPlayer: ExoPlayer? = null

    @Volatile
    private var activeSession: MediaSession? = null

    @Volatile
    private var activeMediaMetadata: MediaMetadata? = null

    @Volatile
    private var queueNavigator: PrismQueueNavigator? = null

    @Volatile
    private var onExternalStopRequested: (() -> Unit)? = null

    @Volatile
    private var onDismissSystemPiPRequested: (() -> Unit)? = null

    @Volatile
    private var onPlayerRebound: ((Player) -> Unit)? = null

    @Volatile
    private var controllerFuture: ListenableFuture<MediaController>? = null

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun attachPlayer(player: ExoPlayer) {
        attachedPlayer = player
        runOnMain {
            val session = activeSession
            if (session != null) {
                session.player = PrismSessionPlayer(player) { queueNavigator }
                onPlayerRebound?.invoke(player)
            }
        }
    }

    fun detachPlayer(player: ExoPlayer) {
        if (attachedPlayer === player) {
            attachedPlayer = null
        }
    }

    fun updateMediaMetadata(metadata: MediaMetadata?) {
        activeMediaMetadata = metadata
    }

    fun currentMediaMetadata(): MediaMetadata? = activeMediaMetadata

    fun registerQueueNavigator(navigator: PrismQueueNavigator?) {
        queueNavigator = navigator
        notifyQueueChanged()
    }

    fun notifyQueueChanged() {
        runOnMain {
            val session = activeSession ?: return@runOnMain
            val current = attachedPlayer ?: return@runOnMain
            session.player = PrismSessionPlayer(current) { queueNavigator }
            onPlayerRebound?.invoke(current)
        }
    }

    fun setExternalStopCallback(callback: (() -> Unit)?) {
        onExternalStopRequested = callback
    }

    fun setSystemPiPDismissCallback(callback: (() -> Unit)?) {
        onDismissSystemPiPRequested = callback
    }

    fun currentPlayer(): ExoPlayer? = attachedPlayer

    internal fun currentQueueNavigator(): PrismQueueNavigator? = queueNavigator

    internal fun bindSession(session: MediaSession?, playerReboundListener: ((Player) -> Unit)? = null) {
        activeSession = session
        onPlayerRebound = playerReboundListener
        val current = attachedPlayer
        if (session != null && current != null) {
            session.player = PrismSessionPlayer(current) { queueNavigator }
            playerReboundListener?.invoke(current)
        }
    }

    internal fun notifyExternalStop() {
        activeMediaMetadata = null
        onExternalStopRequested?.invoke()
        runOnMain {
            onDismissSystemPiPRequested?.invoke()
        }
    }

    fun startPlaybackService(context: Context) {
        val appCtx = context.applicationContext ?: context
        runOnMain {
            val existing = controllerFuture
            if (existing != null && !existing.isCancelled) {
                if (!existing.isDone || activeSession != null) {
                    return@runOnMain
                }
                try {
                    MediaController.releaseFuture(existing)
                } catch (_: Throwable) {
                }
                controllerFuture = null
            }

            try {
                val token = SessionToken(appCtx, ComponentName(appCtx, PrismPlaybackService::class.java))
                val future = MediaController.Builder(appCtx, token).buildAsync()
                controllerFuture = future
                future.addListener(
                    {
                        try {
                            future.get()
                        } catch (t: Throwable) {
                            AppLogger.warn(
                                category = LogCategory.PLAYER,
                                component = "PrismMediaSessionBridge",
                                message = "MediaController connection did not complete",
                                details = t.message.orEmpty()
                            )
                            if (controllerFuture === future) {
                                controllerFuture = null
                            }
                        }
                    },
                    ContextCompat.getMainExecutor(appCtx)
                )
            } catch (t: Throwable) {
                AppLogger.warn(
                    category = LogCategory.PLAYER,
                    component = "PrismMediaSessionBridge",
                    message = "Failed to bind MediaSessionService via MediaController",
                    details = t.message.orEmpty()
                )
            }
        }
    }

    fun stopPlaybackService(context: Context) {
        val appCtx = context.applicationContext ?: context
        activeMediaMetadata = null
        runOnMain {
            releaseControllerLocked()
            try {
                appCtx.stopService(Intent(appCtx, PrismPlaybackService::class.java))
            } catch (_: Throwable) {
            }
        }
    }

    internal fun releaseControllerOnly() {
        runOnMain {
            releaseControllerLocked()
        }
    }

    private fun releaseControllerLocked() {
        val existing = controllerFuture
        controllerFuture = null
        if (existing != null) {
            try {
                MediaController.releaseFuture(existing)
            } catch (_: Throwable) {
            }
        }
    }
}

@OptIn(UnstableApi::class)
internal class PrismMediaNotificationProvider(
    private val context: Context
) : DefaultMediaNotificationProvider(
    context,
    { DEFAULT_NOTIFICATION_ID },
    PrismPlaybackService.CHANNEL_ID,
    R.string.notification_channel_playback
) {

    init {
        setSmallIcon(R.drawable.ic_stat_prism_play)
    }

    public override fun getNotificationContentTitle(metadata: MediaMetadata): CharSequence {
        val resolved = metadata.displayTitle?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: metadata.title?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: PrismMediaSessionBridge.currentMediaMetadata()?.title?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        return resolved ?: context.getString(R.string.app_name)
    }

    public override fun getNotificationContentText(metadata: MediaMetadata): CharSequence {
        val resolved = metadata.artist?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: metadata.subtitle?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: PrismMediaSessionBridge.currentMediaMetadata()?.artist?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: PrismMediaSessionBridge.currentMediaMetadata()?.subtitle?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        return resolved ?: context.getString(R.string.notification_channel_playback)
    }

    public override fun getMediaButtons(
        session: MediaSession,
        playerCommands: Player.Commands,
        customLayout: ImmutableList<CommandButton>,
        showPauseButton: Boolean
    ): ImmutableList<CommandButton> {
        val baseButtons = super.getMediaButtons(session, playerCommands, customLayout, showPauseButton)
        val filteredButtons = baseButtons.filterNot {
            it.sessionCommand?.customAction == PrismPlaybackService.ACTION_CLOSE_PLAYBACK
        }
        val closeButton = PrismPlaybackService.createCloseCommandButton(context)

        return ImmutableList.builder<CommandButton>()
            .addAll(filteredButtons)
            .add(closeButton)
            .build()
    }

    public override fun addNotificationActions(
        session: MediaSession,
        mediaButtons: ImmutableList<CommandButton>,
        builder: NotificationCompat.Builder,
        actionFactory: MediaNotification.ActionFactory
    ): IntArray {
        val defaultCompactIndices = super.addNotificationActions(session, mediaButtons, builder, actionFactory)

        // Ensure clean header alignment across Android versions (no cluttered timestamp badge)
        builder.setShowWhen(false)
        builder.setCategory(NotificationCompat.CATEGORY_TRANSPORT)

        // Set delete intent so swiping away the notification also cleanly closes playback
        val deleteIntent = Intent(context, PrismPlaybackService::class.java).apply {
            action = PrismPlaybackService.ACTION_CLOSE_PLAYBACK
        }
        val deletePendingIntent = PendingIntent.getService(
            context,
            1001,
            deleteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.setDeleteIntent(deletePendingIntent)

        return resolveCompactViewActionIndices(mediaButtons, defaultCompactIndices)
    }

    companion object {
        internal fun resolveCompactViewActionIndices(
            mediaButtons: List<CommandButton>,
            defaultCompactIndices: IntArray = IntArray(0)
        ): IntArray {
            if (mediaButtons.isEmpty()) return defaultCompactIndices

            val prevIndex = mediaButtons.indexOfFirst {
                it.playerCommand == Player.COMMAND_SEEK_TO_PREVIOUS ||
                    it.playerCommand == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
            }
            val playPauseIndex = mediaButtons.indexOfFirst {
                it.playerCommand == Player.COMMAND_PLAY_PAUSE
            }
            val nextIndex = mediaButtons.indexOfFirst {
                it.playerCommand == Player.COMMAND_SEEK_TO_NEXT ||
                    it.playerCommand == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
            }
            val closeIndex = mediaButtons.indexOfFirst {
                it.sessionCommand?.customAction == PrismPlaybackService.ACTION_CLOSE_PLAYBACK
            }

            if (closeIndex < 0) {
                return defaultCompactIndices
            }

            val selected = LinkedHashSet<Int>()
            when {
                playPauseIndex >= 0 && nextIndex >= 0 -> {
                    selected.add(playPauseIndex)
                    selected.add(nextIndex)
                    selected.add(closeIndex)
                }
                prevIndex >= 0 && playPauseIndex >= 0 -> {
                    selected.add(prevIndex)
                    selected.add(playPauseIndex)
                    selected.add(closeIndex)
                }
                playPauseIndex >= 0 -> {
                    selected.add(playPauseIndex)
                    selected.add(closeIndex)
                }
                else -> {
                    defaultCompactIndices.take(2).forEach { idx ->
                        if (idx in mediaButtons.indices) selected.add(idx)
                    }
                    selected.add(closeIndex)
                }
            }

            return selected
                .filter { it in mediaButtons.indices }
                .sorted()
                .take(3)
                .toIntArray()
        }
    }
}

@OptIn(UnstableApi::class)
class PrismPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var fallbackPlayer: ExoPlayer? = null
    private var observedBasePlayer: Player? = null
    private var serviceStateListener: Player.Listener? = null

    override fun onCreate() {
        super.onCreate()
        ensurePlaybackNotificationChannel()

        val closeButton = buildCloseCommandButton()

        val notificationProvider = PrismMediaNotificationProvider(this)
        setMediaNotificationProvider(notificationProvider)

        val basePlayer: Player = PrismMediaSessionBridge.currentPlayer()
            ?: ExoPlayer.Builder(this).build().also { fallbackPlayer = it }

        val sessionPlayer = PrismSessionPlayer(basePlayer) {
            PrismMediaSessionBridge.currentQueueNavigator()
        }

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val activePlayer = mediaSession?.player ?: return
                val nav = PrismMediaSessionBridge.currentQueueNavigator()
                val hasNext = nav?.hasNextMediaItem() == true
                if ((playbackState == Player.STATE_ENDED &&
                    !hasNext &&
                    activePlayer.repeatMode == Player.REPEAT_MODE_OFF) ||
                    playbackState == Player.STATE_IDLE
                ) {
                    PrismMediaSessionBridge.releaseControllerOnly()
                    stopForegroundCompat()
                    stopSelf()
                }
            }
        }
        serviceStateListener = listener
        attachListenerToBasePlayer(basePlayer)

        val sessionCallback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val baseResult = super.onConnect(session, controller)
                val sessionCommands = baseResult.availableSessionCommands.buildUpon()
                    .add(SessionCommand(ACTION_CLOSE_PLAYBACK, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.accept(
                    sessionCommands,
                    baseResult.availablePlayerCommands
                )
            }

            override fun onPostConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ) {
                super.onPostConnect(session, controller)
                try {
                    session.setCustomLayout(controller, listOf(closeButton))
                } catch (_: Throwable) {
                }
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == ACTION_CLOSE_PLAYBACK) {
                    handleClosePlayback()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        val session = MediaSession.Builder(this, sessionPlayer)
            .setId(SESSION_ID)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(sessionCallback)
            .setCustomLayout(listOf(closeButton))
            .build()
        mediaSession = session
        addSession(session)

        try {
            session.setCustomLayout(listOf(closeButton))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                session.setMediaButtonPreferences(listOf(closeButton))
            }
        } catch (_: Throwable) {
        }

        PrismMediaSessionBridge.bindSession(session) { reboundPlayer ->
            attachListenerToBasePlayer(reboundPlayer)
            val staleFallback = fallbackPlayer
            if (staleFallback != null && staleFallback !== reboundPlayer) {
                fallbackPlayer = null
                try {
                    staleFallback.release()
                } catch (_: Throwable) {
                }
            }
        }

        AppLogger.info(
            category = LogCategory.LIFECYCLE,
            component = "PrismPlaybackService",
            message = "MediaSessionService started (ColorOS / Media3 controls active with Close action)"
        )
    }

    private fun buildCloseCommandButton(): CommandButton = createCloseCommandButton(this)

    private fun handleClosePlayback() {
        AppLogger.info(
            category = LogCategory.PLAYER,
            component = "PrismPlaybackService",
            message = "Close playback action triggered from notification (cross clicked)"
        )
        PrismMediaSessionBridge.notifyExternalStop()
        try {
            sendBroadcast(
                Intent(MainActivity.ACTION_PIP_CONTROL)
                    .setPackage(packageName)
                    .putExtra(MainActivity.EXTRA_PIP_ACTION, MainActivity.PIP_CLOSE)
            )
        } catch (_: Throwable) {
        }
        try {
            mediaSession?.player?.let { p ->
                p.playWhenReady = false
                p.pause()
                p.stop()
                p.clearMediaItems()
            }
        } catch (_: Throwable) {
        }
        PrismMediaSessionBridge.releaseControllerOnly()
        stopForegroundCompat()
        stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CLOSE_PLAYBACK) {
            handleClosePlayback()
            return START_NOT_STICKY
        }
        val result = super.onStartCommand(intent, flags, startId)
        if (intent == null && PrismMediaSessionBridge.currentPlayer() == null) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }
        return result
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            PrismMediaSessionBridge.releaseControllerOnly()
            stopForegroundCompat()
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        val listener = serviceStateListener
        if (listener != null) {
            try {
                observedBasePlayer?.removeListener(listener)
                fallbackPlayer?.removeListener(listener)
            } catch (_: Throwable) {
            }
        }
        observedBasePlayer = null
        serviceStateListener = null

        PrismMediaSessionBridge.bindSession(null)
        mediaSession?.let { session ->
            try {
                removeSession(session)
            } catch (_: Throwable) {
            }
            try {
                session.release()
            } catch (_: Throwable) {
            }
        }
        mediaSession = null
        fallbackPlayer?.release()
        fallbackPlayer = null
        stopForegroundCompat()
        AppLogger.info(
            category = LogCategory.LIFECYCLE,
            component = "PrismPlaybackService",
            message = "MediaSessionService stopped"
        )
        super.onDestroy()
    }

    private fun attachListenerToBasePlayer(target: Player) {
        val listener = serviceStateListener ?: return
        if (observedBasePlayer === target) return
        try {
            observedBasePlayer?.removeListener(listener)
        } catch (_: Throwable) {
        }
        observedBasePlayer = target
        try {
            target.addListener(listener)
        } catch (_: Throwable) {
        }
    }

    private fun ensurePlaybackNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        getString(R.string.notification_channel_playback),
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        setShowBadge(false)
                    }
                    nm.createNotificationChannel(channel)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val CHANNEL_ID = "prismplay_playback"
        const val SESSION_ID = "prismplay_main_session"
        const val ACTION_CLOSE_PLAYBACK = "com.prismplay.player.ACTION_CLOSE_PLAYBACK"

        internal fun createCloseCommandButton(context: Context): CommandButton {
            val closeCommand = SessionCommand(ACTION_CLOSE_PLAYBACK, Bundle.EMPTY)
            return CommandButton.Builder()
                .setSessionCommand(closeCommand)
                .setIconResId(R.drawable.ic_notification_close)
                .setDisplayName(context.getString(R.string.notification_action_close))
                .setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW)
                .setEnabled(true)
                .build()
        }
    }
}

