package com.kattappa.assistant.core.designsystem

import android.provider.Settings
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.designsystem.component.ThemedBackground
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ThemedBackgroundTest {
    @get:Rule val compose = createComposeRule()

    private val times = mutableListOf<Float>()
    private val painter = ThemePainter { _, _, _, t, _ -> times += t }

    private fun animationsOff(off: Boolean) {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, if (off) 0f else 1f)
    }

    @Test fun reducedMotion_drawsOnlyTheStillFrame_atTimeZero() {
        animationsOff(true)
        compose.mainClock.autoAdvance = false
        compose.setContent { ThemedBackground(painter, CoreState.Idle, 0f) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.onRoot().captureToImage()
        assertThat(times).isNotEmpty()
        assertThat(times.toSet()).containsExactly(0f)
    }

    @Test fun animationsOn_theTimeMovesForward() {
        animationsOff(false)
        compose.mainClock.autoAdvance = false
        compose.setContent { ThemedBackground(painter, CoreState.Idle, 0f) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onRoot().captureToImage()
        assertThat(times.max()).isGreaterThan(0f)
    }
}
