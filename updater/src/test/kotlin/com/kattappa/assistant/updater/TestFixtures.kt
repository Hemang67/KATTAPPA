package com.kattappa.assistant.updater

/** In-memory [EtagStore] for tests. */
class InMemoryEtagStore(
    var etag: String? = null,
    var cached: GitHubRelease? = null,
    var lastCheckedMillis: Long? = null,
) : EtagStore {
    override suspend fun get(): String? = etag
    override suspend fun put(etag: String?, cached: GitHubRelease?) {
        this.etag = etag
        this.cached = cached
    }
    override suspend fun cachedRelease(): GitHubRelease? = cached
    override suspend fun lastChecked(): Long? = lastCheckedMillis
    override suspend fun setLastChecked(ms: Long) {
        lastCheckedMillis = ms
    }
}

fun config(repo: String = "owner/repo", apiBaseUrl: String, current: String = "0.1.0", pin: String? = null) =
    UpdateConfig(
        repo = repo,
        apiBaseUrl = apiBaseUrl,
        currentVersionName = current,
        currentVersionCode = SemVer.parse(current)!!.versionCode,
        pinnedCertSha256 = pin,
    )

/** GitHub "latest release" JSON with the standard KATTAPPA asset pair (or only the named assets). */
fun releaseJson(
    tag: String,
    assets: List<String> = listOf("kattappa-${tag.removePrefix("v")}.apk", "kattappa-${tag.removePrefix("v")}.apk.sha256"),
    draft: Boolean = false,
    prerelease: Boolean = false,
    body: String = "Notes for $tag",
): String {
    val assetJson = assets.joinToString(",") { name ->
        """{"name":"$name","browser_download_url":"https://example.test/download/$name","size":${if (name.endsWith(".apk")) 31457280 else 90},"content_type":"x"}"""
    }
    return """{"tag_name":"$tag","name":"KATTAPPA $tag","body":"$body","draft":$draft,"prerelease":$prerelease,"html_url":"https://example.test","assets":[$assetJson]}"""
}
