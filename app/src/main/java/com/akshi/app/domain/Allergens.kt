package com.akshi.app.domain

import java.text.Normalizer
import java.util.Locale

/**
 * The allergens Akshi knows, with words that point to them on Indian and international labels,
 * in English, Hindi and Punjabi. Ids are stable and stored in settings and the database.
 */
data class Allergen(
    val id: String,
    val offTags: Set<String>,   // Open Food Facts allergen tags
    val keywords: List<String>, // words found in ingredient lists or spoken by the user
)

object Allergens {
    val all: List<Allergen> = listOf(
        Allergen(
            "peanut", setOf("en:peanuts"),
            listOf("peanut", "peanuts", "groundnut", "groundnuts", "arachis", "moongphali", "mungfali",
                "मूंगफली", "मूँगफली", "मुंगफली", "मूंगफली", "पीनट", "पीनट्स", "ਮੂੰਗਫਲੀ", "ਮੂੰਗਫਲੀਆਂ", "ਪੀਨਟ", "ਪੀਨਟਸ", "moongfali", "mungphali"),
        ),
        Allergen(
            "tree_nuts", setOf("en:nuts"),
            listOf("tree nut", "tree nuts", "nuts", "almond", "almonds", "cashew", "cashews", "walnut", "walnuts",
                "pistachio", "pistachios", "hazelnut", "hazelnuts", "pecan", "pecans", "macadamia", "brazil nut",
                "badam", "kaju", "akhrot", "pista",
                "बादाम", "काजू", "अखरोट", "पिस्ता", "मेवा", "ड्राई फ्रूट", "ਬਦਾਮ", "ਬਾਦਾਮ", "ਕਾਜੂ", "ਅਖਰੋਟ", "ਪਿਸਤਾ", "ਡ੍ਰਾਈ ਫਰੂਟ", "dry fruit", "dry fruits"),
        ),
        Allergen(
            "milk", setOf("en:milk"),
            listOf("milk", "milk solids", "butter", "cream", "cheese", "whey", "casein", "caseinate", "lactose",
                "ghee", "paneer", "curd", "yoghurt", "yogurt", "khoya", "khoa", "dairy", "buttermilk", "dahi",
                "doodh", "dudh",
                "दूध", "घी", "मक्खन", "पनीर", "दही", "खोया", "मलाई", "मिल्क", "डेयरी", "लैक्टोज़", "लैक्टोज", "ਦੁੱਧ", "ਦੁਧ", "ਘਿਓ", "ਘੀ", "ਮੱਖਣ", "ਪਨੀਰ", "ਦਹੀਂ", "ਖੋਆ", "ਮਿਲਕ", "ਡੇਅਰੀ", "lactose intolerant"),
        ),
        Allergen(
            "egg", setOf("en:eggs"),
            listOf("egg", "eggs", "albumen", "albumin", "egg yolk", "anda", "ande", "अंडा", "अंडे", "अण्डा", "अंडों", "एग", "एग्स", "ਅੰਡਾ", "ਅੰਡੇ", "ਅੰਡਿਆਂ", "ਐਗ", "ਐੱਗ"),
        ),
        Allergen(
            "gluten", setOf("en:gluten"),
            listOf("gluten", "wheat", "wheat flour", "barley", "rye", "oats", "spelt", "maida", "atta", "semolina",
                "sooji", "suji", "rava", "malt", "gehun", "gehu",
                "गेहूं", "गेहूँ", "गेहू", "मैदा", "आटा", "सूजी", "जौ", "ग्लूटेन", "ग्लूटन", "व्हीट", "ਕਣਕ", "ਮੈਦਾ", "ਆਟਾ", "ਸੂਜੀ", "ਜੌਂ", "ਗਲੂਟਨ", "ਗਲੂਟੇਨ", "ਵ੍ਹੀਟ", "kanak"),
        ),
        Allergen(
            "soy", setOf("en:soybeans"),
            listOf("soy", "soya", "soybean", "soybeans", "soyabean", "soy lecithin", "soya lecithin", "tofu",
                "सोया", "सोयाबीन", "सोय", "ਸੋਇਆ", "ਸੋਯਾ", "ਸੋਇਆਬੀਨ"),
        ),
        Allergen(
            "sesame", setOf("en:sesame-seeds"),
            listOf("sesame", "til", "gingelly", "तिल", "सेसमी", "ਤਿਲ", "ਸੇਸਮੀ"),
        ),
        Allergen(
            "fish", setOf("en:fish"),
            listOf("fish", "anchovy", "anchovies", "tuna", "salmon", "sardine", "machhli", "machli", "macchi", "मछली", "फिश", "ਮੱਛੀ", "ਮਛੀ", "ਫਿਸ਼"),
        ),
        Allergen(
            "crustaceans", setOf("en:crustaceans"),
            listOf("shrimp", "shrimps", "prawn", "prawns", "crab", "lobster", "crustacean", "crustaceans", "jhinga",
                "झींगा", "केकड़ा", "प्रॉन", "प्रॉन्स", "श्रिम्प", "शेलफ़िश", "शेलफिश", "ਝੀਂਗਾ", "ਕੇਕੜਾ", "ਪ੍ਰੌਨ", "ਸ਼ੈੱਲਫਿਸ਼", "shellfish", "sea food", "seafood"),
        ),
        Allergen(
            "molluscs", setOf("en:molluscs"),
            listOf("mollusc", "molluscs", "squid", "oyster", "oysters", "mussel", "mussels", "clam", "clams", "octopus"),
        ),
        Allergen(
            "mustard", setOf("en:mustard"),
            listOf("mustard", "rai", "sarson", "सरसों", "राई", "मस्टर्ड", "ਸਰ੍ਹੋਂ", "ਸਰੋਂ", "ਰਾਈ", "ਮਸਟਰਡ"),
        ),
        Allergen("celery", setOf("en:celery"), listOf("celery", "celeriac", "अजमोद", "ਸੈਲਰੀ")),
        Allergen(
            "sulphites", setOf("en:sulphur-dioxide-and-sulphites"),
            listOf("sulphite", "sulphites", "sulfite", "sulfites", "sulphur dioxide", "sulfur dioxide",
                "metabisulphite", "metabisulfite", "e220", "e221", "e222", "e223", "e224", "e225", "e226", "e227", "e228"),
        ),
        Allergen("lupin", setOf("en:lupin"), listOf("lupin", "lupine")),
    )

    private val byId = all.associateBy { it.id }
    fun get(id: String): Allergen? = byId[id]

    /** Ids from Open Food Facts tags such as "en:milk". */
    fun fromOffTags(tags: Collection<String>): Set<String> =
        all.filter { a -> tags.any { it in a.offTags } }.map { it.id }.toSet()

    /** Allergens the user named in a spoken or typed phrase, e.g. "peanuts and milk". */
    fun fromSpeech(phrase: String): Set<String> {
        val text = normalise(phrase)
        return all.filter { a -> a.keywords.any { containsWord(text, normalise(it)) } }.map { it.id }.toSet()
    }

    // ---- ingredient text analysis ----

    private val mayContainMarkers = listOf(
        "may contain", "may also contain", "may contain traces", "traces of", "trace of",
        "manufactured in a facility", "made in a facility", "processed in a facility",
        "produced in a factory", "packed in a facility", "same facility", "shared equipment",
        "हो सकता है", "अंश", "ਹੋ ਸਕਦਾ",
    )
    private val ingredientMarkers = listOf("ingredients", "ingredient", "सामग्री", "संघटक", "अवयव", "ਸਮੱਗਰੀ", "ਤੱਤ")

    data class TextFindings(val contains: Set<String>, val mayContain: Set<String>)

    /** Finds allergens in label text, splitting off the "may contain" part. */
    fun scanText(raw: String): TextFindings {
        val text = normalise(raw)
        var mayIndex = -1
        for (m in mayContainMarkers) {
            val i = text.indexOf(normalise(m))
            if (i >= 0 && (mayIndex < 0 || i < mayIndex)) mayIndex = i
        }
        val containsPart = if (mayIndex >= 0) text.substring(0, mayIndex) else text
        val mayPart = if (mayIndex >= 0) text.substring(mayIndex) else ""
        val contains = find(containsPart)
        val may = find(mayPart) - contains
        return TextFindings(contains, may)
    }

    /** The ingredient list inside a block of OCR text, if a heading like "Ingredients:" is present. */
    fun extractIngredients(raw: String): String? {
        val lower = raw.lowercase(Locale.ROOT)
        var start = -1
        var markerLength = 0
        for (m in ingredientMarkers) {
            val i = lower.indexOf(m)
            if (i >= 0 && (start < 0 || i < start)) { start = i; markerLength = m.length }
        }
        if (start < 0) return null
        var body = raw.substring(start + markerLength).trimStart(':', ' ', '-', '\n', '.', ')', '(')
        // Stop at the next section of a typical Indian label.
        val stops = listOf("nutrition", "nutritional", "best before", "use by", "mfg", "manufactured by",
            "marketed by", "net wt", "net weight", "storage", "store in", "fssai", "customer care", "pkd", "packed on")
        val bodyLower = body.lowercase(Locale.ROOT)
        val stop = stops.map { bodyLower.indexOf(it) }.filter { it > 20 }.minOrNull()
        if (stop != null) body = body.substring(0, stop)
        body = body.replace('\n', ' ').replace(Regex("\\s+"), " ").trim().trimEnd(',', '.', ';')
        return body.takeIf { it.length >= 8 }
    }

    // Look-alike words that are not the allergen.
    private val falseFriends = listOf("cocoa butter", "shea butter", "coconut milk", "coconut cream",
        "cream of tartar", "nutmeg", "butternut", "buckwheat")

    private fun find(raw: String): Set<String> {
        if (raw.isBlank()) return emptySet()
        var text = raw
        for (f in falseFriends) text = text.replace(f, " ")
        return all.filter { a -> a.keywords.any { containsWord(text, normalise(it)) } }.map { it.id }.toSet()
    }

    internal fun normalise(s: String): String =
        Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFC)
            .replace(Regex("[\\u2010-\\u2015]"), "-")
            .replace(Regex("\\s+"), " ")

    /** Whole-word match for Latin script; substring match for Devanagari and Gurmukhi. */
    internal fun containsWord(text: String, word: String): Boolean {
        if (word.isEmpty()) return false
        val latin = word.all { it.code < 0x0250 }
        if (!latin) return text.contains(word)
        var from = 0
        while (true) {
            val i = text.indexOf(word, from)
            if (i < 0) return false
            val before = if (i == 0) ' ' else text[i - 1]
            val afterIndex = i + word.length
            val after = if (afterIndex >= text.length) ' ' else text[afterIndex]
            if (!before.isLetterOrDigit() && !after.isLetterOrDigit()) return true
            from = i + 1
        }
    }
}
