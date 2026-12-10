package com.akshi.app.speech

import kotlinx.coroutines.CompletableDeferred

/**
 * Reem (Dec 10): answers are given by tapping anywhere on the screen, not by voice.
 * A question "arms" a tap; the next tap anywhere on the screen answers it.
 */
class TapInput {
    @Volatile private var pending: CompletableDeferred<Unit>? = null

    /** True while a question is waiting for a tap (so the scanner's own tap-to-repeat stays quiet). */
    val waiting: Boolean get() = pending?.isCompleted == false

    fun arm(): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { pending = it }

    fun disarm(d: CompletableDeferred<Unit>) {
        if (pending === d) pending = null
    }

    /** Called for every tap on the screen. Returns true when it answered a question. */
    fun tap(): Boolean {
        val p = pending ?: return false
        val answered = p.complete(Unit)
        if (answered) answeredAt = android.os.SystemClock.elapsedRealtime()
        return answered
    }

    /** When the last question was answered, so the same tap is not also read as a double tap. */
    @Volatile var answeredAt: Long = 0L
        private set
}
