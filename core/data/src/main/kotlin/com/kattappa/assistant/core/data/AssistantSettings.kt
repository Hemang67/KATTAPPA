package com.kattappa.assistant.core.data

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.common.WeatherPlace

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
    /** The five opt-in assistant features. Each does nothing, and asks for nothing, until its switch is on. */
    val weatherOn: Boolean = false,
    val calendarOn: Boolean = false,
    val briefingOn: Boolean = false,
    val notificationsOn: Boolean = false,
    val powerButtonOn: Boolean = false,
    val wakeWordOn: Boolean = false,
    /** "Phone lock": lock the phone, take a screenshot and open the panels by voice. Needs the accessibility service. */
    val phoneLockOn: Boolean = false,
    /** KATTAPPA's own voice engine for commands (needs its model); off means the phone's speech recogniser. */
    val ownVoiceEngineOn: Boolean = false,
    /** Keep the wake word listening with the screen off (it holds a wake lock, which costs battery). */
    val listenWithScreenOff: Boolean = true,
    /** Upper-case phrases the wake word listens for. */
    val wakeWordPhrases: List<String> = DEFAULT_WAKE_WORD_PHRASES,
    /** A WakeWordSensitivity name: Low, Medium or High. */
    val wakeWordSensitivity: String = "Medium",
    /** Spellings the model heard when the owner said a phrase to it (the owner's own pronunciation), per phrase. */
    val wakeWordLearned: Map<String, List<String>> = emptyMap(),
    val weatherPlace: WeatherPlace? = null,
    /** Minutes after midnight; 480 is 08:00. */
    val briefingMinutes: Int = DEFAULT_BRIEFING_MINUTES,
    /** Names of the briefing sources in use (Weather, Calendar, Notifications). */
    val briefingSources: Set<String> = DEFAULT_BRIEFING_SOURCES,
    /** Speak the briefing on the first Home screen after its time. A separate switch, off until turned on. */
    val briefingSpeak: Boolean = false,
    /** ISO date (yyyy-MM-dd) the briefing was last presented, so it is spoken once a day. */
    val lastBriefingDay: String? = null,
) {
    companion object {
        const val DEFAULT_DEPTH = 0.9f
        const val MIN_DEPTH = 0.8f
        const val MAX_DEPTH = 1.0f
        const val DEFAULT_BRIEFING_MINUTES = 480
        val DEFAULT_BRIEFING_SOURCES = setOf("Weather", "Calendar", "Notifications")
        val FEATURE_NAMES = setOf("Weather", "Calendar", "Briefing", "Notifications", "PowerButton", "WakeWord", "PhoneLock")
        val DEFAULT_WAKE_WORD_PHRASES = listOf("HEY KATTAPPA", "KATTAPPA")
        val WAKE_WORD_SENSITIVITIES = setOf("Low", "Medium", "High")
        const val MAX_WAKE_WORD_PHRASES = 5
        const val MAX_WAKE_WORD_PHRASE_LENGTH = 40
        const val MAX_LEARNED_PER_PHRASE = 6
    }
}
