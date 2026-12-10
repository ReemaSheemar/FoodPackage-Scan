package com.akshi.app.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

/** What the listening sheet shows: Reem's 3 steps (Idle, Writing, Heard). */
enum class ListenStep { IDLE, WRITING, HEARD }

data class ListenUi(
    val active: Boolean = false,
    val step: ListenStep = ListenStep.IDLE,
    val hint: String = "",
    val words: String = "",
    val level: Float = 0f,          // 0..1 microphone level, drives the bars
    val choices: List<String> = emptyList(), // tap fallbacks shown as big buttons
)

/** On-device speech recognition for short answers (yes/no, menu words, allergen names). */
class Listener(private val context: Context) {
    private val _ui = MutableStateFlow(ListenUi())
    val ui: StateFlow<ListenUi> = _ui

    private var recognizer: SpeechRecognizer? = null
    private var tapAnswer: ((String) -> Unit)? = null

    val available: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context) &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Lets a tap on a sheet button answer instead of the voice. */
    fun answerByTap(text: String) {
        val handler = tapAnswer
        if (handler != null) handler(text) else pendingTap = text
    }

    private var pendingTap: String? = null

    /** Opens the sheet while a question is still being spoken, so it appears without a gap. */
    fun show(hint: String, choices: List<String> = emptyList()) {
        pendingTap = null
        _ui.value = ListenUi(active = true, step = ListenStep.IDLE, hint = hint, choices = choices)
    }

    /**
     * Listens once and returns what was heard, or null if nothing was understood.
     * Must be called from the main thread (SpeechRecognizer rule).
     */
    suspend fun listen(locale: Locale, hint: String, choices: List<String> = emptyList()): String? =
        withContext(Dispatchers.Main) {
            _ui.value = ListenUi(active = true, step = ListenStep.IDLE, hint = hint, choices = choices)
            pendingTap?.let { tapped -> pendingTap = null; _ui.value = ListenUi(active = false); return@withContext tapped }
            try {
                if (!available) {
                    // No recogniser on this phone: wait for a tap on the sheet buttons.
                    if (choices.isEmpty()) return@withContext null
                    return@withContext suspendCancellableCoroutine<String?> { cont ->
                        tapAnswer = { if (cont.isActive) cont.resume(it) }
                    }
                }
                // Give the end of the spoken question a moment, so the mic does not hear it.
                kotlinx.coroutines.delay(300)
                lastFailed = false
                val heard = recognise(locale)
                if (heard == null && lastFailed && choices.isNotEmpty()) {
                    // Voice failed: keep the sheet up so the Yes/No buttons can answer.
                    _ui.value = _ui.value.copy(step = ListenStep.IDLE, level = 0f)
                    kotlinx.coroutines.withTimeoutOrNull(20000) {
                        suspendCancellableCoroutine<String?> { cont ->
                            tapAnswer = { if (cont.isActive) cont.resume(it) }
                        }
                    }
                } else heard
            } finally {
                tapAnswer = null
                _ui.value = ListenUi(active = false)
            }
        }

    /** Why listening could not work, so the app can say it out loud instead of failing silently. */
    enum class Problem { NO_PERMISSION, UNAVAILABLE }
    var onProblem: ((Problem) -> Unit)? = null

    private sealed interface Outcome {
        data class Heard(val text: String) : Outcome
        data object Silence : Outcome           // the user said nothing (or nothing matched)
        data class Failed(val code: Int) : Outcome
    }

    private data class Attempt(val onDevice: Boolean, val preferOffline: Boolean, val withLanguage: Boolean)

    /**
     * Tries the phone's recognisers in order until one works:
     * on-device first (fully offline), then the phone's default recogniser preferring offline,
     * then the default recogniser allowing the network, then without forcing a language.
     * On-device recognition often fails at once on Android 13+ when the language pack is not
     * downloaded (e.g. en-IN or hi-IN), which is why one recogniser alone is not enough.
     */
    private suspend fun recognise(locale: Locale): String? {
        val attempts = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
            ) add(Attempt(onDevice = true, preferOffline = true, withLanguage = true))
            add(Attempt(onDevice = false, preferOffline = true, withLanguage = true))
            add(Attempt(onDevice = false, preferOffline = false, withLanguage = true))
            add(Attempt(onDevice = false, preferOffline = false, withLanguage = false))
        }
        val ordered = workingAttempt?.let { w -> listOf(w) + attempts.filter { it != w } } ?: attempts
        var lastCode = -1
        for ((index, attempt) in ordered.withIndex()) {
            if (index > 0) kotlinx.coroutines.delay(250)
            when (val o = recogniseOnce(locale, attempt)) {
                is Outcome.Heard -> { workingAttempt = attempt; return o.text }
                Outcome.Silence -> return null
                is Outcome.Failed -> {
                    lastCode = o.code
                    if (o.code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) break
                }
            }
        }
        lastFailed = true
        onProblem?.invoke(
            if (lastCode == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) Problem.NO_PERMISSION else Problem.UNAVAILABLE
        )
        return null
    }

    private var lastFailed = false

    /** The recogniser that worked last time is tried first next time. */
    private var workingAttempt: Attempt? = null

    private suspend fun recogniseOnce(locale: Locale, attempt: Attempt): Outcome = suspendCancellableCoroutine { cont ->
        val sr = runCatching {
            if (attempt.onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        }.getOrNull()
        if (sr == null) {
            cont.resume(Outcome.Failed(SpeechRecognizer.ERROR_CLIENT)); return@suspendCancellableCoroutine
        }
        recognizer = sr
        var heardSpeech = false
        fun done(result: Outcome) {
            if (cont.isActive) cont.resume(result)
            runCatching { sr.destroy() }
            if (recognizer === sr) recognizer = null
        }
        tapAnswer = { text -> runCatching { sr.cancel() }; done(Outcome.Heard(text)) }
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _ui.value = _ui.value.copy(step = ListenStep.IDLE)
            }
            override fun onBeginningOfSpeech() {
                heardSpeech = true
                _ui.value = _ui.value.copy(step = ListenStep.WRITING)
            }
            override fun onRmsChanged(rmsdB: Float) {
                val level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _ui.value = _ui.value.copy(level = level)
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                _ui.value = _ui.value.copy(step = ListenStep.HEARD)
            }
            override fun onError(error: Int) {
                val silence = error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    (error == SpeechRecognizer.ERROR_NO_MATCH && (heardSpeech || !attempt.onDevice))
                done(if (silence) Outcome.Silence else Outcome.Failed(error))
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) {
                    _ui.value = _ui.value.copy(step = ListenStep.HEARD, words = text)
                    done(Outcome.Heard(text))
                } else {
                    done(if (heardSpeech || !attempt.onDevice) Outcome.Silence else Outcome.Failed(SpeechRecognizer.ERROR_NO_MATCH))
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) _ui.value = _ui.value.copy(step = ListenStep.WRITING, words = text)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            if (attempt.withLanguage) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale.toLanguageTag())
            }
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, attempt.preferOffline)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        cont.invokeOnCancellation {
            runCatching { sr.cancel(); sr.destroy() }
        }
        runCatching { sr.startListening(intent) }.onFailure { done(Outcome.Failed(SpeechRecognizer.ERROR_CLIENT)) }
    }

    fun cancel() {
        runCatching { recognizer?.cancel() }
        _ui.value = ListenUi(active = false)
    }
}
