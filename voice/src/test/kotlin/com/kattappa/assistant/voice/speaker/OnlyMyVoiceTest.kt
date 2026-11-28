package com.kattappa.assistant.voice.speaker

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class OnlyMyVoiceTest {
    @Test fun enabledOnlyWhenAllFourAreTrue() {
        for (bits in 0 until 16) {
            val on = bits and 1 != 0
            val wake = bits and 2 != 0
            val model = bits and 4 != 0
            val enrolled = bits and 8 != 0
            assertThat(onlyMyVoiceEnabled(on, wake, model, enrolled)).isEqualTo(on && wake && model && enrolled)
        }
    }

    @Test fun missingReportsTheFirstMissingInOrder() {
        assertThat(onlyMyVoiceMissing(true, false, false, false)).isEqualTo(OnlyMyVoiceMissing.WakeWord)
        assertThat(onlyMyVoiceMissing(true, true, false, false)).isEqualTo(OnlyMyVoiceMissing.Model)
        assertThat(onlyMyVoiceMissing(true, true, true, false)).isEqualTo(OnlyMyVoiceMissing.Enrolment)
        assertThat(onlyMyVoiceMissing(true, true, true, true)).isNull()
        // A later thing missing while an earlier one is also missing: the earlier is reported first.
        assertThat(onlyMyVoiceMissing(true, false, true, true)).isEqualTo(OnlyMyVoiceMissing.WakeWord)
        assertThat(onlyMyVoiceMissing(true, true, false, true)).isEqualTo(OnlyMyVoiceMissing.Model)
    }

    @Test fun missingIsNullWhenTheSwitchIsOff() {
        for (bits in 0 until 8) {
            assertThat(onlyMyVoiceMissing(false, bits and 1 != 0, bits and 2 != 0, bits and 4 != 0)).isNull()
        }
    }
}
