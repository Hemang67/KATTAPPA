package com.kattappa.assistant.core.designsystem

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.designsystem.component.KMark
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class KMarkTest {
    @get:Rule val compose = createComposeRule()

    /** The mark on a black square, so "empty" means black. Robolectric is 1 dp = 1 px (mdpi). */
    private fun draw(size: Int, tint: Color? = null): Bitmap {
        compose.setContent { Box(Modifier.background(Color.Black)) { KMark(size = size.dp, tint = tint) } }
        return compose.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun Int.r() = this shr 16 and 0xFF
    private fun Int.g() = this shr 8 and 0xFF
    private fun Int.b() = this and 0xFF
    private fun Int.isMark() = maxOf(r(), g(), b()) > 40

    private fun Bitmap.markPixels(): List<Int> {
        val out = ArrayList<Int>()
        for (x in 0 until width) for (y in 0 until height) getPixel(x, y).let { if (it.isMark()) out += it }
        return out
    }

    private fun checkInsideItsBox(size: Int) {
        val bitmap = draw(size)
        assertThat(bitmap.markPixels()).isNotEmpty()
        assertThat(bitmap.getPixel(0, 0).isMark()).isFalse()
        assertThat(bitmap.getPixel(bitmap.width - 1, bitmap.height - 1).isMark()).isFalse()
    }

    @Test fun drawsTheMark_insideItsBox_small() = checkInsideItsBox(48)

    @Test fun drawsTheMark_insideItsBox_large() = checkInsideItsBox(200)

    @Test fun theMarkHasCyanSlices_aWhiteMiddle_andAVioletGhost() {
        val pixels = draw(200).markPixels()
        assertThat(pixels.any { it.r() < 90 && it.g() > 190 && it.b() > 210 }).isTrue()
        assertThat(pixels.any { it.r() > 240 && it.g() > 240 && it.b() > 240 }).isTrue()
        assertThat(pixels.any { it.b() > 150 && it.r() in 60..130 && it.g() < 100 && it.r() > it.g() }).isTrue()
    }

    @Test fun tinted_usesOnlyTheTintColour() {
        val tint = Color(0xFFFF8800)
        val t = tint.toArgb()
        val pixels = draw(120, tint).markPixels()
        assertThat(pixels).isNotEmpty()
        val tm = maxOf(t.r(), t.g(), t.b()).toFloat()
        for (p in pixels) {
            val pm = maxOf(p.r(), p.g(), p.b()).toFloat()
            // Same hue whatever the brightness (edges and the ghost are darker): compare the channel ratios.
            assertThat(kotlin.math.abs(p.r() / pm - t.r() / tm)).isAtMost(0.12f)
            assertThat(kotlin.math.abs(p.g() / pm - t.g() / tm)).isAtMost(0.12f)
            assertThat(kotlin.math.abs(p.b() / pm - t.b() / tm)).isAtMost(0.12f)
        }
    }
}
