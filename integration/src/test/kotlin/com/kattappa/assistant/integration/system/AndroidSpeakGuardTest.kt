package com.kattappa.assistant.integration.system

import android.app.Application
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidSpeakGuardTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val audio = context.getSystemService(AudioManager::class.java)
    private val guard = AndroidSpeakGuard(context)

    @Test fun normalRinger_isNormal() {
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        assertThat(guard.ringerNormal()).isTrue()
    }

    @Test fun silentAndVibrate_areNotNormal() {
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        assertThat(guard.ringerNormal()).isFalse()
        audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        assertThat(guard.ringerNormal()).isFalse()
    }

    @Test fun noCall_isNotInCall() {
        audio.mode = AudioManager.MODE_NORMAL
        assertThat(guard.inCall()).isFalse()
    }

    @Test fun callAndVoipAndRinging_areInCall() {
        for (mode in listOf(AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE)) {
            audio.mode = mode
            assertThat(guard.inCall()).isTrue()
        }
        assertThat(shadowOf(audio)).isNotNull()
    }
}
