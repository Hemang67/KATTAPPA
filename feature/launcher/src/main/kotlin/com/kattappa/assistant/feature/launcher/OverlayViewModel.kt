package com.kattappa.assistant.feature.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.domain.ActionExecutor
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.conversation.ConversationController
import com.kattappa.assistant.domain.conversation.ConversationPhase
import com.kattappa.assistant.domain.conversation.ConversationState
import com.kattappa.assistant.domain.conversation.VoicePrefs
import com.kattappa.assistant.domain.feature.WakeWordPause
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.TextToSpeechEngine
import com.kattappa.assistant.integration.system.SystemStatusReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the overlay shows: the core and the two subtitle lines, nothing else. */
data class OverlayUiState(
    val coreState: CoreState = CoreState.Idle,
    val level: Float = 0f,
    val userLine: String? = null,
    val replyLine: String? = null,
)

/**
 * The listening overlay that appears over any app and over the lock screen after the wake word (or the power
 * button). It has its own conversation (nothing shared with Home, so a stopped Home screen can never listen in
 * the background) and asks to be closed shortly after the conversation ends.
 */
@HiltViewModel
class OverlayViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val statusReader: SystemStatusReader,
    stt: SpeechToTextEngine,
    tts: TextToSpeechEngine,
    engine: AssistantEngine,
    executor: ActionExecutor,
    wakeWord: WakeWordPause,
    private val updates: UpdateCheckRunner,
) : ViewModel() {

    private val conversation = ConversationController(
        stt = stt,
        tts = tts,
        engine = engine,
        executor = executor,
        prefs = {
            val s = settings.settings.first()
            VoicePrefs(s.language, s.voiceIds, s.voiceDepth, s.onlineSpeechConsent)
        },
        micGranted = { statusReader.read().microphoneGranted },
        scope = viewModelScope,
        wakeWord = wakeWord,
        acknowledge = true,
    )

    val state: StateFlow<OverlayUiState> = conversation.state.map(::toUi)
        .stateIn(viewModelScope, SharingStarted.Eagerly, OverlayUiState())

    private val close = Channel<Unit>(Channel.CONFLATED)

    /** Emits when the overlay should go away: the conversation ended, or nothing ever started. */
    val closeRequests: Flow<Unit> = close.receiveAsFlow()

    private val settingsRequests = Channel<Unit>(Channel.CONFLATED)

    /** Emits when the owner asked, by voice, to open KATTAPPA's settings: the screen opens them and goes away. */
    val openSettingsRequests: Flow<Unit> = settingsRequests.receiveAsFlow()

    private val shown = MutableStateFlow(false)
    private var active = false

    /** True once the owner has spoken in this showing; stays true when the words are cleared, so that does not restart the close timer. */
    private var spoke = false

    init {
        // The actions only the app itself can do: without this, KATTAPPA would say it did them and do nothing.
        viewModelScope.launch {
            conversation.actions.collect { action ->
                when (action) {
                    AssistantAction.OpenSettings -> settingsRequests.trySend(Unit)
                    is AssistantAction.SetLanguage -> settings.setLanguage(action.language)
                    AssistantAction.CheckUpdates -> launch { updates.checkNow() }
                    else -> Unit
                }
            }
        }
        viewModelScope.launch {
            // The state flow conflates quick changes, so "the owner spoke" counts as activity even if Listening was never observed.
            combine(shown, conversation.state.map { if (it.userLine != null) spoke = true; it.phase to spoke }.distinctUntilChanged()) { isShown, now -> isShown to now }
                .collectLatest { (isShown, now) ->
                    if (!isShown) return@collectLatest
                    val (phase, spoke) = now
                    if (phase != ConversationPhase.Idle || spoke) active = true
                    if (phase == ConversationPhase.Idle) {
                        // Idle: either the conversation just ended, or it never started. Any new activity cancels this wait.
                        delay(if (active) CLOSE_AFTER_CONVERSATION_MS else CLOSE_IF_NEVER_STARTED_MS)
                        close.trySend(Unit)
                    }
                }
        }
    }

    /** The overlay came on screen (or was asked to listen again): start listening unless it already is. */
    fun onShown() {
        conversation.onEnteredScreen()
        shown.value = true
        if (conversation.state.value.phase == ConversationPhase.Idle) spoke = false
        conversation.listenNow()
    }

    /** The overlay left the screen: stop listening and speaking, release the microphone. */
    fun onHidden() {
        shown.value = false
        conversation.onLeftScreen()
    }

    fun onCoreTap() = conversation.onCoreTap()

    private fun toUi(c: ConversationState) = OverlayUiState(
        coreState = when {
            c.prompt != null -> CoreState.Attention
            c.phase == ConversationPhase.Listening -> CoreState.Listening
            c.phase == ConversationPhase.Understanding -> CoreState.Understanding
            c.phase == ConversationPhase.Speaking -> CoreState.Speaking
            else -> CoreState.Idle
        },
        level = c.level,
        userLine = c.userLine,
        replyLine = c.replyLine,
    )

    private companion object {
        const val CLOSE_AFTER_CONVERSATION_MS = 6_000L
        const val CLOSE_IF_NEVER_STARTED_MS = 5_000L
    }
}
