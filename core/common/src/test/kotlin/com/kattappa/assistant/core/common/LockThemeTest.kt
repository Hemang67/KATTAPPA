package com.kattappa.assistant.core.common

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LockThemeTest {
    @Test fun theSixPickedThemes_inOrder() {
        assertThat(LockTheme.entries).containsExactly(
            LockTheme.RadarSweep, LockTheme.CircuitPulse, LockTheme.DataRain,
            LockTheme.PlanetHorizon, LockTheme.HexRipple, LockTheme.TargetLock,
        ).inOrder()
    }

    @Test fun labels() {
        assertThat(LockTheme.entries.map { it.label }).containsExactly(
            "Radar sweep", "Circuit pulse", "Data rain", "Planet horizon", "Hex ripple", "Target lock",
        ).inOrder()
    }

    @Test fun fromName_known() = assertThat(LockTheme.fromName("DataRain")).isEqualTo(LockTheme.DataRain)
    @Test fun fromName_unknown_isRadarSweep() = assertThat(LockTheme.fromName("Blue")).isEqualTo(LockTheme.RadarSweep)
    @Test fun fromName_null_isRadarSweep() = assertThat(LockTheme.fromName(null)).isEqualTo(LockTheme.RadarSweep)
}
