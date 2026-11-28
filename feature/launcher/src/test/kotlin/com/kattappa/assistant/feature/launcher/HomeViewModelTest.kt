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
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.EchoAssistantEngine
import com.kattappa.assistant.domain.EngineReply
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.testing.FakeAssistantEngine
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.conversation.ConversationPrompt
import com.kattappa.assistant.domain.feature.WakeWordPause
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SttEvent
import com.kattappa.assistant.integration.system.SystemStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
    private var engine: AssistantEngine = EchoAssistantEngine()
    private val executor = FakeActionExecutor()
    private var updateChecks = 0
    private var resyncs = 0
    private val features = com.kattappa.assistant.core.testing.fakeFeatures()
    private val guard = com.kattappa.assistant.core.testing.FakeSpeakGuard()
    private val launchRequests = HomeLaunchRequests()
    private var now = java.time.ZonedDateTime.of(java.time.LocalDateTime.of(2026, 11, 28, 9, 0), java.time.ZoneId.of("Asia/Kolkata"))
    private val voice = Capabilities(voiceInput = true, wakeWord = false, powerButton = false)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(startup: StartupInitializer = StartupInitializer(settings) { status }) =
        HomeViewModel(settings, { status }, stt, tts, engine, executor, voice, { updateChecks++ }, features.services, guard, { now }, launchRequests, { visible -> if (visible) resyncs++ }, startup, WakeWordPause.None)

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

    // ---- actions and prompts for commands

    private fun scripted(vararg replies: EngineReply?) = FakeAssistantEngine().also { it.replies.addAll(replies) }

    @Test fun setLanguageAction_persistsTheLanguage() = runTest(dispatcher) {
        engine = scripted(EngineReply("", AssistantAction.SetLanguage(AppLanguage.HINDI)))
        val vm = viewModel()
        vm.onTypedSubmit("speak hindi")
        advanceUntilIdle()
        assertThat(settings.settings.first().language).isEqualTo(AppLanguage.HINDI)
    }

    @Test fun checkUpdatesAction_startsTheUpdateCheck_notTheExecutor() = runTest(dispatcher) {
        engine = scripted(EngineReply("", AssistantAction.CheckUpdates))
        val vm = viewModel()
        vm.onTypedSubmit("check for updates")
        advanceUntilIdle()
        assertThat(updateChecks).isEqualTo(1)
        assertThat(executor.executed).isEmpty()
    }

    @Test fun phoneAction_isExecuted_andItsOutcomeSpoken() = runTest(dispatcher) {
        val open = AssistantAction.Flashlight(on = true)
        engine = FakeAssistantEngine { _, _, _ -> EngineReply("Flashlight on.") }.also { it.replies += EngineReply("", open) }
        val vm = viewModel()
        vm.onTypedSubmit("torch on")
        advanceUntilIdle()
        assertThat(executor.executed).containsExactly(open)
        assertThat(tts.spoken.single().text).isEqualTo("Flashlight on.")
    }

    @Test fun contactsPrompt_requestsPermission_thenListensForTheRepeat() = runTest(dispatcher) {
        engine = scripted(EngineReply("I need contacts.", prompt = ConversationPrompt.ContactsPermission))
        val vm = viewModel()
        vm.onTypedSubmit("call papa")
        advanceUntilIdle()
        assertThat(vm.state.value.prompt).isEqualTo(ConversationPrompt.ContactsPermission)
        vm.events.test {
            vm.onPromptAction()
            assertThat(awaitItem()).isEqualTo(HomeEvent.RequestContactsPermission)
        }
        vm.onContactsPermissionResult(granted = true)
        advanceUntilIdle()
        assertThat(vm.state.value.prompt).isNull()
        assertThat(stt.listenCalls).hasSize(1)
    }

    @Test fun contactsDenied_justDismisses() = runTest(dispatcher) {
        engine = scripted(EngineReply("I need contacts.", prompt = ConversationPrompt.ContactsPermission))
        val vm = viewModel()
        vm.onTypedSubmit("call papa")
        advanceUntilIdle()
        vm.onContactsPermissionResult(granted = false)
        advanceUntilIdle()
        assertThat(vm.state.value.prompt).isNull()
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun callPrompt_requestsPermission_thenListensForTheYes() = runTest(dispatcher) {
        engine = scripted(EngineReply("Calling needs permission.", prompt = ConversationPrompt.CallPermission))
        val vm = viewModel()
        vm.onTypedSubmit("yes")
        advanceUntilIdle()
        vm.events.test {
            vm.onPromptAction()
            assertThat(awaitItem()).isEqualTo(HomeEvent.RequestCallPermission)
        }
        vm.onCallPermissionResult(granted = true)
        advanceUntilIdle()
        assertThat(stt.listenCalls).hasSize(1)
    }

    @Test fun newPrompts_haveButtonLabels() {
        assertThat(promptActionLabel(ConversationPrompt.ContactsPermission)).isEqualTo("Allow contacts")
        assertThat(promptActionLabel(ConversationPrompt.CallPermission)).isEqualTo("Allow calling")
    }

    // ---- the morning briefing

    private fun briefingOn(speak: Boolean = true, last: String? = null) {
        features.on += com.kattappa.assistant.domain.feature.AssistantFeature.Briefing
        settings = InMemorySettingsRepository(
            AssistantSettings(briefingOn = true, briefingSpeak = speak, briefingMinutes = 8 * 60, lastBriefingDay = last, briefingSources = emptySet()),
        )
    }

    @Test fun autoSpeak_firstResumeAfterTheTime_speaksOnce_thenNotAgainToday() = runTest(dispatcher) {
        briefingOn()
        val vm = viewModel()
        vm.onResume()
        advanceUntilIdle()
        assertThat(tts.spoken).hasSize(1)
        assertThat(tts.spoken.single().text).startsWith("Good morning.")
        assertThat(settings.settings.first().lastBriefingDay).isEqualTo("2026-11-28")
        vm.onResume()
        advanceUntilIdle()
        assertThat(tts.spoken).hasSize(1)
    }

    @Test fun autoSpeak_twoResumesAtOnce_speakOnlyOnce() = runTest(dispatcher) {
        briefingOn()
        val vm = viewModel()
        vm.onResume()
        vm.onResume()
        advanceUntilIdle()
        assertThat(tts.spoken).hasSize(1)
    }

    @Test fun autoSpeakOff_neverSpeaksOnResume() = runTest(dispatcher) {
        briefingOn(speak = false)
        val vm = viewModel()
        vm.onResume()
        advanceUntilIdle()
        assertThat(tts.spoken).isEmpty()
        assertThat(vm.state.value.replyLine).isNull()
    }

    @Test fun beforeTheTime_onResume_doesNothing() = runTest(dispatcher) {
        briefingOn()
        now = now.withHour(7)
        val vm = viewModel()
        vm.onResume()
        advanceUntilIdle()
        assertThat(tts.spoken).isEmpty()
    }

    @Test fun alreadyPresentedToday_onResume_doesNothing() = runTest(dispatcher) {
        briefingOn(last = "2026-11-28")
        val vm = viewModel()
        vm.onResume()
        advanceUntilIdle()
        assertThat(tts.spoken).isEmpty()
    }

    @Test fun briefingSwitchOff_onResume_doesNothing() = runTest(dispatcher) {
        briefingOn()
        features.on.clear()
        val vm = viewModel()
        vm.onResume()
        advanceUntilIdle()
        assertThat(tts.spoken).isEmpty()
        assertThat(settings.settings.first().lastBriefingDay).isNull()
    }

    @Test fun silentRinger_showsTheTextButDoesNotSpeak() = runTest(dispatcher) {
        briefingOn()
        guard.ringerNormal = false
        val vm = viewModel()
        vm.onResume()
        advanceUntilIdle()
        assertThat(tts.spoken).isEmpty()
        assertThat(vm.state.value.replyLine).startsWith("Good morning.")
    }

    @Test fun duringACall_showsTheTextButDoesNotSpeak() = runTest(dispatcher) {
        briefingOn()
        guard.inCall = true
        val vm = viewModel()
        vm.onResume()
        advanceUntilIdle()
        assertThat(tts.spoken).isEmpty()
        assertThat(vm.state.value.replyLine).startsWith("Good morning.")
    }

    @Test fun briefingNotificationTap_presentsTheBriefing_butStaysSilentWhenSpeakAloudIsOff() = runTest(dispatcher) {
        briefingOn(speak = false)
        now = now.withHour(6)
        val vm = viewModel()
        advanceUntilIdle()
        launchRequests.request(HomeRequest.Briefing)
        advanceUntilIdle()
        assertThat(vm.state.value.replyLine).startsWith("Good morning.")
        assertThat(tts.spoken).isEmpty() // "Speak it aloud" is off: never read a calendar out in a quiet office
    }

    @Test fun briefingNotificationTap_speaksWhenSpeakAloudIsOn() = runTest(dispatcher) {
        briefingOn(speak = true)
        now = now.withHour(6)
        viewModel()
        advanceUntilIdle()
        launchRequests.request(HomeRequest.Briefing)
        advanceUntilIdle()
        assertThat(tts.spoken).hasSize(1)
    }

    @Test fun autoBriefing_doesNotCutOffAConversationThatIsAlreadyListening() = runTest(dispatcher) {
        briefingOn()
        val vm = viewModel()
        vm.onCoreTap() // listening for a command
        advanceUntilIdle()
        assertThat(stt.activeCollectors).isEqualTo(1)
        vm.onResume()
        advanceUntilIdle()
        assertThat(tts.spoken).isEmpty()
        assertThat(stt.activeCollectors).isEqualTo(1) // still listening
        assertThat(settings.settings.first().lastBriefingDay).isNull() // still due: the next resume presents it
        vm.onCoreTap() // owner stops listening
        advanceUntilIdle()
        vm.onResume()
        advanceUntilIdle()
        assertThat(tts.spoken).hasSize(1)
        assertThat(settings.settings.first().lastBriefingDay).isEqualTo("2026-11-28")
    }

    @Test fun briefingRequestedFromTheNotification_whileSpeakingSomethingElse_isNotInterruptedEither() = runTest(dispatcher) {
        briefingOn()
        tts.hang = true
        stt.script += listOf(SttEvent.Final(listOf("hello"), null))
        val vm = viewModel()
        vm.onCoreTap()
        advanceUntilIdle()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Speaking)
        launchRequests.request(HomeRequest.Briefing)
        advanceUntilIdle()
        assertThat(tts.spoken.map { it.text }.none { it.startsWith("Good morning.") }).isTrue()
    }

    @Test fun briefingNotificationTap_whenTheSwitchIsOff_doesNothing() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        launchRequests.request(HomeRequest.Briefing)
        advanceUntilIdle()
        assertThat(tts.spoken).isEmpty()
        assertThat(vm.state.value.replyLine).isNull()
    }

    // ---- the power-button assistant

    private fun powerButtonOn() {
        features.on += com.kattappa.assistant.domain.feature.AssistantFeature.PowerButton
    }

    @Test fun onAssistLaunched_whileIdle_startsListening() = runTest(dispatcher) {
        powerButtonOn()
        val vm = viewModel()
        advanceUntilIdle()
        launchRequests.request(HomeRequest.Listen)
        advanceUntilIdle()
        assertThat(stt.listenCalls).hasSize(1)
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Listening)
    }

    @Test fun onAssistLaunched_whileSpeaking_stopsSpeechAndListens() = runTest(dispatcher) {
        powerButtonOn()
        tts.hang = true
        stt.script += listOf(SttEvent.Final(listOf("hello"), null))
        val vm = viewModel()
        vm.onCoreTap()
        advanceUntilIdle()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Speaking)
        launchRequests.request(HomeRequest.Listen)
        advanceUntilIdle()
        assertThat(tts.stopCalls).isAtLeast(1)
        assertThat(stt.listenCalls).hasSize(2)
    }

    @Test fun onAssistLaunched_whenMicDenied_showsThePermissionPrompt() = runTest(dispatcher) {
        powerButtonOn()
        status = status.copy(microphoneGranted = false)
        val vm = viewModel()
        advanceUntilIdle()
        launchRequests.request(HomeRequest.Listen)
        advanceUntilIdle()
        assertThat(vm.state.value.prompt).isEqualTo(ConversationPrompt.MicPermission)
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun listenRequest_withOnlyTheWakeWordEnabled_startsListening() = runTest(dispatcher) {
        features.on += com.kattappa.assistant.domain.feature.AssistantFeature.WakeWord
        val vm = viewModel()
        advanceUntilIdle()
        launchRequests.request(HomeRequest.Listen)
        advanceUntilIdle()
        assertThat(stt.listenCalls).hasSize(1)
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Listening)
    }

    @Test fun listenRequest_whileAlreadyListening_doesNotCancelIt() = runTest(dispatcher) {
        powerButtonOn()
        val vm = viewModel()
        vm.onCoreTap()
        advanceUntilIdle()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Listening)
        launchRequests.request(HomeRequest.Listen) // a detection that raced with the tap
        advanceUntilIdle()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Listening)
        assertThat(stt.listenCalls).hasSize(1)
    }

    @Test fun listenRequest_whileHomeIsNotOnScreen_doesNotOpenTheMicrophone() = runTest(dispatcher) {
        features.on += com.kattappa.assistant.domain.feature.AssistantFeature.WakeWord
        val vm = viewModel()
        advanceUntilIdle()
        vm.onPause() // for example Settings is open on top of Home
        launchRequests.request(HomeRequest.Listen)
        advanceUntilIdle()
        assertThat(stt.listenCalls).isEmpty()
        vm.onResume() // and when Home comes back the stale request does not fire either
        advanceUntilIdle()
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun onAssistLaunched_whenTheSwitchIsOff_doesNothing() = runTest(dispatcher) {
        val vm = viewModel() // another app could send the LISTEN action; the gate is checked again here
        advanceUntilIdle()
        launchRequests.request(HomeRequest.Listen)
        advanceUntilIdle()
        assertThat(stt.listenCalls).isEmpty()
        assertThat(vm.state.value.coreState).isEqualTo(CoreState.Idle)
    }

    @Test fun everyResume_resyncsTheFeatures() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        val before = resyncs
        vm.onResume()
        advanceUntilIdle()
        assertThat(resyncs).isEqualTo(before + 1)
    }

    // ---- the hint line follows what is really on

    @Test fun hintFollowsTheGate_liveWhenASwitchIsTurnedOn() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        assertThat(vm.state.value.hint).isEqualTo("Tap the core to speak")
        features.on += com.kattappa.assistant.domain.feature.AssistantFeature.PowerButton
        vm.onResume()
        advanceUntilIdle()
        assertThat(vm.state.value.hint).isEqualTo("Tap the core or hold the power button")
        features.on += com.kattappa.assistant.domain.feature.AssistantFeature.WakeWord
        vm.onResume()
        advanceUntilIdle()
        assertThat(vm.state.value.hint).isEqualTo("Say \"Hey Kattappa\" or tap the core")
        features.requirementMet = { it != com.kattappa.assistant.domain.feature.AssistantFeature.WakeWord } // e.g. the role was taken away
        vm.onResume()
        advanceUntilIdle()
        assertThat(vm.state.value.hint).isEqualTo("Tap the core or hold the power button")
    }
}
