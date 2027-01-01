package com.prismplay.iptv

import android.content.Context
import com.prismplay.data.model.IptvChannelEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Snapshot of a dead/unresponsive IPTV channel moved into recoverable quarantine
 * instead of being permanently deleted during stream verification.
 */
data class QuarantinedIptvChannel(
    val originalChannelId: Long,
    val playlistId: Long,
    val playlistName: String,
    val channelKey: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val groupTitle: String = "Uncategorized",
    val tvgId: String? = null,
    val tvgName: String? = null,
    val country: String? = null,
    val language: String? = null,
    val vlcUserAgent: String? = null,
    val vlcReferer: String? = null,
    val vlcOrigin: String? = null,
    val drmLicenseType: String? = null,
    val drmLicenseKey: String? = null,
    val orderIndex: Int = 0,
    val reason: String = "Unresponsive stream",
    val status: IptvStreamHealthStatus = IptvStreamHealthStatus.UNREACHABLE,
    val quarantinedAtMs: Long = System.currentTimeMillis()
) {
    /** Key uniquely identifying a quarantined stream within its playlist. */
    val quarantineKey: String
        get() = "$playlistId|${streamUrl.trim().lowercase(Locale.US)}"

    fun toChannelEntity(): IptvChannelEntity = IptvChannelEntity(
        id = 0L,
        playlistId = playlistId,
        channelKey = channelKey,
        name = name,
        streamUrl = streamUrl,
        logoUrl = logoUrl,
        groupTitle = groupTitle,
        tvgId = tvgId,
        tvgName = tvgName,
        country = country,
        language = language,
        vlcUserAgent = vlcUserAgent,
        vlcReferer = vlcReferer,
        vlcOrigin = vlcOrigin,
        drmLicenseType = drmLicenseType,
        drmLicenseKey = drmLicenseKey,
        orderIndex = orderIndex
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("originalChannelId", originalChannelId)
        put("playlistId", playlistId)
        put("playlistName", playlistName)
        put("channelKey", channelKey)
        put("name", name)
        put("streamUrl", streamUrl)
        putOpt("logoUrl", logoUrl)
        put("groupTitle", groupTitle)
        putOpt("tvgId", tvgId)
        putOpt("tvgName", tvgName)
        putOpt("country", country)
        putOpt("language", language)
        putOpt("vlcUserAgent", vlcUserAgent)
        putOpt("vlcReferer", vlcReferer)
        putOpt("vlcOrigin", vlcOrigin)
        putOpt("drmLicenseType", drmLicenseType)
        putOpt("drmLicenseKey", drmLicenseKey)
        put("orderIndex", orderIndex)
        put("reason", reason)
        put("status", status.name)
        put("quarantinedAtMs", quarantinedAtMs)
    }

    companion object {
        fun fromChannel(
            channel: IptvChannelEntity,
            playlistName: String,
            reason: String,
            status: IptvStreamHealthStatus,
            quarantinedAtMs: Long = System.currentTimeMillis()
        ): QuarantinedIptvChannel = QuarantinedIptvChannel(
            originalChannelId = channel.id,
            playlistId = channel.playlistId,
            playlistName = playlistName,
            channelKey = channel.channelKey,
            name = channel.name,
            streamUrl = channel.streamUrl,
            logoUrl = channel.logoUrl,
            groupTitle = channel.groupTitle,
            tvgId = channel.tvgId,
            tvgName = channel.tvgName,
            country = channel.country,
            language = channel.language,
            vlcUserAgent = channel.vlcUserAgent,
            vlcReferer = channel.vlcReferer,
            vlcOrigin = channel.vlcOrigin,
            drmLicenseType = channel.drmLicenseType,
            drmLicenseKey = channel.drmLicenseKey,
            orderIndex = channel.orderIndex,
            reason = reason,
            status = status,
            quarantinedAtMs = quarantinedAtMs
        )

        fun fromJson(obj: JSONObject): QuarantinedIptvChannel? {
            val streamUrl = obj.optString("streamUrl", "").trim()
            if (streamUrl.isEmpty()) return null
            val statusRaw = obj.optString("status", IptvStreamHealthStatus.UNREACHABLE.name)
            val status = try {
                IptvStreamHealthStatus.valueOf(statusRaw)
            } catch (_: IllegalArgumentException) {
                IptvStreamHealthStatus.UNREACHABLE
            }
            return QuarantinedIptvChannel(
                originalChannelId = obj.optLong("originalChannelId", 0L),
                playlistId = obj.optLong("playlistId", 0L),
                playlistName = obj.optString("playlistName", "Playlist"),
                channelKey = obj.optString("channelKey", ""),
                name = obj.optString("name", "Channel"),
                streamUrl = streamUrl,
                logoUrl = obj.optNullableString("logoUrl"),
                groupTitle = obj.optString("groupTitle", "Uncategorized"),
                tvgId = obj.optNullableString("tvgId"),
                tvgName = obj.optNullableString("tvgName"),
                country = obj.optNullableString("country"),
                language = obj.optNullableString("language"),
                vlcUserAgent = obj.optNullableString("vlcUserAgent"),
                vlcReferer = obj.optNullableString("vlcReferer"),
                vlcOrigin = obj.optNullableString("vlcOrigin"),
                drmLicenseType = obj.optNullableString("drmLicenseType"),
                drmLicenseKey = obj.optNullableString("drmLicenseKey"),
                orderIndex = obj.optInt("orderIndex", 0),
                reason = obj.optString("reason", "Unresponsive stream"),
                status = status,
                quarantinedAtMs = obj.optLong("quarantinedAtMs", 0L)
            )
        }

        private fun JSONObject.optNullableString(key: String): String? {
            if (!has(key) || isNull(key)) return null
            return optString(key).takeIf { it.isNotEmpty() }
        }
    }
}

/**
 * Persists quarantined dead IPTV streams in a dedicated JSON file under app filesDir
 * so no destructive Room schema migration is required and records survive app restarts.
 */
class IptvQuarantineStore(
    private val storageFile: File? = null
) {
    constructor(context: Context) : this(
        storageFile = runCatching { File(context.filesDir, FILE_NAME) }.getOrNull()
    )

    companion object {
        const val FILE_NAME = "iptv_quarantine.json"
        private const val MAX_QUARANTINE_ITEMS = 1_500
    }

    private val lock = Any()
    private val _items = MutableStateFlow(loadFromDisk())
    val quarantinedChannels: StateFlow<List<QuarantinedIptvChannel>> = _items.asStateFlow()

    fun snapshot(): List<QuarantinedIptvChannel> = _items.value

    fun quarantine(records: List<QuarantinedIptvChannel>) {
        if (records.isEmpty()) return
        synchronized(lock) {
            val merged = LinkedHashMap<String, QuarantinedIptvChannel>()
            // Newly quarantined entries go first so recent scans surface at the top.
            for (record in records) {
                merged[record.quarantineKey] = record
            }
            for (existing in _items.value) {
                if (existing.quarantineKey !in merged) {
                    merged[existing.quarantineKey] = existing
                }
            }
            val bounded = merged.values.take(MAX_QUARANTINE_ITEMS)
            _items.value = bounded
            persistToDisk(bounded)
        }
    }

    fun removeByKeys(keys: Set<String>) {
        if (keys.isEmpty()) return
        synchronized(lock) {
            val updated = _items.value.filterNot { it.quarantineKey in keys }
            _items.value = updated
            persistToDisk(updated)
        }
    }

    fun clearAll() {
        synchronized(lock) {
            _items.value = emptyList()
            persistToDisk(emptyList())
        }
    }

    private fun loadFromDisk(): List<QuarantinedIptvChannel> {
        val file = storageFile ?: return emptyList()
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = file.readText()
            if (raw.isBlank()) return emptyList()
            val array = JSONArray(raw)
            val list = ArrayList<QuarantinedIptvChannel>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                QuarantinedIptvChannel.fromJson(obj)?.let(list::add)
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun persistToDisk(items: List<QuarantinedIptvChannel>) {
        val file = storageFile ?: return
        runCatching {
            val parent = file.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            if (items.isEmpty()) {
                if (file.exists()) file.delete()
                return
            }
            val array = JSONArray()
            for (item in items) {
                array.put(item.toJson())
            }
            val tmpFile = File(file.parentFile, "${file.name}.tmp")
            tmpFile.writeText(array.toString())
            if (!tmpFile.renameTo(file)) {
                file.writeText(array.toString())
                tmpFile.delete()
            }
        }
    }
}
