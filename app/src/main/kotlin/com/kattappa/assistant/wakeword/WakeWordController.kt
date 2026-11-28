package com.kattappa.assistant.wakeword

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.kattappa.assistant.voice.wakeword.WakeWordRunner

/** Starts and stops [WakeWordService]. Starting is allowed only while KATTAPPA is visible (the caller checks). */
class WakeWordController(private val context: Context) : WakeWordRunner {
    override val running: Boolean get() = WakeWordService.running

    override fun start() {
        try {
            ContextCompat.startForegroundService(context, Intent(context, WakeWordService::class.java))
        } catch (_: RuntimeException) {
            // Android refused (for example KATTAPPA slipped to the background an instant ago): the next time Home is shown it tries again.
        }
    }

    override fun stop() {
        context.stopService(Intent(context, WakeWordService::class.java))
    }
}
