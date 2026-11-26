package com.kattappa.assistant.updater

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException

/** Updater bookkeeping in its own DataStore file ("updater"), separate from user settings. */
class DataStoreEtagStore(private val dataStore: DataStore<Preferences>) : EtagStore {

    override suspend fun get(): String? = dataStore.data.first()[ETAG]

    override suspend fun put(etag: String?, cached: GitHubRelease?) {
        dataStore.edit { prefs ->
            if (etag != null) prefs[ETAG] = etag else prefs.remove(ETAG)
            if (cached != null) {
                prefs[CACHED] = ReleaseClient.JSON.encodeToString(GitHubRelease.serializer(), cached)
            } else {
                prefs.remove(CACHED)
            }
        }
    }

    override suspend fun cachedRelease(): GitHubRelease? {
        val json = dataStore.data.first()[CACHED] ?: return null
        return try {
            ReleaseClient.JSON.decodeFromString(GitHubRelease.serializer(), json)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    override suspend fun lastChecked(): Long? = dataStore.data.first()[LAST_CHECKED]

    override suspend fun setLastChecked(ms: Long) {
        dataStore.edit { it[LAST_CHECKED] = ms }
    }

    private companion object {
        val ETAG = stringPreferencesKey("etag")
        val CACHED = stringPreferencesKey("cached_release")
        val LAST_CHECKED = longPreferencesKey("last_checked")
    }
}
