package com.kattappa.assistant.updater

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

sealed interface FetchResult {
    data class Found(val release: GitHubRelease, val etag: String?) : FetchResult
    data object NotModified : FetchResult
    data object NoRelease : FetchResult
    data class Failed(val reason: String) : FetchResult
}

/** Reads `GET /repos/{repo}/releases/latest` (stable releases only) from the GitHub REST API. */
class ReleaseClient(
    private val http: OkHttpClient,
    private val config: UpdateConfig,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun fetchLatest(etag: String?): FetchResult = withContext(io) {
        val request = Request.Builder()
            .url("${config.apiBaseUrl.trimEnd('/')}/repos/${config.repo}/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "KATTAPPA-Updater")
            .apply { if (etag != null) header("If-None-Match", etag) }
            .build()
        try {
            http.newCall(request).execute().use { response ->
                when (response.code) {
                    200 -> try {
                        FetchResult.Found(JSON.decodeFromString(GitHubRelease.serializer(), response.body.string()), response.header("ETag"))
                    } catch (_: SerializationException) {
                        FetchResult.Failed("GitHub returned an unreadable release.")
                    } catch (_: IllegalArgumentException) {
                        FetchResult.Failed("GitHub returned an unreadable release.")
                    }
                    304 -> FetchResult.NotModified
                    404 -> FetchResult.NoRelease
                    403, 429 -> FetchResult.Failed("GitHub rate limit reached. Try again later.")
                    else -> FetchResult.Failed("GitHub returned HTTP ${response.code}.")
                }
            }
        } catch (_: IOException) {
            FetchResult.Failed("No connection to GitHub.")
        }
    }

    internal companion object {
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
