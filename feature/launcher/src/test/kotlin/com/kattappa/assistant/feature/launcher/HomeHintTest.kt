package com.kattappa.assistant.feature.launcher

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.conversation.ConversationPrompt
import com.kattappa.assistant.integration.system.SystemStatus
import org.junit.Test

class HomeHintTest {
    private val allGood = SystemStatus(isDefaultHome = true, microphoneGranted = true, notificationsGranted = true, canInstallPackages = true)

    @Test fun wakeWordOn() =
        assertThat(homeHint(Capabilities(voiceInput = true, wakeWord = true, powerButton = true)))
            .isEqualTo("Say \"Hey Kattappa\" or tap the core")

    @Test fun voiceWithPowerButton() =
        assertThat(homeHint(Capabilities(voiceInput = true, wakeWord = false, powerButton = true)))
            .isEqualTo("Tap the core or hold the power button")

    @Test fun voiceWithoutPowerButton() =
        assertThat(homeHint(Capabilities(voiceInput = true, wakeWord = false, powerButton = false)))
            .isEqualTo("Tap the core to speak")

    @Test fun noVoice() =
        assertThat(homeHint(Capabilities(voiceInput = false, wakeWord = false, powerButton = false)))
            .isEqualTo("Long-press the core to type a command")

    @Test fun headline_voice() =
        assertThat(homeHeadline(Capabilities(voiceInput = true, wakeWord = false, powerButton = false))).isEqualTo("TAP TO SPEAK")

    @Test fun headline_noVoice() =
        assertThat(homeHeadline(Capabilities(voiceInput = false, wakeWord = false, powerButton = false))).isEqualTo("LONG-PRESS TO TYPE")

    @Test fun status_notHome_winsOverMicrophone() =
        assertThat(statusLine(allGood.copy(isDefaultHome = false, microphoneGranted = false)))
            .isEqualTo(StatusLine("NOT SET AS HOME APP", warning = true, fix = StatusFix.HomeRole))

    @Test fun status_noMicrophone() =
        assertThat(statusLine(allGood.copy(microphoneGranted = false)))
            .isEqualTo(StatusLine("MICROPHONE PERMISSION NEEDED", warning = true, fix = StatusFix.Microphone))

    @Test fun status_allGood() =
        assertThat(statusLine(allGood)).isEqualTo(StatusLine("READY TO ASSIST YOU", warning = false, fix = null))

    @Test fun promptButtons() {
        assertThat(promptActionLabel(ConversationPrompt.MicPermission)).isEqualTo("Allow microphone")
        assertThat(promptActionLabel(ConversationPrompt.Download(AppLanguage.GUJARATI))).isEqualTo("Download")
        assertThat(promptActionLabel(ConversationPrompt.OnlineConsent(AppLanguage.GUJARATI))).isEqualTo("Allow online")
        assertThat(promptActionLabel(ConversationPrompt.VoiceMissing(AppLanguage.HINDI))).isEqualTo("Install voices")
        assertThat(promptActionLabel(ConversationPrompt.RecognizerMissing)).isEqualTo("OK")
    }
}
