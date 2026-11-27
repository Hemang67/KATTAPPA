package com.kattappa.assistant.domain

import com.kattappa.assistant.core.common.AppLanguage

/**
 * The simple fallback engine: it understands only "settings" and otherwise repeats what it heard.
 * The real assistant is [com.kattappa.assistant.domain.engine.RuleAssistantEngine]; this stays for
 * previews and tests of the voice pipeline.
 */
class EchoAssistantEngine : AssistantEngine {

    override suspend fun handle(u: Utterance): EngineReply? {
        val text = u.alternatives.firstOrNull { it.isNotBlank() }?.trim() ?: return null
        if (text.lowercase() in SETTINGS_WORDS) return EngineReply("", AssistantAction.OpenSettings)
        val quoted = if (text.length > MAX_ECHO) text.take(MAX_ECHO) + "…" else text
        return EngineReply(Phrases.heard(quoted, u.language))
    }

    override fun describe(action: AssistantAction, result: ActionResult, language: AppLanguage): EngineReply =
        if (action == AssistantAction.OpenSettings) EngineReply(Phrases.openingSettings(language)) else EngineReply("")

    private companion object {
        const val MAX_ECHO = 120
        val SETTINGS_WORDS = setOf("settings", "open settings", "सेटिंग्स", "સેટિંગ્સ")
    }
}
