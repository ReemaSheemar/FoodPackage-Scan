package com.akshi.app.speech

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Vibration patterns. Each meaning has its own rhythm so it can be felt without sound. */
class Haptics(context: Context) {
    var enabled: Boolean = true

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private fun play(timings: LongArray, amplitudes: IntArray) {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching { v.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1)) }
    }

    /** Short tick: the package is well framed. */
    fun tick() = play(longArrayOf(0, 25), intArrayOf(0, 120))

    /** Barcode found and captured. */
    fun captured() = play(longArrayOf(0, 60, 60, 60), intArrayOf(0, 200, 0, 200))

    /** Saved, or a yes was heard. */
    fun success() = play(longArrayOf(0, 40, 80, 120), intArrayOf(0, 150, 0, 255))

    /** Contains an allergen on the user's list: three long strong pulses. */
    fun allergen() = play(longArrayOf(0, 400, 150, 400, 150, 400), intArrayOf(0, 255, 0, 255, 0, 255))

    /** May contain traces: two medium pulses. */
    fun caution() = play(longArrayOf(0, 250, 150, 250), intArrayOf(0, 200, 0, 200))

    /** Something went wrong or could not be read. */
    fun problem() = play(longArrayOf(0, 120, 100, 120), intArrayOf(0, 120, 0, 120))
}
