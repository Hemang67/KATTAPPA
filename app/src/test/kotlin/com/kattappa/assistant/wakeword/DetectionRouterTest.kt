package com.kattappa.assistant.wakeword

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.feature.launcher.HomeRequest
import com.kattappa.assistant.integration.assistant.AssistTrigger
import org.junit.Test

class DetectionRouterTest {
    private var foreground = Foreground.None
    private val requests = mutableListOf<HomeRequest>()
    private val sessions = mutableListOf<AssistTrigger>()
    private var sessionAvailable = true
    private val router = DetectionRouter({ foreground }, { requests += it }, { sessions += it; sessionAvailable })

    @Test fun appVisible_goesStraightToHome() {
        foreground = Foreground.Home
        router.onDetected()
        assertThat(requests).containsExactly(HomeRequest.Listen)
        assertThat(sessions).isEmpty()
    }

    @Test fun appInBackground_asksTheSession() {
        foreground = Foreground.None
        router.onDetected()
        assertThat(sessions).containsExactly(AssistTrigger.WakeWord)
        assertThat(requests).isEmpty()
    }

    @Test fun noSessionAvailable_doesNothing_notACrash() {
        sessionAvailable = false
        router.onDetected()
        assertThat(sessions).hasSize(1)
        assertThat(requests).isEmpty()
    }

    @Test fun theOverlayIsAlreadyOnScreen_aSecondDetectionIsIgnored() {
        foreground = Foreground.Overlay
        router.onDetected()
        assertThat(requests).isEmpty()
        assertThat(sessions).isEmpty()
    }
}
