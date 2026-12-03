package com.kattappa.assistant.voice.wakeword

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the wake word is doing right now, for the debug-only diagnostics section. Counts and times only, never audio or text. */
data class WakeWordSnapshot(
    val serviceRunning: Boolean = false,
    val listener: ListenerState = ListenerState.Stopped,
    val detections: Int = 0,
    val lastDetectionMillis: Long? = null,
)

/** Where the service reports to and Settings reads from. Lives as long as the process. */
class WakeWordDiagnostics {
    private val mutable = MutableStateFlow(WakeWordSnapshot())
    val snapshot: StateFlow<WakeWordSnapshot> = mutable.asStateFlow()

    fun serviceStarted() = mutable.update { it.copy(serviceRunning = true) }

    /** The counts are kept (they are "since the app started"); the listener is no longer anything. */
    fun serviceStopped() = mutable.update { it.copy(serviceRunning = false, listener = ListenerState.Stopped) }

    fun report(listener: ListenerState, stats: WakeWordStats) =
        mutable.update {
            it.copy(
                listener = listener,
                detections = stats.detections,
                lastDetectionMillis = stats.lastDetectionMillis,
            )
        }
}

/** Pretends the wake word was just heard, so the whole path from detection to listening can be tried. Debug builds only. */
fun interface WakeWordTrigger {
    fun fire()
}
