package com.akshi.app.domain

import java.util.Locale

/** One line of text the camera read, with its size on the package (bigger = more prominent). */
data class TextLine(val text: String, val height: Int, val top: Int)

enum class Side { FRONT, BACK, UNKNOWN }

data class FrontInfo(
    val name: String,
    val brand: String?,
    val quantity: String?,
    val prominent: List<String>,
    /** Other big lines on the front, like "The original caramelised biscuit" or a flavour. */
    val description: List<String> = emptyList(),
)

data class BackInfo(
    val ingredients: String?,
    val company: String?,
    val bestBefore: String?,
    val quantity: String?,
)

/**
 * Understands printed package text read by on-device OCR:
 * which side is facing the camera, and the useful facts on each side.
 */
object PackageText {
    // Words that only appear on the back of Indian (and most other) food packs.
    private val backMarkers = listOf(
        "ingredient", "nutrition", "nutritional", "energy", "kcal", "protein", "carbohydrate", "total fat",
        "sodium", "fssai", "mfg", "mfd", "manufactured", "marketed by", "mkd", "packed by", "packed on",
        "best before", "use by", "expiry", "exp.", "net wt", "net weight", "net quantity", "net qty", "mrp",
        "batch", "customer care", "consumer care", "allergen", "storage", "store in", "lic. no",
        "सामग्री", "पोषण", "ऊर्जा", "प्रोटीन", "निर्माता", "ਸਮੱਗਰੀ",
    )

    fun letters(text: String): Int = text.count { it.isLetter() }

    fun classify(text: String): Side {
        val lower = text.lowercase(Locale.ROOT)
        if (letters(text) < 6) return Side.UNKNOWN
        val hits = backMarkers.count { lower.contains(it) }
        val hasIngredients = lower.contains("ingredient") || lower.contains("सामग्री") || lower.contains("ਸਮੱਗਰੀ")
        return if (hasIngredients || hits >= 2) Side.BACK else Side.FRONT
    }

    private val quantityRegex = Regex(
        "(?i)\\b(\\d+(?:[.,]\\d+)?)\\s?(g|gm|gms|gram|grams|kg|ml|l|ltr|litre|liter)\\b"
    )

    fun quantity(text: String): String? = quantityRegex.find(text)?.let { m ->
        val unit = when (m.groupValues[2].lowercase(Locale.ROOT)) {
            "g", "gm", "gms", "gram", "grams" -> "grams"
            "kg" -> "kilograms"
            "ml" -> "millilitres"
            else -> "litres"
        }
        "${m.groupValues[1]} $unit"
    }

    /** Company names often printed as a logo, so OCR sees them as a normal word. */
    private val knownBrands = listOf(
        "Lotus", "Britannia", "Parle", "Haldiram's", "Haldirams", "Haldiram", "Nestlé", "Nestle", "Cadbury", "Amul",
        "Sunfeast", "ITC", "Bikaji", "Balaji", "Lay's", "Lays", "Kurkure", "Bingo", "Unibic", "McVitie's", "Anmol",
        "Priyagold", "Bikanervala", "Mother Dairy", "Patanjali", "MTR", "Tata", "Dabur", "Everest", "MDH", "Kissan",
        "Knorr", "Saffola", "Fortune", "Aashirvaad", "Quaker", "Kellogg's", "Kelloggs", "Kinder", "Ferrero", "Hershey's",
        "Oreo", "Maggi", "Ching's", "Yippee", "Too Yumm", "Cremica", "Dukes", "Karachi Bakery", "Paper Boat", "Act II",
        "Pringles", "Doritos", "Uncle Chipps", "Heinz", "Del Monte", "Mondelez", "PepsiCo", "Bournvita", "Horlicks",
    )

    /** Famous products whose company name is often not readable on the front. */
    private val productMakers = mapOf(
        "biscoff" to "Lotus", "maggi" to "Nestlé", "kitkat" to "Nestlé", "kit kat" to "Nestlé", "munch" to "Nestlé",
        "dairy milk" to "Cadbury", "5 star" to "Cadbury", "perk" to "Cadbury", "oreo" to "Cadbury", "bournvita" to "Cadbury",
        "good day" to "Britannia", "bourbon" to "Britannia", "marie gold" to "Britannia", "nutrichoice" to "Britannia",
        "50-50" to "Britannia", "treat" to "Britannia", "parle-g" to "Parle", "parle g" to "Parle", "monaco" to "Parle",
        "krackjack" to "Parle", "hide & seek" to "Parle", "hide and seek" to "Parle", "dark fantasy" to "Sunfeast",
        "bounce" to "Sunfeast", "yippee" to "Sunfeast", "kurkure" to "PepsiCo", "nutella" to "Ferrero",
        "aloo bhujia" to "Haldiram's", "horlicks" to "Horlicks",
    )

    fun brandIn(text: String): String? {
        val lower = " " + text.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}'&\\-]+"), " ") + " "
        return knownBrands.firstOrNull { lower.contains(" " + it.lowercase(Locale.ROOT) + " ") }
            ?.let { b -> if (b == "Haldirams" || b == "Haldiram") "Haldiram's" else if (b == "Nestle") "Nestlé" else if (b == "Lays") "Lay's" else if (b == "Kelloggs") "Kellogg's" else b }
    }

    fun makerOf(name: String): String? {
        val lower = " " + name.lowercase(Locale.ROOT) + " "
        return productMakers.entries.firstOrNull { (k, _) -> lower.contains(k) }?.value
    }

    /**
     * Product name = the biggest words; brand = the trademarked line (® or ™), a known company name
     * (Lotus, Britannia, Parle ...) or the known maker of a famous product (Biscoff = Lotus);
     * description = the next big lines, like "The original caramelised biscuit".
     */
    fun front(lines: List<TextLine>, text: String): FrontInfo {
        val useful = lines
            .map { it.copy(text = it.text.trim()) }
            .filter { l -> letters(l.text) >= 3 && letters(l.text) >= l.text.count { it.isDigit() } }
            .filterNot { quantityRegex.containsMatchIn(it.text) && letters(it.text) < 8 }
        val tmLine = useful.firstOrNull { it.text.contains('®') || it.text.contains('™') }
        val tmBrand = tmLine?.text?.replace("®", "")?.replace("™", "")?.trim()?.takeIf { it.isNotEmpty() }
        // A line that is only a known company name is the brand, not the product name.
        val companyLine = useful.firstOrNull { l -> brandIn(l.text)?.let { b -> letters(l.text) <= letters(b) + 2 } == true }
        val brandLine = if (tmLine != null && (companyLine == null || tmLine === companyLine)) tmLine else companyLine ?: tmLine
        val byProminence = useful.sortedByDescending { it.height }
        val candidates = byProminence.filter { it !== brandLine && it !== tmLine }
        val first = candidates.firstOrNull()
        var name = first?.text ?: byProminence.firstOrNull()?.text ?: text.lineSequence().firstOrNull { letters(it) >= 3 }.orEmpty()
        val nameLines = mutableListOf<TextLine>()
        first?.let { nameLines += it }
        // Two big lines stacked together are usually one name ("Aloo" / "Bhujia").
        val second = candidates.getOrNull(1)
        if (first != null && second != null && second.height >= first.height * 0.8 &&
            kotlin.math.abs(second.top - first.top) < first.height * 2.2
        ) {
            name = if (second.top < first.top) "${second.text} ${first.text}" else "${first.text} ${second.text}"
            nameLines += second
        }
        name = tidy(name.replace("®", "").replace("™", ""))
        val brand = when {
            brandLine === companyLine && companyLine != null -> brandIn(companyLine.text)
            tmBrand != null -> tidy(tmBrand)
            else -> null
        } ?: brandIn(text) ?: makerOf(name)
        val description = candidates
            .filter { it !in nameLines && !isBackish(it.text) && letters(it.text) >= 6 && it.text.trim().contains(' ') }
            .filterNot { brand != null && it.text.equals(brand, ignoreCase = true) }
            .take(2)
            .sortedBy { it.top }
            .map { tidy(it.text) }
        return FrontInfo(
            name = name,
            brand = brand?.takeUnless { name.contains(it, ignoreCase = true) && name.length <= it.length + 2 },
            quantity = quantity(text),
            prominent = byProminence.take(4).map { tidy(it.text) },
            description = description,
        )
    }

    private fun isBackish(line: String): Boolean {
        val lower = line.lowercase(Locale.ROOT)
        return backMarkers.any { lower.contains(it) } || quantityRegex.containsMatchIn(line)
    }

    private val companyRegex = Regex(
        "(?i)(?:manufactured|marketed|mfd\\.?|mkd\\.?|packed)\\s*(?:&\\s*marketed\\s*)?(?:by|for)\\s*[:\\-]?\\s*([^,\\n]{3,60})"
    )
    private val bestBeforeRegex = Regex(
        "(?i)(?:best before|use by|expiry|exp\\.?\\s*date|exp)\\s*[:\\-]?\\s*([^\\n]{2,40})"
    )

    fun back(text: String): BackInfo {
        val company = companyRegex.find(text)?.groupValues?.get(1)?.let { tidy(it) }?.takeIf { letters(it) >= 3 }
        val best = bestBeforeRegex.find(text)?.groupValues?.get(1)?.let { tidy(it) }?.takeIf { it.any(Char::isLetterOrDigit) }
        return BackInfo(
            ingredients = Allergens.extractIngredients(text),
            company = company,
            bestBefore = best,
            quantity = quantity(text),
        )
    }

    private fun tidy(s: String) = s.replace(Regex("\\s+"), " ").trim().trim(':', '-', ',', '.', '|')
}
