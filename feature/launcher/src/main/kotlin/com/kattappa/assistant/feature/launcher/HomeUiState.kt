package com.kattappa.assistant.feature.launcher

import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.domain.conversation.ConversationPrompt

data class HomeUiState(
    val coreState: CoreState,
    val headline: String,
    val hint: String,
    val status: String,
    val statusWarning: Boolean,
    val typing: Boolean,
    /** What the owner said or typed (live while listening), capped for display. */
    val userLine: String?,
    /** KATTAPPA's reply. */
    val replyLine: String?,
    /** Live microphone level, 0..1. */
    val level: Float = 0f,
    /** Something the owner must decide or fix; shown with one action button. */
    val prompt: ConversationPrompt? = null,
)

sealed interface HomeEvent {
    data object OpenSettings : HomeEvent
    data object FixHomeRole : HomeEvent
    data object RequestMicPermission : HomeEvent
    data object RequestContactsPermission : HomeEvent
    data object RequestCallPermission : HomeEvent
    data object InstallVoiceData : HomeEvent
    /** The microphone was denied for good: only App info can grant it now. */
    data object OpenAppSettings : HomeEvent
}
