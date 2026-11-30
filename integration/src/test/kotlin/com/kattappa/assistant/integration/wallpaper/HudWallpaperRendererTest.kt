package com.kattappa.assistant.integration.wallpaper

import android.graphics.Bitmap
import android.graphics.Color
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class HudWallpaperRendererTest {
    private val navy = Color.rgb(0x05, 0x0A, 0x12)

    @Test fun hasTheRequestedSize() {
        val b = HudWallpaperRenderer.render(1080, 2400)
        assertThat(b.width).isEqualTo(1080)
        assertThat(b.height).isEqualTo(2400)
    }

    @Test fun clampsAbsurdSizes() {
        val tiny = HudWallpaperRenderer.render(0, -5)
        assertThat(tiny.width).isEqualTo(1)
        assertThat(tiny.height).isEqualTo(1)
        val huge = HudWallpaperRenderer.render(100_000, 100_000)
        assertThat(huge.width).isEqualTo(HudWallpaperRenderer.MAX_SIDE)
        assertThat(huge.height).isEqualTo(HudWallpaperRenderer.MAX_SIDE)
    }

    @Test fun veryTallAndVeryWideScreensStillRender() {
        assertThat(HudWallpaperRenderer.render(200, 4000).height).isEqualTo(4000)
        assertThat(HudWallpaperRenderer.render(4000, 200).width).isEqualTo(4000)
    }

    @Test fun isDeterministic() {
        val a = HudWallpaperRenderer.render(360, 800)
        val b = HudWallpaperRenderer.render(360, 800)
        assertThat(a.sameAs(b)).isTrue()
    }

    @Test fun backgroundIsNavyAtTheCorners() {
        val b = HudWallpaperRenderer.render(360, 800)
        for ((x, y) in listOf(0 to 0, 359 to 0, 0 to 799, 359 to 799)) {
            assertThat(b.getPixel(x, y)).isEqualTo(navy)
        }
    }

    @Test fun centreAreaHasCyan() {
        val b = HudWallpaperRenderer.render(360, 800)
        assertThat(hasCyan(b, 180, (800 * HudWallpaperRenderer.CENTRE_Y).toInt(), 60)).isTrue()
    }

    @Test fun theClockAreaAtTheTopStaysClear() {
        // The system draws the lock-screen clock near the top; nothing of ours is bright there.
        val b = HudWallpaperRenderer.render(360, 800)
        for (y in 40 until 140) for (x in 0 until 360) {
            val c = b.getPixel(x, y)
            assertThat(Color.green(c)).isLessThan(120)
        }
    }

    private fun hasCyan(b: Bitmap, cx: Int, cy: Int, r: Int): Boolean {
        for (y in cy - r..cy + r) for (x in cx - r..cx + r) {
            val c = b.getPixel(x, y)
            if (Color.blue(c) > 180 && Color.green(c) > 150 && Color.red(c) < 120) return true
        }
        return false
    }
}
