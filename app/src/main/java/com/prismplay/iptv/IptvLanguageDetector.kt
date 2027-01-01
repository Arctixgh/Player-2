package com.prismplay.iptv

import java.util.Locale

/**
 * High-performance, metadata-driven language detector and normalizer for IPTV channels.
 *
 * Designed to process tens of thousands of channels in a few milliseconds with zero regex
 * overhead and minimal heap allocations.
 *
 * Detection order:
 * 1. Fast-path O(1) check if `explicitLanguage` is already a canonical language name.
 * 2. Explicit playlist metadata (`tvg-language` / `language` attributes in `#EXTINF`).
 * 3. Group / Category title keywords (e.g., "Hindi Entertainment", "Tamil HD", "Odia News").
 * 4. Channel display name & `tvg-name` keywords and well-known regional/global networks.
 * 5. Channel `tvg-id` language code tokens (e.g., "ZeeNews.hi", "Asianet.ml", "ColorsOdia.or").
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
     * O(1) lookup set for already-canonical display names (zero allocation fast path).
     */
    private val CANONICAL_LANGUAGES: Set<String> = hashSetOf(
        HINDI, ENGLISH, ODIA, TAMIL, TELUGU, MALAYALAM, BENGALI, KANNADA,
        MARATHI, GUJARATI, PUNJABI, BHOJPURI, ASSAMESE, URDU, SANSKRIT,
        SPANISH, FRENCH, GERMAN, ARABIC, PORTUGUESE, RUSSIAN, ITALIAN,
        TURKISH, JAPANESE, KOREAN, CHINESE
    )

    /**
     * Common ISO 639-1 / 639-2 codes and explicit language names mapped to canonical names.
     */
    private val CODE_AND_NAME_MAP: Map<String, String> = hashMapOf(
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

    /**
     * Full-word language keywords safe to match inside group titles and channel names
     * (excludes ambiguous 2-letter ISO codes like "or", "as", "it", "hi").
     */
    private val KEYWORD_WORD_MAP: Map<String, String> = hashMapOf(
        "odia" to ODIA, "oriya" to ODIA,
        "hindi" to HINDI,
        "english" to ENGLISH,
        "tamil" to TAMIL,
        "telugu" to TELUGU,
        "malayalam" to MALAYALAM,
        "bengali" to BENGALI, "bangla" to BENGALI,
        "kannada" to KANNADA,
        "marathi" to MARATHI,
        "gujarati" to GUJARATI,
        "punjabi" to PUNJABI, "panjabi" to PUNJABI,
        "bhojpuri" to BHOJPURI,
        "assamese" to ASSAMESE,
        "urdu" to URDU,
        "sanskrit" to SANSKRIT,
        "spanish" to SPANISH, "español" to SPANISH, "espanol" to SPANISH,
        "french" to FRENCH, "français" to FRENCH, "francais" to FRENCH,
        "german" to GERMAN, "deutsch" to GERMAN,
        "arabic" to ARABIC, "arabiya" to ARABIC,
        "portuguese" to PORTUGUESE, "português" to PORTUGUESE, "portugues" to PORTUGUESE,
        "russian" to RUSSIAN,
        "italian" to ITALIAN, "italiano" to ITALIAN,
        "turkish" to TURKISH, "türkçe" to TURKISH, "turkce" to TURKISH,
        "japanese" to JAPANESE,
        "korean" to KOREAN,
        "chinese" to CHINESE
    )

    /**
     * Single-token well-known channel brand names (includes concatenated no-space forms).
     */
    private val WELL_KNOWN_SINGLE_WORDS: Map<String, String> = hashMapOf(
        // Odia
        "tarang" to ODIA, "alankar" to ODIA, "prarthana" to ODIA, "otv" to ODIA,
        "kanak" to ODIA, "kalinga" to ODIA, "prameya" to ODIA, "nandighosha" to ODIA,
        "zeesarthak" to ODIA, "ddodia" to ODIA,
        // Tamil
        "suntv" to TAMIL, "kalignar" to TAMIL, "kalaignar" to TAMIL, "vijaytv" to TAMIL,
        "jayatv" to TAMIL, "polimer" to TAMIL, "thanthi" to TAMIL, "puthiya" to TAMIL,
        "adithya" to TAMIL, "sirippoli" to TAMIL, "ddpodhigai" to TAMIL, "rajtv" to TAMIL,
        // Telugu
        "etvtelugu" to TELUGU, "etvcinema" to TELUGU, "gemini" to TELUGU, "sakshi" to TELUGU,
        "tv9telugu" to TELUGU, "ntv" to TELUGU, "v6news" to TELUGU, "abn" to TELUGU,
        "zeetelugu" to TELUGU, "starmaa" to TELUGU, "ddyadagiri" to TELUGU, "ddsaptagiri" to TELUGU,
        // Malayalam
        "asianet" to MALAYALAM, "suryatv" to MALAYALAM, "mazhavil" to MALAYALAM,
        "manorama" to MALAYALAM, "kairali" to MALAYALAM, "amrita" to MALAYALAM,
        "mathrubhumi" to MALAYALAM, "twentyfour" to MALAYALAM, "ddmalayalam" to MALAYALAM,
        "flowerstv" to MALAYALAM,
        // Bengali
        "starjalsha" to BENGALI, "zeebangla" to BENGALI, "abpananda" to BENGALI,
        "24ghanta" to BENGALI, "colorsbangla" to BENGALI, "ddbangla" to BENGALI,
        "akashaath" to BENGALI, "jalshamovies" to BENGALI,
        // Kannada
        "colorskannada" to KANNADA, "zeekannada" to KANNADA, "udaya" to KANNADA,
        "starsuvarna" to KANNADA, "suvarna" to KANNADA, "tv9kannada" to KANNADA,
        "publictv" to KANNADA, "ddchandana" to KANNADA,
        // Marathi
        "zeemarathi" to MARATHI, "starpravah" to MARATHI, "colorsmarathi" to MARATHI,
        "abpmajha" to MARATHI, "tv9marathi" to MARATHI, "saamtv" to MARATHI,
        "ddsahyadri" to MARATHI, "zeetalkies" to MARATHI,
        // Gujarati
        "colorsgujarati" to GUJARATI, "abpasmita" to GUJARATI, "tv9gujarati" to GUJARATI,
        "vtvgujarati" to GUJARATI, "ddgirnar" to GUJARATI, "sandeshnews" to GUJARATI,
        // Punjabi
        "ptcpunjabi" to PUNJABI, "ptcnews" to PUNJABI, "zeepunjabi" to PUNJABI,
        "abpsanjha" to PUNJABI, "mh1" to PUNJABI, "ddpunjabi" to PUNJABI,
        "channpardesi" to PUNJABI,
        // Bhojpuri
        "zeeganga" to BHOJPURI, "bhojpuricinema" to BHOJPURI, "b4ubhojpuri" to BHOJPURI,
        "dabanggtv" to BHOJPURI, "mahuaa" to BHOJPURI,
        // Assamese
        "pratidintime" to ASSAMESE, "newslive" to ASSAMESE, "dy365" to ASSAMESE,
        "pragnews" to ASSAMESE, "jonack" to ASSAMESE, "ddassam" to ASSAMESE,
        // Urdu
        "ddurdu" to URDU, "zeesalaam" to URDU, "etvurdu" to URDU,
        "arydigital" to URDU, "geotv" to URDU, "humtv" to URDU,
        // Hindi
        "aajtak" to HINDI, "zeenews" to HINDI, "abpnews" to HINDI, "indiatv" to HINDI,
        "ndtvindia" to HINDI, "zeecinema" to HINDI, "starplus" to HINDI, "colorstv" to HINDI,
        "sabtv" to HINDI, "sonytv" to HINDI, "ddnational" to HINDI, "ddbharati" to HINDI,
        "ddnews" to HINDI,
        // English
        "bbc" to ENGLISH, "bbcnews" to ENGLISH, "cnn" to ENGLISH, "skynews" to ENGLISH,
        "cnbc" to ENGLISH, "bloomberg" to ENGLISH, "foxnews" to ENGLISH, "euronews" to ENGLISH
    )

    /**
     * Two-word well-known channel brand names (checked on adjacent token pairs).
     */
    private val WELL_KNOWN_TWO_WORDS: Map<String, String> = hashMapOf(
        // Odia
        "zee sarthak" to ODIA, "dd odia" to ODIA,
        // Tamil
        "sun tv" to TAMIL, "vijay tv" to TAMIL, "jaya tv" to TAMIL,
        "dd podhigai" to TAMIL, "raj tv" to TAMIL,
        // Telugu
        "etv telugu" to TELUGU, "etv cinema" to TELUGU, "tv9 telugu" to TELUGU,
        "v6 news" to TELUGU, "zee telugu" to TELUGU, "star maa" to TELUGU,
        "dd yadagiri" to TELUGU, "dd saptagiri" to TELUGU,
        // Malayalam
        "surya tv" to MALAYALAM, "dd malayalam" to MALAYALAM, "flowers tv" to MALAYALAM,
        // Bengali
        "star jalsha" to BENGALI, "zee bangla" to BENGALI, "abp ananda" to BENGALI,
        "24 ghanta" to BENGALI, "colors bangla" to BENGALI, "dd bangla" to BENGALI,
        "akash aath" to BENGALI, "jalsha movies" to BENGALI,
        // Kannada
        "colors kannada" to KANNADA, "zee kannada" to KANNADA, "star suvarna" to KANNADA,
        "tv9 kannada" to KANNADA, "public tv" to KANNADA, "dd chandana" to KANNADA,
        // Marathi
        "zee marathi" to MARATHI, "star pravah" to MARATHI, "colors marathi" to MARATHI,
        "abp majha" to MARATHI, "tv9 marathi" to MARATHI, "saam tv" to MARATHI,
        "dd sahyadri" to MARATHI, "zee talkies" to MARATHI,
        // Gujarati
        "colors gujarati" to GUJARATI, "abp asmita" to GUJARATI, "tv9 gujarati" to GUJARATI,
        "vtv gujarati" to GUJARATI, "dd girnar" to GUJARATI, "sandesh news" to GUJARATI,
        // Punjabi
        "ptc punjabi" to PUNJABI, "ptc news" to PUNJABI, "zee punjabi" to PUNJABI,
        "abp sanjha" to PUNJABI, "dd punjabi" to PUNJABI, "chann pardesi" to PUNJABI,
        // Bhojpuri
        "zee ganga" to BHOJPURI, "bhojpuri cinema" to BHOJPURI,
        "b4u bhojpuri" to BHOJPURI, "dabangg tv" to BHOJPURI,
        // Assamese
        "pratidin time" to ASSAMESE, "news live" to ASSAMESE,
        "prag news" to ASSAMESE, "dd assam" to ASSAMESE,
        // Urdu
        "dd urdu" to URDU, "zee salaam" to URDU, "etv urdu" to URDU,
        "ary digital" to URDU, "geo tv" to URDU, "hum tv" to URDU,
        // Hindi
        "aaj tak" to HINDI, "zee news" to HINDI, "abp news" to HINDI, "india tv" to HINDI,
        "ndtv india" to HINDI, "zee cinema" to HINDI, "star plus" to HINDI,
        "colors tv" to HINDI, "sab tv" to HINDI, "sony tv" to HINDI,
        "dd national" to HINDI, "dd bharati" to HINDI, "dd news" to HINDI,
        // English
        "sky news" to ENGLISH, "fox news" to ENGLISH, "bbc world" to ENGLISH, "bbc news" to ENGLISH
    )

    /**
     * Normalizes an explicit language string or code (e.g., "hin", "hi", "Hindi", "es", "Español")
     * into a clean, canonical title-cased name ("Hindi", "Spanish").
     * Returns null if unmapped or empty.
     */
    fun normalizeExplicitLanguage(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        if (raw in CANONICAL_LANGUAGES) return raw

        val trimmed = raw.trim().lowercase(Locale.US)
        if (trimmed.isEmpty()) return null

        // Direct code or exact name match
        CODE_AND_NAME_MAP[trimmed]?.let { return it }

        // Multiple languages comma/semicolon/slash separated: take the first recognizable one
        if (trimmed.indexOf(',') >= 0 || trimmed.indexOf(';') >= 0 || trimmed.indexOf('/') >= 0) {
            var start = 0
            val len = trimmed.length
            while (start < len) {
                var end = start
                while (end < len && trimmed[end] != ',' && trimmed[end] != ';' && trimmed[end] != '/') {
                    end++
                }
                val token = trimmed.substring(start, end).trim()
                if (token.isNotEmpty()) {
                    CODE_AND_NAME_MAP[token]?.let { return it }
                }
                start = end + 1
            }
        }

        // Fast single-pass keyword scan
        scanTextForLanguage(trimmed, checkWellKnown = false)?.let { return it }

        // Clean fallback for unrecognized but valid language names (e.g., "Nepali", "Thai", "Vietnamese")
        if (trimmed.length in 3..25 && trimmed.all { it.isLetter() || it == ' ' }) {
            val words = trimmed.split(' ').filter { it.isNotEmpty() }
            if (words.size in 1..2) {
                return words.joinToString(" ") { word ->
                    word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
                }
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
        // 1. O(1) fast path for already-canonical explicit language
        if (!explicitLanguage.isNullOrBlank()) {
            if (explicitLanguage in CANONICAL_LANGUAGES) return explicitLanguage
            normalizeExplicitLanguage(explicitLanguage)?.let { return it }
        }

        // 2. Check groupTitle for explicit language keywords
        if (!groupTitle.isNullOrBlank()) {
            scanTextForLanguage(groupTitle, checkWellKnown = false)?.let { return it }
        }

        // 3. Check channel name for explicit language keywords first, then well-known channel brands
        if (!name.isNullOrBlank()) {
            scanTextForLanguage(name, checkWellKnown = false)?.let { return it }
        }
        if (!tvgName.isNullOrBlank() && tvgName != name) {
            scanTextForLanguage(tvgName, checkWellKnown = false)?.let { return it }
        }
        if (!name.isNullOrBlank()) {
            scanTextForLanguage(name, checkWellKnown = true)?.let { return it }
        }
        if (!tvgName.isNullOrBlank() && tvgName != name) {
            scanTextForLanguage(tvgName, checkWellKnown = true)?.let { return it }
        }

        // 4. Check tvgId tokens (e.g., "ZeeNews.hi", "Asianet.ml", "ColorsOdia.or", "bbc.uk.en")
        if (!tvgId.isNullOrBlank()) {
            scanTvgIdForLanguage(tvgId)?.let { return it }
        }

        return OTHER
    }

    /**
     * Single-pass, zero-regex word tokenizer scanning [text] for language keywords or well-known channels.
     */
    private fun scanTextForLanguage(text: String, checkWellKnown: Boolean): String? {
        val len = text.length
        var i = 0
        var prevWord: String? = null

        while (i < len) {
            // Skip non-alphanumeric separators
            while (i < len && !text[i].isLetterOrDigit()) {
                i++
            }
            if (i >= len) break

            val start = i
            while (i < len && text[i].isLetterOrDigit()) {
                i++
            }
            val word = text.substring(start, i).lowercase(Locale.US)

            if (!checkWellKnown) {
                KEYWORD_WORD_MAP[word]?.let { return it }
            } else {
                WELL_KNOWN_SINGLE_WORDS[word]?.let { return it }
                if (prevWord != null) {
                    val pair = "$prevWord $word"
                    WELL_KNOWN_TWO_WORDS[pair]?.let { return it }
                }
                prevWord = word
            }
        }
        return null
    }

    /**
     * Single-pass token scanner for `tvg-id` delimiters ('.', '-', '_', ':').
     */
    private fun scanTvgIdForLanguage(tvgId: String): String? {
        val len = tvgId.length
        var i = 0
        while (i < len) {
            while (i < len && isTvgIdDelimiter(tvgId[i])) {
                i++
            }
            if (i >= len) break
            val start = i
            while (i < len && !isTvgIdDelimiter(tvgId[i])) {
                i++
            }
            val token = tvgId.substring(start, i).trim().lowercase(Locale.US)
            if (token.isNotEmpty()) {
                CODE_AND_NAME_MAP[token]?.let { return it }
            }
        }
        return null
    }

    private fun isTvgIdDelimiter(ch: Char): Boolean {
        return ch == '.' || ch == '-' || ch == '_' || ch == ':' || ch == '/' || ch == ' '
    }
}
