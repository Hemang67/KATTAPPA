package com.kattappa.assistant.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** minSdk is 31: the updater's Android calls must work on Android 12 too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class Android12CompatTest {
    @get:Rule val tmp = TemporaryFolder()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun readInstalledApp_onAndroid12() {
        assertThat(readInstalledApp(context).packageName).isEqualTo(context.packageName)
    }

    @Test fun apkInfoReader_notAnApk_isNull_onAndroid12() {
        val notApk = tmp.newFile("x.apk").apply { writeText("not an apk") }
        assertThat(AndroidApkInfoReader(context).read(notApk)).isNull()
    }

    @Test fun receiver_pendingUserAction_launchesConfirmScreen_onAndroid12() = runTest(UnconfinedTestDispatcher()) {
        var received: InstallEvent? = null
        val job = launch { received = InstallEvents.events.first { it.sessionId == 42 } }
        val confirm = Intent("android.content.pm.action.CONFIRM_INSTALL")
        val status = Intent()
            .putExtra(PackageInstaller.EXTRA_SESSION_ID, 42)
            .putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_PENDING_USER_ACTION)
            .putExtra(Intent.EXTRA_INTENT, confirm)
        InstallResultReceiver().onReceive(context, status)
        job.join()
        assertThat(received?.outcome).isEqualTo(InstallOutcome.NeedsUserAction)
        val started = shadowOf(context as android.app.Application).nextStartedActivity
        assertThat(started.action).isEqualTo("android.content.pm.action.CONFIRM_INSTALL")
        assertThat(started.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
    }
}
