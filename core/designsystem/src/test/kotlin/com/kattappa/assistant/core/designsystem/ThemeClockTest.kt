package com.kattappa.assistant.core.designsystem

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.designsystem.theme.ThemeClock
import org.junit.Test

class ThemeClockTest {
    @Test fun advancesWhileRunning() {
        val clock = ThemeClock()
        clock.running = true
        clock.advance(0.5f)
        clock.advance(0.25f)
        assertThat(clock.seconds).isWithin(1e-6f).of(0.75f)
    }

    @Test fun doesNotAdvanceWhilePaused() {
        val clock = ThemeClock()
        clock.advance(1f)
        assertThat(clock.seconds).isEqualTo(0f)
        clock.running = true
        clock.advance(1f)
        clock.running = false
        clock.advance(5f)
        assertThat(clock.seconds).isWithin(1e-6f).of(1f)
    }

    @Test fun negativeOrHugeStepsAreIgnoredOrClamped() {
        val clock = ThemeClock()
        clock.running = true
        clock.advance(-3f)
        assertThat(clock.seconds).isEqualTo(0f)
        clock.advance(1000f)
        assertThat(clock.seconds).isAtMost(1f)
    }
}
