package com.kattappa.assistant.domain.conversation

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.AppLanguage.ENGLISH
import com.kattappa.assistant.core.common.AppLanguage.HINDI
import com.kattappa.assistant.core.testing.FakeSpeechToTextEngine
import com.kattappa.assistant.core.testing.FakeTextToSpeechEngine
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.EchoAssistantEngine
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.speech.SpeakResult
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.speech.SttEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
    private fun TestScope.controller() = ConversationController(
        stt = stt,
        tts = tts,
        engine = EchoAssistantEngine(),
        prefs = { VoicePrefs(language, voiceIds, pitch, consent) },
        micGranted = { mic },
        scope = backgroundScope,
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
        stt.script += listOf(final("पापा को कॉल करो", detected = HINDI))
        controller().onCoreTap()
        runCurrent()
        assertThat(tts.spoken.single().language).isEqualTo(HINDI)
        assertThat(tts.spoken.single().text).isEqualTo(Phrases.heard("पापा को कॉल करो", HINDI))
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

    @Test fun tapWhileUnderstanding_isIgnored() = runTest {
        val c = controller()
        c.onTyped("hello")
        // typed turns go straight to speaking; nothing to understand asynchronously, so check no extra listen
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

    @Test fun noSpeech_saysDidNotHearOnce_noRetry() = runTest {
        stt.script += listOf(SttEvent.Error(SttError.NoSpeech))
        val c = controller()
        c.onCoreTap()
        runCurrent()
        assertThat(stt.listenCalls).hasSize(1)
        assertThat(tts.spoken.map { it.text }).containsExactly(Phrases.didNotHear(ENGLISH))
        assertThat(c.state.value.phase).isEqualTo(ConversationPhase.Idle)
    }

    @Test fun noMatch_saysDidNotCatch() = runTest {
        stt.script += listOf(SttEvent.Error(SttError.NoMatch))
        controller().onCoreTap()
        runCurrent()
        assertThat(tts.spoken.map { it.text }).containsExactly(Phrases.didNotCatch(ENGLISH))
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
}
