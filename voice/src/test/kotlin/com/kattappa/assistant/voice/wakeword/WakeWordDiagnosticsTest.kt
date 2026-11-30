package com.kattappa.assistant.voice.wakeword

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WakeWordDiagnosticsTest {
    private val diagnostics = WakeWordDiagnostics()

    @Test fun startsAsNothingRunning() {
        assertThat(diagnostics.snapshot.value).isEqualTo(WakeWordSnapshot())
    }

    @Test fun reportsTheServiceAndTheListener() {
        diagnostics.serviceStarted()
        diagnostics.report(ListenerState.Paused(PauseReason.Call), WakeWordStats(3, 1_234L))
        val s = diagnostics.snapshot.value
        assertThat(s.serviceRunning).isTrue()
        assertThat(s.listener).isEqualTo(ListenerState.Paused(PauseReason.Call))
        assertThat(s.detections).isEqualTo(3)
        assertThat(s.lastDetectionMillis).isEqualTo(1_234L)
    }

    @Test fun whenTheServiceStops_theListenerIsStopped_butTheCountsStay() {
        diagnostics.serviceStarted()
        diagnostics.report(ListenerState.Listening, WakeWordStats(2, 99L))
        diagnostics.serviceStopped()
        val s = diagnostics.snapshot.value
        assertThat(s.serviceRunning).isFalse()
        assertThat(s.listener).isEqualTo(ListenerState.Stopped)
        assertThat(s.detections).isEqualTo(2)
    }

    @Test fun carriesTheVoiceCheckCounts() {
        diagnostics.report(ListenerState.Listening, WakeWordStats(detections = 2, rejected = 5, verifyErrors = 1, lastScore = 0.31f))
        val s = diagnostics.snapshot.value
        assertThat(s.rejected).isEqualTo(5)
        assertThat(s.verifyErrors).isEqualTo(1)
        assertThat(s.lastScore).isEqualTo(0.31f)
    }

    @Test fun voiceCheckStateIsReported_andKeptWhenTheServiceStops() {
        assertThat(diagnostics.snapshot.value.voiceCheck).isEqualTo(VoiceCheckState.Off)
        diagnostics.reportVoiceCheck(VoiceCheckState.On)
        assertThat(diagnostics.snapshot.value.voiceCheck).isEqualTo(VoiceCheckState.On)
        diagnostics.reportVoiceCheck(VoiceCheckState.OffBecause("the voice model could not be loaded"))
        diagnostics.serviceStopped()
        assertThat(diagnostics.snapshot.value.voiceCheck).isEqualTo(VoiceCheckState.Off) // nothing is checking once the service is gone
    }
}
