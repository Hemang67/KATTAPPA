package com.kattappa.assistant.wakeword

import android.app.Activity
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.AssistantOverlayActivity
import com.kattappa.assistant.HomeActivity
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppVisibilityTest {
    private val visibility = AppVisibility()

    private fun <T : Activity> activity(type: Class<T>): T = Robolectric.buildActivity(type).get()

    @Test fun nothingResumed_isNone() {
        assertThat(visibility.foreground()).isEqualTo(Foreground.None)
    }

    @Test fun homeResumed_isHome_andPausedIsNoneAgain() {
        val home = activity(HomeActivity::class.java)
        visibility.onActivityResumed(home)
        assertThat(visibility.foreground()).isEqualTo(Foreground.Home)
        visibility.onActivityPaused(home)
        assertThat(visibility.foreground()).isEqualTo(Foreground.None)
    }

    @Test fun theOverlayWinsOverHome() {
        val home = activity(HomeActivity::class.java)
        val overlay = activity(AssistantOverlayActivity::class.java)
        visibility.onActivityResumed(home)
        visibility.onActivityResumed(overlay)
        assertThat(visibility.foreground()).isEqualTo(Foreground.Overlay)
        visibility.onActivityPaused(overlay)
        assertThat(visibility.foreground()).isEqualTo(Foreground.Home)
    }

    @Test fun otherActivities_areNotCounted() {
        visibility.onActivityResumed(Robolectric.buildActivity(Activity::class.java).get())
        assertThat(visibility.foreground()).isEqualTo(Foreground.None)
    }
}
