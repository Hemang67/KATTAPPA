package com.kattappa.assistant.core.data

import com.kattappa.assistant.core.common.AppLanguage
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
}

internal fun clampMinutes(minutes: Int) = minutes.coerceIn(0, 1439)

internal fun requireFeature(feature: String) =
    require(feature in AssistantSettings.FEATURE_NAMES) { "Unknown assistant feature: $feature" }

internal fun clampDepth(depth: Float) = depth.coerceIn(AssistantSettings.MIN_DEPTH, AssistantSettings.MAX_DEPTH)
