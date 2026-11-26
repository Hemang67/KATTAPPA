package com.kattappa.assistant.feature.onboarding

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.integration.system.SystemStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val settings = FakeSettings()
    private var status = SystemStatus(isDefaultHome = false, microphoneGranted = false, notificationsGranted = true, canInstallPackages = false)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = OnboardingViewModel(settings) { status }

    @Test fun stepsRunInEnumOrder() = runTest(dispatcher) {
        val vm = viewModel()
        val seen = mutableListOf(vm.state.value.step)
        repeat(OnboardingStep.entries.size - 1) {
            vm.next()
            seen += vm.state.value.step
        }
        assertThat(seen).containsExactlyElementsIn(OnboardingStep.entries).inOrder()
        vm.next()
        assertThat(vm.state.value.step).isEqualTo(OnboardingStep.Summary)
    }

    @Test fun skip_movesOnWithoutChangingSettings() = runTest(dispatcher) {
        val vm = viewModel()
        val before = settings.flow.value
        vm.skip()
        assertThat(vm.state.value.step).isEqualTo(OnboardingStep.Microphone)
        assertThat(settings.flow.value).isEqualTo(before)
    }

    @Test fun resume_afterGrant_marksStepSatisfied() = runTest(dispatcher) {
        val vm = viewModel()
        vm.next()
        assertThat(vm.state.value.satisfied).isFalse()
        status = status.copy(microphoneGranted = true)
        vm.onResume()
        assertThat(vm.state.value.satisfied).isTrue()
    }

    @Test fun finish_persistsCompleted() = runTest(dispatcher) {
        val vm = viewModel()
        vm.finish()
        assertThat(settings.flow.value.onboardingCompleted).isTrue()
        assertThat(vm.finished.value).isTrue()
    }

    @Test fun back_fromLanguage_staysOnLanguage() = runTest(dispatcher) {
        val vm = viewModel()
        vm.back()
        assertThat(vm.state.value.step).isEqualTo(OnboardingStep.Language)
    }

    @Test fun back_returnsToPreviousStep() = runTest(dispatcher) {
        val vm = viewModel()
        vm.next()
        vm.next()
        vm.back()
        assertThat(vm.state.value.step).isEqualTo(OnboardingStep.Microphone)
    }

    @Test fun setLanguage_persists() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setLanguage(AppLanguage.GUJARATI)
        assertThat(settings.flow.value.language).isEqualTo(AppLanguage.GUJARATI)
        assertThat(vm.state.value.language).isEqualTo(AppLanguage.GUJARATI)
    }

    @Test fun summary_reflectsRealStatus() = runTest(dispatcher) {
        val vm = viewModel()
        assertThat(vm.state.value.summary).containsExactly(
            "Microphone" to false,
            "Notifications" to true,
            "Home app" to false,
            "Install updates" to false,
        ).inOrder()
    }

    @Test fun isSatisfied_mapping() {
        val s = SystemStatus(isDefaultHome = true, microphoneGranted = true, notificationsGranted = false, canInstallPackages = true)
        assertThat(isSatisfied(OnboardingStep.Microphone, s)).isTrue()
        assertThat(isSatisfied(OnboardingStep.Notifications, s)).isFalse()
        assertThat(isSatisfied(OnboardingStep.HomeApp, s)).isTrue()
        assertThat(isSatisfied(OnboardingStep.Updates, s)).isTrue()
        assertThat(isSatisfied(OnboardingStep.Language, s)).isFalse()
        assertThat(isSatisfied(OnboardingStep.Summary, s)).isFalse()
    }

    private class FakeSettings : SettingsRepository {
        val flow = MutableStateFlow(AssistantSettings())
        override val settings: Flow<AssistantSettings> = flow
        override suspend fun setLanguage(language: AppLanguage) { flow.value = flow.value.copy(language = language) }
        override suspend fun setMessagingApp(app: MessagingApp) { flow.value = flow.value.copy(messagingApp = app) }
        override suspend fun setOnboardingCompleted(done: Boolean) { flow.value = flow.value.copy(onboardingCompleted = done) }
        override suspend fun setUpdateAutoCheck(on: Boolean) { flow.value = flow.value.copy(updateAutoCheck = on) }
    }
}
