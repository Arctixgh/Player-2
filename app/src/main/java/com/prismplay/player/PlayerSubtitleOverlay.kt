package com.prismplay.player

import android.content.Context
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.prismplay.data.preferences.PipSubtitleStyle
import com.prismplay.ui.theme.SubtitleFontOption
import com.prismplay.ui.theme.resolveSubtitleTypeface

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
 * Parses a subtitle hex color string and optionally applies an explicit [opacityPercent] (0..100).
 */
internal fun parseSubtitleColorWithOpacity(
    hex: String,
    opacityPercent: Int?,
    fallback: Color
): Color {
    val base = parseSubtitleColor(hex, fallback)
    return if (opacityPercent != null) {
        base.copy(alpha = (opacityPercent.coerceIn(0, 100) / 100f))
    } else {
        base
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
 * Determines whether bold stroke reinforcement should backstop Compose/Skia font weight synthesis.
 * Static weight-400 TTFs lack native bold glyphs, and when a user explicitly selects Bold weight in
 * PiP or main subtitles we reinforce even display fonts so Normal vs Bold stays visibly distinct.
 */
internal fun shouldReinforceSubtitleBoldStroke(
    fontOption: SubtitleFontOption,
    effectiveFontWeight: FontWeight,
    fontWeightOverride: FontWeight?
): Boolean {
    if (effectiveFontWeight < FontWeight.SemiBold) return false
    return fontOption.isStaticRegularTtf || (fontWeightOverride != null && fontWeightOverride >= FontWeight.Bold)
}

/**
 * Shared subtitle text renderer used across live Portrait, Fullscreen Landscape, Picture-in-Picture,
 * and Settings/Sheet previews. Combines [FontSynthesis.All] with an optional crisp stroke pass so
 * SemiBold/Bold/Black weights visibly thicken glyphs across all single-weight TTF fonts on all OEMs.
 */
@Composable
fun SubtitleStyledText(
    text: AnnotatedString,
    color: Color,
    fontSizeSp: Float,
    lineHeightSp: Float,
    fontOption: SubtitleFontOption,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier,
    textShadow: Shadow? = null,
    textAlign: TextAlign = TextAlign.Center,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    reinforceBoldStroke: Boolean = false,
    boldStrokeTag: String? = null
) {
    val density = LocalDensity.current
    val strokeMultiplier = when {
        fontWeight >= FontWeight.Black -> 0.055f
        fontWeight >= FontWeight.Bold -> 0.042f
        else -> 0.024f
    }
    val strokePx = with(density) { (fontSizeSp * strokeMultiplier).sp.toPx() }.coerceIn(0.6f, 4.5f)

    Box(contentAlignment = Alignment.Center) {
        if (reinforceBoldStroke) {
            Text(
                text = text,
                color = color,
                fontSize = fontSizeSp.sp,
                lineHeight = lineHeightSp.sp,
                fontFamily = fontOption.fontFamily,
                fontWeight = fontWeight,
                textAlign = textAlign,
                maxLines = maxLines,
                overflow = overflow,
                style = TextStyle(
                    fontSynthesis = FontSynthesis.All,
                    drawStyle = Stroke(
                        width = strokePx,
                        join = StrokeJoin.Round
                    )
                ),
                modifier = if (boldStrokeTag != null) Modifier.testTag(boldStrokeTag) else Modifier
            )
        }
        Text(
            text = text,
            color = color,
            fontSize = fontSizeSp.sp,
            lineHeight = lineHeightSp.sp,
            fontFamily = fontOption.fontFamily,
            fontWeight = fontWeight,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            style = textShadow?.let {
                TextStyle(fontSynthesis = FontSynthesis.All, shadow = it)
            } ?: TextStyle(fontSynthesis = FontSynthesis.All),
            modifier = modifier
        )
    }
}

/**
 * Unified custom subtitle overlay shared by Portrait, Fullscreen Landscape, and Picture-in-Picture modes.
 * When [compactPipMode] is enabled, adapts margins, pill padding, and responsive width constraints
 * for small PiP windows without modifying main-player subtitle styling.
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
    modifier: Modifier = Modifier,
    fontWeightOverride: FontWeight? = null,
    backgroundOpacityPercent: Int? = null,
    compactPipMode: Boolean = false
) {
    val subFontOption = SubtitleFontOption.fromId(subtitleFontId)
    val fgColor = parseSubtitleColor(textColorHex, Color.White)
    val bgColor = parseSubtitleColorWithOpacity(
        hex = backgroundColorHex,
        opacityPercent = backgroundOpacityPercent,
        fallback = if (compactPipMode) Color(0xCC000000) else Color(0xCC080A10)
    )
    val textShadow = resolveSubtitleEdgeShadow(edgeType)
    val effectiveSizeSp = if (compactPipMode) fontSizeSp.coerceIn(9, 20) else fontSizeSp.coerceIn(10, 48)
    val effectiveFontWeight = fontWeightOverride ?: subFontOption.fontWeight
    val reinforceBoldStroke = shouldReinforceSubtitleBoldStroke(
        fontOption = subFontOption,
        effectiveFontWeight = effectiveFontWeight,
        fontWeightOverride = fontWeightOverride
    )

    val isTop = position.equals("TOP", ignoreCase = true)
    val isCenter = position.equals("CENTER", ignoreCase = true)

    val animatedBottomPadding by animateDpAsState(
        targetValue = when {
            compactPipMode -> if (isTop || isCenter) 6.dp else 10.dp
            isTop || isCenter -> 16.dp
            controlsVisible && isLandscape -> 116.dp
            controlsVisible -> 128.dp
            isLandscape -> 20.dp
            else -> 28.dp
        },
        animationSpec = tween(durationMillis = if (compactPipMode) 120 else 220),
        label = "playerSubtitleBottomPadding"
    )

    val animatedTopPadding by animateDpAsState(
        targetValue = when {
            compactPipMode -> if (isTop) 8.dp else 6.dp
            !isTop -> 16.dp
            controlsVisible && isLandscape -> 68.dp
            else -> 72.dp
        },
        animationSpec = tween(durationMillis = if (compactPipMode) 120 else 220),
        label = "playerSubtitleTopPadding"
    )

    val boxAlignment = when {
        isTop -> Alignment.TopCenter
        isCenter -> Alignment.Center
        else -> Alignment.BottomCenter
    }

    val renderedAnnotated = styledText?.takeIf { it.text == text } ?: AnnotatedString(text)

    if (compactPipMode) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .padding(
                    start = 8.dp,
                    end = 8.dp,
                    bottom = animatedBottomPadding,
                    top = animatedTopPadding
                )
                .testTag("pip_subtitle_container"),
            contentAlignment = boxAlignment
        ) {
            val availableWidth = (maxWidth - 4.dp).coerceAtLeast(80.dp)
            val responsiveScale = (maxWidth.value / 240f).coerceIn(0.85f, 1.15f)
            val scaledSp = (effectiveSizeSp * responsiveScale).coerceIn(8.5f, 22f)
            val cornerRadius = if (maxWidth < 180.dp) 5.dp else 7.dp
            val maxLines = if (maxHeight < 120.dp) 2 else 3

            Box(
                modifier = Modifier
                    .widthIn(max = availableWidth)
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(bgColor)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("pip_subtitle_pill")
            ) {
                SubtitleStyledText(
                    text = renderedAnnotated,
                    color = fgColor,
                    fontSizeSp = scaledSp,
                    lineHeightSp = scaledSp * 1.28f,
                    fontOption = subFontOption,
                    fontWeight = effectiveFontWeight,
                    textAlign = TextAlign.Center,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                    textShadow = textShadow,
                    reinforceBoldStroke = reinforceBoldStroke,
                    boldStrokeTag = "pip_subtitle_bold_stroke",
                    modifier = Modifier.testTag("pip_subtitle_text")
                )
            }
        }
    } else {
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
                SubtitleStyledText(
                    text = renderedAnnotated,
                    color = fgColor,
                    fontSizeSp = effectiveSizeSp.toFloat(),
                    lineHeightSp = effectiveSizeSp * 1.35f,
                    fontOption = subFontOption,
                    fontWeight = effectiveFontWeight,
                    textAlign = TextAlign.Center,
                    textShadow = textShadow,
                    reinforceBoldStroke = reinforceBoldStroke,
                    boldStrokeTag = "player_subtitle_bold_stroke",
                    modifier = Modifier.testTag("player_subtitle_text")
                )
            }
        }
    }
}

/**
 * Shared PiP subtitle overlay driven exclusively by [PipSubtitleStyle] so both system OS PiP
 * ([NativePipVideoView]) and the draggable in-app floating PiP window render identically and
 * remain completely isolated from main player subtitle preferences.
 */
@Composable
fun PipSubtitleOverlayHost(
    text: String,
    styledText: AnnotatedString? = null,
    pipStyle: PipSubtitleStyle,
    modifier: Modifier = Modifier
) {
    if (text.isBlank()) return
    PlayerSubtitleOverlay(
        text = text,
        styledText = styledText,
        fontSizeSp = pipStyle.fontSizeSp,
        textColorHex = pipStyle.textColorHex,
        backgroundColorHex = pipStyle.backgroundColorHex,
        backgroundOpacityPercent = pipStyle.backgroundOpacityPercent,
        edgeType = pipStyle.edgeType,
        position = pipStyle.position,
        subtitleFontId = pipStyle.subtitleFontId,
        fontWeightOverride = pipStyle.effectiveComposeFontWeight(),
        controlsVisible = false,
        isLandscape = false,
        compactPipMode = true,
        modifier = modifier
    )
}

/**
 * Configures Media3's internal [SubtitleView]:
 * - In Picture-in-Picture (`isInPiP = true`), applies [pipStyle] (defaulting to classic compact
 *   white text on 80%-opacity black background at 11sp Normal weight) and hides native [SubtitleView]
 *   only when [useComposeOverlayInPiP] is true so text cues are drawn cleanly without duplication.
 * - In Portrait & Fullscreen Landscape (`isInPiP = false`), hides native [SubtitleView] for text cues
 *   so [PlayerSubtitleOverlay] renders identically across orientations (keeping [SubtitleView] visible
 *   only when bitmap-only PGS/DVB/VobSub cues are active).
 */
@OptIn(UnstableApi::class)
internal fun configurePlayerViewSubtitles(
    subtitleView: SubtitleView?,
    isInPiP: Boolean,
    hasBitmapOnlyCues: Boolean,
    pipStyle: PipSubtitleStyle = PipSubtitleStyle.DEFAULT,
    context: Context? = subtitleView?.context,
    useComposeOverlayInPiP: Boolean = false
) {
    subtitleView?.apply {
        if (isInPiP) {
            val edgeMode = when {
                pipStyle.edgeType.equals("OUTLINE", ignoreCase = true) ->
                    CaptionStyleCompat.EDGE_TYPE_OUTLINE
                pipStyle.edgeType.equals("DROP_SHADOW", ignoreCase = true) ->
                    CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
                else -> CaptionStyleCompat.EDGE_TYPE_NONE
            }
            val resolvedTypeface = if (context != null) {
                resolveSubtitleTypeface(
                    context = context,
                    fontId = pipStyle.subtitleFontId,
                    isBold = pipStyle.isBoldWeight
                )
            } else {
                if (pipStyle.isBoldWeight) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            setApplyEmbeddedStyles(false)
            setApplyEmbeddedFontSizes(false)
            setStyle(
                CaptionStyleCompat(
                    pipStyle.resolvedTextColorInt(),
                    pipStyle.resolvedBackgroundColorInt(),
                    AndroidColor.TRANSPARENT,
                    edgeMode,
                    AndroidColor.BLACK,
                    resolvedTypeface
                )
            )
            setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, pipStyle.fontSizeSp.toFloat())
            setPadding(16, 8, 16, 12)
            visibility = if (useComposeOverlayInPiP && !hasBitmapOnlyCues) View.GONE else View.VISIBLE
        } else {
            setApplyEmbeddedStyles(false)
            setApplyEmbeddedFontSizes(false)
            visibility = if (hasBitmapOnlyCues) View.VISIBLE else View.GONE
        }
    }
}
