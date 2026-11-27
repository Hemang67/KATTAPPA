package com.kattappa.assistant.domain

import com.kattappa.assistant.core.common.AppLanguage

/**
 * Placeholder until phase 3. It understands only "settings" and says plainly, in the owner's
 * language, that real command understanding arrives in phase 3 — it never pretends to act.
 */
class EchoAssistantEngine : AssistantEngine {

    override suspend fun handle(input: String, language: AppLanguage): AssistantReply? {
        val text = input.trim()
        if (text.isEmpty()) return null
        if (text.lowercase() in SETTINGS_WORDS) {
            return AssistantReply(Phrases.openingSettings(language), AssistantAction.OpenSettings)
        }
        val quoted = if (text.length > MAX_ECHO) text.take(MAX_ECHO) + "…" else text
        return AssistantReply(Phrases.heard(quoted, language))
    }

    private companion object {
        const val MAX_ECHO = 120
        val SETTINGS_WORDS = setOf("settings", "open settings", "सेटिंग्स", "સેટિંગ્સ")
    }
}
