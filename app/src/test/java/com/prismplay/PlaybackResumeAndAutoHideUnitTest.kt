package com.prismplay

import com.prismplay.player.PlaybackResumePolicy
import com.prismplay.player.PlayerAutoHidePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackResumeAndAutoHideUnitTest {

    // --- PlaybackResumePolicy tests ---

    @Test
    fun `reopening closed video restores exact saved position from memory or history`() {
        val fromMemory = PlaybackResumePolicy.resolveStartPositionMs(
            explicitStartPosMs = 0L,
            inMemorySavedPosMs = 92_450L,
            historyLastPosMs = 40_000L,
            historyCompleted = false,
            resumeEnabled = true,
            allowSavedResume = true,
            isLiveStream = false,
            knownDurationMs = 300_000L
        )
        assertEquals(92_450L, fromMemory)

        val fromHistory = PlaybackResumePolicy.resolveStartPositionMs(
            explicitStartPosMs = 0L,
            inMemorySavedPosMs = null,
            historyLastPosMs = 148_200L,
            historyCompleted = false,
            resumeEnabled = true,
            allowSavedResume = true,
            isLiveStream = false,
            knownDurationMs = 300_000L
        )
        assertEquals(148_200L, fromHistory)
    }

    @Test
    fun `completed video restarts at beginning on reopen`() {
        val fromCompletedHistory = PlaybackResumePolicy.resolveStartPositionMs(
            explicitStartPosMs = 0L,
            inMemorySavedPosMs = null,
            historyLastPosMs = 298_000L,
            historyCompleted = true,
            resumeEnabled = true,
            allowSavedResume = true,
            isLiveStream = false,
            knownDurationMs = 300_000L
        )
        assertEquals(0L, fromCompletedHistory)

        val (persistedPos, isCompleted) = PlaybackResumePolicy.resolvePersistedPosition(
            incomingPositionMs = 298_500L,
            incomingDurationMs = 300_000L,
            existingLastPositionMs = 120_000L,
            existingCompleted = false
        )
        assertEquals(0L, persistedPos)
        assertTrue(isCompleted)
    }

    @Test
    fun `live stream and disabled resume setting always start from zero`() {
        val liveStart = PlaybackResumePolicy.resolveStartPositionMs(
            explicitStartPosMs = 45_000L,
            inMemorySavedPosMs = 45_000L,
            historyLastPosMs = 45_000L,
            historyCompleted = false,
            resumeEnabled = true,
            allowSavedResume = true,
            isLiveStream = true,
            knownDurationMs = 0L
        )
        assertEquals(0L, liveStart)

        val disabledResume = PlaybackResumePolicy.resolveStartPositionMs(
            explicitStartPosMs = 0L,
            inMemorySavedPosMs = 60_000L,
            historyLastPosMs = 60_000L,
            historyCompleted = false,
            resumeEnabled = false,
            allowSavedResume = true,
            isLiveStream = false,
            knownDurationMs = 180_000L
        )
        assertEquals(0L, disabledResume)
    }

    @Test
    fun `zero ms close before ready does not wipe previously saved mid-video position`() {
        val (persistedPos, isCompleted) = PlaybackResumePolicy.resolvePersistedPosition(
            incomingPositionMs = 0L,
            incomingDurationMs = 300_000L,
            existingLastPositionMs = 135_000L,
            existingCompleted = false
        )
        assertEquals(135_000L, persistedPos)
        assertFalse(isCompleted)
    }

    @Test
    fun `pending resume position is preserved before STATE_READY and triggers deferred seek on drift`() {
        assertTrue(
            PlaybackResumePolicy.shouldPreservePendingPosition(
                pendingResumePositionMs = 85_000L,
                isPlaybackReady = false,
                reportedPositionMs = 0L
            )
        )
        assertFalse(
            PlaybackResumePolicy.shouldPreservePendingPosition(
                pendingResumePositionMs = 85_000L,
                isPlaybackReady = true,
                reportedPositionMs = 85_100L
            )
        )

        // ExoPlayer ignored initial seek and reported 0ms at STATE_READY -> must issue deferred seek
        val deferredTarget = PlaybackResumePolicy.resolveDeferredReadySeekTarget(
            pendingResumePositionMs = 85_000L,
            currentExoPositionMs = 0L,
            isLive = false,
            isSeekable = true,
            durationMs = 240_000L
        )
        assertEquals(85_000L, deferredTarget)

        // ExoPlayer already landed close to target -> no redundant seek needed
        val alreadyAligned = PlaybackResumePolicy.resolveDeferredReadySeekTarget(
            pendingResumePositionMs = 85_000L,
            currentExoPositionMs = 84_600L,
            isLive = false,
            isSeekable = true,
            durationMs = 240_000L
        )
        assertNull(alreadyAligned)
    }

    // --- PlayerAutoHidePolicy tests ---

    @Test
    fun `auto-hide pauses during active brightness or volume gesture and resumes cleanly after release`() {
        // Playing with controls visible and no active gesture -> should schedule auto-hide
        assertTrue(
            PlayerAutoHidePolicy.shouldScheduleAutoHide(
                controlsVisible = true,
                isPlaying = true,
                isLocked = false,
                anySheetOpen = false,
                isWalkthroughActive = false,
                isGestureInteracting = false,
                isSeekBarScrubbing = false
            )
        )

        // Active brightness/volume swipe -> auto-hide pauses while finger is down
        assertFalse(
            PlayerAutoHidePolicy.shouldScheduleAutoHide(
                controlsVisible = true,
                isPlaying = true,
                isLocked = false,
                anySheetOpen = false,
                isWalkthroughActive = false,
                isGestureInteracting = true,
                isSeekBarScrubbing = false
            )
        )

        // Per-frame move callbacks during active gesture do not thrash the timer token
        assertFalse(
            PlayerAutoHidePolicy.shouldBumpTokenOnGestureInteraction(
                controlsVisible = true,
                isGestureInteracting = true
            )
        )

        // Gesture release bumps token when controls are visible so full timeout restarts cleanly
        assertTrue(
            PlayerAutoHidePolicy.shouldBumpTokenOnActiveStateChange(
                wasActive = true,
                isActive = false,
                controlsVisible = true
            )
        )

        // Gesture release when controls are hidden does not bump token unnecessarily
        assertFalse(
            PlayerAutoHidePolicy.shouldBumpTokenOnActiveStateChange(
                wasActive = true,
                isActive = false,
                controlsVisible = false
            )
        )
    }

    @Test
    fun `auto-hide respects seek-bar scrubbing, paused state, open sheets, and configured timeout`() {
        // Active seek-bar scrub suspends auto-hide
        assertFalse(
            PlayerAutoHidePolicy.shouldScheduleAutoHide(
                controlsVisible = true,
                isPlaying = true,
                isLocked = false,
                anySheetOpen = false,
                isWalkthroughActive = false,
                isGestureInteracting = false,
                isSeekBarScrubbing = true
            )
        )

        // Paused playback keeps controls visible unless screen is locked
        assertFalse(
            PlayerAutoHidePolicy.shouldScheduleAutoHide(
                controlsVisible = true,
                isPlaying = false,
                isLocked = false,
                anySheetOpen = false,
                isWalkthroughActive = false,
                isGestureInteracting = false,
                isSeekBarScrubbing = false
            )
        )
        assertTrue(
            PlayerAutoHidePolicy.shouldScheduleAutoHide(
                controlsVisible = true,
                isPlaying = false,
                isLocked = true,
                anySheetOpen = false,
                isWalkthroughActive = false,
                isGestureInteracting = false,
                isSeekBarScrubbing = false
            )
        )

        // Open sheet keeps controls visible
        assertFalse(
            PlayerAutoHidePolicy.shouldScheduleAutoHide(
                controlsVisible = true,
                isPlaying = true,
                isLocked = false,
                anySheetOpen = true,
                isWalkthroughActive = false,
                isGestureInteracting = false,
                isSeekBarScrubbing = false
            )
        )

        // Timeout respects user setting (min 2s) and caps locked mode at 2.6s
        assertEquals(5_000L, PlayerAutoHidePolicy.resolveTimeoutMs(controlsTimeoutSec = 5, isLocked = false))
        assertEquals(2_000L, PlayerAutoHidePolicy.resolveTimeoutMs(controlsTimeoutSec = 1, isLocked = false))
        assertEquals(2_600L, PlayerAutoHidePolicy.resolveTimeoutMs(controlsTimeoutSec = 5, isLocked = true))
        assertEquals(2_000L, PlayerAutoHidePolicy.resolveTimeoutMs(controlsTimeoutSec = 2, isLocked = true))
    }
}
