package com.example.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.FileTypes
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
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
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import com.example.streaming.DetectedMediaFormat
import com.example.streaming.MediaFormatDetector
import java.io.EOFException
import java.io.IOException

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
 * [HlsExtractorFactory] that preserves [DefaultHlsExtractorFactory] behavior for fMP4, WebVTT,
 * and packed-audio HLS chunks, while instantiating [TsExtractor] in [TsExtractor.MODE_SINGLE_PMT]
 * for MPEG-TS segments so elementary streams with identical streamType (e.g. multiple 0x0F AAC
 * tracks) are keyed by elementary PID rather than collapsed into one track per streamType.
 */
@OptIn(UnstableApi::class)
internal class MultiTrackHlsExtractorFactory : HlsExtractorFactory {

    private val delegate = DefaultHlsExtractorFactory(0, true)
    private var subtitleParserFactory: SubtitleParser.Factory = DefaultSubtitleParserFactory()
    private var parseSubtitlesDuringExtraction: Boolean = true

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
        val tsBuilder = {
            buildSinglePmtTsExtractor(
                multivariantFormat = format,
                muxedCaptionFormats = muxedCaptionFormats,
                timestampAdjuster = timestampAdjuster
            )
        }
        val candidateTs = tsBuilder()
        val isMpegTs = sniffQuietly(candidateTs, sniffingExtractorInput) || (
            !isLikelyFragmentedMp4(uri, format, responseHeaders, sniffingExtractorInput) &&
                isMpegTsHint(uri, format, responseHeaders)
            )
        if (!isMpegTs) {
            return delegateExtractor
        }

        return MultiTrackTsHlsChunkExtractor(
            tsExtractor = candidateTs,
            timestampAdjuster = timestampAdjuster,
            extractorBuilder = tsBuilder
        )
    }

    internal fun buildSinglePmtTsExtractor(
        multivariantFormat: Format,
        muxedCaptionFormats: List<Format>?,
        timestampAdjuster: TimestampAdjuster
    ): TsExtractor {
        var payloadReaderFlags = DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES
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

        return TsExtractor(
            TsExtractor.MODE_SINGLE_PMT,
            tsFlags,
            effectiveSubFactory,
            timestampAdjuster,
            DefaultTsPayloadReaderFactory(payloadReaderFlags, captionFormats),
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
 * Wraps a [TsExtractor] configured with [TsExtractor.MODE_SINGLE_PMT] for HLS chunk reading.
 *
 * Reports unknown length ([C.LENGTH_UNSET]) during [read] so [TsExtractor] never initiates
 * standalone-file duration seeking (`TsDurationReader` / `Extractor.RESULT_SEEK`) mid-chunk while
 * still registering every elementary PID separately in `PmtReader`.
 */
@OptIn(UnstableApi::class)
internal class MultiTrackTsHlsChunkExtractor(
    private val tsExtractor: TsExtractor,
    private val timestampAdjuster: TimestampAdjuster,
    private val extractorBuilder: () -> TsExtractor
) : HlsMediaChunkExtractor {

    private val positionHolder = PositionHolder()

    override fun init(extractorOutput: ExtractorOutput) {
        tsExtractor.init(extractorOutput)
    }

    @Throws(IOException::class)
    override fun read(extractorInput: ExtractorInput): Boolean {
        val unboundedInput = UnboundedLengthExtractorInput(extractorInput)
        return tsExtractor.read(unboundedInput, positionHolder) == Extractor.RESULT_CONTINUE
    }

    override fun isPackedAudioExtractor(): Boolean = false

    override fun isReusable(): Boolean = true

    override fun recreate(): HlsMediaChunkExtractor {
        return MultiTrackTsHlsChunkExtractor(
            tsExtractor = extractorBuilder(),
            timestampAdjuster = timestampAdjuster,
            extractorBuilder = extractorBuilder
        )
    }

    override fun onTruncatedSegmentParsed() {
        val anchorUs = timestampAdjuster.firstSampleTimestampUs
            .takeIf { it != C.TIME_UNSET }
            ?: 0L
        tsExtractor.seek(0L, anchorUs)
    }

    private class UnboundedLengthExtractorInput(
        input: ExtractorInput
    ) : ForwardingExtractorInput(input) {
        override fun getLength(): Long = C.LENGTH_UNSET.toLong()
    }
}
