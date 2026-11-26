package com.kattappa.assistant.integration.system

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** minSdk is 31: package lookups must not use Android 13-only APIs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class AndroidPackageCheckerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun ownPackage_isInstalled_onAndroid12() =
        assertThat(AndroidPackageChecker(context).isInstalled(context.packageName)).isTrue()

    @Test fun missingPackage_isNotInstalled_onAndroid12() =
        assertThat(AndroidPackageChecker(context).isInstalled("com.example.not.installed")).isFalse()
}
