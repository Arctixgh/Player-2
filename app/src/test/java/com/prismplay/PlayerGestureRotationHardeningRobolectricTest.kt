package com.prismplay

import android.content.pm.ActivityInfo
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.prismplay.player.AspectRatioMode
import com.prismplay.player.PlayerGestureOverlay
import com.prismplay.player.VideoZoomMath
import com.prismplay.player.VideoZoomState
import com.prismplay.player.resolveRotationLockOrientation
import com.prismplay.ui.theme.ApexPlayerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerGestureRotationHardeningRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `rotation lock helper preserves default orientation and manual rotateScreen`() {
        // Initial unlocked mount must not clobber DefaultOrientationMode
        assertNull(
            resolveRotationLockOrientation(
                previousLocked = null,
                isLocked = false,
                skipUnlockReset = false
            )
        )
        // Explicit lock always locks current orientation
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_LOCKED,
            resolveRotationLockOrientation(
                previousLocked = false,
                isLocked = true,
                skipUnlockReset = false
            )
        )
        // Rotate while locked unlocks without overwriting requestedOrientation back to UNSPECIFIED
        assertNull(
            resolveRotationLockOrientation(
                previousLocked = true,
                isLocked = false,
                skipUnlockReset = true
            )
        )
        // Normal unlock returns to sensor-driven auto-rotate
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            resolveRotationLockOrientation(
                previousLocked = true,
                isLocked = false,
                skipUnlockReset = false
            )
        )
    }

    @Test
    fun `zoom math preserves valid state during transient zero-size rotation frames and rejects NaN`() {
        val zoomed = VideoZoomState(scale = 2.2f, offsetX = 120f, offsetY = -40f)

        // Transient 0x0 container during rotation must not wipe valid offsets
        assertEquals(
            zoomed,
            VideoZoomMath.reclampForContainer(
                current = zoomed,
                containerWidth = 0f,
                containerHeight = 0f,
                videoWidthPx = 1920,
                videoHeightPx = 1080,
                aspectRatioMode = AspectRatioMode.BEST_FIT
            )
        )

        // Non-finite pinch deltas / focus coordinates never poison state with NaN
        val pinched = VideoZoomMath.applyPinchZoom(
            current = zoomed,
            scaleFactor = 1.1f,
            focusX = Float.NaN,
            focusY = Float.POSITIVE_INFINITY,
            panDx = Float.NaN,
            panDy = Float.NEGATIVE_INFINITY,
            containerWidth = 2340f,
            containerHeight = 1080f,
            videoWidthPx = 1920,
            videoHeightPx = 1080,
            aspectRatioMode = AspectRatioMode.BEST_FIT
        )
        assertTrue(pinched.scale.isFinite())
        assertTrue(pinched.offsetX.isFinite())
        assertTrue(pinched.offsetY.isFinite())

        // Non-finite scale safely resets to default fit
        assertEquals(
            VideoZoomState.DEFAULT,
            VideoZoomMath.reclampForContainer(
                current = VideoZoomState(scale = Float.NaN, offsetX = 50f, offsetY = 50f),
                containerWidth = 1080f,
                containerHeight = 2340f,
                videoWidthPx = 1920,
                videoHeightPx = 1080,
                aspectRatioMode = AspectRatioMode.BEST_FIT
            )
        )
        assertEquals(
            VideoZoomState.DEFAULT,
            VideoZoomMath.finalizeAfterPinch(VideoZoomState(scale = Float.NaN))
        )
    }

    @Test
    @Config(qualifiers = "w640dp-h360dp-xhdpi")
    fun `landscape zoom reset pill stays visible above compact bottom dock`() {
        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PlayerGestureOverlay(
                        isLocked = false,
                        isPlaying = true,
                        currentPositionMs = 30_000L,
                        durationMs = 120_000L,
                        isTemporarySpeedActive = false,
                        temporarySpeedValue = 2.0f,
                        volumePercent = 0.8f,
                        brightnessPercent = 0.5f,
                        seekStepSec = 10,
                        enableBrightnessGesture = true,
                        enableVolumeGesture = true,
                        enableSeekGesture = true,
                        enableZoomGesture = true,
                        zoomScale = 2.0f,
                        controlsVisible = true,
                        onToggleControls = {},
                        onDoubleTapSeek = {},
                        onDoubleTapPlayPause = {},
                        onTemporarySpeed = {},
                        onAdjustBrightness = {},
                        onAdjustVolume = {},
                        onSeekConfirm = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val overlayBounds = composeRule.onNodeWithTag("gesture_overlay")
            .getUnclippedBoundsInRoot()
        val resetBounds = composeRule.onNodeWithTag("player_zoom_reset_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        val bottomGap = overlayBounds.bottom - resetBounds.bottom
        assertTrue(
            "Landscape zoom reset pill should sit comfortably above compact dock (gap ~$bottomGap)",
            bottomGap >= 76.dp && bottomGap <= 104.dp
        )
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun `action cancel during seek drag and iptv swipe aborts without committing`() {
        var seekConfirmedCount = 0
        var channelUpCount = 0
        var channelDownCount = 0
        val rootViewRef = arrayOfNulls<android.view.View>(1)

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { ctx -> android.view.View(ctx).also { rootViewRef[0] = it } },
                        modifier = Modifier.fillMaxSize()
                    )
                    PlayerGestureOverlay(
                        isLocked = false,
                        isPlaying = true,
                        currentPositionMs = 30_000L,
                        durationMs = 120_000L,
                        isTemporarySpeedActive = false,
                        temporarySpeedValue = 2.0f,
                        volumePercent = 0.8f,
                        brightnessPercent = 0.5f,
                        seekStepSec = 10,
                        enableBrightnessGesture = true,
                        enableVolumeGesture = true,
                        enableSeekGesture = true,
                        enableZoomGesture = true,
                        isIptvLiveSession = true,
                        enableIptvChannelSwipe = true,
                        iptvHasNextChannel = true,
                        iptvHasPreviousChannel = true,
                        onToggleControls = {},
                        onDoubleTapSeek = {},
                        onDoubleTapPlayPause = {},
                        onTemporarySpeed = {},
                        onAdjustBrightness = {},
                        onAdjustVolume = {},
                        onSeekConfirm = { seekConfirmedCount++ },
                        onIptvChannelUp = { channelUpCount++ },
                        onIptvChannelDown = { channelDownCount++ }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val view = rootViewRef[0]!!.rootView
        val t0 = SystemClock.uptimeMillis()

        // Horizontal seek drag canceled mid-way must NOT call onSeekConfirm
        val downSeek = MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, 540f, 900f, 0)
        val moveSeek = MotionEvent.obtain(t0, t0 + 30L, MotionEvent.ACTION_MOVE, 860f, 900f, 0)
        val cancelSeek = MotionEvent.obtain(t0, t0 + 60L, MotionEvent.ACTION_CANCEL, 860f, 900f, 0)
        composeRule.runOnUiThread {
            view.dispatchTouchEvent(downSeek)
            view.dispatchTouchEvent(moveSeek)
            view.dispatchTouchEvent(cancelSeek)
        }
        composeRule.waitForIdle()
        downSeek.recycle(); moveSeek.recycle(); cancelSeek.recycle()

        // Vertical IPTV channel swipe canceled mid-way must NOT switch channels
        val t1 = SystemClock.uptimeMillis()
        val downCh = MotionEvent.obtain(t1, t1, MotionEvent.ACTION_DOWN, 540f, 1100f, 0)
        val moveCh = MotionEvent.obtain(t1, t1 + 30L, MotionEvent.ACTION_MOVE, 540f, 700f, 0)
        val cancelCh = MotionEvent.obtain(t1, t1 + 60L, MotionEvent.ACTION_CANCEL, 540f, 700f, 0)
        composeRule.runOnUiThread {
            view.dispatchTouchEvent(downCh)
            view.dispatchTouchEvent(moveCh)
            view.dispatchTouchEvent(cancelCh)
        }
        composeRule.waitForIdle()
        downCh.recycle(); moveCh.recycle(); cancelCh.recycle()

        assertEquals("Canceled seek drag must not commit seek", 0, seekConfirmedCount)
        assertEquals("Canceled IPTV swipe must not trigger channel up", 0, channelUpCount)
        assertEquals("Canceled IPTV swipe must not trigger channel down", 0, channelDownCount)
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi")
    fun `two taps far apart vertically do not trigger false double tap seek`() {
        var doubleTapSeekCount = 0
        val rootViewRef = arrayOfNulls<android.view.View>(1)

        composeRule.setContent {
            ApexPlayerTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        factory = { ctx -> android.view.View(ctx).also { rootViewRef[0] = it } },
                        modifier = Modifier.fillMaxSize()
                    )
                    PlayerGestureOverlay(
                        isLocked = false,
                        isPlaying = true,
                        currentPositionMs = 30_000L,
                        durationMs = 120_000L,
                        isTemporarySpeedActive = false,
                        temporarySpeedValue = 2.0f,
                        volumePercent = 0.8f,
                        brightnessPercent = 0.5f,
                        seekStepSec = 10,
                        enableBrightnessGesture = true,
                        enableVolumeGesture = true,
                        enableSeekGesture = true,
                        onToggleControls = {},
                        onDoubleTapSeek = { doubleTapSeekCount++ },
                        onDoubleTapPlayPause = {},
                        onTemporarySpeed = {},
                        onAdjustBrightness = {},
                        onAdjustVolume = {},
                        onSeekConfirm = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val view = rootViewRef[0]!!.rootView
        val t0 = SystemClock.uptimeMillis()
        // First tap near top-left, second tap near bottom-left within 150ms
        val down1 = MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, 180f, 300f, 0)
        val up1 = MotionEvent.obtain(t0, t0 + 20L, MotionEvent.ACTION_UP, 180f, 300f, 0)
        val down2 = MotionEvent.obtain(t0, t0 + 120L, MotionEvent.ACTION_DOWN, 180f, 1600f, 0)
        val up2 = MotionEvent.obtain(t0, t0 + 140L, MotionEvent.ACTION_UP, 180f, 1600f, 0)
        composeRule.runOnUiThread {
            view.dispatchTouchEvent(down1)
            view.dispatchTouchEvent(up1)
            view.dispatchTouchEvent(down2)
            view.dispatchTouchEvent(up2)
        }
        composeRule.waitForIdle()
        down1.recycle(); up1.recycle(); down2.recycle(); up2.recycle()

        assertEquals(0, doubleTapSeekCount)
    }
}
