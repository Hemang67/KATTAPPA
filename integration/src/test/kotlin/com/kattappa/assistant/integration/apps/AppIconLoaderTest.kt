package com.kattappa.assistant.integration.apps

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppIconLoaderTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun anAppThatIsNotInstalled_hasNoIcon_notACrash() = runTest {
        val loader = AndroidAppIconLoader(context)
        assertThat(loader.icon("not.installed.app", "not.installed.app.Main")).isNull()
    }

    @Test fun theFunInterfaceCanBeFaked_forTests() = runTest {
        val loader = AppIconLoader { _, _ -> null }
        assertThat(loader.icon("a", "b")).isNull()
    }
}
