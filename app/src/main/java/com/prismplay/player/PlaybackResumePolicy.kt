package com.prismplay.player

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
     * preventing a 0ms error/early-buffer close from wiping a previously saved mid-video position
     * unless [allowResetToZero] is true (explicit user Restart action).
     */
    fun resolvePersistedPosition(
        incomingPositionMs: Long,
        incomingDurationMs: Long,
        existingLastPositionMs: Long?,
        existingCompleted: Boolean,
        allowResetToZero: Boolean = false
    ): Pair<Long, Boolean> {
        val safePos = incomingPositionMs.coerceAtLeast(0L)
        if (allowResetToZero && safePos == 0L) {
            return 0L to false
        }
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
     * Returns `true` if a periodic progress write can be skipped to avoid redundant Room/disk churn.
     */
    fun shouldThrottleProgressWrite(
        lastWrittenUri: String?,
        lastWrittenPosMs: Long,
        lastWrittenDurationMs: Long,
        newUri: String,
        newPosMs: Long,
        newDurationMs: Long,
        isCompleted: Boolean,
        force: Boolean = false,
        minDeltaMs: Long = 1_500L
    ): Boolean {
        if (force || isCompleted) return false
        if (lastWrittenUri != newUri) return false
        if (lastWrittenDurationMs != newDurationMs) return false
        return abs(newPosMs - lastWrittenPosMs) < minDeltaMs
    }

    /**
     * Extracts a clean display title and optional episode badge (e.g., "S1 • E3" or "Ep 4")
     * from common video/series filenames without requiring extra database columns.
     */
    fun parseEpisodeLabel(rawTitle: String): Pair<String, String?> {
        val trimmed = rawTitle.trim()
        if (trimmed.isEmpty()) return "Media" to null

        val seasonEpRegex = Regex("""(?i)[\s._\-\[]*(S(\d{1,2})[\s._\-]*E(\d{1,3}))[\s._\-\]]*""")
        seasonEpRegex.find(trimmed)?.let { match ->
            val season = match.groupValues[2].toIntOrNull()
            val episode = match.groupValues[3].toIntOrNull()
            val badge = if (season != null && episode != null) "S$season • E$episode" else match.groupValues[1].uppercase()
            val cleaned = trimmed.replaceRange(match.range, " ")
                .replace(Regex("""\s{2,}"""), " ")
                .trim(' ', '-', '_', '.', '•')
            return cleaned.ifBlank { trimmed } to badge
        }

        val epOnlyRegex = Regex("""(?i)[\s._\-\[]*(?:episode|ep)[\s._\-]*(\d{1,3})\b[\s._\-\]]*""")
        epOnlyRegex.find(trimmed)?.let { match ->
            val ep = match.groupValues[1].toIntOrNull()
            if (ep != null) {
                val badge = "Ep $ep"
                val cleaned = trimmed.replaceRange(match.range, " ")
                    .replace(Regex("""\s{2,}"""), " ")
                    .trim(' ', '-', '_', '.', '•')
                return cleaned.ifBlank { trimmed } to badge
            }
        }

        return trimmed to null
    }

    /**
     * Deduplicates Continue Watching entries by normalized URI, drops completed/too-short entries,
     * and preserves most-recently-updated order.
     */
    fun deduplicateContinueWatching(
        entries: List<com.prismplay.data.model.WatchHistoryEntity>,
        minPositionMs: Long = 1_000L,
        limit: Int = 10
    ): List<com.prismplay.data.model.WatchHistoryEntity> {
        if (entries.isEmpty()) return emptyList()
        val seenKeys = HashSet<String>()
        return entries
            .asSequence()
            .filter { !it.isCompleted && it.lastPositionMs > minPositionMs && it.uri.isNotBlank() }
            .sortedByDescending { it.updatedAt }
            .filter { entry ->
                val canonicalKey = entry.uri.trim().trimEnd('/').lowercase(java.util.Locale.US)
                seenKeys.add(canonicalKey)
            }
            .take(limit)
            .toList()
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
