package com.kattappa.assistant.feature.settings

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** What the "Only my voice" section leads with: a guide while nothing is set up, otherwise its controls. */
class OnlyMyVoiceLeadTest {
    @Test fun neverSetUp_showsTheGuide() {
        assertThat(onlyMyVoiceLead(wakeWordEnabled = false, switchOn = false, enrolled = false)).isEqualTo(OnlyMyVoiceLead.NeedsWakeWord)
    }

    @Test fun wakeWordOn_showsTheControls() {
        assertThat(onlyMyVoiceLead(wakeWordEnabled = true, switchOn = false, enrolled = false)).isEqualTo(OnlyMyVoiceLead.Controls)
    }

    @Test fun switchOnButWakeWordOff_stillShowsTheControlsAndTheirWarning() {
        assertThat(onlyMyVoiceLead(wakeWordEnabled = false, switchOn = true, enrolled = false)).isEqualTo(OnlyMyVoiceLead.Controls)
    }

    @Test fun enrolledButWakeWordOff_keepsDeleteMyVoiceReachable() {
        assertThat(onlyMyVoiceLead(wakeWordEnabled = false, switchOn = false, enrolled = true)).isEqualTo(OnlyMyVoiceLead.Controls)
    }

    @Test fun everythingOn_showsTheControls() {
        assertThat(onlyMyVoiceLead(wakeWordEnabled = true, switchOn = true, enrolled = true)).isEqualTo(OnlyMyVoiceLead.Controls)
    }
}
