package com.kattappa.assistant.updater

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test

class ReleaseClientTest {
    private val server = MockWebServer()
    private lateinit var client: ReleaseClient

    @Before fun setUp() {
        server.start()
        client = ReleaseClient(OkHttpClient(), config(apiBaseUrl = server.url("/").toString().trimEnd('/')))
    }

    @After fun tearDown() = server.close()

    private fun respond(code: Int, body: String = "", etag: String? = null) {
        val builder = MockResponse.Builder().code(code).body(body)
        if (etag != null) builder.addHeader("ETag", etag)
        server.enqueue(builder.build())
    }

    @Test fun ok_returnsReleaseAndEtag_andCallsLatestEndpoint() = runTest {
        respond(200, releaseJson("v0.2.0"), etag = "\"abc\"")
        val result = client.fetchLatest(etag = null)
        assertThat(result).isInstanceOf(FetchResult.Found::class.java)
        result as FetchResult.Found
        assertThat(result.release.tagName).isEqualTo("v0.2.0")
        assertThat(result.release.assets.map { it.name }).containsExactly("kattappa-0.2.0.apk", "kattappa-0.2.0.apk.sha256")
        assertThat(result.etag).isEqualTo("\"abc\"")
        val request = server.takeRequest()
        assertThat(request.url.encodedPath).isEqualTo("/repos/owner/repo/releases/latest")
        assertThat(request.headers["Accept"]).isEqualTo("application/vnd.github+json")
        assertThat(request.headers["If-None-Match"]).isNull()
    }

    @Test fun etag_isSentAsIfNoneMatch() = runTest {
        respond(304)
        assertThat(client.fetchLatest(etag = "\"abc\"")).isEqualTo(FetchResult.NotModified)
        assertThat(server.takeRequest().headers["If-None-Match"]).isEqualTo("\"abc\"")
    }

    @Test fun notFound_meansNoReleaseYet() = runTest {
        respond(404, """{"message":"Not Found"}""")
        assertThat(client.fetchLatest(null)).isEqualTo(FetchResult.NoRelease)
    }

    @Test fun forbidden_isRateLimit() = runTest {
        respond(403, """{"message":"API rate limit exceeded"}""")
        assertThat(client.fetchLatest(null)).isEqualTo(FetchResult.Failed("GitHub rate limit reached. Try again later."))
    }

    @Test fun tooManyRequests_isRateLimit() = runTest {
        respond(429)
        assertThat(client.fetchLatest(null)).isEqualTo(FetchResult.Failed("GitHub rate limit reached. Try again later."))
    }

    @Test fun serverError_reportsCode() = runTest {
        respond(502)
        assertThat(client.fetchLatest(null)).isEqualTo(FetchResult.Failed("GitHub returned HTTP 502."))
    }

    @Test fun unreadableJson_fails() = runTest {
        respond(200, "<html>not json</html>")
        assertThat(client.fetchLatest(null)).isEqualTo(FetchResult.Failed("GitHub returned an unreadable release."))
    }

    @Test fun noConnection_fails() = runTest {
        server.close()
        assertThat(client.fetchLatest(null)).isEqualTo(FetchResult.Failed("No connection to GitHub."))
    }
}
