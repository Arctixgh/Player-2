package com.example.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.example.R

val OutfitFontFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold),
    Font(R.font.outfit, FontWeight.Black)
)

val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val SpaceGroteskFontFamily = OutfitFontFamily

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold),
    Font(R.font.jetbrains_mono, FontWeight.Black)
)

// Dedicated bold subtitle font families
val ArchivoBlackFontFamily = FontFamily(Font(R.font.archivo_black, FontWeight.Black))
val PaytoneOneFontFamily = FontFamily(Font(R.font.paytone_one, FontWeight.Black))
val RussoOneFontFamily = FontFamily(Font(R.font.russo_one, FontWeight.Bold))
val PassionOneFontFamily = FontFamily(Font(R.font.passion_one, FontWeight.Bold))
val AntonFontFamily = FontFamily(Font(R.font.anton, FontWeight.Black))
val LilitaOneFontFamily = FontFamily(Font(R.font.lilita_one, FontWeight.Black))

enum class SubtitleFontOption(
    val id: String,
    val label: String,
    val fontFamily: FontFamily,
    val fontWeight: FontWeight,
    val fontResId: Int?
) {
    SYSTEM_BOLD("SYSTEM_BOLD", "Sans Bold", FontFamily.SansSerif, FontWeight.ExtraBold, null),
    ARCHIVO_BLACK("ARCHIVO_BLACK", "Archivo Black", ArchivoBlackFontFamily, FontWeight.Black, R.font.archivo_black),
    PAYTONE_ONE("PAYTONE_ONE", "Paytone Bold", PaytoneOneFontFamily, FontWeight.Black, R.font.paytone_one),
    RUSSO_ONE("RUSSO_ONE", "Russo Bold", RussoOneFontFamily, FontWeight.Bold, R.font.russo_one),
    PASSION_ONE("PASSION_ONE", "Passion Bold", PassionOneFontFamily, FontWeight.Bold, R.font.passion_one),
    ANTON("ANTON", "Anton Heavy", AntonFontFamily, FontWeight.Black, R.font.anton),
    LILITA_ONE("LILITA_ONE", "Lilita Bold", LilitaOneFontFamily, FontWeight.Black, R.font.lilita_one);

    companion object {
        fun fromId(id: String?): SubtitleFontOption {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SYSTEM_BOLD
        }
    }
}

fun resolveSubtitleTypeface(context: Context, fontId: String?): Typeface {
    val option = SubtitleFontOption.fromId(fontId)
    val resId = option.fontResId ?: return Typeface.DEFAULT_BOLD
    return try {
        val loaded = ResourcesCompat.getFont(context, resId)
        if (loaded != null) Typeface.create(loaded, Typeface.BOLD) else Typeface.DEFAULT_BOLD
    } catch (_: Exception) {
        Typeface.DEFAULT_BOLD
    }
}

val Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Black,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.8.sp
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp
    )
)
