package com.kattappa.assistant.updater

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test

class UpdateCheckerTest {
    private val server = MockWebServer()
    private val store = InMemoryEtagStore()
    private lateinit var base: String

    @Before fun setUp() {
        server.start()
        base = server.url("/").toString().trimEnd('/')
    }

    @After fun tearDown() = server.close()

    private fun checker(cfg: UpdateConfig = config(apiBaseUrl = base)) =
        UpdateChecker(ReleaseClient(OkHttpClient(), cfg), cfg, store)

    private fun respond(code: Int, body: String = "", etag: String? = null) {
        val builder = MockResponse.Builder().code(code).body(body)
        if (etag != null) builder.addHeader("ETag", etag)
        server.enqueue(builder.build())
    }

    @Test fun notConfigured_makesNoRequest() = runTest {
        assertThat(checker(config(repo = "", apiBaseUrl = base)).check()).isEqualTo(UpdateCheckResult.NotConfigured)
        assertThat(server.requestCount).isEqualTo(0)
    }

    @Test fun sameVersion_isUpToDate() = runTest {
        respond(200, releaseJson("v0.1.0"))
        assertThat(checker().check()).isEqualTo(UpdateCheckResult.UpToDate)
    }

    @Test fun olderVersion_isUpToDate() = runTest {
        respond(200, releaseJson("v0.0.9"))
        assertThat(checker().check()).isEqualTo(UpdateCheckResult.UpToDate)
    }

    @Test fun newerVersion_isAvailable_withAssetsAndNotes() = runTest {
        respond(200, releaseJson("v0.2.0", body = "Voice arrives"), etag = "\"e1\"")
        val result = checker().check()
        assertThat(result).isEqualTo(
            UpdateCheckResult.Available(
                UpdateInfo(
                    version = SemVer(0, 2, 0),
                    apkUrl = "https://example.test/download/kattappa-0.2.0.apk",
                    sha256Url = "https://example.test/download/kattappa-0.2.0.apk.sha256",
                    notes = "Voice arrives",
                    apkSizeBytes = 31457280,
                ),
            ),
        )
        assertThat(store.etag).isEqualTo("\"e1\"")
        assertThat(store.cached?.tagName).isEqualTo("v0.2.0")
    }

    @Test fun newerVersion_missingChecksumAsset_fails() = runTest {
        respond(200, releaseJson("v0.2.0", assets = listOf("kattappa-0.2.0.apk")))
        assertThat(checker().check())
            .isEqualTo(UpdateCheckResult.Failed("Release v0.2.0 has no kattappa-0.2.0.apk / .sha256 assets."))
    }

    @Test fun newerVersion_misnamedApk_fails() = runTest {
        respond(200, releaseJson("v0.2.0", assets = listOf("app-release.apk", "kattappa-0.2.0.apk.sha256")))
        assertThat(checker().check())
            .isEqualTo(UpdateCheckResult.Failed("Release v0.2.0 has no kattappa-0.2.0.apk / .sha256 assets."))
    }

    @Test fun nonVersionTag_fails() = runTest {
        respond(200, releaseJson("beta-7", assets = emptyList()))
        assertThat(checker().check())
            .isEqualTo(UpdateCheckResult.Failed("Latest release tag beta-7 is not a version number."))
    }

    @Test fun prerelease_isIgnored() = runTest {
        respond(200, releaseJson("v0.2.0", prerelease = true))
        assertThat(checker().check()).isEqualTo(UpdateCheckResult.UpToDate)
    }

    @Test fun draft_isIgnored() = runTest {
        respond(200, releaseJson("v0.2.0", draft = true))
        assertThat(checker().check()).isEqualTo(UpdateCheckResult.UpToDate)
    }

    @Test fun noReleaseYet_isUpToDate() = runTest {
        respond(404)
        assertThat(checker().check()).isEqualTo(UpdateCheckResult.UpToDate)
    }

    @Test fun rateLimited_isFailedWithReason() = runTest {
        respond(403)
        assertThat(checker().check()).isEqualTo(UpdateCheckResult.Failed("GitHub rate limit reached. Try again later."))
    }

    @Test fun notModified_reusesCachedRelease() = runTest {
        store.etag = "\"e1\""
        store.cached = ReleaseClient.JSON.decodeFromString(GitHubRelease.serializer(), releaseJson("v0.2.0"))
        respond(304)
        val result = checker().check()
        assertThat(result).isInstanceOf(UpdateCheckResult.Available::class.java)
        assertThat((result as UpdateCheckResult.Available).info.version).isEqualTo(SemVer(0, 2, 0))
    }
}
