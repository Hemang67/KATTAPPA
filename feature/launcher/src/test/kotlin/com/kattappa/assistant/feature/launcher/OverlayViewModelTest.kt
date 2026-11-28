package com.kattappa.assistant.feature.launcher

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.data.InMemorySettingsRepository
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.testing.FakeActionExecutor
import com.kattappa.assistant.core.testing.FakeSpeechToTextEngine
import com.kattappa.assistant.core.testing.FakeTextToSpeechEngine
import com.kattappa.assistant.domain.EchoAssistantEngine
import com.kattappa.assistant.domain.feature.WakeWordPause
import com.kattappa.assistant.domain.speech.SttEvent
import com.kattappa.assistant.integration.system.SystemStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OverlayViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var status = SystemStatus(isDefaultHome = false, microphoneGranted = true, notificationsGranted = true, canInstallPackages = true)
    private val stt = FakeSpeechToTextEngine()
    private val tts = FakeTextToSpeechEngine()
    private val log = mutableListOf<String>()
    private val wakeWord = object : WakeWordPause {
        override suspend fun pause() { log += "pause" }
        override fun resume() { log += "resume" }
    }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = OverlayViewModel(InMemorySettingsRepository(), { status }, stt, tts, EchoAssistantEngine(), FakeActionExecutor(), wakeWord)

    private fun kotlinx.coroutines.test.TestScope.collectCloses(vm: OverlayViewModel): MutableList<Long> {
        val closes = mutableListOf<Long>()
        backgroundScope.launch(dispatcher) { vm.closeRequests.collect { closes += testScheduler.currentTime } }
        return closes
    }

    @Test fun onShown_startsListeningAtOnce() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onShown()
        advanceTimeBy(100)
        assertThat(stt.listenCalls).hasSize(1)
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Listening)
    }

    @Test fun onShownAgain_whileListening_doesNotCancelTheListening() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onShown()
        advanceTimeBy(100)
        vm.onShown() // the same detection delivered twice, or a new intent
        advanceTimeBy(100)
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Listening)
        assertThat(stt.listenCalls).hasSize(1)
    }

    @Test fun closesTwoSecondsAfterTheConversationEnds() = runTest(dispatcher) {
        stt.script += listOf(SttEvent.Final(listOf("hello"), null))
        val vm = viewModel()
        val closes = collectCloses(vm)
        vm.onShown()
        advanceTimeBy(1_900)
        assertThat(closes).isEmpty()
        advanceTimeBy(300)
        assertThat(closes).hasSize(1)
        assertThat(tts.spoken).hasSize(1) // it answered first
    }

    @Test fun staysOpenWhileTheConversationContinues() = runTest(dispatcher) {
        stt.script += listOf(SttEvent.Final(listOf("hello"), null))
        tts.hang = true // still speaking
        val vm = viewModel()
        val closes = collectCloses(vm)
        vm.onShown()
        advanceTimeBy(30_000)
        assertThat(closes).isEmpty()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Speaking)
    }

    @Test fun closesAfterFiveSecondsIfNothingEverStarted() = runTest(dispatcher) {
        status = status.copy(microphoneGranted = false) // listening cannot start
        val vm = viewModel()
        val closes = collectCloses(vm)
        vm.onShown()
        advanceTimeBy(4_900)
        assertThat(closes).isEmpty()
        advanceTimeBy(300)
        assertThat(closes).hasSize(1)
    }

    @Test fun whileIdleBeforeAnyShow_itDoesNotCloseByItself() = runTest(dispatcher) {
        val vm = viewModel()
        val closes = collectCloses(vm)
        advanceTimeBy(60_000)
        assertThat(closes).isEmpty()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Idle)
    }

    @Test fun onHidden_stopsListening_andGivesTheMicrophoneBack() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onShown()
        advanceTimeBy(100)
        assertThat(stt.activeCollectors).isEqualTo(1)
        vm.onHidden()
        advanceUntilIdle()
        assertThat(stt.activeCollectors).isEqualTo(0)
        assertThat(log).containsExactly("pause", "resume").inOrder()
    }

    @Test fun tappingTheCore_whileListening_stopsIt() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onShown()
        advanceTimeBy(100)
        vm.onCoreTap()
        advanceTimeBy(100)
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Idle)
    }

    @Test fun theSubtitlesFollowTheConversation() = runTest(dispatcher) {
        stt.script += listOf(SttEvent.Partial("open what"))
        val vm = viewModel()
        vm.onShown()
        runCurrent()
        advanceTimeBy(100)
        assertThat(vm.state.value.userLine).isEqualTo("open what")
    }
}
