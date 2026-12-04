package com.kattappa.assistant.domain.conversation

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.ActionExecutor
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.Utterance
import com.kattappa.assistant.domain.feature.WakeWordPause
import com.kattappa.assistant.domain.speech.SpeakResult
import com.kattappa.assistant.domain.speech.SpeechRoute
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.speech.SttEvent
import com.kattappa.assistant.domain.speech.TextToSpeechEngine
import com.kattappa.assistant.domain.speech.speechRoute
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    data object ContactsPermission : ConversationPrompt
    data object CallPermission : ConversationPrompt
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
    private val executor: ActionExecutor,
    private val prefs: suspend () -> VoicePrefs,
    private val micGranted: () -> Boolean,
    private val scope: CoroutineScope,
    /** Hands the microphone over while a turn listens (and speaks), and back when the turn ends. */
    private val wakeWord: WakeWordPause = WakeWordPause.None,
    /** Say and show "Yes boss, I'm listening." before the microphone opens for a new turn. */
    private val acknowledge: Boolean = false,
) {
    private val mutable = MutableStateFlow(ConversationState())
    val state: StateFlow<ConversationState> = mutable.asStateFlow()

    private val actionChannel = Channel<AssistantAction>(Channel.BUFFERED)
    val actions: Flow<AssistantAction> = actionChannel.receiveAsFlow()

    private var turn: Job? = null

    /** Waits to clear the words once a command is finished. */
    private var clearJob: Job? = null

    /** False while another app (perhaps one KATTAPPA just opened) has the screen: the microphone must stay closed. */
    @Volatile private var onScreen = true

    /** True while the outcome of an executed action is being said; that sentence is allowed to finish in the background. */
    @Volatile private var finishingAction = false

    /** True while the "I'm listening" sentence is being said, before the recogniser opens. */
    @Volatile private var greeting = false

    /** True while this controller has the wake word paused; touched only by the running turn. */
    private var micHeld = false

    fun onCoreTap() {
        when (mutable.value.phase) {
            ConversationPhase.Idle -> startTurn { chained { listen(greet = true) } }
            ConversationPhase.Listening -> {
                turn?.cancel()
                toIdle()
            }
            ConversationPhase.Understanding -> Unit
            ConversationPhase.Speaking -> {
                if (greeting) {
                    cancel() // tapped again before it even started listening: the owner changed their mind
                } else {
                    tts.stop()
                    startTurn { chained { listen(greet = true) } }
                }
            }
        }
    }

    /** The wake word or the power button asked to listen: like a tap, but never stops a turn that is starting or listening. */
    fun listenNow() {
        if (greeting || mutable.value.phase == ConversationPhase.Listening) return
        onCoreTap()
    }

    /**
     * Shows [text] as KATTAPPA's reply without the owner having asked (the morning briefing). It is spoken only
     * when [speak] is true, so a silent phone just shows it. Never opens the microphone.
     */
    fun present(text: String, speak: Boolean) {
        if (text.isBlank()) return
        startTurn {
            val p = prefs()
            if (speak) {
                say(text, p.language, p)
            } else {
                mutable.update { it.copy(phase = ConversationPhase.Idle, level = 0f, userLine = null, replyLine = text, prompt = null) }
            }
        }
    }

    fun onTyped(text: String) {
        val input = text.trim()
        if (input.isEmpty()) return
        startTurn {
            mutable.update { it.copy(phase = ConversationPhase.Understanding, level = 0f, userLine = cap(input), replyLine = null, prompt = null) }
            val p = prefs()
            if (respond(listOf(input), p.language, p)) chained { listen() }
        }
    }

    /** Stops listening and speaking (e.g. KATTAPPA left the screen) and releases the microphone. */
    fun cancel() {
        // The cancelled turn stays referenced so the next turn waits for it to unwind (and give the microphone back).
        turn?.cancel()
        tts.stop()
        toIdle()
    }

    fun dismissPrompt() = mutable.update { it.copy(prompt = null) }

    /**
     * KATTAPPA lost the screen. Listening stops at once and so does an ordinary reply, but the outcome of
     * an action ("Opening WhatsApp") is finished, because the action itself is what moved us to the
     * background. Nothing is listened for until [onEnteredScreen].
     */
    fun onLeftScreen() {
        onScreen = false
        val phase = mutable.value.phase
        if (phase == ConversationPhase.Listening || (phase == ConversationPhase.Speaking && !finishingAction)) cancel()
    }

    fun onEnteredScreen() {
        onScreen = true
    }

    private fun startTurn(block: suspend () -> Unit) {
        val previous = turn
        clearJob?.cancel() // the words of the last turn are about to be replaced
        turn = scope.launch {
            previous?.cancel()
            previous?.join()
            val me = coroutineContext[Job]
            try {
                block()
            } finally {
                // However the turn ends (done, cancelled, failed) the microphone goes back exactly once.
                releaseMic()
                if (turn === me) scheduleClear()
            }
        }
    }

    /**
     * Runs [first] and, while KATTAPPA has just asked a question and finished speaking it, listens for
     * the answer. A cap stops any chain of questions, so the microphone never opens forever.
     */
    private suspend fun chained(first: suspend () -> Boolean) {
        var again = first()
        var chain = 1
        while (again && onScreen && chain < MAX_CHAIN) {
            chain++
            again = listen()
        }
        if (again) toIdle()
    }

    /** Listens once; true when KATTAPPA asked a question and the answer should be listened for. */
    private suspend fun listen(greet: Boolean = false): Boolean {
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

        holdMic()
        val hello = if (greet && acknowledge) Phrases.listening(language) else null
        if (hello != null) sayHello(hello, language, p)
        // The greeting stays on screen until the owner's own words arrive.
        mutable.update { it.copy(phase = ConversationPhase.Listening, level = 0f, userLine = null, replyLine = hello) }
        var final: SttEvent.Final? = null
        var error: SttError? = null
        var attempt = 0
        while (true) {
            final = null
            error = null
            stt.listen(language, online = route == SpeechRoute.Online).collect { event ->
                when (event) {
                    SttEvent.Ready -> Unit
                    is SttEvent.Level -> mutable.update { it.copy(level = event.level) }
                    is SttEvent.Partial -> mutable.update { it.copy(userLine = cap(event.text), replyLine = null) }
                    is SttEvent.Final -> final = event
                    is SttEvent.Error -> error = event.error
                }
            }
            mutable.update { it.copy(level = 0f) }
            // Nothing heard or understood: listen once more without a word, so the owner does not have to start over.
            if (final == null && error in RETRYABLE && ++attempt <= QUIET_RETRIES) {
                mutable.update { it.copy(userLine = null) }
                continue
            }
            break
        }

        val result = final
        val heard = result?.alternatives?.firstOrNull()
        if (result != null && heard != null) {
            mutable.update { it.copy(phase = ConversationPhase.Understanding, userLine = cap(heard), replyLine = null) }
            return respond(result.alternatives, result.detectedLanguage ?: language, p)
        }
        handleError(error ?: SttError.NoMatch, language, p)
        return false
    }

    /** Says the greeting to the end before the recogniser opens, so KATTAPPA never hears itself. */
    private suspend fun sayHello(text: String, language: AppLanguage, p: VoicePrefs) {
        finishingAction = false
        mutable.update { it.copy(phase = ConversationPhase.Speaking, userLine = null, replyLine = text) }
        greeting = true
        try {
            tts.speak(text, language, p.voiceIds[language], p.pitch, loud = false)
        } finally {
            greeting = false
        }
    }

    private suspend fun handleError(error: SttError, language: AppLanguage, p: VoicePrefs) {
        when (error) {
            SttError.NoSpeech -> say(Phrases.didNotHear(language), language, p)
            SttError.NoMatch, SttError.Other -> say(Phrases.didNotCatch(language), language, p)
            SttError.Network -> say(Phrases.network(language), language, p)
            SttError.Busy -> say(Phrases.busy(language), language, p)
            SttError.MicPermission -> show(ConversationPrompt.MicPermission, Phrases.micNeeded(language))
            SttError.LanguageUnavailable -> show(ConversationPrompt.Download(language), Phrases.downloadNeeded(language))
            SttError.LanguageNotSupported -> show(ConversationPrompt.OnlineConsent(language), Phrases.onlineConsentNeeded(language))
            SttError.ServiceMissing -> show(ConversationPrompt.RecognizerMissing, Phrases.recognizerMissing(language))
        }
    }

    /**
     * Understands what was said, does what the engine decided (through the [executor], or by telling the
     * app for things only the app can do), then says what really happened. Returns true when a question
     * was asked and its answer should be listened for.
     */
    private suspend fun respond(alternatives: List<String>, language: AppLanguage, p: VoicePrefs): Boolean {
        finishingAction = false
        val reply = engine.handle(Utterance(alternatives, language))
        if (reply == null) {
            toIdle()
            return false
        }
        var text = reply.text
        var listenAgain = reply.listenAgain
        val loud = reply.loud
        var prompt = reply.prompt
        var spokenIn = language
        val action = reply.action
        if (action != AssistantAction.None) {
            finishingAction = true
            val result = if (action.handledByApp()) {
                actionChannel.send(action)
                ActionResult.Done
            } else {
                executor.execute(action)
            }
            val outcome = engine.describe(action, result, language)
            text = listOf(text, outcome.text).filter { it.isNotBlank() }.joinToString(" ")
            listenAgain = listenAgain || outcome.listenAgain
            prompt = outcome.prompt ?: prompt
            if (action is AssistantAction.SetLanguage) spokenIn = action.language
        }
        return say(text, spokenIn, p, prompt, listenAgain, loud)
    }

    /** Things only the app itself can do: it opens its own screens and owns the language and updater. */
    private fun AssistantAction.handledByApp() =
        this == AssistantAction.OpenSettings || this == AssistantAction.CheckUpdates || this is AssistantAction.SetLanguage

    /**
     * Shows [text] and speaks it; a missing voice becomes a prompt, the text stays on screen.
     * Returns true only if [listenAgain] was asked for and the speech finished (an interrupted one means
     * the owner tapped, which already starts a new turn).
     */
    private suspend fun say(
        text: String,
        language: AppLanguage,
        p: VoicePrefs,
        prompt: ConversationPrompt? = null,
        listenAgain: Boolean = false,
        loud: Boolean = false,
    ): Boolean {
        if (text.isBlank() || (!onScreen && !finishingAction)) {
            mutable.update { it.copy(phase = ConversationPhase.Idle, level = 0f, prompt = prompt ?: it.prompt) }
            return false
        }
        mutable.update { it.copy(phase = ConversationPhase.Speaking, replyLine = text, prompt = prompt ?: it.prompt) }
        val result = tts.speak(text, language, p.voiceIds[language], p.pitch, loud)
        mutable.update {
            it.copy(
                phase = ConversationPhase.Idle,
                level = 0f,
                prompt = if (result == SpeakResult.NoVoice) ConversationPrompt.VoiceMissing(language) else it.prompt,
            )
        }
        finishingAction = false
        return listenAgain && prompt == null && onScreen && result == SpeakResult.Done
    }

    /** Takes the microphone from the wake word, once per turn, before the recogniser opens. */
    private suspend fun holdMic() {
        if (micHeld) return
        micHeld = true // set first: a cancel during pause() must still give it back
        wakeWord.pause()
    }

    private fun releaseMic() {
        if (!micHeld) return
        micHeld = false
        wakeWord.resume()
    }

    /** Shows [text] without speaking (the problem may be the microphone or the voice itself). */
    private fun show(prompt: ConversationPrompt?, text: String): Boolean {
        mutable.update { it.copy(phase = ConversationPhase.Idle, level = 0f, prompt = prompt, replyLine = text) }
        return false
    }

    /**
     * Once a command is finished the words go away, after long enough to read them (longer for a long reply). Words
     * that go with a question to the owner (a permission to allow, data to download) stay until it is dealt with.
     */
    private fun scheduleClear() {
        clearJob?.cancel()
        val now = mutable.value
        if (now.userLine == null && now.replyLine == null) return
        val characters = (now.userLine?.length ?: 0) + (now.replyLine?.length ?: 0)
        val wait = (CLEAR_BASE_MILLIS + characters * CLEAR_PER_CHARACTER_MILLIS).coerceAtMost(CLEAR_MAX_MILLIS)
        clearJob = scope.launch {
            delay(wait)
            mutable.update {
                if (it.phase == ConversationPhase.Idle && it.prompt == null) it.copy(userLine = null, replyLine = null) else it
            }
        }
    }

    private fun toIdle() = mutable.update { it.copy(phase = ConversationPhase.Idle, level = 0f) }

    private fun cap(s: String) = if (s.length > MAX_LINE) s.take(MAX_LINE) + "…" else s

    companion object {
        private const val MAX_LINE = 120
        private const val MAX_CHAIN = 4

        /** How many extra quiet listens follow a turn in which nothing was heard or understood. */
        const val QUIET_RETRIES = 1

        /** How long the words stay after a command, plus a little for every character (a briefing takes longer to read). */
        const val CLEAR_BASE_MILLIS = 3_000L
        private const val CLEAR_PER_CHARACTER_MILLIS = 45L
        private const val CLEAR_MAX_MILLIS = 25_000L
        private val RETRYABLE = setOf(SttError.NoSpeech, SttError.NoMatch)
    }
}
