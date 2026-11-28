package com.kattappa.assistant.feature.settings

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.voice.wakeword.ListenerState
import com.kattappa.assistant.voice.wakeword.PauseReason
import com.kattappa.assistant.voice.wakeword.WakeWordSnapshot
import org.junit.Test

class WakeWordDiagnosticsTextTest {
    private fun lines(s: WakeWordSnapshot) = wakeWordDiagnosticsLines(s) { "t=$it" }

    @Test fun nothingRunning() {
        assertThat(lines(WakeWordSnapshot())).containsExactly(
            "Service: not running", "Microphone: not in use", "Detections since start: 0", "Last detection: none",
        ).inOrder()
    }

    @Test fun listening_withDetections() {
        val l = lines(WakeWordSnapshot(true, ListenerState.Listening, 3, 42L))
        assertThat(l).containsExactly("Service: running", "Microphone: KATTAPPA wake word", "Detections since start: 3", "Last detection: t=42").inOrder()
    }

    @Test fun everyPauseReason_isExplained() {
        PauseReason.entries.forEach { reason ->
            val mic = lines(WakeWordSnapshot(true, ListenerState.Paused(reason)))[1]
            assertThat(mic).startsWith("Microphone: free (")
        }
    }
}
