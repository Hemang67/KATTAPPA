package com.kattappa.assistant.updater

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

class ApkDownloaderTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private val http = OkHttpClient.Builder().readTimeout(5, TimeUnit.SECONDS).build()
    private val downloader = ApkDownloader(http)
    private lateinit var dest: File

    @Before fun setUp() {
        server.start()
        dest = File(tmp.root, "updates/kattappa-0.2.0.apk")
    }

    @After fun tearDown() = server.close()

    private fun tmpFile() = File(dest.path + ".tmp")

    @Test fun ok_writesFile_reportsProgressTo1() = runTest {
        server.enqueue(MockResponse.Builder().body("0123456789").build())
        val progress = mutableListOf<Float>()
        val result = downloader.download(server.url("/a.apk").toString(), dest, expectedSize = 10) { progress += it }
        assertThat(result).isEqualTo(DownloadResult.Ok(dest))
        assertThat(dest.readText()).isEqualTo("0123456789")
        assertThat(progress.last()).isEqualTo(1f)
        assertThat(tmpFile().exists()).isFalse()
    }

    @Test fun truncatedBody_failsAndDeletesTmp() = runTest {
        server.enqueue(
            MockResponse.Builder()
                .body("0123456789")
                .setHeader("Content-Length", 1000)
                .onResponseEnd(SocketEffect.ShutdownConnection)
                .build(),
        )
        val result = downloader.download(server.url("/a.apk").toString(), dest, expectedSize = 1000) {}
        assertThat(result).isInstanceOf(DownloadResult.Failed::class.java)
        assertThat(tmpFile().exists()).isFalse()
        assertThat(dest.exists()).isFalse()
    }

    @Test fun sizeDifferentFromRelease_fails() = runTest {
        server.enqueue(MockResponse.Builder().body("0123456789").build())
        val result = downloader.download(server.url("/a.apk").toString(), dest, expectedSize = 11) {}
        assertThat(result).isEqualTo(DownloadResult.Failed("Download was incomplete."))
        assertThat(tmpFile().exists()).isFalse()
        assertThat(dest.exists()).isFalse()
    }

    @Test fun http500_fails() = runTest {
        server.enqueue(MockResponse.Builder().code(500).build())
        val result = downloader.download(server.url("/a.apk").toString(), dest, expectedSize = 10) {}
        assertThat(result).isEqualTo(DownloadResult.Failed("Download failed (HTTP 500)."))
        assertThat(dest.exists()).isFalse()
    }

    @Test fun fetchText_returnsBody() = runTest {
        server.enqueue(MockResponse.Builder().body("abc  kattappa-0.2.0.apk\n").build())
        assertThat(downloader.fetchText(server.url("/a.sha256").toString())).isEqualTo("abc  kattappa-0.2.0.apk\n")
    }

    @Test fun fetchText_httpError_isNull() = runTest {
        server.enqueue(MockResponse.Builder().code(404).build())
        assertThat(downloader.fetchText(server.url("/a.sha256").toString())).isNull()
    }
}
