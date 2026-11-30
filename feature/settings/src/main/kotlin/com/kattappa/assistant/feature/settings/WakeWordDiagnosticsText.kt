package com.kattappa.assistant.feature.settings

import com.kattappa.assistant.voice.wakeword.ListenerState
import com.kattappa.assistant.voice.wakeword.PauseReason
import com.kattappa.assistant.voice.wakeword.VoiceCheckState
import com.kattappa.assistant.voice.wakeword.WakeWordSnapshot
import java.text.DateFormat
import java.util.Date

/** The lines of the debug-only wake-word diagnostics: service, who has the microphone, counts. Never audio or text. */
fun wakeWordDiagnosticsLines(s: WakeWordSnapshot, formatTime: (Long) -> String = { DateFormat.getTimeInstance().format(Date(it)) }): List<String> = listOf(
    "Service: " + if (s.serviceRunning) "running" else "not running",
    "Microphone: " + when (val l = s.listener) {
        ListenerState.Stopped -> "not in use"
        ListenerState.Listening -> "KATTAPPA wake word"
        is ListenerState.Paused -> "free (" + when (l.reason) {
            PauseReason.Conversation -> "a conversation has it"
            PauseReason.Call -> "a call is active"
            PauseReason.Silenced -> "another app is recording"
            PauseReason.NoPermission -> "permission missing"
            PauseReason.NoModel -> "model missing"
            PauseReason.DetectorError -> "the detector could not start"
        } + ")"
    },
    "Detections since start: ${s.detections}",
    "Last detection: " + (s.lastDetectionMillis?.let(formatTime) ?: "none"),
    when (val v = s.voiceCheck) {
        VoiceCheckState.Off -> "Voice check: off"
        VoiceCheckState.On -> "Voice check: on"
        is VoiceCheckState.OffBecause -> "Voice check: off (${v.reason})"
        is VoiceCheckState.Unusable -> "Voice check: NOT WORKING (${v.reason}); anyone can wake KATTAPPA"
    },
) + if (s.voiceCheck == VoiceCheckState.On || s.rejected > 0 || s.verifyErrors > 0) {
    listOfNotNull(
        "Accepted ${s.detections}, turned away ${s.rejected}, check errors ${s.verifyErrors} since start",
        s.lastScore?.let { "Last voice score: %.2f".format(it) },
    )
} else {
    emptyList()
}
