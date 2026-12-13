package com.example.cast

import android.content.Context
import android.net.wifi.WifiManager
import com.example.diagnostics.AppLogger
import com.example.diagnostics.LogCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SsdpParsedMessage(
    val isResponse: Boolean,
    val isNotify: Boolean,
    val location: String?,
    val stOrNt: String?,
    val nts: String?,
    val usn: String?,
    val server: String?
)

data class DlnaPositionSnapshot(
    val positionMs: Long,
    val durationMs: Long
)

data class DlnaActionResult(
    val success: Boolean,
    val errorMessage: String? = null
)

class DlnaSsdpAndAvTransportClient(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4_000, TimeUnit.MILLISECONDS)
        .readTimeout(4_500, TimeUnit.MILLISECONDS)
        .writeTimeout(4_000, TimeUnit.MILLISECONDS)
        .build()

    private val discoveredById = ConcurrentHashMap<String, CastDevice>()
    private val _devices = MutableStateFlow<List<CastDevice>>(emptyList())
    val devices: StateFlow<List<CastDevice>> = _devices.asStateFlow()

    @Volatile
    private var discoveryJob: Job? = null

    @Volatile
    private var activeMulticastLock: WifiManager.MulticastLock? = null

    @Volatile
    private var activeDatagramSocket: DatagramSocket? = null

    fun startDiscovery(preferredLocalAddress: Inet4Address? = null) {
        if (discoveryJob?.isActive == true) return
        AppLogger.info(
            category = LogCategory.CAST,
            component = "DlnaDiscovery",
            message = "Starting SSDP discovery for DLNA MediaRenderers"
        )
        discoveryJob = scope.launch(Dispatchers.IO) {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val lock = try {
                wifiManager?.createMulticastLock("PrismPlayDlnaDiscovery")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            } catch (_: Throwable) {
                null
            }
            activeMulticastLock = lock

            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    soTimeout = 1_000
                    if (preferredLocalAddress != null) {
                        bind(InetSocketAddress(preferredLocalAddress, 0))
                    } else {
                        bind(InetSocketAddress(0))
                    }
                }
                activeDatagramSocket = socket

                val groupAddr = InetAddress.getByName(SSDP_MULTICAST_HOST)
                val searchTargets = listOf(TARGET_MEDIA_RENDERER, TARGET_AV_TRANSPORT)
                var lastSearchSentMs = 0L

                while (isActive) {
                    val now = System.currentTimeMillis()
                    if (now - lastSearchSentMs >= 3_800L) {
                        lastSearchSentMs = now
                        searchTargets.forEach { st ->
                            val payload = buildMSearchRequest(st).toByteArray(StandardCharsets.UTF_8)
                            try {
                                socket.send(DatagramPacket(payload, payload.size, groupAddr, SSDP_PORT))
                            } catch (_: Throwable) {
                            }
                        }
                        pruneExpiredDevices(now)
                    }

                    val buffer = ByteArray(4096)
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(packet)
                        val raw = String(packet.data, 0, packet.length, StandardCharsets.UTF_8)
                        val parsed = parseSsdpMessage(raw)
                        handleSsdpMessage(parsed)
                    } catch (_: SocketTimeoutException) {
                        // Continue loop
                    } catch (_: Throwable) {
                        if (!isActive) break
                        delay(200L)
                    }
                }
            } catch (t: Throwable) {
                AppLogger.warn(
                    category = LogCategory.CAST,
                    component = "DlnaDiscovery",
                    message = "DLNA SSDP socket loop ended: ${t.message ?: t.javaClass.simpleName}"
                )
            } finally {
                try {
                    socket?.close()
                } catch (_: Throwable) {
                }
                activeDatagramSocket = null
                try {
                    if (lock?.isHeld == true) lock.release()
                } catch (_: Throwable) {
                }
                activeMulticastLock = null
            }
        }
    }

    fun stopDiscovery() {
        val job = discoveryJob
        discoveryJob = null
        job?.cancel()
        try {
            activeDatagramSocket?.close()
        } catch (_: Throwable) {
        }
        activeDatagramSocket = null
        try {
            activeMulticastLock?.let { if (it.isHeld) it.release() }
        } catch (_: Throwable) {
        }
        activeMulticastLock = null
        AppLogger.info(
            category = LogCategory.CAST,
            component = "DlnaDiscovery",
            message = "Stopped DLNA SSDP discovery and released multicast lock"
        )
    }

    fun clearDevices() {
        discoveredById.clear()
        _devices.value = emptyList()
    }

    private fun handleSsdpMessage(msg: SsdpParsedMessage) {
        val nts = msg.nts?.lowercase(Locale.US)
        if (nts == "ssdp:byebye") {
            val udn = extractUdnFromUsn(msg.usn)
            if (udn != null && discoveredById.remove(udn) != null) {
                publishDevices()
                AppLogger.info(
                    category = LogCategory.CAST,
                    component = "DlnaDiscovery",
                    message = "DLNA renderer left network (byebye)"
                )
            }
            return
        }

        val st = msg.stOrNt.orEmpty()
        if (!st.contains("MediaRenderer", ignoreCase = true) &&
            !st.contains("AVTransport", ignoreCase = true)
        ) {
            return
        }

        val location = msg.location?.trim()?.takeIf {
            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
        } ?: return

        val keyHint = extractUdnFromUsn(msg.usn) ?: location
        val existing = discoveredById[keyHint]
        if (existing != null && System.currentTimeMillis() - existing.lastSeenMs < 8_000L) {
            discoveredById[keyHint] = existing.copy(lastSeenMs = System.currentTimeMillis())
            return
        }

        scope.launch(Dispatchers.IO) {
            val endpoints = fetchAndParseDeviceDescription(location) ?: return@launch
            val id = endpoints.udn.ifBlank { location }
            val host = try {
                URI(location).host.orEmpty()
            } catch (_: Throwable) {
                ""
            }
            val device = CastDevice(
                id = id,
                name = endpoints.friendlyName.ifBlank { "DLNA TV ($host)" },
                protocol = CastProtocol.DLNA,
                modelName = endpoints.modelName,
                manufacturer = endpoints.manufacturer,
                hostAddress = host,
                isConnected = false,
                supportsVolume = !endpoints.renderingControlUrl.isNullOrBlank(),
                lastSeenMs = System.currentTimeMillis(),
                dlnaEndpoints = endpoints
            )
            discoveredById[id] = device
            publishDevices()
        }
    }

    private fun pruneExpiredDevices(nowMs: Long) {
        var removed = false
        discoveredById.entries.removeIf { (_, device) ->
            val expired = (nowMs - device.lastSeenMs) > 25_000L
            if (expired) removed = true
            expired
        }
        if (removed) publishDevices()
    }

    private fun publishDevices() {
        _devices.value = discoveredById.values.sortedBy { it.name.lowercase(Locale.US) }
    }

    private fun fetchAndParseDeviceDescription(locationUrl: String): DlnaDeviceEndpoints? {
        return try {
            val req = Request.Builder().url(locationUrl).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string()?.take(512 * 1024) ?: return null
                parseUpnpDeviceDescriptionXml(locationUrl, body)
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun setAvTransportUriAndPlay(
        endpoints: DlnaDeviceEndpoints,
        mediaUrl: String,
        title: String,
        protocolInfo: String,
        startPositionMs: Long = 0L
    ): DlnaActionResult = withContext(Dispatchers.IO) {
        val didl = buildDidlLiteMetadata(
            title = title,
            mediaUrl = mediaUrl,
            protocolInfo = protocolInfo
        )
        val setBody = buildSoapBody(
            serviceType = TARGET_AV_TRANSPORT,
            action = "SetAVTransportURI",
            innerXml = "<InstanceID>0</InstanceID>" +
                "<CurrentURI>${escapeXml(mediaUrl)}</CurrentURI>" +
                "<CurrentURIMetaData>${escapeXml(didl)}</CurrentURIMetaData>"
        )
        val setRes = executeSoapAction(endpoints.avTransportControlUrl, TARGET_AV_TRANSPORT, "SetAVTransportURI", setBody)
        if (!setRes.first) {
            return@withContext DlnaActionResult(false, setRes.third ?: "TV rejected SetAVTransportURI")
        }

        val playRes = play(endpoints)
        if (!playRes.success) return@withContext playRes

        if (startPositionMs >= 2_000L) {
            seek(endpoints, startPositionMs)
        }
        DlnaActionResult(true)
    }

    suspend fun play(endpoints: DlnaDeviceEndpoints): DlnaActionResult = withContext(Dispatchers.IO) {
        val body = buildSoapBody(
            serviceType = TARGET_AV_TRANSPORT,
            action = "Play",
            innerXml = "<InstanceID>0</InstanceID><Speed>1</Speed>"
        )
        val res = executeSoapAction(endpoints.avTransportControlUrl, TARGET_AV_TRANSPORT, "Play", body)
        DlnaActionResult(res.first, res.third)
    }

    suspend fun pause(endpoints: DlnaDeviceEndpoints): DlnaActionResult = withContext(Dispatchers.IO) {
        val body = buildSoapBody(
            serviceType = TARGET_AV_TRANSPORT,
            action = "Pause",
            innerXml = "<InstanceID>0</InstanceID>"
        )
        val res = executeSoapAction(endpoints.avTransportControlUrl, TARGET_AV_TRANSPORT, "Pause", body)
        DlnaActionResult(res.first, res.third)
    }

    suspend fun stop(endpoints: DlnaDeviceEndpoints): DlnaActionResult = withContext(Dispatchers.IO) {
        val body = buildSoapBody(
            serviceType = TARGET_AV_TRANSPORT,
            action = "Stop",
            innerXml = "<InstanceID>0</InstanceID>"
        )
        val res = executeSoapAction(endpoints.avTransportControlUrl, TARGET_AV_TRANSPORT, "Stop", body)
        DlnaActionResult(res.first, res.third)
    }

    suspend fun seek(endpoints: DlnaDeviceEndpoints, positionMs: Long): DlnaActionResult = withContext(Dispatchers.IO) {
        val target = formatUpnpDuration(positionMs)
        val body = buildSoapBody(
            serviceType = TARGET_AV_TRANSPORT,
            action = "Seek",
            innerXml = "<InstanceID>0</InstanceID><Unit>REL_TIME</Unit><Target>$target</Target>"
        )
        val res = executeSoapAction(endpoints.avTransportControlUrl, TARGET_AV_TRANSPORT, "Seek", body)
        DlnaActionResult(res.first, res.third)
    }

    suspend fun getTransportState(endpoints: DlnaDeviceEndpoints): String? = withContext(Dispatchers.IO) {
        val body = buildSoapBody(
            serviceType = TARGET_AV_TRANSPORT,
            action = "GetTransportInfo",
            innerXml = "<InstanceID>0</InstanceID>"
        )
        val res = executeSoapAction(endpoints.avTransportControlUrl, TARGET_AV_TRANSPORT, "GetTransportInfo", body)
        if (!res.first || res.second.isNullOrBlank()) null
        else parseTransportStateResponseXml(res.second!!)
    }

    suspend fun getPositionInfo(endpoints: DlnaDeviceEndpoints): DlnaPositionSnapshot? = withContext(Dispatchers.IO) {
        val body = buildSoapBody(
            serviceType = TARGET_AV_TRANSPORT,
            action = "GetPositionInfo",
            innerXml = "<InstanceID>0</InstanceID>"
        )
        val res = executeSoapAction(endpoints.avTransportControlUrl, TARGET_AV_TRANSPORT, "GetPositionInfo", body)
        if (!res.first || res.second.isNullOrBlank()) null
        else parsePositionInfoResponseXml(res.second!!)
    }

    suspend fun setVolumePercent(endpoints: DlnaDeviceEndpoints, percent: Float): DlnaActionResult =
        withContext(Dispatchers.IO) {
            val url = endpoints.renderingControlUrl
                ?: return@withContext DlnaActionResult(false, "TV does not expose DLNA RenderingControl volume")
            val volInt = (percent.coerceIn(0f, 1f) * 100f).toInt().coerceIn(0, 100)
            val body = buildSoapBody(
                serviceType = TARGET_RENDERING_CONTROL,
                action = "SetVolume",
                innerXml = "<InstanceID>0</InstanceID><Channel>Master</Channel><DesiredVolume>$volInt</DesiredVolume>"
            )
            val res = executeSoapAction(url, TARGET_RENDERING_CONTROL, "SetVolume", body)
            DlnaActionResult(res.first, res.third)
        }

    private fun executeSoapAction(
        controlUrl: String,
        serviceType: String,
        action: String,
        soapEnvelope: String
    ): Triple<Boolean, String?, String?> {
        return try {
            val req = Request.Builder()
                .url(controlUrl)
                .header("SOAPACTION", "\"$serviceType#$action\"")
                .post(soapEnvelope.toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val respBody = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    Triple(true, respBody, null)
                } else {
                    val fault = parseUpnpSoapFaultXml(respBody)
                    val msg = fault ?: "DLNA $action failed (HTTP ${resp.code})"
                    Triple(false, respBody, msg)
                }
            }
        } catch (t: Throwable) {
            Triple(false, null, "TV connection error during $action: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    companion object {
        const val SSDP_MULTICAST_HOST = "239.255.255.250"
        const val SSDP_PORT = 1900
        const val TARGET_MEDIA_RENDERER = "urn:schemas-upnp-org:device:MediaRenderer:1"
        const val TARGET_AV_TRANSPORT = "urn:schemas-upnp-org:service:AVTransport:1"
        const val TARGET_RENDERING_CONTROL = "urn:schemas-upnp-org:service:RenderingControl:1"

        fun buildMSearchRequest(searchTarget: String): String =
            "M-SEARCH * HTTP/1.1\r\n" +
                "HOST: $SSDP_MULTICAST_HOST:$SSDP_PORT\r\n" +
                "MAN: \"ssdp:discover\"\r\n" +
                "MX: 3\r\n" +
                "ST: $searchTarget\r\n" +
                "USER-AGENT: Android/14 UPnP/1.1 PrismPlay/1.0\r\n\r\n"

        fun parseSsdpMessage(raw: String): SsdpParsedMessage {
            val lines = raw.split("\r\n", "\n")
            val firstLine = lines.firstOrNull()?.trim().orEmpty()
            val isResponse = firstLine.startsWith("HTTP/1.", ignoreCase = true)
            val isNotify = firstLine.startsWith("NOTIFY", ignoreCase = true)
            val headers = HashMap<String, String>()
            for (i in 1 until lines.size) {
                val line = lines[i]
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase(Locale.US)] =
                        line.substring(colon + 1).trim()
                }
            }
            return SsdpParsedMessage(
                isResponse = isResponse,
                isNotify = isNotify,
                location = headers["location"],
                stOrNt = headers["st"] ?: headers["nt"],
                nts = headers["nts"],
                usn = headers["usn"],
                server = headers["server"]
            )
        }

        fun extractUdnFromUsn(usn: String?): String? {
            if (usn.isNullOrBlank()) return null
            val trimmed = usn.trim()
            return if (trimmed.contains("::")) trimmed.substringBefore("::").trim() else trimmed
        }

        fun parseUpnpDeviceDescriptionXml(locationUrl: String, xml: String): DlnaDeviceEndpoints? {
            return try {
                val factory = XmlPullParserFactory.newInstance().apply {
                    isNamespaceAware = false
                }
                val parser = factory.newPullParser().apply {
                    setInput(StringReader(xml))
                }

                var urlBase: String? = null
                var friendlyName = ""
                var manufacturer = ""
                var modelName = ""
                var udn = ""

                var inService = false
                var currentServiceType = ""
                var currentControlUrl = ""

                var avTransportControlUrl: String? = null
                var renderingControlUrl: String? = null

                var currentTag = ""
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            currentTag = parser.name.substringAfter(':').lowercase(Locale.US)
                            if (currentTag == "service") {
                                inService = true
                                currentServiceType = ""
                                currentControlUrl = ""
                            }
                        }
                        XmlPullParser.TEXT -> {
                            val text = parser.text?.trim().orEmpty()
                            if (text.isNotEmpty()) {
                                if (inService) {
                                    when (currentTag) {
                                        "servicetype" -> currentServiceType = text
                                        "controlurl" -> currentControlUrl = text
                                    }
                                } else {
                                    when (currentTag) {
                                        "urlbase" -> if (urlBase == null) urlBase = text
                                        "friendlyname" -> if (friendlyName.isEmpty()) friendlyName = text
                                        "manufacturer" -> if (manufacturer.isEmpty()) manufacturer = text
                                        "modelname" -> if (modelName.isEmpty()) modelName = text
                                        "udn" -> if (udn.isEmpty()) udn = text
                                    }
                                }
                            }
                        }
                        XmlPullParser.END_TAG -> {
                            val tag = parser.name.substringAfter(':').lowercase(Locale.US)
                            if (tag == "service" && inService) {
                                if (currentServiceType.contains("AVTransport", ignoreCase = true) &&
                                    currentControlUrl.isNotBlank() &&
                                    avTransportControlUrl == null
                                ) {
                                    avTransportControlUrl = resolveUrl(urlBase ?: locationUrl, currentControlUrl)
                                } else if (currentServiceType.contains("RenderingControl", ignoreCase = true) &&
                                    currentControlUrl.isNotBlank() &&
                                    renderingControlUrl == null
                                ) {
                                    renderingControlUrl = resolveUrl(urlBase ?: locationUrl, currentControlUrl)
                                }
                                inService = false
                            }
                            currentTag = ""
                        }
                    }
                    event = parser.next()
                }

                val resolvedTransport = avTransportControlUrl ?: return null
                DlnaDeviceEndpoints(
                    udn = udn.ifBlank { locationUrl },
                    locationUrl = locationUrl,
                    avTransportControlUrl = resolvedTransport,
                    renderingControlUrl = renderingControlUrl,
                    friendlyName = friendlyName.ifBlank { modelName.ifBlank { "DLNA TV" } },
                    manufacturer = manufacturer,
                    modelName = modelName
                )
            } catch (_: Throwable) {
                null
            }
        }

        fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String {
            val target = relativeOrAbsolute.trim()
            if (target.startsWith("http://", ignoreCase = true) ||
                target.startsWith("https://", ignoreCase = true)
            ) {
                return target
            }
            return try {
                URI(baseUrl).resolve(if (target.startsWith("/")) target else "/$target").toString()
            } catch (_: Throwable) {
                target
            }
        }

        fun buildDidlLiteMetadata(
            title: String,
            mediaUrl: String,
            protocolInfo: String
        ): String {
            val safeTitle = escapeXml(title.ifBlank { "PrismPlay Media" })
            val safeUrl = escapeXml(mediaUrl)
            val safeProto = escapeXml(protocolInfo)
            val itemClass = if (protocolInfo.contains("audio/", ignoreCase = true)) {
                "object.item.audioItem.musicTrack"
            } else {
                "object.item.videoItem.movie"
            }
            return "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" " +
                "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
                "xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
                "<item id=\"0\" parentID=\"-1\" restricted=\"1\">" +
                "<dc:title>$safeTitle</dc:title>" +
                "<upnp:class>$itemClass</upnp:class>" +
                "<res protocolInfo=\"$safeProto\">$safeUrl</res>" +
                "</item></DIDL-Lite>"
        }

        fun buildSoapBody(serviceType: String, action: String, innerXml: String): String =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
                "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
                "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
                "<s:Body><u:$action xmlns:u=\"$serviceType\">$innerXml</u:$action></s:Body>" +
                "</s:Envelope>"

        fun parsePositionInfoResponseXml(xml: String): DlnaPositionSnapshot? {
            return try {
                val relTime = extractXmlTagValue(xml, "RelTime")
                val duration = extractXmlTagValue(xml, "TrackDuration")
                if (relTime == null && duration == null) return null
                DlnaPositionSnapshot(
                    positionMs = parseUpnpDurationToMs(relTime),
                    durationMs = parseUpnpDurationToMs(duration)
                )
            } catch (_: Throwable) {
                null
            }
        }

        fun parseTransportStateResponseXml(xml: String): String? =
            extractXmlTagValue(xml, "CurrentTransportState")?.uppercase(Locale.US)

        fun parseUpnpSoapFaultXml(xml: String): String? {
            if (xml.isBlank()) return null
            val desc = extractXmlTagValue(xml, "errorDescription")
                ?: extractXmlTagValue(xml, "faultstring")
            val code = extractXmlTagValue(xml, "errorCode")
            return when {
                !desc.isNullOrBlank() && !code.isNullOrBlank() -> "TV Error $code: $desc"
                !desc.isNullOrBlank() -> "TV Error: $desc"
                else -> null
            }
        }

        fun parseUpnpDurationToMs(raw: String?): Long {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty() || clean.equals("NOT_IMPLEMENTED", ignoreCase = true)) return 0L
            val parts = clean.split(':')
            if (parts.size != 3) return 0L
            val hours = parts[0].toLongOrNull() ?: return 0L
            val minutes = parts[1].toLongOrNull() ?: return 0L
            val secStr = parts[2]
            val secWhole = secStr.substringBefore('.').toLongOrNull() ?: return 0L
            val millis = if (secStr.contains('.')) {
                secStr.substringAfter('.').take(3).padEnd(3, '0').toLongOrNull() ?: 0L
            } else {
                0L
            }
            return ((hours * 3600L + minutes * 60L + secWhole) * 1000L + millis).coerceAtLeast(0L)
        }

        fun formatUpnpDuration(ms: Long): String {
            val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        }

        fun escapeXml(raw: String): String {
            val sb = StringBuilder(raw.length + 16)
            raw.forEach { ch ->
                when (ch) {
                    '&' -> sb.append("&amp;")
                    '<' -> sb.append("&lt;")
                    '>' -> sb.append("&gt;")
                    '"' -> sb.append("&quot;")
                    '\'' -> sb.append("&apos;")
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun extractXmlTagValue(xml: String, targetTagName: String): String? {
            return try {
                val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
                val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }
                var activeTag = ""
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            activeTag = parser.name.substringAfter(':')
                        }
                        XmlPullParser.TEXT -> {
                            if (activeTag.equals(targetTagName, ignoreCase = true)) {
                                val text = parser.text?.trim()
                                if (!text.isNullOrEmpty()) return text
                            }
                        }
                        XmlPullParser.END_TAG -> activeTag = ""
                    }
                    event = parser.next()
                }
                null
            } catch (_: Throwable) {
                null
            }
        }
    }
}
