package com.kattappa.assistant.domain.conversation

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.speech.SpeakResult
import com.kattappa.assistant.domain.speech.SpeechRoute
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.speech.SttEvent
import com.kattappa.assistant.domain.speech.TextToSpeechEngine
import com.kattappa.assistant.domain.speech.speechRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ConversationPhase { Idle, Listening, Understanding, Speaking }

/** Something the owner must decide or fix before KATTAPPA can listen or speak. */
sealed interface ConversationPrompt {
    data object MicPermission : ConversationPrompt
    data class Download(val language: AppLanguage) : ConversationPrompt
    data class OnlineConsent(val language: AppLanguage) : ConversationPrompt
    data object RecognizerMissing : ConversationPrompt
    data class VoiceMissing(val language: AppLanguage) : ConversationPrompt
}

data class ConversationState(
    val phase: ConversationPhase = ConversationPhase.Idle,
    val level: Float = 0f,
    val userLine: String? = null,
    val replyLine: String? = null,
    val prompt: ConversationPrompt? = null,
)

/** The owner's current voice choices, read at the start of every turn. */
data class VoicePrefs(
    val language: AppLanguage,
    val voiceIds: Map<AppLanguage, String>,
    val pitch: Float,
    val onlineConsent: Set<AppLanguage>,
)

/**
 * Runs one conversational turn at a time: listen → understand → speak. A new turn always
 * cancels the previous one, so there are never two recognisers or overlapping speech.
 * Errors are said or shown once; nothing retries on its own.
 */
class ConversationController(
    private val stt: SpeechToTextEngine,
    private val tts: TextToSpeechEngine,
    private val engine: AssistantEngine,
    private val prefs: suspend () -> VoicePrefs,
    private val micGranted: () -> Boolean,
    private val scope: CoroutineScope,
) {
    private val mutable = MutableStateFlow(ConversationState())
    val state: StateFlow<ConversationState> = mutable.asStateFlow()

    private val actionChannel = Channel<AssistantAction>(Channel.BUFFERED)
    val actions: Flow<AssistantAction> = actionChannel.receiveAsFlow()

    private var turn: Job? = null

    fun onCoreTap() {
        when (mutable.value.phase) {
            ConversationPhase.Idle -> startTurn { listen() }
            ConversationPhase.Listening -> {
                turn?.cancel()
                toIdle()
            }
            ConversationPhase.Understanding -> Unit
            ConversationPhase.Speaking -> {
                tts.stop()
                startTurn { listen() }
            }
        }
    }

    fun onTyped(text: String) {
        val input = text.trim()
        if (input.isEmpty()) return
        startTurn {
            mutable.update { it.copy(phase = ConversationPhase.Understanding, level = 0f, userLine = cap(input), replyLine = null, prompt = null) }
            val p = prefs()
            respond(input, p.language, p)
        }
    }

    /** Stops listening and speaking (e.g. KATTAPPA left the screen) and releases the microphone. */
    fun cancel() {
        turn?.cancel()
        turn = null
        tts.stop()
        toIdle()
    }

    fun dismissPrompt() = mutable.update { it.copy(prompt = null) }

    private fun startTurn(block: suspend () -> Unit) {
        val previous = turn
        turn = scope.launch {
            previous?.cancel()
            previous?.join()
            block()
        }
    }

    private suspend fun listen() {
        val p = prefs()
        val language = p.language
        mutable.update { it.copy(prompt = null) }
        if (!micGranted()) return show(ConversationPrompt.MicPermission, Phrases.micNeeded(language))
        if (!stt.isAvailable()) return show(ConversationPrompt.RecognizerMissing, Phrases.recognizerMissing(language))

        val route = speechRoute(language, stt.availability(language), stt.hasOnDeviceRecognizer(), language in p.onlineConsent)
        when (route) {
            is SpeechRoute.NeedsDownload -> return show(ConversationPrompt.Download(language), Phrases.downloadNeeded(language))
            is SpeechRoute.NeedsOnlineConsent -> return show(ConversationPrompt.OnlineConsent(language), Phrases.onlineConsentNeeded(language))
            SpeechRoute.Unavailable -> return show(null, Phrases.unavailable(language))
            SpeechRoute.OnDevice, SpeechRoute.Online -> Unit
        }

        mutable.update { it.copy(phase = ConversationPhase.Listening, level = 0f, userLine = null, replyLine = null) }
        var final: SttEvent.Final? = null
        var error: SttError? = null
        stt.listen(language, online = route == SpeechRoute.Online).collect { event ->
            when (event) {
                SttEvent.Ready -> Unit
                is SttEvent.Level -> mutable.update { it.copy(level = event.level) }
                is SttEvent.Partial -> mutable.update { it.copy(userLine = cap(event.text)) }
                is SttEvent.Final -> final = event
                is SttEvent.Error -> error = event.error
            }
        }
        mutable.update { it.copy(level = 0f) }

        val result = final
        val heard = result?.alternatives?.firstOrNull()
        if (result != null && heard != null) {
            mutable.update { it.copy(phase = ConversationPhase.Understanding, userLine = cap(heard)) }
            respond(heard, result.detectedLanguage ?: language, p)
        } else {
            handleError(error ?: SttError.NoMatch, language, p)
        }
    }

    private suspend fun handleError(error: SttError, language: AppLanguage, p: VoicePrefs) = when (error) {
        SttError.NoSpeech -> say(Phrases.didNotHear(language), language, p)
        SttError.NoMatch, SttError.Other -> say(Phrases.didNotCatch(language), language, p)
        SttError.Network -> say(Phrases.network(language), language, p)
        SttError.Busy -> say(Phrases.busy(language), language, p)
        SttError.MicPermission -> show(ConversationPrompt.MicPermission, Phrases.micNeeded(language))
        SttError.LanguageUnavailable -> show(ConversationPrompt.Download(language), Phrases.downloadNeeded(language))
        SttError.LanguageNotSupported -> show(ConversationPrompt.OnlineConsent(language), Phrases.onlineConsentNeeded(language))
        SttError.ServiceMissing -> show(ConversationPrompt.RecognizerMissing, Phrases.recognizerMissing(language))
    }

    private suspend fun respond(text: String, language: AppLanguage, p: VoicePrefs) {
        val reply = engine.handle(text, language) ?: return toIdle()
        if (reply.action != AssistantAction.None) actionChannel.send(reply.action)
        say(reply.text, language, p)
    }

    /** Shows [text] and speaks it; a missing voice becomes a prompt, the text stays on screen. */
    private suspend fun say(text: String, language: AppLanguage, p: VoicePrefs) {
        mutable.update { it.copy(phase = ConversationPhase.Speaking, replyLine = text) }
        val result = tts.speak(text, language, p.voiceIds[language], p.pitch)
        mutable.update {
            it.copy(
                phase = ConversationPhase.Idle,
                level = 0f,
                prompt = if (result == SpeakResult.NoVoice) ConversationPrompt.VoiceMissing(language) else it.prompt,
            )
        }
    }

    /** Shows [text] without speaking (the problem may be the microphone or the voice itself). */
    private fun show(prompt: ConversationPrompt?, text: String) {
        mutable.update { it.copy(phase = ConversationPhase.Idle, level = 0f, prompt = prompt, replyLine = text) }
    }

    private fun toIdle() = mutable.update { it.copy(phase = ConversationPhase.Idle, level = 0f) }

    private fun cap(s: String) = if (s.length > MAX_LINE) s.take(MAX_LINE) + "…" else s

    private companion object {
        const val MAX_LINE = 120
    }
}
