package com.kattappa.assistant.updater

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateManagerTest {
    @get:Rule val tmp = TemporaryFolder()

    private val apkBytes = "pretend apk bytes"
    private val apkHash = Sha256.hex(File.createTempFile("kattappa-hash", ".apk").apply { writeText(apkBytes); deleteOnExit() })
    private val ourKey = "a".repeat(64)
    private val info = UpdateInfo(SemVer(0, 2, 0), "https://x/kattappa-0.2.0.apk", "https://x/kattappa-0.2.0.apk.sha256", "notes", apkBytes.length.toLong())

    private var checkResult: UpdateCheckResult = UpdateCheckResult.Available(info)
    private var canInstall = true
    private var checksumText: String? = "$apkHash  kattappa-0.2.0.apk\n"
    private var archiveSigner = ourKey
    private val store = InMemoryEtagStore()

    private val downloader = FakeDownloader()
    private val installer = FakeInstaller()

    private fun manager(configured: Boolean = true) = UpdateManager(
        checker = { checkResult },
        downloader = downloader,
        verifier = ApkVerifier { ApkInfo("com.kattappa.assistant", 200, setOf(archiveSigner)) },
        installer = installer,
        installedApp = { InstalledApp("com.kattappa.assistant", 100, setOf(ourKey)) },
        canInstall = { canInstall },
        cacheDir = tmp.root,
        config = UpdateConfig(if (configured) "owner/repo" else "", "https://api.test", "0.1.0", 100, null),
        store = store,
        clock = { 1_000L },
    )

    @Test fun notConfigured_isNotConfigured() = runTest {
        val m = manager(configured = false)
        assertThat(m.state.value).isEqualTo(UpdateUiState.NotConfigured)
        m.checkNow()
        assertThat(m.state.value).isEqualTo(UpdateUiState.NotConfigured)
    }

    @Test fun startsIdle_withStoredLastChecked() = runTest {
        store.lastCheckedMillis = 500L
        val m = manager()
        m.loadLastChecked()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Idle(500L))
    }

    @Test fun check_available() = runTest {
        val m = manager()
        m.checkNow()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Available(info))
        assertThat(store.lastCheckedMillis).isEqualTo(1_000L)
    }

    @Test fun check_upToDate_recordsTime() = runTest {
        checkResult = UpdateCheckResult.UpToDate
        val m = manager()
        m.checkNow()
        assertThat(m.state.value).isEqualTo(UpdateUiState.UpToDate(1_000L))
    }

    @Test fun check_failed_keepsReason() = runTest {
        checkResult = UpdateCheckResult.Failed("No connection to GitHub.")
        val m = manager()
        m.checkNow()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Failed("No connection to GitHub."))
    }

    @Test fun install_withoutPermission_asksForIt_andDoesNotDownload() = runTest {
        canInstall = false
        val m = manager()
        m.checkNow()
        m.downloadAndInstall()
        assertThat(m.state.value).isEqualTo(UpdateUiState.NeedsInstallPermission)
        assertThat(downloader.downloads).isEqualTo(0)
    }

    @Test fun install_beforeAnUpdateIsKnown_doesNothing() = runTest {
        val m = manager()
        m.downloadAndInstall()
        assertThat(downloader.downloads).isEqualTo(0)
    }

    @Test fun hashMismatch_failsAndInstallsNothing() = runTest {
        checksumText = "0".repeat(64)
        val m = manager()
        m.checkNow()
        m.downloadAndInstall()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Failed("Downloaded file is corrupted. Nothing was installed."))
        assertThat(installer.installed).isNull()
        assertThat(File(tmp.root, "kattappa-0.2.0.apk").exists()).isFalse()
    }

    @Test fun unreadableChecksum_fails() = runTest {
        checksumText = "not a hash"
        val m = manager()
        m.checkNow()
        m.downloadAndInstall()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Failed("The release checksum is unreadable. Nothing was installed."))
    }

    @Test fun signatureMismatch_failsAndInstallsNothing() = runTest {
        archiveSigner = "b".repeat(64)
        val m = manager()
        m.checkNow()
        m.downloadAndInstall()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Failed("Update is not signed by KATTAPPA's key. Nothing was installed."))
        assertThat(installer.installed).isNull()
    }

    @Test fun happyPath_endsInstalling_andInstallerGotTheFile() = runTest {
        val m = manager()
        m.checkNow()
        m.downloadAndInstall()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Installing)
        assertThat(installer.installed?.readText()).isEqualTo(apkBytes)
    }

    @Test fun userCancelsSystemPrompt_reportsFailure() = runTest {
        installer.outcomes = listOf(InstallOutcome.NeedsUserAction, InstallOutcome.Failed("Install cancelled."))
        val m = manager()
        m.checkNow()
        m.downloadAndInstall()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Failed("Install cancelled. Nothing was installed."))
    }

    @Test fun leavingSettingsDuringDownload_restoresAvailable() = runTest {
        downloader.hang = true
        val m = manager()
        m.checkNow()
        val job = launch { m.downloadAndInstall() }
        advanceUntilIdle()
        assertThat(m.state.value).isInstanceOf(UpdateUiState.Downloading::class.java)
        job.cancel()
        advanceUntilIdle()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Available(info))
    }

    @Test fun leavingSettingsDuringInstallPrompt_restoresAvailable() = runTest {
        installer.hangAfterPrompt = true
        val m = manager()
        m.checkNow()
        val job = launch { m.downloadAndInstall() }
        advanceUntilIdle()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Installing)
        job.cancel()
        advanceUntilIdle()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Available(info))
        // and the owner can try again
        installer.hangAfterPrompt = false
        m.downloadAndInstall()
        assertThat(m.state.value).isEqualTo(UpdateUiState.Installing)
    }

    private inner class FakeDownloader : Downloader {
        var downloads = 0
        var hang = false
        override suspend fun download(url: String, dest: File, expectedSize: Long, onProgress: (Float) -> Unit): DownloadResult {
            downloads++
            if (hang) {
                onProgress(0.4f)
                awaitCancellation()
            }
            dest.parentFile?.mkdirs()
            dest.writeText(apkBytes)
            onProgress(1f)
            return DownloadResult.Ok(dest)
        }
        override suspend fun fetchText(url: String): String? = checksumText
    }

    private class FakeInstaller : InstallerGateway {
        var installed: File? = null
        var outcomes: List<InstallOutcome> = listOf(InstallOutcome.NeedsUserAction)
        var hangAfterPrompt = false
        override fun install(apk: File): Flow<InstallOutcome> {
            installed = apk
            if (hangAfterPrompt) {
                return flow {
                    emit(InstallOutcome.NeedsUserAction)
                    awaitCancellation()
                }
            }
            return flowOf(*outcomes.toTypedArray())
        }
    }
}
