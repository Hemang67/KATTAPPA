package com.kattappa.assistant.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

// Robolectric for the same reason as DataStoreSettingsRepositoryTest: DataStore needs a real SDK level.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataStoreFeatureSettingsTest : FeatureSettingsContract() {
    @get:Rule val tmp = TemporaryFolder()

    override suspend fun <T> withRepo(block: suspend (SettingsRepository) -> T): T {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(scope = scope) { File(tmp.root, "features.preferences_pb") }
        try {
            return block(DataStoreSettingsRepository(store))
        } finally {
            scope.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin()
        }
    }
}
