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
import com.akshi.app.speech.VoiceCommands
import com.akshi.app.speech.VoiceCommands.Command
import com.akshi.app.ui.VoiceOption
import com.akshi.app.ui.accountName
import com.akshi.app.ui.askChoice
import com.akshi.app.ui.askYesNo
import com.akshi.app.ui.converse
import com.akshi.app.ui.googleAccountPicker
import com.akshi.app.ui.readThenContinue
import com.akshi.app.ui.rememberActivityResult
import com.akshi.app.ui.rememberPermissionRequest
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val STEPS = 7

/**
 * Voice-led onboarding, run once:
 * Welcome, Language, Camera and microphone, How to scan, Allergens, Sign in, Done.
 * (Reem: no Theme step; the app starts in Light and the theme changes only in Settings.)
 *
 * Every step works fully by voice (Reem, Dec 10: "they are blind"): it reads the screen, opens the
 * listening sheet with a beep, and moves on only when the user says yes or continue. It never
 * picks an answer by itself. The on-screen buttons still work for sighted helpers and TalkBack.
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
    tapToContinue: (() -> Unit)? = null,
    hero: @Composable (() -> Unit)? = null,
    content: @Composable () -> Unit = {},
) {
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
    val c = LocalContext.current.container
    val askPermission = rememberPermissionRequest()
    val title = stringResource(R.string.welcome_title)
    val body = stringResource(R.string.welcome_body)
    LaunchedEffect(Unit) {
        c.speaker.speak("$title. $body")
        // Voice answers need the microphone, so ask for it first (the camera is asked for later).
        if (!c.listener.hasPermission) {
            c.speaker.speak(c.text(R.string.mic_first))
            askPermission(arrayOf(Manifest.permission.RECORD_AUDIO))
        }
        c.readThenContinue("$title. $body", alreadySaid = true)
        next()
    }
    StepLayout(
        icon = null, title = title, body = body, tapToContinue = next,
        hero = {
            val hero = screenFraction(0.50f, 150.dp, 240.dp)
            Aperture(hero) { AkshiEye(Modifier.width(hero * 0.55f)) }
            AkshiWordmark(Modifier.width(screenFraction(0.45f, 130.dp, 260.dp)))
        },
    ) {
        PillButton(stringResource(R.string.continue_label), next)
    }
}

private val languageOptions = listOf(
    VoiceOption("en", "English", listOf("english", "angrezi", "inglish", "इंग्लिश", "अंग्रेज़ी", "अंग्रेजी", "ਇੰਗਲਿਸ਼", "ਅੰਗਰੇਜ਼ੀ")),
    VoiceOption("hi", "हिन्दी", listOf("hindi", "हिंदी", "हिन्दी", "ਹਿੰਦੀ")),
    VoiceOption("pa", "ਪੰਜਾਬੀ", listOf("punjabi", "panjabi", "पंजाबी", "ਪੰਜਾਬੀ")),
)

/** Picks the app language by voice: "English", "Hindi" or "Punjabi", then confirms before going on. */
suspend fun com.akshi.app.AppContainer.chooseLanguageByVoice(prompt: String) {
    while (true) {
        val picked = askChoice(prompt, text(R.string.language_body), languageOptions)
        val lang = AppLanguage.fromTag(picked.id)
        settingsRepo.setLanguage(lang)
        settings.first { it?.language == lang }
        speaker.setLanguage(lang.locale)
        speaker.speak(text(R.string.language_chosen))
        if (askYesNo(text(R.string.ask_continue))) return
    }
}

@Composable
private fun LanguageStep(next: () -> Unit) {
    val c = LocalContext.current.container
    val settings by c.settings.collectAsState()
    val current = settings?.language ?: AppLanguage.ENGLISH
    val title = stringResource(R.string.language_title)
    val body = stringResource(R.string.language_body)
    LaunchedEffect(Unit) {
        c.chooseLanguageByVoice(c.text(R.string.language_prompt))
        next()
    }
    // A tap on a row answers the spoken question, exactly like saying the language.
    StepLayout(Icons.Rounded.Translate, title, body) {
        languageOptions.forEach { o ->
            val lang = AppLanguage.fromTag(o.id)
            OptionRow(o.label, { c.listener.answerByTap(o.label) },
                value = when (lang) { AppLanguage.HINDI -> "Hindi"; AppLanguage.PUNJABI -> "Punjabi"; else -> null },
                selected = current == lang)
        }
        Spacer(Modifier.height(8.dp))
        PillButton(stringResource(R.string.continue_label), next)
    }
}

@Composable
private fun PermissionStep(next: () -> Unit) {
    val c = LocalContext.current.container
    val askPermission = rememberPermissionRequest()
    val title = stringResource(R.string.permission_title)
    val body = stringResource(R.string.permission_body)
    val permissions = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    LaunchedEffect(Unit) {
        // Read the screen, then open the phone's permission question straight away (no tap needed first).
        c.speaker.speak("$title. $body ${c.text(R.string.permission_spoken)}")
        var result = askPermission(permissions)
        if (result[Manifest.permission.CAMERA] == false) {
            c.speaker.speak(c.text(R.string.permission_denied))
            result = askPermission(permissions)
        }
        next()
    }
    StepLayout(Icons.Rounded.CameraAlt, title, body) {
        OptionRow(stringResource(R.string.permission_camera), {}, icon = Icons.Rounded.CameraAlt)
        OptionRow(stringResource(R.string.permission_mic), {}, icon = Icons.Rounded.Mic)
        Spacer(Modifier.height(8.dp))
        PillButton(stringResource(R.string.continue_label), next)
    }
}

@Composable
private fun HowToStep(next: () -> Unit) {
    val c = LocalContext.current.container
    val title = stringResource(R.string.howto_title)
    val body = stringResource(R.string.howto_body)
    val gestures = stringResource(R.string.howto_gestures)
    LaunchedEffect(Unit) {
        c.readThenContinue("$title. $body $gestures")
        next()
    }
    StepLayout(Icons.Rounded.Vibration, title, body, tapToContinue = next) {
        Text(gestures, color = Akshi.colors.textSecondary, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
        PillButton(stringResource(R.string.continue_label), next)
    }
}

private sealed interface AllergenAnswer {
    data class Found(val ids: Set<String>) : AllergenAnswer
    data object Yes : AllergenAnswer
    data object Done : AllergenAnswer
}

/**
 * Reem: the allergens the user says are added; "no" (or "continue") moves on.
 * After each one Akshi asks "Any other allergies?" until the user says no.
 */
@Composable
private fun AllergenStep(next: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val settings by c.settings.collectAsState()
    val chosen = settings?.allergens ?: emptySet()
    val title = stringResource(R.string.allergens_title)
    val body = stringResource(R.string.allergens_onboarding_body)
    LaunchedEffect(Unit) {
        val noLabel = c.text(R.string.no)
        var prompt = "$title. $body"
        val added = mutableSetOf<String>()
        while (true) {
            val answer: AllergenAnswer = c.converse(prompt, c.text(R.string.hint_allergen_or_no), listOf(noLabel)) { heard ->
                val found = Allergens.fromSpeech(heard)
                when {
                    found.isNotEmpty() -> AllergenAnswer.Found(found)
                    heard == noLabel -> AllergenAnswer.Done
                    VoiceCommands.has(heard, Command.DONE) || VoiceCommands.has(heard, Command.CONTINUE) -> AllergenAnswer.Done
                    VoiceCommands.yesNo(heard) == false -> AllergenAnswer.Done
                    VoiceCommands.yesNo(heard) == true -> AllergenAnswer.Yes
                    else -> null
                }
            }
            when (answer) {
                is AllergenAnswer.Found -> {
                    added += answer.ids
                    val current = c.settingsRepo.settings.first().allergens
                    c.settingsRepo.setAllergens(current + answer.ids)
                    c.haptics.success()
                    prompt = c.text(R.string.allergens_any_more, answer.ids.joinToString(", ") { c.text(allergenLabel(it)) })
                }
                AllergenAnswer.Yes -> prompt = c.text(R.string.allergens_say_now)
                AllergenAnswer.Done -> break
            }
        }
        val all = c.settingsRepo.settings.first().allergens
        c.speaker.speak(
            if (all.isEmpty()) c.text(R.string.allergens_none_saved)
            else c.text(R.string.allergens_saved, all.joinToString(", ") { c.text(allergenLabel(it)) })
        )
        next()
    }
    StepLayout(Icons.Rounded.Shield, title, body) {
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

/** Google, phone number or not now, all by voice. The phone number is said, read back and confirmed. */
@Composable
private fun SignInStep(next: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val openForResult = rememberActivityResult()
    var phoneMode by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }
    val title = stringResource(R.string.signin_title)
    val body = stringResource(R.string.signin_body)
    val googleLabel = stringResource(R.string.signin_google)
    val phoneLabel = stringResource(R.string.signin_phone)
    val notNowLabel = stringResource(R.string.not_now)
    LaunchedEffect(Unit) {
        signInByVoice(c, openForResult, onPhoneMode = { phoneMode = it }, onPhoneHeard = { phone = it })
        next()
    }
    StepLayout(Icons.Rounded.AccountCircle, title, body) {
        if (!phoneMode) {
            OptionRow(googleLabel, { c.listener.answerByTap(googleLabel) }, icon = Icons.Rounded.AccountCircle)
            OptionRow(phoneLabel, { c.listener.answerByTap(phoneLabel) }, icon = Icons.Rounded.Phone)
            Spacer(Modifier.height(8.dp))
            PillButton(notNowLabel, next, secondary = true)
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
                        c.settingsRepo.setAccount(Account("phone", phone))
                        c.speaker.speak(c.text(R.string.phone_read_back, phone.toCharArray().joinToString(" ")))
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

/** The spoken sign-in conversation. Used by onboarding and by the Profile screen. Returns true when signed in. */
suspend fun signInByVoice(
    c: com.akshi.app.AppContainer,
    openForResult: suspend (android.content.Intent) -> androidx.activity.result.ActivityResult,
    onPhoneMode: (Boolean) -> Unit = {},
    onPhoneHeard: (String) -> Unit = {},
): Boolean {
    val options = listOf(
        VoiceOption("google", c.text(R.string.signin_google), listOf("google", "gmail", "गूगल", "जीमेल", "ਗੂਗਲ", "ਜੀਮੇਲ")),
        VoiceOption("phone", c.text(R.string.signin_phone), listOf("phone", "phone number", "number", "mobile", "फ़ोन", "फोन",
            "नंबर", "मोबाइल", "ਫ਼ੋਨ", "ਫੋਨ", "ਨੰਬਰ", "ਮੋਬਾਈਲ")),
        VoiceOption("skip", c.text(R.string.not_now), VoiceCommands.wordsFor(Command.NO) + VoiceCommands.wordsFor(Command.CONTINUE) +
            listOf("later", "baad mein", "बाद में", "ਬਾਅਦ ਵਿੱਚ")),
    )
    while (true) {
        val choice = c.askChoice(c.text(R.string.signin_spoken), c.text(R.string.hint_signin), options)
        when (choice.id) {
            "google" -> {
                c.speaker.speak(c.text(R.string.google_picker_spoken))
                val name = openForResult(googleAccountPicker()).accountName()
                if (name != null) {
                    c.settingsRepo.setAccount(Account("google", name))
                    c.haptics.success()
                    c.speaker.speak(c.text(R.string.signed_in_as, name))
                    return true
                }
            }
            "phone" -> {
                onPhoneMode(true)
                while (true) {
                    val digits: String = c.converse(c.text(R.string.phone_say), c.text(R.string.hint_phone)) { heard ->
                        if (VoiceCommands.has(heard, Command.BACK)) "back"
                        else VoiceCommands.digitsOf(heard).takeIf { it.length >= 10 }?.takeLast(10)
                    }
                    if (digits == "back") break
                    onPhoneHeard(digits)
                    if (c.askYesNo(c.text(R.string.phone_confirm, digits.toCharArray().joinToString(" ")))) {
                        c.settingsRepo.setAccount(Account("phone", digits))
                        c.haptics.success()
                        c.speaker.speak(c.text(R.string.phone_saved))
                        return true
                    }
                }
                onPhoneMode(false)
            }
            else -> {
                c.speaker.speak(c.text(R.string.skipped_signin))
                return false
            }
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
        delay(300)
        onFinished()
    }
    StepLayout(Icons.Rounded.TaskAlt, title, body, tapToContinue = onFinished) {
        PillButton(stringResource(R.string.start_scanning), onFinished)
    }
}
