package com.prismplay.iptv

import com.prismplay.data.model.IptvEpgProgramEntity
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

data class IptvEpgNowNext(
    val current: IptvEpgProgramEntity?,
    val next: IptvEpgProgramEntity?
) {
    fun progressFraction(nowMs: Long = System.currentTimeMillis()): Float {
        val cur = current ?: return 0f
        val span = (cur.endTimeMs - cur.startTimeMs).coerceAtLeast(1L)
        return ((nowMs - cur.startTimeMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }
}

/**
 * Memory-efficient, XXE-safe XMLTV EPG parser supporting both plain `.xml` and `.xml.gz` feeds.
 */
object IptvXmltvParser {

    private const val MAX_PROGRAMS_PER_PLAYLIST = 25_000

    fun parse(
        xmlContent: String,
        playlistId: Long,
        allowedTvgIds: Set<String>? = null,
        windowStartMs: Long = System.currentTimeMillis() - 3L * 60L * 60L * 1000L,
        windowEndMs: Long = System.currentTimeMillis() + 48L * 60L * 60L * 1000L
    ): List<IptvEpgProgramEntity> {
        return parse(
            inputStream = ByteArrayInputStream(xmlContent.toByteArray(StandardCharsets.UTF_8)),
            playlistId = playlistId,
            allowedTvgIds = allowedTvgIds,
            windowStartMs = windowStartMs,
            windowEndMs = windowEndMs
        )
    }

    fun parse(
        inputStream: InputStream,
        playlistId: Long,
        allowedTvgIds: Set<String>? = null,
        windowStartMs: Long = System.currentTimeMillis() - 3L * 60L * 60L * 1000L,
        windowEndMs: Long = System.currentTimeMillis() + 48L * 60L * 60L * 1000L
    ): List<IptvEpgProgramEntity> {
        val normalizedFilter = allowedTvgIds
            ?.map { it.trim().lowercase(Locale.US) }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }

        val unwrappedStream = unwrapPossibleGzip(inputStream)
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val parser = factory.newPullParser()
        parser.setInput(BufferedInputStream(unwrappedStream), "UTF-8")

        val programs = ArrayList<IptvEpgProgramEntity>(512)
        var insideProgramme = false
        var currentChannelId: String? = null
        var currentStartMs = 0L
        var currentEndMs = 0L
        var currentTitle: String? = null
        var currentDesc: String? = null
        var currentCategory: String? = null
        var activeSubTag: String? = null

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT && programs.size < MAX_PROGRAMS_PER_PLAYLIST) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name?.lowercase(Locale.US)
                    if (tag == "programme") {
                        val channelAttr = parser.getAttributeValue(null, "channel")?.trim().orEmpty()
                        val startAttr = parser.getAttributeValue(null, "start")
                        val stopAttr = parser.getAttributeValue(null, "stop")

                        val startMs = parseXmltvTimestamp(startAttr)
                        val stopMs = parseXmltvTimestamp(stopAttr)
                        val channelMatches = normalizedFilter == null ||
                            channelAttr.lowercase(Locale.US) in normalizedFilter

                        if (
                            channelAttr.isNotEmpty() &&
                            channelMatches &&
                            startMs != null &&
                            stopMs != null &&
                            stopMs > startMs &&
                            stopMs >= windowStartMs &&
                            startMs <= windowEndMs
                        ) {
                            insideProgramme = true
                            currentChannelId = channelAttr
                            currentStartMs = startMs
                            currentEndMs = stopMs
                            currentTitle = null
                            currentDesc = null
                            currentCategory = null
                            activeSubTag = null
                        } else {
                            insideProgramme = false
                        }
                    } else if (insideProgramme) {
                        activeSubTag = when (tag) {
                            "title", "desc", "category" -> tag
                            else -> null
                        }
                    }
                }

                XmlPullParser.TEXT -> {
                    if (insideProgramme && activeSubTag != null) {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            when (activeSubTag) {
                                "title" -> if (currentTitle == null) currentTitle = text
                                "desc" -> if (currentDesc == null) currentDesc = text
                                "category" -> if (currentCategory == null) currentCategory = text
                            }
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val tag = parser.name?.lowercase(Locale.US)
                    if (tag == "programme") {
                        val channelId = currentChannelId
                        val title = currentTitle
                        if (insideProgramme && !channelId.isNullOrBlank() && !title.isNullOrBlank()) {
                            programs.add(
                                IptvEpgProgramEntity(
                                    playlistId = playlistId,
                                    channelTvgId = channelId,
                                    title = title,
                                    description = currentDesc,
                                    category = currentCategory,
                                    startTimeMs = currentStartMs,
                                    endTimeMs = currentEndMs
                                )
                            )
                        }
                        insideProgramme = false
                        activeSubTag = null
                    } else if (tag == activeSubTag) {
                        activeSubTag = null
                    }
                }
            }
            eventType = parser.next()
        }

        return programs
    }

    /**
     * Parses XMLTV date/time strings such as:
     * - `20261208143000 +0000`
     * - `20261208143000 -0500`
     * - `20261208143000 +0530`
     * - `20261208143000Z`
     * - `20261208143000` (defaults to UTC)
     */
    internal fun parseXmltvTimestamp(raw: String?): Long? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length < 12) return null

        val digits = trimmed.takeWhile { it.isDigit() }
        if (digits.length < 12) return null

        val year = digits.substring(0, 4).toIntOrNull() ?: return null
        val month = digits.substring(4, 6).toIntOrNull()?.takeIf { it in 1..12 } ?: return null
        val day = digits.substring(6, 8).toIntOrNull()?.takeIf { it in 1..31 } ?: return null
        val hour = digits.substring(8, 10).toIntOrNull()?.takeIf { it in 0..23 } ?: return null
        val minute = digits.substring(10, 12).toIntOrNull()?.takeIf { it in 0..59 } ?: return null
        val second = if (digits.length >= 14) {
            digits.substring(12, 14).toIntOrNull()?.takeIf { it in 0..59 } ?: 0
        } else 0

        val tzPart = trimmed.substring(digits.length).trim()
        val offsetMillis = parseTimezoneOffsetMillis(tzPart)

        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, day, hour, minute, second)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis - offsetMillis
    }

    private fun parseTimezoneOffsetMillis(tz: String): Long {
        if (tz.isEmpty() || tz.equals("Z", ignoreCase = true) || tz.equals("UTC", ignoreCase = true)) {
            return 0L
        }
        val sign = when (tz[0]) {
            '+' -> 1L
            '-' -> -1L
            else -> return 0L
        }
        val clean = tz.substring(1).replace(":", "").takeWhile { it.isDigit() }
        val hours = clean.take(2).toIntOrNull() ?: return 0L
        val mins = if (clean.length >= 4) clean.substring(2, 4).toIntOrNull() ?: 0 else 0
        return sign * ((hours * 60L + mins) * 60L * 1000L)
    }

    private const val MAX_DECOMPRESSED_XML_BYTES = 80L * 1024L * 1024L

    private fun unwrapPossibleGzip(inputStream: InputStream): InputStream {
        val pushback = PushbackInputStream(inputStream, 2)
        val header = ByteArray(2)
        val read = pushback.read(header, 0, 2)
        if (read > 0) {
            pushback.unread(header, 0, read)
        }
        val isGzip = read == 2 && header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte()
        return if (isGzip) {
            val gzipStream = GZIPInputStream(pushback)
            object : java.io.FilterInputStream(gzipStream) {
                private var totalRead = 0L
                override fun read(): Int {
                    if (totalRead >= MAX_DECOMPRESSED_XML_BYTES) return -1
                    val b = super.read()
                    if (b != -1) totalRead++
                    return b
                }
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (totalRead >= MAX_DECOMPRESSED_XML_BYTES) return -1
                    val allowed = minOf(len.toLong(), MAX_DECOMPRESSED_XML_BYTES - totalRead).toInt()
                    val n = super.read(b, off, allowed)
                    if (n > 0) totalRead += n
                    return n
                }
            }
        } else {
            pushback
        }
    }

    fun resolveNowAndNext(
        programs: List<IptvEpgProgramEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): IptvEpgNowNext {
        var current: IptvEpgProgramEntity? = null
        var next: IptvEpgProgramEntity? = null
        for (p in programs) {
            if (p.startTimeMs <= nowMs && p.endTimeMs > nowMs) {
                current = p
            } else if (p.startTimeMs > nowMs) {
                if (next == null || p.startTimeMs < next.startTimeMs) {
                    next = p
                }
            }
        }
        return IptvEpgNowNext(current = current, next = next)
    }
}
