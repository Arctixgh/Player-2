package com.prismplay.cast

enum class CastProtocol(val label: String, val badge: String) {
    CHROMECAST("Chromecast", "CAST"),
    DLNA("DLNA / UPnP", "DLNA")
}

enum class CastProtocolPreference(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    AUTO(
        id = "auto",
        label = "Auto (Both)",
        shortLabel = "Auto",
        description = "Discover and show all nearby Chromecast and DLNA TVs"
    ),
    CHROMECAST_FIRST(
        id = "chromecast",
        label = "Chromecast First",
        shortLabel = "Chromecast",
        description = "Prioritize Google Cast devices above DLNA renderers"
    ),
    DLNA_FIRST(
        id = "dlna",
        label = "DLNA First",
        shortLabel = "DLNA",
        description = "Prioritize DLNA / UPnP Smart TV renderers above Chromecast"
    );

    companion object {
        fun fromId(id: String?): CastProtocolPreference =
            entries.firstOrNull {
                it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true)
            } ?: AUTO
    }
}

enum class CastDisconnectBehavior(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    STOP_AND_RESUME_LOCAL(
        id = "stop_resume",
        label = "Stop TV & Resume Here",
        shortLabel = "Stop & Resume",
        description = "Stop playback on the TV and resume locally from the TV timestamp"
    ),
    STOP_REMOTE_ONLY(
        id = "stop_only",
        label = "Stop TV Only",
        shortLabel = "Stop TV",
        description = "Stop playback on the TV and keep local player paused at the synced position"
    ),
    KEEP_PLAYING_REMOTE(
        id = "keep_playing",
        label = "Keep Playing on TV",
        shortLabel = "Detach Only",
        description = "Disconnect the phone controller while letting the TV finish playback"
    );

    companion object {
        fun fromId(id: String?): CastDisconnectBehavior =
            entries.firstOrNull {
                it.id.equals(id, ignoreCase = true) || it.name.equals(id, ignoreCase = true)
            } ?: STOP_AND_RESUME_LOCAL
    }
}

enum class CastConnectionState(val label: String) {
    IDLE("Ready"),
    DISCOVERING("Scanning LAN…"),
    CONNECTING("Connecting…"),
    BUFFERING("Buffering on TV…"),
    CONNECTED("Casting"),
    RECONNECTING("Reconnecting…"),
    DISCONNECTING("Disconnecting…"),
    ERROR("Cast Error")
}

data class DlnaDeviceEndpoints(
    val udn: String,
    val locationUrl: String,
    val avTransportControlUrl: String,
    val renderingControlUrl: String? = null,
    val connectionManagerControlUrl: String? = null,
    val supportedSinkMimeTypes: Set<String> = emptySet(),
    val friendlyName: String,
    val manufacturer: String = "",
    val modelName: String = ""
)

data class CastDevice(
    val id: String,
    val name: String,
    val protocol: CastProtocol,
    val modelName: String = "",
    val manufacturer: String = "",
    val hostAddress: String = "",
    val isConnected: Boolean = false,
    val supportsVolume: Boolean = false,
    val lastSeenMs: Long = 0L,
    val internalRouteId: String? = null,
    val dlnaEndpoints: DlnaDeviceEndpoints? = null
)

data class CastMediaSource(
    val uri: String,
    val title: String,
    val isLocalContent: Boolean = false,
    val isStream: Boolean = false,
    val isLiveStream: Boolean = false,
    val isIptv: Boolean = false,
    val isAudioOnly: Boolean = false,
    val durationMs: Long = 0L,
    val startPositionMs: Long = 0L,
    val mimeType: String? = null,
    val drmLicenseType: String? = null,
    val drmLicenseKey: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val subtitleUri: String? = null,
    val subtitleMimeType: String? = null,
    val subtitleLanguage: String? = null,
    val audioTrackCount: Int = 0,
    val subtitleTrackCount: Int = 0
)

sealed class CastCompatibilityResult {
    data class Compatible(
        val resolvedMimeType: String,
        val dlnaProtocolInfo: String,
        val requiresLocalProxy: Boolean,
        val subtitleCompatibleForCast: Boolean,
        val subtitleCompatibleForDlna: Boolean,
        val warnings: List<String> = emptyList(),
        val sanitizedDisplaySource: String = ""
    ) : CastCompatibilityResult()

    data class Blocked(
        val reasonCode: String,
        val userMessage: String
    ) : CastCompatibilityResult()
}

data class LocalCastServerStatus(
    val isRunning: Boolean = false,
    val bindHost: String? = null,
    val port: Int = 0,
    val activeEntryCount: Int = 0
) {
    fun displaySummary(): String =
        if (isRunning && !bindHost.isNullOrBlank() && port > 0) {
            "Running on $bindHost:$port"
        } else {
            "Stopped"
        }
}

data class CastSettingsConfig(
    val discoveryEnabled: Boolean = true,
    val autoDiscoverOnOpen: Boolean = true,
    val stopDiscoveryOnClose: Boolean = true,
    val preferredProtocol: CastProtocolPreference = CastProtocolPreference.AUTO,
    val disconnectBehavior: CastDisconnectBehavior = CastDisconnectBehavior.STOP_AND_RESUME_LOCAL
)

data class CastPlaybackUiState(
    val connectionState: CastConnectionState = CastConnectionState.IDLE,
    val isDiscovering: Boolean = false,
    val discoveredDevices: List<CastDevice> = emptyList(),
    val activeDevice: CastDevice? = null,
    val castMediaTitle: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isLiveStream: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volumePercent: Float = 1f,
    val isMuted: Boolean = false,
    val supportsRemoteVolume: Boolean = false,
    val supportsSeek: Boolean = true,
    val canSwitchTracksOnReceiver: Boolean = false,
    val compatibilityNote: String? = null,
    val subtitleNote: String? = null,
    val errorMessage: String? = null,
    val noticeMessage: String? = null,
    val wifiConnected: Boolean = true,
    val localHostIp: String? = null,
    val serverStatus: LocalCastServerStatus = LocalCastServerStatus(),
    val googleCastAvailable: Boolean = true
) {
    val isCastingActive: Boolean
        get() = activeDevice != null && connectionState in setOf(
            CastConnectionState.CONNECTING,
            CastConnectionState.BUFFERING,
            CastConnectionState.CONNECTED,
            CastConnectionState.RECONNECTING
        )

    val isMediaActiveOnReceiver: Boolean
        get() = activeDevice != null && connectionState in setOf(
            CastConnectionState.BUFFERING,
            CastConnectionState.CONNECTED,
            CastConnectionState.RECONNECTING
        )

    val hasCastError: Boolean
        get() = connectionState == CastConnectionState.ERROR && !errorMessage.isNullOrBlank()
}
