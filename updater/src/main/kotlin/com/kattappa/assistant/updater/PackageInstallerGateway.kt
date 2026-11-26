package com.kattappa.assistant.updater

import android.content.Context
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

sealed interface InstallOutcome {
    data object Success : InstallOutcome
    /** Android is showing its own install confirmation; a final outcome follows. */
    data object NeedsUserAction : InstallOutcome
    data class Failed(val reason: String) : InstallOutcome
}

/** Emits installer outcomes until a final one (anything but [InstallOutcome.NeedsUserAction]). */
interface InstallerGateway {
    fun install(apk: File): Flow<InstallOutcome>
}

/**
 * Installs through a PackageInstaller session. On Android 12+ it asks not to need user action
 * (granted only when KATTAPPA itself installed the current version); Android may still ask.
 */
class AndroidInstallerGateway(private val context: Context) : InstallerGateway {

    override fun install(apk: File): Flow<InstallOutcome> = channelFlow {
        val installer = context.packageManager.packageInstaller
        val sessionId = try {
            withContext(Dispatchers.IO) { createAndWriteSession(installer, apk) }
        } catch (e: IOException) {
            send(InstallOutcome.Failed("Could not start the installer."))
            return@channelFlow
        } catch (e: SecurityException) {
            send(InstallOutcome.Failed("KATTAPPA is not allowed to install updates."))
            return@channelFlow
        }
        val results = launch(start = CoroutineStart.UNDISPATCHED) {
            InstallEvents.events
                .filter { it.sessionId == sessionId }
                .transformWhile { event ->
                    emit(event.outcome)
                    event.outcome is InstallOutcome.NeedsUserAction
                }
                .collect { send(it) }
        }
        try {
            installer.openSession(sessionId).use { session ->
                session.commit(InstallResultReceiver.statusReceiver(context, sessionId))
            }
        } catch (e: IOException) {
            abandon(installer, sessionId)
            results.cancel()
            send(InstallOutcome.Failed("The installer stopped unexpectedly."))
            return@channelFlow
        } catch (e: SecurityException) {
            abandon(installer, sessionId)
            results.cancel()
            send(InstallOutcome.Failed("KATTAPPA is not allowed to install updates."))
            return@channelFlow
        }
        results.join()
    }

    private fun createAndWriteSession(installer: PackageInstaller, apk: File): Int {
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) setRequestUpdateOwnership(true)
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("kattappa.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
            }
        } catch (e: IOException) {
            abandon(installer, sessionId)
            throw e
        } catch (e: SecurityException) {
            abandon(installer, sessionId)
            throw e
        }
        return sessionId
    }

    private fun abandon(installer: PackageInstaller, sessionId: Int) {
        try {
            installer.abandonSession(sessionId)
        } catch (_: SecurityException) {
            // Already gone.
        }
    }
}
