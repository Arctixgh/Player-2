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
    Font(R.font.outfit, FontWeight.ExtraBold)
)

val PlusJakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

// Clean readable & cinematic subtitle fonts bundled locally for instant offline rendering
val RobotoSubtitleFontFamily = FontFamily(
    Font(R.font.roboto, FontWeight.Normal),
    Font(R.font.roboto, FontWeight.Medium),
    Font(R.font.roboto, FontWeight.SemiBold),
    Font(R.font.roboto, FontWeight.Bold)
)
val OpenSansSubtitleFontFamily = FontFamily(
    Font(R.font.open_sans, FontWeight.Normal),
    Font(R.font.open_sans, FontWeight.Medium),
    Font(R.font.open_sans, FontWeight.SemiBold),
    Font(R.font.open_sans, FontWeight.Bold)
)
val InterSubtitleFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)
val PoppinsSubtitleFontFamily = FontFamily(
    Font(R.font.poppins, FontWeight.Normal),
    Font(R.font.poppins, FontWeight.Medium),
    Font(R.font.poppins, FontWeight.SemiBold),
    Font(R.font.poppins, FontWeight.Bold)
)
val MontserratSubtitleFontFamily = FontFamily(
    Font(R.font.montserrat, FontWeight.Normal),
    Font(R.font.montserrat, FontWeight.Medium),
    Font(R.font.montserrat, FontWeight.SemiBold),
    Font(R.font.montserrat, FontWeight.Bold)
)
val LatoSubtitleFontFamily = FontFamily(
    Font(R.font.lato, FontWeight.Normal),
    Font(R.font.lato, FontWeight.Medium),
    Font(R.font.lato, FontWeight.SemiBold),
    Font(R.font.lato, FontWeight.Bold)
)
val NunitoSubtitleFontFamily = FontFamily(
    Font(R.font.nunito, FontWeight.Normal),
    Font(R.font.nunito, FontWeight.Medium),
    Font(R.font.nunito, FontWeight.SemiBold),
    Font(R.font.nunito, FontWeight.Bold)
)
val RubikSubtitleFontFamily = FontFamily(
    Font(R.font.rubik, FontWeight.Normal),
    Font(R.font.rubik, FontWeight.Medium),
    Font(R.font.rubik, FontWeight.SemiBold),
    Font(R.font.rubik, FontWeight.Bold)
)
val MerriweatherSubtitleFontFamily = FontFamily(
    Font(R.font.merriweather, FontWeight.Normal),
    Font(R.font.merriweather, FontWeight.Medium),
    Font(R.font.merriweather, FontWeight.SemiBold),
    Font(R.font.merriweather, FontWeight.Bold)
)
val BebasNeueSubtitleFontFamily = FontFamily(
    Font(R.font.bebas_neue, FontWeight.Normal),
    Font(R.font.bebas_neue, FontWeight.Bold)
)

// Bold, high-contrast subtitle fonts bundled locally for instant offline rendering
val ArchivoBlackFontFamily = FontFamily(Font(R.font.archivo_black, FontWeight.Black))
val PaytoneOneFontFamily = FontFamily(Font(R.font.paytone_one, FontWeight.Black))
val RussoOneFontFamily = FontFamily(Font(R.font.russo_one, FontWeight.Bold))
val PassionOneFontFamily = FontFamily(Font(R.font.passion_one, FontWeight.Black))
val AntonFontFamily = FontFamily(Font(R.font.anton, FontWeight.Black))
val LilitaOneFontFamily = FontFamily(Font(R.font.lilita_one, FontWeight.Black))
val OswaldFontFamily = FontFamily(Font(R.font.oswald, FontWeight.Bold))

enum class SubtitleFontOption(
    val id: String,
    val label: String,
    val fontRes: Int,
    val fontFamily: FontFamily,
    val fontWeight: FontWeight = FontWeight.Black,
    val category: String = "Bold"
) {
    ARCHIVO_BLACK("ARCHIVO_BLACK", "Archivo Black", R.font.archivo_black, ArchivoBlackFontFamily, FontWeight.Black, "Bold"),
    PAYTONE_ONE("PAYTONE_ONE", "Paytone Bold", R.font.paytone_one, PaytoneOneFontFamily, FontWeight.Black, "Bold"),
    RUSSO_ONE("RUSSO_ONE", "Russo Bold", R.font.russo_one, RussoOneFontFamily, FontWeight.Bold, "Bold"),
    PASSION_ONE("PASSION_ONE", "Passion Heavy", R.font.passion_one, PassionOneFontFamily, FontWeight.Black, "Bold"),
    ANTON("ANTON", "Anton Impact", R.font.anton, AntonFontFamily, FontWeight.Black, "Bold"),
    LILITA_ONE("LILITA_ONE", "Lilita Bold", R.font.lilita_one, LilitaOneFontFamily, FontWeight.Black, "Bold"),
    OSWALD_BOLD("OSWALD_BOLD", "Oswald Bold", R.font.oswald, OswaldFontFamily, FontWeight.Bold, "Cinema"),
    ROBOTO("ROBOTO", "Roboto Clean", R.font.roboto, RobotoSubtitleFontFamily, FontWeight.Normal, "Sans"),
    OPEN_SANS("OPEN_SANS", "Open Sans", R.font.open_sans, OpenSansSubtitleFontFamily, FontWeight.Normal, "Sans"),
    INTER("INTER", "Inter Modern", R.font.inter, InterSubtitleFontFamily, FontWeight.Normal, "Sans"),
    POPPINS("POPPINS", "Poppins", R.font.poppins, PoppinsSubtitleFontFamily, FontWeight.Medium, "Sans"),
    MONTSERRAT("MONTSERRAT", "Montserrat", R.font.montserrat, MontserratSubtitleFontFamily, FontWeight.Medium, "Sans"),
    LATO("LATO", "Lato Clean", R.font.lato, LatoSubtitleFontFamily, FontWeight.Normal, "Sans"),
    NUNITO("NUNITO", "Nunito Soft", R.font.nunito, NunitoSubtitleFontFamily, FontWeight.Medium, "Rounded"),
    RUBIK("RUBIK", "Rubik Sans", R.font.rubik, RubikSubtitleFontFamily, FontWeight.Medium, "Rounded"),
    MERRIWEATHER("MERRIWEATHER", "Merriweather", R.font.merriweather, MerriweatherSubtitleFontFamily, FontWeight.Normal, "Serif"),
    BEBAS_NEUE("BEBAS_NEUE", "Bebas Neue", R.font.bebas_neue, BebasNeueSubtitleFontFamily, FontWeight.Bold, "Cinema"),
    JETBRAINS_MONO("JETBRAINS_MONO", "JetBrains Mono", R.font.jetbrains_mono, JetBrainsMonoFontFamily, FontWeight.Medium, "Mono");

    companion object {
        fun fromId(id: String?): SubtitleFontOption =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ARCHIVO_BLACK
    }
}

@JvmOverloads
fun resolveSubtitleTypeface(
    context: Context,
    fontId: String?,
    isBold: Boolean? = null
): Typeface {
    val option = SubtitleFontOption.fromId(fontId)
    val useBold = isBold ?: (option.fontWeight >= FontWeight.Bold)
    val style = if (useBold) Typeface.BOLD else Typeface.NORMAL
    return try {
        val loaded = ResourcesCompat.getFont(context, option.fontRes)
        if (loaded != null) Typeface.create(loaded, style)
        else if (useBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    } catch (_: Exception) {
        if (useBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
}

val Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.25).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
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
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp
    )
)
