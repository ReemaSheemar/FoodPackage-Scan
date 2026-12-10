package com.akshi.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.akshi.app.domain.Allergens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Offline-first product lookup:
 * 1. the local Room database (seeded from assets, filled by syncs and past online lookups),
 * 2. if the phone is online, Open Food Facts, and the answer is saved for next time offline.
 */
class ProductRepository(
    private val context: Context,
    private val db: AkshiDatabase,
) {
    private val dao = db.products()

    suspend fun seedIfEmpty() = withContext(Dispatchers.IO) {
        if (dao.count() > 0) return@withContext
        val json = context.assets.open("products_seed.json").bufferedReader().use { it.readText() }
        val arr = JSONArray(json)
        val list = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Product(
                barcode = o.getString("barcode"),
                name = o.getString("name"),
                brand = o.optString("brand"),
                quantity = o.optString("quantity"),
                ingredients = o.optString("ingredients"),
                allergens = o.optString("allergens"),
                traces = o.optString("traces"),
                energyKcal100g = o.optDoubleOrNull("energy_kcal_100g"),
                sugar100g = o.optDoubleOrNull("sugar_100g"),
                fat100g = o.optDoubleOrNull("fat_100g"),
                salt100g = o.optDoubleOrNull("salt_100g"),
                vegetarian = o.optString("vegetarian"),
                source = "seed",
            )
        }
        dao.upsertAll(list)
    }

    suspend fun count(): Int = dao.count()

    suspend fun saveFromLabel(product: Product) = dao.upsert(product)

    sealed interface Lookup {
        data class Found(val product: Product, val fromInternet: Boolean) : Lookup
        data object NotFound : Lookup
        data object OfflineNotFound : Lookup
    }

    suspend fun lookup(barcode: String): Lookup = withContext(Dispatchers.IO) {
        dao.find(barcode)?.let { return@withContext Lookup.Found(it, false) }
        if (!isOnline()) return@withContext Lookup.OfflineNotFound
        val online = runCatching { fetchOne(barcode) }.getOrNull()
        if (online != null) {
            dao.upsert(online)
            Lookup.Found(online, true)
        } else {
            Lookup.NotFound
        }
    }

    fun isOnline(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * Downloads Indian products from Open Food Facts into the offline database.
     * Returns how many products were saved.
     */
    suspend fun syncIndianProducts(pages: Int = 5, pageSize: Int = 200): Int = withContext(Dispatchers.IO) {
        if (!isOnline()) return@withContext 0
        var saved = 0
        for (page in 1..pages) {
            val url = "$OFF/api/v2/search?countries_tags_en=india&page=$page&page_size=$pageSize" +
                "&sort_by=unique_scans_n&fields=$FIELDS"
            val body = runCatching { get(url) }.getOrNull() ?: break
            val products = JSONObject(body).optJSONArray("products") ?: break
            val list = (0 until products.length()).mapNotNull { parse(products.getJSONObject(it)) }
            if (list.isEmpty()) break
            dao.upsertAll(list)
            saved += list.size
        }
        saved
    }

    private fun fetchOne(barcode: String): Product? {
        val body = get("$OFF/api/v2/product/$barcode.json?fields=$FIELDS")
        val root = JSONObject(body)
        if (root.optInt("status") != 1) return null
        return parse(root.getJSONObject("product"), barcode)
    }

    private fun parse(o: JSONObject, fallbackCode: String? = null): Product? {
        val code = o.optString("code").ifBlank { fallbackCode ?: return null }
        val name = listOf("product_name_en", "product_name", "product_name_hi", "generic_name")
            .map { o.optString(it).trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val ingredients = listOf("ingredients_text_en", "ingredients_text", "ingredients_text_hi")
            .map { o.optString(it).trim() }.firstOrNull { it.isNotEmpty() } ?: ""
        val allergenTags = o.optJSONArray("allergens_tags").toStringList()
        val traceTags = o.optJSONArray("traces_tags").toStringList()
        val fromText = if (ingredients.isNotBlank()) Allergens.scanText(ingredients) else null
        val contains = Allergens.fromOffTags(allergenTags) + (fromText?.contains ?: emptySet())
        val traces = (Allergens.fromOffTags(traceTags) + (fromText?.mayContain ?: emptySet())) - contains
        val n = o.optJSONObject("nutriments")
        val labels = o.optJSONArray("labels_tags").toStringList()
        val veg = when {
            labels.any { it.contains("non-vegetarian") } -> "nonveg"
            labels.any { it.contains("vegetarian") || it.contains("vegan") } -> "veg"
            else -> ""
        }
        return Product(
            barcode = code,
            name = name,
            brand = o.optString("brands").split(',').firstOrNull()?.trim().orEmpty(),
            quantity = o.optString("quantity").trim(),
            ingredients = ingredients,
            allergens = contains.joinToString(","),
            traces = traces.joinToString(","),
            energyKcal100g = n?.optDoubleOrNull("energy-kcal_100g"),
            sugar100g = n?.optDoubleOrNull("sugars_100g"),
            fat100g = n?.optDoubleOrNull("fat_100g"),
            salt100g = n?.optDoubleOrNull("salt_100g"),
            vegetarian = veg,
            source = "openfoodfacts",
        )
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 6000
        conn.readTimeout = 10000
        conn.setRequestProperty("User-Agent", "Akshi/0.1 (Android; accessibility food scanner)")
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val OFF = "https://world.openfoodfacts.org"
        const val FIELDS = "code,product_name,product_name_en,product_name_hi,generic_name,brands,quantity," +
            "ingredients_text,ingredients_text_en,ingredients_text_hi,allergens_tags,traces_tags,nutriments,labels_tags"
    }
}

private fun JSONArray?.toStringList(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { optString(it) }

private fun JSONObject.optDoubleOrNull(key: String): Double? =
    if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null
