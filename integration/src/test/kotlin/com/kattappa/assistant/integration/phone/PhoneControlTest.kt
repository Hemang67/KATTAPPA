package com.kattappa.assistant.integration.phone

import android.accessibilityservice.AccessibilityService
import android.app.Application
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhoneControlTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val performed = mutableListOf<Int>()
    private val performer = GlobalActionPerformer { action -> performed += action; true }

    @After fun tearDown() = PhoneControlRegistry.unregister(performer)

    @Test fun withNoService_everyCallFails_andNothingIsConnected() {
        assertThat(PhoneControlRegistry.isConnected()).isFalse()
        assertThat(PhoneControlRegistry.lockScreen()).isFalse()
        assertThat(PhoneControlRegistry.screenshot()).isFalse()
        assertThat(PhoneControlRegistry.notifications()).isFalse()
        assertThat(PhoneControlRegistry.quickSettings()).isFalse()
    }

    @Test fun eachCall_pressesTheRightAndroidButton() {
        PhoneControlRegistry.register(performer)
        assertThat(PhoneControlRegistry.isConnected()).isTrue()
        assertThat(PhoneControlRegistry.lockScreen()).isTrue()
        assertThat(PhoneControlRegistry.screenshot()).isTrue()
        assertThat(PhoneControlRegistry.notifications()).isTrue()
        assertThat(PhoneControlRegistry.quickSettings()).isTrue()
        assertThat(performed).containsExactly(
            AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN,
            AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT,
            AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
            AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS,
        ).inOrder()
    }

    @Test fun unregistering_disconnects() {
        PhoneControlRegistry.register(performer)
        PhoneControlRegistry.unregister(performer)
        assertThat(PhoneControlRegistry.isConnected()).isFalse()
        assertThat(PhoneControlRegistry.lockScreen()).isFalse()
    }

    @Test fun anotherServiceUnregistering_doesNotDisconnectTheCurrentOne() {
        PhoneControlRegistry.register(performer)
        PhoneControlRegistry.unregister(GlobalActionPerformer { true })
        assertThat(PhoneControlRegistry.isConnected()).isTrue()
    }

    @Test fun aRefusedAction_isReportedAsFalse() {
        val refusing = GlobalActionPerformer { false }
        PhoneControlRegistry.register(refusing)
        assertThat(PhoneControlRegistry.lockScreen()).isFalse()
        PhoneControlRegistry.unregister(refusing)
    }

    // ---- is the service switched on in Android's Accessibility screen?

    private fun enabledServices(value: String?) =
        Settings.Secure.putString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, value)

    private val ours = "${ApplicationProvider.getApplicationContext<Application>().packageName}/$ACCESSIBILITY_SERVICE_CLASS"

    @Test fun enabled_whenOurServiceIsInTheList() {
        enabledServices("com.other/com.other.Service:$ours")
        assertThat(isAccessibilityServiceEnabled(context)).isTrue()
    }

    @Test fun notEnabled_whenAbsent_empty_orOnlyAnotherServiceIsOn() {
        enabledServices(null)
        assertThat(isAccessibilityServiceEnabled(context)).isFalse()
        enabledServices("")
        assertThat(isAccessibilityServiceEnabled(context)).isFalse()
        enabledServices("com.other/com.other.Service")
        assertThat(isAccessibilityServiceEnabled(context)).isFalse()
    }

}
