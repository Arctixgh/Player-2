package com.prismplay

import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import com.prismplay.player.ApexPlayerManager
import com.prismplay.player.PlayerUiState
import com.prismplay.player.RepeatOption
import com.prismplay.player.SLEEP_TIMER_EXPIRED_DIM
import com.prismplay.player.SLEEP_TIMER_MAX_FADE_DIM
import com.prismplay.player.SleepTimerMode
import com.prismplay.player.computeSleepTimerDimFactor
import com.prismplay.player.formatSleepTimerPillLabel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SleepTimerLifecycleRobolectricTest {

    private lateinit var manager: ApexPlayerManager
    private var fakeElapsedMs: Long = 10_000L
    private var expirationCallbacks: Int = 0

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        manager = ApexPlayerManager(context)
        fakeElapsedMs = 10_000L
        expirationCallbacks = 0
        manager.elapsedRealtimeMsProvider = { fakeElapsedMs }
        manager.onSleepTimerExpired = { expirationCallbacks++ }
    }

    @After
    fun tearDown() {
        manager.release()
    }

    @Test
    fun `countdown timer starts tracks monotonic deadline fades brightness and expires exactly once`() {
        manager.setSleepTimer(15)
        var s = manager.uiState.value
        assertEquals(SleepTimerMode.COUNTDOWN, s.sleepTimerMode)
        assertEquals(900L, s.sleepTimerRemainingSec)
        assertEquals(900L, s.sleepTimerTotalSec)
        assertEquals(0f, s.sleepTimerDimFactor, 0.001f)
        assertFalse(s.sleepTimerExpired)

        // Advance past 14m45s (15s left -> gradual fade should be ~50% of max fade dim)
        fakeElapsedMs += (900L - 15L) * 1000L
        manager.syncSleepTimerFromClock()
        s = manager.uiState.value
        assertEquals(15L, s.sleepTimerRemainingSec)
        assertEquals(SLEEP_TIMER_MAX_FADE_DIM * 0.5f, s.sleepTimerDimFactor, 0.05f)

        // Advance past deadline -> expires once, dims, fires callback once
        fakeElapsedMs += 20_000L
        manager.syncSleepTimerFromClock()
        s = manager.uiState.value
        assertEquals(SleepTimerMode.OFF, s.sleepTimerMode)
        assertNull(s.sleepTimerRemainingSec)
        assertTrue(s.sleepTimerExpired)
        assertEquals(SLEEP_TIMER_EXPIRED_DIM, s.sleepTimerDimFactor, 0.001f)
        assertEquals(1, expirationCallbacks)

        // Re-syncing / calling expiration again must NOT re-trigger
        manager.syncSleepTimerFromClock()
        manager.triggerSleepTimerExpirationForTest()
        assertEquals(1, expirationCallbacks)
    }

    @Test
    fun `cancel immediately clears countdown dimming and restores repeat mode`() {
        manager.playMedia(
            uriString = "file:///storage/emulated/0/Movies/movie.mp4",
            title = "Movie",
            autoPlay = false
        )
        manager.setRepeatOption(RepeatOption.ONE)
        manager.setSleepTimer(1)
        fakeElapsedMs += 50_000L
        manager.syncSleepTimerFromClock()
        assertTrue(manager.uiState.value.sleepTimerDimFactor > 0f)

        manager.cancelSleepTimer()
        val s = manager.uiState.value
        assertEquals(SleepTimerMode.OFF, s.sleepTimerMode)
        assertNull(s.sleepTimerRemainingSec)
        assertEquals(0L, s.sleepTimerTotalSec)
        assertEquals(0f, s.sleepTimerDimFactor, 0.001f)
        assertFalse(s.sleepTimerExpired)
        assertEquals(Player.REPEAT_MODE_ONE, manager.player.repeatMode)
    }

    @Test
    fun `replacing running timer resets deadline atomically with no stale expiry`() {
        manager.setSleepTimer(15)
        fakeElapsedMs += 800_000L
        manager.syncSleepTimerFromClock()
        assertEquals(100L, manager.uiState.value.sleepTimerRemainingSec)

        // Replace with 30m
        manager.setSleepTimer(30)
        assertEquals(1800L, manager.uiState.value.sleepTimerRemainingSec)
        assertEquals(1800L, manager.uiState.value.sleepTimerTotalSec)
        assertEquals(0f, manager.uiState.value.sleepTimerDimFactor, 0.001f)

        // Advancing 200s must NOT expire the replaced timer
        fakeElapsedMs += 200_000L
        manager.syncSleepTimerFromClock()
        assertEquals(1600L, manager.uiState.value.sleepTimerRemainingSec)
        assertEquals(0, expirationCallbacks)
    }

    @Test
    fun `pause and resume freeze monotonic countdown and restore dimming on resume`() {
        manager.setSleepTimer(1)
        fakeElapsedMs += 45_000L
        manager.syncSleepTimerFromClock()
        assertEquals(15L, manager.uiState.value.sleepTimerRemainingSec)
        assertTrue(manager.uiState.value.sleepTimerDimFactor > 0f)

        manager.pauseSleepTimer()
        assertTrue(manager.uiState.value.sleepTimerIsPaused)
        assertEquals(0f, manager.uiState.value.sleepTimerDimFactor, 0.001f)

        // Time passes while paused -> must NOT expire or decrement
        fakeElapsedMs += 120_000L
        manager.syncSleepTimerFromClock()
        assertEquals(15L, manager.uiState.value.sleepTimerRemainingSec)
        assertEquals(0, expirationCallbacks)

        manager.resumeSleepTimer()
        assertFalse(manager.uiState.value.sleepTimerIsPaused)
        assertEquals(15L, manager.uiState.value.sleepTimerRemainingSec)
        assertTrue(manager.uiState.value.sleepTimerDimFactor > 0f)
    }

    @Test
    fun `foreground catch-up expires overdue timer and manual play clears dim state`() {
        manager.setSleepTimer(15)
        // Simulate background/Doze sleep exceeding 15m
        fakeElapsedMs += 20L * 60L * 1000L
        manager.onAppForegrounded()

        assertTrue(manager.uiState.value.sleepTimerExpired)
        assertEquals(SLEEP_TIMER_EXPIRED_DIM, manager.uiState.value.sleepTimerDimFactor, 0.001f)
        assertEquals(1, expirationCallbacks)

        // User manually presses play -> clears expired & dim state
        manager.play()
        assertFalse(manager.uiState.value.sleepTimerExpired)
        assertEquals(0f, manager.uiState.value.sleepTimerDimFactor, 0.001f)
    }

    @Test
    fun `countdown continues across track changes while End of Track cancels cleanly`() {
        manager.playMedia(
            uriString = "file:///storage/emulated/0/Music/track1.mp3",
            title = "Track 1",
            autoPlay = false
        )
        manager.setSleepTimer(15)
        manager.playMedia(
            uriString = "file:///storage/emulated/0/Music/track2.mp3",
            title = "Track 2",
            autoPlay = false
        )
        assertEquals(SleepTimerMode.COUNTDOWN, manager.uiState.value.sleepTimerMode)
        assertEquals(900L, manager.uiState.value.sleepTimerRemainingSec)

        // Arm End of Track on Track 2, then skip to Track 3 -> must cancel End of Track
        manager.setSleepTimerEndOfTrack()
        assertEquals(SleepTimerMode.END_OF_TRACK, manager.uiState.value.sleepTimerMode)
        assertEquals("file:///storage/emulated/0/Music/track2.mp3", manager.uiState.value.sleepTimerEndOfTrackUri)

        manager.playMedia(
            uriString = "file:///storage/emulated/0/Music/track3.mp3",
            title = "Track 3",
            autoPlay = false
        )
        assertEquals(SleepTimerMode.OFF, manager.uiState.value.sleepTimerMode)
        assertNull(manager.uiState.value.sleepTimerEndOfTrackUri)
        assertTrue(manager.uiState.value.nonFatalNotice.orEmpty().contains("End of Track"))
    }

    @Test
    fun `End of Track overrides Repeat One and Repeat All and restores repeat option on trigger`() {
        manager.playMedia(
            uriString = "file:///storage/emulated/0/Music/song.mp3",
            title = "Song",
            autoPlay = false
        )
        manager.setRepeatOption(RepeatOption.ONE)
        assertEquals(Player.REPEAT_MODE_ONE, manager.player.repeatMode)

        manager.setSleepTimerEndOfTrack()
        assertEquals(SleepTimerMode.END_OF_TRACK, manager.uiState.value.sleepTimerMode)
        assertEquals(RepeatOption.ONE, manager.uiState.value.repeatOption)
        // ExoPlayer repeat is temporarily suppressed so it cannot loop forever
        assertEquals(Player.REPEAT_MODE_OFF, manager.player.repeatMode)
        assertTrue(manager.player.pauseAtEndOfMediaItems)

        // Trigger expiration -> clears END_OF_TRACK and restores REPEAT_MODE_ONE
        manager.triggerSleepTimerExpirationForTest()
        assertEquals(SleepTimerMode.OFF, manager.uiState.value.sleepTimerMode)
        assertTrue(manager.uiState.value.sleepTimerExpired)
        assertEquals(Player.REPEAT_MODE_ONE, manager.player.repeatMode)
        assertFalse(manager.player.pauseAtEndOfMediaItems)
        assertEquals(1, expirationCallbacks)

        // Repeat All override & cancel restore
        manager.setRepeatOption(RepeatOption.ALL)
        manager.setSleepTimerEndOfTrack()
        assertEquals(Player.REPEAT_MODE_OFF, manager.player.repeatMode)
        manager.cancelSleepTimer()
        assertEquals(Player.REPEAT_MODE_ALL, manager.player.repeatMode)
        assertFalse(manager.player.pauseAtEndOfMediaItems)
    }

    @Test
    fun `stopPlaybackAndNotification resets all sleep timer fields cleanly`() {
        manager.playMedia(
            uriString = "file:///storage/emulated/0/Movies/film.mp4",
            title = "Film",
            autoPlay = false
        )
        manager.setSleepTimer(30)
        manager.pauseSleepTimer()
        manager.stopPlaybackAndNotification()

        val s = manager.uiState.value
        assertEquals(SleepTimerMode.OFF, s.sleepTimerMode)
        assertNull(s.sleepTimerRemainingSec)
        assertEquals(0L, s.sleepTimerTotalSec)
        assertFalse(s.sleepTimerIsPaused)
        assertEquals(0f, s.sleepTimerDimFactor, 0.001f)
        assertFalse(s.sleepTimerExpired)
    }

    @Test
    fun `End of Track is rejected cleanly for live streams`() {
        manager.playMedia(
            uriString = "rtsp://example.com/live/channel1",
            title = "Live News",
            autoPlay = false
        )
        manager.setSleepTimerEndOfTrack()
        assertEquals(SleepTimerMode.OFF, manager.uiState.value.sleepTimerMode)
        assertTrue(manager.uiState.value.nonFatalNotice.orEmpty().contains("live", ignoreCase = true))
    }

    @Test
    fun `dim factor curve and pill label formatter behave accurately`() {
        assertEquals(0f, computeSleepTimerDimFactor(60_000L), 0.001f)
        assertEquals(0f, computeSleepTimerDimFactor(30_000L), 0.001f)
        assertTrue(computeSleepTimerDimFactor(15_000L) in 0.30f..0.42f)
        assertEquals(SLEEP_TIMER_EXPIRED_DIM, computeSleepTimerDimFactor(0L), 0.001f)

        assertNull(formatSleepTimerPillLabel(PlayerUiState()))
        assertEquals(
            "End of Track",
            formatSleepTimerPillLabel(PlayerUiState(sleepTimerMode = SleepTimerMode.END_OF_TRACK))
        )
        assertEquals(
            "15:00",
            formatSleepTimerPillLabel(
                PlayerUiState(
                    sleepTimerMode = SleepTimerMode.COUNTDOWN,
                    sleepTimerRemainingSec = 900L
                )
            )
        )
        assertEquals(
            "15:00 • Paused",
            formatSleepTimerPillLabel(
                PlayerUiState(
                    sleepTimerMode = SleepTimerMode.COUNTDOWN,
                    sleepTimerRemainingSec = 900L,
                    sleepTimerIsPaused = true
                )
            )
        )
        assertEquals("Sleep Ended", formatSleepTimerPillLabel(PlayerUiState(sleepTimerExpired = true)))
    }
}
