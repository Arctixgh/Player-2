package com.prismplay.iptv

import com.prismplay.data.model.IptvChannelEntity
import com.prismplay.data.model.IptvEpgProgramEntity
import com.prismplay.data.model.IptvFavoriteEntity
import com.prismplay.data.model.IptvRecentChannelEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class ChannelSwitchDirection {
    UP,
    DOWN,
    DIRECT
}

enum class ChannelBrowserTab(val label: String) {
    ALL("All Channels"),
    FAVORITES("Favorites"),
    RECENT("Recent")
}

data class IptvEpgLookupResult(
    val nowNext: IptvEpgNowNext = IptvEpgNowNext(current = null, next = null),
    val matchedKey: String? = null,
    val hasMappedPrograms: Boolean = false
)

/**
 * Snapshot of the active IPTV live-channel playback session inside the player.
 * Maintained by [IptvController] and cleared whenever non-IPTV media is played.
 */
data class IptvPlayerSessionState(
    val isActive: Boolean = false,
    val playlistId: Long = 0L,
    val playlistName: String = "",
    val channels: List<IptvChannelEntity> = emptyList(),
    val currentIndex: Int = -1,
    val currentChannel: IptvChannelEntity? = null,
    val isSwitching: Boolean = false,
    val switchingTargetName: String? = null,
    val switchingTargetNumber: Int? = null,
    val lastSwitchDirection: ChannelSwitchDirection? = null,
    val channelInfoToken: Long = 0L
) {
    val totalChannels: Int
        get() = channels.size

    val currentChannelNumber: Int
        get() = IptvZapperLogic.resolveChannelNumber(currentChannel, currentIndex)

    val hasNextChannel: Boolean
        get() = isActive && currentIndex in channels.indices && currentIndex < channels.lastIndex

    val hasPreviousChannel: Boolean
        get() = isActive && currentIndex in channels.indices && currentIndex > 0

    val nextChannel: IptvChannelEntity?
        get() = if (hasNextChannel) channels[currentIndex + 1] else null

    val previousChannel: IptvChannelEntity?
        get() = if (hasPreviousChannel) channels[currentIndex - 1] else null
}

/**
 * Pure, deterministic domain logic for in-player IPTV channel zapping,
 * cached EPG programme lookup, channel browser filtering, and gesture gating.
 */
object IptvZapperLogic {

    /**
     * Resolves the adjacent channel index for Channel Up / Channel Down navigation,
     * handling empty playlists, single-channel lists, and first/last boundaries safely.
     */
    fun resolveAdjacentIndex(
        currentIndex: Int,
        size: Int,
        direction: ChannelSwitchDirection,
        wrapAround: Boolean = false
    ): Int? {
        if (size <= 1 || currentIndex !in 0 until size) return null
        return when (direction) {
            ChannelSwitchDirection.UP -> {
                if (currentIndex < size - 1) currentIndex + 1
                else if (wrapAround) 0
                else null
            }
            ChannelSwitchDirection.DOWN -> {
                if (currentIndex > 0) currentIndex - 1
                else if (wrapAround) size - 1
                else null
            }
            ChannelSwitchDirection.DIRECT -> currentIndex
        }
    }

    /**
     * Resolves a human-friendly 1-based channel number, preferring the playlist orderIndex
     * when present so a channel keeps a consistent number across Favorites, Recent, and Category views.
     */
    fun resolveChannelNumber(
        channel: IptvChannelEntity?,
        indexInList: Int
    ): Int {
        val fromOrder = channel?.orderIndex?.takeIf { it >= 0 }?.plus(1)
        if (fromOrder != null) return fromOrder
        return (indexInList + 1).coerceAtLeast(1)
    }

    /**
     * Extracts 1-2 uppercase initials for channel logo placeholders when no logo URL is available.
     */
    fun resolveChannelMonogram(name: String): String {
        val parts = name.trim()
            .split(Regex("[\\s\\-_|:]+"))
            .filter { it.isNotBlank() }
        if (parts.isEmpty()) return "TV"
        return if (parts.size >= 2) {
            "${parts[0].first()}${parts[1].first()}".uppercase(Locale.US)
        } else {
            parts[0].take(2).uppercase(Locale.US)
        }
    }

    /**
     * Looks up cached XMLTV programmes for a channel without re-parsing XMLTV files.
     * Matches exact normalized tvg-id first, then falls back to normalized tvg-name and channel name.
     */
    fun findCachedProgramsForChannel(
        channel: IptvChannelEntity?,
        epgByTvgId: Map<String, List<IptvEpgProgramEntity>>
    ): Pair<String?, List<IptvEpgProgramEntity>> {
        if (channel == null || epgByTvgId.isEmpty()) return null to emptyList()
        val candidates = listOfNotNull(
            channel.tvgId?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() },
            channel.tvgName?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() },
            channel.name.trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }
        ).distinct()

        for (key in candidates) {
            val programs = epgByTvgId[key]
            if (!programs.isNullOrEmpty()) {
                return key to programs
            }
        }
        return null to emptyList()
    }

    /**
     * Resolves Now Playing and Up Next programmes for the given channel using cached EPG data
     * and the existing [IptvXmltvParser.resolveNowAndNext] implementation.
     */
    fun resolveEpgForChannel(
        channel: IptvChannelEntity?,
        epgByTvgId: Map<String, List<IptvEpgProgramEntity>>,
        nowMs: Long = System.currentTimeMillis()
    ): IptvEpgLookupResult {
        val (matchedKey, programs) = findCachedProgramsForChannel(channel, epgByTvgId)
        if (programs.isEmpty()) {
            return IptvEpgLookupResult(
                nowNext = IptvEpgNowNext(current = null, next = null),
                matchedKey = matchedKey,
                hasMappedPrograms = false
            )
        }
        val nowNext = IptvXmltvParser.resolveNowAndNext(programs, nowMs)
        return IptvEpgLookupResult(
            nowNext = nowNext,
            matchedKey = matchedKey,
            hasMappedPrograms = true
        )
    }

    /**
     * Computes clamped [0f, 1f] live progress for an individual EPG programme at [nowMs].
     */
    fun computeProgramProgress(program: IptvEpgProgramEntity, nowMs: Long = System.currentTimeMillis()): Float {
        val span = (program.endTimeMs - program.startTimeMs).coerceAtLeast(1L)
        return ((nowMs - program.startTimeMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * Returns current and upcoming programmes for a channel from cached EPG data.
     */
    fun resolveUpcomingSchedule(
        channel: IptvChannelEntity?,
        epgByTvgId: Map<String, List<IptvEpgProgramEntity>>,
        nowMs: Long = System.currentTimeMillis(),
        limit: Int = 6
    ): List<IptvEpgProgramEntity> {
        val (_, programs) = findCachedProgramsForChannel(channel, epgByTvgId)
        if (programs.isEmpty()) return emptyList()
        return programs
            .asSequence()
            .filter { it.endTimeMs > nowMs }
            .sortedBy { it.startTimeMs }
            .take(limit.coerceAtLeast(1))
            .toList()
    }

    /**
     * Formats an epoch timestamp in local (or specified) timezone using 12-hour broadcast style.
     */
    fun formatEpgTime(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.US
    ): String {
        if (epochMs <= 0L) return ""
        val formatter = SimpleDateFormat("h:mm a", locale).apply {
            this.timeZone = timeZone
        }
        return formatter.format(Date(epochMs))
    }

    fun formatEpgTimeRange(
        startMs: Long,
        endMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        locale: Locale = Locale.US
    ): String {
        val start = formatEpgTime(startMs, timeZone, locale)
        val end = formatEpgTime(endMs, timeZone, locale)
        return when {
            start.isNotEmpty() && end.isNotEmpty() -> "$start – $end"
            start.isNotEmpty() -> start
            else -> ""
        }
    }

    fun formatRemainingTime(endMs: Long, nowMs: Long): String {
        val remainingMs = (endMs - nowMs).coerceAtLeast(0L)
        val totalMinutes = remainingMs / 60_000L
        return when {
            remainingMs == 0L -> "Ending"
            totalMinutes < 1L -> "< 1m left"
            totalMinutes < 60L -> "${totalMinutes}m left"
            else -> {
                val hours = totalMinutes / 60L
                val mins = totalMinutes % 60L
                if (mins == 0L) "${hours}h left" else "${hours}h ${mins}m left"
            }
        }
    }

    /**
     * Filters and orders channels for the in-player Channel Browser Drawer across
     * All Channels, Favorites, Recently Watched, Categories/Groups, and Search.
     */
    fun filterBrowserChannels(
        allChannels: List<IptvChannelEntity>,
        favorites: List<IptvFavoriteEntity>,
        recentChannels: List<IptvRecentChannelEntity>,
        tab: ChannelBrowserTab,
        selectedCategory: String? = null,
        searchQuery: String = "",
        playlistIdFilter: Long? = null
    ): List<IptvChannelEntity> {
        val byStreamUrl = allChannels.associateBy { it.streamUrl }
        val byChannelKey = allChannels.associateBy { it.channelKey }

        val baseList: List<IptvChannelEntity> = when (tab) {
            ChannelBrowserTab.ALL -> {
                if (playlistIdFilter != null && playlistIdFilter > 0L) {
                    val scoped = allChannels.filter { it.playlistId == playlistIdFilter }
                    scoped.ifEmpty { allChannels }
                } else {
                    allChannels
                }
            }
            ChannelBrowserTab.FAVORITES -> {
                favorites
                    .sortedByDescending { it.addedAt }
                    .mapIndexed { idx, fav ->
                        byStreamUrl[fav.streamUrl]
                            ?: byChannelKey[fav.channelKey]
                            ?: IptvChannelEntity(
                                id = -1L - idx,
                                playlistId = fav.playlistId,
                                channelKey = fav.channelKey,
                                name = fav.name,
                                streamUrl = fav.streamUrl,
                                logoUrl = fav.logoUrl,
                                groupTitle = fav.groupTitle,
                                tvgId = fav.tvgId,
                                country = fav.country,
                                language = fav.language,
                                orderIndex = idx
                            )
                    }
            }
            ChannelBrowserTab.RECENT -> {
                recentChannels
                    .sortedByDescending { it.watchedAt }
                    .mapIndexed { idx, recent ->
                        byStreamUrl[recent.streamUrl]
                            ?: byChannelKey[recent.channelKey]
                            ?: IptvChannelEntity(
                                id = -10_000L - idx,
                                playlistId = recent.playlistId,
                                channelKey = recent.channelKey,
                                name = recent.name,
                                streamUrl = recent.streamUrl,
                                logoUrl = recent.logoUrl,
                                groupTitle = recent.groupTitle,
                                tvgId = recent.tvgId,
                                country = recent.country,
                                language = recent.language,
                                orderIndex = idx
                            )
                    }
            }
        }

        val normalizedCategory = selectedCategory?.trim()?.takeIf { it.isNotEmpty() }
        val normalizedQuery = searchQuery.trim().lowercase(Locale.US)

        return baseList.filterIndexed { idx, channel ->
            val matchesCategory = normalizedCategory == null ||
                channel.groupTitle.trim().equals(normalizedCategory, ignoreCase = true)
            if (!matchesCategory) return@filterIndexed false
            if (normalizedQuery.isEmpty()) return@filterIndexed true

            val channelNumberStr = resolveChannelNumber(channel, idx).toString()
            channel.name.lowercase(Locale.US).contains(normalizedQuery) ||
                channel.groupTitle.lowercase(Locale.US).contains(normalizedQuery) ||
                (channel.tvgName?.lowercase(Locale.US)?.contains(normalizedQuery) == true) ||
                channelNumberStr == normalizedQuery
        }
    }

    /**
     * Extracts distinct channel categories/groups with channel counts for filter chips.
     */
    fun extractBrowserCategories(channels: List<IptvChannelEntity>): List<Pair<String, Int>> {
        if (channels.isEmpty()) return emptyList()
        return channels
            .map { it.groupTitle.trim().ifEmpty { "General" } }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase(Locale.US) })
            .map { it.key to it.value }
    }

    /**
     * Strict gate ensuring vertical channel-swipe gestures NEVER trigger during local videos,
     * standalone online streams, screen lock, zoomed pan mode, or while any sheet/drawer is open.
     */
    fun shouldEnableChannelSwipe(
        isIptvLiveSession: Boolean,
        swipeEnabled: Boolean,
        isLocked: Boolean,
        anySheetOpen: Boolean,
        isZoomed: Boolean
    ): Boolean {
        return isIptvLiveSession && swipeEnabled && !isLocked && !anySheetOpen && !isZoomed
    }

    /**
     * Evaluates a vertical drag gesture in the center zone and resolves whether it should
     * trigger Channel Up (swipe up, negative dy) or Channel Down (swipe down, positive dy).
     */
    fun resolveChannelSwipeDirection(
        dx: Float,
        dy: Float,
        thresholdPx: Float
    ): ChannelSwitchDirection? {
        val safeThreshold = thresholdPx.coerceAtLeast(16f)
        if (abs(dy) < safeThreshold) return null
        if (abs(dy) < abs(dx) * 1.35f) return null
        return if (dy < 0f) ChannelSwitchDirection.UP else ChannelSwitchDirection.DOWN
    }
}
