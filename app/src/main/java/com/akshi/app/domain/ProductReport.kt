package com.akshi.app.domain

import com.akshi.app.data.Product

/** What a scan means for this user's allergy profile. Never says "safe". */
enum class AllergenStatus { CONTAINS, MAY_CONTAIN, NONE_FOUND, UNKNOWN, NO_PROFILE }

data class AllergenReport(
    val status: AllergenStatus,
    val matched: Set<String>,      // user allergens that are in the product
    val contains: Set<String>,     // every allergen the product contains
    val mayContain: Set<String>,   // every allergen it may contain
    val fromLabelReading: Boolean,
)

object ProductReport {
    fun evaluate(product: Product, userAllergens: Set<String>, fromLabelReading: Boolean = false): AllergenReport {
        val text = if (product.ingredients.isNotBlank()) Allergens.scanText(product.ingredients) else null
        val contains = product.allergenIds + (text?.contains ?: emptySet())
        val may = (product.traceIds + (text?.mayContain ?: emptySet())) - contains
        val known = product.ingredients.isNotBlank() || product.allergens.isNotBlank()
        val hit = contains intersect userAllergens
        val mayHit = may intersect userAllergens
        val status = when {
            hit.isNotEmpty() -> AllergenStatus.CONTAINS
            mayHit.isNotEmpty() -> AllergenStatus.MAY_CONTAIN
            !known -> AllergenStatus.UNKNOWN
            userAllergens.isEmpty() -> AllergenStatus.NO_PROFILE
            else -> AllergenStatus.NONE_FOUND
        }
        return AllergenReport(status, if (hit.isNotEmpty()) hit else mayHit, contains, may, fromLabelReading)
    }
}
