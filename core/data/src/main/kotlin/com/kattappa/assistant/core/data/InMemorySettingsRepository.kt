package com.kattappa.assistant.core.data

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.HomeTheme
import com.kattappa.assistant.core.common.LockTheme
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.common.WeatherPlace
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Non-persistent [SettingsRepository] with the same rules as the DataStore one (tests, previews). */
class InMemorySettingsRepository(initial: AssistantSettings = AssistantSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)

    override val settings: Flow<AssistantSettings> = state
    val current: AssistantSettings get() = state.value

    override suspend fun setLanguage(language: AppLanguage) = state.update { it.copy(language = language) }
    override suspend fun setMessagingApp(app: MessagingApp) = state.update { it.copy(messagingApp = app) }
    override suspend fun setOnboardingCompleted(done: Boolean) = state.update { it.copy(onboardingCompleted = done) }
    override suspend fun setUpdateAutoCheck(on: Boolean) = state.update { it.copy(updateAutoCheck = on) }

    override suspend fun setVoice(language: AppLanguage, voiceId: String?) = state.update {
        it.copy(voiceIds = if (voiceId == null) it.voiceIds - language else it.voiceIds + (language to voiceId))
    }

    override suspend fun setVoiceDepth(depth: Float) = state.update { it.copy(voiceDepth = clampDepth(depth)) }

    override suspend fun setDirectCall(on: Boolean) = state.update { it.copy(directCall = on) }

    override suspend fun setFeatureOn(feature: String, on: Boolean) {
        requireFeature(feature)
        state.update {
            when (feature) {
                "Weather" -> it.copy(weatherOn = on)
                "Calendar" -> it.copy(calendarOn = on)
                "Briefing" -> it.copy(briefingOn = on)
                "Notifications" -> it.copy(notificationsOn = on)
                "PowerButton" -> it.copy(powerButtonOn = on)
                "PhoneLock" -> it.copy(phoneLockOn = on)
                else -> it.copy(wakeWordOn = on)
            }
        }
    }

    override suspend fun setWeatherPlace(place: WeatherPlace?) = state.update { it.copy(weatherPlace = place) }
    override suspend fun setBriefingMinutes(minutes: Int) = state.update { it.copy(briefingMinutes = clampMinutes(minutes)) }
    override suspend fun setBriefingSources(sources: Set<String>) = state.update { it.copy(briefingSources = sources) }
    override suspend fun setBriefingSpeak(on: Boolean) = state.update { it.copy(briefingSpeak = on) }
    override suspend fun setLastBriefingDay(day: String?) = state.update { it.copy(lastBriefingDay = day) }
    override suspend fun setWakeWordPhrases(phrases: List<String>) = state.update { it.copy(wakeWordPhrases = cleanPhrases(phrases)) }
    override suspend fun setWakeWordLearned(phrase: String, spellings: List<String>) {
        val key = cleanPhraseKey(phrase)
        if (key.isEmpty()) return
        val clean = cleanSpellings(spellings)
        state.update { it.copy(wakeWordLearned = if (clean.isEmpty()) it.wakeWordLearned - key else it.wakeWordLearned + (key to clean)) }
    }

    override suspend fun clearWakeWordLearned() = state.update { it.copy(wakeWordLearned = emptyMap()) }

    override suspend fun setOnlyMyVoiceOn(on: Boolean) = state.update { it.copy(onlyMyVoiceOn = on) }

    override suspend fun setLockTheme(theme: LockTheme) = state.update { it.copy(lockTheme = theme) }

    override suspend fun setHomeTheme(theme: HomeTheme) = state.update { it.copy(homeTheme = theme) }

    override suspend fun setOnlyMyVoiceStrictness(name: String) {
        requireStrictness(name)
        state.update { it.copy(onlyMyVoiceStrictness = name) }
    }

    override suspend fun setWakeWordSensitivity(name: String) {
        requireSensitivity(name)
        state.update { it.copy(wakeWordSensitivity = name) }
    }

    override suspend fun setOnlineSpeechConsent(language: AppLanguage, allowed: Boolean) = state.update {
        it.copy(onlineSpeechConsent = if (allowed) it.onlineSpeechConsent + language else it.onlineSpeechConsent - language)
    }
}
