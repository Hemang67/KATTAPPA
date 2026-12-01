package com.kattappa.assistant.integration.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.provider.MediaStore
import android.telecom.TelecomManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.command.AppEntry
import com.kattappa.assistant.domain.command.DefaultAppKind
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LauncherAppCatalogTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val pm = shadowOf(context.packageManager)
    private var now = 0L
    private val catalog = LauncherAppCatalog(context) { now }

    private fun install(pkg: String, activity: String, label: String, launcher: Boolean = true) {
        val app = ApplicationInfo().apply { packageName = pkg; name = pkg }
        pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = app })
        val info = ActivityInfo().apply {
            packageName = pkg
            name = activity
            nonLocalizedLabel = label
            applicationInfo = app
            exported = true
        }
        pm.addOrUpdateActivity(info)
        if (launcher) {
            pm.addIntentFilterForActivity(
                ComponentName(pkg, activity),
                IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
            )
        }
    }

    @Test fun listsLaunchableApps_sortedByLabel() = runTest {
        install("com.whatsapp", "com.whatsapp.Main", "WhatsApp")
        install("com.android.camera", "com.android.camera.Main", "Camera")
        val apps = catalog.apps()
        assertThat(apps.filter { it.packageName != context.packageName }).containsExactly(
            AppEntry("Camera", "com.android.camera", "com.android.camera.Main"),
            AppEntry("WhatsApp", "com.whatsapp", "com.whatsapp.Main"),
        ).inOrder()
    }

    @Test fun activitiesWithoutALauncherEntry_areNotListed() = runTest {
        install("com.example.hidden", "com.example.hidden.Main", "Hidden", launcher = false)
        assertThat(catalog.apps().map { it.packageName }).doesNotContain("com.example.hidden")
    }

    @Test fun kattappaItself_isListed() = runTest {
        install(context.packageName, "${context.packageName}.HomeActivity", "KATTAPPA")
        assertThat(catalog.apps()).contains(AppEntry("KATTAPPA", context.packageName, "${context.packageName}.HomeActivity"))
    }

    @Test fun resultIsCached_untilItExpires() = runTest {
        install("com.whatsapp", "com.whatsapp.Main", "WhatsApp")
        assertThat(catalog.apps().map { it.label }).containsExactly("WhatsApp")
        install("com.android.camera", "com.android.camera.Main", "Camera")
        now = 30_000
        assertThat(catalog.apps().map { it.label }).containsExactly("WhatsApp")
        now = 61_000
        assertThat(catalog.apps().map { it.label }).containsExactly("Camera", "WhatsApp").inOrder()
    }

    @Test fun invalidate_forgetsTheCache() = runTest {
        install("com.whatsapp", "com.whatsapp.Main", "WhatsApp")
        catalog.apps()
        install("com.android.camera", "com.android.camera.Main", "Camera")
        catalog.invalidate()
        assertThat(catalog.apps().map { it.label }).containsExactly("Camera", "WhatsApp").inOrder()
    }

    @Suppress("DEPRECATION") // Robolectric's only hook for setting the default dialer
    @Test fun defaultDialer_isTheAppHoldingTheRole() = runTest {
        install("com.google.android.dialer", "dial.Main", "Phone by Google")
        shadowOf(context.getSystemService(TelecomManager::class.java)).setDefaultDialer("com.google.android.dialer")
        assertThat(catalog.defaultApp(DefaultAppKind.Phone)?.label).isEqualTo("Phone by Google")
    }

    @Test fun noDefaultDialerInTheList_isNull() = runTest {
        install("com.whatsapp", "com.whatsapp.Main", "WhatsApp")
        assertThat(catalog.defaultApp(DefaultAppKind.Phone)).isNull()
    }

    @Test fun defaultCamera_isWhoeverHandlesImageCapture() = runTest {
        install("com.google.android.GoogleCamera", "cam.Main", "Camera")
        val component = ComponentName("com.google.android.GoogleCamera", "cam.Main")
        pm.addIntentFilterForActivity(
            component,
            IntentFilter(MediaStore.ACTION_IMAGE_CAPTURE).apply { addCategory(Intent.CATEGORY_DEFAULT) },
        )
        assertThat(catalog.defaultApp(DefaultAppKind.Messages)).isNull()
        assertThat(catalog.defaultApp(DefaultAppKind.Camera)?.packageName).isEqualTo("com.google.android.GoogleCamera")
    }
}
