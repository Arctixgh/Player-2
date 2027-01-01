package com.prismplay.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.prismplay.R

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

// Clean readable & cinematic subtitle fonts bundled locally for instant offline rendering.
// Single-weight Regular TTFs intentionally register only FontWeight.Normal so Compose/Skia
// enables genuine weight synthesis when SemiBold/Bold/Black weights are requested.
val RobotoSubtitleFontFamily = FontFamily(Font(R.font.roboto, FontWeight.Normal))
val OpenSansSubtitleFontFamily = FontFamily(Font(R.font.open_sans, FontWeight.Normal))
val InterSubtitleFontFamily = FontFamily(Font(R.font.inter, FontWeight.Normal))
val PoppinsSubtitleFontFamily = FontFamily(Font(R.font.poppins, FontWeight.Normal))
val MontserratSubtitleFontFamily = FontFamily(Font(R.font.montserrat, FontWeight.Normal))
val LatoSubtitleFontFamily = FontFamily(Font(R.font.lato, FontWeight.Normal))
val PlusJakartaSubtitleFontFamily = FontFamily(Font(R.font.plus_jakarta_sans, FontWeight.Normal))
val OutfitSubtitleFontFamily = FontFamily(Font(R.font.outfit, FontWeight.Normal))
val NunitoSubtitleFontFamily = FontFamily(Font(R.font.nunito, FontWeight.Normal))
val RubikSubtitleFontFamily = FontFamily(Font(R.font.rubik, FontWeight.Normal))
val MerriweatherSubtitleFontFamily = FontFamily(Font(R.font.merriweather, FontWeight.Normal))
val BebasNeueSubtitleFontFamily = FontFamily(Font(R.font.bebas_neue, FontWeight.Normal))
val JetBrainsMonoSubtitleFontFamily = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))

// Heavy/display subtitle fonts bundled locally for high-contrast cinema captions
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
    val category: String = "Bold",
    val isStaticRegularTtf: Boolean = false
) {
    ARCHIVO_BLACK("ARCHIVO_BLACK", "Archivo Black", R.font.archivo_black, ArchivoBlackFontFamily, FontWeight.Black, "Bold", false),
    ROBOTO_BOLD("ROBOTO_BOLD", "Roboto Bold", R.font.roboto, RobotoSubtitleFontFamily, FontWeight.Bold, "Bold", true),
    ROBOTO_BLACK("ROBOTO_BLACK", "Roboto Black", R.font.roboto, RobotoSubtitleFontFamily, FontWeight.Black, "Bold", true),
    OPEN_SANS_BOLD("OPEN_SANS_BOLD", "Open Sans Bold", R.font.open_sans, OpenSansSubtitleFontFamily, FontWeight.Bold, "Bold", true),
    LATO_BOLD("LATO_BOLD", "Lato Bold", R.font.lato, LatoSubtitleFontFamily, FontWeight.Bold, "Bold", true),
    MONTSERRAT_BOLD("MONTSERRAT_BOLD", "Montserrat Bold", R.font.montserrat, MontserratSubtitleFontFamily, FontWeight.Bold, "Bold", true),
    PLUS_JAKARTA_BOLD("PLUS_JAKARTA_BOLD", "Plus Jakarta Bold", R.font.plus_jakarta_sans, PlusJakartaSubtitleFontFamily, FontWeight.Bold, "Bold", true),
    OUTFIT_BOLD("OUTFIT_BOLD", "Outfit Bold", R.font.outfit, OutfitSubtitleFontFamily, FontWeight.Bold, "Bold", true),
    ROBOTO_SEMIBOLD("ROBOTO_SEMIBOLD", "Roboto SemiBold", R.font.roboto, RobotoSubtitleFontFamily, FontWeight.SemiBold, "Bold", true),
    OPEN_SANS_SEMIBOLD("OPEN_SANS_SEMIBOLD", "Open Sans SemiBold", R.font.open_sans, OpenSansSubtitleFontFamily, FontWeight.SemiBold, "Bold", true),
    PAYTONE_ONE("PAYTONE_ONE", "Paytone Bold", R.font.paytone_one, PaytoneOneFontFamily, FontWeight.Black, "Bold", false),
    RUSSO_ONE("RUSSO_ONE", "Russo Bold", R.font.russo_one, RussoOneFontFamily, FontWeight.Bold, "Bold", false),
    PASSION_ONE("PASSION_ONE", "Passion Heavy", R.font.passion_one, PassionOneFontFamily, FontWeight.Black, "Bold", false),
    ANTON("ANTON", "Anton Impact", R.font.anton, AntonFontFamily, FontWeight.Black, "Bold", false),
    LILITA_ONE("LILITA_ONE", "Lilita Bold", R.font.lilita_one, LilitaOneFontFamily, FontWeight.Black, "Bold", false),
    OSWALD_BOLD("OSWALD_BOLD", "Oswald Bold", R.font.oswald, OswaldFontFamily, FontWeight.Bold, "Cinema", false),
    ROBOTO("ROBOTO", "Roboto Clean", R.font.roboto, RobotoSubtitleFontFamily, FontWeight.Normal, "Sans", true),
    OPEN_SANS("OPEN_SANS", "Open Sans", R.font.open_sans, OpenSansSubtitleFontFamily, FontWeight.Normal, "Sans", true),
    PLUS_JAKARTA_SANS("PLUS_JAKARTA_SANS", "Plus Jakarta Sans", R.font.plus_jakarta_sans, PlusJakartaSubtitleFontFamily, FontWeight.Normal, "Sans", true),
    OUTFIT("OUTFIT", "Outfit Clean", R.font.outfit, OutfitSubtitleFontFamily, FontWeight.Normal, "Sans", true),
    INTER("INTER", "Inter Modern", R.font.inter, InterSubtitleFontFamily, FontWeight.Normal, "Sans", true),
    POPPINS("POPPINS", "Poppins", R.font.poppins, PoppinsSubtitleFontFamily, FontWeight.Medium, "Sans", true),
    MONTSERRAT("MONTSERRAT", "Montserrat", R.font.montserrat, MontserratSubtitleFontFamily, FontWeight.Medium, "Sans", true),
    LATO("LATO", "Lato Clean", R.font.lato, LatoSubtitleFontFamily, FontWeight.Normal, "Sans", true),
    NUNITO("NUNITO", "Nunito Soft", R.font.nunito, NunitoSubtitleFontFamily, FontWeight.Medium, "Rounded", true),
    RUBIK("RUBIK", "Rubik Sans", R.font.rubik, RubikSubtitleFontFamily, FontWeight.Medium, "Rounded", true),
    MERRIWEATHER("MERRIWEATHER", "Merriweather", R.font.merriweather, MerriweatherSubtitleFontFamily, FontWeight.Normal, "Serif", true),
    BEBAS_NEUE("BEBAS_NEUE", "Bebas Neue", R.font.bebas_neue, BebasNeueSubtitleFontFamily, FontWeight.Bold, "Cinema", true),
    JETBRAINS_MONO("JETBRAINS_MONO", "JetBrains Mono", R.font.jetbrains_mono, JetBrainsMonoSubtitleFontFamily, FontWeight.Medium, "Mono", true);

    companion object {
        fun fromId(id: String?): SubtitleFontOption {
            val normalized = id?.trim()?.uppercase() ?: return ARCHIVO_BLACK
            return when (normalized) {
                "NOTO_SANS_BOLD" -> PLUS_JAKARTA_BOLD
                "NOTO_SANS" -> PLUS_JAKARTA_SANS
                "SOURCE_SANS_3_BOLD" -> OUTFIT_BOLD
                "SOURCE_SANS_3" -> OUTFIT
                else -> entries.firstOrNull { it.id.equals(normalized, ignoreCase = true) } ?: ARCHIVO_BLACK
            }
        }
    }
}

@JvmOverloads
fun resolveSubtitleTypeface(
    context: Context,
    fontId: String?,
    isBold: Boolean? = null
): Typeface {
    val option = SubtitleFontOption.fromId(fontId)
    val useBold = isBold ?: (option.fontWeight >= FontWeight.SemiBold)
    val style = if (useBold) Typeface.BOLD else Typeface.NORMAL
    return try {
        val loaded = ResourcesCompat.getFont(context, option.fontRes)
        if (loaded != null) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                Typeface.create(loaded, if (useBold) 700 else 400, false)
            } else {
                Typeface.create(loaded, style)
            }
        } else {
            if (useBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    } catch (_: Exception) {
        if (useBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
}

/**
 * Strict 4-size typography scale for the entire PrismPlay interface.
 * Hierarchy is established through these four sizes paired with font weight,
 * family contrast (Outfit / Plus Jakarta Sans / JetBrains Mono), tracking, and color.
 */
object PrismTypeScale {
    val Caption = 12.sp
    val Body = 14.sp
    val Title = 18.sp
    val Display = 32.sp

    val CaptionLineHeight = 16.sp
    val BodyLineHeight = 20.sp
    val TitleLineHeight = 24.sp
    val DisplayLineHeight = 40.sp
}

val Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = PrismTypeScale.Display,
        lineHeight = PrismTypeScale.DisplayLineHeight,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = PrismTypeScale.Display,
        lineHeight = PrismTypeScale.DisplayLineHeight,
        letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = PrismTypeScale.Title,
        lineHeight = PrismTypeScale.TitleLineHeight,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = PrismTypeScale.Title,
        lineHeight = PrismTypeScale.TitleLineHeight,
        letterSpacing = (-0.15).sp
    ),
    titleMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = PrismTypeScale.Body,
        lineHeight = PrismTypeScale.BodyLineHeight
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = PrismTypeScale.Body,
        lineHeight = PrismTypeScale.BodyLineHeight
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = PrismTypeScale.Body,
        lineHeight = PrismTypeScale.BodyLineHeight
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = PrismTypeScale.Body,
        lineHeight = PrismTypeScale.BodyLineHeight
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = PrismTypeScale.Caption,
        lineHeight = PrismTypeScale.CaptionLineHeight,
        letterSpacing = 0.1.sp
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = PrismTypeScale.Body,
        lineHeight = PrismTypeScale.BodyLineHeight,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = PrismTypeScale.Caption,
        lineHeight = PrismTypeScale.CaptionLineHeight,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = PrismTypeScale.Caption,
        lineHeight = PrismTypeScale.CaptionLineHeight,
        letterSpacing = 0.4.sp
    )
)
