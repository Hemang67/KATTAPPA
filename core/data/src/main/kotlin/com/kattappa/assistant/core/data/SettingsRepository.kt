package com.kattappa.assistant.core.data

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.HomeTheme
import com.kattappa.assistant.core.common.LockTheme
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.common.WeatherPlace
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<AssistantSettings>
    suspend fun setLanguage(language: AppLanguage)
    suspend fun setMessagingApp(app: MessagingApp)
    suspend fun setOnboardingCompleted(done: Boolean)
    suspend fun setUpdateAutoCheck(on: Boolean)

    /** null clears the choice (engine default). */
    suspend fun setVoice(language: AppLanguage, voiceId: String?)

    /** Clamped to [AssistantSettings.MIN_DEPTH]..[AssistantSettings.MAX_DEPTH]. */
    suspend fun setVoiceDepth(depth: Float)

    suspend fun setOnlineSpeechConsent(language: AppLanguage, allowed: Boolean)

    suspend fun setDirectCall(on: Boolean)

    /** [feature] is one of Weather, Calendar, Briefing, Notifications, PowerButton; anything else is an error. */
    suspend fun setFeatureOn(feature: String, on: Boolean)

    suspend fun setWeatherPlace(place: WeatherPlace?)

    /** Clamped to 0..1439. */
    suspend fun setBriefingMinutes(minutes: Int)

    suspend fun setBriefingSources(sources: Set<String>)

    suspend fun setBriefingSpeak(on: Boolean)

    suspend fun setLastBriefingDay(day: String?)

    /** Trimmed, upper-cased, blanks and duplicates dropped, longer than 40 characters dropped, at most 5 kept. */
    suspend fun setWakeWordPhrases(phrases: List<String>)

    /** Low, Medium or High; anything else is an error. */
    suspend fun setWakeWordSensitivity(name: String)

    /** The owner's "Only my voice" preference. */
    suspend fun setOnlyMyVoiceOn(on: Boolean)

    /** Low, Medium or High; anything else is an error. */
    suspend fun setOnlyMyVoiceStrictness(name: String)
    suspend fun setHomeTheme(theme: HomeTheme)
    suspend fun setLockTheme(theme: LockTheme)

    /**
     * What the model heard when the owner said [phrase]: upper-case letters and spaces only, duplicates dropped, at
     * most 6 kept. An empty list forgets that phrase's entry.
     */
    suspend fun setWakeWordLearned(phrase: String, spellings: List<String>)

    suspend fun clearWakeWordLearned()
}

internal fun cleanPhrases(phrases: List<String>): List<String> =
    phrases.map { it.trim().replace(Regex("\\s+"), " ").uppercase() }
        .filter { it.isNotEmpty() && it.length <= AssistantSettings.MAX_WAKE_WORD_PHRASE_LENGTH }
        .distinct()
        .take(AssistantSettings.MAX_WAKE_WORD_PHRASES)

/** Spoken words only: letters and single spaces, so the stored form can never clash with its separators. */
internal fun cleanSpellings(spellings: List<String>): List<String> =
    spellings.map { it.trim().replace(Regex("\\s+"), " ").uppercase() }
        .filter { it.isNotEmpty() && it.length <= AssistantSettings.MAX_WAKE_WORD_PHRASE_LENGTH && it.all { c -> c in 'A'..'Z' || c == ' ' } }
        .distinct()
        .take(AssistantSettings.MAX_LEARNED_PER_PHRASE)

internal fun cleanPhraseKey(phrase: String): String = cleanPhrases(listOf(phrase)).firstOrNull() ?: ""

internal fun requireStrictness(name: String) =
    require(name in AssistantSettings.ONLY_MY_VOICE_STRICTNESS) { "Unknown Only-my-voice strictness: $name" }

internal fun requireSensitivity(name: String) =
    require(name in AssistantSettings.WAKE_WORD_SENSITIVITIES) { "Unknown wake-word sensitivity: $name" }

internal fun clampMinutes(minutes: Int) = minutes.coerceIn(0, 1439)

internal fun requireFeature(feature: String) =
    require(feature in AssistantSettings.FEATURE_NAMES) { "Unknown assistant feature: $feature" }

internal fun clampDepth(depth: Float) = depth.coerceIn(AssistantSettings.MIN_DEPTH, AssistantSettings.MAX_DEPTH)
