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
    /** Detections the voice check turned away, checks that failed, and the last similarity (a number only). */
    val rejected: Int = 0,
    val verifyErrors: Int = 0,
    val lastScore: Float? = null,
    val voiceCheck: VoiceCheckState = VoiceCheckState.Off,
)

/** Whether "Only my voice" is in force in the running service, and if it is wanted but cannot be, why. */
sealed interface VoiceCheckState {
    data object Off : VoiceCheckState
    data object On : VoiceCheckState
    data class OffBecause(val reason: String) : VoiceCheckState

    /** Wanted and otherwise ready, but the check cannot run (the voice model will not load): anyone is accepted until it does. */
    data class Unusable(val reason: String) : VoiceCheckState
}

/** Where the service reports to and Settings reads from. Lives as long as the process. */
class WakeWordDiagnostics {
    private val mutable = MutableStateFlow(WakeWordSnapshot())
    val snapshot: StateFlow<WakeWordSnapshot> = mutable.asStateFlow()

    fun serviceStarted() = mutable.update { it.copy(serviceRunning = true) }

    /** The counts are kept (they are "since the app started"); the listener is no longer anything. */
    fun serviceStopped() = mutable.update { it.copy(serviceRunning = false, listener = ListenerState.Stopped, voiceCheck = VoiceCheckState.Off) }

    fun reportVoiceCheck(state: VoiceCheckState) = mutable.update { it.copy(voiceCheck = state) }

    fun report(listener: ListenerState, stats: WakeWordStats) =
        mutable.update {
            it.copy(
                listener = listener,
                detections = stats.detections,
                lastDetectionMillis = stats.lastDetectionMillis,
                rejected = stats.rejected,
                verifyErrors = stats.verifyErrors,
                lastScore = stats.lastScore,
            )
        }
}

/** Pretends the wake word was just heard, so the whole path from detection to listening can be tried. Debug builds only. */
fun interface WakeWordTrigger {
    fun fire()
}
