package com.kattappa.assistant.integration.assistant

import android.app.Application
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.integration.system.SystemIntents
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AssistRouterTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private var on = setOf(AssistantFeature.PowerButton)
    private var roleHeld = true
    private val gate = FeatureGate({ on }, { feature -> (feature != AssistantFeature.PowerButton && feature != AssistantFeature.WakeWord) || roleHeld })
    private val router = AssistRouter(gate, context.packageName)

    @Test fun switchOn_roleHeld_routesToHomeWithTheListenAction() = runTest {
        val intent = router.route()!!
        assertThat(intent.action).isEqualTo(ACTION_LISTEN)
        assertThat(intent.`package`).isEqualTo(context.packageName)
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
    }

    @Test fun switchOff_roleHeld_routesNowhere() = runTest {
        on = emptySet()
        assertThat(router.route()).isNull()
    }

    @Test fun switchOn_roleNotHeld_routesNowhere() = runTest {
        roleHeld = false
        assertThat(router.route()).isNull()
    }

    @Test fun wakeWordTrigger_needsTheWakeWordSwitch_notThePowerButtonOne() = runTest {
        on = setOf(AssistantFeature.PowerButton)
        assertThat(router.route(AssistTrigger.WakeWord)).isNull()
        on = setOf(AssistantFeature.WakeWord)
        assertThat(router.route(AssistTrigger.WakeWord)).isNotNull()
    }

    @Test fun powerButtonTrigger_needsThePowerButtonSwitch_notTheWakeWordOne() = runTest {
        on = setOf(AssistantFeature.WakeWord)
        assertThat(router.route(AssistTrigger.PowerButton)).isNull()
        on = setOf(AssistantFeature.PowerButton)
        assertThat(router.route(AssistTrigger.PowerButton)).isNotNull()
    }

    @Test fun bothOff_routesNowhere() = runTest {
        on = emptySet()
        assertThat(router.route(AssistTrigger.WakeWord)).isNull()
        assertThat(router.route(AssistTrigger.PowerButton)).isNull()
    }

    @Test fun wakeWord_roleLost_routesNowhere() = runTest {
        on = setOf(AssistantFeature.WakeWord)
        roleHeld = false
        assertThat(router.route(AssistTrigger.WakeWord)).isNull()
    }

    @Test fun intentTargetsTheOverlay_withTheListenAction() = runTest {
        val intent = router.route()!!
        assertThat(intent.component?.className).isEqualTo(OVERLAY_ACTIVITY_CLASS)
        assertThat(intent.component?.packageName).isEqualTo(context.packageName)
        assertThat(intent.action).isEqualTo(ACTION_LISTEN)
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_CLEAR_TOP).isNotEqualTo(0)
    }

    @Test fun defaultAssistantSettings_actionIsVoiceInputSettings() {
        assertThat(SystemIntents.defaultAssistantSettings().action).isEqualTo(Settings.ACTION_VOICE_INPUT_SETTINGS)
    }
}
