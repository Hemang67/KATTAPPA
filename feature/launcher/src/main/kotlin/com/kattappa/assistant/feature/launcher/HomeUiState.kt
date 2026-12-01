package com.kattappa.assistant.feature.launcher

import com.kattappa.assistant.core.common.HomeTheme
import com.kattappa.assistant.core.designsystem.motion.CoreState

/**
 * Everything Home draws. There is deliberately no text in it: Home shows the chosen theme, and the core's colour and
 * motion say what is going on. [attention] means something needs fixing (the microphone, the Home role, speech data);
 * Settings lists exactly what.
 */
data class HomeUiState(
    val coreState: CoreState,
    val theme: HomeTheme = HomeTheme.ReactorCore,
    val typing: Boolean = false,
    /** Live microphone level, 0..1. */
    val level: Float = 0f,
    val attention: Boolean = false,
)

sealed interface HomeEvent {
    data object OpenSettings : HomeEvent
    data object RequestMicPermission : HomeEvent
    data object RequestContactsPermission : HomeEvent
    data object RequestCallPermission : HomeEvent
    data object InstallVoiceData : HomeEvent
    /** The microphone was denied for good: only App info can grant it now. */
    data object OpenAppSettings : HomeEvent
}
