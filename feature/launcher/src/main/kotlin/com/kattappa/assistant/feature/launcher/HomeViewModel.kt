package com.kattappa.assistant.feature.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kattappa.assistant.core.common.HomeTheme
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.domain.ActionExecutor
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.conversation.ConversationController
import com.kattappa.assistant.domain.conversation.ConversationPhase
import com.kattappa.assistant.domain.conversation.ConversationPrompt
import com.kattappa.assistant.domain.conversation.ConversationState
import com.kattappa.assistant.domain.conversation.VoicePrefs
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.BriefingBuilder
import com.kattappa.assistant.domain.feature.FeatureResync
import com.kattappa.assistant.domain.feature.FeatureServices
import com.kattappa.assistant.domain.feature.SpeakGuard
import com.kattappa.assistant.domain.feature.TimeSource
import com.kattappa.assistant.domain.feature.briefingDue
import com.kattappa.assistant.domain.feature.WakeWordPause
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.TextToSpeechEngine
import com.kattappa.assistant.integration.system.Haptics
import com.kattappa.assistant.integration.system.SystemStatus
import com.kattappa.assistant.integration.system.SystemStatusReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val statusReader: SystemStatusReader,
    private val stt: SpeechToTextEngine,
    tts: TextToSpeechEngine,
    engine: AssistantEngine,
    executor: ActionExecutor,
    private val capabilities: Capabilities,
    private val updates: UpdateCheckRunner,
    private val features: FeatureServices,
    private val speakGuard: SpeakGuard,
    private val time: TimeSource,
    private val launchRequests: HomeLaunchRequests,
    private val resync: FeatureResync,
    private val startup: StartupInitializer,
    wakeWord: WakeWordPause,
    private val haptics: Haptics,
    private val phone: com.kattappa.assistant.integration.phone.PhoneControl,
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
    )

    private val status = MutableStateFlow(statusReader.read())
    private val typing = MutableStateFlow(false)

    /** What can wake KATTAPPA right now: the wake word and the power button follow their real gate state. */
    private val liveCapabilities = MutableStateFlow(capabilities)

    private val theme = settings.settings.map { it.homeTheme }.distinctUntilChanged()

    val state: StateFlow<HomeUiState> = combine(conversation.state, status, typing, liveCapabilities, theme, ::toUiState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, toUiState(ConversationState(), status.value, false, capabilities, HomeTheme.ReactorCore))

    private val eventChannel = Channel<HomeEvent>(Channel.BUFFERED)
    val events: Flow<HomeEvent> = eventChannel.receiveAsFlow()

    /** Index into [splashSteps] while start-up runs; null once it is done (or was done before). */
    private val splash = MutableStateFlow(if (startup.alreadyDone) null else 0)
    val splashStep: StateFlow<Int?> = splash.asStateFlow()
    val splashSteps: List<String> get() = startup.steps

    init {
        if (!startup.alreadyDone) {
            viewModelScope.launch {
                withTimeoutOrNull(SPLASH_CEILING_MS) { startup.run { step -> splash.value = step } }
                splash.value = null
            }
        }
        viewModelScope.launch { settings.settings.collect { refreshCapabilities() } }
        // Home has no buttons: a missing permission opens Android's own dialog straight away.
        viewModelScope.launch {
            conversation.state.map { it.prompt }.distinctUntilChanged().collect { prompt ->
                when (prompt) {
                    ConversationPrompt.MicPermission -> eventChannel.send(HomeEvent.RequestMicPermission)
                    ConversationPrompt.ContactsPermission -> eventChannel.send(HomeEvent.RequestContactsPermission)
                    ConversationPrompt.CallPermission -> eventChannel.send(HomeEvent.RequestCallPermission)
                    else -> Unit
                }
            }
        }
        // Wordless feedback: a tick when listening or speaking starts, a double tick when something needs attention.
        viewModelScope.launch {
            state.map { it.coreState }.distinctUntilChanged().drop(1).collect { core ->
                when (core) {
                    CoreState.Listening, CoreState.Speaking -> haptics.tick()
                    CoreState.Attention -> haptics.double()
                    else -> Unit
                }
            }
        }
        viewModelScope.launch {
            launchRequests.requests.collect { request ->
                when (request) {
                    HomeRequest.Briefing -> presentBriefingIfEnabled()
                    HomeRequest.Listen -> onAssistLaunched()
                }
            }
        }
        viewModelScope.launch {
            conversation.actions.collect { action ->
                when (action) {
                    AssistantAction.OpenSettings -> eventChannel.send(HomeEvent.OpenSettings)
                    is AssistantAction.SetLanguage -> settings.setLanguage(action.language)
                    AssistantAction.CheckUpdates -> launch { updates.checkNow() }
                    else -> Unit
                }
            }
        }
    }

    /** False while another screen (Settings, Licences...) covers Home; touched from the main thread and the collector. */
    @Volatile private var homeOnScreen = true

    fun onResume() {
        homeOnScreen = true
        conversation.onEnteredScreen()
        status.value = statusReader.read()
        viewModelScope.launch {
            refreshCapabilities()
            resync.resync(visible = true)
            autoPresentBriefing()
        }
    }

    private suspend fun refreshCapabilities() {
        liveCapabilities.value = capabilities.copy(
            wakeWord = features.gate.isEnabled(AssistantFeature.WakeWord),
            powerButton = features.gate.isEnabled(AssistantFeature.PowerButton),
        )
    }

    /**
     * The wake word was heard while Home is showing. Checked again here (not only where the detection is routed)
     * because the request can come from anywhere: with both the wake word and the power button off, nothing
     * happens. A detection that races with a tap must not cancel the listening that tap started.
     */
    private suspend fun onAssistLaunched() {
        // Settings (or another screen) is open on top of Home: listening here would run with nothing to show.
        if (!homeOnScreen) return
        if (!features.gate.isEnabled(AssistantFeature.PowerButton) && !features.gate.isEnabled(AssistantFeature.WakeWord)) return
        if (conversation.state.value.phase == ConversationPhase.Listening) return
        conversation.onCoreTap()
    }

    private val briefingLock = Mutex()

    /** The owner tapped the briefing notification (or asked): present it, if the briefing is still enabled. */
    private suspend fun presentBriefingIfEnabled() = briefingLock.withLock {
        if (features.gate.isEnabled(AssistantFeature.Briefing)) presentBriefing()
    }

    /** Auto-speak: the first time Home shows after the briefing time each day, and only if the owner turned it on. */
    private suspend fun autoPresentBriefing() = briefingLock.withLock {
        val s = settings.settings.first()
        if (!s.briefingSpeak || !features.gate.isEnabled(AssistantFeature.Briefing)) return@withLock
        if (!briefingDue(time.now(), s.briefingMinutes, s.lastBriefingDay)) return@withLock
        presentBriefing()
    }

    /**
     * Builds the briefing from the enabled sources and shows it. It is spoken only when the owner turned "Speak it
     * aloud" on AND the ringer is normal AND no call is active; otherwise the text is just shown. If a
     * conversation is already under way (listening, understanding or speaking) it is never interrupted: the
     * briefing stays due and is presented the next time Home comes back.
     */
    private suspend fun presentBriefing() {
        val s = settings.settings.first()
        val now = time.now()
        val text = BriefingBuilder(features, { now.toLocalDateTime() }, now.zone).build(s.language)
        // Building can take a while (the weather is fetched): look again at what the owner is doing right now.
        if (conversation.state.value.phase != ConversationPhase.Idle) return
        settings.setLastBriefingDay(now.toLocalDate().toString())
        conversation.present(text, speak = s.briefingSpeak && speakGuard.ringerNormal() && !speakGuard.inCall())
    }

    /** KATTAPPA left the screen: release the microphone; an action's spoken outcome may finish. */
    fun onPause() {
        homeOnScreen = false
        conversation.onLeftScreen()
    }

    fun onCoreTap() = conversation.onCoreTap()

    /**
     * The owner's way to start (or stop) listening by hand. When voice input is not available the same gesture opens
     * the typing bar instead.
     */
    fun onOwnerListen() {
        if (liveCapabilities.value.voiceInput) {
            conversation.onCoreTap()
        } else {
            conversation.cancel()
            typing.value = true
        }
    }

    /**
     * Two quick taps on Home lock the phone, but only while "Phone lock" is on and its accessibility service is running
     * (the gate checks both, every time). Listening stops first so the microphone is never left open behind a locked screen.
     */
    fun onDoubleTapLock() {
        viewModelScope.launch {
            if (!features.gate.isEnabled(AssistantFeature.PhoneLock)) return@launch
            conversation.cancel()
            phone.lockScreen()
        }
    }

    fun onTypingDismiss() {
        typing.value = false
    }

    fun onTypedSubmit(text: String) {
        if (text.isBlank()) return
        typing.value = false
        conversation.onTyped(text)
    }

    /** [canAskAgain] is false once Android stops showing the permission dialog (denied for good). */
    fun onMicPermissionResult(granted: Boolean, canAskAgain: Boolean) {
        onResume()
        when {
            granted -> {
                conversation.dismissPrompt()
                conversation.onCoreTap()
            }
            !canAskAgain -> eventChannel.trySend(HomeEvent.OpenAppSettings)
        }
    }

    /** After the contacts dialog. Granted: listen, so the owner can simply repeat the request. */
    fun onContactsPermissionResult(granted: Boolean) {
        conversation.dismissPrompt()
        if (granted) conversation.onCoreTap()
    }

    /** After the calling dialog. Granted: listen for the "yes" that the engine is still waiting for. */
    fun onCallPermissionResult(granted: Boolean) {
        conversation.dismissPrompt()
        if (granted) conversation.onCoreTap()
    }

    private fun toUiState(c: ConversationState, s: SystemStatus, isTyping: Boolean, capabilities: Capabilities, theme: HomeTheme): HomeUiState {
        val needsFixing = statusLine(s).warning || c.prompt != null
        return HomeUiState(
            coreState = when {
                c.prompt != null -> CoreState.Attention
                c.phase == ConversationPhase.Listening -> CoreState.Listening
                c.phase == ConversationPhase.Understanding -> CoreState.Understanding
                c.phase == ConversationPhase.Speaking -> CoreState.Speaking
                needsFixing -> CoreState.Attention
                else -> CoreState.Idle
            },
            theme = theme,
            typing = isTyping,
            level = c.level,
            attention = needsFixing,
        )
    }

    private companion object {
        const val SPLASH_CEILING_MS = 1500L
    }
}
