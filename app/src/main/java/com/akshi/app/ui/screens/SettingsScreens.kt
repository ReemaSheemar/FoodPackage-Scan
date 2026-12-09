package com.akshi.app.ui.screens

import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.akshi.app.R
import com.akshi.app.container
import com.akshi.app.data.Account
import com.akshi.app.data.AppLanguage
import com.akshi.app.data.AppTheme
import com.akshi.app.data.Verbosity
import com.akshi.app.ui.components.OptionRow
import com.akshi.app.ui.theme.Akshi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
private fun SectionLabel(text: String) {
    Text(
        text, color = Akshi.colors.textSecondary, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val s by c.settings.collectAsState()
    val settings = s ?: return
    var syncing by remember { mutableStateOf(false) }
    var productCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        productCount = c.db.products().count()
        c.speaker.speak(c.text(R.string.settings_spoken))
    }

    fun say(id: Int, vararg args: Any) = scope.launch { c.speaker.speak(c.text(id, *args)) }

    ListScreen(onBack, stringResource(R.string.settings_title), null) {
        SectionLabel(stringResource(R.string.language_title))
        AppLanguage.entries.forEach { lang ->
            val label = when (lang) { AppLanguage.ENGLISH -> "English"; AppLanguage.HINDI -> "हिन्दी"; AppLanguage.PUNJABI -> "ਪੰਜਾਬੀ" }
            OptionRow(label, {
                scope.launch {
                    c.settingsRepo.setLanguage(lang)
                    c.speaker.speak(c.strings(lang).getString(R.string.language_chosen))
                }
            }, icon = Icons.Rounded.Translate, selected = settings.language == lang)
        }

        SectionLabel(stringResource(R.string.theme_title))
        listOf(
            Triple(AppTheme.SYSTEM, R.string.theme_system, Icons.Rounded.PhoneAndroid),
            Triple(AppTheme.LIGHT, R.string.theme_light, Icons.Rounded.LightMode),
            Triple(AppTheme.DARK, R.string.theme_dark, Icons.Rounded.DarkMode),
            Triple(AppTheme.HIGH_CONTRAST, R.string.theme_high_contrast, Icons.Rounded.Contrast),
        ).forEach { (theme, label, icon) ->
            val name = stringResource(label)
            OptionRow(name, {
                scope.launch { c.settingsRepo.setTheme(theme); c.speaker.speak(c.text(R.string.theme_preview, name)) }
            }, icon = icon, selected = settings.theme == theme)
        }

        SectionLabel(stringResource(R.string.speech_speed))
        listOf(0.8f to R.string.speed_slow, 1.0f to R.string.speed_normal, 1.3f to R.string.speed_fast, 1.6f to R.string.speed_very_fast)
            .forEach { (rate, label) ->
                OptionRow(stringResource(label), {
                    scope.launch {
                        c.settingsRepo.setSpeechRate(rate)
                        c.speaker.setRate(rate)
                        c.speaker.speak(c.text(R.string.speed_sample))
                    }
                }, icon = Icons.Rounded.Speed, selected = kotlin.math.abs(settings.speechRate - rate) < 0.05f)
            }

        SectionLabel(stringResource(R.string.detail_level))
        OptionRow(stringResource(R.string.detail_short), {
            scope.launch { c.settingsRepo.setVerbosity(Verbosity.SHORT) }; say(R.string.detail_short_spoken)
        }, icon = Icons.Rounded.RecordVoiceOver, selected = settings.verbosity == Verbosity.SHORT)
        OptionRow(stringResource(R.string.detail_detailed), {
            scope.launch { c.settingsRepo.setVerbosity(Verbosity.DETAILED) }; say(R.string.detail_detailed_spoken)
        }, icon = Icons.Rounded.RecordVoiceOver, selected = settings.verbosity == Verbosity.DETAILED)

        SectionLabel(stringResource(R.string.feedback))
        OptionRow(stringResource(R.string.vibration), {
            scope.launch {
                val on = !settings.vibration
                c.settingsRepo.setVibration(on)
                c.haptics.enabled = on
                if (on) c.haptics.success()
                c.speaker.speak(c.text(if (on) R.string.vibration_on else R.string.vibration_off))
            }
        }, icon = Icons.Rounded.Vibration, value = stringResource(if (settings.vibration) R.string.on else R.string.off), selected = settings.vibration)
        OptionRow(stringResource(R.string.bold_text), {
            scope.launch { c.settingsRepo.setBoldText(!settings.boldText) }
        }, icon = Icons.Rounded.FormatBold, value = stringResource(if (settings.boldText) R.string.on else R.string.off), selected = settings.boldText)

        SectionLabel(stringResource(R.string.offline_database))
        OptionRow(stringResource(R.string.update_products), {
            if (syncing) return@OptionRow
            scope.launch {
                if (!c.products.isOnline()) { c.speaker.speak(c.text(R.string.update_needs_internet)); return@launch }
                syncing = true
                c.speaker.speak(c.text(R.string.updating))
                val saved = c.products.syncIndianProducts()
                if (saved > 0) c.settingsRepo.setLastSync(System.currentTimeMillis())
                productCount = c.db.products().count()
                syncing = false
                c.speaker.speak(c.text(R.string.update_done, saved, productCount))
            }
        }, icon = Icons.Rounded.Sync, value = stringResource(R.string.products_saved, productCount))

        SectionLabel(stringResource(R.string.help))
        OptionRow(stringResource(R.string.help_replay), { say(R.string.help_spoken) }, icon = Icons.Rounded.HelpOutline)
    }
}

@Composable
fun ProfileScreen(onBack: () -> Unit, onAllergens: () -> Unit, onFavourites: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val s by c.settings.collectAsState()
    val settings = s ?: return
    val favourites by c.favourites.all().collectAsState(initial = emptyList())
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val name = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (result.resultCode == Activity.RESULT_OK && name != null) {
            scope.launch { c.settingsRepo.setAccount(Account("google", name)); c.speaker.speak(c.text(R.string.signed_in_as, name)) }
        }
    }
    LaunchedEffect(Unit) {
        val st = c.settingsRepo.settings.first()
        val who = st.account?.id ?: c.text(R.string.not_signed_in)
        c.speaker.speak(c.text(R.string.profile_spoken, who, st.allergens.size, c.favourites.all().first().size))
    }
    ListScreen(onBack, stringResource(R.string.profile_title), null) {
        val account = settings.account
        OptionRow(
            account?.id ?: stringResource(R.string.not_signed_in),
            { if (account == null) picker.launch(AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null)) },
            icon = Icons.Rounded.AccountCircle,
            value = when (account?.kind) {
                "google" -> stringResource(R.string.google_account)
                "phone" -> stringResource(R.string.phone_account)
                else -> stringResource(R.string.signin_google)
            },
        )
        OptionRow(stringResource(R.string.allergens_title), onAllergens, icon = Icons.Rounded.Shield,
            value = stringResource(R.string.count_items, settings.allergens.size))
        OptionRow(stringResource(R.string.favourites_title), onFavourites, icon = Icons.Rounded.Favorite,
            value = stringResource(R.string.count_items, favourites.size))
        if (account != null) {
            OptionRow(stringResource(R.string.sign_out), {
                scope.launch { c.settingsRepo.setAccount(null); c.speaker.speak(c.text(R.string.signed_out)) }
            }, icon = Icons.Rounded.Logout)
        }
    }
}
