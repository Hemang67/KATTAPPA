package com.kattappa.assistant.core.designsystem

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.motion.coreMotionFor
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import org.junit.Test

class CoreMotionTest {
    @Test fun idle() {
        val m = coreMotionFor(CoreState.Idle, reducedMotion = false)
        assertThat(m.ringRotationMillis).isEqualTo(24000)
        assertThat(m.glowAlpha).isEqualTo(0.55f)
        assertThat(m.pulseScale).isEqualTo(1.0f)
        assertThat(m.accent).isEqualTo(KattappaColors.cyan)
    }

    @Test fun listening_isFasterAndBrighter() {
        val m = coreMotionFor(CoreState.Listening, reducedMotion = false)
        assertThat(m.ringRotationMillis).isEqualTo(8000)
        assertThat(m.glowAlpha).isEqualTo(0.9f)
    }

    @Test fun speaking_pulses() =
        assertThat(coreMotionFor(CoreState.Speaking, reducedMotion = false).pulseScale).isEqualTo(1.06f)

    @Test fun attention_usesWarningColour() =
        assertThat(coreMotionFor(CoreState.Attention, reducedMotion = false).accent).isEqualTo(KattappaColors.warning)

    @Test fun reducedMotion_stopsRotationAndPulse_forEveryState() {
        CoreState.entries.forEach { state ->
            val m = coreMotionFor(state, reducedMotion = true)
            assertThat(m.ringRotationMillis).isEqualTo(0)
            assertThat(m.pulseScale).isEqualTo(1.0f)
        }
    }
}
