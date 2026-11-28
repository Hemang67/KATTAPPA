package com.kattappa.assistant.feature.settings

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WakeWordSetupTest {
    private fun next(mic: Boolean = false, notifications: Boolean = false, role: Boolean = false, model: Boolean = false) =
        WakeWordSetup.nextStep(mic, notifications, role, model)

    @Test fun nothingGranted_startsWithTheMicrophone() = assertThat(next()).isEqualTo(WakeWordStep.Microphone)

    @Test fun micOnly_asksForNotifications() = assertThat(next(mic = true)).isEqualTo(WakeWordStep.Notifications)

    @Test fun micAndNotifications_asksForTheAssistantRole() =
        assertThat(next(mic = true, notifications = true)).isEqualTo(WakeWordStep.AssistantRole)

    @Test fun plusTheRole_asksForTheModel() =
        assertThat(next(mic = true, notifications = true, role = true)).isEqualTo(WakeWordStep.Model)

    @Test fun everythingMet_isNull() =
        assertThat(next(mic = true, notifications = true, role = true, model = true)).isNull()

    @Test fun theOrderIsFixed_evenWhenALaterThingIsAlreadyThere() {
        // The model is installed but the microphone is missing: the microphone comes first.
        assertThat(next(model = true)).isEqualTo(WakeWordStep.Microphone)
        assertThat(next(mic = true, role = true, model = true)).isEqualTo(WakeWordStep.Notifications)
    }
}
