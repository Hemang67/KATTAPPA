package com.kattappa.assistant.voice.wakeword

/** Starts and stops the wake-word background service. A seam so the "when does it run" rules are unit-tested. */
interface WakeWordRunner {
    /** True while the service is up. */
    val running: Boolean
    fun start()
    fun stop()
}
