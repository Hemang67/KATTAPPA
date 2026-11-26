package com.kattappa.assistant.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.integration.system.SystemStatusReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val statusReader: SystemStatusReader,
) : ViewModel() {

    private val step = MutableStateFlow(OnboardingStep.Language)
    private val status = MutableStateFlow(statusReader.read())
    private val finishedFlag = MutableStateFlow(false)

    /** True once completion is saved; the screen then leaves setup. */
    val finished: StateFlow<Boolean> = finishedFlag.asStateFlow()

    val state: StateFlow<OnboardingUiState> =
        combine(step, status, settings.settings) { st, sys, s ->
            OnboardingUiState(st, isSatisfied(st, sys), s.language, summaryOf(sys))
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            OnboardingUiState(OnboardingStep.Language, false, AppLanguage.ENGLISH, summaryOf(status.value)),
        )

    /** Permissions and roles are granted in system screens; read them again on return. */
    fun onResume() {
        status.value = statusReader.read()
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

    fun finish() {
        viewModelScope.launch {
            settings.setOnboardingCompleted(true)
            finishedFlag.value = true
        }
    }
}
