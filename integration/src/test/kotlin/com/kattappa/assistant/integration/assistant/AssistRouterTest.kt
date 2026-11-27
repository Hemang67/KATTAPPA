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
    private val gate = FeatureGate({ on }, { feature -> feature != AssistantFeature.PowerButton || roleHeld })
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

    @Test fun defaultAssistantSettings_actionIsVoiceInputSettings() {
        assertThat(SystemIntents.defaultAssistantSettings().action).isEqualTo(Settings.ACTION_VOICE_INPUT_SETTINGS)
    }
}
