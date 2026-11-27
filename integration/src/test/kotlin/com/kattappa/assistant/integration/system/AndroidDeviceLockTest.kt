package com.kattappa.assistant.integration.system

import android.app.KeyguardManager
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidDeviceLockTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val keyguard = shadowOf(context.getSystemService(KeyguardManager::class.java))

    @Test fun unlocked_isNotLocked() {
        keyguard.setIsDeviceLocked(false)
        assertThat(AndroidDeviceLock(context).isLocked()).isFalse()
    }

    @Test fun locked_isLocked() {
        keyguard.setIsDeviceLocked(true)
        assertThat(AndroidDeviceLock(context).isLocked()).isTrue()
    }
}
