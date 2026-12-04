package com.kattappa.assistant.domain.conversation

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.AppLanguage.ENGLISH
import com.kattappa.assistant.core.testing.FakeActionExecutor
import com.kattappa.assistant.core.testing.FakeAssistantEngine
import com.kattappa.assistant.core.testing.FakeSpeechToTextEngine
import com.kattappa.assistant.core.testing.FakeTextToSpeechEngine
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.EngineReply
import com.kattappa.assistant.domain.Utterance
import com.kattappa.assistant.domain.EchoAssistantEngine
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.speech.SpeakResult
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.feature.WakeWordPause
import com.kattappa.assistant.domain.speech.SttEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversationControllerTest {
    private val stt = FakeSpeechToTextEngine()
    private val tts = FakeTextToSpeechEngine()
    private var language = ENGLISH
    private var voiceIds = emptyMap<AppLanguage, String>()
    private var pitch = 0.9f
    private var consent = emptySet<AppLanguage>()
    private var mic = true

    // The controller runs in backgroundScope; runCurrent() executes it (advanceUntilIdle() ignores
    // background-only work). The fakes never delay, so everything happens at virtual time 0.
    private val executor = FakeActionExecutor()

    /** Records when the controller takes and gives back the microphone, in order with the recogniser. */
    private val log = mutableListOf<String>()
    private val wakeWord = object : WakeWordPause {
        override suspend fun pause() { log += "pause" }
        override fun resume() { log += "resume" }
    }

    private fun TestScope.controller(engine: AssistantEngine = EchoAssistantEngine(), acknowledge: Boolean = false) = ConversationController(
        stt = stt,
        tts = tts,
        engine = engine,
        executor = executor,
        prefs = { VoicePrefs(language, voiceIds, pitch, consent) },
        micGranted = { mic },
        scope = backgroundScope,
        wakeWord = wakeWord,
        acknowledge = acknowledge,
    )

    private fun final(vararg alternatives: String, detected: AppLanguage? = null) =
        SttEvent.Final(alternatives.toList(), detected)

    @Test fun tapFromIdle_listens_thenFinalIsSpokenInSelectedLanguage() = runTest {
        stt.script += listOf(SttEvent.Ready, SttEvent.Partial("call"), final("call papa", "call baba"))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).containsExactly(ENGLISH to false)
        assertThat(tts.spoken.single().text).isEqualTo(Phrases.heard("call papa", ENGLISH))
        assertThat(c.state.value.userLine).isEqualTo("call papa")
        assertThat(c.state.value.replyLine).isEqualTo(Phrases.heard("call papa", ENGLISH))
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
    }

    @Test fun partialText_isShownWhileListening() = runTest {
        stt.script += listOf(SttEvent.Partial("open what"))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Listening)
        assertThat(c.state.value.userLine).isEqualTo("open what")
    }

    @Test fun detectedLanguage_overridesSelected() = runTest {
        stt.script += listOf(final("पापा को कॉल करो", detected = ENGLISH))
        controller().onCoreTap()
        runCurrent()
        assertThat(tts.spoken.single().language).isEqualTo(ENGLISH)
        assertThat(tts.spoken.single().text).isEqualTo(Phrases.heard("पापा को कॉल करो", ENGLISH))
    }

    @Test fun tapWhileListening_stopsAndReturnsIdle() = runTest {
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Listening)
        assertThat(stt.activeCollectors).isEqualTo(1)
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
        assertThat(stt.activeCollectors).isEqualTo(0)
    }

    @Test fun tapWhileSpeaking_stopsSpeech_andListensAgain() = runTest {
        stt.script += listOf(final("hello"))
        tts.hang = true
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Speaking)
        c.onCoreTap()
        runCurrent()
        assertThat(tts.stopCalls).isAtLeast(1)
        assertThat(stt.listenCalls).hasSize(2)
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Listening)
    }

    @Test fun typedTurn_neverOpensTheMicrophone() = runTest {
        controller().onTyped("hello")
        runCurrent()
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun noMic_promptsPermission_doesNotListen() = runTest {
        mic = false
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.prompt).isEqualTo(ConversationPrompt.MicPermission)
        assertThat(c.state.value.replyLine).isEqualTo(Phrases.micNeeded(ENGLISH))
        assertThat(stt.listenCalls).isEmpty()
        assertThat(tts.spoken).isEmpty()
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
    }

    @Test fun noRecognizer_promptsRecognizerMissing() = runTest {
        stt.available = false
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.prompt).isEqualTo(ConversationPrompt.RecognizerMissing)
        assertThat(c.state.value.replyLine).isEqualTo(Phrases.recognizerMissing(ENGLISH))
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun downloadablePack_promptsDownload_doesNotListen() = runTest {
        stt.availabilityOf = { SpeechAvailability.DownloadableOffline }
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.prompt).isEqualTo(ConversationPrompt.Download(ENGLISH))
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun onlineOnlyWithoutConsent_promptsConsent_doesNotListen() = runTest {
        stt.availabilityOf = { SpeechAvailability.OnlineOnly }
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.prompt).isEqualTo(ConversationPrompt.OnlineConsent(ENGLISH))
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun onlineOnlyWithConsent_listensOnline() = runTest {
        stt.availabilityOf = { SpeechAvailability.OnlineOnly }
        consent = setOf(ENGLISH)
        stt.script += listOf(final("hello"))
        controller().onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).containsExactly(ENGLISH to true)
    }

    // ---- "Yes boss": the owner hears and sees that KATTAPPA is listening

    private val yesBoss get() = Phrases.listening(ENGLISH)

    @Test fun aNewTurn_saysItIsListening_beforeTheMicrophoneOpens() = runTest {
        tts.hang = true // still saying it
        val c = controller(acknowledge = true)
        c.onCoreTap()
        runCurrent()
        assertThat(tts.spoken.map { it.text }).containsExactly(yesBoss)
        assertThat(c.state.value.replyLine).isEqualTo(yesBoss)
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Speaking)
        assertThat(stt.listenCalls).isEmpty() // it must not hear itself
        assertThat(log).containsExactly("pause") // and the wake word is already off the microphone
    }

    @Test fun afterSayingIt_itListens_andTheWordsStayUntilTheOwnerSpeaks() = runTest {
        val c = controller(acknowledge = true)
        c.onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).hasSize(1)
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Listening)
        assertThat(c.state.value.replyLine).isEqualTo(yesBoss)
    }

    @Test fun onceTheOwnerSpeaks_theirWordsReplaceIt() = runTest {
        stt.script += listOf(SttEvent.Partial("call"))
        val c = controller(acknowledge = true)
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.userLine).isEqualTo("call")
        assertThat(c.state.value.replyLine).isNull()
    }

    @Test fun aTapWhileItIsSayingIt_stopsEverything_withoutListening() = runTest {
        tts.hang = true
        val c = controller(acknowledge = true)
        c.onCoreTap()
        runCurrent()
        c.onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).isEmpty()
        assertThat(tts.spoken).hasSize(1)
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
        assertThat(log).containsExactly("pause", "resume").inOrder()
    }

    /** The wake word or power button delivered twice must not cancel the turn that is just starting. */
    @Test fun askingToListenAgainWhileItIsStarting_changesNothing() = runTest {
        tts.hang = true
        val c = controller(acknowledge = true)
        c.listenNow()
        runCurrent()
        c.listenNow()
        runCurrent()
        assertThat(tts.spoken).hasSize(1)
        assertThat(tts.stopCalls).isEqualTo(0)
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Speaking)
    }

    @Test fun theAnswerToItsOwnQuestion_isNotAcknowledgedAgain() = runTest {
        stt.script += listOf(final("call papa"))
        stt.script += listOf(final("the first one"))
        val engine = scripted(EngineReply("Which one?", listenAgain = true), EngineReply("Calling."))
        controller(engine, acknowledge = true).onCoreTap()
        runCurrent()
        assertThat(tts.spoken.map { it.text }).containsExactly(yesBoss, "Which one?", "Calling.").inOrder()
    }

    @Test fun theQuietSecondTry_staysQuiet() = runTest {
        stt.script += listOf(SttEvent.Error(SttError.NoSpeech))
        stt.script += listOf(SttEvent.Error(SttError.NoSpeech))
        controller(acknowledge = true).onCoreTap()
        runCurrent()
        assertThat(tts.spoken.map { it.text }).containsExactly(yesBoss, Phrases.didNotHear(ENGLISH)).inOrder()
    }

    @Test fun whenItCannotListen_itDoesNotSayItIsListening() = runTest {
        mic = false
        controller(acknowledge = true).onCoreTap()
        runCurrent()
        assertThat(tts.spoken.map { it.text }).doesNotContain(yesBoss)
    }

    @Test fun aTypedCommand_isNotAcknowledged() = runTest {
        controller(acknowledge = true).onTyped("hello")
        runCurrent()
        assertThat(tts.spoken.map { it.text }).doesNotContain(yesBoss)
    }

    // ---- once a command is done, the words go away

    private val clearAfter = ConversationController.CLEAR_BASE_MILLIS

    @Test fun afterACommand_theWordsStayAShortWhile_thenClear() = runTest {
        stt.script += listOf(final("hello"))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.userLine).isEqualTo("hello")
        assertThat(c.state.value.replyLine).isNotNull()
        advanceTimeBy(clearAfter - 100)
        runCurrent()
        assertThat(c.state.value.replyLine).isNotNull() // still readable
        advanceTimeBy(8_000) // a sentence-long reply: base time plus a little per character
        runCurrent()
        assertThat(c.state.value.userLine).isNull()
        assertThat(c.state.value.replyLine).isNull()
    }

    @Test fun aLongReply_staysLongerThanAShortOne() = runTest {
        val long = "Sentence number one of the morning briefing. ".repeat(12)
        val c = controller(scripted(EngineReply(long)))
        stt.script += listOf(final("briefing"))
        c.onCoreTap()
        runCurrent()
        advanceTimeBy(clearAfter + 500)
        runCurrent()
        assertThat(c.state.value.replyLine).isNotNull()
        advanceTimeBy(30_000)
        runCurrent()
        assertThat(c.state.value.replyLine).isNull()
    }

    @Test fun aNewTurn_cancelsThePendingClear_andKeepsItsOwnWords() = runTest {
        stt.script += listOf(final("one"))
        stt.script += listOf(final("two"))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        advanceTimeBy(clearAfter - 500)
        c.onCoreTap()
        runCurrent()
        advanceTimeBy(1_000) // the first clear would have fired by now
        runCurrent()
        assertThat(c.state.value.userLine).isEqualTo("two")
    }

    @Test fun whileSomethingNeedsTheOwner_theWordsStay() = runTest {
        mic = false // "allow the microphone" is a question, not a finished command
        val c = controller()
        c.onCoreTap()
        runCurrent()
        advanceTimeBy(60_000)
        runCurrent()
        assertThat(c.state.value.prompt).isNotNull()
        assertThat(c.state.value.replyLine).isNotNull()
    }

    @Test fun aSilentBriefing_clearsToo() = runTest {
        val c = controller()
        c.present("Good morning. Sunny today.", speak = false)
        runCurrent()
        assertThat(c.state.value.replyLine).isNotNull()
        advanceTimeBy(60_000)
        runCurrent()
        assertThat(c.state.value.replyLine).isNull()
    }

    // ---- nothing heard or understood: one quiet second try, so the owner does not have to start over

    @Test fun noSpeech_listensOnceMoreQuietly_beforeSayingAnything() = runTest {
        stt.script += listOf(SttEvent.Error(SttError.NoSpeech))
        stt.script += listOf(final("hello"))
        controller().onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).hasSize(2)
        assertThat(tts.spoken.map { it.text }).doesNotContain(Phrases.didNotHear(ENGLISH))
    }

    @Test fun noSpeechTwice_saysDidNotHear_afterExactlyTwoListens() = runTest {
        stt.script += listOf(SttEvent.Error(SttError.NoSpeech))
        stt.script += listOf(SttEvent.Error(SttError.NoSpeech))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).hasSize(2)
        assertThat(tts.spoken.map { it.text }).containsExactly(Phrases.didNotHear(ENGLISH))
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
    }

    @Test fun noMatch_listensOnceMoreQuietly() = runTest {
        stt.script += listOf(SttEvent.Error(SttError.NoMatch))
        stt.script += listOf(final("hello"))
        controller().onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).hasSize(2)
        assertThat(tts.spoken.map { it.text }).doesNotContain(Phrases.didNotCatch(ENGLISH))
    }

    @Test fun noMatchTwice_saysDidNotCatch() = runTest {
        stt.script += listOf(SttEvent.Error(SttError.NoMatch))
        stt.script += listOf(SttEvent.Error(SttError.NoMatch))
        controller().onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).hasSize(2)
        assertThat(tts.spoken.map { it.text }).containsExactly(Phrases.didNotCatch(ENGLISH))
    }

    @Test fun anErrorThatIsNotAboutSpeech_isNotRetried() = runTest {
        stt.script += listOf(SttEvent.Error(SttError.Network))
        controller().onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).hasSize(1)
        assertThat(tts.spoken.map { it.text }).containsExactly(Phrases.network(ENGLISH))
    }

    @Test fun languageNotSupportedError_promptsConsent() = runTest {
        stt.script += listOf(SttEvent.Error(SttError.LanguageNotSupported))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.prompt).isEqualTo(ConversationPrompt.OnlineConsent(ENGLISH))
        assertThat(tts.spoken).isEmpty()
    }

    @Test fun micRevokedMidSession_promptsPermission() = runTest {
        stt.script += listOf(SttEvent.Error(SttError.MicPermission))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.prompt).isEqualTo(ConversationPrompt.MicPermission)
    }

    @Test fun settingsTyped_emitsOpenSettingsAction() = runTest {
        val c = controller()
        val actions = mutableListOf<AssistantAction>()
        backgroundScope.launch { c.actions.collect { actions += it } }
        c.onTyped("settings")
        runCurrent()
        assertThat(actions).containsExactly(AssistantAction.OpenSettings)
        assertThat(tts.spoken.single().text).isEqualTo(Phrases.openingSettings(ENGLISH))
    }

    @Test fun typedWhileListening_cancelsListening() = runTest {
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(stt.activeCollectors).isEqualTo(1)
        c.onTyped("call papa")
        runCurrent()
        assertThat(stt.activeCollectors).isEqualTo(0)
        assertThat(tts.spoken.single().text).isEqualTo(Phrases.heard("call papa", ENGLISH))
    }

    @Test fun blankTyped_isIgnored() = runTest {
        val c = controller()
        c.onTyped("   ")
        runCurrent()
        assertThat(tts.spoken).isEmpty()
        assertThat(c.state.value).isEqualTo(ConversationState())
    }

    @Test fun noVoice_showsVoiceMissingPrompt_keepsReply() = runTest {
        tts.result = SpeakResult.NoVoice
        val c = controller()
        c.onTyped("hello")
        runCurrent()
        assertThat(c.state.value.prompt).isEqualTo(ConversationPrompt.VoiceMissing(ENGLISH))
        assertThat(c.state.value.replyLine).isEqualTo(Phrases.heard("hello", ENGLISH))
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
    }

    @Test fun levelEvents_updateLevel_resetOnIdle() = runTest {
        stt.script += listOf(SttEvent.Level(0.7f))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.level).isEqualTo(0.7f)
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.level).isEqualTo(0f)
    }

    @Test fun cancel_stopsEverything_releasesMic() = runTest {
        val c = controller()
        c.onCoreTap()
        runCurrent()
        c.cancel()
        runCurrent()
        assertThat(stt.activeCollectors).isEqualTo(0)
        assertThat(tts.stopCalls).isEqualTo(1)
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
    }

    @Test fun chosenVoiceAndDepth_reachTheVoiceEngine() = runTest {
        voiceIds = mapOf(ENGLISH to "voice-en-1")
        pitch = 0.85f
        controller().onTyped("hello")
        runCurrent()
        assertThat(tts.spoken.single().voiceId).isEqualTo("voice-en-1")
        assertThat(tts.spoken.single().pitch).isEqualTo(0.85f)
    }

    @Test fun longUtterance_userLineIsCapped() = runTest {
        stt.script += listOf(final("x".repeat(600)))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(c.state.value.userLine!!.length).isAtMost(121)
    }

    // ---- actions, outcomes and questions

    private fun scripted(
        vararg replies: EngineReply?,
        describer: (AssistantAction, ActionResult, AppLanguage) -> EngineReply = { _, _, _ -> EngineReply("") },
    ) = FakeAssistantEngine(describer).also { it.replies.addAll(replies) }

    private val open = AssistantAction.OpenApp("com.whatsapp", "Main", "WhatsApp")

    @Test fun executedAction_isRunThroughTheExecutor_andItsOutcomeIsSpoken() = runTest {
        val engine = scripted(EngineReply("", open)) { a, r, _ ->
            EngineReply(if (r == ActionResult.Done) "Opening ${(a as AssistantAction.OpenApp).label}." else "no")
        }
        controller(engine).onTyped("open whatsapp")
        runCurrent()
        assertThat(executor.executed).containsExactly(open)
        assertThat(tts.spoken.single().text).isEqualTo("Opening WhatsApp.")
    }

    @Test fun failedAction_isNeverReportedAsSuccess() = runTest {
        executor.result = { ActionResult.NotInstalled("WhatsApp") }
        val engine = scripted(EngineReply("", open)) { _, r, _ ->
            EngineReply(if (r is ActionResult.NotInstalled) "WhatsApp isn't installed." else "Opening WhatsApp.")
        }
        controller(engine).onTyped("open whatsapp")
        runCurrent()
        assertThat(tts.spoken.single().text).isEqualTo("WhatsApp isn't installed.")
    }

    @Test fun replyText_isSpokenBeforeTheOutcome() = runTest {
        val engine = scripted(EngineReply("Okay.", open)) { _, _, _ -> EngineReply("Opening WhatsApp.") }
        controller(engine).onTyped("x")
        runCurrent()
        assertThat(tts.spoken.single().text).isEqualTo("Okay. Opening WhatsApp.")
    }

    @Test fun appHandledActions_goToTheApp_notTheExecutor() = runTest {
        val engine = scripted(
            EngineReply("", AssistantAction.OpenSettings),
            EngineReply("", AssistantAction.CheckUpdates),
        ) { _, _, _ -> EngineReply("Done.") }
        val c = controller(engine)
        val actions = mutableListOf<AssistantAction>()
        backgroundScope.launch { c.actions.collect { actions += it } }
        c.onTyped("settings")
        runCurrent()
        c.onTyped("update")
        runCurrent()
        assertThat(actions).containsExactly(AssistantAction.OpenSettings, AssistantAction.CheckUpdates).inOrder()
        assertThat(executor.executed).isEmpty()
    }

    @Test fun changeLanguage_isConfirmedInTheNewLanguage() = runTest {
        val engine = scripted(EngineReply("", AssistantAction.SetLanguage(ENGLISH))) { _, _, _ -> EngineReply(Phrases.languageChanged(ENGLISH)) }
        val c = controller(engine)
        backgroundScope.launch { c.actions.collect { } }
        voiceIds = mapOf(ENGLISH to "hi-voice")
        c.onTyped("speak hindi")
        runCurrent()
        assertThat(tts.spoken.single().language).isEqualTo(ENGLISH)
        assertThat(tts.spoken.single().voiceId).isEqualTo("hi-voice")
    }

    @Test fun question_listensForTheAnswerOnce_thenActsOnIt() = runTest {
        val engine = scripted(EngineReply("Which one?", listenAgain = true), EngineReply("", open)) { _, _, _ -> EngineReply("Opening WhatsApp.") }
        stt.script += listOf(final("whatsapp"))
        stt.script += listOf(final("the first one"))
        val c = controller(engine)
        c.onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).hasSize(2)
        assertThat(engine.heard.map { it.alternatives.first() }).containsExactly("whatsapp", "the first one").inOrder()
        assertThat(tts.spoken.map { it.text }).containsExactly("Which one?", "Opening WhatsApp.").inOrder()
        assertThat(executor.executed).containsExactly(open)
    }

    @Test fun questionsNeverChainForever() = runTest {
        val engine = FakeAssistantEngine()
        repeat(20) { engine.replies += EngineReply("Again?", listenAgain = true) }
        repeat(20) { stt.script += listOf(final("hmm")) }
        val c = controller(engine)
        c.onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls.size).isAtMost(4)
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
    }

    @Test fun typedQuestion_isAnsweredByVoice() = runTest {
        val engine = scripted(EngineReply("Sure?", listenAgain = true), EngineReply("OK."))
        stt.script += listOf(final("yes"))
        controller(engine).onTyped("call papa")
        runCurrent()
        assertThat(stt.listenCalls).hasSize(1)
        assertThat(tts.spoken.map { it.text }).containsExactly("Sure?", "OK.").inOrder()
    }

    @Test fun interruptedQuestion_doesNotListenOnItsOwn() = runTest {
        tts.result = SpeakResult.Interrupted
        val engine = scripted(EngineReply("Which one?", listenAgain = true))
        controller(engine).onTyped("x")
        runCurrent()
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun promptFromTheEngine_isShown_andNoListening() = runTest {
        val engine = scripted(EngineReply("I need contacts access.", prompt = ConversationPrompt.ContactsPermission, listenAgain = true))
        val c = controller(engine)
        c.onTyped("call papa")
        runCurrent()
        assertThat(c.state.value.prompt).isEqualTo(ConversationPrompt.ContactsPermission)
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun promptFromTheOutcome_isShown() = runTest {
        executor.result = { ActionResult.NeedsPermission("android.permission.CALL_PHONE") }
        val call = AssistantAction.CallNow("+919876543210", "Papa")
        val engine = scripted(EngineReply("", call)) { _, _, _ ->
            EngineReply("I need calling permission.", prompt = ConversationPrompt.CallPermission)
        }
        val c = controller(engine)
        c.onTyped("yes")
        runCurrent()
        assertThat(c.state.value.prompt).isEqualTo(ConversationPrompt.CallPermission)
    }

    @Test fun alternatives_reachTheEngine_andNullReplyIsIgnored() = runTest {
        val engine = scripted(null)
        stt.script += listOf(final("call papa", "call bapa"))
        val c = controller(engine)
        c.onCoreTap()
        runCurrent()
        assertThat(engine.heard.single()).isEqualTo(Utterance(listOf("call papa", "call bapa"), ENGLISH))
        assertThat(tts.spoken).isEmpty()
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
    }

    // ---- leaving the screen (opening another app puts KATTAPPA in the background)

    @Test fun leavingWhileListening_releasesTheMicrophone() = runTest {
        val c = controller()
        c.onCoreTap()
        runCurrent()
        c.onLeftScreen()
        runCurrent()
        assertThat(stt.activeCollectors).isEqualTo(0)
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
    }

    @Test fun leavingWhileSpeakingAnOrdinaryReply_stopsIt() = runTest {
        tts.hang = true
        val c = controller()
        c.onTyped("hello")
        runCurrent()
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Speaking)
        c.onLeftScreen()
        runCurrent()
        assertThat(tts.stopCalls).isAtLeast(1)
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
    }

    @Test fun leavingWhileSpeakingAnActionsOutcome_letsItFinish() = runTest {
        tts.hang = true
        val engine = scripted(EngineReply("", open)) { _, _, _ -> EngineReply("Opening WhatsApp.") }
        val c = controller(engine)
        c.onTyped("open whatsapp")
        runCurrent()
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Speaking)
        c.onLeftScreen() // the opened app just took the screen
        runCurrent()
        assertThat(tts.stopCalls).isEqualTo(0)
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Speaking)
    }

    @Test fun anActionsOutcome_isStillSpokenWhenTheScreenWasLeftDuringIt_butNeverListensAgain() = runTest {
        lateinit var c: ConversationController
        val engine = scripted(EngineReply("", open)) { _, _, _ ->
            c.onLeftScreen() // the executor's launch backgrounded KATTAPPA before the outcome was built
            EngineReply("Opening WhatsApp. Anything else?", listenAgain = true)
        }
        c = controller(engine)
        c.onTyped("open whatsapp")
        runCurrent()
        assertThat(tts.spoken.single().text).isEqualTo("Opening WhatsApp. Anything else?")
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun backOnScreen_questionsListenAgain() = runTest {
        val c = controller(scripted(EngineReply("Which one?", listenAgain = true), EngineReply("OK.")))
        c.onLeftScreen()
        c.onEnteredScreen()
        stt.script += listOf(final("first"))
        c.onTyped("x")
        runCurrent()
        assertThat(stt.listenCalls).hasSize(1)
    }

    // ---- presenting text that nobody asked for (the morning briefing)

    @Test fun present_withSpeakFalse_showsTextAndNeverSpeaks() = runTest {
        val c = controller()
        c.present("Good morning.", speak = false)
        runCurrent()
        assertThat(c.state.value.replyLine).isEqualTo("Good morning.")
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
        assertThat(tts.spoken).isEmpty()
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun present_withSpeakTrue_speaksIt_inTheOwnersLanguage() = runTest {
        language = ENGLISH
        val c = controller()
        c.present("सुप्रभात।", speak = true)
        runCurrent()
        assertThat(tts.spoken.single().text).isEqualTo("सुप्रभात।")
        assertThat(tts.spoken.single().language).isEqualTo(ENGLISH)
        assertThat(c.state.value.replyLine).isEqualTo("सुप्रभात।")
        assertThat(stt.listenCalls).isEmpty()
    }

    @Test fun present_blankText_isIgnored() = runTest {
        val c = controller()
        c.present("   ", speak = true)
        runCurrent()
        assertThat(tts.spoken).isEmpty()
        assertThat(c.state.value).isEqualTo(ConversationState())
    }

    // ---- the microphone belongs to one owner at a time (Phase 5a)

    @Test fun aListeningTurn_pausesTheWakeWordBeforeTheRecogniser_andResumesAfter() = runTest {
        stt.script += listOf(final("hello"))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(log).containsExactly("pause", "resume").inOrder()
        assertThat(stt.listenCalls).hasSize(1)
    }

    @Test fun theWakeWordIsPaused_beforeTheRecogniserOpens() = runTest {
        stt.script += listOf(SttEvent.Partial("open"))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        // Still listening: the wake word is paused and not yet resumed.
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Listening)
        assertThat(log).containsExactly("pause")
    }

    @Test fun aTurnThatIsCancelled_stillResumes() = runTest {
        val c = controller()
        c.onCoreTap()
        runCurrent()
        c.onCoreTap() // tap while listening cancels the turn
        runCurrent()
        assertThat(log).containsExactly("pause", "resume").inOrder()
    }

    @Test fun cancel_whileListening_resumes() = runTest {
        val c = controller()
        c.onCoreTap()
        runCurrent()
        c.cancel()
        runCurrent()
        assertThat(log).containsExactly("pause", "resume").inOrder()
    }

    @Test fun aTurnThatErrors_stillResumes() = runTest {
        stt.script += listOf(SttEvent.Error(SttError.NoSpeech))
        stt.script += listOf(SttEvent.Error(SttError.NoSpeech))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(log).containsExactly("pause", "resume").inOrder()
    }

    @Test fun chainedQuestions_pauseOnce_resumeOnceAtTheEnd() = runTest {
        stt.script += listOf(final("call papa"))
        stt.script += listOf(final("the first one"))
        val engine = scripted(EngineReply("Which one?", listenAgain = true), EngineReply("Calling."))
        val c = controller(engine)
        c.onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).hasSize(2)
        assertThat(log).containsExactly("pause", "resume").inOrder()
    }

    @Test fun aTypedTurn_doesNotTouchTheMicrophone() = runTest {
        val c = controller()
        c.onTyped("hello")
        runCurrent()
        assertThat(log).isEmpty()
    }

    @Test fun aTypedQuestion_thatIsAnsweredByVoice_pausesAndResumesOnce() = runTest {
        stt.script += listOf(final("yes"))
        val engine = scripted(EngineReply("Sure?", listenAgain = true), EngineReply("OK."))
        val c = controller(engine)
        c.onTyped("call papa")
        runCurrent()
        assertThat(log).containsExactly("pause", "resume").inOrder()
    }

    @Test fun presentedBriefing_doesNotPause() = runTest {
        val c = controller()
        c.present("Good morning.", speak = true)
        runCurrent()
        assertThat(log).isEmpty()
    }

    @Test fun whenTheMicrophoneIsNotGranted_nothingIsPaused() = runTest {
        mic = false
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(log).isEmpty()
    }

    @Test fun twoListeningTurnsInARow_eachPauseAndResumeOnce() = runTest {
        stt.script += listOf(final("one"))
        stt.script += listOf(final("two"))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        c.onCoreTap()
        runCurrent()
        assertThat(log).containsExactly("pause", "resume", "pause", "resume").inOrder()
    }

    @Test fun cancelThenAnImmediateNewTurn_stillHoldsTheMicrophoneForTheNewTurn() = runTest {
        val c = controller()
        c.onCoreTap()
        runCurrent()
        c.cancel()
        c.onCoreTap() // before the cancelled turn has finished unwinding
        runCurrent()
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Listening)
        assertThat(log.count { it == "pause" } - log.count { it == "resume" }).isEqualTo(1)
    }

    @Test fun aLoudReply_isSpokenLoud_andAnOrdinaryOneIsNot() = runTest {
        val loudEngine = FakeAssistantEngine().also { it.replies.addAll(listOf(EngineReply("Three new messages.", loud = true), EngineReply("Okay."))) }
        stt.script += listOf(SttEvent.Ready, final("read my notifications"))
        stt.script += listOf(SttEvent.Ready, final("thanks"))
        val c = controller(loudEngine)
        c.onCoreTap()
        runCurrent()
        c.onCoreTap()
        runCurrent()
        assertThat(tts.spoken.map { it.loud }).containsExactly(true, false).inOrder()
    }
}
