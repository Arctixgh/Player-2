package com.prismplay.player

import androidx.compose.ui.text.AnnotatedString
import androidx.media3.common.Format
import androidx.media3.common.Player
import com.prismplay.streaming.ClassifiedPlaybackError

/**
 * Aspect ratio & video fit modes for the video surface.
 */
enum class AspectRatioMode(val label: String, val shortLabel: String) {
    BEST_FIT("Best Fit", "Best Fit"),
    FIT_SCREEN("Fit Screen", "Fit Screen"),
    FILL("Fill", "Fill"),
    RATIO_16_9("16:9", "16:9"),
    RATIO_4_3("4:3", "4:3"),
    CENTER("Center", "Center")
}

/**
 * Repeat modes.
 */
enum class RepeatOption(val label: String, val shortLabel: String, val exoMode: Int) {
    OFF("Repeat Off", "OFF", Player.REPEAT_MODE_OFF),
    ONE("Repeat One", "1X", Player.REPEAT_MODE_ONE),
    ALL("Repeat All", "ALL", Player.REPEAT_MODE_ALL)
}

/**
 * Active mode for the player Sleep Timer.
 */
enum class SleepTimerMode {
    OFF,
    COUNTDOWN,
    END_OF_TRACK
}

/**
 * Audio track representation.
 */
data class AudioTrackItem(
    val id: String,
    val name: String,
    val language: String?,
    val format: Format,
    val isSelected: Boolean
)

/**
 * Subtitle / text track representation.
 */
data class SubtitleTrackItem(
    val id: String,
    val name: String,
    val language: String?,
    val isSelected: Boolean
)

/**
 * Video track / quality representation.
 */
data class VideoTrackItem(
    val id: String,
    val width: Int,
    val height: Int,
    val bitrate: Int,
    val label: String,
    val isSelected: Boolean,
    val frameRate: Float = 0f
)

/**
 * A-B Repeat loop configuration.
 */
data class ABRepeatState(
    val enabled: Boolean = false,
    val pointA: Long? = null,
    val pointB: Long? = null
)

/**
 * Real-time video playback statistics.
 */
data class PlaybackStats(
    val resolution: String = "N/A",
    val codec: String = "N/A",
    val bitrateKbps: Int = 0,
    val videoBitrateKbps: Int = 0,
    val audioCodec: String = "N/A",
    val audioBitrateKbps: Int = 0,
    val audioSampleRateHz: Int = 0,
    val audioChannelCount: Int = 0,
    val audioChannelConfig: String = "N/A",
    val audioFormat: String = "N/A",
    val videoDecoderName: String = "",
    val isHardwareVideoDecoder: Boolean? = null,
    val audioDecoderName: String = "",
    val bufferedDurationMs: Long = 0L,
    val bufferedPercent: Int = -1,
    val droppedFrames: Int = 0,
    val fps: String = "N/A",
    val detectedFormat: String = "N/A",
    val mediaSource: String = "N/A",
    val streamProtocol: String = "",
    val sanitizedResolvedUrl: String = "",
    val redirectCount: Int = 0,
    val drmStatus: String = "None",
    val audioTrackCount: Int = 0,
    val subtitleTrackCount: Int = 0
) {
    fun formattedVideoDecoder(): String {
        if (videoDecoderName.isBlank()) return "N/A"
        val modeTag = when (isHardwareVideoDecoder) {
            true -> "HW"
            false -> "SW"
            null -> ""
        }
        return if (modeTag.isNotEmpty()) "$modeTag · $videoDecoderName" else videoDecoderName
    }

    fun formattedAudioSampleAndChannels(): String {
        val samplePart = if (audioSampleRateHz > 0) {
            if (audioSampleRateHz % 1000 == 0) "${audioSampleRateHz / 1000} kHz"
            else String.format(java.util.Locale.US, "%.1f kHz", audioSampleRateHz / 1000f)
        } else null
        val chPart = audioChannelConfig.takeIf {
            it.isNotBlank() && it != "N/A" && it != "--" && it != "Auto"
        }
        return when {
            samplePart != null && chPart != null -> "$samplePart · $chPart"
            samplePart != null -> samplePart
            chPart != null -> chPart
            else -> "N/A"
        }
    }
}

/**
 * Comprehensive UI state for the video player.
 */
data class PlayerUiState(
    val uri: String = "",
    val title: String = "",
    val isStream: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isTemporarySpeedActive: Boolean = false,
    val isTemporarySpeedLocked: Boolean = false,
    val temporarySpeedValue: Float = 2.0f,
    val volumePercent: Float = 1.0f,
    val audioBoostPercent: Int = 100,
    val brightnessPercent: Float = 0.5f,
    val nightModeBrightness: Float = 0.38f,
    val aspectRatio: AspectRatioMode = AspectRatioMode.BEST_FIT,
    val repeatOption: RepeatOption = RepeatOption.OFF,
    val isLocked: Boolean = false,
    val isRotationLocked: Boolean = false,
    val isNightMode: Boolean = false,
    val isAudioOnlyMode: Boolean = false,
    val hasVideoTrack: Boolean = true,
    val videoWidthPx: Int = 0,
    val videoHeightPx: Int = 0,
    val isMuted: Boolean = false,
    val subtitleFontSizeSp: Int = 18,
    val audioTracks: List<AudioTrackItem> = emptyList(),
    val subtitleTracks: List<SubtitleTrackItem> = emptyList(),
    val videoTracks: List<VideoTrackItem> = emptyList(),
    val isAutoQuality: Boolean = true,
    val audioDelayMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
    val abRepeat: ABRepeatState = ABRepeatState(),
    val stats: PlaybackStats = PlaybackStats(),
    val sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF,
    val sleepTimerRemainingSec: Long? = null,
    val sleepTimerTotalSec: Long = 0L,
    val sleepTimerIsPaused: Boolean = false,
    val sleepTimerEndOfTrackUri: String? = null,
    val sleepTimerDimFactor: Float = 0f,
    val sleepTimerExpired: Boolean = false,
    val errorMessage: String? = null,
    val classifiedError: ClassifiedPlaybackError? = null,
    val nonFatalNotice: String? = null,
    val isLiveStream: Boolean = false,
    val isAtLiveEdge: Boolean = true,
    val liveOffsetMs: Long = 0L,
    val currentSubtitleText: String = "",
    val currentSubtitleStyledText: AnnotatedString? = null,
    val hasBitmapSubtitleCues: Boolean = false,
    val equalizer: EqualizerState = EqualizerState(),
    val queueSourceType: QueueSourceType = QueueSourceType.SINGLE
) {
    /**
     * True strictly for standalone online stream playback (Online Streams tab, direct URLs,
     * stream bookmarks/links). False for local media AND IPTV playlist channels.
     */
    val isStandaloneStreamOnly: Boolean
        get() = isStream && queueSourceType != QueueSourceType.IPTV

    /**
     * True strictly when playing a channel from an IPTV playlist.
     * False for local media files and standalone online streams.
     */
    val isIptvLiveSession: Boolean
        get() = queueSourceType == QueueSourceType.IPTV && uri.isNotBlank()

    val isSleepTimerActive: Boolean
        get() = sleepTimerMode != SleepTimerMode.OFF

    val isSleepTimerDimming: Boolean
        get() = sleepTimerDimFactor > 0.01f
}

const val SLEEP_TIMER_DIM_LEAD_MS = 30_000L
const val SLEEP_TIMER_MAX_FADE_DIM = 0.72f
const val SLEEP_TIMER_EXPIRED_DIM = 0.78f

fun computeSleepTimerDimFactor(remainingMs: Long): Float {
    if (remainingMs <= 0L) return SLEEP_TIMER_EXPIRED_DIM
    if (remainingMs > SLEEP_TIMER_DIM_LEAD_MS) return 0f
    val progress = ((SLEEP_TIMER_DIM_LEAD_MS - remainingMs).toFloat() / SLEEP_TIMER_DIM_LEAD_MS.toFloat())
        .coerceIn(0f, 1f)
    return progress * SLEEP_TIMER_MAX_FADE_DIM
}

fun formatSleepTimerCountdown(remainingSec: Long): String {
    val safeSec = remainingSec.coerceAtLeast(0L)
    val hours = safeSec / 3600L
    val minutes = (safeSec % 3600L) / 60L
    val seconds = safeSec % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatSleepTimerPillLabel(state: PlayerUiState): String? {
    return when {
        state.sleepTimerMode == SleepTimerMode.END_OF_TRACK -> "End of Track"
        state.sleepTimerMode == SleepTimerMode.COUNTDOWN && (state.sleepTimerRemainingSec ?: 0L) > 0L -> {
            val formatted = formatSleepTimerCountdown(state.sleepTimerRemainingSec ?: 0L)
            if (state.sleepTimerIsPaused) "$formatted • Paused" else formatted
        }
        (state.sleepTimerRemainingSec ?: 0L) > 0L -> {
            val formatted = formatSleepTimerCountdown(state.sleepTimerRemainingSec ?: 0L)
            if (state.sleepTimerIsPaused) "$formatted • Paused" else formatted
        }
        state.sleepTimerExpired -> "Sleep Ended"
        else -> null
    }
}

fun formatVideoCodecLabel(mimeType: String?, codecs: String? = null): String {
    return when (mimeType?.lowercase(java.util.Locale.US)) {
        "video/avc" -> "H.264 (AVC)"
        "video/hevc" -> "H.265 (HEVC)"
        "video/av01" -> "AV1"
        "video/x-vnd.on2.vp9" -> "VP9"
        "video/x-vnd.on2.vp8" -> "VP8"
        "video/dolby-vision" -> "Dolby Vision"
        "video/mp4v-es" -> "MPEG-4"
        "video/mpeg2" -> "MPEG-2"
        "video/3gpp" -> "H.263"
        null, "" -> {
            val c = codecs?.lowercase(java.util.Locale.US).orEmpty()
            when {
                c.startsWith("avc1") || c.startsWith("h264") -> "H.264 (AVC)"
                c.startsWith("hvc1") || c.startsWith("hev1") -> "H.265 (HEVC)"
                c.startsWith("av01") -> "AV1"
                c.startsWith("vp09") || c.startsWith("vp9") -> "VP9"
                c.startsWith("vp08") || c.startsWith("vp8") -> "VP8"
                else -> "N/A"
            }
        }
        else -> mimeType.substringAfter("/").uppercase(java.util.Locale.US)
    }
}

fun formatAudioCodecLabel(mimeType: String?): String {
    return when (mimeType?.lowercase(java.util.Locale.US)) {
        "audio/eac3" -> "E-AC-3"
        "audio/eac3-joc" -> "E-AC-3 JOC"
        "audio/ac3" -> "AC-3"
        "audio/ac4" -> "AC-4"
        "audio/vnd.dts" -> "DTS"
        "audio/vnd.dts.hd" -> "DTS-HD"
        "audio/true-hd" -> "TrueHD"
        "audio/mp4a-latm" -> "AAC"
        "audio/mpeg" -> "MP3"
        "audio/flac" -> "FLAC"
        "audio/opus" -> "Opus"
        "audio/vorbis" -> "Vorbis"
        "audio/raw" -> "PCM"
        null, "" -> "N/A"
        else -> mimeType.substringAfter("/").uppercase(java.util.Locale.US)
    }
}

fun formatChannelLayout(channelCount: Int): String {
    return when {
        channelCount == 1 -> "Mono (1.0)"
        channelCount == 2 -> "Stereo (2.0)"
        channelCount == 6 -> "5.1"
        channelCount == 8 -> "7.1"
        channelCount > 0 -> "${channelCount}ch"
        else -> "N/A"
    }
}

/**
 * Classifies an Android MediaCodec / FFmpeg decoder name as Hardware (true) or Software (false).
 */
fun isLikelyHardwareDecoder(decoderName: String?): Boolean? {
    if (decoderName.isNullOrBlank()) return null
    val lower = decoderName.lowercase(java.util.Locale.US)
    val softwareHints = listOf(
        "omx.google.",
        "c2.android.",
        "c2.google.",
        "ffmpeg",
        ".sw.",
        "software",
        "libdav1d",
        "libvpx",
        "gav1"
    )
    return softwareHints.none { lower.contains(it) }
}
