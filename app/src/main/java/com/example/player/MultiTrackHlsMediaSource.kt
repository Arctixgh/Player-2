package com.example.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.FileTypes
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsExtractorFactory
import androidx.media3.exoplayer.hls.HlsMediaChunkExtractor
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.CmcdConfiguration
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ForwardingExtractorInput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.extractor.ts.TsPayloadReader
import com.example.diagnostics.AppLogger
import com.example.diagnostics.LogCategory
import com.example.streaming.DetectedMediaFormat
import com.example.streaming.MediaFormatDetector
import java.io.EOFException
import java.io.IOException
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * [MediaSource.Factory] that routes HLS streams to [HlsMediaSource.Factory] with chunkless
 * preparation disabled and [MultiTrackHlsExtractorFactory] enabled so MPEG-TS segments with
 * multiple muxed audio PIDs (for example dual eng/hin AAC streams) expose every audio track.
 *
 * Non-HLS media items delegate unchanged to [DefaultMediaSourceFactory].
 */
@OptIn(UnstableApi::class)
internal class PrismMediaSourceFactory(
    dataSourceFactory: DataSource.Factory,
    extractorsFactory: ExtractorsFactory,
    internal val hlsExtractorFactory: MultiTrackHlsExtractorFactory = MultiTrackHlsExtractorFactory()
) : MediaSource.Factory {

    private val defaultFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
    internal val hlsFactory: HlsMediaSource.Factory = HlsMediaSource.Factory(dataSourceFactory)
        .setExtractorFactory(hlsExtractorFactory)
        .setAllowChunklessPreparation(false)

    override fun setCmcdConfigurationFactory(
        cmcdConfigurationFactory: CmcdConfiguration.Factory
    ): MediaSource.Factory {
        defaultFactory.setCmcdConfigurationFactory(cmcdConfigurationFactory)
        hlsFactory.setCmcdConfigurationFactory(cmcdConfigurationFactory)
        return this
    }

    override fun setDrmSessionManagerProvider(
        drmSessionManagerProvider: DrmSessionManagerProvider
    ): MediaSource.Factory {
        defaultFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
        hlsFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(
        loadErrorHandlingPolicy: LoadErrorHandlingPolicy
    ): MediaSource.Factory {
        defaultFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        hlsFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }

    @Deprecated("Deprecated in Media3")
    @Suppress("DEPRECATION")
    override fun experimentalParseSubtitlesDuringExtraction(
        parseSubtitlesDuringExtraction: Boolean
    ): MediaSource.Factory {
        defaultFactory.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction)
        hlsFactory.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction)
        return this
    }

    override fun setSubtitleParserFactory(
        subtitleParserFactory: SubtitleParser.Factory
    ): MediaSource.Factory {
        defaultFactory.setSubtitleParserFactory(subtitleParserFactory)
        hlsFactory.setSubtitleParserFactory(subtitleParserFactory)
        return this
    }

    override fun getSupportedTypes(): IntArray = defaultFactory.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        return if (isHlsMediaItem(mediaItem)) {
            hlsFactory.createMediaSource(mediaItem)
        } else {
            defaultFactory.createMediaSource(mediaItem)
        }
    }

    companion object {
        fun isHlsMediaItem(mediaItem: MediaItem): Boolean {
            val localConfig = mediaItem.localConfiguration ?: return false
            val mime = localConfig.mimeType
            if (mime != null) {
                return mime.equals(MimeTypes.APPLICATION_M3U8, ignoreCase = true)
            }
            return MediaFormatDetector.detectFromUrlOnly(localConfig.uri.toString()) == DetectedMediaFormat.HLS
        }
    }
}

/**
 * Per-`HlsSampleStreamWrapper` tracking state for audio elementary streams.
 *
 * Media3's `HlsSampleStreamWrapper` only maps one `SampleQueue` per mappable track type
 * (`TRACK_TYPE_AUDIO`, `TRACK_TYPE_VIDEO`, `TRACK_TYPE_METADATA`) inside `getMappedTrackOutput`,
 * silently discarding any 2nd+ `TRACK_TYPE_AUDIO` track into a `DiscardingTrackOutput`.
 * Registering subsequent audio track IDs under [C.TRACK_TYPE_DEFAULT] bypasses
 * `getMappedTrackOutput` while allocating and reusing dedicated `HlsSampleQueue` instances
 * keyed by elementary PID; `HlsSampleStreamWrapper.buildTracksFromSampleStreams()` later restores
 * them as distinct [C.TRACK_TYPE_AUDIO] `TrackGroup`s based on `Format.sampleMimeType`.
 */
@OptIn(UnstableApi::class)
internal class HlsAudioTrackRegistry {
    @Volatile
    var primaryAudioTrackId: Int? = null
    @Volatile
    var loggedSummary: Boolean = false
}

@OptIn(UnstableApi::class)
internal data class PmtAudioMetadata(
    val trackId: Int,
    val formatId: String?,
    val streamType: Int,
    val language: String?,
    val roleFlags: Int
)

/**
 * [HlsExtractorFactory] that preserves [DefaultHlsExtractorFactory] behavior for fMP4, WebVTT,
 * and packed-audio HLS chunks, while instantiating [TsExtractor] in [TsExtractor.MODE_SINGLE_PMT]
 * for MPEG-TS segments and remapping extra muxed audio PIDs past `HlsSampleStreamWrapper`'s
 * single-audio-queue-per-type limit.
 */
@OptIn(UnstableApi::class)
internal class MultiTrackHlsExtractorFactory : HlsExtractorFactory {

    private val delegate = DefaultHlsExtractorFactory(0, true)
    private var subtitleParserFactory: SubtitleParser.Factory = DefaultSubtitleParserFactory()
    private var parseSubtitlesDuringExtraction: Boolean = true
    private val wrapperRegistries: MutableMap<ExtractorOutput, HlsAudioTrackRegistry> =
        Collections.synchronizedMap(WeakHashMap())

    override fun setSubtitleParserFactory(
        subtitleParserFactory: SubtitleParser.Factory
    ): HlsExtractorFactory {
        this.subtitleParserFactory = subtitleParserFactory
        delegate.setSubtitleParserFactory(subtitleParserFactory)
        return this
    }

    override fun experimentalParseSubtitlesDuringExtraction(
        parseSubtitlesDuringExtraction: Boolean
    ): HlsExtractorFactory {
        this.parseSubtitlesDuringExtraction = parseSubtitlesDuringExtraction
        delegate.experimentalParseSubtitlesDuringExtraction(parseSubtitlesDuringExtraction)
        return this
    }

    override fun getOutputTextFormat(sourceTextFormat: Format): Format {
        return delegate.getOutputTextFormat(sourceTextFormat)
    }

    @Throws(IOException::class)
    override fun createExtractor(
        uri: Uri,
        format: Format,
        muxedCaptionFormats: List<Format>?,
        timestampAdjuster: TimestampAdjuster,
        responseHeaders: Map<String, List<String>>,
        sniffingExtractorInput: ExtractorInput,
        playerId: PlayerId
    ): HlsMediaChunkExtractor {
        val delegateExtractor = delegate.createExtractor(
            uri,
            format,
            muxedCaptionFormats,
            timestampAdjuster,
            responseHeaders,
            sniffingExtractorInput,
            playerId
        )
        if (!delegateExtractor.isReusable) {
            return delegateExtractor
        }

        // Only TsExtractor and FragmentedMp4Extractor are reusable in DefaultHlsExtractorFactory.
        // Sniff for MPEG-TS (and ensure not fMP4) before overriding with MODE_SINGLE_PMT TsExtractor.
        val audioMetadataByTrackId = ConcurrentHashMap<Int, PmtAudioMetadata>()
        val candidateTs = buildSinglePmtTsExtractor(
            multivariantFormat = format,
            muxedCaptionFormats = muxedCaptionFormats,
            timestampAdjuster = timestampAdjuster,
            audioMetadataByTrackId = audioMetadataByTrackId
        )
        val isMpegTs = sniffQuietly(candidateTs, sniffingExtractorInput) || (
            !isLikelyFragmentedMp4(uri, format, responseHeaders, sniffingExtractorInput) &&
                isMpegTsHint(uri, format, responseHeaders)
            )
        if (!isMpegTs) {
            return delegateExtractor
        }

        val extractorBuilder: () -> Pair<TsExtractor, ConcurrentHashMap<Int, PmtAudioMetadata>> = {
            val map = ConcurrentHashMap<Int, PmtAudioMetadata>()
            val ts = buildSinglePmtTsExtractor(
                multivariantFormat = format,
                muxedCaptionFormats = muxedCaptionFormats,
                timestampAdjuster = timestampAdjuster,
                audioMetadataByTrackId = map
            )
            ts to map
        }

        return MultiTrackTsHlsChunkExtractor(
            tsExtractor = candidateTs,
            timestampAdjuster = timestampAdjuster,
            audioMetadataByTrackId = audioMetadataByTrackId,
            registryLookup = { output ->
                synchronized(wrapperRegistries) {
                    wrapperRegistries.getOrPut(output) { HlsAudioTrackRegistry() }
                }
            },
            extractorBuilder = extractorBuilder
        )
    }

    internal fun buildSinglePmtTsExtractor(
        multivariantFormat: Format,
        muxedCaptionFormats: List<Format>?,
        timestampAdjuster: TimestampAdjuster,
        audioMetadataByTrackId: ConcurrentHashMap<Int, PmtAudioMetadata> = ConcurrentHashMap()
    ): TsExtractor {
        var payloadReaderFlags = DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
            DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
        val captionFormats: List<Format> = if (muxedCaptionFormats != null) {
            payloadReaderFlags = payloadReaderFlags or
                DefaultTsPayloadReaderFactory.FLAG_OVERRIDE_CAPTION_DESCRIPTORS
            muxedCaptionFormats
        } else {
            listOf(
                Format.Builder()
                    .setSampleMimeType(MimeTypes.APPLICATION_CEA608)
                    .build()
            )
        }

        val codecs = multivariantFormat.codecs
        if (!codecs.isNullOrEmpty()) {
            // Only ignore AAC if audio codecs were explicitly declared and none are AAC.
            val hasDeclaredAudioCodec = Util.getCodecCountOfType(codecs, C.TRACK_TYPE_AUDIO) > 0
            if (hasDeclaredAudioCodec &&
                !MimeTypes.containsCodecsCorrespondingToMimeType(codecs, MimeTypes.AUDIO_AAC)
            ) {
                payloadReaderFlags = payloadReaderFlags or DefaultTsPayloadReaderFactory.FLAG_IGNORE_AAC_STREAM
            }
            val hasDeclaredVideoCodec = Util.getCodecCountOfType(codecs, C.TRACK_TYPE_VIDEO) > 0
            if (hasDeclaredVideoCodec &&
                !MimeTypes.containsCodecsCorrespondingToMimeType(codecs, MimeTypes.VIDEO_H264)
            ) {
                payloadReaderFlags = payloadReaderFlags or DefaultTsPayloadReaderFactory.FLAG_IGNORE_H264_STREAM
            }
        }

        val tsFlags = if (parseSubtitlesDuringExtraction) 0 else TsExtractor.FLAG_EMIT_RAW_SUBTITLE_DATA
        val effectiveSubFactory = if (parseSubtitlesDuringExtraction) {
            subtitleParserFactory
        } else {
            SubtitleParser.Factory.UNSUPPORTED
        }

        val basePayloadFactory = DefaultTsPayloadReaderFactory(payloadReaderFlags, captionFormats)
        val capturingPayloadFactory = AudioMetadataCapturingPayloadReaderFactory(
            delegate = basePayloadFactory,
            audioMetadataByTrackId = audioMetadataByTrackId
        )

        return TsExtractor(
            TsExtractor.MODE_SINGLE_PMT,
            tsFlags,
            effectiveSubFactory,
            timestampAdjuster,
            capturingPayloadFactory,
            TsExtractor.DEFAULT_TIMESTAMP_SEARCH_BYTES
        )
    }

    @Suppress("DEPRECATION")
    private fun isLikelyFragmentedMp4(
        uri: Uri,
        format: Format,
        responseHeaders: Map<String, List<String>>,
        input: ExtractorInput
    ): Boolean {
        val fmp4Probe = FragmentedMp4Extractor.FACTORY.createExtractors().firstOrNull()
        if (fmp4Probe != null && sniffQuietly(fmp4Probe, input)) {
            return true
        }
        return FileTypes.inferFileTypeFromMimeType(format.sampleMimeType) == FileTypes.MP4 ||
            FileTypes.inferFileTypeFromResponseHeaders(responseHeaders) == FileTypes.MP4 ||
            FileTypes.inferFileTypeFromUri(uri) == FileTypes.MP4
    }

    private fun isMpegTsHint(
        uri: Uri,
        format: Format,
        responseHeaders: Map<String, List<String>>
    ): Boolean {
        return FileTypes.inferFileTypeFromMimeType(format.sampleMimeType) == FileTypes.TS ||
            FileTypes.inferFileTypeFromResponseHeaders(responseHeaders) == FileTypes.TS ||
            FileTypes.inferFileTypeFromUri(uri) == FileTypes.TS
    }

    private fun sniffQuietly(extractor: Extractor, input: ExtractorInput): Boolean {
        return try {
            extractor.sniff(input)
        } catch (_: EOFException) {
            false
        } finally {
            input.resetPeekPosition()
        }
    }
}

/**
 * Wraps [DefaultTsPayloadReaderFactory] to record PMT `streamType`, `language`, and `roleFlags`
 * keyed by the `trackId` assigned during `TsPayloadReader.init()`.
 */
@OptIn(UnstableApi::class)
private class AudioMetadataCapturingPayloadReaderFactory(
    private val delegate: TsPayloadReader.Factory,
    private val audioMetadataByTrackId: ConcurrentHashMap<Int, PmtAudioMetadata>
) : TsPayloadReader.Factory {

    override fun createInitialPayloadReaders(): android.util.SparseArray<TsPayloadReader> {
        return delegate.createInitialPayloadReaders()
    }

    override fun createPayloadReader(
        streamType: Int,
        esInfo: TsPayloadReader.EsInfo
    ): TsPayloadReader? {
        val reader = delegate.createPayloadReader(streamType, esInfo) ?: return null
        if (!isKnownAudioStreamType(streamType)) {
            return reader
        }
        return object : TsPayloadReader {
            override fun init(
                timestampAdjuster: TimestampAdjuster,
                extractorOutput: ExtractorOutput,
                idGenerator: TsPayloadReader.TrackIdGenerator
            ) {
                val interceptingOutput = object : ExtractorOutput {
                    override fun track(id: Int, type: Int): TrackOutput {
                        if (type == C.TRACK_TYPE_AUDIO) {
                            val formatId = try {
                                idGenerator.formatId
                            } catch (_: IllegalStateException) {
                                null
                            }
                            audioMetadataByTrackId[id] = PmtAudioMetadata(
                                trackId = id,
                                formatId = formatId,
                                streamType = streamType,
                                language = esInfo.language?.takeIf { it.isNotBlank() },
                                roleFlags = esInfo.roleFlags
                            )
                        }
                        return extractorOutput.track(id, type)
                    }

                    override fun endTracks() = extractorOutput.endTracks()

                    override fun seekMap(seekMap: SeekMap) = extractorOutput.seekMap(seekMap)
                }
                reader.init(timestampAdjuster, interceptingOutput, idGenerator)
            }

            override fun seek() = reader.seek()

            override fun consume(data: ParsableByteArray, flags: Int) = reader.consume(data, flags)
        }
    }

    companion object {
        fun isKnownAudioStreamType(streamType: Int): Boolean {
            return when (streamType) {
                0x03, // MPEG-1 Audio
                0x04, // MPEG-2 Audio
                0x0F, // AAC ADTS
                0x11, // AAC LATM
                0x81, // AC-3
                0x82, // DTS
                0x87, // E-AC-3
                0x8A, // DTS
                0xAC  // AC-4
                -> true
                else -> false
            }
        }

        fun mimeTypeForAudioStreamType(streamType: Int?): String {
            return when (streamType) {
                0x03, 0x04 -> MimeTypes.AUDIO_MPEG
                0x0F -> MimeTypes.AUDIO_AAC
                0x11 -> MimeTypes.AUDIO_AAC
                0x81 -> MimeTypes.AUDIO_AC3
                0x87 -> MimeTypes.AUDIO_E_AC3
                0x82, 0x8A -> MimeTypes.AUDIO_DTS
                0xAC -> MimeTypes.AUDIO_AC4
                else -> MimeTypes.AUDIO_AAC
            }
        }
    }
}

/**
 * Wraps a [TsExtractor] configured with [TsExtractor.MODE_SINGLE_PMT] for HLS chunk reading.
 *
 * 1. Reports unknown length ([C.LENGTH_UNSET]) during [read] so [TsExtractor] never initiates
 *    standalone-file duration seeking (`TsDurationReader` / `Extractor.RESULT_SEEK`) mid-chunk.
 * 2. Remaps 2nd+ audio tracks from [C.TRACK_TYPE_AUDIO] to [C.TRACK_TYPE_DEFAULT] when calling
 *    `ExtractorOutput.track()` so `HlsSampleStreamWrapper` allocates and reuses dedicated
 *    `SampleQueue`s per audio PID instead of discarding them in `getMappedTrackOutput()`.
 * 3. Emits a fallback audio [Format] at chunk EOF if an audio PID declared in PMT produced zero
 *    audio frames in the initial segment, preventing `HlsSampleStreamWrapper.maybeFinishPrepare()`
 *    from stalling while still surfacing all PMT audio tracks.
 */
@OptIn(UnstableApi::class)
internal class MultiTrackTsHlsChunkExtractor(
    private val tsExtractor: TsExtractor,
    private val timestampAdjuster: TimestampAdjuster,
    private val audioMetadataByTrackId: ConcurrentHashMap<Int, PmtAudioMetadata>,
    private val registryLookup: (ExtractorOutput) -> HlsAudioTrackRegistry,
    private val extractorBuilder: () -> Pair<TsExtractor, ConcurrentHashMap<Int, PmtAudioMetadata>>
) : HlsMediaChunkExtractor {

    private val positionHolder = PositionHolder()
    private val observedAudioOutputs = ConcurrentHashMap<Int, FormatObservingTrackOutput>()

    @Volatile
    private var tracksEnded = false

    @Volatile
    private var activeRegistry: HlsAudioTrackRegistry? = null

    override fun init(extractorOutput: ExtractorOutput) {
        val registry = registryLookup(extractorOutput)
        activeRegistry = registry
        val remappingOutput = object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput {
                if (type == C.TRACK_TYPE_AUDIO) {
                    val mappedType = synchronized(registry) {
                        val primary = registry.primaryAudioTrackId
                        if (primary == null) {
                            registry.primaryAudioTrackId = id
                            C.TRACK_TYPE_AUDIO
                        } else if (primary == id) {
                            C.TRACK_TYPE_AUDIO
                        } else {
                            // Bypass HlsSampleStreamWrapper.MAPPABLE_TYPES single-audio slot limit
                            // while preserving sampleQueueTrackIds[i] == id lookup and reuse.
                            C.TRACK_TYPE_DEFAULT
                        }
                    }
                    val actualOutput = extractorOutput.track(id, mappedType)
                    return observedAudioOutputs.getOrPut(id) {
                        FormatObservingTrackOutput(
                            trackId = id,
                            remappedToDefaultType = mappedType != C.TRACK_TYPE_AUDIO,
                            delegate = actualOutput
                        )
                    }.also { wrapper ->
                        wrapper.updateDelegate(actualOutput)
                    }
                }
                return extractorOutput.track(id, type)
            }

            override fun endTracks() {
                tracksEnded = true
                logDetectedTracksIfNeeded(registry)
                extractorOutput.endTracks()
            }

            override fun seekMap(seekMap: SeekMap) {
                extractorOutput.seekMap(seekMap)
            }
        }
        tsExtractor.init(remappingOutput)
    }

    @Throws(IOException::class)
    override fun read(extractorInput: ExtractorInput): Boolean {
        val unboundedInput = UnboundedLengthExtractorInput(extractorInput)
        val hasMore = tsExtractor.read(unboundedInput, positionHolder) == Extractor.RESULT_CONTINUE
        if (!hasMore && tracksEnded) {
            emitFallbackFormatsForSilentPmtAudioTracks()
        }
        return hasMore
    }

    override fun isPackedAudioExtractor(): Boolean = false

    override fun isReusable(): Boolean = true

    override fun recreate(): HlsMediaChunkExtractor {
        val (nextTs, nextMeta) = extractorBuilder()
        return MultiTrackTsHlsChunkExtractor(
            tsExtractor = nextTs,
            timestampAdjuster = timestampAdjuster,
            audioMetadataByTrackId = nextMeta,
            registryLookup = registryLookup,
            extractorBuilder = extractorBuilder
        )
    }

    override fun onTruncatedSegmentParsed() {
        tsExtractor.seek(0L, 0L)
    }

    private fun emitFallbackFormatsForSilentPmtAudioTracks() {
        for ((trackId, wrapper) in observedAudioOutputs) {
            if (!wrapper.hasReceivedFormat) {
                val pmt = audioMetadataByTrackId[trackId]
                val mime = AudioMetadataCapturingPayloadReaderFactory.mimeTypeForAudioStreamType(pmt?.streamType)
                val fallbackFormat = Format.Builder()
                    .setId(pmt?.formatId ?: trackId.toString())
                    .setSampleMimeType(mime)
                    .setLanguage(pmt?.language)
                    .setRoleFlags(pmt?.roleFlags ?: 0)
                    .setChannelCount(2)
                    .setSampleRate(48_000)
                    .build()
                wrapper.emitFallbackFormat(fallbackFormat)
                AppLogger.warn(
                    category = LogCategory.TRACK,
                    component = "HlsTsExtractor",
                    message = "Audio PID $trackId (${pmt?.language ?: "und"}) had no frames in initial chunk; emitted fallback $mime format"
                )
            }
        }
    }

    private fun logDetectedTracksIfNeeded(registry: HlsAudioTrackRegistry) {
        val shouldLog = synchronized(registry) {
            if (registry.loggedSummary || observedAudioOutputs.isEmpty()) {
                false
            } else {
                registry.loggedSummary = true
                true
            }
        }
        if (!shouldLog) return

        val summary = observedAudioOutputs.entries
            .sortedBy { it.key }
            .joinToString(", ") { (trackId, out) ->
                val pmt = audioMetadataByTrackId[trackId]
                val lang = pmt?.language ?: "und"
                val typeHex = pmt?.streamType?.let { "0x%02X".format(it) } ?: "?"
                val suffix = if (out.remappedToDefaultType) " [extra-queue]" else " [primary]"
                "pid=$trackId lang=$lang type=$typeHex$suffix"
            }
        AppLogger.info(
            category = LogCategory.TRACK,
            component = "HlsTsExtractor",
            message = "Detected ${observedAudioOutputs.size} PMT audio track(s) in HLS TS ($summary)"
        )
    }

    private class FormatObservingTrackOutput(
        val trackId: Int,
        val remappedToDefaultType: Boolean,
        @Volatile private var delegate: TrackOutput
    ) : TrackOutput {
        @Volatile
        var hasReceivedFormat: Boolean = false
            private set

        fun updateDelegate(newDelegate: TrackOutput) {
            delegate = newDelegate
        }

        fun emitFallbackFormat(format: Format) {
            if (!hasReceivedFormat) {
                hasReceivedFormat = true
                delegate.format(format)
            }
        }

        override fun format(format: Format) {
            hasReceivedFormat = true
            delegate.format(format)
        }

        override fun sampleData(
            input: DataReader,
            length: Int,
            allowEndOfInput: Boolean,
            sampleDataPart: Int
        ): Int = delegate.sampleData(input, length, allowEndOfInput, sampleDataPart)

        override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
            delegate.sampleData(data, length, sampleDataPart)
        }

        override fun sampleMetadata(
            timeUs: Long,
            flags: Int,
            size: Int,
            offset: Int,
            cryptoData: TrackOutput.CryptoData?
        ) {
            delegate.sampleMetadata(timeUs, flags, size, offset, cryptoData)
        }
    }

    private class UnboundedLengthExtractorInput(
        input: ExtractorInput
    ) : ForwardingExtractorInput(input) {
        override fun getLength(): Long = C.LENGTH_UNSET.toLong()
    }
}
