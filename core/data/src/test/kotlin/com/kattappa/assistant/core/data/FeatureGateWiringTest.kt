package com.kattappa.assistant.core.data

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.WeatherPlace
import com.kattappa.assistant.domain.feature.AssistantFeature
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FeatureGateWiringTest {
    private val repo = InMemorySettingsRepository()
    private var met = AssistantFeature.entries.toSet()
    private val gate = repo.featureGate { it in met }

    @Test fun everythingStartsOff() = runTest {
        for (f in AssistantFeature.entries) assertThat(gate.isEnabled(f)).isFalse()
        assertThat(gate.states().values.none { it.switchOn }).isTrue()
    }

    @Test fun eachSwitchMapsToItsOwnFeature() = runTest {
        repo.setFeatureOn("Calendar", true)
        repo.setFeatureOn("PowerButton", true)
        val on = gate.states().filterValues { it.switchOn }.keys
        assertThat(on).containsExactly(AssistantFeature.Calendar, AssistantFeature.PowerButton)
    }

    @Test fun aSwitchedOnFeatureWhoseRequirementIsGone_isNotEnabled() = runTest {
        repo.setFeatureOn("Calendar", true)
        met = emptySet()
        assertThat(gate.isEnabled(AssistantFeature.Calendar)).isFalse()
        assertThat(gate.state(AssistantFeature.Calendar).switchOn).isTrue()
    }

    @Test fun weatherNeedsASavedPlace_whateverTheCallerSays() = runTest {
        repo.setFeatureOn("Weather", true)
        assertThat(gate.isEnabled(AssistantFeature.Weather)).isFalse()
        repo.setWeatherPlace(WeatherPlace("Pune", 18.5, 73.8))
        assertThat(gate.isEnabled(AssistantFeature.Weather)).isTrue()
        repo.setWeatherPlace(null)
        assertThat(gate.isEnabled(AssistantFeature.Weather)).isFalse()
    }

    @Test fun switchingOff_isSeenAtOnce() = runTest {
        repo.setFeatureOn("Briefing", true)
        assertThat(gate.isEnabled(AssistantFeature.Briefing)).isTrue()
        repo.setFeatureOn("Briefing", false)
        assertThat(gate.isEnabled(AssistantFeature.Briefing)).isFalse()
    }

    @Test fun wakeWordSwitchMapsToItsFeature() = runTest {
        repo.setFeatureOn("WakeWord", true)
        assertThat(gate.states().filterValues { it.switchOn }.keys).containsExactly(AssistantFeature.WakeWord)
        assertThat(gate.isEnabled(AssistantFeature.WakeWord)).isTrue()
    }
}
