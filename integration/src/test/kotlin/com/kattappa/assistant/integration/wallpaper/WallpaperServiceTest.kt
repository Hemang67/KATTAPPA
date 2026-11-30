package com.kattappa.assistant.integration.wallpaper

import android.graphics.Bitmap
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

private class FakeTarget : WallpaperTarget {
    var lockBitmaps = mutableListOf<Bitmap>()
    var clears = 0
    var failWith: Exception? = null
    var accepts = true
    override fun setLockScreen(bitmap: Bitmap): Boolean {
        failWith?.let { throw it }
        lockBitmaps += bitmap
        return accepts
    }
    override fun clearLockScreen(): Boolean {
        failWith?.let { throw it }
        clears++
        return accepts
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WallpaperServiceTest {
    private val target = FakeTarget()
    private val rendered = mutableListOf<Bitmap>()
    private val service = AndroidWallpaperService(
        target = target,
        screenSize = { 540 to 1200 },
        render = { w, h -> Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { rendered += it } },
    )

    @Test fun appliesOnlyTheLockScreen_atTheScreenSize() = runTest {
        assertThat(service.apply()).isEqualTo(WallpaperResult.Done)
        assertThat(target.lockBitmaps).hasSize(1)
        assertThat(target.lockBitmaps.single().width).isEqualTo(540)
        assertThat(target.lockBitmaps.single().height).isEqualTo(1200)
    }

    @Test fun removeClearsOnlyTheLockScreen() = runTest {
        assertThat(service.remove()).isEqualTo(WallpaperResult.Done)
        assertThat(target.clears).isEqualTo(1)
        assertThat(target.lockBitmaps).isEmpty()
    }

    @Test fun aSecurityException_isReportedInAPlainSentence() = runTest {
        target.failWith = SecurityException("no permission")
        val r = service.apply()
        assertThat(r).isInstanceOf(WallpaperResult.Failed::class.java)
        assertThat((r as WallpaperResult.Failed).reason).doesNotContain("Exception")
        assertThat(service.remove()).isInstanceOf(WallpaperResult.Failed::class.java)
    }

    @Test fun anIoException_isReported_notThrown() = runTest {
        target.failWith = IOException("disk")
        assertThat(service.apply()).isInstanceOf(WallpaperResult.Failed::class.java)
    }

    @Test fun aRuntimeException_isReported_notThrown() = runTest {
        target.failWith = IllegalStateException("system said no")
        assertThat(service.apply()).isInstanceOf(WallpaperResult.Failed::class.java)
        assertThat(service.remove()).isInstanceOf(WallpaperResult.Failed::class.java)
    }

    @Test fun theBitmapIsRecycled_afterUse_evenOnFailure() = runTest {
        service.apply()
        assertThat(rendered.single().isRecycled).isTrue()
        target.failWith = SecurityException("x")
        service.apply()
        assertThat(rendered.last().isRecycled).isTrue()
    }

    @Test fun anOutOfMemoryWhileDrawing_isReported_notACrash() = runTest {
        val s = AndroidWallpaperService(target, { 540 to 1200 }, { _, _ -> throw OutOfMemoryError("bitmap") })
        assertThat(s.apply()).isInstanceOf(WallpaperResult.Failed::class.java)
    }

    @Test fun nothingHappensUntilAsked() {
        assertThat(target.lockBitmaps).isEmpty()
        assertThat(target.clears).isEqualTo(0)
        assertThat(rendered).isEmpty()
    }

    @Test fun aSystemThatRefusesQuietly_isNotReportedAsSuccess() = runTest {
        target.accepts = false // device policy or an unsupported phone: no exception, just a "no"
        val applied = service.apply()
        assertThat(applied).isInstanceOf(WallpaperResult.Failed::class.java)
        assertThat((applied as WallpaperResult.Failed).reason).contains("not allow")
        val removed = service.remove()
        assertThat(removed).isInstanceOf(WallpaperResult.Failed::class.java)
    }
}
