package com.akshi.app.ui.screens

import android.Manifest
import android.accounts.AccountManager
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.akshi.app.R
import com.akshi.app.container
import com.akshi.app.data.Account
import com.akshi.app.data.AppLanguage
import com.akshi.app.data.AppTheme
import com.akshi.app.domain.Allergens
import com.akshi.app.scan.allergenLabel
import com.akshi.app.ui.VoiceOption
import com.akshi.app.ui.askChoice
import com.akshi.app.ui.canListen
import com.akshi.app.ui.components.AkshiEye
import com.akshi.app.ui.components.AkshiWordmark
import com.akshi.app.ui.components.Aperture
import com.akshi.app.ui.components.OptionRow
import com.akshi.app.ui.components.PillButton
import com.akshi.app.ui.components.ScreenTitle
import com.akshi.app.ui.components.screenFraction
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import com.akshi.app.ui.theme.Akshi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val STEPS = 7

/**
 * Voice-led onboarding, run once:
 * Welcome, Language, Camera and microphone, How to scan, Allergens, Sign in, Done.
 * (Reem: no Theme step; the app starts in Light and the theme changes only in Settings.)
 */
@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val next: () -> Unit = { if (step < STEPS - 1) step++ }
    Box(
        Modifier
            .fillMaxSize()
            .background(Akshi.colors.background)
            .systemBarsPadding(),
    ) {
        AnimatedContent(step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "step") { s ->
            when (s) {
                0 -> WelcomeStep(next)
                1 -> LanguageStep(next)
                2 -> PermissionStep(next)
                3 -> HowToStep(next)
                4 -> AllergenStep(next)
                5 -> SignInStep(next)
                else -> DoneStep(onFinished)
            }
        }
    }
}

/** Shared layout: hero, centred title/body, content, then buttons. Tap anywhere continues when [tapToContinue]. */
@Composable
private fun StepLayout(
    icon: ImageVector?,
    title: String,
    body: String,
    spoken: String,
    tapToContinue: (() -> Unit)? = null,
    hero: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit = {},
) {
    val c = LocalContext.current.container
    LaunchedEffect(spoken) { c.speaker.speak(spoken) }
    val tapMod = if (tapToContinue != null) {
        Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = tapToContinue)
    } else Modifier
    Column(
        Modifier
            .fillMaxSize()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = 560.dp)
            .then(tapMod)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        if (hero != null) hero() else if (icon != null) {
            Aperture(screenFraction(0.40f, 120.dp, 200.dp)) { Icon(icon, null, tint = Akshi.colors.action, modifier = Modifier.size(56.dp)) }
        }
        Spacer(Modifier.height(8.dp))
        ScreenTitle(title, body)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun WelcomeStep(next: () -> Unit) {
    val title = stringResource(R.string.welcome_title)
    val body = stringResource(R.string.welcome_body)
    StepLayout(
        icon = null, title = title, body = body, spoken = "$title. $body", tapToContinue = next,
        hero = {
            val hero = screenFraction(0.50f, 150.dp, 240.dp)
            Aperture(hero) { AkshiEye(Modifier.width(hero * 0.55f)) }
            AkshiWordmark(Modifier.width(screenFraction(0.45f, 130.dp, 260.dp)))
        },
    ) {
        PillButton(stringResource(R.string.continue_label), next)
    }
}

@Composable
private fun LanguageStep(next: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val settings by c.settings.collectAsState()
    val current = settings?.language ?: AppLanguage.ENGLISH
    val title = stringResource(R.string.language_title)
    val body = stringResource(R.string.language_body)
    fun pick(lang: AppLanguage) {
        scope.launch {
            c.settingsRepo.setLanguage(lang)
            delay(150)
            c.speaker.speak(c.strings(lang).getString(R.string.language_chosen))
        }
    }
    LaunchedEffect(Unit) {
        if (!c.canListen()) return@LaunchedEffect
        delay(200)
        val picked = c.askChoice(
            "$title. $body", body,
            listOf(
                VoiceOption("en", "English", listOf("english", "angrezi", "अंग्रेज़ी", "अंग्रेजी", "ਅੰਗਰੇਜ਼ੀ")),
                VoiceOption("hi", "हिन्दी", listOf("hindi", "हिंदी", "हिन्दी", "ਹਿੰਦੀ")),
                VoiceOption("pa", "ਪੰਜਾਬੀ", listOf("punjabi", "panjabi", "पंजाबी", "ਪੰਜਾਬੀ")),
            ),
        )
        if (picked != null) {
            pick(AppLanguage.fromTag(picked.id)); delay(1800); next()
        }
    }
    StepLayout(Icons.Rounded.Translate, title, body, spoken = if (c.canListen()) "" else "$title. $body") {
        OptionRow("English", { pick(AppLanguage.ENGLISH) }, selected = current == AppLanguage.ENGLISH)
        OptionRow("हिन्दी", { pick(AppLanguage.HINDI) }, value = "Hindi", selected = current == AppLanguage.HINDI)
        OptionRow("ਪੰਜਾਬੀ", { pick(AppLanguage.PUNJABI) }, value = "Punjabi", selected = current == AppLanguage.PUNJABI)
        Spacer(Modifier.height(8.dp))
        PillButton(stringResource(R.string.continue_label), next)
    }
}

@Composable
private fun PermissionStep(next: () -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { next() }
    val title = stringResource(R.string.permission_title)
    val body = stringResource(R.string.permission_body)
    StepLayout(Icons.Rounded.CameraAlt, title, body, spoken = "$title. $body") {
        OptionRow(stringResource(R.string.permission_camera), {}, icon = Icons.Rounded.CameraAlt)
        OptionRow(stringResource(R.string.permission_mic), {}, icon = Icons.Rounded.Mic)
        Spacer(Modifier.height(8.dp))
        PillButton(stringResource(R.string.allow), {
            launcher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        })
    }
}

@Composable
private fun HowToStep(next: () -> Unit) {
    val title = stringResource(R.string.howto_title)
    val body = stringResource(R.string.howto_body)
    val gestures = stringResource(R.string.howto_gestures)
    StepLayout(Icons.Rounded.Vibration, title, body, spoken = "$title. $body $gestures", tapToContinue = next) {
        Text(gestures, color = Akshi.colors.textSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
        PillButton(stringResource(R.string.continue_label), next)
    }
}

@Composable
private fun AllergenStep(next: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val settings by c.settings.collectAsState()
    val chosen = settings?.allergens ?: emptySet()
    val title = stringResource(R.string.allergens_title)
    val body = stringResource(R.string.allergens_onboarding_body)
    LaunchedEffect(Unit) {
        // Reem: allergens the user says are added; if none are said, onboarding just continues.
        if (!c.canListen()) { c.speaker.speak("$title. $body"); return@LaunchedEffect }
        c.listener.show(c.text(R.string.hint_allergens))
        c.speaker.speak("$title. $body")
        val heard = c.listener.listen(c.currentLanguage().locale, c.text(R.string.hint_allergens))
        val found = Allergens.fromSpeech(heard ?: "")
        if (found.isNotEmpty()) {
            c.settingsRepo.setAllergens(chosen + found)
            val names = found.joinToString(", ") { c.text(allergenLabel(it)) }
            c.haptics.success()
            c.speaker.speak(c.text(R.string.allergens_saved, names))
        } else {
            c.speaker.speak(c.text(R.string.allergens_none_saved))
        }
        delay(300); next()
    }
    StepLayout(Icons.Rounded.Shield, title, body, spoken = "") {
        Allergens.all.forEach { a ->
            val selected = a.id in chosen
            OptionRow(stringResource(allergenLabel(a.id)), {
                scope.launch { c.settingsRepo.setAllergens(if (selected) chosen - a.id else chosen + a.id) }
            }, selected = selected)
        }
        Spacer(Modifier.height(8.dp))
        PillButton(stringResource(R.string.continue_label), next)
    }
}

@Composable
private fun SignInStep(next: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var phoneMode by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val name = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (result.resultCode == Activity.RESULT_OK && name != null) {
            scope.launch {
                c.settingsRepo.setAccount(Account("google", name))
                c.speaker.speak(c.text(R.string.signed_in_as, name))
                next()
            }
        }
    }
    val title = stringResource(R.string.signin_title)
    val body = stringResource(R.string.signin_body)
    StepLayout(Icons.Rounded.AccountCircle, title, body, spoken = "$title. $body") {
        if (!phoneMode) {
            OptionRow(stringResource(R.string.signin_google), {
                picker.launch(AccountManager.newChooseAccountIntent(null, null, arrayOf("com.google"), null, null, null, null))
            }, icon = Icons.Rounded.AccountCircle)
            OptionRow(stringResource(R.string.signin_phone), { phoneMode = true }, icon = Icons.Rounded.Phone)
            Spacer(Modifier.height(8.dp))
            PillButton(stringResource(R.string.not_now), next, secondary = true)
        } else {
            val colors = Akshi.colors
            OutlinedTextField(
                value = phone,
                onValueChange = { v -> phone = v.filter { it.isDigit() || it == '+' }.take(15) },
                label = { Text(stringResource(R.string.phone_number)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.text, unfocusedTextColor = colors.text,
                    focusedBorderColor = colors.action, unfocusedBorderColor = colors.hairline,
                    focusedLabelColor = colors.action, unfocusedLabelColor = colors.textSecondary,
                ),
                textStyle = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
            )
            PillButton(stringResource(R.string.continue_label), {
                if (phone.count { it.isDigit() } >= 10) {
                    scope.launch {
                        // Read the number back digit by digit so it can be checked by ear.
                        c.speaker.speak(c.text(R.string.phone_read_back, phone.toCharArray().joinToString(" ")))
                        c.settingsRepo.setAccount(Account("phone", phone))
                        next()
                    }
                } else {
                    c.speaker.say(c.text(R.string.phone_too_short))
                }
            })
            PillButton(stringResource(R.string.back), { phoneMode = false }, secondary = true)
        }
    }
}

@Composable
private fun DoneStep(onFinished: () -> Unit) {
    val c = LocalContext.current.container
    val title = stringResource(R.string.done_title)
    val body = stringResource(R.string.done_body)
    LaunchedEffect(Unit) {
        c.settingsRepo.setOnboarded(true)
        c.speaker.speak("$title. $body")
        delay(800)
        onFinished()
    }
    StepLayout(Icons.Rounded.TaskAlt, title, body, spoken = "", tapToContinue = onFinished) {
        PillButton(stringResource(R.string.start_scanning), onFinished)
    }
}
