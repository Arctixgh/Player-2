package com.example.player

import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.example.ui.theme.SubtitleFontOption

/**
 * Parses a subtitle hex color string (supports `#RRGGBB` and `#AARRGGBB`).
 */
internal fun parseSubtitleColor(hex: String, fallback: Color): Color {
    return try {
        Color(AndroidColor.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

/**
 * Resolves the text shadow corresponding to the configured subtitle edge style.
 */
internal fun resolveSubtitleEdgeShadow(edgeType: String): Shadow? {
    return when {
        edgeType.equals("DROP_SHADOW", ignoreCase = true) -> Shadow(
            color = Color.Black.copy(alpha = 0.9f),
            offset = Offset(3f, 3f),
            blurRadius = 4f
        )
        edgeType.equals("NONE", ignoreCase = true) -> null
        else -> Shadow( // OUTLINE
            color = Color.Black.copy(alpha = 0.95f),
            offset = Offset(0f, 0f),
            blurRadius = 6f
        )
    }
}

/**
 * Converts Media3 cue text sequences into a Compose [AnnotatedString] while preserving inline
 * bold, italic, and underline spans (e.g., from SRT `<i>`/`<b>`/`<u>` or WebVTT cues) without
 * letting cue-embedded font sizes or colors override the user's custom subtitle appearance.
 */
internal fun buildStyledSubtitleText(cues: List<CharSequence>): AnnotatedString {
    val nonBlank = cues.filter { it.isNotBlank() }
    if (nonBlank.isEmpty()) return AnnotatedString("")
    return buildAnnotatedString {
        nonBlank.forEachIndexed { index, cueSeq ->
            if (index > 0) append('\n')
            val startOffset = length
            append(cueSeq.toString())
            if (cueSeq is Spanned) {
                val styleSpans = cueSeq.getSpans(0, cueSeq.length, StyleSpan::class.java)
                for (span in styleSpans) {
                    val spanStart = (startOffset + cueSeq.getSpanStart(span)).coerceIn(startOffset, length)
                    val spanEnd = (startOffset + cueSeq.getSpanEnd(span)).coerceIn(spanStart, length)
                    if (spanStart < spanEnd) {
                        val isBold = (span.style and Typeface.BOLD) != 0
                        val isItalic = (span.style and Typeface.ITALIC) != 0
                        if (isBold || isItalic) {
                            addStyle(
                                style = SpanStyle(
                                    fontWeight = if (isBold) FontWeight.Black else null,
                                    fontStyle = if (isItalic) FontStyle.Italic else null
                                ),
                                start = spanStart,
                                end = spanEnd
                            )
                        }
                    }
                }
                val underlineSpans = cueSeq.getSpans(0, cueSeq.length, UnderlineSpan::class.java)
                for (span in underlineSpans) {
                    val spanStart = (startOffset + cueSeq.getSpanStart(span)).coerceIn(startOffset, length)
                    val spanEnd = (startOffset + cueSeq.getSpanEnd(span)).coerceIn(spanStart, length)
                    if (spanStart < spanEnd) {
                        addStyle(
                            style = SpanStyle(textDecoration = TextDecoration.Underline),
                            start = spanStart,
                            end = spanEnd
                        )
                    }
                }
            }
        }
    }
}

/**
 * Unified custom subtitle overlay shared by Portrait and Fullscreen Landscape playback modes.
 * Never used inside Picture-in-Picture (which intentionally preserves Media3's compact white-on-black cues).
 */
@Composable
fun PlayerSubtitleOverlay(
    text: String,
    styledText: AnnotatedString? = null,
    fontSizeSp: Int,
    textColorHex: String,
    backgroundColorHex: String,
    edgeType: String,
    position: String,
    subtitleFontId: String,
    controlsVisible: Boolean,
    isLandscape: Boolean,
    modifier: Modifier = Modifier
) {
    val subFontOption = SubtitleFontOption.fromId(subtitleFontId)
    val fgColor = parseSubtitleColor(textColorHex, Color.White)
    val bgColor = parseSubtitleColor(backgroundColorHex, Color(0xCC080A10))
    val textShadow = resolveSubtitleEdgeShadow(edgeType)
    val effectiveSizeSp = fontSizeSp.coerceIn(10, 48)

    val isTop = position.equals("TOP", ignoreCase = true)
    val isCenter = position.equals("CENTER", ignoreCase = true)

    val animatedBottomPadding by animateDpAsState(
        targetValue = when {
            isTop || isCenter -> 16.dp
            controlsVisible && isLandscape -> 116.dp
            controlsVisible -> 128.dp
            isLandscape -> 20.dp
            else -> 28.dp
        },
        animationSpec = tween(durationMillis = 220),
        label = "playerSubtitleBottomPadding"
    )

    val animatedTopPadding by animateDpAsState(
        targetValue = when {
            !isTop -> 16.dp
            controlsVisible && isLandscape -> 68.dp
            else -> 72.dp
        },
        animationSpec = tween(durationMillis = 220),
        label = "playerSubtitleTopPadding"
    )

    val boxAlignment = when {
        isTop -> Alignment.TopCenter
        isCenter -> Alignment.Center
        else -> Alignment.BottomCenter
    }

    val renderedAnnotated = styledText?.takeIf { it.text == text } ?: AnnotatedString(text)

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = if (isLandscape) 24.dp else 20.dp,
                end = if (isLandscape) 24.dp else 20.dp,
                bottom = animatedBottomPadding,
                top = animatedTopPadding
            )
            .testTag("player_subtitle_container"),
        contentAlignment = boxAlignment
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = if (isLandscape) 680.dp else 560.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bgColor)
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("player_subtitle_pill")
        ) {
            Text(
                text = renderedAnnotated,
                color = fgColor,
                fontSize = effectiveSizeSp.sp,
                lineHeight = (effectiveSizeSp * 1.35f).sp,
                fontFamily = subFontOption.fontFamily,
                fontWeight = subFontOption.fontWeight,
                textAlign = TextAlign.Center,
                style = textShadow?.let { TextStyle(shadow = it) } ?: TextStyle.Default,
                modifier = Modifier.testTag("player_subtitle_text")
            )
        }
    }
}

/**
 * Configures Media3's internal [SubtitleView]:
 * - In Picture-in-Picture (`isInPiP = true`), keeps native compact white text on dark background visible
 *   without applying user's large/colorful Portrait or Fullscreen styles.
 * - In Portrait & Fullscreen Landscape (`isInPiP = false`), hides native [SubtitleView] for text cues
 *   so [PlayerSubtitleOverlay] renders identically across orientations (keeping [SubtitleView] visible
 *   only when bitmap-only PGS/DVB/VobSub cues are active).
 */
@OptIn(UnstableApi::class)
internal fun configurePlayerViewSubtitles(
    subtitleView: SubtitleView?,
    isInPiP: Boolean,
    hasBitmapOnlyCues: Boolean
) {
    subtitleView?.apply {
        if (isInPiP) {
            setApplyEmbeddedStyles(true)
            setApplyEmbeddedFontSizes(true)
            setStyle(
                CaptionStyleCompat(
                    AndroidColor.WHITE,
                    AndroidColor.argb(204, 0, 0, 0),
                    AndroidColor.TRANSPARENT,
                    CaptionStyleCompat.EDGE_TYPE_NONE,
                    AndroidColor.BLACK,
                    Typeface.DEFAULT
                )
            )
            setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(16, 8, 16, 12)
            visibility = View.VISIBLE
        } else {
            setApplyEmbeddedStyles(false)
            setApplyEmbeddedFontSizes(false)
            visibility = if (hasBitmapOnlyCues) View.VISIBLE else View.GONE
        }
    }
}

