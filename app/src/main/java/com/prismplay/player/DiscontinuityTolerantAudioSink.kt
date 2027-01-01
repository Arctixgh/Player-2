package com.prismplay.player

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import kotlin.math.abs

@OptIn(UnstableApi::class)
internal fun resolveExtensionRendererMode(preference: DecoderPreference): Int = when (preference) {
    DecoderPreference.HARDWARE_PREFERRED -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
    DecoderPreference.SOFTWARE_PREFERRED -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
    // Prefer hardware MediaCodec first with FFmpeg software fallback for unsupported codecs.
    DecoderPreference.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
}

@OptIn(UnstableApi::class)
internal fun formatDiscontinuityMessage(error: AudioSink.UnexpectedDiscontinuityException): String {
    val deltaMs = abs(error.actualPresentationTimeUs - error.expectedPresentationTimeUs) / 1_000L
    return "Audio timestamp discontinuity resynced (${deltaMs}ms)"
}

internal class DiscontinuityThrottle(
    private val minIntervalMs: Long = 5_000L,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private var lastLoggedMs: Long? = null

    @Synchronized
    fun shouldLog(): Boolean {
        val now = clockMs()
        val previous = lastLoggedMs
        if (previous != null && now - previous < minIntervalMs) {
            return false
        }
        lastLoggedMs = now
        return true
    }
}

/**
 * Intercepts Media3's non-fatal [AudioSink.UnexpectedDiscontinuityException] before it reaches
 * the renderer's `Log.e("Audio sink error", ...)` and analytics error reporter.
 *
 * `DefaultAudioSink.handleBuffer()` emits this exception solely as a listener notification when
 * presentation timestamps drift by >200ms (common on live HLS / multi-track MPEG-TS streams or
 * software decoders) and immediately sets `startMediaTimeUsNeedsSync = true` to self-recover.
 * All genuine audio sink failures are forwarded untouched.
 */
@OptIn(UnstableApi::class)
internal class DiscontinuityTolerantAudioSink(
    delegate: AudioSink,
    private val onDiscontinuity: (AudioSink.UnexpectedDiscontinuityException) -> Unit
) : ForwardingAudioSink(delegate) {

    override fun setListener(listener: AudioSink.Listener) {
        super.setListener(object : AudioSink.Listener {
            override fun onPositionDiscontinuity() {
                listener.onPositionDiscontinuity()
            }

            override fun onPositionAdvancing(playoutStartSystemTimeMs: Long) {
                listener.onPositionAdvancing(playoutStartSystemTimeMs)
            }

            override fun onUnderrun(
                bufferSize: Int,
                bufferSizeMs: Long,
                elapsedSinceLastFeedMs: Long
            ) {
                listener.onUnderrun(bufferSize, bufferSizeMs, elapsedSinceLastFeedMs)
            }

            override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) {
                listener.onSkipSilenceEnabledChanged(skipSilenceEnabled)
            }

            override fun onOffloadBufferEmptying() {
                listener.onOffloadBufferEmptying()
            }

            override fun onOffloadBufferFull() {
                listener.onOffloadBufferFull()
            }

            override fun onAudioSinkError(audioSinkError: Exception) {
                if (audioSinkError is AudioSink.UnexpectedDiscontinuityException) {
                    onDiscontinuity(audioSinkError)
                } else {
                    listener.onAudioSinkError(audioSinkError)
                }
            }

            override fun onAudioCapabilitiesChanged() {
                listener.onAudioCapabilitiesChanged()
            }

            override fun onAudioTrackInitialized(audioTrackConfig: AudioSink.AudioTrackConfig) {
                listener.onAudioTrackInitialized(audioTrackConfig)
            }

            override fun onAudioTrackReleased(audioTrackConfig: AudioSink.AudioTrackConfig) {
                listener.onAudioTrackReleased(audioTrackConfig)
            }

            override fun onSilenceSkipped() {
                listener.onSilenceSkipped()
            }
        })
    }
}
