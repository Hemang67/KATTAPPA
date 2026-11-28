package com.kattappa.assistant.voice.wakeword

import com.kattappa.assistant.domain.feature.WakeWordPause
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** What the arbiter needs from the wake-word listener (a seam, so the arbiter is tested without a microphone). */
interface PausableListener {
    val state: StateFlow<ListenerState>
    fun pause()
    fun resume()
}

/**
 * One owner of the microphone at a time. A conversation calls [pause] before it opens the recogniser and
 * [resume] when it ends; several overlapping holders keep the wake word paused until the last one lets go.
 * A stray [resume] is ignored, so a mistake in one caller can never leave the count negative.
 */
class MicArbiter : WakeWordPause {
    private val lock = Any()
    private var holders = 0
    private var listener: PausableListener? = null

    /** True while a conversation (or anything else) holds the microphone. */
    val held: Boolean get() = synchronized(lock) { holders > 0 }

    /** The listener to pause and resume; null when the wake word is not running. */
    fun attach(listener: PausableListener?) {
        val toPause = synchronized(lock) {
            this.listener = listener
            listener.takeIf { holders > 0 }
        }
        toPause?.pause()
    }

    override suspend fun pause() {
        val current = synchronized(lock) {
            holders++
            listener
        } ?: return
        current.pause()
        try {
            // Return only once the microphone is really free, but never hang the conversation on a stuck listener.
            withTimeoutOrNull(RELEASE_WAIT_MILLIS) { current.state.first { it != ListenerState.Listening } }
        } catch (e: CancellationException) {
            // The caller gave up before it ever had the microphone: its hold must not outlive it.
            resume()
            throw e
        }
    }

    override fun resume() {
        val toResume = synchronized(lock) {
            if (holders == 0) return
            holders--
            listener.takeIf { holders == 0 }
        }
        toResume?.resume()
    }

    companion object {
        const val RELEASE_WAIT_MILLIS = 1_000L
    }
}
