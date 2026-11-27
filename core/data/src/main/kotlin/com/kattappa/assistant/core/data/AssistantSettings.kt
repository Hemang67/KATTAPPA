package com.kattappa.assistant.core.data

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp

/** Everything the owner chooses in Settings or setup. Later phases add fields here. */
data class AssistantSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val messagingApp: MessagingApp = MessagingApp.WHATSAPP,
    val onboardingCompleted: Boolean = false,
    val updateAutoCheck: Boolean = true,
    /** Chosen TTS voice per language (engine voice name); absent = engine default. */
    val voiceIds: Map<AppLanguage, String> = emptyMap(),
    /** TTS pitch, 0.80 (deepest) to 1.00. */
    val voiceDepth: Float = DEFAULT_DEPTH,
    /** Languages the owner allowed to use Google's online speech recognition. */
    val onlineSpeechConsent: Set<AppLanguage> = emptySet(),
    /** Place calls straight away after a spoken yes, instead of opening the dialler (needs CALL_PHONE). */
    val directCall: Boolean = false,
) {
    companion object {
        const val DEFAULT_DEPTH = 0.9f
        const val MIN_DEPTH = 0.8f
        const val MAX_DEPTH = 1.0f
    }
}
