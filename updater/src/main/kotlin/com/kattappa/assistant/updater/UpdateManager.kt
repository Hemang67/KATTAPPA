package com.kattappa.assistant.updater

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

sealed interface UpdateUiState {
    data object NotConfigured : UpdateUiState
    data class Idle(val lastCheckedMillis: Long?) : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val lastCheckedMillis: Long) : UpdateUiState
    data class Available(val info: UpdateInfo) : UpdateUiState
    data class Downloading(val progress: Float) : UpdateUiState
    data object Verifying : UpdateUiState
    data object Installing : UpdateUiState
    data object NeedsInstallPermission : UpdateUiState
    data class Failed(val reason: String) : UpdateUiState
}

fun interface UpdateCheck {
    suspend fun check(): UpdateCheckResult
}

/** What screens need from the updater. */
interface UpdateController {
    val state: StateFlow<UpdateUiState>
    suspend fun loadLastChecked()
    suspend fun checkNow()
    suspend fun downloadAndInstall()
}

/**
 * The updater's single state machine: check → download → verify → install.
 * Every failure says what happened and that nothing was installed.
 */
class UpdateManager(
    private val checker: UpdateCheck,
    private val downloader: Downloader,
    private val verifier: ApkVerifier,
    private val installer: InstallerGateway,
    private val installedApp: () -> InstalledApp,
    private val canInstall: () -> Boolean,
    private val cacheDir: File,
    private val config: UpdateConfig,
    private val store: EtagStore,
    private val clock: () -> Long,
) : UpdateController {
    private val mutable = MutableStateFlow<UpdateUiState>(
        if (config.isConfigured) UpdateUiState.Idle(null) else UpdateUiState.NotConfigured,
    )
    override val state: StateFlow<UpdateUiState> = mutable.asStateFlow()

    /** Last available update; survives a permission detour so "Install" still works afterwards. */
    private var pending: UpdateInfo? = null
    private val busy = Mutex()

    /** Shows when the last check happened, if nothing else is going on. */
    override suspend fun loadLastChecked() {
        val current = mutable.value
        if (current is UpdateUiState.Idle && current.lastCheckedMillis == null) {
            mutable.value = UpdateUiState.Idle(store.lastChecked())
        }
    }

    override suspend fun checkNow() {
        if (!config.isConfigured) {
            mutable.value = UpdateUiState.NotConfigured
            return
        }
        if (busy.isLocked) return
        busy.withLock {
            mutable.value = UpdateUiState.Checking
            val result = checker.check()
            val now = clock()
            mutable.value = when (result) {
                UpdateCheckResult.NotConfigured -> UpdateUiState.NotConfigured
                UpdateCheckResult.UpToDate -> UpdateUiState.UpToDate(now).also { pending = null }
                is UpdateCheckResult.Available -> UpdateUiState.Available(result.info).also { pending = result.info }
                is UpdateCheckResult.Failed -> UpdateUiState.Failed(result.reason)
            }
            if (result !is UpdateCheckResult.Failed) store.setLastChecked(now)
        }
    }

    override suspend fun downloadAndInstall() {
        val info = pending ?: return
        if (busy.isLocked) return
        busy.withLock {
            if (!canInstall()) {
                mutable.value = UpdateUiState.NeedsInstallPermission
                return
            }
            val apk = File(cacheDir, "kattappa-${info.version}.apk")
            try {
                downloadVerifyInstall(info, apk)
            } catch (e: CancellationException) {
                // The owner left Settings mid-way: the update is still available, nothing was installed.
                apk.delete()
                mutable.value = UpdateUiState.Available(info)
                throw e
            }
        }
    }

    private suspend fun downloadVerifyInstall(info: UpdateInfo, apk: File) {
        mutable.value = UpdateUiState.Downloading(0f)
        val checksum = downloader.fetchText(info.sha256Url)
            ?: return fail("Could not download the checksum. Nothing was installed.")
        val expected = Sha256.parseChecksumFile(checksum)
            ?: return fail("The release checksum is unreadable. Nothing was installed.")

        val downloaded = downloader.download(info.apkUrl, apk, info.apkSizeBytes) { progress ->
            mutable.value = UpdateUiState.Downloading(progress)
        }
        if (downloaded is DownloadResult.Failed) return fail("${downloaded.reason} Nothing was installed.")

        mutable.value = UpdateUiState.Verifying
        val verdict = verifier.verify(apk, expected, installedApp(), config.pinnedCertSha256)
        if (verdict != VerifyResult.Ok) {
            apk.delete()
            return fail(reasonFor(verdict))
        }

        mutable.value = UpdateUiState.Installing
        installer.install(apk).collect { outcome ->
            when (outcome) {
                // Success: Android replaces and restarts the app. NeedsUserAction: its prompt is up.
                InstallOutcome.Success, InstallOutcome.NeedsUserAction -> mutable.value = UpdateUiState.Installing
                is InstallOutcome.Failed -> {
                    apk.delete()
                    mutable.value = UpdateUiState.Failed("${outcome.reason} Nothing was installed.")
                }
            }
        }
    }

    private fun fail(reason: String) {
        mutable.value = UpdateUiState.Failed(reason)
    }

    private fun reasonFor(verdict: VerifyResult): String = when (verdict) {
        VerifyResult.HashMismatch -> "Downloaded file is corrupted. Nothing was installed."
        VerifyResult.Unreadable -> "Downloaded file is not a valid app. Nothing was installed."
        VerifyResult.WrongPackage -> "Downloaded app is not KATTAPPA. Nothing was installed."
        VerifyResult.NotNewer -> "Downloaded app is not newer than this version. Nothing was installed."
        VerifyResult.SignatureMismatch -> "Update is not signed by KATTAPPA's key. Nothing was installed."
        VerifyResult.Ok -> error("not a failure")
    }
}
