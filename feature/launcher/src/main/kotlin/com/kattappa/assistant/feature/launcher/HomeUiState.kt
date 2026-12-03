package com.kattappa.assistant.feature.launcher

import com.kattappa.assistant.core.designsystem.motion.CoreState

/**
 * Everything Home draws. The only text is what the owner said ([userLine]) and what KATTAPPA answered ([replyLine]);
 * there is never a hint or a label. The core's colour and motion say what is going on. [attention] means something
 * needs fixing (the microphone, the Home role, speech data); Settings lists exactly what.
 */
data class HomeUiState(
    val coreState: CoreState,
    val typing: Boolean = false,
    /** Live microphone level, 0..1. */
    val level: Float = 0f,
    val attention: Boolean = false,
    val userLine: String? = null,
    val replyLine: String? = null,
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
