package com.akshi.app.domain

import java.util.Locale

/** One line of text the camera read, with its size on the package (bigger = more prominent). */
data class TextLine(val text: String, val height: Int, val top: Int)

enum class Side { FRONT, BACK, UNKNOWN }

data class FrontInfo(val name: String, val brand: String?, val quantity: String?, val prominent: List<String>)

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

    /** Product name = the biggest words; brand = the trademarked line (® or ™) when there is one. */
    fun front(lines: List<TextLine>, text: String): FrontInfo {
        val useful = lines
            .map { it.copy(text = it.text.trim()) }
            .filter { l -> letters(l.text) >= 3 && letters(l.text) >= l.text.count { it.isDigit() } }
            .filterNot { quantityRegex.containsMatchIn(it.text) && letters(it.text) < 8 }
        val brandLine = useful.firstOrNull { it.text.contains('®') || it.text.contains('™') }
        val brand = brandLine?.text?.replace("®", "")?.replace("™", "")?.trim()?.takeIf { it.isNotEmpty() }
        val byProminence = useful.sortedByDescending { it.height }
        val candidates = byProminence.filter { it !== brandLine }
        val first = candidates.firstOrNull()
        var name = first?.text ?: byProminence.firstOrNull()?.text ?: text.lineSequence().firstOrNull { letters(it) >= 3 }.orEmpty()
        // Two big lines stacked together are usually one name ("Aloo" / "Bhujia").
        val second = candidates.getOrNull(1)
        if (first != null && second != null && second.height >= first.height * 0.8 &&
            kotlin.math.abs(second.top - first.top) < first.height * 2.2
        ) {
            name = if (second.top < first.top) "${second.text} ${first.text}" else "${first.text} ${second.text}"
        }
        return FrontInfo(
            name = tidy(name),
            brand = brand?.let { tidy(it) },
            quantity = quantity(text),
            prominent = byProminence.take(4).map { tidy(it.text) },
        )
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
