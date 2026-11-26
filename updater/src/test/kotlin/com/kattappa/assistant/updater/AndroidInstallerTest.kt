package com.kattappa.assistant.updater

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidInstallerTest {
    @get:Rule val tmp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun unreadableApk_failsAndLeavesNoSessionBehind() = runTest {
        val missing = File(tmp.root, "gone.apk")
        val outcomes = AndroidInstallerGateway(context).install(missing).toList()
        assertThat(outcomes).containsExactly(InstallOutcome.Failed("Could not start the installer."))
        assertThat(context.packageManager.packageInstaller.allSessions).isEmpty()
    }

    @Test fun confirmScreenCannotOpen_reportsFailureInsteadOfCrashing() = runTest(UnconfinedTestDispatcher()) {
        val noActivities = object : ContextWrapper(context) {
            override fun startActivity(intent: Intent?) = throw ActivityNotFoundException("no installer UI")
        }
        var received: InstallEvent? = null
        val job = launch { received = InstallEvents.events.first { it.sessionId == 7 } }
        val status = Intent()
            .putExtra(PackageInstaller.EXTRA_SESSION_ID, 7)
            .putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_PENDING_USER_ACTION)
            .putExtra(Intent.EXTRA_INTENT, Intent("android.content.pm.action.CONFIRM_INSTALL"))
        InstallResultReceiver().onReceive(noActivities, status)
        job.join()
        assertThat(received?.outcome).isEqualTo(InstallOutcome.Failed("Android could not show the install confirmation."))
    }
}
