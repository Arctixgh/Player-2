package com.example

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.test.core.app.ApplicationProvider
import com.example.player.ApexPlayerManager
import com.example.player.MultiTrackHlsExtractorFactory
import com.example.player.MultiTrackTsHlsChunkExtractor
import com.example.player.PrismMediaSourceFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.EOFException

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiTrackHlsAudioRobolectricTest {

    @Test
    fun `prism media source factory routes hls urls and explicit m3u8 mime to hls media source`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dataSourceFactory = DefaultDataSource.Factory(context)
        val factory = PrismMediaSourceFactory(dataSourceFactory, DefaultExtractorsFactory())

        val hlsByExt = MediaItem.Builder()
            .setUri("http://192.168.1.16:8000/hls/-1003513249533/index.m3u8")
            .build()
        val hlsByMime = MediaItem.Builder()
            .setUri("http://192.168.1.16:8000/live/channel42")
            .setMimeType(MimeTypes.APPLICATION_M3U8)
            .build()
        val mp4Item = MediaItem.Builder()
            .setUri("https://cdn.example.com/video/sample.mp4")
            .build()

        assertTrue(PrismMediaSourceFactory.isHlsMediaItem(hlsByExt))
        assertTrue(PrismMediaSourceFactory.isHlsMediaItem(hlsByMime))
        assertFalse(PrismMediaSourceFactory.isHlsMediaItem(mp4Item))

        val createdHls = factory.createMediaSource(hlsByExt)
        assertTrue(createdHls is HlsMediaSource)
        assertFalse(factory.createMediaSource(mp4Item) is HlsMediaSource)
    }

    @Test
    fun `multi-track hls extractor exposes both eng and hin muxed aac streams unlike default hls factory`() {
        val tsBytes = buildDualAudioHevcTsStream()
        val uri = android.net.Uri.parse("http://192.168.1.16:8000/hls/-1003513249533/segment_000162.ts")
        val playlistFormat = Format.Builder()
            .setSampleMimeType(MimeTypes.VIDEO_H265)
            .setCodecs("hvc1.2.4.L120.90,mp4a.40.2")
            .build()

        // Control check: stock Media3 DefaultHlsExtractorFactory (MODE_HLS) collapses both AAC PIDs
        val stockFactory = DefaultHlsExtractorFactory()
        val stockInput = InMemoryExtractorInput(tsBytes)
        val stockExtractor = stockFactory.createExtractor(
            uri,
            playlistFormat,
            null,
            TimestampAdjuster(0L),
            emptyMap(),
            stockInput,
            PlayerId.UNSET
        )
        val stockOutput = RecordingExtractorOutput()
        stockExtractor.init(stockOutput)
        while (stockExtractor.read(stockInput)) {
            // drain
        }
        val stockAudioTracks = stockOutput.tracks.values.filter { it.type == C.TRACK_TYPE_AUDIO }
        assertEquals(
            "Stock DefaultHlsExtractorFactory collapses same-streamType AAC tracks to 1",
            1,
            stockAudioTracks.size
        )

        // MultiTrackHlsExtractorFactory preserves both eng (0x0101) and hin (0x0102) audio tracks
        val multiFactory = MultiTrackHlsExtractorFactory()
        val multiInput = InMemoryExtractorInput(tsBytes)
        val multiExtractor = multiFactory.createExtractor(
            uri,
            playlistFormat,
            null,
            TimestampAdjuster(0L),
            emptyMap(),
            multiInput,
            PlayerId.UNSET
        )
        assertTrue(multiExtractor is MultiTrackTsHlsChunkExtractor)
        assertTrue(multiExtractor.isReusable)
        assertFalse(multiExtractor.isPackedAudioExtractor)

        val multiOutput = RecordingExtractorOutput()
        multiExtractor.init(multiOutput)
        while (multiExtractor.read(multiInput)) {
            // drain without triggering RESULT_SEEK on finite input length
        }
        assertTrue(multiOutput.ended)

        val videoTracks = multiOutput.tracks.values.filter { it.type == C.TRACK_TYPE_VIDEO }
        val audioTracks = multiOutput.tracks.values.filter { it.type == C.TRACK_TYPE_AUDIO }
        assertEquals(1, videoTracks.size)
        assertEquals(2, audioTracks.size)

        val languages = audioTracks.mapNotNull { it.lastFormat?.language }.toSet()
        assertTrue("Expected English audio track, got $languages", "en" in languages || "eng" in languages)
        assertTrue("Expected Hindi audio track, got $languages", "hi" in languages || "hin" in languages)
    }

    @Test
    fun `audio track display name helper formats iso language codes clearly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            val engFormat = Format.Builder()
                .setId("1/257")
                .setSampleMimeType(MimeTypes.AUDIO_AAC)
                .setLanguage("eng")
                .setChannelCount(2)
                .setSampleRate(48_000)
                .build()
            val hinFormat = Format.Builder()
                .setId("1/258")
                .setSampleMimeType(MimeTypes.AUDIO_AAC)
                .setLanguage("hin")
                .setChannelCount(2)
                .setSampleRate(48_000)
                .build()
            val unknownFormat = Format.Builder()
                .setSampleMimeType(MimeTypes.AUDIO_AAC)
                .build()

            assertEquals("English", manager.formatAudioTrackDisplayName(engFormat, 1))
            assertEquals("Hindi", manager.formatAudioTrackDisplayName(hinFormat, 2))
            assertEquals("AAC Audio 3", manager.formatAudioTrackDisplayName(unknownFormat, 3))
        } finally {
            manager.release()
        }
    }

    // -----------------------------------------------------------------------------------------
    // Synthetic 188-byte MPEG-TS stream builder (PAT + PMT + HEVC video + eng AAC + hin AAC)
    // -----------------------------------------------------------------------------------------

    private fun buildDualAudioHevcTsStream(): ByteArray {
        val packets = mutableListOf<ByteArray>()

        // 1. PAT (PID 0): program 1 -> PMT PID 0x1000
        val patBody = byteArrayOf(
            0x00,                   // table_id = PAT
            0xB0.toByte(), 0x0D,    // section_syntax_indicator=1, section_length=13
            0x00, 0x01,             // transport_stream_id = 1
            0xC1.toByte(),          // version 0, current_next=1
            0x00, 0x00,             // section_number=0, last_section_number=0
            0x00, 0x01,             // program_number = 1
            0xF0.toByte(), 0x00     // PMT PID = 0x1000
        )
        packets.add(wrapPsiTsPacket(pid = 0x0000, sectionWithoutCrc = patBody, cc = 0))

        // 2. PMT (PID 0x1000): PCR PID 0x0100; HEVC 0x24 @ 0x0100; AAC 0x0F (eng) @ 0x0101; AAC 0x0F (hin) @ 0x0102
        val pmtBodyAfterLength = byteArrayOf(
            0x00, 0x01,             // program_number = 1
            0xC1.toByte(),          // version 0, current_next=1
            0x00, 0x00,             // section_number=0, last_section_number=0
            0xE1.toByte(), 0x00,    // PCR_PID = 0x0100
            0xF0.toByte(), 0x00,    // program_info_length = 0
            // Stream 0: HEVC (0x24) on PID 0x0100
            0x24, 0xE1.toByte(), 0x00, 0xF0.toByte(), 0x00,
            // Stream 1: AAC ADTS (0x0F) on PID 0x0101 with ISO_639_language_descriptor("eng")
            0x0F, 0xE1.toByte(), 0x01, 0xF0.toByte(), 0x06,
            0x0A, 0x04, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte(), 0x00,
            // Stream 2: AAC ADTS (0x0F) on PID 0x0102 with ISO_639_language_descriptor("hin")
            0x0F, 0xE1.toByte(), 0x02, 0xF0.toByte(), 0x06,
            0x0A, 0x04, 'h'.code.toByte(), 'i'.code.toByte(), 'n'.code.toByte(), 0x00
        )
        val pmtSectionLen = pmtBodyAfterLength.size + 4
        val pmtPayload = byteArrayOf(
            0x02, // table_id = PMT
            (0xB0 or ((pmtSectionLen ushr 8) and 0x0F)).toByte(),
            (pmtSectionLen and 0xFF).toByte()
        ) + pmtBodyAfterLength
        packets.add(wrapPsiTsPacket(pid = 0x1000, sectionWithoutCrc = pmtPayload, cc = 0))

        // 3. Minimal PES packets so AdtsReader & H265Reader observe samples and emit TrackOutput formats
        val adtsFrame = buildMinimalAdtsFrame()
        packets.add(wrapPesTsPacket(pid = 0x0101, streamId = 0xC0, pts90k = 90_000L, payload = adtsFrame + adtsFrame, cc = 0))
        packets.add(wrapPesTsPacket(pid = 0x0102, streamId = 0xC1, pts90k = 90_000L, payload = adtsFrame + adtsFrame, cc = 0))
        packets.add(wrapPesTsPacket(pid = 0x0101, streamId = 0xC0, pts90k = 91_920L, payload = adtsFrame, cc = 1))
        packets.add(wrapPesTsPacket(pid = 0x0102, streamId = 0xC1, pts90k = 91_920L, payload = adtsFrame, cc = 1))

        // Emit 6 TS packets total so TsExtractor.sniff() (which requires 5 sync bytes) also succeeds
        val dummyVideoPes = byteArrayOf(0x00, 0x00, 0x00, 0x01, 0x40, 0x01, 0x0C, 0x01)
        packets.add(wrapPesTsPacket(pid = 0x0100, streamId = 0xE0, pts90k = 90_000L, payload = dummyVideoPes, cc = 0))

        return packets.fold(ByteArray(0)) { acc, p -> acc + p }
    }

    private fun buildMinimalAdtsFrame(): ByteArray {
        // 7-byte ADTS header for AAC-LC, 48kHz (idx=3), stereo (ch=2), frame length=16 bytes + 9 padding bytes
        val frameLen = 16
        return byteArrayOf(
            0xFF.toByte(),
            0xF1.toByte(),
            0x4C.toByte(), // profile AAC-LC (1), freq_idx 3 (48kHz), ch top bit 0
            0x80.toByte(), // ch bottom bits 2 (stereo) -> 10_00_0000
            ((frameLen shr 3) and 0xFF).toByte(),
            (((frameLen and 0x07) shl 5) or 0x1F).toByte(),
            0xFC.toByte(),
            0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08, 0x09
        )
    }

    private fun wrapPsiTsPacket(pid: Int, sectionWithoutCrc: ByteArray, cc: Int): ByteArray {
        val crc = Util.crc32(sectionWithoutCrc, 0, sectionWithoutCrc.size, -1)
        val withCrc = sectionWithoutCrc + byteArrayOf(
            ((crc ushr 24) and 0xFF).toByte(),
            ((crc ushr 16) and 0xFF).toByte(),
            ((crc ushr 8) and 0xFF).toByte(),
            (crc and 0xFF).toByte()
        )
        val pkt = ByteArray(188) { 0xFF.toByte() }
        pkt[0] = 0x47
        pkt[1] = (0x40 or ((pid ushr 8) and 0x1F)).toByte()
        pkt[2] = (pid and 0xFF).toByte()
        pkt[3] = (0x10 or (cc and 0x0F)).toByte()
        pkt[4] = 0x00 // pointer_field = 0
        withCrc.copyInto(pkt, destinationOffset = 5)
        return pkt
    }

    private fun wrapPesTsPacket(
        pid: Int,
        streamId: Int,
        pts90k: Long,
        payload: ByteArray,
        cc: Int
    ): ByteArray {
        val ptsBytes = byteArrayOf(
            (0x21 or (((pts90k ushr 30) and 0x07).toInt() shl 1)).toByte(),
            ((pts90k ushr 22) and 0xFF).toByte(),
            (0x01 or (((pts90k ushr 15) and 0x7F).toInt() shl 1)).toByte(),
            ((pts90k ushr 7) and 0xFF).toByte(),
            (0x01 or ((pts90k and 0x7F).toInt() shl 1)).toByte()
        )
        val pesHeader = byteArrayOf(
            0x00, 0x00, 0x01,
            streamId.toByte(),
            0x00, 0x00,             // PES_packet_length = 0 (unbounded)
            0x80.toByte(),          // marker bits
            0x80.toByte(),          // PTS_DTS_flags = 2 (PTS only)
            0x05                    // PES_header_data_length = 5
        ) + ptsBytes
        val fullPes = pesHeader + payload
        val pkt = ByteArray(188) { 0xFF.toByte() }
        pkt[0] = 0x47
        pkt[1] = (0x40 or ((pid ushr 8) and 0x1F)).toByte()
        pkt[2] = (pid and 0xFF).toByte()
        val stuffingNeeded = (184 - fullPes.size).coerceAtLeast(0)
        if (stuffingNeeded == 0) {
            pkt[3] = (0x10 or (cc and 0x0F)).toByte()
            fullPes.copyInto(pkt, destinationOffset = 4, startIndex = 0, endIndex = minOf(fullPes.size, 184))
        } else {
            // Adaptation field stuffing before PES payload
            pkt[3] = (0x30 or (cc and 0x0F)).toByte()
            val adaptationLength = stuffingNeeded - 1
            pkt[4] = adaptationLength.toByte()
            if (adaptationLength > 0) {
                pkt[5] = 0x00
                for (i in 6 until (4 + stuffingNeeded)) {
                    pkt[i] = 0xFF.toByte()
                }
            }
            fullPes.copyInto(pkt, destinationOffset = 4 + stuffingNeeded)
        }
        return pkt
    }

    private class RecordingTrackOutput(val id: Int, val type: Int) : TrackOutput {
        var lastFormat: Format? = null
            private set

        override fun format(format: Format) {
            lastFormat = format
        }

        override fun sampleData(
            input: androidx.media3.common.DataReader,
            length: Int,
            allowEndOfInput: Boolean,
            sampleDataPart: Int
        ): Int {
            val buf = ByteArray(length)
            val read = input.read(buf, 0, length)
            if (read == C.RESULT_END_OF_INPUT) {
                if (allowEndOfInput) return C.RESULT_END_OF_INPUT
                throw EOFException()
            }
            return read
        }

        override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
            data.skipBytes(length)
        }

        override fun sampleMetadata(
            timeUs: Long,
            flags: Int,
            size: Int,
            offset: Int,
            cryptoData: TrackOutput.CryptoData?
        ) = Unit
    }

    private class RecordingExtractorOutput : ExtractorOutput {
        val tracks = LinkedHashMap<Int, RecordingTrackOutput>()
        var ended = false
            private set
        var seekMap: SeekMap? = null
            private set

        override fun track(id: Int, type: Int): TrackOutput {
            return tracks.getOrPut(id) { RecordingTrackOutput(id, type) }
        }

        override fun endTracks() {
            ended = true
        }

        override fun seekMap(seekMap: SeekMap) {
            this.seekMap = seekMap
        }
    }

    private class InMemoryExtractorInput(private val data: ByteArray) : ExtractorInput {
        private var pos = 0
        private var peekPos = 0

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (pos >= data.size) return C.RESULT_END_OF_INPUT
            val toRead = minOf(length, data.size - pos)
            System.arraycopy(data, pos, buffer, offset, toRead)
            pos += toRead
            peekPos = pos
            return toRead
        }

        override fun readFully(target: ByteArray, offset: Int, length: Int, allowEndOfInput: Boolean): Boolean {
            if (pos + length > data.size) {
                if (allowEndOfInput && pos == data.size) return false
                throw EOFException()
            }
            System.arraycopy(data, pos, target, offset, length)
            pos += length
            peekPos = pos
            return true
        }

        override fun readFully(target: ByteArray, offset: Int, length: Int) {
            readFully(target, offset, length, false)
        }

        override fun skip(length: Int): Int {
            if (pos >= data.size) return C.RESULT_END_OF_INPUT
            val skipped = minOf(length, data.size - pos)
            pos += skipped
            peekPos = pos
            return skipped
        }

        override fun skipFully(length: Int, allowEndOfInput: Boolean): Boolean {
            if (pos + length > data.size) {
                if (allowEndOfInput && pos == data.size) return false
                throw EOFException()
            }
            pos += length
            peekPos = pos
            return true
        }

        override fun skipFully(length: Int) {
            skipFully(length, false)
        }

        override fun peek(target: ByteArray, offset: Int, length: Int): Int {
            if (peekPos >= data.size) return C.RESULT_END_OF_INPUT
            val toRead = minOf(length, data.size - peekPos)
            System.arraycopy(data, peekPos, target, offset, toRead)
            peekPos += toRead
            return toRead
        }

        override fun peekFully(target: ByteArray, offset: Int, length: Int, allowEndOfInput: Boolean): Boolean {
            if (peekPos + length > data.size) {
                if (allowEndOfInput && peekPos == data.size) return false
                throw EOFException()
            }
            System.arraycopy(data, peekPos, target, offset, length)
            peekPos += length
            return true
        }

        override fun peekFully(target: ByteArray, offset: Int, length: Int) {
            peekFully(target, offset, length, false)
        }

        override fun advancePeekPosition(length: Int, allowEndOfInput: Boolean): Boolean {
            if (peekPos + length > data.size) {
                if (allowEndOfInput && peekPos == data.size) return false
                throw EOFException()
            }
            peekPos += length
            return true
        }

        override fun advancePeekPosition(length: Int) {
            advancePeekPosition(length, false)
        }

        override fun resetPeekPosition() {
            peekPos = pos
        }

        override fun getPeekPosition(): Long = peekPos.toLong()

        override fun getPosition(): Long = pos.toLong()

        override fun getLength(): Long = data.size.toLong()

        override fun <E : Throwable> setRetryPosition(position: Long, e: E) {
            pos = position.toInt()
            peekPos = pos
            throw e
        }
    }
}
