package com.prismplay

import android.content.Context
import android.net.Uri
import androidx.media3.common.MimeTypes
import androidx.test.core.app.ApplicationProvider
import com.prismplay.player.ApexPlayerManager
import com.prismplay.player.SubtitleTrackItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubtitleTrackAndPersistenceRobolectricTest {

    @Test
    fun `subtitle track switching and external SRT attachment preserve subtitle font size and delay`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ApexPlayerManager(context)
        try {
            manager.setSubtitleFontSize(26)
            manager.adjustSubtitleDelay(150L)
            assertEquals(26, manager.uiState.value.subtitleFontSizeSp)
            assertEquals(150L, manager.uiState.value.subtitleDelayMs)

            // Switching subtitles Off clears any stale cue immediately without resetting font size or delay
            manager.selectSubtitleTrack(null)
            assertEquals("", manager.uiState.value.currentSubtitleText)
            assertNull(manager.uiState.value.currentSubtitleStyledText)
            assertFalse(manager.uiState.value.hasBitmapSubtitleCues)
            assertEquals(26, manager.uiState.value.subtitleFontSizeSp)
            assertEquals(150L, manager.uiState.value.subtitleDelayMs)

            // Attaching external SRT builds media item without resetting delay or font size
            manager.playMedia(
                uriString = "https://example.com/video.mp4",
                title = "Movie"
            )
            manager.addExternalSubtitle(Uri.parse("https://example.com/movie.srt"))
            val subConfigs = manager.player.currentMediaItem?.localConfiguration?.subtitleConfigurations
            assertEquals(1, subConfigs?.size)
            assertEquals(MimeTypes.APPLICATION_SUBRIP, subConfigs?.first()?.mimeType)
            assertEquals(150L, manager.uiState.value.subtitleDelayMs)
            assertEquals(26, manager.uiState.value.subtitleFontSizeSp)

            // Non-matching track switch preserves state safely
            manager.selectSubtitleTrack(SubtitleTrackItem("sub_0_0", "English", "en", false))
            assertEquals(26, manager.uiState.value.subtitleFontSizeSp)
        } finally {
            manager.release()
        }
    }
}
