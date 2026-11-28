package com.kattappa.assistant.voice.wakeword

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf

/** Robolectric cannot record audio; this covers what can be checked without a microphone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidAudioSourceTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test fun start_withoutThePermission_fails_andNothingIsOpened() {
        shadowOf(app).denyPermissions(android.Manifest.permission.RECORD_AUDIO)
        val source = AndroidAudioSource(app)
        assertThat(source.start()).isFalse()
        assertThat(source.silenced).isFalse()
        assertThat(source.read(ShortArray(1_600))).isEqualTo(-1)
    }

    @Test fun close_withoutStart_isSafe_andRepeatable() {
        val source = AndroidAudioSource(app)
        source.close()
        source.close()
    }
}
