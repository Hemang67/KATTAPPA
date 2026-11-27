package com.kattappa.assistant.integration.system

import android.Manifest
import android.app.Application
import android.app.role.RoleManager
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.AssistantFeature
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Each requirement is the real state of the phone right now, never a stored flag. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeatureRequirementsReaderTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private var modelInstalled = false
    private val reader = FeatureRequirementsReader(context) { modelInstalled }

    @Test fun calendar_followsThePermission() {
        assertThat(reader.isMet(AssistantFeature.Calendar)).isFalse()
        shadowOf(context).grantPermissions(Manifest.permission.READ_CALENDAR)
        assertThat(reader.isMet(AssistantFeature.Calendar)).isTrue()
        shadowOf(context).denyPermissions(Manifest.permission.READ_CALENDAR)
        assertThat(reader.isMet(AssistantFeature.Calendar)).isFalse()
    }

    @Test fun notifications_followsNotificationAccess() {
        assertThat(reader.isMet(AssistantFeature.Notifications)).isFalse()
        Settings.Secure.putString(
            context.contentResolver,
            "enabled_notification_listeners",
            "com.other/com.other.Listener:${context.packageName}/${context.packageName}.SomeListener",
        )
        assertThat(reader.isMet(AssistantFeature.Notifications)).isTrue()
        Settings.Secure.putString(context.contentResolver, "enabled_notification_listeners", "com.other/com.other.Listener")
        assertThat(reader.isMet(AssistantFeature.Notifications)).isFalse()
    }

    @Test fun powerButton_followsTheAssistantRole() {
        val roles = shadowOf(context.getSystemService(RoleManager::class.java))
        assertThat(reader.isMet(AssistantFeature.PowerButton)).isFalse()
        roles.addAvailableRole(RoleManager.ROLE_ASSISTANT)
        roles.addHeldRole(RoleManager.ROLE_ASSISTANT)
        assertThat(reader.isMet(AssistantFeature.PowerButton)).isTrue()
        roles.removeHeldRole(RoleManager.ROLE_ASSISTANT)
        assertThat(reader.isMet(AssistantFeature.PowerButton)).isFalse()
    }

    @Test fun briefing_onAndroid13Plus_needsThePostNotificationsPermission() {
        assertThat(reader.isMet(AssistantFeature.Briefing)).isFalse()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertThat(reader.isMet(AssistantFeature.Briefing)).isTrue()
    }

    @Test @Config(sdk = [31]) fun briefing_onAndroid12_needsNothing() {
        assertThat(FeatureRequirementsReader(ApplicationProvider.getApplicationContext<Context>()).isMet(AssistantFeature.Briefing)).isTrue()
    }

    @Test fun weather_needsNothingHere_theSavedPlaceIsCheckedWhereTheGateIsWired() {
        assertThat(reader.isMet(AssistantFeature.Weather)).isTrue()
    }

    @Test fun wakeWord_needsTheRole_theMicrophone_notifications_andTheModel_eachOneMatters() {
        val roles = shadowOf(context.getSystemService(RoleManager::class.java))
        fun grantAll() {
            roles.addAvailableRole(RoleManager.ROLE_ASSISTANT)
            roles.addHeldRole(RoleManager.ROLE_ASSISTANT)
            shadowOf(context).grantPermissions(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
            modelInstalled = true
        }
        assertThat(reader.isMet(AssistantFeature.WakeWord)).isFalse()
        grantAll()
        assertThat(reader.isMet(AssistantFeature.WakeWord)).isTrue()
        roles.removeHeldRole(RoleManager.ROLE_ASSISTANT)
        assertThat(reader.isMet(AssistantFeature.WakeWord)).isFalse()
        grantAll()
        shadowOf(context).denyPermissions(Manifest.permission.RECORD_AUDIO)
        assertThat(reader.isMet(AssistantFeature.WakeWord)).isFalse()
        grantAll()
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertThat(reader.isMet(AssistantFeature.WakeWord)).isFalse()
        grantAll()
        modelInstalled = false
        assertThat(reader.isMet(AssistantFeature.WakeWord)).isFalse()
    }
}
