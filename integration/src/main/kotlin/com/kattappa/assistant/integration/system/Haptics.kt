package com.kattappa.assistant.integration.system

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager

/**
 * Wordless feedback on a screen that shows no words: [tick] marks that KATTAPPA started listening or speaking,
 * [double] that something needs attention.
 */
interface Haptics {
    fun tick()
    fun double()
}

class AndroidHaptics(context: Context) : Haptics {
    private val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator

    override fun tick() = play(VibrationEffect.EFFECT_TICK)

    override fun double() = play(VibrationEffect.EFFECT_DOUBLE_CLICK)

    private fun play(effect: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching { v.vibrate(VibrationEffect.createPredefined(effect)) }
    }
}
