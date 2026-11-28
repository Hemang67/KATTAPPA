package com.kattappa.assistant.domain.feature

/** How readily the wake word fires: Low misses more but false-triggers less, High the reverse. */
enum class WakeWordSensitivity { Low, Medium, High }

/** Whether the wake-word model is downloaded and verified (the wake word cannot be enabled without it). */
fun interface WakeWordModelStatus {
    fun isInstalled(): Boolean
}

/**
 * Lets a conversation take the microphone from the wake word and give it back. A conversation calls [pause]
 * before it opens the recogniser and [resume] once when it ends, however it ends.
 */
interface WakeWordPause {
    suspend fun pause()
    fun resume()

    companion object {
        /** No wake word running: nothing to pause. */
        val None: WakeWordPause = object : WakeWordPause {
            override suspend fun pause() = Unit
            override fun resume() = Unit
        }
    }
}
