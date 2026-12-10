package com.akshi.app.speech

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** Offline text-to-speech. speak() suspends until the sentence has been said (or was cut off). */
class Speaker(context: Context) {
    private val ready = CompletableDeferred<Boolean>()
    private val pending = ConcurrentHashMap<String, (Boolean) -> Unit>()
    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking

    private var locale: Locale = Locale("en", "IN")
    private var rate = 1.0f

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready.complete(status == TextToSpeech.SUCCESS)
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { _speaking.value = true }
            override fun onDone(utteranceId: String?) { finish(utteranceId, true) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { finish(utteranceId, false) }
            override fun onError(utteranceId: String?, errorCode: Int) { finish(utteranceId, false) }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { finish(utteranceId, false) }
        })
    }

    private fun finish(id: String?, completed: Boolean) {
        if (id != null) pending.remove(id)?.invoke(completed)
        if (pending.isEmpty()) _speaking.value = false
    }

    /** Sets the voice language. Returns false when the phone has no voice for it. */
    suspend fun setLanguage(newLocale: Locale): Boolean {
        if (!ready.await()) return false
        locale = newLocale
        val result = tts.setLanguage(newLocale)
        val ok = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
        if (ok) pickOfflineVoice(newLocale)
        return ok
    }

    private fun pickOfflineVoice(l: Locale) {
        val voices = runCatching { tts.voices }.getOrNull() ?: return
        val offline = voices
            .filter { it.locale.language == l.language && !it.isNetworkConnectionRequired }
            .sortedWith(compareByDescending<android.speech.tts.Voice> { it.locale.country == l.country }.thenByDescending { it.quality })
            .firstOrNull()
        if (offline != null) runCatching { tts.voice = offline }
    }

    fun setRate(newRate: Float) {
        rate = newRate
        tts.setSpeechRate(newRate)
    }

    /** Says [text]. With [interrupt] it first stops anything being said. */
    suspend fun speak(text: String, interrupt: Boolean = true): Boolean {
        if (text.isBlank() || !ready.await()) return false
        val id = UUID.randomUUID().toString()
        val done = suspendCancellableCoroutine<Boolean> { cont ->
            pending[id] = { ok -> if (cont.isActive) cont.resume(ok) }
            _speaking.value = true
            val mode = if (interrupt) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val params = Bundle()
            val r = tts.speak(text, mode, params, id)
            if (r != TextToSpeech.SUCCESS) finish(id, false)
            cont.invokeOnCancellation {
                pending.remove(id)
                tts.stop()
                _speaking.value = false
            }
        }
        return done
    }

    /** Speaks without waiting. */
    fun say(text: String, interrupt: Boolean = true) {
        if (text.isBlank()) return
        val id = UUID.randomUUID().toString()
        tts.speak(text, if (interrupt) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, Bundle(), id)
    }

    suspend fun awaitSilence(timeoutMs: Long = 15000) {
        withTimeoutOrNull(timeoutMs) {
            while (_speaking.value || tts.isSpeaking) kotlinx.coroutines.delay(80)
        }
    }

    fun stop() {
        tts.stop()
        val ids = pending.keys.toList()
        ids.forEach { finish(it, false) }
        _speaking.value = false
    }

    fun shutdown() {
        tts.shutdown()
    }
}
