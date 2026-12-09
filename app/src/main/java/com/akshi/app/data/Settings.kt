package com.akshi.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale

enum class AppLanguage(val tag: String, val locale: Locale) {
    ENGLISH("en", Locale("en", "IN")),
    HINDI("hi", Locale("hi", "IN")),
    PUNJABI("pa", Locale("pa", "IN"));

    companion object {
        fun fromTag(tag: String?): AppLanguage = entries.firstOrNull { it.tag == tag } ?: ENGLISH
    }
}

enum class AppTheme { SYSTEM, LIGHT, DARK, HIGH_CONTRAST }

enum class Verbosity { SHORT, DETAILED }

data class Account(val kind: String, val id: String) // kind = "google" or "phone"

data class AppSettings(
    val onboarded: Boolean = false,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val theme: AppTheme = AppTheme.SYSTEM,
    val speechRate: Float = 1.0f,
    val vibration: Boolean = true,
    val boldText: Boolean = false,
    val verbosity: Verbosity = Verbosity.SHORT,
    val allergens: Set<String> = emptySet(),
    val account: Account? = null,
    val lastProductSync: Long = 0L,
)

private val Context.dataStore by preferencesDataStore(name = "akshi_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val onboarded = booleanPreferencesKey("onboarded")
        val language = stringPreferencesKey("language")
        val theme = stringPreferencesKey("theme")
        val speechRate = floatPreferencesKey("speech_rate")
        val vibration = booleanPreferencesKey("vibration")
        val boldText = booleanPreferencesKey("bold_text")
        val verbosity = stringPreferencesKey("verbosity")
        val allergens = stringPreferencesKey("allergens")
        val accountKind = stringPreferencesKey("account_kind")
        val accountId = stringPreferencesKey("account_id")
        val lastSync = longPreferencesKey("last_sync")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p -> p.toSettings() }

    private fun Preferences.toSettings(): AppSettings {
        val kind = this[Keys.accountKind]
        val id = this[Keys.accountId]
        return AppSettings(
            onboarded = this[Keys.onboarded] ?: false,
            language = AppLanguage.fromTag(this[Keys.language] ?: defaultLanguageTag()),
            theme = this[Keys.theme]?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() } ?: AppTheme.SYSTEM,
            speechRate = this[Keys.speechRate] ?: 1.0f,
            vibration = this[Keys.vibration] ?: true,
            boldText = this[Keys.boldText] ?: false,
            verbosity = this[Keys.verbosity]?.let { runCatching { Verbosity.valueOf(it) }.getOrNull() } ?: Verbosity.SHORT,
            allergens = this[Keys.allergens]?.split(',')?.filter { it.isNotBlank() }?.toSet() ?: emptySet(),
            account = if (kind != null && id != null) Account(kind, id) else null,
            lastProductSync = this[Keys.lastSync] ?: 0L,
        )
    }

    private fun defaultLanguageTag(): String {
        val sys = Locale.getDefault().language
        return if (sys == "hi" || sys == "pa") sys else "en"
    }

    suspend fun setOnboarded(value: Boolean) = context.dataStore.edit { it[Keys.onboarded] = value }
    suspend fun setLanguage(value: AppLanguage) = context.dataStore.edit { it[Keys.language] = value.tag }
    suspend fun setTheme(value: AppTheme) = context.dataStore.edit { it[Keys.theme] = value.name }
    suspend fun setSpeechRate(value: Float) = context.dataStore.edit { it[Keys.speechRate] = value }
    suspend fun setVibration(value: Boolean) = context.dataStore.edit { it[Keys.vibration] = value }
    suspend fun setBoldText(value: Boolean) = context.dataStore.edit { it[Keys.boldText] = value }
    suspend fun setVerbosity(value: Verbosity) = context.dataStore.edit { it[Keys.verbosity] = value.name }
    suspend fun setLastSync(value: Long) = context.dataStore.edit { it[Keys.lastSync] = value }

    suspend fun setAllergens(value: Set<String>) =
        context.dataStore.edit { it[Keys.allergens] = value.sorted().joinToString(",") }

    suspend fun setAccount(value: Account?) = context.dataStore.edit {
        if (value == null) {
            it.remove(Keys.accountKind); it.remove(Keys.accountId)
        } else {
            it[Keys.accountKind] = value.kind; it[Keys.accountId] = value.id
        }
    }
}
