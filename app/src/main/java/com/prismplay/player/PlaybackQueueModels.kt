package com.prismplay.player

import android.content.Context
import android.net.Uri
import com.prismplay.data.model.MediaItemModel
import com.prismplay.diagnostics.AppLogger
import com.prismplay.diagnostics.LogCategory
import com.prismplay.diagnostics.UriSanitizer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class QueueSourceType(
    val label: String,
    val isLiveChannelSource: Boolean = false
) {
    SINGLE("Single Video"),
    LOCAL_LIBRARY("Library"),
    FOLDER("Folder"),
    PLAYLIST("Playlist"),
    FAVORITES("Favorites"),
    ONLINE_STREAM("Online Streams"),
    IPTV("Live Channels", isLiveChannelSource = true),
    CUSTOM("Queue");

    companion object {
        fun fromName(raw: String?): QueueSourceType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SINGLE
    }
}

data class AutoPlayCountdownState(
    val nextItem: MediaItemModel,
    val nextIndex: Int,
    val remainingSeconds: Int,
    val totalSeconds: Int = PlaybackQueueLogic.AUTO_PLAY_COUNTDOWN_SECONDS
) {
    val progress: Float
        get() = if (totalSeconds > 0) {
            (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

data class PlaybackQueueState(
    val items: List<MediaItemModel> = emptyList(),
    val currentIndex: Int = -1,
    val sourceType: QueueSourceType = QueueSourceType.SINGLE,
    val sourceLabel: String = "",
    val autoPlayCountdown: AutoPlayCountdownState? = null
) {
    val currentItem: MediaItemModel?
        get() = items.getOrNull(currentIndex)

    val hasNext: Boolean
        get() = items.isNotEmpty() && currentIndex in items.indices && (currentIndex + 1) < items.size

    val hasPrevious: Boolean
        get() = items.isNotEmpty() && currentIndex in items.indices && (currentIndex - 1) >= 0

    val nextItem: MediaItemModel?
        get() = if (hasNext) items[currentIndex + 1] else null

    val previousItem: MediaItemModel?
        get() = if (hasPrevious) items[currentIndex - 1] else null

    val upcomingItems: List<MediaItemModel>
        get() = if (currentIndex in items.indices && (currentIndex + 1) < items.size) {
            items.subList(currentIndex + 1, items.size)
        } else {
            emptyList()
        }

    val isLiveChannelQueue: Boolean
        get() = sourceType.isLiveChannelSource

    val positionLabel: String
        get() = if (items.isNotEmpty() && currentIndex in items.indices) {
            "${currentIndex + 1} / ${items.size}"
        } else {
            ""
        }
}

enum class PreviousButtonAction {
    DISABLED,
    RESTART_CURRENT,
    NAVIGATE_PREVIOUS
}

object PlaybackQueueLogic {
    const val RESTART_THRESHOLD_MS = 3_000L
    const val AUTO_PLAY_COUNTDOWN_SECONDS = 10

    fun resolvePreviousAction(
        state: PlaybackQueueState,
        currentPositionMs: Long
    ): PreviousButtonAction {
        if (!state.hasPrevious) return PreviousButtonAction.DISABLED
        if (state.isLiveChannelQueue) return PreviousButtonAction.NAVIGATE_PREVIOUS
        return if (currentPositionMs > RESTART_THRESHOLD_MS) {
            PreviousButtonAction.RESTART_CURRENT
        } else {
            PreviousButtonAction.NAVIGATE_PREVIOUS
        }
    }

    fun createQueueState(
        items: List<MediaItemModel>,
        currentIndex: Int,
        sourceType: QueueSourceType,
        sourceLabel: String = ""
    ): PlaybackQueueState {
        val validEntries = items.mapIndexedNotNull { originalIdx, item ->
            if (item.uri.isBlank()) null else originalIdx to item
        }
        if (validEntries.isEmpty()) {
            return PlaybackQueueState(
                items = emptyList(),
                currentIndex = -1,
                sourceType = sourceType,
                sourceLabel = sourceLabel
            )
        }
        val mappedIndex = validEntries.indexOfFirst { it.first == currentIndex }
            .takeIf { it >= 0 }
            ?: 0
        return PlaybackQueueState(
            items = validEntries.map { it.second },
            currentIndex = mappedIndex,
            sourceType = sourceType,
            sourceLabel = sourceLabel,
            autoPlayCountdown = null
        )
    }

    fun reorderUpcomingItem(
        state: PlaybackQueueState,
        fromUpcomingIndex: Int,
        toUpcomingIndex: Int
    ): PlaybackQueueState {
        if (state.currentIndex !in state.items.indices) return state
        val upcomingStart = state.currentIndex + 1
        if (upcomingStart >= state.items.size) return state

        val upcoming = state.items.subList(upcomingStart, state.items.size).toMutableList()
        if (fromUpcomingIndex !in upcoming.indices || toUpcomingIndex !in upcoming.indices || fromUpcomingIndex == toUpcomingIndex) {
            return state
        }
        val moved = upcoming.removeAt(fromUpcomingIndex)
        upcoming.add(toUpcomingIndex, moved)

        val rebuilt = state.items.subList(0, upcomingStart) + upcoming
        val updatedCountdown = state.autoPlayCountdown?.let { countdown ->
            rebuilt.getOrNull(state.currentIndex + 1)?.let { newNext ->
                countdown.copy(nextItem = newNext, nextIndex = state.currentIndex + 1)
            }
        }
        return state.copy(items = rebuilt, autoPlayCountdown = updatedCountdown)
    }

    fun removeItemAt(
        state: PlaybackQueueState,
        absoluteIndex: Int
    ): PlaybackQueueState {
        if (absoluteIndex !in state.items.indices) return state
        // Keep the active item protected from removal in the Up Next queue drawer
        if (absoluteIndex == state.currentIndex) return state

        val mutable = state.items.toMutableList()
        mutable.removeAt(absoluteIndex)
        val nextCurrentIndex = when {
            mutable.isEmpty() -> -1
            absoluteIndex < state.currentIndex -> (state.currentIndex - 1).coerceAtLeast(0)
            else -> state.currentIndex.coerceIn(0, mutable.lastIndex)
        }
        val base = state.copy(items = mutable, currentIndex = nextCurrentIndex)
        val refreshedCountdown = state.autoPlayCountdown?.let { countdown ->
            base.nextItem?.let { next ->
                countdown.copy(nextItem = next, nextIndex = nextCurrentIndex + 1)
            }
        }
        return base.copy(autoPlayCountdown = refreshedCountdown)
    }

    fun clearUpcoming(state: PlaybackQueueState): PlaybackQueueState {
        if (state.currentIndex !in state.items.indices) {
            return state.copy(items = emptyList(), currentIndex = -1, autoPlayCountdown = null)
        }
        val keep = state.items.subList(0, state.currentIndex + 1).toList()
        return state.copy(items = keep, autoPlayCountdown = null)
    }

    fun shuffleUpcoming(
        state: PlaybackQueueState,
        random: kotlin.random.Random = kotlin.random.Random.Default
    ): PlaybackQueueState {
        if (state.currentIndex !in state.items.indices) return state
        val upcomingStart = state.currentIndex + 1
        if (upcomingStart >= state.items.size - 1) return state
        val prefix = state.items.subList(0, upcomingStart).toList()
        val upcoming = state.items.subList(upcomingStart, state.items.size).toMutableList()
        upcoming.shuffle(random)
        val rebuilt = prefix + upcoming
        val updatedCountdown = state.autoPlayCountdown?.let { countdown ->
            rebuilt.getOrNull(upcomingStart)?.let { newNext ->
                countdown.copy(nextItem = newNext, nextIndex = upcomingStart)
            }
        }
        return state.copy(items = rebuilt, autoPlayCountdown = updatedCountdown)
    }

    fun appendItems(
        state: PlaybackQueueState,
        newItems: List<MediaItemModel>,
        fallbackCurrentItem: MediaItemModel? = null
    ): Pair<PlaybackQueueState, Int> {
        val baseItems = state.items.toMutableList()
        var currentIndex = state.currentIndex
        if (baseItems.isEmpty() && fallbackCurrentItem != null && fallbackCurrentItem.uri.isNotBlank()) {
            baseItems.add(fallbackCurrentItem)
            currentIndex = 0
        }

        val existingUris = baseItems.mapTo(HashSet()) { it.uri }
        var added = 0
        for (candidate in newItems) {
            if (candidate.uri.isNotBlank() && existingUris.add(candidate.uri)) {
                baseItems.add(candidate)
                added++
            }
        }
        val nextSource = if (state.sourceType == QueueSourceType.SINGLE && baseItems.size > 1) {
            QueueSourceType.CUSTOM
        } else {
            state.sourceType
        }
        return state.copy(
            items = baseItems,
            currentIndex = currentIndex,
            sourceType = nextSource
        ) to added
    }

    fun shouldTriggerAutoPlayCountdown(
        queueState: PlaybackQueueState,
        autoPlayEnabled: Boolean,
        repeatOption: RepeatOption,
        isManualStop: Boolean,
        isPaused: Boolean,
        hasError: Boolean,
        isLiveStream: Boolean,
        isStream: Boolean = false
    ): Boolean {
        if (!autoPlayEnabled) return false
        if (repeatOption != RepeatOption.OFF) return false
        if (isManualStop || isPaused || hasError) return false
        if (isStream || isLiveStream || queueState.isLiveChannelQueue || queueState.currentItem?.isStream == true) return false
        return queueState.hasNext
    }

    fun pruneInvalidItems(
        state: PlaybackQueueState,
        isValidUri: (String) -> Boolean
    ): Pair<PlaybackQueueState, Int> {
        if (state.items.isEmpty()) return state to 0
        val kept = ArrayList<MediaItemModel>(state.items.size)
        var newCurrentIndex = -1
        var removedCount = 0

        state.items.forEachIndexed { idx, item ->
            val valid = item.uri.isNotBlank() && isValidUri(item.uri)
            if (valid) {
                if (idx == state.currentIndex) {
                    newCurrentIndex = kept.size
                }
                kept.add(item)
            } else {
                removedCount++
            }
        }

        if (kept.isEmpty()) {
            return PlaybackQueueState() to removedCount
        }
        if (newCurrentIndex < 0) {
            newCurrentIndex = state.currentIndex.coerceIn(0, kept.lastIndex)
        }
        return state.copy(
            items = kept,
            currentIndex = newCurrentIndex,
            autoPlayCountdown = null
        ) to removedCount
    }
}

class PlaybackQueuePersistence(context: Context) {
    private val appContext = context.applicationContext ?: context
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(state: PlaybackQueueState) {
        try {
            if (state.items.isEmpty() || state.currentIndex !in state.items.indices) {
                clear()
                return
            }
            val boundedItems = if (state.items.size > MAX_PERSISTED_ITEMS) {
                val half = MAX_PERSISTED_ITEMS / 2
                val start = (state.currentIndex - half).coerceIn(0, (state.items.size - MAX_PERSISTED_ITEMS).coerceAtLeast(0))
                val end = (start + MAX_PERSISTED_ITEMS).coerceAtMost(state.items.size)
                val adjustedIdx = state.currentIndex - start
                state.items.subList(start, end) to adjustedIdx
            } else {
                state.items to state.currentIndex
            }
            val itemsArray = JSONArray()
            boundedItems.first.forEach { item ->
                itemsArray.put(encodeMediaItem(item))
            }
            val root = JSONObject().apply {
                put(KEY_VERSION, 1)
                put(KEY_CURRENT_INDEX, boundedItems.second)
                put(KEY_SOURCE_TYPE, state.sourceType.name)
                put(KEY_SOURCE_LABEL, state.sourceLabel)
                put(KEY_ITEMS, itemsArray)
            }
            prefs.edit().putString(KEY_QUEUE_JSON, root.toString()).apply()
        } catch (t: Throwable) {
            AppLogger.warn(
                category = LogCategory.PLAYER,
                component = "QueuePersistence",
                message = "Failed to save playback queue",
                details = t.message.orEmpty()
            )
        }
    }

    fun restore(): PlaybackQueueState? {
        val raw = prefs.getString(KEY_QUEUE_JSON, null)?.takeIf { it.isNotBlank() } ?: return null
        return try {
            val root = JSONObject(raw)
            val savedIndex = root.optInt(KEY_CURRENT_INDEX, -1)
            val sourceType = QueueSourceType.fromName(root.optString(KEY_SOURCE_TYPE, ""))
            val sourceLabel = root.optString(KEY_SOURCE_LABEL, "")
            val itemsArr = root.optJSONArray(KEY_ITEMS) ?: return null
            val restored = ArrayList<MediaItemModel>(itemsArr.length())
            for (i in 0 until itemsArr.length()) {
                val obj = itemsArr.optJSONObject(i) ?: continue
                decodeMediaItem(obj)?.let { restored.add(it) }
            }
            if (restored.isEmpty()) {
                clear()
                return null
            }
            val safeIndex = savedIndex.coerceIn(0, restored.lastIndex)
            val rawState = PlaybackQueueState(
                items = restored,
                currentIndex = safeIndex,
                sourceType = sourceType,
                sourceLabel = sourceLabel
            )
            val (prunedState, removedCount) = PlaybackQueueLogic.pruneInvalidItems(rawState) { uri ->
                isUriLikelyValid(appContext, uri)
            }
            if (prunedState.sourceType == QueueSourceType.ONLINE_STREAM ||
                prunedState.sourceType == QueueSourceType.IPTV ||
                prunedState.currentItem?.isStream == true
            ) {
                clear()
                return null
            }
            if (removedCount > 0) {
                AppLogger.warn(
                    category = LogCategory.PLAYER,
                    component = "QueuePersistence",
                    message = "Removed $removedCount unavailable media item(s) while restoring queue"
                )
                save(prunedState)
            }
            prunedState.takeIf { it.items.isNotEmpty() && it.currentIndex in it.items.indices }
        } catch (t: Throwable) {
            AppLogger.warn(
                category = LogCategory.PLAYER,
                component = "QueuePersistence",
                message = "Failed to restore persisted queue; resetting stored state",
                details = t.message.orEmpty()
            )
            clear()
            null
        }
    }

    fun clear() {
        prefs.edit().remove(KEY_QUEUE_JSON).apply()
    }

    private fun encodeMediaItem(item: MediaItemModel): JSONObject = JSONObject().apply {
        put("uri", item.uri)
        put("title", item.title)
        put("durationMs", item.durationMs)
        put("sizeBytes", item.sizeBytes)
        item.resolution?.let { put("resolution", it) }
        item.folderName?.let { put("folderName", it) }
        put("isStream", item.isStream)
        put("isAudio", item.isAudio)
        put("format", item.format)
        put("dateAddedSec", item.dateAddedSec)
        put("albumId", item.albumId)
        if (item.headers.isNotEmpty()) {
            val hdrObj = JSONObject()
            item.headers.forEach { (k, v) -> hdrObj.put(k, v) }
            put("headers", hdrObj)
        }
        item.drmLicenseType?.let { put("drmLicenseType", it) }
        item.drmLicenseKey?.let { put("drmLicenseKey", it) }
    }

    private fun decodeMediaItem(obj: JSONObject): MediaItemModel? {
        val uri = obj.optString("uri", "").trim()
        if (uri.isEmpty()) return null
        val hdrObj = obj.optJSONObject("headers")
        val headers = if (hdrObj != null) {
            buildMap {
                val keys = hdrObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val valStr = hdrObj.optString(key, "")
                    if (valStr.isNotEmpty()) put(key, valStr)
                }
            }
        } else emptyMap()
        return MediaItemModel(
            uri = uri,
            title = obj.optString("title", "Media").ifBlank { "Media" },
            durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
            sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
            resolution = obj.optString("resolution", "").takeIf { it.isNotBlank() },
            folderName = obj.optString("folderName", "").takeIf { it.isNotBlank() },
            isStream = obj.optBoolean("isStream", false),
            isAudio = obj.optBoolean("isAudio", false),
            format = obj.optString("format", "MP4").ifBlank { "MP4" },
            dateAddedSec = obj.optLong("dateAddedSec", 0L),
            albumId = obj.optLong("albumId", 0L),
            headers = headers,
            drmLicenseType = obj.optString("drmLicenseType", "").takeIf { it.isNotBlank() },
            drmLicenseKey = obj.optString("drmLicenseKey", "").takeIf { it.isNotBlank() }
        )
    }

    companion object {
        private const val PREFS_NAME = "prismplay_queue_state"
        private const val KEY_QUEUE_JSON = "active_queue_json"
        private const val KEY_VERSION = "version"
        private const val KEY_CURRENT_INDEX = "currentIndex"
        private const val KEY_SOURCE_TYPE = "sourceType"
        private const val KEY_SOURCE_LABEL = "sourceLabel"
        private const val KEY_ITEMS = "items"
        private const val MAX_PERSISTED_ITEMS = 400

        fun isUriLikelyValid(context: Context, uriString: String): Boolean {
            val trimmed = uriString.trim()
            if (trimmed.isEmpty()) return false
            val parsed = try {
                Uri.parse(trimmed)
            } catch (_: Throwable) {
                return false
            }
            val scheme = parsed.scheme?.lowercase().orEmpty()
            return when (scheme) {
                "http", "https", "rtsp", "rtsps", "rtmp", "udp", "rtp" -> !parsed.host.isNullOrBlank()
                "file" -> {
                    val path = parsed.path ?: return false
                    File(path).exists()
                }
                "content" -> {
                    try {
                        context.contentResolver.openAssetFileDescriptor(parsed, "r")?.use { true } ?: false
                    } catch (_: Throwable) {
                        // Some providers disallow direct open without full URI read; verify type or fail cleanly
                        try {
                            context.contentResolver.getType(parsed) != null
                        } catch (_: Throwable) {
                            AppLogger.debug(
                                category = LogCategory.PLAYER,
                                component = "QueuePersistence",
                                message = "Content URI inaccessible during queue validation",
                                details = UriSanitizer.sanitizeUrl(trimmed)
                            )
                            false
                        }
                    }
                }
                else -> File(trimmed).exists()
            }
        }
    }
}
