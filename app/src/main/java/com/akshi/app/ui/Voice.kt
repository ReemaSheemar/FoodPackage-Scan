package com.akshi.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.akshi.app.AppContainer
import com.akshi.app.R
import com.akshi.app.speech.VoiceCommands
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.selects.select

/** A spoken choice: what is shown on the sheet and the words that pick it. */
data class VoiceOption(val id: String, val label: String, val words: List<String>)

fun AppContainer.canListen(): Boolean =
    ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
        listener.available

/**
 * One spoken conversation turn, the way Reem asked for it (Dec 10): Akshi says [prompt], tells the
 * user to speak, beeps and vibrates when the microphone opens, and then waits for a real answer.
 *
 * It never picks an answer by itself. If nothing is heard it says so and asks again; if something
 * is heard but not understood it repeats back what it heard and asks again. After three misses it
 * pauses for a few seconds and asks again, for as long as the screen is open, so a blind user is
 * never left on a screen that only a tap can leave. Saying "repeat" says the question again.
 *
 * [interpret] turns what was heard (or the label of a tapped sheet button) into an answer, or null.
 */
suspend fun <T : Any> AppContainer.converse(
    prompt: String,
    hint: String,
    buttons: List<String> = emptyList(),
    interpret: suspend (String) -> T?,
): T {
    val locale = { currentLanguage().locale }
    try {
        listener.show(hint, buttons)
        speaker.speak(prompt + " " + text(R.string.speak_now))
        var misses = 0
        while (true) {
            if (!canListen()) {
                // No microphone (or no speech service): the sheet buttons and the screen's own buttons still work.
                val tapped = listener.awaitTap(hint, buttons, 60_000)
                if (tapped != null) interpret(tapped)?.let { haptics.tick(); return it }
                if (buttons.isEmpty()) delay(60_000)
                continue
            }
            val heard = listener.listen(locale(), hint, buttons)
            if (heard != null) {
                val answer = interpret(heard)
                if (answer != null) { haptics.tick(); return answer }
                if (VoiceCommands.has(heard, VoiceCommands.Command.REPEAT)) {
                    speaker.speak(prompt + " " + text(R.string.speak_now))
                    continue
                }
            }
            misses++
            if (listener.lastFailed) {
                // Voice input is not working on this phone right now: wait for a tap, then try the voice again.
                if (buttons.isNotEmpty()) {
                    listener.awaitTap(hint, buttons, 20_000)?.let { tapped -> interpret(tapped)?.let { haptics.tick(); return it } }
                } else {
                    delay(15_000)
                }
                continue
            }
            if (misses % 3 == 0) {
                speaker.speak(text(R.string.wait_then_ask))
                delay(8_000)
                listener.show(hint, buttons)
                speaker.speak(prompt + " " + text(R.string.speak_now))
            } else if (heard == null) {
                speaker.speak(text(R.string.didnt_hear, hint))
            } else {
                speaker.speak(text(R.string.heard_unclear, heard, hint))
            }
        }
    } finally {
        listener.hide()
    }
}

/** Picks one of [options] by voice (or by tapping its sheet button when [showButtons]). */
suspend fun AppContainer.askChoice(
    prompt: String,
    hint: String,
    options: List<VoiceOption>,
    showButtons: Boolean = false,
    extra: suspend (String) -> VoiceOption? = { null },
): VoiceOption = converse(prompt, hint, if (showButtons) options.map { it.label } else emptyList()) { heard ->
    matchOption(heard, options) ?: extra(heard)
}

/** The option whose label was tapped, or the only option whose words were said. Null when unclear. */
fun matchOption(heard: String, options: List<VoiceOption>): VoiceOption? {
    options.firstOrNull { it.label == heard }?.let { return it }
    // The option with the longest matching phrase wins, so "very fast" beats "fast". A tie is unclear.
    val scored = options.mapNotNull { o ->
        val best = (o.words + o.label).filter { VoiceCommands.says(heard, it) }.maxOfOrNull { it.length }
        best?.let { o to it }
    }
    val top = scored.maxOfOrNull { it.second } ?: return null
    return scored.filter { it.second == top }.singleOrNull()?.first
}

// ---- Tap answers (Reem, Dec 10 evening): tap anywhere = continue / yes; waiting = no. ----

/** Says [prompt]; true if the screen is tapped while it is said or within [waitMs] after it. */
suspend fun AppContainer.speakAndWaitForTap(prompt: String, waitMs: Long): Boolean {
    listener.hide()
    val d = taps.arm()
    try {
        return coroutineScope {
            val speech = async { speaker.speak(prompt); delay(waitMs); false }
            select<Boolean> {
                d.onAwait { speech.cancel(); true }
                speech.onAwait { it }
            }
        }
    } finally {
        taps.disarm(d)
    }
}

/** A yes/no question: tap anywhere for yes; waiting about [waitMs] means no. */
suspend fun AppContainer.askYesNo(question: String, waitMs: Long = 7_000): Boolean =
    speakAndWaitForTap("$question ${text(R.string.tap_yes)}", waitMs)

/** Reads [info], then waits until the screen is tapped ("tap anywhere to continue"), reminding every 15 seconds. */
suspend fun AppContainer.readThenContinue(info: String, alreadySaid: Boolean = false) {
    var say = if (alreadySaid) text(R.string.tap_continue) else "$info ${text(R.string.tap_continue)}".trim()
    while (!speakAndWaitForTap(say, 15_000)) {
        say = text(R.string.tap_continue)
    }
}

/**
 * Reads [intro], then reads the options one by one; tapping anywhere while (or just after) an option
 * is read picks it. After [rounds] times through the list with no tap it returns null.
 */
suspend fun AppContainer.tapChoice(intro: String, options: List<VoiceOption>, rounds: Int = 2): VoiceOption? {
    listener.hide()
    speaker.speak("$intro ${text(R.string.tap_choose)}".trim())
    repeat(rounds) {
        for (o in options) {
            if (speakAndWaitForTap(o.label, 1_800)) return o
        }
    }
    return null
}
