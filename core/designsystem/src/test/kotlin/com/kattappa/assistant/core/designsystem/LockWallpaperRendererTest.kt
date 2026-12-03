package com.kattappa.assistant.core.designsystem

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.designsystem.theme.LockWallpaperRenderer
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The still picture used on phones that will not animate a lock-screen wallpaper: one frame of the look. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class LockWallpaperRendererTest {
    @Test fun hasTheRequestedSize() {
        val b = LockWallpaperRenderer.render(540, 1170)
        assertThat(b.width).isEqualTo(540)
        assertThat(b.height).isEqualTo(1170)
    }

    @Test fun clampsAbsurdSizes() {
        val tiny = LockWallpaperRenderer.render(0, -5)
        assertThat(tiny.width).isEqualTo(1)
        assertThat(tiny.height).isEqualTo(1)
        val huge = LockWallpaperRenderer.render(100_000, 100_000)
        assertThat(huge.width).isEqualTo(LockWallpaperRenderer.MAX_SIDE)
        assertThat(huge.height).isEqualTo(LockWallpaperRenderer.MAX_SIDE)
    }

    @Test fun drawsSomething() {
        val b = LockWallpaperRenderer.render(270, 585)
        var content = false
        for (x in 0 until b.width step 9) for (y in 0 until b.height step 9) if ((b.getPixel(x, y) ushr 24) != 0) content = true
        assertThat(content).isTrue()
    }

    @Test fun isDeterministic() {
        val a = LockWallpaperRenderer.render(270, 585)
        val b = LockWallpaperRenderer.render(270, 585)
        assertThat(a.sameAs(b)).isTrue()
    }
}
