package com.kattappa.assistant.domain

import com.kattappa.assistant.core.common.AppLanguage

/** Something the UI must do as a result of a turn. Later phases add calls, messages, etc. */
sealed interface AssistantAction {
    data object None : AssistantAction
    data object OpenSettings : AssistantAction
}

/** What KATTAPPA says back, plus the action (if any) the UI performs. */
data class AssistantReply(val text: String, val action: AssistantAction = AssistantAction.None)

/** Turns one typed or spoken input into a reply. Returns null for blank input. */
interface AssistantEngine {
    suspend fun handle(input: String, language: AppLanguage): AssistantReply?
}
