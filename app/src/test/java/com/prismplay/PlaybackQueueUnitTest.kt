package com.prismplay

import com.prismplay.data.model.MediaItemModel
import com.prismplay.player.PlaybackQueueLogic
import com.prismplay.player.PreviousButtonAction
import com.prismplay.player.QueueSourceType
import com.prismplay.player.RepeatOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQueueUnitTest {

    private fun sampleQueue() = listOf(
        MediaItemModel("file:///storage/emulated/0/Movies/v1.mp4", "Video 1", durationMs = 12_000L, isStream = false),
        MediaItemModel("file:///storage/emulated/0/Movies/v2.mp4", "Video 2", durationMs = 24_000L, isStream = false),
        MediaItemModel("file:///storage/emulated/0/Movies/v3.mp4", "Video 3", durationMs = 36_000L, isStream = false)
    )

    @Test
    fun previousButtonFollowsThreeSecondRuleAndEdgeStates() {
        val noPrevState = PlaybackQueueLogic.createQueueState(sampleQueue(), 0, QueueSourceType.LOCAL_LIBRARY)
        val hasPrevState = PlaybackQueueLogic.createQueueState(sampleQueue(), 1, QueueSourceType.LOCAL_LIBRARY)

        assertEquals(PreviousButtonAction.DISABLED, PlaybackQueueLogic.resolvePreviousAction(noPrevState, 0L))
        assertEquals(PreviousButtonAction.DISABLED, PlaybackQueueLogic.resolvePreviousAction(noPrevState, 5_000L))
        assertEquals(PreviousButtonAction.NAVIGATE_PREVIOUS, PlaybackQueueLogic.resolvePreviousAction(hasPrevState, 2_999L))
        assertEquals(PreviousButtonAction.RESTART_CURRENT, PlaybackQueueLogic.resolvePreviousAction(hasPrevState, 3_001L))

        val iptvPrevState = PlaybackQueueLogic.createQueueState(sampleQueue(), 1, QueueSourceType.IPTV, "Live Channels")
        assertEquals(PreviousButtonAction.NAVIGATE_PREVIOUS, PlaybackQueueLogic.resolvePreviousAction(iptvPrevState, 15_000L))

        assertTrue(com.prismplay.player.PlayerUiState(isStream = true, queueSourceType = QueueSourceType.ONLINE_STREAM).isStandaloneStreamOnly)
        assertTrue(com.prismplay.player.PlayerUiState(isStream = true, queueSourceType = QueueSourceType.SINGLE).isStandaloneStreamOnly)
        assertFalse(com.prismplay.player.PlayerUiState(isStream = true, queueSourceType = QueueSourceType.IPTV).isStandaloneStreamOnly)
        assertFalse(com.prismplay.player.PlayerUiState(isStream = false, queueSourceType = QueueSourceType.LOCAL_LIBRARY).isStandaloneStreamOnly)
    }

    @Test
    fun queueStateExposesSourceIsolationAndDisabledEdges() {
        val items = sampleQueue()
        val first = PlaybackQueueLogic.createQueueState(items, 0, QueueSourceType.PLAYLIST, "Weekend")
        assertFalse(first.hasPrevious)
        assertTrue(first.hasNext)
        assertEquals("Video 2", first.nextItem?.title)
        assertEquals(2, first.upcomingItems.size)
        assertEquals("1 / 3", first.positionLabel)
        assertEquals("Weekend", first.sourceLabel)
        assertFalse(first.isLiveChannelQueue)

        val last = PlaybackQueueLogic.createQueueState(items, 2, QueueSourceType.FOLDER, "Downloads")
        assertTrue(last.hasPrevious)
        assertFalse(last.hasNext)
        assertNull(last.nextItem)
        assertTrue(last.upcomingItems.isEmpty())

        val iptv = PlaybackQueueLogic.createQueueState(items, 1, QueueSourceType.IPTV, "Live Channels")
        assertTrue(iptv.isLiveChannelQueue)
    }

    @Test
    fun queueMutationsKeepCurrentItemConsistent() {
        val items = sampleQueue() + MediaItemModel("file:///storage/emulated/0/Movies/v4.mp4", "Video 4", isStream = false)
        val initial = PlaybackQueueLogic.createQueueState(items, 1, QueueSourceType.PLAYLIST, "Mix")

        val reordered = PlaybackQueueLogic.reorderUpcomingItem(initial, fromUpcomingIndex = 0, toUpcomingIndex = 1)
        assertEquals(listOf("Video 1", "Video 2", "Video 4", "Video 3"), reordered.items.map { it.title })

        val afterRemoveBefore = PlaybackQueueLogic.removeItemAt(reordered, absoluteIndex = 0)
        assertEquals(0, afterRemoveBefore.currentIndex)
        assertEquals(listOf("Video 2", "Video 4", "Video 3"), afterRemoveBefore.items.map { it.title })

        val cleared = PlaybackQueueLogic.clearUpcoming(afterRemoveBefore)
        assertEquals(listOf("Video 2"), cleared.items.map { it.title })

        val (appended, addedCount) = PlaybackQueueLogic.appendItems(
            cleared,
            listOf(
                MediaItemModel("file:///storage/emulated/0/Movies/v2.mp4", "Duplicate", isStream = false),
                MediaItemModel("file:///storage/emulated/0/Movies/v5.mp4", "Video 5", isStream = false)
            )
        )
        assertEquals(1, addedCount)
        assertEquals(listOf("Video 2", "Video 5"), appended.items.map { it.title })
    }

    @Test
    fun autoPlayNextBlocksPauseManualStopErrorLiveAndSettingOff() {
        val hasNextQueue = PlaybackQueueLogic.createQueueState(sampleQueue(), 0, QueueSourceType.LOCAL_LIBRARY)
        val lastQueue = PlaybackQueueLogic.createQueueState(sampleQueue(), 2, QueueSourceType.LOCAL_LIBRARY)
        val iptvQueue = PlaybackQueueLogic.createQueueState(sampleQueue(), 0, QueueSourceType.IPTV, "Live Channels")

        assertTrue(
            PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = hasNextQueue,
                autoPlayEnabled = true,
                repeatOption = RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = hasNextQueue,
                autoPlayEnabled = false,
                repeatOption = RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = hasNextQueue,
                autoPlayEnabled = true,
                repeatOption = RepeatOption.ONE,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = hasNextQueue,
                autoPlayEnabled = true,
                repeatOption = RepeatOption.OFF,
                isManualStop = true,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = hasNextQueue,
                autoPlayEnabled = true,
                repeatOption = RepeatOption.OFF,
                isManualStop = false,
                isPaused = true,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = hasNextQueue,
                autoPlayEnabled = true,
                repeatOption = RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = true,
                isLiveStream = false
            )
        )
        assertFalse(
            PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = hasNextQueue,
                autoPlayEnabled = true,
                repeatOption = RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = true
            )
        )
        assertFalse(
            PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = iptvQueue,
                autoPlayEnabled = true,
                repeatOption = RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = lastQueue,
                autoPlayEnabled = true,
                repeatOption = RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
        assertFalse(
            PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = hasNextQueue,
                autoPlayEnabled = true,
                repeatOption = RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = false,
                isStream = true
            )
        )
        val streamItemQueue = PlaybackQueueLogic.createQueueState(
            listOf(
                MediaItemModel("https://example.com/s1.m3u8", "Stream 1", isStream = true),
                MediaItemModel("https://example.com/s2.m3u8", "Stream 2", isStream = true)
            ),
            0,
            QueueSourceType.ONLINE_STREAM
        )
        assertFalse(
            PlaybackQueueLogic.shouldTriggerAutoPlayCountdown(
                queueState = streamItemQueue,
                autoPlayEnabled = true,
                repeatOption = RepeatOption.OFF,
                isManualStop = false,
                isPaused = false,
                hasError = false,
                isLiveStream = false
            )
        )
    }

    @Test
    fun staleUriPruningKeepsValidStreamsAndExistingFilesOnly() {
        val rawState = com.prismplay.player.PlaybackQueueState(
            items = listOf(
                MediaItemModel("file:///definitely_missing_prism_test_video.mp4", "Missing File"),
                MediaItemModel("https://example.com/stream.m3u8", "Live Stream", isStream = true),
                MediaItemModel("http://example.com/movie.mp4", "HTTP Movie", isStream = true),
                MediaItemModel("", "Empty")
            ),
            currentIndex = 2,
            sourceType = QueueSourceType.ONLINE_STREAM,
            sourceLabel = "Online Streams"
        )
        val (pruned, removedCount) = PlaybackQueueLogic.pruneInvalidItems(rawState) { uri ->
            uri.startsWith("http")
        }
        assertEquals(2, removedCount)
        assertEquals(2, pruned.items.size)
        assertEquals("Live Stream", pruned.items[0].title)
        assertEquals("HTTP Movie", pruned.items[1].title)
        assertEquals(1, pruned.currentIndex)
    }
}
