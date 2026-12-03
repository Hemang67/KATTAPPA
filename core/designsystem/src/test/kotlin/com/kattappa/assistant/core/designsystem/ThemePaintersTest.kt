package com.kattappa.assistant.core.designsystem

import android.graphics.Bitmap
import android.graphics.Canvas
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.KattappaLook
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The look must survive every core state at tiny, phone and large sizes, and must actually move. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ThemePaintersTest {
    private val sizes = listOf(1 to 1, 360 to 640, 1080 to 2340, 1600 to 3200)
    private val times = listOf(0f, 1.3f, 600f)

    private fun render(w: Int, h: Int, t: Float, state: CoreState, level: Float = 0.5f): Bitmap {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        KattappaLook.draw(Canvas(bitmap), w.toFloat(), h.toFloat(), t, ThemeFrame(state, level))
        return bitmap
    }

    private fun Bitmap.hasContent(): Boolean {
        for (x in 0 until width step maxOf(1, width / 16)) for (y in 0 until height step maxOf(1, height / 16)) {
            if ((getPixel(x, y) ushr 24) != 0) return true
        }
        return false
    }

    @Test fun everyState_everySize_drawsWithoutThrowing() {
        for (state in CoreState.entries) for ((w, h) in sizes) for (t in times) {
            val bitmap = render(w, h, t, state, level = if (t > 1f) 1f else 0f)
            assertThat(bitmap.hasContent()).isTrue()
            bitmap.recycle()
        }
    }

    @Test fun levelOutsideZeroToOne_isHarmless() {
        render(360, 640, 1.3f, CoreState.Listening, level = -4f).recycle()
        render(360, 640, 1.3f, CoreState.Listening, level = 9f).recycle()
        render(360, 640, 1.3f, CoreState.Listening, level = Float.NaN).recycle()
    }

    @Test fun animates() {
        val a = render(360, 640, 0f, CoreState.Idle)
        val b = render(360, 640, 1.3f, CoreState.Idle)
        assertThat(a.sameAs(b)).isFalse()
    }

    /** Android draws the clock and date at the top of the lock screen: nothing bright may sit there. */
    @Test fun keepsTheTopOfTheScreenCalm_forTheLockScreenClock() {
        for (t in listOf(0f, 1.3f, 6f)) {
            val bitmap = render(360, 640, t, CoreState.Idle, level = 0f)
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
