package com.kattappa.assistant.feature.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.integration.system.SystemStatusReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val statusReader: SystemStatusReader,
    private val engine: AssistantEngine,
    private val capabilities: Capabilities,
    private val startup: StartupInitializer,
) : ViewModel() {

    private val mutable = MutableStateFlow(initialState())
    val state: StateFlow<HomeUiState> = mutable.asStateFlow()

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
    }

    fun onResume() {
        val (status, warning) = statusLine(statusReader.read())
        mutable.update { it.copy(status = status, statusWarning = warning) }
    }

    fun onCoreTap() {
        if (!capabilities.voiceInput) {
            mutable.update { it.copy(replyLine = "Voice input arrives in phase 2. Long-press the core to type.") }
        }
    }

    fun onCoreLongPress() {
        mutable.update { it.copy(typing = true) }
    }

    fun onTypingDismiss() {
        mutable.update { it.copy(typing = false) }
    }

    fun onStatusTap() {
        if (mutable.value.statusWarning) eventChannel.trySend(HomeEvent.FixHomeRole)
    }

    fun onTypedSubmit(text: String) {
        val input = text.trim()
        if (input.isEmpty()) return
        mutable.update {
            it.copy(typing = false, userLine = capForDisplay(input), replyLine = null, coreState = CoreState.Understanding)
        }
        viewModelScope.launch {
            val language = settings.settings.first().language
            val reply = engine.handle(input, language)
            mutable.update { it.copy(coreState = CoreState.Idle, replyLine = reply?.text) }
            if (reply?.action == AssistantAction.OpenSettings) eventChannel.send(HomeEvent.OpenSettings)
        }
    }

    private fun initialState(): HomeUiState {
        val (status, warning) = statusLine(statusReader.read())
        return HomeUiState(
            coreState = CoreState.Idle,
            headline = homeHeadline(capabilities),
            hint = homeHint(capabilities),
            status = status,
            statusWarning = warning,
            typing = false,
            userLine = null,
            replyLine = null,
        )
    }

    private fun capForDisplay(s: String) = if (s.length > MAX_LINE) s.take(MAX_LINE) + "…" else s

    private companion object {
        const val MAX_LINE = 120
        const val SPLASH_CEILING_MS = 1500L
    }
}
