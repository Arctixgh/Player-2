package com.prismplay

import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import com.prismplay.iptv.ChannelBrowserTab
import com.prismplay.iptv.ChannelSwitchDirection
import com.prismplay.iptv.IptvPlayerSessionState
import com.prismplay.iptv.IptvXmltvParser
import com.prismplay.iptv.IptvZapperLogic
import com.prismplay.player.HudControlId
import com.prismplay.player.PlayerUiState
import com.prismplay.player.QueueSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

/**
 * Pure-JVM unit tests verifying PrismPlay's in-player IPTV Channel Zapper,
 * Live EPG lookup/rollover/timezone handling, Channel Browser filtering,
 * gesture gating, and HUD customization controls.
 */
class IptvZapperAndEpgUnitTest {

    private fun sampleChannel(
        id: Long,
        name: String,
        group: String = "Sports",
        orderIndex: Int = (id - 1).toInt(),
        tvgId: String? = "ch$id.epg",
        tvgName: String? = null,
        logoUrl: String? = "https://cdn.example.com/logo_$id.png",
        playlistId: Long = 1L
    ): IptvChannelEntity = IptvChannelEntity(
        id = id,
        playlistId = playlistId,
        channelKey = "key_$id",
        name = name,
        streamUrl = "https://stream.example.com/live/ch$id.m3u8",
        logoUrl = logoUrl,
        groupTitle = group,
        tvgId = tvgId,
        tvgName = tvgName,
        orderIndex = orderIndex
    )

    @Test
    fun `channel up and down navigation respects first and last channel boundaries`() {
        // Middle channel -> both UP and DOWN valid
        assertEquals(2, IptvZapperLogic.resolveAdjacentIndex(1, 3, ChannelSwitchDirection.UP))
        assertEquals(0, IptvZapperLogic.resolveAdjacentIndex(1, 3, ChannelSwitchDirection.DOWN))

        // First channel -> DOWN returns null (no wrap), UP advances to 1
        assertNull(IptvZapperLogic.resolveAdjacentIndex(0, 3, ChannelSwitchDirection.DOWN))
        assertEquals(1, IptvZapperLogic.resolveAdjacentIndex(0, 3, ChannelSwitchDirection.UP))

        // Last channel -> UP returns null (no wrap), DOWN returns 1
        assertNull(IptvZapperLogic.resolveAdjacentIndex(2, 3, ChannelSwitchDirection.UP))
        assertEquals(1, IptvZapperLogic.resolveAdjacentIndex(2, 3, ChannelSwitchDirection.DOWN))

        // Single-channel & empty playlists never crash or return invalid indices
        assertNull(IptvZapperLogic.resolveAdjacentIndex(0, 1, ChannelSwitchDirection.UP))
        assertNull(IptvZapperLogic.resolveAdjacentIndex(0, 1, ChannelSwitchDirection.DOWN))
        assertNull(IptvZapperLogic.resolveAdjacentIndex(0, 0, ChannelSwitchDirection.UP))
        assertNull(IptvZapperLogic.resolveAdjacentIndex(-1, 3, ChannelSwitchDirection.UP))
    }

    @Test
    fun `session state exposes accurate adjacent channel metadata and channel number`() {
        val ch1 = sampleChannel(1, "Star Sports 1", orderIndex = 100)
        val ch2 = sampleChannel(2, "BBC World News", group = "News", orderIndex = 101)
        val ch3 = sampleChannel(3, "Cinema HD", group = "Movies", orderIndex = 102)
        val channels = listOf(ch1, ch2, ch3)

        val atFirst = IptvPlayerSessionState(
            isActive = true,
            playlistId = 1L,
            playlistName = "Global TV",
            channels = channels,
            currentIndex = 0,
            currentChannel = ch1
        )
        assertEquals(101, atFirst.currentChannelNumber)
        assertFalse(atFirst.hasPreviousChannel)
        assertTrue(atFirst.hasNextChannel)
        assertNull(atFirst.previousChannel)
        assertEquals(ch2, atFirst.nextChannel)

        val atLast = atFirst.copy(currentIndex = 2, currentChannel = ch3)
        assertEquals(103, atLast.currentChannelNumber)
        assertTrue(atLast.hasPreviousChannel)
        assertFalse(atLast.hasNextChannel)
        assertEquals(ch2, atLast.previousChannel)
        assertNull(atLast.nextChannel)
    }

    @Test
    fun `missing channel logos produce deterministic monogram fallback`() {
        assertEquals("SS", IptvZapperLogic.resolveChannelMonogram("Star Sports"))
        assertEquals("BB", IptvZapperLogic.resolveChannelMonogram("BBC"))
        assertEquals("CN", IptvZapperLogic.resolveChannelMonogram("Cartoon-Network HD"))
        assertEquals("TV", IptvZapperLogic.resolveChannelMonogram("   "))
    }

    @Test
    fun `xmltv epg parser timestamps and lookup resolve now, next, progress, rollover, and timezones`() {
        val p1Start = IptvXmltvParser.parseXmltvTimestamp("20260501200000 +0000")!!
        val p1End = IptvXmltvParser.parseXmltvTimestamp("20260501210000 +0000")!!
        val p2Start = IptvXmltvParser.parseXmltvTimestamp("20260501210000 +0000")!!
        val p2End = IptvXmltvParser.parseXmltvTimestamp("20260501223000 +0000")!!
        // 17:30 -0500 == 22:30 UTC (verifies negative XMLTV timezone offset parsing)
        val p3Start = IptvXmltvParser.parseXmltvTimestamp("20260501173000 -0500")!!
        val p3End = IptvXmltvParser.parseXmltvTimestamp("20260501190000 -0500")!!
        assertEquals(p2End, p3Start)

        val entities = listOf(
            IptvEpgProgramEntity(
                playlistId = 1L,
                channelTvgId = "sports.1",
                title = "Champions League Live",
                description = "Semi-final first leg coverage",
                category = "Sports",
                startTimeMs = p1Start,
                endTimeMs = p1End
            ),
            IptvEpgProgramEntity(
                playlistId = 1L,
                channelTvgId = "sports.1",
                title = "Post-Match Analysis",
                description = "Expert tactical breakdown",
                category = null,
                startTimeMs = p2Start,
                endTimeMs = p2End
            ),
            IptvEpgProgramEntity(
                playlistId = 1L,
                channelTvgId = "sports.1",
                title = "Late Night Highlights",
                description = null,
                category = null,
                startTimeMs = p3Start,
                endTimeMs = p3End
            )
        )
        val cache = entities.groupBy { it.channelTvgId.trim().lowercase(Locale.US) }
        val channel = sampleChannel(1, "Star Sports", tvgId = "SPORTS.1")

        // Midpoint of first programme (20:30 UTC)
        val midFirstMs = entities[0].startTimeMs + 30L * 60_000L
        val midResult = IptvZapperLogic.resolveEpgForChannel(channel, cache, midFirstMs)
        assertTrue(midResult.hasMappedPrograms)
        assertEquals("Champions League Live", midResult.nowNext.current?.title)
        assertEquals("Semi-final first leg coverage", midResult.nowNext.current?.description)
        assertEquals("Post-Match Analysis", midResult.nowNext.next?.title)
        assertEquals(0.5f, IptvZapperLogic.computeProgramProgress(midResult.nowNext.current!!, midFirstMs), 0.01f)
        assertEquals(0.5f, midResult.nowNext.progressFraction(midFirstMs), 0.01f)
        assertEquals("30m left", IptvZapperLogic.formatRemainingTime(entities[0].endTimeMs, midFirstMs))

        // Programme rollover at 21:05 UTC -> second programme becomes Now, third (parsed with -0500 = 22:30 UTC) becomes Next!
        val afterRolloverMs = entities[1].startTimeMs + 5L * 60_000L
        val rolloverResult = IptvZapperLogic.resolveEpgForChannel(channel, cache, afterRolloverMs)
        assertEquals("Post-Match Analysis", rolloverResult.nowNext.current?.title)
        assertEquals("Late Night Highlights", rolloverResult.nowNext.next?.title)

        // Verify timezone-aware formatting in UTC vs IST (+05:30)
        val utcRange = IptvZapperLogic.formatEpgTimeRange(
            startMs = entities[0].startTimeMs,
            endMs = entities[0].endTimeMs,
            timeZone = TimeZone.getTimeZone("UTC"),
            locale = Locale.US
        )
        assertEquals("8:00 PM – 9:00 PM", utcRange)

        val istRange = IptvZapperLogic.formatEpgTimeRange(
            startMs = entities[0].startTimeMs,
            endMs = entities[0].endTimeMs,
            timeZone = TimeZone.getTimeZone("GMT+05:30"),
            locale = Locale.US
        )
        assertEquals("1:30 AM – 2:30 AM", istRange)
    }

    @Test
    fun `epg lookup falls back to tvgName and channel name and handles missing EPG gracefully`() {
        val nowMs = 1_777_000_000_000L
        val prog = IptvEpgProgramEntity(
            playlistId = 1L,
            channelTvgId = "bbc world news",
            title = "Global Headlines",
            description = null,
            category = "News",
            startTimeMs = nowMs - 600_000L,
            endTimeMs = nowMs + 1_200_000L
        )
        val cache = mapOf("bbc world news" to listOf(prog))

        val unmappedTvgIdChannel = sampleChannel(2, "BBC World News", tvgId = null, tvgName = "BBC World News")
        val fallbackResult = IptvZapperLogic.resolveEpgForChannel(unmappedTvgIdChannel, cache, nowMs)
        assertTrue(fallbackResult.hasMappedPrograms)
        assertEquals("Global Headlines", fallbackResult.nowNext.current?.title)

        val noEpgChannel = sampleChannel(99, "Unknown Local Feed", tvgId = "missing.id")
        val missingResult = IptvZapperLogic.resolveEpgForChannel(noEpgChannel, cache, nowMs)
        assertFalse(missingResult.hasMappedPrograms)
        assertNull(missingResult.nowNext.current)
        assertNull(missingResult.nowNext.next)
    }

    @Test
    fun `channel browser filters All, Favorites, Recent, categories, and search accurately`() {
        val ch1 = sampleChannel(1, "Star Sports 1", group = "Sports", orderIndex = 0)
        val ch2 = sampleChannel(2, "ESPN HD", group = "Sports", orderIndex = 1)
        val ch3 = sampleChannel(3, "CNN International", group = "News", orderIndex = 2)
        val ch4 = sampleChannel(4, "HBO Movies", group = "Movies", orderIndex = 3)
        val all = listOf(ch1, ch2, ch3, ch4)

        val favs = listOf(
            IptvFavoriteEntity(
                streamUrl = ch3.streamUrl,
                playlistId = 1L,
                channelKey = ch3.channelKey,
                name = ch3.name,
                logoUrl = ch3.logoUrl,
                groupTitle = ch3.groupTitle,
                tvgId = ch3.tvgId,
                addedAt = 200L
            ),
            IptvFavoriteEntity(
                streamUrl = ch1.streamUrl,
                playlistId = 1L,
                channelKey = ch1.channelKey,
                name = ch1.name,
                logoUrl = ch1.logoUrl,
                groupTitle = ch1.groupTitle,
                tvgId = ch1.tvgId,
                addedAt = 100L
            )
        )
        val recents = listOf(
            IptvRecentChannelEntity(
                streamUrl = ch4.streamUrl,
                playlistId = 1L,
                channelKey = ch4.channelKey,
                name = ch4.name,
                logoUrl = ch4.logoUrl,
                groupTitle = ch4.groupTitle,
                tvgId = ch4.tvgId,
                watchedAt = 500L
            )
        )

        // Category extraction counts
        val categories = IptvZapperLogic.extractBrowserCategories(all)
        assertEquals("Sports" to 2, categories.first())
        assertEquals(3, categories.size)

        // Filter by category
        val sportsOnly = IptvZapperLogic.filterBrowserChannels(all, favs, recents, ChannelBrowserTab.ALL, selectedCategory = "Sports")
        assertEquals(listOf(ch1, ch2), sportsOnly)

        // Favorites ordered most recently added first
        val favTab = IptvZapperLogic.filterBrowserChannels(all, favs, recents, ChannelBrowserTab.FAVORITES)
        assertEquals(listOf(ch3, ch1), favTab)

        // Recent tab
        val recentTab = IptvZapperLogic.filterBrowserChannels(all, favs, recents, ChannelBrowserTab.RECENT)
        assertEquals(listOf(ch4), recentTab)

        // Case-insensitive search by channel name and by channel number
        val searchByName = IptvZapperLogic.filterBrowserChannels(all, favs, recents, ChannelBrowserTab.ALL, searchQuery = "espn")
        assertEquals(listOf(ch2), searchByName)
        val searchByNum = IptvZapperLogic.filterBrowserChannels(all, favs, recents, ChannelBrowserTab.ALL, searchQuery = "3")
        assertEquals(listOf(ch3), searchByNum)
    }

    @Test
    fun `channel swipe gesture gating prevents conflicts with local videos, streams, lock, zoom, and sheets`() {
        // Active IPTV live session with swipe enabled and no conflicts -> allowed
        assertTrue(
            IptvZapperLogic.shouldEnableChannelSwipe(
                isIptvLiveSession = true,
                swipeEnabled = true,
                isLocked = false,
                anySheetOpen = false,
                isZoomed = false
            )
        )

        // Local video or online stream -> strictly blocked
        assertFalse(
            IptvZapperLogic.shouldEnableChannelSwipe(
                isIptvLiveSession = false,
                swipeEnabled = true,
                isLocked = false,
                anySheetOpen = false,
                isZoomed = false
            )
        )
        // Disabled in settings -> blocked
        assertFalse(IptvZapperLogic.shouldEnableChannelSwipe(true, false, false, false, false))
        // Screen locked -> blocked
        assertFalse(IptvZapperLogic.shouldEnableChannelSwipe(true, true, true, false, false))
        // Sheet or drawer open -> blocked
        assertFalse(IptvZapperLogic.shouldEnableChannelSwipe(true, true, false, true, false))
        // Video zoomed (pan active) -> blocked
        assertFalse(IptvZapperLogic.shouldEnableChannelSwipe(true, true, false, false, true))

        // Vertical swipe direction recognition rejects horizontal seeks & small jitters
        assertEquals(ChannelSwitchDirection.UP, IptvZapperLogic.resolveChannelSwipeDirection(dx = 10f, dy = -120f, thresholdPx = 80f))
        assertEquals(ChannelSwitchDirection.DOWN, IptvZapperLogic.resolveChannelSwipeDirection(dx = -15f, dy = 120f, thresholdPx = 80f))
        assertNull(IptvZapperLogic.resolveChannelSwipeDirection(dx = 150f, dy = -90f, thresholdPx = 80f)) // horizontal seek dominates
        assertNull(IptvZapperLogic.resolveChannelSwipeDirection(dx = 5f, dy = -40f, thresholdPx = 80f)) // below threshold
    }

    @Test
    fun `player ui state distinguishes IPTV live session from standalone stream and local video`() {
        val iptvState = PlayerUiState(
            uri = "https://iptv.example.com/live.m3u8",
            isStream = true,
            queueSourceType = QueueSourceType.IPTV
        )
        assertTrue(iptvState.isIptvLiveSession)
        assertFalse(iptvState.isStandaloneStreamOnly)

        val streamState = PlayerUiState(
            uri = "https://cdn.example.com/movie.m3u8",
            isStream = true,
            queueSourceType = QueueSourceType.ONLINE_STREAM
        )
        assertFalse(streamState.isIptvLiveSession)
        assertTrue(streamState.isStandaloneStreamOnly)

        val localState = PlayerUiState(
            uri = "content://media/external/video/media/42",
            isStream = false,
            queueSourceType = QueueSourceType.FOLDER
        )
        assertFalse(localState.isIptvLiveSession)
        assertFalse(localState.isStandaloneStreamOnly)
    }

    @Test
    fun `hud customization includes all five IPTV visibility controls by default`() {
        val iptvControls = listOf(
            HudControlId.IPTV_CHANNEL_UP,
            HudControlId.IPTV_CHANNEL_DOWN,
            HudControlId.IPTV_CHANNEL_BROWSER,
            HudControlId.IPTV_LIVE_EPG,
            HudControlId.IPTV_CHANNEL_INFO_OVERLAY
        )
        iptvControls.forEach { control ->
            assertNotNull(HudControlId.fromId(control.id))
            assertFalse(control.isDockControl)
            assertTrue(control.defaultVisible)
            assertTrue(control.isConfigurableHudItem)
            assertTrue(control.id in HudControlId.ALL_IDS)
        }
    }
}
