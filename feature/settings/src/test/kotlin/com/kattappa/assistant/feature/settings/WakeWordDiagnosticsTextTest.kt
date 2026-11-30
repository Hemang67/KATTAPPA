package com.kattappa.assistant.feature.settings

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.voice.wakeword.ListenerState
import com.kattappa.assistant.voice.wakeword.PauseReason
import com.kattappa.assistant.voice.wakeword.VoiceCheckState
import com.kattappa.assistant.voice.wakeword.WakeWordSnapshot
import org.junit.Test

class WakeWordDiagnosticsTextTest {
    private fun lines(s: WakeWordSnapshot) = wakeWordDiagnosticsLines(s) { "t=$it" }

    @Test fun nothingRunning() {
        assertThat(lines(WakeWordSnapshot())).containsExactly(
            "Service: not running", "Microphone: not in use", "Detections since start: 0", "Last detection: none", "Voice check: off",
        ).inOrder()
    }

    @Test fun listening_withDetections() {
        val l = lines(WakeWordSnapshot(true, ListenerState.Listening, 3, 42L))
        assertThat(l).containsExactly("Service: running", "Microphone: KATTAPPA wake word", "Detections since start: 3", "Last detection: t=42", "Voice check: off").inOrder()
    }

    @Test fun everyPauseReason_isExplained() {
        PauseReason.entries.forEach { reason ->
            val mic = lines(WakeWordSnapshot(true, ListenerState.Paused(reason)))[1]
            assertThat(mic).startsWith("Microphone: free (")
        }
    }

    @Test fun voiceCheckOn_showsTheCounts_andTheLastScore() {
        val l = lines(WakeWordSnapshot(true, ListenerState.Listening, detections = 3, lastDetectionMillis = 42L, rejected = 4, verifyErrors = 1, lastScore = 0.314f, voiceCheck = VoiceCheckState.On))
        assertThat(l).containsAtLeast(
            "Voice check: on",
            "Accepted 3, turned away 4, check errors 1 since start",
            "Last voice score: 0.31",
        )
    }

    @Test fun voiceCheckOffBecause_saysWhy() {
        val l = lines(WakeWordSnapshot(true, ListenerState.Listening, voiceCheck = VoiceCheckState.OffBecause("your voice is not enrolled yet")))
        assertThat(l).contains("Voice check: off (your voice is not enrolled yet)")
    }

    @Test fun voiceCheckOff_showsOffAndNoScore() {
        val l = lines(WakeWordSnapshot(true, ListenerState.Listening))
        assertThat(l).contains("Voice check: off")
        assertThat(l.none { it.startsWith("Last voice score") }).isTrue()
    }
}
