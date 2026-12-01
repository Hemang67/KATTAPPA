package com.kattappa.assistant.core.designsystem

import android.graphics.Bitmap
import android.graphics.Canvas
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.HomeTheme
import com.kattappa.assistant.core.common.LockTheme
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.PlaceholderPainter
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.painterFor
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Every theme must survive every core state at tiny, phone and large sizes, and must actually move. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ThemePaintersTest {
    private val sizes = listOf(1 to 1, 360 to 640, 1080 to 2340, 1600 to 3200)
    private val times = listOf(0f, 1.3f, 600f)

    private fun render(theme: HomeTheme, w: Int, h: Int, t: Float, state: CoreState, level: Float = 0.5f): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        painterFor(theme).draw(Canvas(bitmap), w.toFloat(), h.toFloat(), t, ThemeFrame(state, level))
        return bitmap
    }

    private fun Bitmap.hasContent(): Boolean {
        for (x in 0 until width step maxOf(1, width / 16)) for (y in 0 until height step maxOf(1, height / 16)) {
            if ((getPixel(x, y) ushr 24) != 0) return true
        }
        return false
    }

    @Test fun everyTheme_everyState_everySize_drawsWithoutThrowing() {
        for (theme in HomeTheme.entries) for (state in CoreState.entries) for ((w, h) in sizes) for (t in times) {
            val bitmap = render(theme, w, h, t, state, level = if (t > 1f) 1f else 0f)
            assertThat(bitmap.hasContent()).isTrue()
            bitmap.recycle()
        }
    }

    @Test fun levelOutsideZeroToOne_isHarmless() {
        for (theme in HomeTheme.entries) {
            render(theme, 360, 640, 1.3f, CoreState.Listening, level = -4f).recycle()
            render(theme, 360, 640, 1.3f, CoreState.Listening, level = 9f).recycle()
            render(theme, 360, 640, 1.3f, CoreState.Listening, level = Float.NaN).recycle()
        }
    }

    @Test fun everyTheme_animates() {
        for (theme in HomeTheme.entries) {
            val a = render(theme, 360, 640, 0f, CoreState.Idle)
            val b = render(theme, 360, 640, 1.3f, CoreState.Idle)
            assertThat(a.sameAs(b)).isFalse()
        }
    }

    @Test fun reactorCore_isItsOwnPainter() {
        assertThat(painterFor(HomeTheme.ReactorCore)).isNotSameInstanceAs(PlaceholderPainter)
    }

    @Test fun everyThemeExceptTheDefault_isItsOwnPainter() {
        for (theme in HomeTheme.entries) assertThat(painterFor(theme)).isNotSameInstanceAs(PlaceholderPainter)
    }

    @Test fun sevenThemes_sevenDifferentPainters() {
        assertThat(HomeTheme.entries.map { painterFor(it) }.toSet()).hasSize(7)
    }

    // ---- the lock-screen themes

    private fun renderLock(theme: LockTheme, w: Int, h: Int, t: Float): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        painterFor(theme).draw(Canvas(bitmap), w.toFloat(), h.toFloat(), t, ThemeFrame(CoreState.Idle, 0f))
        return bitmap
    }

    @Test fun everyLockTheme_everySize_everyTime_drawsWithoutThrowing() {
        for (theme in LockTheme.entries) for ((w, h) in sizes) for (t in times) {
            val bitmap = renderLock(theme, w, h, t)
            assertThat(bitmap.hasContent()).isTrue()
            bitmap.recycle()
        }
    }

    @Test fun everyLockTheme_animates() {
        for (theme in LockTheme.entries) {
            assertThat(renderLock(theme, 360, 640, 0f).sameAs(renderLock(theme, 360, 640, 1.3f))).isFalse()
        }
    }

    @Test fun sixLockThemes_sixDifferentPainters() {
        assertThat(LockTheme.entries.map { painterFor(it) }.toSet()).hasSize(6)
        for (theme in LockTheme.entries) assertThat(painterFor(theme)).isNotSameInstanceAs(PlaceholderPainter)
    }

    /** Android draws the clock and date at the top of the lock screen: nothing bright may sit there. */
    @Test fun lockThemes_keepTheTopOfTheScreenCalm_forTheClock() {
        for (theme in LockTheme.entries) for (t in listOf(0f, 1.3f, 6f)) {
            val bitmap = renderLock(theme, 360, 640, t)
            var bright = 0
            var total = 0
            for (x in 0 until bitmap.width step 2) for (y in 0 until (bitmap.height * 0.25f).toInt() step 2) {
                total++
                val p = bitmap.getPixel(x, y)
                if (maxOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF) > 140) bright++
            }
            assertThat(bright.toFloat() / total).isAtMost(0.03f)
            bitmap.recycle()
        }
    }
}
