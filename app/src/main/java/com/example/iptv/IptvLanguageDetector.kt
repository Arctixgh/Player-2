package com.example.iptv

import java.util.Locale

/**
 * Intelligent metadata-driven language detector and normalizer for IPTV channels.
 *
 * Automatically detects and normalizes languages from:
 * 1. Explicit playlist metadata (`tvg-language` or `language` attributes in `#EXTINF`).
 * 2. ISO 639-1 / 639-2 codes (e.g., "hi", "hin", "en", "eng", "or", "ori", "ory", "ta", "tam", etc.).
 * 3. Group / Category titles (e.g., "Hindi Entertainment", "Tamil HD", "Odia News", "Bengali Movies").
 * 4. Channel display name and `tvg-name` (e.g., "Zee Cinema (Hindi)", "Tarang TV", "Sun TV", "Star Jalsha").
 * 5. Channel `tvg-id` suffixes (e.g., "ZeeNews.hi", "Asianet.ml", "ColorsOdia.or").
 */
object IptvLanguageDetector {

    // Canonical display names
    const val HINDI = "Hindi"
    const val ENGLISH = "English"
    const val ODIA = "Odia"
    const val TAMIL = "Tamil"
    const val TELUGU = "Telugu"
    const val MALAYALAM = "Malayalam"
    const val BENGALI = "Bengali"
    const val KANNADA = "Kannada"
    const val MARATHI = "Marathi"
    const val GUJARATI = "Gujarati"
    const val PUNJABI = "Punjabi"
    const val BHOJPURI = "Bhojpuri"
    const val ASSAMESE = "Assamese"
    const val URDU = "Urdu"
    const val SANSKRIT = "Sanskrit"
    const val SPANISH = "Spanish"
    const val FRENCH = "French"
    const val GERMAN = "German"
    const val ARABIC = "Arabic"
    const val PORTUGUESE = "Portuguese"
    const val RUSSIAN = "Russian"
    const val ITALIAN = "Italian"
    const val TURKISH = "Turkish"
    const val JAPANESE = "Japanese"
    const val KOREAN = "Korean"
    const val CHINESE = "Chinese"
    const val OTHER = "Other"

    /**
     * Common ISO and raw keyword mappings to canonical language names.
     */
    private val CODE_AND_NAME_MAP = mapOf(
        // Hindi
        "hi" to HINDI, "hin" to HINDI, "hindi" to HINDI,
        // English
        "en" to ENGLISH, "eng" to ENGLISH, "english" to ENGLISH,
        // Odia / Oriya
        "or" to ODIA, "ori" to ODIA, "ory" to ODIA, "odia" to ODIA, "oriya" to ODIA,
        // Tamil
        "ta" to TAMIL, "tam" to TAMIL, "tamil" to TAMIL,
        // Telugu
        "te" to TELUGU, "tel" to TELUGU, "telugu" to TELUGU,
        // Malayalam
        "ml" to MALAYALAM, "mal" to MALAYALAM, "malayalam" to MALAYALAM,
        // Bengali
        "bn" to BENGALI, "ben" to BENGALI, "bengali" to BENGALI, "bangla" to BENGALI,
        // Kannada
        "kn" to KANNADA, "kan" to KANNADA, "kannada" to KANNADA,
        // Marathi
        "mr" to MARATHI, "mar" to MARATHI, "marathi" to MARATHI,
        // Gujarati
        "gu" to GUJARATI, "guj" to GUJARATI, "gujarati" to GUJARATI,
        // Punjabi
        "pa" to PUNJABI, "pan" to PUNJABI, "pun" to PUNJABI, "punjabi" to PUNJABI, "panjabi" to PUNJABI,
        // Bhojpuri
        "bho" to BHOJPURI, "bhojpuri" to BHOJPURI,
        // Assamese
        "as" to ASSAMESE, "asm" to ASSAMESE, "assamese" to ASSAMESE,
        // Urdu
        "ur" to URDU, "urd" to URDU, "urdu" to URDU,
        // Sanskrit
        "sa" to SANSKRIT, "san" to SANSKRIT, "sanskrit" to SANSKRIT,
        // Spanish
        "es" to SPANISH, "spa" to SPANISH, "spanish" to SPANISH, "espanol" to SPANISH, "español" to SPANISH,
        // French
        "fr" to FRENCH, "fra" to FRENCH, "fre" to FRENCH, "french" to FRENCH, "francais" to FRENCH, "français" to FRENCH,
        // German
        "de" to GERMAN, "deu" to GERMAN, "ger" to GERMAN, "german" to GERMAN, "deutsch" to GERMAN,
        // Arabic
        "ar" to ARABIC, "ara" to ARABIC, "arabic" to ARABIC, "arabiya" to ARABIC,
        // Portuguese
        "pt" to PORTUGUESE, "por" to PORTUGUESE, "portuguese" to PORTUGUESE, "portugues" to PORTUGUESE, "português" to PORTUGUESE,
        // Russian
        "ru" to RUSSIAN, "rus" to RUSSIAN, "russian" to RUSSIAN,
        // Italian
        "it" to ITALIAN, "ita" to ITALIAN, "italian" to ITALIAN, "italiano" to ITALIAN,
        // Turkish
        "tr" to TURKISH, "tur" to TURKISH, "turkish" to TURKISH, "turkce" to TURKISH, "türkçe" to TURKISH,
        // Japanese
        "ja" to JAPANESE, "jpn" to JAPANESE, "japanese" to JAPANESE,
        // Korean
        "ko" to KOREAN, "kor" to KOREAN, "korean" to KOREAN,
        // Chinese
        "zh" to CHINESE, "zho" to CHINESE, "chi" to CHINESE, "chinese" to CHINESE
    )

    private val KEYWORD_PATTERNS = listOf(
        Regex("""\b(odia|oriya)\b""", RegexOption.IGNORE_CASE) to ODIA,
        Regex("""\b(hindi)\b""", RegexOption.IGNORE_CASE) to HINDI,
        Regex("""\b(english)\b""", RegexOption.IGNORE_CASE) to ENGLISH,
        Regex("""\b(tamil)\b""", RegexOption.IGNORE_CASE) to TAMIL,
        Regex("""\b(telugu)\b""", RegexOption.IGNORE_CASE) to TELUGU,
        Regex("""\b(malayalam)\b""", RegexOption.IGNORE_CASE) to MALAYALAM,
        Regex("""\b(bengali|bangla)\b""", RegexOption.IGNORE_CASE) to BENGALI,
        Regex("""\b(kannada)\b""", RegexOption.IGNORE_CASE) to KANNADA,
        Regex("""\b(marathi)\b""", RegexOption.IGNORE_CASE) to MARATHI,
        Regex("""\b(gujarati)\b""", RegexOption.IGNORE_CASE) to GUJARATI,
        Regex("""\b(punjabi|panjabi)\b""", RegexOption.IGNORE_CASE) to PUNJABI,
        Regex("""\b(bhojpuri)\b""", RegexOption.IGNORE_CASE) to BHOJPURI,
        Regex("""\b(assamese)\b""", RegexOption.IGNORE_CASE) to ASSAMESE,
        Regex("""\b(urdu)\b""", RegexOption.IGNORE_CASE) to URDU,
        Regex("""\b(spanish|español|espanol)\b""", RegexOption.IGNORE_CASE) to SPANISH,
        Regex("""\b(french|français|francais)\b""", RegexOption.IGNORE_CASE) to FRENCH,
        Regex("""\b(german|deutsch)\b""", RegexOption.IGNORE_CASE) to GERMAN,
        Regex("""\b(arabic|arabiya)\b""", RegexOption.IGNORE_CASE) to ARABIC,
        Regex("""\b(portuguese|português|portugues)\b""", RegexOption.IGNORE_CASE) to PORTUGUESE,
        Regex("""\b(russian)\b""", RegexOption.IGNORE_CASE) to RUSSIAN,
        Regex("""\b(italian|italiano)\b""", RegexOption.IGNORE_CASE) to ITALIAN,
        Regex("""\b(turkish|türkçe|turkce)\b""", RegexOption.IGNORE_CASE) to TURKISH,
        Regex("""\b(japanese)\b""", RegexOption.IGNORE_CASE) to JAPANESE,
        Regex("""\b(korean)\b""", RegexOption.IGNORE_CASE) to KOREAN,
        Regex("""\b(chinese)\b""", RegexOption.IGNORE_CASE) to CHINESE
    )

    /**
     * Channels known to broadcast in a specific language even when the metadata omits language tags.
     */
    private val WELL_KNOWN_CHANNELS = listOf(
        // Odia
        Regex("""\b(tarang|alankar|prarthana|otv|kanak|kalinga|prameya|nandighosha|zee\s*sarthak|dd\s*odia)\b""", RegexOption.IGNORE_CASE) to ODIA,
        // Tamil
        Regex("""\b(sun\s*tv|kalignar|kalaignar|vijay\s*tv|jaya\s*tv|polimer|thanthi|puthiya|adithya|sirippoli|dd\s*podhigai|raj\s*tv)\b""", RegexOption.IGNORE_CASE) to TAMIL,
        // Telugu
        Regex("""\b(etv\s*telugu|etv\s*cinema|gemini|sakshi|tv9\s*telugu|ntv|v6\s*news|abn|zee\s*telugu|star\s*maa|dd\s*yadagiri|dd\s*saptagiri)\b""", RegexOption.IGNORE_CASE) to TELUGU,
        // Malayalam
        Regex("""\b(asianet|surya\s*tv|mazhavil|manorama|kairali|amrita|mathrubhumi|twentyfour|dd\s*malayalam|flowers\s*tv)\b""", RegexOption.IGNORE_CASE) to MALAYALAM,
        // Bengali
        Regex("""\b(star\s*jalsha|zee\s*bangla|abp\s*ananda|24\s*ghanta|colors\s*bangla|dd\s*bangla|akash\s*aath|jalsha\s*movies)\b""", RegexOption.IGNORE_CASE) to BENGALI,
        // Kannada
        Regex("""\b(colors\s*kannada|zee\s*kannada|udaya|star\s*suvarna|suvarna|tv9\s*kannada|public\s*tv|dd\s*chandana)\b""", RegexOption.IGNORE_CASE) to KANNADA,
        // Marathi
        Regex("""\b(zee\s*marathi|star\s*pravah|colors\s*marathi|abp\s*majha|tv9\s*marathi|saam\s*tv|dd\s*sahyadri|zee\s*talkies)\b""", RegexOption.IGNORE_CASE) to MARATHI,
        // Gujarati
        Regex("""\b(colors\s*gujarati|abp\s*asmita|tv9\s*gujarati|vtv\s*gujarati|dd\s*girnar|sandesh\s*news)\b""", RegexOption.IGNORE_CASE) to GUJARATI,
        // Punjabi
        Regex("""\b(ptc\s*punjabi|ptc\s*news|zee\s*punjabi|abp\s*sanjha|mh1|dd\s*punjabi|chann\s*pardesi)\b""", RegexOption.IGNORE_CASE) to PUNJABI,
        // Bhojpuri
        Regex("""\b(zee\s*ganga|bhojpuri\s*cinema|b4u\s*bhojpuri|dabangg\s*tv|mahuaa)\b""", RegexOption.IGNORE_CASE) to BHOJPURI,
        // Assamese
        Regex("""\b(pratidin\s*time|news\s*live|dy365|prag\s*news|jonack|dd\s*assam)\b""", RegexOption.IGNORE_CASE) to ASSAMESE,
        // Urdu
        Regex("""\b(dd\s*urdu|zee\s*salaam|etv\s*urdu|ary\s*digital|geo\s*tv|hum\s*tv)\b""", RegexOption.IGNORE_CASE) to URDU,
        // Hindi
        Regex("""\b(aaj\s*tak|zee\s*news|abp\s*news|india\s*tv|ndtv\s*india|zee\s*cinema|star\s*plus|colors\s*tv|sab\s*tv|sony\s*tv|dd\s*national|dd\s*bharati|dd\s*news)\b""", RegexOption.IGNORE_CASE) to HINDI,
        // English
        Regex("""\b(bbc(\s*world)?(\s*news)?|cnn|sky\s*news|al\s*jazeera\s*english|cnbc|bloomberg|fox\s*news|euronews)\b""", RegexOption.IGNORE_CASE) to ENGLISH
    )

    /**
     * Normalizes an explicit language string or code (e.g., "hin", "hi", "Hindi", "es", "Español")
     * into a clean, canonical title-cased name ("Hindi", "Spanish").
     * Returns null if unmapped or empty.
     */
    fun normalizeExplicitLanguage(raw: String?): String? {
        val trimmed = raw?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotEmpty() } ?: return null
        // Direct code or exact name match
        CODE_AND_NAME_MAP[trimmed]?.let { return it }

        // Multiple languages comma/semicolon/slash separated: take the first recognizable one
        if (trimmed.contains(",") || trimmed.contains(";") || trimmed.contains("/")) {
            val tokens = trimmed.split(',', ';', '/').map { it.trim().lowercase(Locale.US) }
            for (token in tokens) {
                CODE_AND_NAME_MAP[token]?.let { return it }
            }
        }

        // Regex keyword match
        for ((pattern, lang) in KEYWORD_PATTERNS) {
            if (pattern.containsMatchIn(trimmed)) {
                return lang
            }
        }

        // Fallback: Title case if non-trivial string without punctuation
        if (trimmed.length in 3..25 && trimmed.all { it.isLetter() || it.isWhitespace() }) {
            return trimmed.split(" ")
                .filter { it.isNotBlank() }
                .joinToString(" ") { word ->
                    word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
                }
        }

        return null
    }

    /**
     * Comprehensive language detection from all available channel metadata.
     * Checks explicit language first, then group title, channel name, tvgName, and tvgId.
     */
    fun detectLanguage(
        explicitLanguage: String? = null,
        groupTitle: String? = null,
        name: String? = null,
        tvgName: String? = null,
        tvgId: String? = null
    ): String {
        // 1. Explicit language attribute
        val normalizedExplicit = normalizeExplicitLanguage(explicitLanguage)
        if (normalizedExplicit != null) {
            return normalizedExplicit
        }

        // 2. Check groupTitle for language keywords (very common in IPTV: e.g. "Hindi News", "Odia", "Tamil Entertainment")
        if (!groupTitle.isNullOrBlank()) {
            val grp = groupTitle.trim()
            for ((pattern, lang) in KEYWORD_PATTERNS) {
                if (pattern.containsMatchIn(grp)) {
                    return lang
                }
            }
        }

        // 3. Check channel name and tvgName
        val combinedName = buildString {
            if (!name.isNullOrBlank()) append(name).append(" ")
            if (!tvgName.isNullOrBlank()) append(tvgName)
        }.trim()

        if (combinedName.isNotEmpty()) {
            for ((pattern, lang) in KEYWORD_PATTERNS) {
                if (pattern.containsMatchIn(combinedName)) {
                    return lang
                }
            }
            for ((pattern, lang) in WELL_KNOWN_CHANNELS) {
                if (pattern.containsMatchIn(combinedName)) {
                    return lang
                }
            }
        }

        // 4. Check tvgId suffix/prefix (e.g., "ZeeNews.hi", "Asianet.ml", "ColorsOdia.or", "bbc.uk.en")
        if (!tvgId.isNullOrBlank()) {
            val lowerId = tvgId.trim().lowercase(Locale.US)
            val tokens = lowerId.split('.', '-', '_', ':')
            for (token in tokens) {
                CODE_AND_NAME_MAP[token]?.let { return it }
            }
        }

        return OTHER
    }
}
