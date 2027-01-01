package com.prismplay.cast

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.MediaTrack
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class PendingCastLoadRequest(
    val mediaUrl: String,
    val title: String,
    val mimeType: String,
    val isLiveStream: Boolean,
    val isAudioOnly: Boolean,
    val startPositionMs: Long,
    val subtitleUrl: String? = null,
    val subtitleLanguage: String? = null
)

data class GoogleCastRemoteSnapshot(
    val connected: Boolean = false,
    val deviceName: String = "",
    val deviceId: String = "",
    val mediaTitle: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isLive: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volumePercent: Float = 1f,
    val isMuted: Boolean = false,
    val endedNormally: Boolean = false,
    val errorMessage: String? = null
)

/**
 * Coordinates Google Cast SDK + AndroidX MediaRouter route discovery without requiring
 * AppCompatActivity or XML MediaRouteButton views.
 */
class GoogleCastController(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var castContext: CastContext? = null
    private var mediaRouter: MediaRouter? = null
    private var selector: MediaRouteSelector? = null
    private var activeCastSession: CastSession? = null
    private var pendingLoadRequest: PendingCastLoadRequest? = null
    private var isDiscoveryCallbackAttached = false

    private val _isAvailable = MutableStateFlow(true)
    val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _devices = MutableStateFlow<List<CastDevice>>(emptyList())
    val devices: StateFlow<List<CastDevice>> = _devices.asStateFlow()

    private val _remoteSnapshot = MutableStateFlow(GoogleCastRemoteSnapshot())
    val remoteSnapshot: StateFlow<GoogleCastRemoteSnapshot> = _remoteSnapshot.asStateFlow()

    var onSessionRecovered: ((CastDevice, GoogleCastRemoteSnapshot) -> Unit)? = null
    var onSessionLostOrEnded: ((String?) -> Unit)? = null

    private val routeCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes(router)
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes(router)
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = publishRoutes(router)
        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = publishRoutes(router)
        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = publishRoutes(router)
    }

    private val progressListener = RemoteMediaClient.ProgressListener { progressMs, durationMs ->
        val session = activeCastSession ?: return@ProgressListener
        val client = session.remoteMediaClient ?: return@ProgressListener
        val current = _remoteSnapshot.value
        val resolvedDuration = if (durationMs > 0L) durationMs else current.durationMs
        _remoteSnapshot.value = current.copy(
            positionMs = progressMs.coerceAtLeast(0L),
            durationMs = resolvedDuration,
            isPlaying = client.isPlaying,
            isBuffering = client.isBuffering
        )
    }

    private val remoteMediaCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() {
            syncRemoteStatusFromClient()
        }

        override fun onMetadataUpdated() {
            syncRemoteStatusFromClient()
        }

        override fun onMediaError(error: com.google.android.gms.cast.MediaError) {
            val detail = error.reason?.takeIf { it.isNotBlank() }
                ?: "Chromecast receiver could not play this media (code=${error.detailedErrorCode ?: 0})"
            AppLogger.warn(
                category = LogCategory.CAST,
                component = "GoogleCast",
                message = "Chromecast media error: $detail"
            )
            _remoteSnapshot.value = _remoteSnapshot.value.copy(
                isBuffering = false,
                isPlaying = false,
                errorMessage = detail
            )
        }
    }

    private val sessionManagerListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {
            AppLogger.info(
                category = LogCategory.CAST,
                component = "GoogleCast",
                message = "Chromecast session starting"
            )
        }

        override fun onSessionStarted(session: CastSession, sessionId: String) {
            attachSession(session, isRecovered = false)
            pendingLoadRequest?.let { req ->
                pendingLoadRequest = null
                loadMediaInternal(session, req)
            }
        }

        override fun onSessionStartFailed(session: CastSession, error: Int) {
            pendingLoadRequest = null
            val msg = "Chromecast connection failed (code=$error)"
            AppLogger.warn(category = LogCategory.CAST, component = "GoogleCast", message = msg)
            _remoteSnapshot.value = GoogleCastRemoteSnapshot(connected = false, errorMessage = msg)
            onSessionLostOrEnded?.invoke(msg)
        }

        override fun onSessionEnding(session: CastSession) = Unit

        override fun onSessionEnded(session: CastSession, error: Int) {
            detachSession()
            val err = if (error != 0) "Chromecast session ended (code=$error)" else null
            AppLogger.info(
                category = LogCategory.CAST,
                component = "GoogleCast",
                message = "Chromecast session ended (code=$error)"
            )
            onSessionLostOrEnded?.invoke(err)
        }

        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit

        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            attachSession(session, isRecovered = true)
            pendingLoadRequest?.let { req ->
                pendingLoadRequest = null
                loadMediaInternal(session, req)
            }
        }

        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            detachSession()
            onSessionLostOrEnded?.invoke("Chromecast session could not resume (code=$error)")
        }

        override fun onSessionSuspended(session: CastSession, reason: Int) {
            _remoteSnapshot.value = _remoteSnapshot.value.copy(isBuffering = true)
        }
    }

    init {
        initializeAsync()
    }

    private fun initializeAsync() {
        runOnMain {
            try {
                selector = MediaRouteSelector.Builder()
                    .addControlCategory(
                        CastMediaControlIntent.categoryForCast(
                            CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID
                        )
                    )
                    .build()
                mediaRouter = MediaRouter.getInstance(appContext)
                CastContext.getSharedInstance(appContext, ContextCompat.getMainExecutor(appContext))
                    .addOnSuccessListener { ctx ->
                        castContext = ctx
                        _isAvailable.value = true
                        ctx.sessionManager.addSessionManagerListener(
                            sessionManagerListener,
                            CastSession::class.java
                        )
                        val existing = ctx.sessionManager.currentCastSession
                        if (existing != null && existing.isConnected) {
                            attachSession(existing, isRecovered = true)
                        }
                        AppLogger.info(
                            category = LogCategory.CAST,
                            component = "GoogleCast",
                            message = "Google Cast context initialized"
                        )
                    }
                    .addOnFailureListener { t ->
                        _isAvailable.value = false
                        AppLogger.warn(
                            category = LogCategory.CAST,
                            component = "GoogleCast",
                            message = "Google Cast unavailable on this device: ${t.message ?: t.javaClass.simpleName}"
                        )
                    }
            } catch (t: Throwable) {
                _isAvailable.value = false
                AppLogger.warn(
                    category = LogCategory.CAST,
                    component = "GoogleCast",
                    message = "Google Cast init skipped: ${t.message ?: t.javaClass.simpleName}"
                )
            }
        }
    }

    fun startDiscovery() {
        runOnMain {
            val router = mediaRouter ?: return@runOnMain
            val sel = selector ?: return@runOnMain
            if (!isDiscoveryCallbackAttached) {
                router.addCallback(
                    sel,
                    routeCallback,
                    MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
                )
                isDiscoveryCallbackAttached = true
            }
            publishRoutes(router)
        }
    }

    fun stopDiscovery() {
        runOnMain {
            val router = mediaRouter ?: return@runOnMain
            if (isDiscoveryCallbackAttached) {
                router.removeCallback(routeCallback)
                isDiscoveryCallbackAttached = false
            }
        }
    }

    fun connectAndLoad(device: CastDevice, request: PendingCastLoadRequest) {
        runOnMain {
            val router = mediaRouter
            val route = router?.routes?.firstOrNull {
                it.id == (device.internalRouteId ?: device.id)
            }
            val currentSession = castContext?.sessionManager?.currentCastSession
            val alreadyConnectedToTarget = currentSession != null &&
                currentSession.isConnected &&
                (currentSession.castDevice?.deviceId == device.id || route?.isSelected == true)

            if (alreadyConnectedToTarget && currentSession != null) {
                loadMediaInternal(currentSession, request)
                return@runOnMain
            }

            if (route != null) {
                pendingLoadRequest = request
                router.selectRoute(route)
            } else {
                onSessionLostOrEnded?.invoke("Selected Chromecast device is no longer visible on Wi-Fi.")
            }
        }
    }

    fun play() {
        runOnMain {
            try {
                activeCastSession?.remoteMediaClient?.play()
            } catch (_: Throwable) {
            }
        }
    }

    fun pause() {
        runOnMain {
            try {
                activeCastSession?.remoteMediaClient?.pause()
            } catch (_: Throwable) {
            }
        }
    }

    fun seekTo(positionMs: Long) {
        runOnMain {
            try {
                val client = activeCastSession?.remoteMediaClient ?: return@runOnMain
                val safe = positionMs.coerceAtLeast(0L)
                client.seek(
                    com.google.android.gms.cast.MediaSeekOptions.Builder()
                        .setPosition(safe)
                        .build()
                )
                _remoteSnapshot.value = _remoteSnapshot.value.copy(positionMs = safe)
            } catch (_: Throwable) {
            }
        }
    }

    fun setVolumePercent(volume: Float) {
        runOnMain {
            try {
                val session = activeCastSession ?: return@runOnMain
                session.volume = volume.coerceIn(0f, 1f).toDouble()
                _remoteSnapshot.value = _remoteSnapshot.value.copy(volumePercent = volume.coerceIn(0f, 1f))
            } catch (_: Throwable) {
            }
        }
    }

    fun disconnect(stopRemoteMedia: Boolean) {
        runOnMain {
            pendingLoadRequest = null
            try {
                if (stopRemoteMedia) {
                    activeCastSession?.remoteMediaClient?.stop()
                }
                castContext?.sessionManager?.endCurrentSession(stopRemoteMedia)
                mediaRouter?.unselect(MediaRouter.UNSELECT_REASON_DISCONNECTED)
            } catch (_: Throwable) {
            } finally {
                detachSession()
            }
        }
    }

    fun shutdown() {
        stopDiscovery()
        runOnMain {
            detachSession()
            try {
                castContext?.sessionManager?.removeSessionManagerListener(
                    sessionManagerListener,
                    CastSession::class.java
                )
            } catch (_: Throwable) {
            }
        }
    }

    private fun attachSession(session: CastSession, isRecovered: Boolean) {
        if (activeCastSession === session) {
            syncRemoteStatusFromClient()
            return
        }
        detachSession()
        activeCastSession = session
        session.remoteMediaClient?.let { client ->
            client.registerCallback(remoteMediaCallback)
            client.addProgressListener(progressListener, 500L)
        }
        syncRemoteStatusFromClient()
        val castDev = session.castDevice
        val deviceName = castDev?.friendlyName?.ifBlank { null } ?: "Chromecast TV"
        val deviceModel = castDev?.modelName.orEmpty()
        val deviceId = castDev?.deviceId ?: "chromecast_active"
        AppLogger.info(
            category = LogCategory.CAST,
            component = "GoogleCast",
            message = if (isRecovered) "Recovered active Chromecast session ($deviceName)" else "Connected to Chromecast ($deviceName)"
        )
        if (isRecovered) {
            val recoveredDevice = CastDevice(
                id = deviceId,
                name = deviceName,
                protocol = CastProtocol.CHROMECAST,
                modelName = deviceModel,
                isConnected = true,
                supportsVolume = true,
                lastSeenMs = System.currentTimeMillis()
            )
            onSessionRecovered?.invoke(recoveredDevice, _remoteSnapshot.value)
        }
    }

    private fun detachSession() {
        try {
            activeCastSession?.remoteMediaClient?.let { client ->
                client.unregisterCallback(remoteMediaCallback)
                client.removeProgressListener(progressListener)
            }
        } catch (_: Throwable) {
        }
        activeCastSession = null
        _remoteSnapshot.value = GoogleCastRemoteSnapshot()
    }

    private fun loadMediaInternal(session: CastSession, req: PendingCastLoadRequest) {
        val client = session.remoteMediaClient
        if (client == null) {
            onSessionLostOrEnded?.invoke("Chromecast media channel not ready.")
            return
        }

        val mediaType = if (req.isAudioOnly) {
            MediaMetadata.MEDIA_TYPE_MUSIC_TRACK
        } else {
            MediaMetadata.MEDIA_TYPE_MOVIE
        }
        val metadata = MediaMetadata(mediaType).apply {
            putString(MediaMetadata.KEY_TITLE, req.title.ifBlank { "PrismPlay Media" })
        }

        val tracks = buildList {
            val subUrl = req.subtitleUrl
            if (!subUrl.isNullOrBlank()) {
                add(
                    MediaTrack.Builder(1L, MediaTrack.TYPE_TEXT)
                        .setName(req.subtitleLanguage?.uppercase(Locale.US)?.ifBlank { "Subtitles" } ?: "Subtitles")
                        .setSubtype(MediaTrack.SUBTYPE_SUBTITLES)
                        .setContentId(subUrl)
                        .setContentType("text/vtt")
                        .setLanguage(req.subtitleLanguage?.ifBlank { "en" } ?: "en")
                        .build()
                )
            }
        }

        val mediaInfoBuilder = MediaInfo.Builder(req.mediaUrl)
            .setStreamType(if (req.isLiveStream) MediaInfo.STREAM_TYPE_LIVE else MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(req.mimeType)
            .setMetadata(metadata)
        if (tracks.isNotEmpty()) {
            mediaInfoBuilder.setMediaTracks(tracks)
        }

        val loadBuilder = MediaLoadRequestData.Builder()
            .setMediaInfo(mediaInfoBuilder.build())
            .setAutoplay(true)
            .setCurrentTime(if (req.isLiveStream) 0L else req.startPositionMs.coerceAtLeast(0L))
        if (tracks.isNotEmpty()) {
            loadBuilder.setActiveTrackIds(longArrayOf(1L))
        }

        _remoteSnapshot.value = _remoteSnapshot.value.copy(
            connected = true,
            deviceName = session.castDevice?.friendlyName ?: "Chromecast",
            deviceId = session.castDevice?.deviceId.orEmpty(),
            mediaTitle = req.title,
            isBuffering = true,
            isLive = req.isLiveStream,
            positionMs = req.startPositionMs.coerceAtLeast(0L),
            errorMessage = null,
            endedNormally = false
        )

        client.load(loadBuilder.build())
            .setResultCallback { result ->
                if (!result.status.isSuccess) {
                    val err = "Chromecast failed to load media: ${result.status.statusMessage ?: "status=${result.status.statusCode}"}"
                    AppLogger.warn(category = LogCategory.CAST, component = "GoogleCast", message = err)
                    _remoteSnapshot.value = _remoteSnapshot.value.copy(
                        isBuffering = false,
                        isPlaying = false,
                        errorMessage = err
                    )
                }
            }
    }

    private fun syncRemoteStatusFromClient() {
        val session = activeCastSession ?: return
        val client = session.remoteMediaClient ?: return
        val status = client.mediaStatus
        val info = client.mediaInfo
        val playerState = status?.playerState ?: MediaStatus.PLAYER_STATE_UNKNOWN
        val idleReason = status?.idleReason ?: MediaStatus.IDLE_REASON_NONE
        val title = info?.metadata?.getString(MediaMetadata.KEY_TITLE).orEmpty()
        val endedNormally = playerState == MediaStatus.PLAYER_STATE_IDLE &&
            idleReason == MediaStatus.IDLE_REASON_FINISHED

        val volume = try {
            session.volume.toFloat().coerceIn(0f, 1f)
        } catch (_: Throwable) {
            1f
        }
        val muted = try {
            session.isMute
        } catch (_: Throwable) {
            false
        }

        _remoteSnapshot.value = GoogleCastRemoteSnapshot(
            connected = session.isConnected,
            deviceName = session.castDevice?.friendlyName ?: "Chromecast",
            deviceId = session.castDevice?.deviceId.orEmpty(),
            mediaTitle = title,
            isPlaying = playerState == MediaStatus.PLAYER_STATE_PLAYING,
            isBuffering = playerState == MediaStatus.PLAYER_STATE_BUFFERING ||
                playerState == MediaStatus.PLAYER_STATE_LOADING,
            isLive = info?.streamType == MediaInfo.STREAM_TYPE_LIVE,
            positionMs = client.approximateStreamPosition.coerceAtLeast(0L),
            durationMs = client.streamDuration.coerceAtLeast(0L),
            volumePercent = volume,
            isMuted = muted,
            endedNormally = endedNormally,
            errorMessage = if (playerState == MediaStatus.PLAYER_STATE_IDLE &&
                idleReason == MediaStatus.IDLE_REASON_ERROR
            ) {
                "Chromecast playback failed on receiver."
            } else {
                null
            }
        )
    }

    private fun publishRoutes(router: MediaRouter) {
        val sel = selector ?: return
        val now = System.currentTimeMillis()
        val castDevices = router.routes
            .filter { route ->
                !route.isDefault &&
                    route.isEnabled &&
                    route.matchesSelector(sel)
            }
            .map { route ->
                CastDevice(
                    id = route.id,
                    name = route.name.ifBlank { "Chromecast" },
                    protocol = CastProtocol.CHROMECAST,
                    modelName = route.description.orEmpty(),
                    isConnected = route.isSelected && activeCastSession?.isConnected == true,
                    supportsVolume = route.volumeHandling == MediaRouter.RouteInfo.PLAYBACK_VOLUME_VARIABLE,
                    lastSeenMs = now,
                    internalRouteId = route.id
                )
            }
            .sortedBy { it.name.lowercase(Locale.US) }
        _devices.value = castDevices
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
