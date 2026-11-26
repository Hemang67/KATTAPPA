package com.kattappa.assistant.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.TextToSpeechEngine
import com.kattappa.assistant.integration.system.SystemStatusReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val statusReader: SystemStatusReader,
    private val stt: SpeechToTextEngine,
    private val tts: TextToSpeechEngine,
) : ViewModel() {

    private val step = MutableStateFlow(OnboardingStep.Language)
    private val status = MutableStateFlow(statusReader.read())
    private val speech = MutableStateFlow(SpeechAvailability.Unknown)
    private val finishedFlag = MutableStateFlow(false)

    /** True once completion is saved; the screen then leaves setup. */
    val finished: StateFlow<Boolean> = finishedFlag.asStateFlow()

    val state: StateFlow<OnboardingUiState> =
        combine(step, status, settings.settings, speech) { st, sys, s, availability -> toUiState(st, sys, s, availability) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, toUiState(OnboardingStep.Language, status.value, AssistantSettings(), speech.value))

    init {
        // Speech availability belongs to the chosen language; re-check when it changes.
        viewModelScope.launch {
            settings.settings.map { it.language }.distinctUntilChanged().collect { speech.value = stt.availability(it) }
        }
    }

    /** Permissions, roles and downloads happen in system screens; read them again on return. */
    fun onResume() {
        status.value = statusReader.read()
        viewModelScope.launch { speech.value = stt.availability(settings.settings.first().language) }
    }

    fun next() {
        val entries = OnboardingStep.entries
        step.value = entries[(step.value.ordinal + 1).coerceAtMost(entries.lastIndex)]
    }

    fun skip() = next()

    fun back() {
        step.value = OnboardingStep.entries[(step.value.ordinal - 1).coerceAtLeast(0)]
    }

    fun setLanguage(l: AppLanguage) {
        viewModelScope.launch { settings.setLanguage(l) }
    }

    fun downloadSpeech() {
        viewModelScope.launch {
            stt.requestOfflineDownload(settings.settings.first().language)
            onResume()
        }
    }

    fun allowOnlineSpeech() {
        viewModelScope.launch { settings.setOnlineSpeechConsent(settings.settings.first().language, allowed = true) }
    }

    fun previewVoice() {
        viewModelScope.launch {
            val s = settings.settings.first()
            tts.stop()
            tts.speak(Phrases.sample(s.language), s.language, s.voiceIds[s.language], s.voiceDepth)
        }
    }

    fun finish() {
        viewModelScope.launch {
            settings.setOnboardingCompleted(true)
            finishedFlag.value = true
        }
    }

    private fun toUiState(st: OnboardingStep, sys: com.kattappa.assistant.integration.system.SystemStatus, s: AssistantSettings, availability: SpeechAvailability): OnboardingUiState {
        val consent = s.language in s.onlineSpeechConsent
        return OnboardingUiState(
            step = st,
            satisfied = isSatisfied(st, sys, availability, consent),
            language = s.language,
            summary = summaryOf(sys, s.language, availability),
            speechAvailability = availability,
            onlineConsent = consent,
        )
    }
}
