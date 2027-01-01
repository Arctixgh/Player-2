package com.prismplay.cast

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

class CastManager(
    context: Context,
    private val scope: CoroutineScope,
    private val onPauseLocalForCast: () -> Unit,
    private val onRestoreLocalPlayback: (resumePositionMs: Long, resumePlaying: Boolean) -> Unit,
    private val onMediaCompletedOnReceiver: () -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    val localServer = LocalCastMediaServer(AndroidCastMediaDataOpener(appContext))
    private val dlnaClient = DlnaSsdpAndAvTransportClient(appContext, scope)
    private val googleCast = GoogleCastController(appContext)

    private val _uiState = MutableStateFlow(CastPlaybackUiState())
    val uiState: StateFlow<CastPlaybackUiState> = _uiState.asStateFlow()

    @Volatile
    private var settingsConfig: CastSettingsConfig = CastSettingsConfig()

    @Volatile
    private var connectionInProgress: Boolean = false

    private var dlnaPollingJob: Job? = null
    private var dlnaHasSeenPlaying = false
    private var dlnaConsecutivePollErrors = 0
    private var dlnaExpectedStartPosMs = 0L
    private var dlnaPendingResumeSeekMs = 0L
    private var lastManualDisconnectAtMs = 0L
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        refreshNetworkState()
        registerWifiCallback()

        googleCast.onSessionRecovered = { recoveredDevice, remote ->
            val currentActive = _uiState.value.activeDevice
            if (currentActive == null || currentActive.protocol == CastProtocol.CHROMECAST) {
                _uiState.update { state ->
                    state.copy(
                        connectionState = if (remote.isBuffering) CastConnectionState.BUFFERING else CastConnectionState.CONNECTED,
                        activeDevice = recoveredDevice,
                        castMediaTitle = remote.mediaTitle.ifBlank { state.castMediaTitle },
                        isPlaying = remote.isPlaying,
                        isBuffering = remote.isBuffering,
                        isLiveStream = remote.isLive,
                        positionMs = remote.positionMs,
                        durationMs = remote.durationMs,
                        volumePercent = remote.volumePercent,
                        isMuted = remote.isMuted,
                        supportsRemoteVolume = true,
                        supportsSeek = !remote.isLive,
                        errorMessage = null
                    )
                }
            }
        }

        googleCast.onSessionLostOrEnded = { errMsg ->
            val current = _uiState.value
            if (current.activeDevice?.protocol == CastProtocol.CHROMECAST) {
                val recentlyManual = (System.currentTimeMillis() - lastManualDisconnectAtMs) < 1_500L
                val resumePos = current.positionMs
                localServer.stop()
                _uiState.update { state ->
                    state.copy(
                        connectionState = if (!errMsg.isNullOrBlank() && !recentlyManual) CastConnectionState.ERROR else CastConnectionState.IDLE,
                        activeDevice = null,
                        isPlaying = false,
                        isBuffering = false,
                        serverStatus = localServer.currentStatus(),
                        errorMessage = if (!recentlyManual) errMsg else null
                    )
                }
                if (!recentlyManual && errMsg.isNullOrBlank()) {
                    onRestoreLocalPlayback(resumePos, false)
                }
            }
        }

        scope.launch {
            combine(
                googleCast.devices,
                dlnaClient.devices,
                googleCast.isAvailable,
                googleCast.remoteSnapshot
            ) { castList, dlnaList, castAvail, remoteSnap ->
                Quadruple(castList, dlnaList, castAvail, remoteSnap)
            }.collectLatest { (castList, dlnaList, castAvail, remoteSnap) ->
                _uiState.update { state ->
                    val activeId = state.activeDevice?.id
                    val merged = sortDevicesByPreference(
                        devices = (castList + dlnaList).map { dev ->
                            dev.copy(isConnected = activeId != null && dev.id == activeId && state.isCastingActive)
                        },
                        preference = settingsConfig.preferredProtocol
                    )

                    if (state.activeDevice?.protocol == CastProtocol.CHROMECAST && remoteSnap.connected) {
                        if (remoteSnap.endedNormally && state.isMediaActiveOnReceiver) {
                            handleRemoteMediaCompletionLocked(state)
                        } else {
                            state.copy(
                                discoveredDevices = merged,
                                googleCastAvailable = castAvail,
                                connectionState = when {
                                    remoteSnap.errorMessage != null -> CastConnectionState.ERROR
                                    remoteSnap.isBuffering -> CastConnectionState.BUFFERING
                                    else -> CastConnectionState.CONNECTED
                                },
                                castMediaTitle = remoteSnap.mediaTitle.ifBlank { state.castMediaTitle },
                                isPlaying = remoteSnap.isPlaying,
                                isBuffering = remoteSnap.isBuffering,
                                isLiveStream = remoteSnap.isLive,
                                positionMs = remoteSnap.positionMs,
                                durationMs = if (remoteSnap.durationMs > 0L) remoteSnap.durationMs else state.durationMs,
                                volumePercent = remoteSnap.volumePercent,
                                isMuted = remoteSnap.isMuted,
                                supportsRemoteVolume = true,
                                supportsSeek = !remoteSnap.isLive,
                                errorMessage = remoteSnap.errorMessage,
                                serverStatus = localServer.currentStatus()
                            )
                        }
                    } else {
                        state.copy(
                            discoveredDevices = merged,
                            googleCastAvailable = castAvail,
                            serverStatus = localServer.currentStatus()
                        )
                    }
                }
            }
        }
    }

    private fun handleRemoteMediaCompletionLocked(state: CastPlaybackUiState): CastPlaybackUiState {
        localServer.stop()
        scope.launch { onMediaCompletedOnReceiver() }
        return state.copy(
            connectionState = CastConnectionState.CONNECTED,
            isPlaying = false,
            isBuffering = false,
            positionMs = state.durationMs,
            serverStatus = localServer.currentStatus()
        )
    }

    fun updateSettings(config: CastSettingsConfig) {
        val previous = settingsConfig
        settingsConfig = config
        if (!config.discoveryEnabled && _uiState.value.isDiscovering) {
            stopDiscovery()
        } else if (previous.preferredProtocol != config.preferredProtocol) {
            _uiState.update { state ->
                state.copy(
                    discoveredDevices = sortDevicesByPreference(state.discoveredDevices, config.preferredProtocol)
                )
            }
        }
    }

    fun onCastPickerOpened() {
        refreshNetworkState()
        if (settingsConfig.discoveryEnabled && settingsConfig.autoDiscoverOnOpen) {
            startDiscovery()
        }
    }

    fun onCastPickerClosed() {
        if (settingsConfig.stopDiscoveryOnClose) {
            stopDiscovery()
        }
    }

    fun startDiscovery(forceEvenIfDisabled: Boolean = false) {
        if (!settingsConfig.discoveryEnabled && !forceEvenIfDisabled) {
            _uiState.update {
                it.copy(
                    isDiscovering = false,
                    noticeMessage = "TV device discovery is turned off in Settings -> TV Casting."
                )
            }
            return
        }
        refreshNetworkState()
        if (!_uiState.value.wifiConnected) {
            _uiState.update {
                it.copy(
                    isDiscovering = false,
                    errorMessage = "Connect to a Wi-Fi / LAN network to discover TVs."
                )
            }
            return
        }

        val lanAddr = resolveLanIpv4Address()
        _uiState.update {
            it.copy(
                isDiscovering = true,
                errorMessage = null,
                noticeMessage = null,
                localHostIp = lanAddr?.hostAddress
            )
        }
        if (settingsConfig.preferredProtocol == CastProtocolPreference.DLNA_FIRST) {
            dlnaClient.startDiscovery(lanAddr)
            googleCast.startDiscovery()
        } else {
            googleCast.startDiscovery()
            dlnaClient.startDiscovery(lanAddr)
        }
    }

    fun stopDiscovery() {
        googleCast.stopDiscovery()
        dlnaClient.stopDiscovery()
        _uiState.update { it.copy(isDiscovering = false) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null, noticeMessage = null) }
    }

    fun isCastingActive(): Boolean = _uiState.value.isCastingActive

    fun connectAndCast(device: CastDevice, source: CastMediaSource) {
        if (connectionInProgress) {
            AppLogger.debug(
                category = LogCategory.CAST,
                component = "CastManager",
                message = "Ignoring duplicate cast connect request while handshake is in progress"
            )
            return
        }

        val compat = CastCompatibilityResolver.evaluate(source, device.protocol)
        if (compat is CastCompatibilityResult.Blocked) {
            AppLogger.warn(
                category = LogCategory.CAST,
                component = "CastCompatibility",
                message = "Cast blocked [${compat.reasonCode}]: ${compat.userMessage}"
            )
            _uiState.update {
                it.copy(
                    connectionState = CastConnectionState.ERROR,
                    errorMessage = compat.userMessage
                )
            }
            return
        }

        compat as CastCompatibilityResult.Compatible
        refreshNetworkState()
        if (!_uiState.value.wifiConnected) {
            _uiState.update {
                it.copy(
                    connectionState = CastConnectionState.ERROR,
                    errorMessage = "Wi-Fi is disconnected. Connect to the same network as your TV."
                )
            }
            return
        }

        connectionInProgress = true
        dlnaPollingJob?.cancel()

        // If switching protocol or device, cleanly close previous active receiver first
        val existingActive = _uiState.value.activeDevice
        if (existingActive != null && existingActive.id != device.id) {
            if (existingActive.protocol == CastProtocol.CHROMECAST) {
                lastManualDisconnectAtMs = System.currentTimeMillis()
                googleCast.disconnect(stopRemoteMedia = true)
            } else {
                val oldEndpoints = existingActive.dlnaEndpoints
                if (oldEndpoints != null) {
                    scope.launch { dlnaClient.stop(oldEndpoints) }
                }
            }
            localServer.stop()
        }

        scope.launch {
            try {
                // Pause local playback immediately for handoff
                onPauseLocalForCast()

                var targetUrl = source.uri
                var subtitleCastUrl: String? = null
                var registeredContentLengthBytes: Long? = null

                if (compat.requiresLocalProxy) {
                    val lanAddress = resolveLanIpv4Address()
                    if (lanAddress == null) {
                        localServer.stop()
                        _uiState.update {
                            it.copy(
                                connectionState = CastConnectionState.ERROR,
                                serverStatus = localServer.currentStatus(),
                                errorMessage = "Could not determine your phone's Wi-Fi IPv4 address for LAN TV streaming."
                            )
                        }
                        return@launch
                    }

                    // Show immediate connecting stage while HTTP range probe / local registration completes on IO
                    _uiState.update {
                        it.copy(
                            connectionState = CastConnectionState.CONNECTING,
                            activeDevice = device.copy(isConnected = true),
                            castMediaTitle = source.title.ifBlank { "PrismPlay Media" },
                            isPlaying = false,
                            isBuffering = true,
                            errorMessage = null
                        )
                    }

                    val setupResult = withContext(Dispatchers.IO) {
                        localServer.start(lanAddress)
                        localServer.clearRegisteredEntries()
                        val mediaUrl = localServer.registerMedia(
                            sourceUri = source.uri,
                            mimeType = compat.resolvedMimeType,
                            headers = source.headers
                        )
                        val sizeBytes = mediaUrl?.let { localServer.resolveEntryTotalBytes(it) }
                        val subUrl = if (mediaUrl != null &&
                            device.protocol == CastProtocol.CHROMECAST &&
                            compat.subtitleCompatibleForCast &&
                            !source.subtitleUri.isNullOrBlank()
                        ) {
                            localServer.registerSubtitle(
                                subtitleUri = source.subtitleUri,
                                subtitleMimeType = source.subtitleMimeType
                            )
                        } else {
                            null
                        }
                        Triple(mediaUrl, sizeBytes, subUrl)
                    }

                    val servedMediaUrl = setupResult.first
                    registeredContentLengthBytes = setupResult.second
                    subtitleCastUrl = setupResult.third

                    if (servedMediaUrl == null) {
                        localServer.stop()
                        _uiState.update {
                            it.copy(
                                connectionState = CastConnectionState.ERROR,
                                activeDevice = null,
                                isBuffering = false,
                                serverStatus = localServer.currentStatus(),
                                errorMessage = "Unable to prepare this media stream for LAN TV relay. Check your connection or try Chromecast."
                            )
                        }
                        return@launch
                    }
                    targetUrl = servedMediaUrl
                } else {
                    // Direct URL stream (Chromecast online HTTP or DLNA adaptive stream)
                    if (device.protocol == CastProtocol.CHROMECAST &&
                        compat.subtitleCompatibleForCast &&
                        !source.subtitleUri.isNullOrBlank() &&
                        (source.subtitleUri.startsWith("content://", true) ||
                            source.subtitleUri.startsWith("file://", true) ||
                            source.subtitleUri.startsWith("/"))
                    ) {
                        resolveLanIpv4Address()?.let { lanAddress ->
                            subtitleCastUrl = withContext(Dispatchers.IO) {
                                localServer.start(lanAddress)
                                localServer.registerSubtitle(
                                    subtitleUri = source.subtitleUri,
                                    subtitleMimeType = source.subtitleMimeType
                                )
                            }
                        }
                    } else {
                        localServer.stop()
                    }
                }

                val compatNote = compat.warnings.firstOrNull()
                val subNote = when {
                    source.subtitleUri == null && source.subtitleTrackCount > 0 && device.protocol == CastProtocol.DLNA ->
                        "DLNA TVs control embedded subtitles directly on the TV remote."
                    source.subtitleUri != null && subtitleCastUrl != null ->
                        "External subtitle synced to Chromecast."
                    source.subtitleUri != null && device.protocol == CastProtocol.DLNA ->
                        "External phone subtitle files are not supported by most DLNA TVs."
                    else -> null
                }

                _uiState.update {
                    it.copy(
                        connectionState = CastConnectionState.CONNECTING,
                        activeDevice = device.copy(isConnected = true),
                        castMediaTitle = source.title.ifBlank { "PrismPlay Media" },
                        isPlaying = false,
                        isBuffering = true,
                        isLiveStream = source.isLiveStream,
                        positionMs = if (source.isLiveStream) 0L else source.startPositionMs.coerceAtLeast(0L),
                        durationMs = source.durationMs.coerceAtLeast(0L),
                        supportsRemoteVolume = device.supportsVolume,
                        supportsSeek = !source.isLiveStream,
                        canSwitchTracksOnReceiver = false,
                        compatibilityNote = compatNote,
                        subtitleNote = subNote,
                        errorMessage = null,
                        serverStatus = localServer.currentStatus()
                    )
                }

                AppLogger.info(
                    category = LogCategory.CAST,
                    component = "CastManager",
                    message = "Initiating ${device.protocol.label} cast to ${device.name} (${compat.resolvedMimeType}, proxy=${compat.requiresLocalProxy})",
                    details = "source=${compat.sanitizedDisplaySource}, startPosMs=${source.startPositionMs}, sizeBytes=$registeredContentLengthBytes"
                )

                when (device.protocol) {
                    CastProtocol.CHROMECAST -> {
                        val req = PendingCastLoadRequest(
                            mediaUrl = targetUrl,
                            title = source.title.ifBlank { "PrismPlay Media" },
                            mimeType = compat.resolvedMimeType,
                            isLiveStream = source.isLiveStream,
                            isAudioOnly = source.isAudioOnly,
                            startPositionMs = source.startPositionMs,
                            subtitleUrl = subtitleCastUrl ?: source.subtitleUri?.takeIf {
                                it.startsWith("http", ignoreCase = true) && compat.subtitleCompatibleForCast
                            },
                            subtitleLanguage = source.subtitleLanguage
                        )
                        googleCast.connectAndLoad(device, req)
                    }

                    CastProtocol.DLNA -> {
                        val endpoints = device.dlnaEndpoints
                        if (endpoints == null) {
                            localServer.stop()
                            _uiState.update {
                                it.copy(
                                    connectionState = CastConnectionState.ERROR,
                                    activeDevice = null,
                                    isBuffering = false,
                                    serverStatus = localServer.currentStatus(),
                                    errorMessage = "DLNA device AVTransport service endpoint is unavailable."
                                )
                            }
                            return@launch
                        }

                        var res = dlnaClient.setAvTransportUriAndPlay(
                            endpoints = endpoints,
                            mediaUrl = targetUrl,
                            title = source.title.ifBlank { "PrismPlay Media" },
                            protocolInfo = compat.dlnaProtocolInfo,
                            mimeType = compat.resolvedMimeType,
                            isLiveStream = source.isLiveStream,
                            contentLengthBytes = registeredContentLengthBytes,
                            durationMs = source.durationMs,
                            isLocalProxyUrl = compat.requiresLocalProxy
                        )

                        val isRemoteHttpSource = !source.isLocalContent &&
                            (source.uri.startsWith("http://", ignoreCase = true) ||
                                source.uri.startsWith("https://", ignoreCase = true))

                        if (!res.success && compat.requiresLocalProxy && isRemoteHttpSource && res.upnpErrorCode == 716) {
                            val proxyHits = localServer.acceptedConnectionCount()
                            AppLogger.warn(
                                category = LogCategory.CAST,
                                component = "DlnaCast",
                                message = "LAN proxy rejected with Error 716 by ${endpoints.friendlyName} (proxyConnections=$proxyHits); retrying direct URL"
                            )
                            localServer.stop()
                            val directRes = dlnaClient.setAvTransportUriAndPlay(
                                endpoints = endpoints,
                                mediaUrl = source.uri,
                                title = source.title.ifBlank { "PrismPlay Media" },
                                protocolInfo = compat.dlnaProtocolInfo,
                                mimeType = compat.resolvedMimeType,
                                isLiveStream = source.isLiveStream,
                                contentLengthBytes = registeredContentLengthBytes,
                                durationMs = source.durationMs,
                                isLocalProxyUrl = false
                            )
                            res = if (directRes.success) {
                                directRes
                            } else if (proxyHits == 0) {
                                // Preserve helpful LAN reachability guidance when renderer never reached localServer
                                directRes.copy(
                                    errorMessage = DlnaSsdpAndAvTransportClient.formatResourceNotFoundUserMessage(
                                        deviceName = endpoints.friendlyName,
                                        mimeType = compat.resolvedMimeType,
                                        isLocalProxyUrl = true
                                    )
                                )
                            } else {
                                directRes
                            }
                        }

                        if (res.success) {
                            dlnaHasSeenPlaying = false
                            dlnaConsecutivePollErrors = 0
                            dlnaExpectedStartPosMs = if (source.isLiveStream) 0L else source.startPositionMs.coerceAtLeast(0L)
                            dlnaPendingResumeSeekMs = if (!source.isLiveStream && source.startPositionMs >= 2_000L) {
                                source.startPositionMs
                            } else {
                                0L
                            }
                            _uiState.update {
                                it.copy(
                                    connectionState = CastConnectionState.BUFFERING,
                                    isPlaying = false,
                                    isBuffering = true,
                                    serverStatus = localServer.currentStatus()
                                )
                            }
                            startDlnaPolling(endpoints)
                        } else {
                            val proxyHits = if (compat.requiresLocalProxy) localServer.acceptedConnectionCount() else -1
                            localServer.stop()
                            AppLogger.warn(
                                category = LogCategory.CAST,
                                component = "DlnaCast",
                                message = "DLNA playback start rejected (code=${res.upnpErrorCode}, proxyConnections=$proxyHits): ${res.errorMessage}"
                            )
                            _uiState.update {
                                it.copy(
                                    connectionState = CastConnectionState.ERROR,
                                    activeDevice = null,
                                    isPlaying = false,
                                    isBuffering = false,
                                    serverStatus = localServer.currentStatus(),
                                    errorMessage = res.errorMessage ?: "DLNA TV could not start this media."
                                )
                            }
                        }
                    }
                }
            } finally {
                connectionInProgress = false
            }
        }
    }

    private fun startDlnaPolling(endpoints: DlnaDeviceEndpoints) {
        dlnaPollingJob?.cancel()
        dlnaPollingJob = scope.launch {
            val startedMs = System.currentTimeMillis()
            var prePlayStoppedCount = 0

            while (isActive) {
                val active = _uiState.value.activeDevice
                if (active == null || active.protocol != CastProtocol.DLNA) break

                val transportState = dlnaClient.getTransportState(endpoints)
                val posSnapshot = dlnaClient.getPositionInfo(endpoints)

                if (transportState == null && posSnapshot == null) {
                    dlnaConsecutivePollErrors++
                    if (dlnaConsecutivePollErrors >= 3) {
                        localServer.stop()
                        AppLogger.warn(
                            category = LogCategory.CAST,
                            component = "DlnaCast",
                            message = "Lost contact with DLNA renderer (${endpoints.friendlyName})"
                        )
                        _uiState.update {
                            it.copy(
                                connectionState = CastConnectionState.ERROR,
                                activeDevice = null,
                                isPlaying = false,
                                isBuffering = false,
                                serverStatus = localServer.currentStatus(),
                                errorMessage = "Lost connection to ${endpoints.friendlyName}."
                            )
                        }
                        break
                    }
                } else {
                    dlnaConsecutivePollErrors = 0
                    val isPlaying = transportState == "PLAYING"
                    val isBuffering = transportState == "TRANSITIONING" || (!dlnaHasSeenPlaying && !isPlaying && transportState != "PAUSED_PLAYBACK")
                    if (isPlaying) {
                        dlnaHasSeenPlaying = true
                        prePlayStoppedCount = 0
                        if (dlnaPendingResumeSeekMs >= 2_000L) {
                            val seekTargetMs = dlnaPendingResumeSeekMs
                            dlnaPendingResumeSeekMs = 0L
                            val seekRes = dlnaClient.seek(endpoints, seekTargetMs)
                            AppLogger.info(
                                category = LogCategory.CAST,
                                component = "DlnaCast",
                                message = "Applied post-PLAYING resume seek to ${seekTargetMs}ms (success=${seekRes.success})"
                            )
                        }
                    } else if (!dlnaHasSeenPlaying) {
                        if (transportState == "STOPPED" || transportState == "NO_MEDIA_PRESENT") {
                            prePlayStoppedCount++
                            if (prePlayStoppedCount >= 3) {
                                localServer.stop()
                                AppLogger.warn(
                                    category = LogCategory.CAST,
                                    component = "DlnaCast",
                                    message = "${endpoints.friendlyName} returned $transportState before rendering playback"
                                )
                                _uiState.update {
                                    it.copy(
                                        connectionState = CastConnectionState.ERROR,
                                        activeDevice = null,
                                        isPlaying = false,
                                        isBuffering = false,
                                        serverStatus = localServer.currentStatus(),
                                        errorMessage = "${endpoints.friendlyName} stopped before starting playback. The TV may not support this video codec or stream."
                                    )
                                }
                                break
                            }
                        } else {
                            prePlayStoppedCount = 0
                        }

                        if (System.currentTimeMillis() - startedMs >= 35_000L) {
                            localServer.stop()
                            AppLogger.warn(
                                category = LogCategory.CAST,
                                component = "DlnaCast",
                                message = "DLNA startup buffer timeout after 35s on ${endpoints.friendlyName} (state=$transportState)"
                            )
                            _uiState.update {
                                it.copy(
                                    connectionState = CastConnectionState.ERROR,
                                    activeDevice = null,
                                    isPlaying = false,
                                    isBuffering = false,
                                    serverStatus = localServer.currentStatus(),
                                    errorMessage = "${endpoints.friendlyName} timed out buffering this video. Check Wi-Fi or try Chromecast."
                                )
                            }
                            break
                        }
                    }

                    val currentState = _uiState.value
                    val nextDuration = posSnapshot?.durationMs?.takeIf { it > 0L } ?: currentState.durationMs
                    val polledPos = posSnapshot?.positionMs ?: currentState.positionMs
                    val nextPos = if (!dlnaHasSeenPlaying && polledPos == 0L && dlnaExpectedStartPosMs >= 2_000L) {
                        dlnaExpectedStartPosMs
                    } else {
                        if (polledPos > 0L) dlnaExpectedStartPosMs = 0L
                        polledPos
                    }

                    if (dlnaHasSeenPlaying && (transportState == "STOPPED" || transportState == "NO_MEDIA_PRESENT")) {
                        val completedNaturally = nextDuration > 10_000L && nextPos >= nextDuration - 4_000L
                        localServer.stop()
                        _uiState.update {
                            it.copy(
                                connectionState = CastConnectionState.IDLE,
                                activeDevice = null,
                                isPlaying = false,
                                isBuffering = false,
                                positionMs = if (completedNaturally) nextDuration else nextPos,
                                durationMs = nextDuration,
                                serverStatus = localServer.currentStatus()
                            )
                        }
                        if (completedNaturally) {
                            onMediaCompletedOnReceiver()
                        } else {
                            onRestoreLocalPlayback(nextPos, false)
                        }
                        break
                    }

                    _uiState.update {
                        it.copy(
                            connectionState = if (isBuffering) CastConnectionState.BUFFERING else CastConnectionState.CONNECTED,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            positionMs = nextPos,
                            durationMs = nextDuration,
                            serverStatus = localServer.currentStatus()
                        )
                    }
                }
                delay(1_000L)
            }
        }
    }

    fun play() {
        val active = _uiState.value.activeDevice ?: return
        when (active.protocol) {
            CastProtocol.CHROMECAST -> googleCast.play()
            CastProtocol.DLNA -> {
                val ep = active.dlnaEndpoints ?: return
                scope.launch {
                    val res = dlnaClient.play(ep)
                    if (res.success) {
                        _uiState.update { it.copy(isPlaying = true, isBuffering = false) }
                    } else {
                        _uiState.update { it.copy(noticeMessage = res.errorMessage ?: "TV refused Play") }
                    }
                }
            }
        }
    }

    fun pause() {
        val active = _uiState.value.activeDevice ?: return
        when (active.protocol) {
            CastProtocol.CHROMECAST -> googleCast.pause()
            CastProtocol.DLNA -> {
                val ep = active.dlnaEndpoints ?: return
                scope.launch {
                    val res = dlnaClient.pause(ep)
                    if (res.success) {
                        _uiState.update { it.copy(isPlaying = false, isBuffering = false) }
                    } else {
                        _uiState.update { it.copy(noticeMessage = res.errorMessage ?: "TV refused Pause") }
                    }
                }
            }
        }
    }

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) pause() else play()
    }

    fun seekTo(positionMs: Long) {
        val state = _uiState.value
        val active = state.activeDevice ?: return
        if (!state.supportsSeek) return
        val clamped = if (state.durationMs > 0L) {
            positionMs.coerceIn(0L, state.durationMs)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        when (active.protocol) {
            CastProtocol.CHROMECAST -> {
                _uiState.update { it.copy(positionMs = clamped) }
                googleCast.seekTo(clamped)
            }
            CastProtocol.DLNA -> {
                val ep = active.dlnaEndpoints ?: return
                _uiState.update { it.copy(positionMs = clamped) }
                scope.launch {
                    val res = dlnaClient.seek(ep, clamped)
                    if (!res.success) {
                        _uiState.update { it.copy(noticeMessage = res.errorMessage ?: "This TV does not support seeking") }
                    }
                }
            }
        }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(_uiState.value.positionMs + deltaMs)
    }

    fun setVolumePercent(volume: Float) {
        val state = _uiState.value
        val active = state.activeDevice ?: return
        val clamped = volume.coerceIn(0f, 1f)
        when (active.protocol) {
            CastProtocol.CHROMECAST -> {
                _uiState.update { it.copy(volumePercent = clamped) }
                googleCast.setVolumePercent(clamped)
            }
            CastProtocol.DLNA -> {
                val ep = active.dlnaEndpoints ?: return
                if (!ep.renderingControlUrl.isNullOrBlank()) {
                    _uiState.update { it.copy(volumePercent = clamped) }
                    scope.launch { dlnaClient.setVolumePercent(ep, clamped) }
                }
            }
        }
    }

    fun disconnect(behaviorOverride: CastDisconnectBehavior? = null) {
        val behavior = behaviorOverride ?: settingsConfig.disconnectBehavior
        val current = _uiState.value
        val active = current.activeDevice
        val syncedPositionMs = current.positionMs.coerceAtLeast(0L)

        lastManualDisconnectAtMs = System.currentTimeMillis()
        dlnaPollingJob?.cancel()
        dlnaHasSeenPlaying = false
        dlnaPendingResumeSeekMs = 0L
        dlnaExpectedStartPosMs = 0L

        val stopRemoteMedia = behavior != CastDisconnectBehavior.KEEP_PLAYING_REMOTE
        val resumeLocally = behavior == CastDisconnectBehavior.STOP_AND_RESUME_LOCAL

        var delayedDlnaStop = false
        if (active != null) {
            AppLogger.info(
                category = LogCategory.CAST,
                component = "CastManager",
                message = "Disconnecting from ${active.name} (behavior=${behavior.id}, posMs=$syncedPositionMs)"
            )
            when (active.protocol) {
                CastProtocol.CHROMECAST -> googleCast.disconnect(stopRemoteMedia = stopRemoteMedia)
                CastProtocol.DLNA -> {
                    val ep = active.dlnaEndpoints
                    if (stopRemoteMedia && ep != null) {
                        delayedDlnaStop = true
                        scope.launch {
                            try {
                                kotlinx.coroutines.withTimeoutOrNull(800L) {
                                    dlnaClient.stop(ep)
                                }
                            } finally {
                                localServer.stop()
                                _uiState.update { it.copy(serverStatus = localServer.currentStatus()) }
                            }
                        }
                    }
                }
            }
        }

        if (!delayedDlnaStop) {
            localServer.stop()
        }

        _uiState.update {
            it.copy(
                connectionState = CastConnectionState.IDLE,
                activeDevice = null,
                isPlaying = false,
                isBuffering = false,
                errorMessage = null,
                compatibilityNote = null,
                subtitleNote = null,
                serverStatus = localServer.currentStatus()
            )
        }

        onRestoreLocalPlayback(syncedPositionMs, resumeLocally)
    }

    fun refreshNetworkState() {
        val activeNetwork = connectivityManager?.activeNetwork
        val caps = connectivityManager?.getNetworkCapabilities(activeNetwork)
        val hasLocalLan = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val lanIp = resolveLanIpv4Address()?.hostAddress
        val wifiOk = hasLocalLan || !lanIp.isNullOrBlank()
        _uiState.update {
            it.copy(
                wifiConnected = wifiOk,
                localHostIp = lanIp,
                serverStatus = localServer.currentStatus()
            )
        }
    }

    fun resolveLanIpv4Address(): Inet4Address? {
        try {
            val activeNetwork = connectivityManager?.activeNetwork
            val caps = connectivityManager?.getNetworkCapabilities(activeNetwork)
            if (caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            ) {
                val linkProps = connectivityManager?.getLinkProperties(activeNetwork)
                val fromLink = linkProps?.linkAddresses
                    ?.mapNotNull { it.address as? Inet4Address }
                    ?.firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                if (fromLink != null) return fromLink
            }
        } catch (_: Throwable) {
        }

        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val prioritized = interfaces.filter { iface ->
                !iface.isLoopback && iface.isUp && !iface.isVirtual &&
                    !iface.name.startsWith("rmnet", ignoreCase = true) &&
                    !iface.name.startsWith("ccmni", ignoreCase = true) &&
                    !iface.name.startsWith("tun", ignoreCase = true)
            }.sortedByDescending { iface ->
                when {
                    iface.name.startsWith("wlan", ignoreCase = true) -> 3
                    iface.name.startsWith("eth", ignoreCase = true) -> 2
                    else -> 1
                }
            }
            for (iface in prioritized) {
                val addr = iface.inetAddresses.toList()
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && !it.isLinkLocalAddress && it.isSiteLocalAddress }
                if (addr != null) return addr
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun registerWifiCallback() {
        val cm = connectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                refreshNetworkState()
            }

            override fun onLost(network: Network) {
                refreshNetworkState()
                val current = _uiState.value
                if (!current.wifiConnected && current.isCastingActive) {
                    localServer.stop()
                    dlnaPollingJob?.cancel()
                    AppLogger.warn(
                        category = LogCategory.CAST,
                        component = "CastManager",
                        message = "Wi-Fi lost while casting; stopping local HTTP media server"
                    )
                    _uiState.update {
                        it.copy(
                            connectionState = CastConnectionState.ERROR,
                            isPlaying = false,
                            isBuffering = false,
                            serverStatus = localServer.currentStatus(),
                            errorMessage = "Wi-Fi connection lost during TV casting."
                        )
                    }
                }
            }
        }
        networkCallback = cb
        try {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build()
            cm.registerNetworkCallback(request, cb)
        } catch (_: Throwable) {
        }
    }

    fun shutdown() {
        stopDiscovery()
        dlnaPollingJob?.cancel()
        localServer.stop()
        googleCast.shutdown()
        networkCallback?.let { cb ->
            try {
                connectivityManager?.unregisterNetworkCallback(cb)
            } catch (_: Throwable) {
            }
        }
        networkCallback = null
    }

    private data class Quadruple<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    companion object {
        fun sortDevicesByPreference(
            devices: List<CastDevice>,
            preference: CastProtocolPreference
        ): List<CastDevice> {
            return devices.sortedWith(
                compareBy<CastDevice>(
                    { !it.isConnected },
                    { dev ->
                        when (preference) {
                            CastProtocolPreference.AUTO -> if (dev.protocol == CastProtocol.CHROMECAST) 0 else 1
                            CastProtocolPreference.CHROMECAST_FIRST -> if (dev.protocol == CastProtocol.CHROMECAST) 0 else 1
                            CastProtocolPreference.DLNA_FIRST -> if (dev.protocol == CastProtocol.DLNA) 0 else 1
                        }
                    },
                    { it.name.lowercase(Locale.US) }
                )
            )
        }
    }
}
