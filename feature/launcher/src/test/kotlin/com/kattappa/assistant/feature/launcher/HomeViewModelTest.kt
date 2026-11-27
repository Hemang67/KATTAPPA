package com.kattappa.assistant.feature.launcher

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage.ENGLISH
import com.kattappa.assistant.core.common.AppLanguage.GUJARATI
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.InMemorySettingsRepository
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.testing.FakeActionExecutor
import com.kattappa.assistant.core.testing.FakeSpeechToTextEngine
import com.kattappa.assistant.core.testing.FakeTextToSpeechEngine
import com.kattappa.assistant.domain.EchoAssistantEngine
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.conversation.ConversationPrompt
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SttEvent
import com.kattappa.assistant.integration.system.SystemStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    private var settings = InMemorySettingsRepository()
    private val stt = FakeSpeechToTextEngine()
    private val tts = FakeTextToSpeechEngine()
    private val voice = Capabilities(voiceInput = true, wakeWord = false, powerButton = false)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(startup: StartupInitializer = StartupInitializer(settings) { status }) =
        HomeViewModel(settings, { status }, stt, tts, EchoAssistantEngine(), FakeActionExecutor(), voice, startup)

    @Test fun headlineAndHint_advertiseTapToSpeak() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        assertThat(vm.state.value.headline).isEqualTo("TAP TO SPEAK")
        assertThat(vm.state.value.hint).isEqualTo("Tap the core to speak")
    }

    @Test fun tap_listens_showsPartial_thenSpeaksReply() = runTest(dispatcher) {
        stt.script += listOf(SttEvent.Partial("call"))
        val vm = viewModel()
        vm.onCoreTap()
        advanceUntilIdle()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Listening)
        assertThat(vm.state.value.userLine).isEqualTo("call")
        vm.onCoreTap() // stop listening
        advanceUntilIdle()
        stt.script += listOf(SttEvent.Final(listOf("call papa"), null))
        vm.onCoreTap()
        advanceUntilIdle()
        assertThat(tts.spoken.single().text).isEqualTo(Phrases.heard("call papa", ENGLISH))
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Idle)
    }

    @Test fun tapWithoutMic_prompts_andTheButtonAsksForPermission() = runTest(dispatcher) {
        status = status.copy(microphoneGranted = false)
        val vm = viewModel()
        vm.onCoreTap()
        advanceUntilIdle()
        assertThat(vm.state.value.prompt).isEqualTo(ConversationPrompt.MicPermission)
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Attention)
        vm.events.test {
            vm.onPromptAction()
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(HomeEvent.RequestMicPermission)
        }
    }

    @Test fun micGranted_afterPrompt_listensRightAway() = runTest(dispatcher) {
        status = status.copy(microphoneGranted = false)
        val vm = viewModel()
        vm.onCoreTap()
        advanceUntilIdle()
        status = status.copy(microphoneGranted = true)
        vm.onMicPermissionResult(granted = true, canAskAgain = true)
        advanceUntilIdle()
        assertThat(vm.state.value.prompt).isNull()
        assertThat(stt.listenCalls).hasSize(1)
    }

    /** Review finding: once the microphone is denied for good, Android shows no dialog; send the owner to App info. */
    @Test fun micDeniedForGood_opensAppSettings() = runTest(dispatcher) {
        val vm = viewModel()
        vm.events.test {
            vm.onMicPermissionResult(granted = false, canAskAgain = false)
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(HomeEvent.OpenAppSettings)
        }
    }

    @Test fun micDeniedOnce_doesNotNag() = runTest(dispatcher) {
        val vm = viewModel()
        vm.events.test {
            vm.onMicPermissionResult(granted = false, canAskAgain = true)
            advanceUntilIdle()
            expectNoEvents()
        }
    }

    @Test fun onlineConsentPrompt_allow_savesConsentAndListens() = runTest(dispatcher) {
        settings = InMemorySettingsRepository(AssistantSettings(language = GUJARATI))
        stt.availabilityOf = { SpeechAvailability.OnlineOnly }
        val vm = viewModel()
        vm.onCoreTap()
        advanceUntilIdle()
        assertThat(vm.state.value.prompt).isEqualTo(ConversationPrompt.OnlineConsent(GUJARATI))
        vm.onPromptAction()
        advanceUntilIdle()
        assertThat(settings.current.onlineSpeechConsent).containsExactly(GUJARATI)
        assertThat(stt.listenCalls).containsExactly(GUJARATI to true)
    }

    @Test fun downloadPrompt_requestsTheOfflinePack() = runTest(dispatcher) {
        stt.availabilityOf = { SpeechAvailability.DownloadableOffline }
        val vm = viewModel()
        vm.onCoreTap()
        advanceUntilIdle()
        vm.onPromptAction()
        advanceUntilIdle()
        assertThat(stt.downloads).containsExactly(ENGLISH)
        assertThat(vm.state.value.prompt).isNull()
    }

    @Test fun pause_cancelsTheTurn_andReleasesTheMicrophone() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onCoreTap()
        advanceUntilIdle()
        assertThat(stt.activeCollectors).isEqualTo(1)
        vm.onPause()
        advanceUntilIdle()
        assertThat(stt.activeCollectors).isEqualTo(0)
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Idle)
    }

    @Test fun micRevoked_showsStatus_andTapAsksForPermission() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        status = status.copy(microphoneGranted = false)
        vm.onResume()
        advanceUntilIdle()
        assertThat(vm.state.value.status).isEqualTo("MICROPHONE PERMISSION NEEDED")
        assertThat(vm.state.value.statusWarning).isTrue()
        vm.events.test {
            vm.onStatusTap()
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(HomeEvent.RequestMicPermission)
        }
    }

    @Test fun notHome_statusTap_asksToFixHomeRole() = runTest(dispatcher) {
        status = status.copy(isDefaultHome = false)
        val vm = viewModel()
        advanceUntilIdle()
        assertThat(vm.state.value.status).isEqualTo("NOT SET AS HOME APP")
        vm.events.test {
            vm.onStatusTap()
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(HomeEvent.FixHomeRole)
        }
    }

    @Test fun longPress_opensTyping_andStopsListening() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onCoreTap()
        advanceUntilIdle()
        vm.onCoreLongPress()
        advanceUntilIdle()
        assertThat(vm.state.value.typing).isTrue()
        assertThat(stt.activeCollectors).isEqualTo(0)
    }

    @Test fun blankSubmit_keepsTyping() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onCoreLongPress()
        advanceUntilIdle()
        vm.onTypedSubmit("   ")
        advanceUntilIdle()
        assertThat(vm.state.value.typing).isTrue()
        assertThat(tts.spoken).isEmpty()
    }

    @Test fun typedSettings_opensSettings() = runTest(dispatcher) {
        val vm = viewModel()
        vm.events.test {
            vm.onTypedSubmit("settings")
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(HomeEvent.OpenSettings)
        }
        assertThat(vm.state.value.userLine).isEqualTo("settings")
        assertThat(vm.state.value.typing).isFalse()
    }

    @Test fun typedCommand_isEchoedAndSpoken() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onTypedSubmit("call papa")
        advanceUntilIdle()
        assertThat(vm.state.value.replyLine).isEqualTo(Phrases.heard("call papa", ENGLISH))
        assertThat(tts.spoken.single().text).isEqualTo(Phrases.heard("call papa", ENGLISH))
    }

    @Test fun longInput_userLineIsCapped() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onTypedSubmit("x".repeat(600))
        advanceUntilIdle()
        assertThat(vm.state.value.userLine!!.length).isAtMost(121)
    }

    @Test fun splash_runsOncePerProcess() = runTest(dispatcher) {
        val startup = StartupInitializer(settings) { status }
        val first = viewModel(startup)
        advanceUntilIdle()
        assertThat(first.splashStep.value).isNull()
        assertThat(startup.alreadyDone).isTrue()
        assertThat(viewModel(startup).splashStep.value).isNull()
    }
}
