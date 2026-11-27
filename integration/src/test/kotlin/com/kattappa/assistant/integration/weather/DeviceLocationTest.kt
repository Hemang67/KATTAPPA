package com.kattappa.assistant.integration.weather

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DeviceLocationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun withoutThePermission_isNull() = runTest {
        assertThat(AndroidDeviceLocation(context).coarse()).isNull()
    }

    @Test fun withThePermissionButNoFix_isNull_notACrash() = runTest {
        shadowOf(context).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertThat(AndroidDeviceLocation(context).coarse()).isNull()
    }

    @Test fun aPhoneWithNoLocationService_isNull() = runTest {
        shadowOf(context).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val noService = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? = null
        }
        assertThat(AndroidDeviceLocation(noService).coarse()).isNull()
    }
}
