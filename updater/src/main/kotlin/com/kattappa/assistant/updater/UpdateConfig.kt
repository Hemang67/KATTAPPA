package com.kattappa.assistant.updater

/**
 * Where updates come from and what is installed now. Built by :app from BuildConfig.
 * [repo] is "owner/repo"; empty until the owner provides the GitHub repository.
 */
data class UpdateConfig(
    val repo: String,
    val apiBaseUrl: String,
    val currentVersionName: String,
    val currentVersionCode: Int,
    val pinnedCertSha256: String?,
) {
    val isConfigured: Boolean get() = REPO.matches(repo)

    private companion object {
        val REPO = Regex("""^[\w.-]+/[\w.-]+$""")
    }
}
