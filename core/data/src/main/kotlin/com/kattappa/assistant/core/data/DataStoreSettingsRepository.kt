package com.kattappa.assistant.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Settings stored in a Preferences DataStore. Language is stored by its tag ("hi-IN"),
 * the messaging app by enum name; unknown stored values fall back to the defaults.
 */
class DataStoreSettingsRepository(private val dataStore: DataStore<Preferences>) : SettingsRepository {

    override val settings: Flow<AssistantSettings> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { p ->
            AssistantSettings(
                language = AppLanguage.fromTag(p[LANGUAGE]),
                messagingApp = MessagingApp.fromName(p[MESSAGING_APP]),
                onboardingCompleted = p[ONBOARDING_COMPLETED] ?: false,
                updateAutoCheck = p[UPDATE_AUTO_CHECK] ?: true,
            )
        }

    override suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[LANGUAGE] = language.tag }
    }

    override suspend fun setMessagingApp(app: MessagingApp) {
        dataStore.edit { it[MESSAGING_APP] = app.name }
    }

    override suspend fun setOnboardingCompleted(done: Boolean) {
        dataStore.edit { it[ONBOARDING_COMPLETED] = done }
    }

    override suspend fun setUpdateAutoCheck(on: Boolean) {
        dataStore.edit { it[UPDATE_AUTO_CHECK] = on }
    }

    private companion object {
        val LANGUAGE = stringPreferencesKey("language")
        val MESSAGING_APP = stringPreferencesKey("messaging_app")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val UPDATE_AUTO_CHECK = booleanPreferencesKey("update_auto_check")
    }
}
