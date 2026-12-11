package com.example.player

import androidx.compose.ui.text.AnnotatedString
import androidx.media3.common.Format
import androidx.media3.common.Player
import com.example.streaming.ClassifiedPlaybackError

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
    val resolution: String = "--",
    val codec: String = "--",
    val bitrateKbps: Int = 0,
    val audioFormat: String = "--",
    val bufferedDurationMs: Long = 0L,
    val droppedFrames: Int = 0,
    val fps: String = "--",
    val detectedFormat: String = "--",
    val mediaSource: String = "--",
    val sanitizedResolvedUrl: String = "",
    val redirectCount: Int = 0,
    val drmStatus: String = "None",
    val audioTrackCount: Int = 0,
    val subtitleTrackCount: Int = 0
)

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
    val sleepTimerRemainingSec: Long? = null,
    val sleepTimerTotalSec: Long = 0L,
    val sleepTimerIsPaused: Boolean = false,
    val errorMessage: String? = null,
    val classifiedError: ClassifiedPlaybackError? = null,
    val nonFatalNotice: String? = null,
    val isLiveStream: Boolean = false,
    val isAtLiveEdge: Boolean = true,
    val liveOffsetMs: Long = 0L,
    val currentSubtitleText: String = "",
    val currentSubtitleStyledText: AnnotatedString? = null,
    val hasBitmapSubtitleCues: Boolean = false,
    val equalizer: EqualizerState = EqualizerState()
)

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

fun formatAudioCodecLabel(mimeType: String?): String {
    return when (mimeType?.lowercase()) {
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
        null, "" -> "--"
        else -> mimeType.substringAfter("/").uppercase()
    }
}

fun formatChannelLayout(channelCount: Int): String {
    return when {
        channelCount == 1 -> "Mono"
        channelCount == 2 -> "Stereo"
        channelCount == 6 -> "5.1"
        channelCount == 8 -> "7.1"
        channelCount > 0 -> "${channelCount}ch"
        else -> "Auto"
    }
}
