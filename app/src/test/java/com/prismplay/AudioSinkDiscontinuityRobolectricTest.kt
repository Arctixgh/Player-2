package com.prismplay

import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.Format
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import com.prismplay.player.DecoderPreference
import com.prismplay.player.DiscontinuityThrottle
import com.prismplay.player.DiscontinuityTolerantAudioSink
import com.prismplay.player.formatDiscontinuityMessage
import com.prismplay.player.resolveExtensionRendererMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioSinkDiscontinuityRobolectricTest {

    @Test
    fun `resolveExtensionRendererMode prefers hardware first for auto and hardware`() {
        assertEquals(
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
            resolveExtensionRendererMode(DecoderPreference.AUTO)
        )
        assertEquals(
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
            resolveExtensionRendererMode(DecoderPreference.HARDWARE_PREFERRED)
        )
        assertEquals(
            DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER,
            resolveExtensionRendererMode(DecoderPreference.SOFTWARE_PREFERRED)
        )
    }

    @Test
    fun `DiscontinuityTolerantAudioSink intercepts UnexpectedDiscontinuityException`() {
        val fakeDelegate = FakeAudioSink()
        val forwardedErrors = mutableListOf<Exception>()
        val discontinuities = mutableListOf<AudioSink.UnexpectedDiscontinuityException>()
        val sink = DiscontinuityTolerantAudioSink(
            delegate = fakeDelegate,
            onDiscontinuity = { discontinuities += it }
        )
        sink.setListener(RecordingListener(onError = { forwardedErrors += it }))

        val discontinuity = AudioSink.UnexpectedDiscontinuityException(1000020374000L, 1000020002489L)
        fakeDelegate.capturedListener?.onAudioSinkError(discontinuity)

        assertEquals(1, discontinuities.size)
        assertEquals(discontinuity, discontinuities.single())
        assertTrue(forwardedErrors.isEmpty())
    }

    @Test
    fun `DiscontinuityTolerantAudioSink forwards genuine audio sink errors`() {
        val fakeDelegate = FakeAudioSink()
        val forwardedErrors = mutableListOf<Exception>()
        val discontinuities = mutableListOf<AudioSink.UnexpectedDiscontinuityException>()
        val sink = DiscontinuityTolerantAudioSink(
            delegate = fakeDelegate,
            onDiscontinuity = { discontinuities += it }
        )
        sink.setListener(RecordingListener(onError = { forwardedErrors += it }))

        val writeError = AudioSink.WriteException(
            /* errorCode = */ -3,
            Format.Builder().build(),
            /* isRecoverable = */ false
        )
        val genericError = IllegalStateException("audio track failure")
        fakeDelegate.capturedListener?.onAudioSinkError(writeError)
        fakeDelegate.capturedListener?.onAudioSinkError(genericError)

        assertTrue(discontinuities.isEmpty())
        assertEquals(listOf<Exception>(writeError, genericError), forwardedErrors)
    }

    @Test
    fun `DiscontinuityTolerantAudioSink forwards non-error callbacks`() {
        val fakeDelegate = FakeAudioSink()
        val events = mutableListOf<String>()
        val sink = DiscontinuityTolerantAudioSink(
            delegate = fakeDelegate,
            onDiscontinuity = {}
        )
        val config = AudioSink.AudioTrackConfig(
            /* encoding = */ 2,
            /* sampleRate = */ 48_000,
            /* channelConfig = */ 12,
            /* tunneling = */ false,
            /* offload = */ false,
            /* bufferSize = */ 4096
        )
        sink.setListener(object : AudioSink.Listener {
            override fun onPositionDiscontinuity() {
                events += "pos_disc"
            }

            override fun onPositionAdvancing(playoutStartSystemTimeMs: Long) {
                events += "adv:$playoutStartSystemTimeMs"
            }

            override fun onUnderrun(bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
                events += "underrun:$bufferSize:$bufferSizeMs:$elapsedSinceLastFeedMs"
            }

            override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) {
                events += "skip:$skipSilenceEnabled"
            }

            override fun onOffloadBufferEmptying() {
                events += "offload_empty"
            }

            override fun onOffloadBufferFull() {
                events += "offload_full"
            }

            override fun onAudioCapabilitiesChanged() {
                events += "caps"
            }

            override fun onAudioTrackInitialized(audioTrackConfig: AudioSink.AudioTrackConfig) {
                events += "init:${audioTrackConfig.sampleRate}"
            }

            override fun onAudioTrackReleased(audioTrackConfig: AudioSink.AudioTrackConfig) {
                events += "release:${audioTrackConfig.bufferSize}"
            }

            override fun onSilenceSkipped() {
                events += "silence_skipped"
            }
        })

        val listener = fakeDelegate.capturedListener!!
        listener.onPositionDiscontinuity()
        listener.onPositionAdvancing(42L)
        listener.onUnderrun(1024, 20L, 50L)
        listener.onSkipSilenceEnabledChanged(true)
        listener.onOffloadBufferEmptying()
        listener.onOffloadBufferFull()
        listener.onAudioCapabilitiesChanged()
        listener.onAudioTrackInitialized(config)
        listener.onAudioTrackReleased(config)
        listener.onSilenceSkipped()

        assertEquals(
            listOf(
                "pos_disc",
                "adv:42",
                "underrun:1024:20:50",
                "skip:true",
                "offload_empty",
                "offload_full",
                "caps",
                "init:48000",
                "release:4096",
                "silence_skipped"
            ),
            events
        )
    }

    @Test
    fun `DiscontinuityThrottle suppresses duplicate warnings within window`() {
        var now = 1_000L
        val throttle = DiscontinuityThrottle(minIntervalMs = 5_000L, clockMs = { now })

        assertTrue(throttle.shouldLog())
        now = 3_000L
        assertFalse(throttle.shouldLog())
        now = 5_999L
        assertFalse(throttle.shouldLog())
        now = 6_000L
        assertTrue(throttle.shouldLog())
    }

    @Test
    fun `formatDiscontinuityMessage reports delta in milliseconds`() {
        val error = AudioSink.UnexpectedDiscontinuityException(1000020374000L, 1000020002489L)
        assertEquals("Audio timestamp discontinuity resynced (371ms)", formatDiscontinuityMessage(error))
    }

    private class RecordingListener(
        private val onError: (Exception) -> Unit
    ) : AudioSink.Listener {
        override fun onPositionDiscontinuity() = Unit
        override fun onUnderrun(bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) = Unit
        override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) = Unit
        override fun onAudioSinkError(audioSinkError: Exception) = onError(audioSinkError)
    }

    private class FakeAudioSink : AudioSink {
        var capturedListener: AudioSink.Listener? = null

        override fun setListener(listener: AudioSink.Listener) {
            this.capturedListener = listener
        }

        override fun supportsFormat(format: Format): Boolean = true
        override fun getFormatSupport(format: Format): Int = AudioSink.SINK_FORMAT_SUPPORTED_DIRECTLY
        override fun getCurrentPositionUs(sourceEnded: Boolean): Long = 0L
        override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) = Unit
        override fun play() = Unit
        override fun handleDiscontinuity() = Unit
        override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean = true
        override fun playToEndOfStream() = Unit
        override fun isEnded(): Boolean = false
        override fun hasPendingData(): Boolean = false
        override fun setPlaybackParameters(playbackParameters: PlaybackParameters) = Unit
        override fun getPlaybackParameters(): PlaybackParameters = PlaybackParameters.DEFAULT
        override fun setSkipSilenceEnabled(skipSilenceEnabled: Boolean) = Unit
        override fun getSkipSilenceEnabled(): Boolean = false
        override fun setAudioAttributes(audioAttributes: AudioAttributes) = Unit
        override fun getAudioAttributes(): AudioAttributes? = null
        override fun setAudioSessionId(audioSessionId: Int) = Unit
        override fun setAuxEffectInfo(auxEffectInfo: androidx.media3.common.AuxEffectInfo) = Unit
        override fun enableTunnelingV21() = Unit
        override fun disableTunneling() = Unit
        override fun setVolume(volume: Float) = Unit
        override fun pause() = Unit
        override fun flush() = Unit
        override fun reset() = Unit
    }
}
