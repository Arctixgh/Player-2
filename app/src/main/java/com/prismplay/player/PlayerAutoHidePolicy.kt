package com.prismplay.player

/**
 * Pure-Kotlin state and timeout policy governing player controller auto-hide behavior.
 * Ensures brightness, volume, edge-rail, pinch, and seek-bar interactions cleanly pause
 * the auto-hide timer while active and reliably resume countdown once released.
 */
object PlayerAutoHidePolicy {

    const val MIN_TIMEOUT_SEC: Int = 2
    const val LOCKED_MAX_TIMEOUT_MS: Long = 2_600L

    /**
     * Returns `true` when the player controls auto-hide timer should actively count down.
     */
    fun shouldScheduleAutoHide(
        controlsVisible: Boolean,
        isPlaying: Boolean,
        isLocked: Boolean,
        anySheetOpen: Boolean,
        isWalkthroughActive: Boolean,
        isGestureInteracting: Boolean,
        isSeekBarScrubbing: Boolean
    ): Boolean {
        if (!controlsVisible) return false
        if (anySheetOpen || isWalkthroughActive) return false
        if (isGestureInteracting || isSeekBarScrubbing) return false
        return isPlaying || isLocked
    }

    /**
     * Computes the effective auto-hide delay in milliseconds from the user's configured
     * [controlsTimeoutSec] setting and lock state.
     */
    fun resolveTimeoutMs(
        controlsTimeoutSec: Int,
        isLocked: Boolean
    ): Long {
        val baseTimeoutMs = controlsTimeoutSec.coerceAtLeast(MIN_TIMEOUT_SEC) * 1000L
        return if (isLocked) minOf(baseTimeoutMs, LOCKED_MAX_TIMEOUT_MS) else baseTimeoutMs
    }

    /**
     * Determines whether an interaction callback from the gesture layer should bump the
     * auto-hide reset token. During an active continuous gesture (e.g., brightness or volume swipe),
     * auto-hide is already suspended via [isGestureInteracting], so per-frame move callbacks
     * avoid thrashing the timer; releasing the gesture resets the countdown cleanly.
     */
    fun shouldBumpTokenOnGestureInteraction(
        controlsVisible: Boolean,
        isGestureInteracting: Boolean
    ): Boolean {
        return controlsVisible && !isGestureInteracting
    }

    /**
     * Determines whether transitioning [wasActive] -> [isActive] for a gesture or seek-bar scrub
     * should bump the auto-hide reset token so the full configured timeout starts fresh on release.
     */
    fun shouldBumpTokenOnActiveStateChange(
        wasActive: Boolean,
        isActive: Boolean,
        controlsVisible: Boolean
    ): Boolean {
        return wasActive && !isActive && controlsVisible
    }
}

/**
 * Resolves the Activity `requestedOrientation` update when [isLocked] changes.
 * Returns `null` when no orientation update should be issued (e.g., initial unlocked mount
 * so [DefaultOrientationMode] is preserved, or immediately after a manual `rotateScreen()`
 * action that intentionally unlocked rotation while requesting a specific orientation).
 */
internal fun resolveRotationLockOrientation(
    previousLocked: Boolean?,
    isLocked: Boolean,
    skipUnlockReset: Boolean
): Int? {
    if (isLocked) {
        return android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LOCKED
    }
    if (previousLocked == null || skipUnlockReset) {
        return null
    }
    return android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
}

