package com.akshi.app.speech

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    val micOpen: Boolean = false,   // true while the microphone is really recording
)

/**
 * Speech recognition for the user's spoken answers.
 *
 * Blind users can't see whether the app is listening, so every time the microphone really
 * opens Akshi plays a short beep and a vibration. It never treats "nothing heard" as an answer:
 * callers get null and ask again.
 *
 * Phones differ a lot, so it tries, in order: the on-device recogniser, the phone's default
 * recogniser (offline first, then online, then without forcing a language), and finally the
 * phone's own voice-typing screen. Whatever worked is used first next time.
 */
class Listener(private val context: Context) {
    private val _ui = MutableStateFlow(ListenUi())
    val ui: StateFlow<ListenUi> = _ui

    private var recognizer: SpeechRecognizer? = null
    private var tapAnswer: ((String) -> Unit)? = null
    private var pendingTap: String? = null

    /** Why listening could not work, so the app can say it out loud instead of failing silently. */
    enum class Problem { NO_PERMISSION, UNAVAILABLE }
    var onProblem: ((Problem) -> Unit)? = null

    /** Opens the phone's own voice-input screen. Set by MainActivity while it is running. */
    var systemDialog: (suspend (Locale) -> String?)? = null
    var onMicOpened: (() -> Unit)? = null

    private val tone: ToneGenerator? = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 85) }.getOrNull()

    val hasPermission: Boolean
        get() = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    val available: Boolean
        get() = hasPermission && (SpeechRecognizer.isRecognitionAvailable(context) || systemDialog != null)

    /** Lets a tap on a sheet button answer instead of the voice. */
    fun answerByTap(text: String) {
        val handler = tapAnswer
        if (handler != null) handler(text) else pendingTap = text
    }

    /** Opens the sheet while a question is still being spoken, so it appears without a gap. */
    fun show(hint: String, choices: List<String> = emptyList()) {
        pendingTap = null
        _ui.value = ListenUi(active = true, step = ListenStep.IDLE, hint = hint, choices = choices)
    }

    fun hide() {
        _ui.value = ListenUi(active = false)
    }

    /** Short beep: "the microphone is open, speak now". */
    fun beep() {
        runCatching { tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 160) }
        onMicOpened?.invoke()
    }

    /**
     * Listens once and returns what was heard, or null when nothing was heard.
     * The sheet stays open after this returns, so the next question can reuse it;
     * call [hide] when the conversation is over.
     */
    /** How hard to listen. Allergen names get the strongest settings. */
    private data class Tuning(
        val allResults: Boolean = false,
        val bias: List<String> = emptyList(),
        val onlineFirst: Boolean = false,
        val pauseMs: Long = 1500L,
    )

    private var tuning = Tuning()

    /**
     * Listens for specific words (allergen names): Google's online recogniser first when there is
     * internet (it is the most accurate), a hint list of the expected words on Android 13+, a longer
     * pause so a list can be said slowly, and every alternative the recogniser offers is returned
     * (joined with " | ") so a word in the 2nd or 3rd guess still counts.
     */
    suspend fun listenForWords(locale: Locale, hint: String, words: List<String>): String? {
        tuning = Tuning(allResults = true, bias = words, onlineFirst = true, pauseMs = 2500L)
        return try { listen(locale, hint) } finally { tuning = Tuning() }
    }

    private fun online(): Boolean = runCatching {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(false)

    suspend fun listen(locale: Locale, hint: String, choices: List<String> = emptyList()): String? =
        withContext(Dispatchers.Main) {
            _ui.value = ListenUi(active = true, step = ListenStep.IDLE, hint = hint, choices = choices)
            pendingTap?.let { tapped -> pendingTap = null; return@withContext tapped }
            if (!hasPermission) {
                lastFailed = true
                onProblem?.invoke(Problem.NO_PERMISSION)
                return@withContext waitForTap(choices, 15000)
            }
            // Let the end of the spoken question finish, so the mic does not hear Akshi itself.
            delay(400)
            val heard = recognise(locale)
            pendingTap?.let { tapped -> pendingTap = null; return@withContext tapped }
            heard
        }

    /** True when the last listen could not start any recogniser (not just silence). */
    var lastFailed: Boolean = false
        private set

    /** Waits for a tap on one of the sheet's buttons. */
    suspend fun awaitTap(hint: String, choices: List<String>, timeoutMs: Long): String? = withContext(Dispatchers.Main) {
        _ui.value = ListenUi(active = true, step = ListenStep.IDLE, hint = hint, choices = choices)
        pendingTap?.let { tapped -> pendingTap = null; return@withContext tapped }
        waitForTap(choices, timeoutMs)
    }

    private suspend fun waitForTap(choices: List<String>, timeoutMs: Long): String? {
        if (choices.isEmpty()) return null
        return kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<String?> { cont ->
                tapAnswer = { if (cont.isActive) cont.resume(it) }
                cont.invokeOnCancellation { tapAnswer = null }
            }
        }.also { tapAnswer = null }
    }

    private sealed interface Outcome {
        data class Heard(val text: String) : Outcome
        data object Silence : Outcome            // the mic was open but the user said nothing
        data class Failed(val code: Int) : Outcome // the recogniser did not work
    }

    private enum class Way { ON_DEVICE, DEFAULT_OFFLINE, DEFAULT_ONLINE, DEFAULT_ANY_LANGUAGE, SYSTEM_DIALOG }

    private var workingWay: Way? = null

    private suspend fun recognise(locale: Locale): String? {
        val ways = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
            ) add(Way.ON_DEVICE)
            if (SpeechRecognizer.isRecognitionAvailable(context)) {
                add(Way.DEFAULT_OFFLINE); add(Way.DEFAULT_ONLINE); add(Way.DEFAULT_ANY_LANGUAGE)
            }
            if (systemDialog != null) add(Way.SYSTEM_DIALOG)
        }
        val ordered = if (tuning.onlineFirst && Way.DEFAULT_ONLINE in ways && online()) {
            listOf(Way.DEFAULT_ONLINE) + ways.filter { it != Way.DEFAULT_ONLINE }
        } else {
            workingWay?.takeIf { it in ways }?.let { w -> listOf(w) + ways.filter { it != w } } ?: ways
        }
        lastFailed = false
        var lastCode = -1
        for ((i, way) in ordered.withIndex()) {
            if (i > 0) delay(200)
            val outcome = if (way == Way.SYSTEM_DIALOG) {
                val text = runCatching { systemDialog?.invoke(locale) }.getOrNull()
                if (text.isNullOrBlank()) Outcome.Silence else Outcome.Heard(text)
            } else {
                recogniseOnce(locale, way)
            }
            when (outcome) {
                is Outcome.Heard -> {
                    workingWay = way
                    _ui.value = _ui.value.copy(step = ListenStep.HEARD, words = outcome.text, micOpen = false)
                    return outcome.text
                }
                Outcome.Silence -> { workingWay = way; _ui.value = _ui.value.copy(micOpen = false); return null }
                is Outcome.Failed -> {
                    lastCode = outcome.code
                    if (outcome.code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) break
                }
            }
        }
        _ui.value = _ui.value.copy(micOpen = false)
        lastFailed = true
        onProblem?.invoke(
            if (lastCode == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) Problem.NO_PERMISSION else Problem.UNAVAILABLE
        )
        return null
    }

    private suspend fun recogniseOnce(locale: Locale, way: Way): Outcome = suspendCancellableCoroutine { cont ->
        val sr = runCatching {
            if (way == Way.ON_DEVICE && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        }.getOrNull()
        if (sr == null) {
            cont.resume(Outcome.Failed(SpeechRecognizer.ERROR_CLIENT)); return@suspendCancellableCoroutine
        }
        recognizer = sr
        var ready = false
        var heardSpeech = false
        var readyAt = 0L
        fun done(result: Outcome) {
            if (cont.isActive) cont.resume(result)
            runCatching { sr.destroy() }
            if (recognizer === sr) recognizer = null
            tapAnswer = null
        }
        tapAnswer = { text -> runCatching { sr.cancel() }; done(Outcome.Heard(text)) }
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                ready = true
                readyAt = SystemClock.elapsedRealtime()
                beep()
                _ui.value = _ui.value.copy(step = ListenStep.IDLE, micOpen = true)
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
                // Silence only counts when the mic was really open for a while. An instant
                // "no match" means this recogniser is not working, so try the next one.
                val openFor = if (ready) SystemClock.elapsedRealtime() - readyAt else 0L
                val silence = ready && (heardSpeech || openFor > 2500) &&
                    (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_NO_MATCH)
                done(if (silence) Outcome.Silence else Outcome.Failed(error))
            }
            override fun onResults(results: Bundle?) {
                val all = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }
                val text = if (tuning.allResults && all.size > 1) all.joinToString(" | ") else all.firstOrNull()
                when {
                    !text.isNullOrBlank() -> done(Outcome.Heard(text))
                    ready && heardSpeech -> done(Outcome.Silence)
                    else -> done(Outcome.Failed(SpeechRecognizer.ERROR_NO_MATCH))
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
            if (way != Way.DEFAULT_ANY_LANGUAGE) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale.toLanguageTag())
            }
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, way == Way.ON_DEVICE || way == Way.DEFAULT_OFFLINE)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            if (tuning.bias.isNotEmpty() && Build.VERSION.SDK_INT >= 33) {
                putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(tuning.bias.take(100)))
            }
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            // Give people time to think before answering.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, tuning.pauseMs)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, tuning.pauseMs)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 6000L)
        }
        cont.invokeOnCancellation {
            runCatching { sr.cancel(); sr.destroy() }
        }
        runCatching { sr.startListening(intent) }.onFailure { done(Outcome.Failed(SpeechRecognizer.ERROR_CLIENT)) }
    }

    fun cancel() {
        runCatching { recognizer?.cancel() }
        tapAnswer = null
        _ui.value = ListenUi(active = false)
    }
}
