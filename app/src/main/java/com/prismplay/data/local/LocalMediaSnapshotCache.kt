package com.prismplay.data.local

import android.content.Context
import com.prismplay.data.model.MediaItemModel
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal data class CachedLocalMediaSnapshot(
    val videos: List<MediaItemModel>,
    val audio: List<MediaItemModel>
)

/**
 * Lightweight disk cache for the most recent MediaStore video & audio scan so cold launches
 * restore known local media in milliseconds without flashing empty-state placeholders.
 */
internal object LocalMediaSnapshotCache {
    private const val CACHE_FILE_NAME = "prism_local_media_cache.json"
    private const val MAX_CACHED_VIDEOS = 250
    private const val MAX_CACHED_AUDIO = 250

    fun read(context: Context): CachedLocalMediaSnapshot? {
        val file = File(context.cacheDir, CACHE_FILE_NAME)
        if (!file.exists()) return null
        return runCatching {
            val raw = file.readText()
            if (raw.isBlank()) return@runCatching null
            val root = JSONObject(raw)
            val videos = decodeList(root.optJSONArray("videos"), defaultAudio = false)
            val audio = decodeList(root.optJSONArray("audio"), defaultAudio = true)
            if (videos.isEmpty() && audio.isEmpty()) null else CachedLocalMediaSnapshot(videos, audio)
        }.getOrNull()
    }

    fun write(context: Context, videos: List<MediaItemModel>, audio: List<MediaItemModel>) {
        val file = File(context.cacheDir, CACHE_FILE_NAME)
        runCatching {
            val root = JSONObject().apply {
                put("videos", encodeList(videos.take(MAX_CACHED_VIDEOS)))
                put("audio", encodeList(audio.take(MAX_CACHED_AUDIO)))
            }
            file.writeText(root.toString())
        }
    }

    fun clear(context: Context) {
        runCatching {
            File(context.cacheDir, CACHE_FILE_NAME).delete()
        }
    }

    private fun encodeList(items: List<MediaItemModel>): JSONArray {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("uri", item.uri)
                    put("title", item.title)
                    put("durationMs", item.durationMs)
                    put("sizeBytes", item.sizeBytes)
                    put("resolution", item.resolution ?: "")
                    put("folderName", item.folderName ?: "")
                    put("isAudio", item.isAudio)
                    put("format", item.format)
                    put("dateAddedSec", item.dateAddedSec)
                    put("albumId", item.albumId)
                }
            )
        }
        return array
    }

    private fun decodeList(array: JSONArray?, defaultAudio: Boolean): List<MediaItemModel> {
        if (array == null || array.length() == 0) return emptyList()
        val result = ArrayList<MediaItemModel>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val uri = obj.optString("uri").takeIf { it.isNotBlank() } ?: continue
            val title = obj.optString("title").takeIf { it.isNotBlank() } ?: continue
            result.add(
                MediaItemModel(
                    uri = uri,
                    title = title,
                    durationMs = obj.optLong("durationMs", 0L),
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    resolution = obj.optString("resolution").takeIf { it.isNotBlank() },
                    folderName = obj.optString("folderName").takeIf { it.isNotBlank() },
                    isStream = false,
                    isAudio = obj.optBoolean("isAudio", defaultAudio),
                    format = obj.optString("format", if (defaultAudio) "AUDIO" else "MP4"),
                    dateAddedSec = obj.optLong("dateAddedSec", 0L),
                    albumId = obj.optLong("albumId", 0L)
                )
            )
        }
        return result
    }
}
