package com.kattappa.assistant.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

// Robolectric gives DataStore a real SDK level, so it uses the atomic file move the phone uses.
// On a plain JVM SDK_INT is 0 and DataStore falls back to File.renameTo, which cannot replace
// an existing file on Windows.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataStoreSettingsRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun storeFile(): File = File(tmp.root, "settings.preferences_pb")

    /** Opens a store on [storeFile], runs [block], then closes the store so the file can be reopened. */
    private suspend fun <T> withRepository(block: suspend (DataStoreSettingsRepository, androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>) -> T): T {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = ::storeFile)
        try {
            return block(DataStoreSettingsRepository(store), store)
        } finally {
            scope.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin()
        }
    }

    @Test fun defaults_whenEmpty() = runTest {
        withRepository { repo, _ -> assertThat(repo.settings.first()).isEqualTo(AssistantSettings()) }
    }

    @Test fun setLanguage_persistsAcrossReopen() = runTest {
        withRepository { repo, _ -> repo.setLanguage(AppLanguage.HINDI) }
        withRepository { repo, _ -> assertThat(repo.settings.first().language).isEqualTo(AppLanguage.HINDI) }
    }

    @Test fun allFields_roundTrip() = runTest {
        withRepository { repo, _ ->
            repo.setLanguage(AppLanguage.GUJARATI)
            repo.setMessagingApp(MessagingApp.TELEGRAM)
            repo.setOnboardingCompleted(true)
            repo.setUpdateAutoCheck(false)
        }
        withRepository { repo, _ ->
            assertThat(repo.settings.first()).isEqualTo(
                AssistantSettings(
                    language = AppLanguage.GUJARATI,
                    messagingApp = MessagingApp.TELEGRAM,
                    onboardingCompleted = true,
                    updateAutoCheck = false,
                ),
            )
        }
    }

    @Test fun unknownStoredValues_fallBack() = runTest {
        withRepository { repo, store ->
            store.edit {
                it[stringPreferencesKey("language")] = "xx"
                it[stringPreferencesKey("messaging_app")] = "PIGEON"
            }
            val s = repo.settings.first()
            assertThat(s.language).isEqualTo(AppLanguage.ENGLISH)
            assertThat(s.messagingApp).isEqualTo(MessagingApp.WHATSAPP)
        }
    }
}
