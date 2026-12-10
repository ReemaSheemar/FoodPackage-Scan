package com.akshi.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** One packaged food. Allergen and trace lists hold catalogue ids (see Allergens.kt). */
@Entity(tableName = "products")
data class Product(
    @PrimaryKey val barcode: String,
    val name: String,
    val brand: String = "",
    val quantity: String = "",
    val ingredients: String = "",
    val allergens: String = "",   // comma separated catalogue ids, declared "contains"
    val traces: String = "",      // comma separated catalogue ids, "may contain"
    val energyKcal100g: Double? = null,
    val sugar100g: Double? = null,
    val fat100g: Double? = null,
    val salt100g: Double? = null,
    val vegetarian: String = "",  // "veg", "nonveg" or ""
    val source: String = "seed",  // seed, openfoodfacts, label
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val allergenIds: Set<String> get() = allergens.split(',').filter { it.isNotBlank() }.toSet()
    val traceIds: Set<String> get() = traces.split(',').filter { it.isNotBlank() }.toSet()
}

@Entity(tableName = "favourites")
data class Favourite(
    @PrimaryKey val barcode: String,
    val name: String,
    val brand: String = "",
    val addedAt: Long = System.currentTimeMillis(),
)

@Dao
interface ProductDao {
    @Query("SELECT * FROM products WHERE barcode = :barcode LIMIT 1")
    suspend fun find(barcode: String): Product?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(product: Product)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(products: List<Product>)

    @Query("SELECT COUNT(*) FROM products")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM products")
    fun countFlow(): Flow<Int>
}

@Dao
interface FavouriteDao {
    @Query("SELECT * FROM favourites ORDER BY addedAt DESC")
    fun all(): Flow<List<Favourite>>

    @Query("SELECT EXISTS(SELECT 1 FROM favourites WHERE barcode = :barcode)")
    suspend fun isFavourite(barcode: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(favourite: Favourite)

    @Query("DELETE FROM favourites WHERE barcode = :barcode")
    suspend fun remove(barcode: String)
}

@Database(entities = [Product::class, Favourite::class], version = 1, exportSchema = false)
abstract class AkshiDatabase : RoomDatabase() {
    abstract fun products(): ProductDao
    abstract fun favourites(): FavouriteDao

    companion object {
        fun create(context: Context): AkshiDatabase =
            Room.databaseBuilder(context, AkshiDatabase::class.java, "akshi.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
