package com.kattappa.assistant.feature.launcher

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.integration.system.SystemStatus
import org.junit.Test

class HomeHintTest {
    @Test fun wakeWordOn() =
        assertThat(homeHint(Capabilities(voiceInput = true, wakeWord = true, powerButton = true)))
            .isEqualTo("Say \"Hey Kattappa\" or tap the core")

    @Test fun voiceWithPowerButton() =
        assertThat(homeHint(Capabilities(voiceInput = true, wakeWord = false, powerButton = true)))
            .isEqualTo("Tap the core or hold the power button")

    @Test fun voiceWithoutPowerButton() =
        assertThat(homeHint(Capabilities(voiceInput = true, wakeWord = false, powerButton = false)))
            .isEqualTo("Tap the core to speak")

    @Test fun noVoiceYet() =
        assertThat(homeHint(Capabilities(voiceInput = false, wakeWord = false, powerButton = false)))
            .isEqualTo("Long-press the core to type a command")

    @Test fun headline_voice() =
        assertThat(homeHeadline(Capabilities(voiceInput = true, wakeWord = false, powerButton = false))).isEqualTo("TAP TO SPEAK")

    @Test fun headline_noVoice() =
        assertThat(homeHeadline(Capabilities(voiceInput = false, wakeWord = false, powerButton = false))).isEqualTo("LONG-PRESS TO TYPE")

    @Test fun status_notHome_isWarning() =
        assertThat(statusLine(SystemStatus(isDefaultHome = false, microphoneGranted = true, notificationsGranted = true, canInstallPackages = true)))
            .isEqualTo("NOT SET AS HOME APP" to true)

    @Test fun status_allGood() =
        assertThat(statusLine(SystemStatus(isDefaultHome = true, microphoneGranted = false, notificationsGranted = false, canInstallPackages = false)))
            .isEqualTo("READY TO ASSIST YOU" to false)
}
