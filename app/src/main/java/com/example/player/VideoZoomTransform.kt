package com.example.player

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Immutable transform state for pinch-to-zoom and drag-to-pan on the video surface.
 * [scale] is applied uniformly to both scaleX and scaleY so the video aspect ratio
 * is strictly preserved without stretching or distortion.
 */
@Immutable
data class VideoZoomState(
    val scale: Float = MIN_ZOOM_SCALE,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
) {
    val isZoomed: Boolean
        get() = scale > ZOOM_ACTIVE_THRESHOLD

    companion object {
        const val MIN_ZOOM_SCALE = 1.0f
        const val MAX_ZOOM_SCALE = 4.0f
        const val DOUBLE_TAP_ZOOM_SCALE = 2.0f
        const val ZOOM_ACTIVE_THRESHOLD = 1.01f
        const val ZOOM_SNAP_RESET_THRESHOLD = 1.04f

        val DEFAULT = VideoZoomState(scale = MIN_ZOOM_SCALE, offsetX = 0f, offsetY = 0f)
    }
}

/**
 * Pure, zero-allocation math helpers for aspect-ratio-preserving video zoom and pan clamping
 * across portrait and landscape orientations.
 */
object VideoZoomMath {

    /**
     * Computes the unzoomed rendered width and height of the video content inside
     * ([containerWidth], [containerHeight]) for the active [aspectRatioMode].
     */
    fun computeRenderedVideoSize(
        containerWidth: Float,
        containerHeight: Float,
        videoWidthPx: Int,
        videoHeightPx: Int,
        aspectRatioMode: AspectRatioMode
    ): Pair<Float, Float> {
        val safeW = containerWidth.coerceAtLeast(1f)
        val safeH = containerHeight.coerceAtLeast(1f)

        val videoAspect = when (aspectRatioMode) {
            AspectRatioMode.RATIO_16_9 -> 16f / 9f
            AspectRatioMode.RATIO_4_3 -> 4f / 3f
            AspectRatioMode.FIT_SCREEN,
            AspectRatioMode.FILL -> return safeW to safeH
            AspectRatioMode.BEST_FIT,
            AspectRatioMode.CENTER -> {
                if (videoWidthPx > 0 && videoHeightPx > 0) {
                    videoWidthPx.toFloat() / videoHeightPx.toFloat()
                } else {
                    16f / 9f
                }
            }
        }

        val containerAspect = safeW / safeH
        return if (videoAspect > containerAspect) {
            // Width-constrained (e.g., 16:9 video in portrait)
            safeW to (safeW / videoAspect)
        } else {
            // Height-constrained (e.g., 4:3 or 9:16 video in landscape)
            (safeH * videoAspect) to safeH
        }
    }

    /**
     * Computes the maximum allowed horizontal and vertical pan offsets from center
     * so the user can inspect every corner of the zoomed video without dragging
     * empty black margins into the viewport.
     */
    fun computeMaxPanBounds(
        scale: Float,
        containerWidth: Float,
        containerHeight: Float,
        videoWidthPx: Int,
        videoHeightPx: Int,
        aspectRatioMode: AspectRatioMode
    ): Pair<Float, Float> {
        if (scale <= VideoZoomState.ZOOM_ACTIVE_THRESHOLD || containerWidth <= 1f || containerHeight <= 1f) {
            return 0f to 0f
        }
        val (renderedW, renderedH) = computeRenderedVideoSize(
            containerWidth = containerWidth,
            containerHeight = containerHeight,
            videoWidthPx = videoWidthPx,
            videoHeightPx = videoHeightPx,
            aspectRatioMode = aspectRatioMode
        )
        val maxPanX = ((renderedW * scale - containerWidth) / 2f).coerceAtLeast(0f)
        val maxPanY = ((renderedH * scale - containerHeight) / 2f).coerceAtLeast(0f)
        return maxPanX to maxPanY
    }

    /**
     * Applies a two-finger pinch gesture ([scaleFactor] around [focusX], [focusY]) combined
     * with simultaneous two-finger pan ([panDx], [panDy]), preserving the focal point under
     * the user's fingers and clamping offsets cleanly inside viewing bounds.
     */
    fun applyPinchZoom(
        current: VideoZoomState,
        scaleFactor: Float,
        focusX: Float,
        focusY: Float,
        panDx: Float,
        panDy: Float,
        containerWidth: Float,
        containerHeight: Float,
        videoWidthPx: Int,
        videoHeightPx: Int,
        aspectRatioMode: AspectRatioMode
    ): VideoZoomState {
        if (!scaleFactor.isFinite() || scaleFactor <= 0f) return current

        val oldScale = current.scale.coerceIn(VideoZoomState.MIN_ZOOM_SCALE, VideoZoomState.MAX_ZOOM_SCALE)
        val newScale = (oldScale * scaleFactor).coerceIn(
            VideoZoomState.MIN_ZOOM_SCALE,
            VideoZoomState.MAX_ZOOM_SCALE
        )
        if (newScale <= VideoZoomState.ZOOM_ACTIVE_THRESHOLD) {
            return VideoZoomState.DEFAULT
        }

        val effectiveFactor = newScale / oldScale
        val centerX = containerWidth * 0.5f
        val centerY = containerHeight * 0.5f
        val focusOffsetX = focusX - centerX
        val focusOffsetY = focusY - centerY

        val rawOffsetX = (current.offsetX - focusOffsetX) * effectiveFactor + focusOffsetX + panDx
        val rawOffsetY = (current.offsetY - focusOffsetY) * effectiveFactor + focusOffsetY + panDy

        val (maxPanX, maxPanY) = computeMaxPanBounds(
            scale = newScale,
            containerWidth = containerWidth,
            containerHeight = containerHeight,
            videoWidthPx = videoWidthPx,
            videoHeightPx = videoHeightPx,
            aspectRatioMode = aspectRatioMode
        )

        return VideoZoomState(
            scale = newScale,
            offsetX = rawOffsetX.coerceIn(-maxPanX, maxPanX),
            offsetY = rawOffsetY.coerceIn(-maxPanY, maxPanY)
        )
    }

    /**
     * Applies a touch pan delta ([panDx], [panDy]) while zoomed in, clamped strictly to the
     * scaled video edges.
     */
    fun applyPan(
        current: VideoZoomState,
        panDx: Float,
        panDy: Float,
        containerWidth: Float,
        containerHeight: Float,
        videoWidthPx: Int,
        videoHeightPx: Int,
        aspectRatioMode: AspectRatioMode
    ): VideoZoomState {
        if (!current.isZoomed) return VideoZoomState.DEFAULT

        val (maxPanX, maxPanY) = computeMaxPanBounds(
            scale = current.scale,
            containerWidth = containerWidth,
            containerHeight = containerHeight,
            videoWidthPx = videoWidthPx,
            videoHeightPx = videoHeightPx,
            aspectRatioMode = aspectRatioMode
        )

        return current.copy(
            offsetX = (current.offsetX + panDx).coerceIn(-maxPanX, maxPanX),
            offsetY = (current.offsetY + panDy).coerceIn(-maxPanY, maxPanY)
        )
    }

    /**
     * Toggles between normal fit-to-screen view (1.0x) and zoomed view (2.0x) anchored
     * around the tapped point ([tapX], [tapY]).
     */
    fun toggleDoubleTapZoom(
        current: VideoZoomState,
        tapX: Float,
        tapY: Float,
        containerWidth: Float,
        containerHeight: Float,
        videoWidthPx: Int,
        videoHeightPx: Int,
        aspectRatioMode: AspectRatioMode,
        targetZoomScale: Float = VideoZoomState.DOUBLE_TAP_ZOOM_SCALE
    ): VideoZoomState {
        if (current.isZoomed) {
            return VideoZoomState.DEFAULT
        }
        return applyPinchZoom(
            current = VideoZoomState.DEFAULT,
            scaleFactor = targetZoomScale,
            focusX = tapX,
            focusY = tapY,
            panDx = 0f,
            panDy = 0f,
            containerWidth = containerWidth,
            containerHeight = containerHeight,
            videoWidthPx = videoWidthPx,
            videoHeightPx = videoHeightPx,
            aspectRatioMode = aspectRatioMode
        )
    }

    /**
     * Re-clamps zoom offsets after an orientation change (portrait <-> landscape) or video
     * resolution update so the zoomed frame never drifts out of bounds.
     */
    fun reclampForContainer(
        current: VideoZoomState,
        containerWidth: Float,
        containerHeight: Float,
        videoWidthPx: Int,
        videoHeightPx: Int,
        aspectRatioMode: AspectRatioMode
    ): VideoZoomState {
        if (!current.isZoomed) return VideoZoomState.DEFAULT
        val (maxPanX, maxPanY) = computeMaxPanBounds(
            scale = current.scale,
            containerWidth = containerWidth,
            containerHeight = containerHeight,
            videoWidthPx = videoWidthPx,
            videoHeightPx = videoHeightPx,
            aspectRatioMode = aspectRatioMode
        )
        return current.copy(
            offsetX = current.offsetX.coerceIn(-maxPanX, maxPanX),
            offsetY = current.offsetY.coerceIn(-maxPanY, maxPanY)
        )
    }

    /**
     * Snaps near-1.0x pinch releases back to exact fit-to-screen (1.0x, 0, 0).
     */
    fun finalizeAfterPinch(current: VideoZoomState): VideoZoomState {
        return if (current.scale <= VideoZoomState.ZOOM_SNAP_RESET_THRESHOLD) {
            VideoZoomState.DEFAULT
        } else {
            current
        }
    }

    /**
     * Formats zoom magnification cleanly for HUD pills (e.g., "1.0x", "2.4x").
     */
    fun formatZoomLabel(scale: Float): String {
        val clamped = scale.coerceIn(VideoZoomState.MIN_ZOOM_SCALE, VideoZoomState.MAX_ZOOM_SCALE)
        val tenths = (clamped * 10f).roundToInt() / 10f
        return if (abs(tenths - 1f) < 0.05f) {
            "1.0x"
        } else {
            String.format(Locale.US, "%.1fx", tenths)
        }
    }
}
