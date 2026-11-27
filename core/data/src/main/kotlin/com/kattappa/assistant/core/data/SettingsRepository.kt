package com.kattappa.assistant.core.data

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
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
}

internal fun clampDepth(depth: Float) = depth.coerceIn(AssistantSettings.MIN_DEPTH, AssistantSettings.MAX_DEPTH)
