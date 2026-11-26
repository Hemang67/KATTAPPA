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
}
