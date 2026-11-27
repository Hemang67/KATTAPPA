package com.kattappa.assistant.core.data

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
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

    override suspend fun setOnlineSpeechConsent(language: AppLanguage, allowed: Boolean) = state.update {
        it.copy(onlineSpeechConsent = if (allowed) it.onlineSpeechConsent + language else it.onlineSpeechConsent - language)
    }
}
