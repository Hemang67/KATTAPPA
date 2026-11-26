package com.kattappa.assistant.feature.launcher

import com.kattappa.assistant.core.designsystem.motion.CoreState

data class HomeUiState(
    val coreState: CoreState,
    val headline: String,
    val hint: String,
    val status: String,
    val statusWarning: Boolean,
    val typing: Boolean,
    /** What the owner said or typed, capped for display. */
    val userLine: String?,
    /** KATTAPPA's reply. */
    val replyLine: String?,
)

sealed interface HomeEvent {
    data object OpenSettings : HomeEvent
    data object FixHomeRole : HomeEvent
}
