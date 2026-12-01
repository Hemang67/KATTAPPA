package com.kattappa.assistant.core.common

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class HomeThemeTest {
    @Test fun theSevenPickedThemes_inOrder() {
        assertThat(HomeTheme.entries).containsExactly(
            HomeTheme.ReactorCore, HomeTheme.HexRadar, HomeTheme.NeuralNet, HomeTheme.HologramGlobe,
            HomeTheme.VoiceRing, HomeTheme.Telemetry, HomeTheme.DoubleHelix,
        ).inOrder()
    }

    @Test fun labels() {
        assertThat(HomeTheme.entries.map { it.label }).containsExactly(
            "Reactor core", "Hex radar", "Neural net", "Hologram globe", "Voice ring", "Telemetry", "Double helix",
        ).inOrder()
    }

    @Test fun fromName_known() = assertThat(HomeTheme.fromName("HexRadar")).isEqualTo(HomeTheme.HexRadar)
    @Test fun fromName_unknown_isReactorCore() = assertThat(HomeTheme.fromName("Blue")).isEqualTo(HomeTheme.ReactorCore)
    @Test fun fromName_null_isReactorCore() = assertThat(HomeTheme.fromName(null)).isEqualTo(HomeTheme.ReactorCore)
}
