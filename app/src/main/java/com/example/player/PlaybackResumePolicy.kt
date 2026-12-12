package com.example.player

import kotlin.math.abs

/**
 * Point-in-time snapshot of active playback progress captured synchronously from ExoPlayer
 * before playback is stopped, switched, or backgrounded.
 */
data class PlaybackPositionSnapshot(
    val uri: String,
    val title: String,
    val positionMs: Long,
    val durationMs: Long,
    val isStream: Boolean,
    val isLiveStream: Boolean
)

/**
 * Pure-Kotlin policy governing playback progress persistence, resume position resolution,
 * pending-resume protection during media preparation/buffering, and deferred STATE_READY seek correction.
 */
object PlaybackResumePolicy {

    const val COMPLETION_THRESHOLD_MS: Long = 3_000L
    const val SHORT_MEDIA_THRESHOLD_MS: Long = 10_000L
    const val SHORT_MEDIA_COMPLETION_MARGIN_MS: Long = 500L
    const val RESUME_DRIFT_TOLERANCE_MS: Long = 1_500L
    const val RESUME_END_MARGIN_MS: Long = 1_000L

    /**
     * Determines whether [positionMs] represents natural completion of media with [durationMs].
     */
    fun isPlaybackCompleted(positionMs: Long, durationMs: Long): Boolean {
        if (durationMs <= 0L) return false
        val safePos = positionMs.coerceAtLeast(0L)
        return if (durationMs <= SHORT_MEDIA_THRESHOLD_MS) {
            val cutoff = (durationMs - SHORT_MEDIA_COMPLETION_MARGIN_MS).coerceAtLeast(1L)
            safePos >= cutoff
        } else {
            val cutoff = (durationMs - COMPLETION_THRESHOLD_MS).coerceAtLeast(0L)
            safePos >= cutoff
        }
    }

    /**
     * Clamps a candidate resume position into a safe playable range before the end of the media.
     * Returns `0L` if the media was already completed.
     */
    fun clampResumePosition(positionMs: Long, durationMs: Long): Long {
        if (positionMs <= 0L) return 0L
        if (durationMs <= 0L) return positionMs
        if (isPlaybackCompleted(positionMs, durationMs)) return 0L
        val maxResumePos = (durationMs - RESUME_END_MARGIN_MS).coerceAtLeast(0L)
        return positionMs.coerceIn(0L, maxResumePos)
    }

    /**
     * Resolves the effective start position for opening a media item.
     *
     * Priority order:
     * 1. Live streams always start at 0 / live edge.
     * 2. Explicit non-zero [explicitStartPosMs] (e.g., Continue Watching tap or external subtitle reload).
     * 3. Synchronously captured in-memory saved position (avoids Room write/read race when reopening rapidly).
     * 4. Persisted Room watch-history entry when not completed.
     */
    fun resolveStartPositionMs(
        explicitStartPosMs: Long,
        inMemorySavedPosMs: Long?,
        historyLastPosMs: Long?,
        historyCompleted: Boolean,
        resumeEnabled: Boolean,
        allowSavedResume: Boolean,
        isLiveStream: Boolean,
        knownDurationMs: Long
    ): Long {
        if (isLiveStream) return 0L
        if (explicitStartPosMs > 0L) {
            return clampResumePosition(explicitStartPosMs, knownDurationMs)
        }
        if (!resumeEnabled || !allowSavedResume) return 0L

        if (inMemorySavedPosMs != null) {
            return clampResumePosition(inMemorySavedPosMs, knownDurationMs)
        }

        if (historyLastPosMs != null && !historyCompleted && historyLastPosMs > 0L) {
            return clampResumePosition(historyLastPosMs, knownDurationMs)
        }
        return 0L
    }

    /**
     * Resolves the `(lastPositionMs, isCompleted)` pair to persist in watch history,
     * preventing a 0ms error/early-buffer close from wiping a previously saved mid-video position.
     */
    fun resolvePersistedPosition(
        incomingPositionMs: Long,
        incomingDurationMs: Long,
        existingLastPositionMs: Long?,
        existingCompleted: Boolean
    ): Pair<Long, Boolean> {
        val safePos = incomingPositionMs.coerceAtLeast(0L)
        val completed = isPlaybackCompleted(safePos, incomingDurationMs)
        if (completed) {
            return 0L to true
        }
        if (safePos == 0L && existingLastPositionMs != null && existingLastPositionMs > 0L && !existingCompleted) {
            return existingLastPositionMs to false
        }
        return safePos to false
    }

    /**
     * Returns `true` when [pendingResumePositionMs] should be preserved in UI state instead of being
     * overwritten by a transient `0L` position reported by ExoPlayer before `STATE_READY`.
     */
    fun shouldPreservePendingPosition(
        pendingResumePositionMs: Long,
        isPlaybackReady: Boolean,
        reportedPositionMs: Long
    ): Boolean {
        if (pendingResumePositionMs <= 0L) return false
        return !isPlaybackReady || reportedPositionMs == 0L
    }

    /**
     * When ExoPlayer reaches `STATE_READY`, returns a target seek position if ExoPlayer failed to
     * honor the initial `setMediaItem(mediaItem, startPos)` position (e.g., certain containers or streams),
     * or `null` if ExoPlayer is already aligned within [RESUME_DRIFT_TOLERANCE_MS].
     */
    fun resolveDeferredReadySeekTarget(
        pendingResumePositionMs: Long,
        currentExoPositionMs: Long,
        isLive: Boolean,
        isSeekable: Boolean,
        durationMs: Long
    ): Long? {
        if (pendingResumePositionMs <= 0L || isLive || !isSeekable) return null
        val target = clampResumePosition(pendingResumePositionMs, durationMs)
        if (target <= 0L) return null
        return if (abs(currentExoPositionMs - target) > RESUME_DRIFT_TOLERANCE_MS) {
            target
        } else {
            null
        }
    }
}
