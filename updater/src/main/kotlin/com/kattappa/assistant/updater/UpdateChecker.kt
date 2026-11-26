package com.kattappa.assistant.updater

/** A newer, installable release. */
data class UpdateInfo(
    val version: SemVer,
    val apkUrl: String,
    val sha256Url: String,
    val notes: String,
    val apkSizeBytes: Long,
)

sealed interface UpdateCheckResult {
    data object NotConfigured : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Available(val info: UpdateInfo) : UpdateCheckResult
    data class Failed(val reason: String) : UpdateCheckResult
}

/** Persists what the updater learned last time (ETag, cached release, last check time). */
interface EtagStore {
    suspend fun get(): String?
    suspend fun put(etag: String?, cached: GitHubRelease?)
    suspend fun cachedRelease(): GitHubRelease?
    suspend fun lastChecked(): Long?
    suspend fun setLastChecked(ms: Long)
}

/**
 * Decides whether GitHub's latest stable release is a newer, installable KATTAPPA build.
 * Assets must be named `kattappa-X.Y.Z.apk` and `kattappa-X.Y.Z.apk.sha256`.
 */
class UpdateChecker(
    private val client: ReleaseClient,
    private val config: UpdateConfig,
    private val store: EtagStore,
) {
    suspend fun check(): UpdateCheckResult {
        if (!config.isConfigured) return UpdateCheckResult.NotConfigured
        return when (val fetched = client.fetchLatest(store.get())) {
            is FetchResult.Found -> {
                store.put(fetched.etag, fetched.release)
                evaluate(fetched.release)
            }
            FetchResult.NotModified -> store.cachedRelease()?.let(::evaluate) ?: refetchWithoutEtag()
            FetchResult.NoRelease -> UpdateCheckResult.UpToDate
            is FetchResult.Failed -> UpdateCheckResult.Failed(fetched.reason)
        }
    }

    /** A 304 without a cached body (e.g. cleared storage): ask again for the full response. */
    private suspend fun refetchWithoutEtag(): UpdateCheckResult = when (val fetched = client.fetchLatest(null)) {
        is FetchResult.Found -> {
            store.put(fetched.etag, fetched.release)
            evaluate(fetched.release)
        }
        is FetchResult.Failed -> UpdateCheckResult.Failed(fetched.reason)
        else -> UpdateCheckResult.UpToDate
    }

    private fun evaluate(release: GitHubRelease): UpdateCheckResult {
        if (release.draft || release.prerelease) return UpdateCheckResult.UpToDate
        val version = SemVer.parse(release.tagName)
            ?: return UpdateCheckResult.Failed("Latest release tag ${release.tagName} is not a version number.")
        val current = SemVer.parse(config.currentVersionName)
        if (current != null && version <= current) return UpdateCheckResult.UpToDate

        val apkName = "kattappa-$version.apk"
        val apk = release.assets.firstOrNull { it.name == apkName }
        val sha = release.assets.firstOrNull { it.name == "$apkName.sha256" }
        if (apk == null || sha == null) {
            return UpdateCheckResult.Failed("Release v$version has no $apkName / .sha256 assets.")
        }
        return UpdateCheckResult.Available(UpdateInfo(version, apk.url, sha.url, release.body.orEmpty(), apk.size))
    }
}
