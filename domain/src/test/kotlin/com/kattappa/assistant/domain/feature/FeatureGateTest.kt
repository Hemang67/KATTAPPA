package com.kattappa.assistant.domain.feature

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.Phrases
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FeatureGateTest {
    private var on = setOf<AssistantFeature>()
    private var met = setOf<AssistantFeature>()
    private val gate = FeatureGate(switchedOn = { on }, requirementMet = { it in met })

    @Test fun switchOffAndRequirementMet_isNotEnabled() = runTest {
        met = setOf(AssistantFeature.Calendar)
        assertThat(gate.isEnabled(AssistantFeature.Calendar)).isFalse()
        assertThat(gate.state(AssistantFeature.Calendar)).isEqualTo(FeatureState(switchOn = false, requirementMet = true))
    }

    @Test fun switchOnButRequirementMissing_isNotEnabled() = runTest {
        on = setOf(AssistantFeature.Calendar) // the owner revoked the permission afterwards
        assertThat(gate.isEnabled(AssistantFeature.Calendar)).isFalse()
        assertThat(gate.state(AssistantFeature.Calendar).switchOn).isTrue()
    }

    @Test fun bothTrue_isEnabled() = runTest {
        on = setOf(AssistantFeature.Weather)
        met = setOf(AssistantFeature.Weather)
        assertThat(gate.isEnabled(AssistantFeature.Weather)).isTrue()
        assertThat(gate.state(AssistantFeature.Weather).enabled).isTrue()
    }

    @Test fun states_coversEveryFeature() = runTest {
        assertThat(gate.states().keys).containsExactlyElementsIn(AssistantFeature.entries)
        assertThat(AssistantFeature.entries).hasSize(6) // weather, calendar, briefing, notifications, power button, wake word
    }

    @Test fun switchesAreReadEveryTime_soAChangeAppliesAtOnce() = runTest {
        met = AssistantFeature.entries.toSet()
        assertThat(gate.isEnabled(AssistantFeature.Briefing)).isFalse()
        on = setOf(AssistantFeature.Briefing)
        assertThat(gate.isEnabled(AssistantFeature.Briefing)).isTrue()
        on = emptySet()
        assertThat(gate.isEnabled(AssistantFeature.Briefing)).isFalse()
    }

    @Test fun featureOff_existsInEveryLanguage_andEnglishNamesTheFeature() {
        for (f in AssistantFeature.entries) for (l in AppLanguage.entries) assertThat(Phrases.featureOff(f, l)).isNotEmpty()
        assertThat(Phrases.featureOff(AssistantFeature.Weather, AppLanguage.ENGLISH)).isEqualTo("Weather is off. You can turn it on in Settings.")
        assertThat(Phrases.featureOff(AssistantFeature.Notifications, AppLanguage.ENGLISH)).contains("Notification")
    }

    @Test fun featureOff_differsByLanguage_andUsesTheScript() {
        for (f in AssistantFeature.entries) {
            val texts = AppLanguage.entries.map { Phrases.featureOff(f, it) }
            assertThat(texts.toSet()).hasSize(3)
            assertThat(texts[1].any { it in 'ऀ'..'ॿ' }).isTrue()
            assertThat(texts[2].any { it in '઀'..'૿' }).isTrue()
        }
    }
}
