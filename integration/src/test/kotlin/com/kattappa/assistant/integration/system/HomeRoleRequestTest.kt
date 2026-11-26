package com.kattappa.assistant.integration.system

import android.app.role.RoleManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Android's "set default Home app" dialog closes immediately unless it is started for a result
 * (it identifies the requesting app from the caller). Found on the emulator, 2026-11-26.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HomeRoleRequestTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun homeRoleRequest_isStartedForResult() {
        var request: (() -> Unit)? = null
        compose.setContent { request = rememberHomeRoleRequest(onResult = {}) }
        compose.runOnUiThread { request!!.invoke() }
        val started = shadowOf(compose.activity).nextStartedActivityForResult
        assertThat(started).isNotNull()
        // startActivity() is recorded with requestCode -1; only a launch for a result carries a real code.
        assertThat(started.requestCode).isAtLeast(0)
        assertThat(started.intent.action).isEqualTo("android.app.role.action.REQUEST_ROLE")
        assertThat(started.intent.getStringExtra(Intent_EXTRA_ROLE_NAME)).isEqualTo(RoleManager.ROLE_HOME)
    }

    private companion object {
        const val Intent_EXTRA_ROLE_NAME = "android.intent.extra.ROLE_NAME"
    }
}
