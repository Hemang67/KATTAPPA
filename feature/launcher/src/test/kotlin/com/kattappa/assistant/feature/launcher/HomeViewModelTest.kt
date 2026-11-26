package com.kattappa.assistant.feature.launcher

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.domain.EchoAssistantEngine
import com.kattappa.assistant.integration.system.SystemStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var status = SystemStatus(isDefaultHome = true, microphoneGranted = true, notificationsGranted = true, canInstallPackages = true)
    private val settings = FakeSettings()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = HomeViewModel(
        settings = settings,
        statusReader = { status },
        engine = EchoAssistantEngine(),
        capabilities = Capabilities(voiceInput = false, wakeWord = false, powerButton = false),
        startup = StartupInitializer(settings) { status },
    )

    @Test fun tapWithoutVoice_explainsAndStaysIdle() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onCoreTap()
        advanceUntilIdle()
        assertThat(vm.state.value.replyLine).isEqualTo("Voice input arrives in phase 2. Long-press the core to type.")
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Idle)
    }

    @Test fun longPress_opensTyping() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onCoreLongPress()
        assertThat(vm.state.value.typing).isTrue()
    }

    @Test fun blankSubmit_changesNothing() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onCoreLongPress()
        advanceUntilIdle()
        val before = vm.state.value
        vm.onTypedSubmit("   ")
        advanceUntilIdle()
        assertThat(vm.state.value).isEqualTo(before)
        assertThat(vm.state.value.typing).isTrue()
    }

    @Test fun settings_emitsOpenSettings() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onCoreLongPress()
        vm.events.test {
            vm.onTypedSubmit("settings")
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(HomeEvent.OpenSettings)
        }
        assertThat(vm.state.value.userLine).isEqualTo("settings")
        assertThat(vm.state.value.typing).isFalse()
    }

    @Test fun otherCommand_showsLabelledStubReply() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onTypedSubmit("call papa")
        advanceUntilIdle()
        assertThat(vm.state.value.replyLine)
            .isEqualTo("I heard: \"call papa\". Understanding commands arrives in phase 3.")
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Idle)
    }

    @Test fun resume_rereadsStatus() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        assertThat(vm.state.value.status).isEqualTo("READY TO ASSIST YOU")
        status = status.copy(isDefaultHome = false)
        vm.onResume()
        assertThat(vm.state.value.status).isEqualTo("NOT SET AS HOME APP")
        assertThat(vm.state.value.statusWarning).isTrue()
    }

    @Test fun statusTap_whenWarning_asksToFixHomeRole() = runTest(dispatcher) {
        status = status.copy(isDefaultHome = false)
        val vm = viewModel()
        vm.events.test {
            vm.onStatusTap()
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(HomeEvent.FixHomeRole)
        }
    }

    @Test fun longInput_userLineIsCapped() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onTypedSubmit("x".repeat(600))
        advanceUntilIdle()
        assertThat(vm.state.value.userLine!!.length).isAtMost(123)
    }

    @Test fun splash_runsOncePerProcess() = runTest(dispatcher) {
        val startup = StartupInitializer(settings) { status }
        val first = HomeViewModel(settings, { status }, EchoAssistantEngine(), Capabilities(false, false, false), startup)
        advanceUntilIdle()
        assertThat(first.splashStep.value).isNull()
        assertThat(startup.alreadyDone).isTrue()
        val second = HomeViewModel(settings, { status }, EchoAssistantEngine(), Capabilities(false, false, false), startup)
        assertThat(second.splashStep.value).isNull()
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
