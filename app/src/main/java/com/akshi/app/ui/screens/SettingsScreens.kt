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
import com.akshi.app.AppContainer
import com.akshi.app.speech.VoiceCommands
import com.akshi.app.speech.VoiceCommands.Command
import com.akshi.app.ui.VoiceOption
import com.akshi.app.ui.accountName
import com.akshi.app.ui.askChoice
import com.akshi.app.ui.converse
import com.akshi.app.ui.googleAccountPicker
import com.akshi.app.ui.matchOption
import com.akshi.app.ui.rememberActivityResult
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

private fun AppContainer.opt(id: String, labelRes: Int, vararg words: String) = VoiceOption(id, text(labelRes), words.toList())

private fun AppContainer.languageOpts() = listOf(
    VoiceOption("en", "English", listOf("english", "angrezi", "इंग्लिश", "अंग्रेज़ी", "अंग्रेजी", "ਇੰਗਲਿਸ਼", "ਅੰਗਰੇਜ਼ੀ")),
    VoiceOption("hi", "हिन्दी", listOf("hindi", "हिंदी", "हिन्दी", "ਹਿੰਦੀ")),
    VoiceOption("pa", "ਪੰਜਾਬੀ", listOf("punjabi", "panjabi", "पंजाबी", "ਪੰਜਾਬੀ")),
)

private fun AppContainer.themeOpts() = listOf(
    opt("LIGHT", R.string.theme_light, "light", "लाइट", "ਲਾਈਟ"),
    opt("DARK", R.string.theme_dark, "dark", "डार्क", "ਡਾਰਕ"),
    opt("HIGH_CONTRAST", R.string.theme_high_contrast, "high contrast", "contrast", "हाई कंट्रास्ट", "कंट्रास्ट", "ਹਾਈ ਕੰਟ੍ਰਾਸਟ", "ਕੰਟ੍ਰਾਸਟ"),
)

private val speeds = mapOf("slow" to 0.8f, "normal" to 1.0f, "fast" to 1.3f, "very_fast" to 1.6f)

private fun AppContainer.speedOpts() = listOf(
    opt("slow", R.string.speed_slow, "slow", "slowly", "dheere", "dheemi", "धीमी", "धीरे", "धीमा", "ਹੌਲੀ"),
    opt("normal", R.string.speed_normal, "normal", "samanya", "सामान्य", "नॉर्मल", "ਆਮ", "ਨਾਰਮਲ"),
    opt("fast", R.string.speed_fast, "fast", "tez", "तेज़", "तेज", "ਤੇਜ਼", "ਤੇਜ"),
    opt("very_fast", R.string.speed_very_fast, "very fast", "bahut tez", "बहुत तेज़", "बहुत तेज", "ਬਹੁਤ ਤੇਜ਼", "ਬਹੁਤ ਤੇਜ"),
)

private fun AppContainer.detailOpts() = listOf(
    opt("SHORT", R.string.detail_short, "short", "chhota", "छोटा", "कम", "ਛੋਟਾ", "ਘੱਟ"),
    opt("DETAILED", R.string.detail_detailed, "detailed", "full", "vistar", "विस्तार", "पूरा", "ਵਿਸਥਾਰ", "ਪੂਰਾ"),
)

/** "On" or "off" by voice. Yes counts as on and no as off. */
private suspend fun AppContainer.askOnOff(name: String, current: Boolean): Boolean {
    val on = text(R.string.on)
    val off = text(R.string.off)
    val prompt = text(R.string.on_off_prompt, name, if (current) on else off)
    return converse(prompt, text(R.string.hint_on_off), listOf(on, off)) { heard ->
        when {
            heard == on -> true
            heard == off -> false
            VoiceCommands.saysAny(heard, listOf("on", "chalu", "चालू", "ऑन", "ਚਾਲੂ", "ਆਨ")) -> true
            VoiceCommands.saysAny(heard, listOf("off", "band", "बंद", "ऑफ़", "ऑफ", "ਬੰਦ", "ਆਫ਼")) -> false
            else -> VoiceCommands.yesNo(heard)
        }
    }
}

private suspend fun AppContainer.applyLanguage(lang: AppLanguage) {
    settingsRepo.setLanguage(lang)
    settings.first { it?.language == lang }
    speaker.setLanguage(lang.locale)
    speaker.speak(text(R.string.language_chosen))
}

private suspend fun AppContainer.applyTheme(id: String) {
    val theme = AppTheme.valueOf(id)
    settingsRepo.setTheme(theme)
    val name = text(when (theme) { AppTheme.DARK -> R.string.theme_dark; AppTheme.HIGH_CONTRAST -> R.string.theme_high_contrast; else -> R.string.theme_light })
    speaker.speak(text(R.string.theme_preview, name))
}

private suspend fun AppContainer.applySpeed(id: String) {
    val rate = speeds[id] ?: 1.0f
    settingsRepo.setSpeechRate(rate)
    speaker.setRate(rate)
    speaker.speak(text(R.string.speed_sample))
}

private suspend fun AppContainer.applyDetail(id: String) {
    val v = Verbosity.valueOf(id)
    settingsRepo.setVerbosity(v)
    speaker.speak(text(if (v == Verbosity.SHORT) R.string.detail_short_spoken else R.string.detail_detailed_spoken))
}

private suspend fun AppContainer.applyVibration(on: Boolean) {
    settingsRepo.setVibration(on)
    haptics.enabled = on
    if (on) haptics.success()
    speaker.speak(text(if (on) R.string.vibration_on else R.string.vibration_off))
}

private suspend fun AppContainer.updateProducts(onCount: (Int) -> Unit) {
    if (!products.isOnline()) { speaker.speak(text(R.string.update_needs_internet)); return }
    speaker.speak(text(R.string.updating))
    val saved = products.syncIndianProducts()
    if (saved > 0) settingsRepo.setLastSync(System.currentTimeMillis())
    val count = db.products().count()
    onCount(count)
    speaker.speak(text(R.string.update_done, saved, count))
}

/**
 * Settings by voice (Reem, Dec 10: blind users must never need to tap). Akshi lists the settings,
 * the user says one ("speed"), Akshi asks for the new value ("fast"), saves it and asks "anything else?".
 * Saying a value straight away ("Hindi", "dark", "very fast") also works. "Back" leaves.
 */
private suspend fun AppContainer.settingsByVoice(firstPrompt: String, onBack: () -> Unit, onCount: (Int) -> Unit) {
    val hint = text(R.string.hint_settings)
    val topics = listOf(
        VoiceOption("language", text(R.string.language_title), listOf("language", "bhasha", "भाषा", "ਭਾਸ਼ਾ")),
        VoiceOption("theme", text(R.string.theme_title), listOf("theme", "colour", "color", "थीम", "रंग", "ਥੀਮ", "ਰੰਗ")),
        VoiceOption("speed", text(R.string.speech_speed), listOf("speed", "speech speed", "gati", "गति", "स्पीड", "ਗਤੀ", "ਸਪੀਡ")),
        VoiceOption("detail", text(R.string.detail_level), listOf("detail", "detail level", "jankari", "जानकारी", "ਜਾਣਕਾਰੀ")),
        VoiceOption("vibration", text(R.string.vibration), listOf("vibration", "vibrate", "वाइब्रेशन", "कंपन", "ਵਾਈਬ੍ਰੇਸ਼ਨ")),
        VoiceOption("bold", text(R.string.bold_text), listOf("bold", "bold text", "मोटे", "मोटे अक्षर", "बोल्ड", "ਮੋਟੇ", "ਮੋਟੇ ਅੱਖਰ", "ਬੋਲਡ")),
        VoiceOption("update", text(R.string.update_products), listOf("update", "update products", "अपडेट", "ਅੱਪਡੇਟ", "ਅਪਡੇਟ")),
        VoiceOption("help", text(R.string.help), VoiceCommands.wordsFor(Command.HELP)),
        VoiceOption("back", text(R.string.back), VoiceCommands.wordsFor(Command.BACK) + VoiceCommands.wordsFor(Command.DONE) +
            VoiceCommands.wordsFor(Command.NO) + VoiceCommands.wordsFor(Command.SCAN)),
    )
    var prompt = firstPrompt
    while (true) {
        // A value said straight away is understood too.
        val picked: Pair<String, String> = converse(prompt, hint) { heard ->
            matchOption(heard, topics)?.let { return@converse it.id to "" }
            matchOption(heard, languageOpts())?.let { return@converse "language" to it.id }
            matchOption(heard, themeOpts())?.let { return@converse "theme" to it.id }
            matchOption(heard, speedOpts())?.let { return@converse "speed" to it.id }
            null
        }
        val (topic, value) = picked
        when (topic) {
            "language" -> applyLanguage(AppLanguage.fromTag(value.ifEmpty {
                askChoice(text(R.string.language_prompt), text(R.string.language_body), languageOpts()).id
            }))
            "theme" -> applyTheme(value.ifEmpty { askChoice(text(R.string.theme_prompt), text(R.string.theme_body), themeOpts()).id })
            "speed" -> applySpeed(value.ifEmpty { askChoice(text(R.string.speed_prompt), text(R.string.speed_prompt), speedOpts()).id })
            "detail" -> applyDetail(askChoice(text(R.string.detail_prompt), text(R.string.detail_prompt), detailOpts()).id)
            "vibration" -> applyVibration(askOnOff(text(R.string.vibration), settings.value?.vibration ?: true))
            "bold" -> {
                val on = askOnOff(text(R.string.bold_text), settings.value?.boldText ?: false)
                settingsRepo.setBoldText(on)
                speaker.speak(text(R.string.saved_setting))
            }
            "update" -> updateProducts(onCount)
            "help" -> speaker.speak(text(R.string.help_spoken))
            else -> { speaker.speak(text(R.string.going_back)); onBack(); return }
        }
        prompt = text(R.string.anything_else, text(R.string.settings_prompt))
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val s by c.settings.collectAsState()
    val settings = s ?: return
    var syncing by remember { mutableStateOf(false) }
    var productCount by remember { mutableIntStateOf(0) }
    var round by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(round, busy) {
        productCount = c.db.products().count()
        if (busy) return@LaunchedEffect
        val first = if (round == 0) c.text(R.string.settings_prompt)
        else c.text(R.string.anything_else, c.text(R.string.settings_prompt))
        c.settingsByVoice(first, onBack) { productCount = it }
    }

    // A tap stops the listening, makes the change (Akshi says what changed), then listening starts again.
    fun act(block: suspend AppContainer.() -> Unit) {
        scope.launch {
            busy = true          // stops the voice loop first, so the microphone doesn't hear Akshi
            c.speaker.stop()
            kotlinx.coroutines.delay(100)
            c.block()
            round++
            busy = false
        }
    }
    fun say(id: Int, vararg args: Any) = act { speaker.speak(text(id, *args)) }

    ListScreen(onBack, stringResource(R.string.settings_title), null) {
        SectionLabel(stringResource(R.string.language_title))
        AppLanguage.entries.forEach { lang ->
            val label = when (lang) { AppLanguage.ENGLISH -> "English"; AppLanguage.HINDI -> "हिन्दी"; AppLanguage.PUNJABI -> "ਪੰਜਾਬੀ" }
            OptionRow(label, { act { applyLanguage(lang) } }, icon = Icons.Rounded.Translate, selected = settings.language == lang)
        }

        SectionLabel(stringResource(R.string.theme_title))
        listOf(
            Triple(AppTheme.LIGHT, R.string.theme_light, Icons.Rounded.LightMode),
            Triple(AppTheme.DARK, R.string.theme_dark, Icons.Rounded.DarkMode),
            Triple(AppTheme.HIGH_CONTRAST, R.string.theme_high_contrast, Icons.Rounded.Contrast),
        ).forEach { (theme, label, icon) ->
            val name = stringResource(label)
            OptionRow(name, { act { applyTheme(theme.name) } }, icon = icon, selected = settings.theme == theme)
        }

        SectionLabel(stringResource(R.string.speech_speed))
        listOf(0.8f to R.string.speed_slow, 1.0f to R.string.speed_normal, 1.3f to R.string.speed_fast, 1.6f to R.string.speed_very_fast)
            .forEach { (rate, label) ->
                OptionRow(stringResource(label), {
                    act { applySpeed(speeds.entries.first { kotlin.math.abs(it.value - rate) < 0.01f }.key) }
                }, icon = Icons.Rounded.Speed, selected = kotlin.math.abs(settings.speechRate - rate) < 0.05f)
            }

        SectionLabel(stringResource(R.string.detail_level))
        OptionRow(stringResource(R.string.detail_short), { act { applyDetail(Verbosity.SHORT.name) } }, icon = Icons.Rounded.RecordVoiceOver, selected = settings.verbosity == Verbosity.SHORT)
        OptionRow(stringResource(R.string.detail_detailed), { act { applyDetail(Verbosity.DETAILED.name) } }, icon = Icons.Rounded.RecordVoiceOver, selected = settings.verbosity == Verbosity.DETAILED)

        SectionLabel(stringResource(R.string.feedback))
        OptionRow(stringResource(R.string.vibration), { act { applyVibration(!settings.vibration) } }, icon = Icons.Rounded.Vibration, value = stringResource(if (settings.vibration) R.string.on else R.string.off), selected = settings.vibration)
        OptionRow(stringResource(R.string.bold_text), {
            act { settingsRepo.setBoldText(!settings.boldText); speaker.speak(text(R.string.saved_setting)) }
        }, icon = Icons.Rounded.FormatBold, value = stringResource(if (settings.boldText) R.string.on else R.string.off), selected = settings.boldText)

        SectionLabel(stringResource(R.string.offline_database))
        OptionRow(stringResource(R.string.update_products), {
            if (syncing) return@OptionRow
            syncing = true
            act { updateProducts { productCount = it }; syncing = false }
        }, icon = Icons.Rounded.Sync, value = stringResource(R.string.products_saved, productCount))

        SectionLabel(stringResource(R.string.help))
        OptionRow(stringResource(R.string.help_replay), { say(R.string.help_spoken) }, icon = Icons.Rounded.HelpOutline)
    }
}

/**
 * Profile by voice: Akshi reads who is signed in and how many allergens and favourites are saved,
 * then the user says allergens, favourites, sign in / sign out, or back.
 */
@Composable
fun ProfileScreen(onBack: () -> Unit, onAllergens: () -> Unit, onFavourites: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val s by c.settings.collectAsState()
    val settings = s ?: return
    val favourites by c.favourites.all().collectAsState(initial = emptyList())
    val openForResult = rememberActivityResult()
    var round by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(round, busy) {
        if (busy) return@LaunchedEffect
        var first = round == 0
        while (true) {
            val st = c.settingsRepo.settings.first()
            val signedIn = st.account != null
            val choices = c.text(if (signedIn) R.string.profile_prompt_signed else R.string.profile_prompt)
            val prompt = if (first) {
                val who = st.account?.id ?: c.text(R.string.not_signed_in)
                c.text(R.string.profile_spoken, who, st.allergens.size, c.favourites.all().first().size) + " " + choices
            } else c.text(R.string.anything_else, choices)
            first = false
            val options = listOf(
                VoiceOption("allergens", c.text(R.string.allergens_title), VoiceCommands.wordsFor(Command.ALLERGENS)),
                VoiceOption("favourites", c.text(R.string.favourites_title), VoiceCommands.wordsFor(Command.FAVOURITES)),
                VoiceOption("signin", c.text(R.string.signin_title), listOf("sign in", "signin", "login", "log in", "साइन इन", "लॉगिन", "ਸਾਈਨ ਇਨ", "ਲੌਗਇਨ")),
                VoiceOption("signout", c.text(R.string.sign_out), listOf("sign out", "signout", "logout", "log out", "साइन आउट", "लॉगआउट", "ਸਾਈਨ ਆਊਟ", "ਲੌਗਆਊਟ")),
                VoiceOption("back", c.text(R.string.back), VoiceCommands.wordsFor(Command.BACK) + VoiceCommands.wordsFor(Command.DONE) +
                    VoiceCommands.wordsFor(Command.NO) + VoiceCommands.wordsFor(Command.SCAN)),
            )
            when (c.askChoice(prompt, c.text(R.string.hint_profile), options).id) {
                "allergens" -> { onAllergens(); return@LaunchedEffect }
                "favourites" -> { onFavourites(); return@LaunchedEffect }
                "signin" -> signInByVoice(c, openForResult)
                "signout" -> {
                    if (signedIn) { c.settingsRepo.setAccount(null); c.speaker.speak(c.text(R.string.signed_out)) }
                    else c.speaker.speak(c.text(R.string.not_signed_in))
                }
                else -> { c.speaker.speak(c.text(R.string.going_back)); onBack(); return@LaunchedEffect }
            }
        }
    }
    ListScreen(onBack, stringResource(R.string.profile_title), null) {
        val account = settings.account
        val signInLabel = stringResource(R.string.signin_title)
        OptionRow(
            account?.id ?: stringResource(R.string.not_signed_in),
            { if (account == null) c.listener.answerByTap(signInLabel) },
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
                scope.launch {
                    busy = true
                    c.speaker.stop()
                    kotlinx.coroutines.delay(100)
                    c.settingsRepo.setAccount(null)
                    c.speaker.speak(c.text(R.string.signed_out))
                    round++
                    busy = false
                }
            }, icon = Icons.Rounded.Logout)
        }
    }
}
