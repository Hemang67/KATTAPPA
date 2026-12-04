package com.kattappa.assistant.core.designsystem

import android.provider.Settings
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.designsystem.component.ThemedBackground
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.component.runThemeFrames
import com.kattappa.assistant.core.designsystem.theme.ThemeFramePace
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

    // ---- battery: the animation does not redraw at the screen's full rate

    private fun framesPerSecond(state: CoreState): Float {
        animationsOff(false)
        compose.mainClock.autoAdvance = false
        var frames = 0
        compose.setContent { androidx.compose.runtime.LaunchedEffect(Unit) { runThemeFrames({ state }) { frames++ } } }
        compose.mainClock.advanceTimeByFrame()
        frames = 0
        val start = compose.mainClock.currentTime
        repeat(250) { compose.mainClock.advanceTimeByFrame() } // about four seconds of 16 ms frames (a 60 Hz screen)
        return frames * 1000f / (compose.mainClock.currentTime - start)
    }

    @Test fun anIdleScreen_redrawsAtAFewDozenFramesASecond_notAtTheScreensRate() {
        assertThat(framesPerSecond(CoreState.Idle)).isAtMost(ThemeFramePace.fps(CoreState.Idle) + 2f)
    }

    @Test fun whileListening_itRedrawsMoreOften_butStillNotAtTheScreensRate() {
        val fps = framesPerSecond(CoreState.Listening)
        assertThat(fps).isGreaterThan(ThemeFramePace.fps(CoreState.Idle) + 5f)
        assertThat(fps).isAtMost(ThemeFramePace.fps(CoreState.Listening) + 3f)
    }

    @Test fun itNeverStops_somethingIsAlwaysDrawnAFewTimesASecond() {
        assertThat(framesPerSecond(CoreState.Idle)).isAtLeast(ThemeFramePace.fps(CoreState.Idle) - 6f)
    }

    @Test fun listening_isPacedFasterThanIdle_butStillBelowTheScreensRate() {
        assertThat(ThemeFramePace.fps(CoreState.Listening)).isGreaterThan(ThemeFramePace.fps(CoreState.Idle))
        assertThat(ThemeFramePace.fps(CoreState.Listening)).isAtMost(48f)
        assertThat(ThemeFramePace.fps(CoreState.Idle)).isAtMost(30f)
    }

    @Test fun everyStateHasAPace_thatIsPositive() {
        for (state in CoreState.entries) assertThat(ThemeFramePace.fps(state)).isGreaterThan(5f)
    }
}
