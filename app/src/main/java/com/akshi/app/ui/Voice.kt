package com.akshi.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.akshi.app.AppContainer
import com.akshi.app.R
import com.akshi.app.speech.VoiceCommands
import java.util.Locale

/** A spoken choice: what is shown on the sheet and the words that pick it. */
data class VoiceOption(val id: String, val label: String, val words: List<String>)

fun AppContainer.canListen(): Boolean =
    ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
        listener.available

/**
 * Speaks [prompt], then listens with the 3-step sheet. Returns the picked option,
 * or null if nothing matched (after one retry). Taps on the sheet buttons also answer.
 */
suspend fun AppContainer.askChoice(
    prompt: String,
    hint: String,
    options: List<VoiceOption>,
    showButtons: Boolean = false,
    retries: Int = 1,
): VoiceOption? {
    if (canListen()) listener.show(hint, if (showButtons) options.map { it.label } else emptyList())
    speaker.speak(prompt)
    if (!canListen()) return null
    for (attempt in 0..retries) {
        if (attempt > 0) speaker.speak(text(R.string.didnt_catch_choice))
        val heard = listener.listen(currentLanguage().locale, hint, if (showButtons) options.map { it.label } else emptyList())
            ?: continue
        options.firstOrNull { it.label == heard }?.let { return it }
        val lower = " " + heard.lowercase(Locale.ROOT) + " "
        options.firstOrNull { o -> o.words.any { w -> lower.contains(w.lowercase(Locale.ROOT)) } }?.let { return it }
    }
    return null
}

/** Yes/no question. Returns null when nothing was understood. */
suspend fun AppContainer.askYesNo(question: String): Boolean? {
    val yes = text(R.string.yes)
    val no = text(R.string.no)
    listener.show(text(R.string.hint_yes_no), listOf(yes, no))
    speaker.speak(question)
    // Without a microphone the sheet's Yes/No buttons still answer.
    repeat(if (canListen()) 2 else 1) { attempt ->
        if (attempt > 0) speaker.speak(text(R.string.didnt_catch))
        val heard = listener.listen(currentLanguage().locale, text(R.string.hint_yes_no), listOf(yes, no))
        when {
            heard == yes -> return true
            heard == no -> return false
        }
        when (VoiceCommands.parse(heard, listOf(VoiceCommands.Command.YES, VoiceCommands.Command.NO))) {
            VoiceCommands.Command.YES -> return true
            VoiceCommands.Command.NO -> return false
            else -> {}
        }
    }
    return null
}
