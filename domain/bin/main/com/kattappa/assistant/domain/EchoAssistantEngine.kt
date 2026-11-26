package com.kattappa.assistant.domain

import com.kattappa.assistant.core.common.AppLanguage

/**
 * Phase 1 placeholder. It understands only "settings" and says plainly that real
 * command understanding arrives in phase 3 — it never pretends to act.
 */
class EchoAssistantEngine : AssistantEngine {

    override suspend fun handle(input: String, language: AppLanguage): AssistantReply? {
        val text = input.trim()
        if (text.isEmpty()) return null
        if (text.lowercase() in SETTINGS_WORDS) {
            return AssistantReply("Opening settings.", AssistantAction.OpenSettings)
        }
        val quoted = if (text.length > MAX_ECHO) text.take(MAX_ECHO) + "…" else text
        return AssistantReply("I heard: \"$quoted\". Understanding commands arrives in phase 3.")
    }

    private companion object {
        const val MAX_ECHO = 120
        val SETTINGS_WORDS = setOf("settings", "open settings", "सेटिंग्स", "સેટિંગ્સ")
    }
}
