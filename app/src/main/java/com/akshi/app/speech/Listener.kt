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
        tapAnswer?.invoke(text)
    }

    /**
     * Listens once and returns what was heard, or null if nothing was understood.
     * Must be called from the main thread (SpeechRecognizer rule).
     */
    suspend fun listen(locale: Locale, hint: String, choices: List<String> = emptyList()): String? =
        withContext(Dispatchers.Main) {
            _ui.value = ListenUi(active = true, step = ListenStep.IDLE, hint = hint, choices = choices)
            try {
                if (!available) {
                    // No recogniser on this phone: wait for a tap on the sheet buttons.
                    if (choices.isEmpty()) return@withContext null
                    return@withContext suspendCancellableCoroutine<String?> { cont ->
                        tapAnswer = { if (cont.isActive) cont.resume(it) }
                    }
                }
                recogniseOnce(locale)
            } finally {
                tapAnswer = null
                _ui.value = ListenUi(active = false)
            }
        }

    private suspend fun recogniseOnce(locale: Locale): String? = suspendCancellableCoroutine { cont ->
        val sr = createRecognizer()
        recognizer = sr
        fun done(result: String?) {
            if (cont.isActive) cont.resume(result)
            runCatching { sr.destroy() }
            if (recognizer === sr) recognizer = null
        }
        tapAnswer = { text -> runCatching { sr.cancel() }; done(text) }
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {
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
            override fun onError(error: Int) { done(null) }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) _ui.value = _ui.value.copy(step = ListenStep.HEARD, words = text)
                done(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!text.isNullOrBlank()) _ui.value = _ui.value.copy(step = ListenStep.WRITING, words = text)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
        }
        cont.invokeOnCancellation {
            runCatching { sr.cancel(); sr.destroy() }
        }
        runCatching { sr.startListening(intent) }.onFailure { done(null) }
    }

    private fun createRecognizer(): SpeechRecognizer {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            return SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        }
        return SpeechRecognizer.createSpeechRecognizer(context)
    }

    fun cancel() {
        runCatching { recognizer?.cancel() }
        _ui.value = ListenUi(active = false)
    }
}
