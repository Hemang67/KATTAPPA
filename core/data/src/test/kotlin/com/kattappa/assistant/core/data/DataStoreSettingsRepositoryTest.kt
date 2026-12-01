package com.kattappa.assistant.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.HomeTheme
import com.kattappa.assistant.core.common.LockTheme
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
        withRepository { repo, _ -> repo.setLanguage(AppLanguage.ENGLISH) }
        withRepository { repo, _ -> assertThat(repo.settings.first().language).isEqualTo(AppLanguage.ENGLISH) }
    }

    @Test fun storedHindiOrGujarati_readsAsEnglish() = runTest {
        withRepository { repo, store ->
            store.edit { it[stringPreferencesKey("language")] = "hi-IN" }
            assertThat(repo.settings.first().language).isEqualTo(AppLanguage.ENGLISH)
            store.edit { it[stringPreferencesKey("language")] = "gu-IN" }
            assertThat(repo.settings.first().language).isEqualTo(AppLanguage.ENGLISH)
        }
    }

    @Test fun allFields_roundTrip() = runTest {
        withRepository { repo, _ ->
            repo.setLanguage(AppLanguage.ENGLISH)
            repo.setMessagingApp(MessagingApp.TELEGRAM)
            repo.setOnboardingCompleted(true)
            repo.setUpdateAutoCheck(false)
        }
        withRepository { repo, _ ->
            assertThat(repo.settings.first()).isEqualTo(
                AssistantSettings(
                    language = AppLanguage.ENGLISH,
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

    @Test fun voices_roundTripPerLanguage() = runTest {
        withRepository { repo, _ ->
            repo.setVoice(AppLanguage.ENGLISH, "en-in-x-ena-local")
        }
        withRepository { repo, _ ->
            assertThat(repo.settings.first().voiceIds).containsExactly(
                AppLanguage.ENGLISH, "en-in-x-ena-local",
            )
        }
    }

    @Test fun setVoice_null_clears() = runTest {
        withRepository { repo, _ ->
            repo.setVoice(AppLanguage.ENGLISH, "en-in-x-ene-local")
            repo.setVoice(AppLanguage.ENGLISH, null)
            assertThat(repo.settings.first().voiceIds).isEmpty()
        }
    }

    @Test fun depth_defaultsTo090_andIsClamped() = runTest {
        withRepository { repo, _ ->
            assertThat(repo.settings.first().voiceDepth).isEqualTo(0.9f)
            repo.setVoiceDepth(0.5f)
            assertThat(repo.settings.first().voiceDepth).isEqualTo(0.8f)
            repo.setVoiceDepth(1.4f)
            assertThat(repo.settings.first().voiceDepth).isEqualTo(1.0f)
            repo.setVoiceDepth(0.85f)
            assertThat(repo.settings.first().voiceDepth).isEqualTo(0.85f)
        }
    }

    @Test fun onlineConsent_addAndRemove() = runTest {
        withRepository { repo, _ ->
            repo.setOnlineSpeechConsent(AppLanguage.ENGLISH, true)
            assertThat(repo.settings.first().onlineSpeechConsent).containsExactly(AppLanguage.ENGLISH)
            repo.setOnlineSpeechConsent(AppLanguage.ENGLISH, false)
            assertThat(repo.settings.first().onlineSpeechConsent).isEmpty()
        }
    }

    @Test fun unknownConsentTag_isIgnored() = runTest {
        withRepository { repo, store ->
            store.edit { it[stringSetPreferencesKey("online_speech")] = setOf("xx", "gu-IN") }
            assertThat(repo.settings.first().onlineSpeechConsent).isEmpty()
        }
    }

    @Test fun directCall_defaultsOff_andRoundTrips() = runTest {
        withRepository { repo, _ ->
            assertThat(repo.settings.first().directCall).isFalse()
            repo.setDirectCall(true)
        }
        withRepository { repo, _ -> assertThat(repo.settings.first().directCall).isTrue() }
    }

    @Test fun inMemoryRepository_behavesTheSame() = runTest {
        val repo = InMemorySettingsRepository()
        repo.setVoice(AppLanguage.ENGLISH, "v1")
        repo.setVoiceDepth(2f)
        repo.setOnlineSpeechConsent(AppLanguage.ENGLISH, true)
        repo.setLanguage(AppLanguage.ENGLISH)
        repo.setDirectCall(true)
        val s = repo.settings.first()
        assertThat(s.directCall).isTrue()
        assertThat(s.voiceIds).containsExactly(AppLanguage.ENGLISH, "v1")
        assertThat(s.voiceDepth).isEqualTo(1.0f)
        assertThat(s.onlineSpeechConsent).containsExactly(AppLanguage.ENGLISH)
        assertThat(repo.current.language).isEqualTo(AppLanguage.ENGLISH)
    }

    @Test fun homeTheme_defaultsToReactorCore() = runTest {
        withRepository { repo, _ -> assertThat(repo.settings.first().homeTheme).isEqualTo(HomeTheme.ReactorCore) }
    }

    @Test fun setHomeTheme_persistsAcrossReopen() = runTest {
        withRepository { repo, _ -> repo.setHomeTheme(HomeTheme.DoubleHelix) }
        withRepository { repo, _ -> assertThat(repo.settings.first().homeTheme).isEqualTo(HomeTheme.DoubleHelix) }
    }

    @Test fun unknownStoredTheme_readsAsReactorCore() = runTest {
        withRepository { repo, store ->
            store.edit { it[stringPreferencesKey("home_theme")] = "Gone" }
            assertThat(repo.settings.first().homeTheme).isEqualTo(HomeTheme.ReactorCore)
        }
    }

    @Test fun inMemoryRepository_homeTheme_behavesTheSame() = runTest {
        val repo = InMemorySettingsRepository()
        repo.setHomeTheme(HomeTheme.VoiceRing)
        assertThat(repo.settings.first().homeTheme).isEqualTo(HomeTheme.VoiceRing)
    }

    @Test fun lockTheme_defaultsToRadarSweep() = runTest {
        withRepository { repo, _ -> assertThat(repo.settings.first().lockTheme).isEqualTo(LockTheme.RadarSweep) }
    }

    @Test fun setLockTheme_persistsAcrossReopen() = runTest {
        withRepository { repo, _ -> repo.setLockTheme(LockTheme.PlanetHorizon) }
        withRepository { repo, _ -> assertThat(repo.settings.first().lockTheme).isEqualTo(LockTheme.PlanetHorizon) }
    }

    @Test fun unknownStoredLockTheme_readsAsRadarSweep() = runTest {
        withRepository { repo, store ->
            store.edit { it[stringPreferencesKey("lock_theme")] = "Gone" }
            assertThat(repo.settings.first().lockTheme).isEqualTo(LockTheme.RadarSweep)
        }
    }

    @Test fun inMemoryRepository_lockTheme_behavesTheSame() = runTest {
        val repo = InMemorySettingsRepository()
        repo.setLockTheme(LockTheme.TargetLock)
        assertThat(repo.settings.first().lockTheme).isEqualTo(LockTheme.TargetLock)
    }

    @Test fun phoneLock_isOffByDefault_persists_andJoinsTheSwitchedOnFeatures() = runTest {
        withRepository { repo, _ ->
            assertThat(repo.settings.first().phoneLockOn).isFalse()
            repo.setFeatureOn("PhoneLock", true)
        }
        withRepository { repo, _ ->
            val s = repo.settings.first()
            assertThat(s.phoneLockOn).isTrue()
            assertThat(s.switchedOnFeatures()).contains(com.kattappa.assistant.domain.feature.AssistantFeature.PhoneLock)
        }
    }

    @Test fun inMemoryRepository_phoneLock_behavesTheSame() = runTest {
        val repo = InMemorySettingsRepository()
        repo.setFeatureOn("PhoneLock", true)
        assertThat(repo.settings.first().phoneLockOn).isTrue()
        assertThat(repo.settings.first().wakeWordOn).isFalse()
    }
}
