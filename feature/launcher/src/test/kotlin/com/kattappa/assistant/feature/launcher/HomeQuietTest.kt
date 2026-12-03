package com.kattappa.assistant.feature.launcher

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.InMemorySettingsRepository
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.testing.FakeActionExecutor
import com.kattappa.assistant.core.testing.FakeSpeechToTextEngine
import com.kattappa.assistant.core.testing.FakeTextToSpeechEngine
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.EchoAssistantEngine
import com.kattappa.assistant.domain.feature.WakeWordPause
import com.kattappa.assistant.domain.speech.SpeechAvailability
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

/** Home shows no words: what used to be a line of text is now the core's colour, a vibration, or a Settings item. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeQuietTest {
    private val dispatcher = StandardTestDispatcher()
    private var status = SystemStatus(isDefaultHome = true, microphoneGranted = true, notificationsGranted = true, canInstallPackages = true)
    private var settings = InMemorySettingsRepository()
    private val stt = FakeSpeechToTextEngine()
    private val tts = FakeTextToSpeechEngine()
    private var engine: AssistantEngine = EchoAssistantEngine()
    private val executor = FakeActionExecutor()
    private val features = com.kattappa.assistant.core.testing.fakeFeatures()
    private val guard = com.kattappa.assistant.core.testing.FakeSpeakGuard()
    private val haptics = FakeHaptics()
    private val voice = Capabilities(voiceInput = true, wakeWord = false, powerButton = false)
    private val noVoice = Capabilities(voiceInput = false, wakeWord = false, powerButton = false)
    private val now = java.time.ZonedDateTime.of(java.time.LocalDateTime.of(2026, 11, 28, 9, 0), java.time.ZoneId.of("Asia/Kolkata"))

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(caps: Capabilities = voice) = HomeViewModel(
        settings, { status }, stt, tts, engine, executor, caps, { }, features.services, guard, { now }, HomeLaunchRequests(), { },
        StartupInitializer(settings) { status }, WakeWordPause.None, haptics,
    )

    @Test fun homeState_carriesNoText() {
        val strings = HomeUiState::class.java.declaredFields.filter { it.type == String::class.java }
        assertThat(strings).isEmpty()
    }

    @Test fun everythingFine_theCoreIsCalm() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        assertThat(vm.state.value.attention).isFalse()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Idle)
    }

    @Test fun microphoneMissing_theCoreTurnsAmber() = runTest(dispatcher) {
        status = status.copy(microphoneGranted = false)
        val vm = viewModel()
        advanceUntilIdle()
        assertThat(vm.state.value.attention).isTrue()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Attention)
    }

    @Test fun homeRoleLost_theCoreTurnsAmber() = runTest(dispatcher) {
        status = status.copy(isDefaultHome = false)
        val vm = viewModel()
        advanceUntilIdle()
        assertThat(vm.state.value.attention).isTrue()
    }

    @Test fun speechDataMissing_theCoreTurnsAmber_andNothingOpensOnHome() = runTest(dispatcher) {
        stt.availabilityOf = { SpeechAvailability.DownloadableOffline }
        val vm = viewModel()
        vm.events.test {
            vm.onCoreTap()
            advanceUntilIdle()
            assertThat(vm.state.value.attention).isTrue()
            expectNoEvents()
        }
    }

    @Test fun microphonePrompt_opensAndroidsOwnDialogAtOnce() = runTest(dispatcher) {
        status = status.copy(microphoneGranted = false)
        val vm = viewModel()
        vm.events.test {
            vm.onCoreTap()
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(HomeEvent.RequestMicPermission)
        }
    }

    @Test fun ownerListen_withVoice_listens() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onOwnerListen()
        advanceUntilIdle()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Listening)
        assertThat(vm.state.value.typing).isFalse()
    }

    @Test fun ownerListen_whileListening_stops() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onOwnerListen()
        advanceUntilIdle()
        vm.onOwnerListen()
        advanceUntilIdle()
        assertThat(stt.activeCollectors).isEqualTo(0)
    }

    @Test fun ownerListen_withoutVoice_opensTyping() = runTest(dispatcher) {
        val vm = viewModel(noVoice)
        vm.onOwnerListen()
        advanceUntilIdle()
        assertThat(vm.state.value.typing).isTrue()
        assertThat(stt.activeCollectors).isEqualTo(0)
    }

    @Test fun blankTypedSubmit_keepsTheTypingBarOpen() = runTest(dispatcher) {
        val vm = viewModel(noVoice)
        vm.onOwnerListen()
        advanceUntilIdle()
        vm.onTypedSubmit("   ")
        advanceUntilIdle()
        assertThat(vm.state.value.typing).isTrue()
        assertThat(tts.spoken).isEmpty()
    }

    @Test fun listening_ticks_once() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onOwnerListen()
        advanceUntilIdle()
        assertThat(haptics.ticks).isEqualTo(1)
        assertThat(haptics.doubles).isEqualTo(0)
    }

    @Test fun somethingNeedsAttention_doubleTicks_once() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        status = status.copy(microphoneGranted = false) // revoked while KATTAPPA was away
        vm.onResume()
        advanceUntilIdle()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Attention)
        assertThat(haptics.doubles).isEqualTo(1)
        assertThat(haptics.ticks).isEqualTo(0)
    }
}
