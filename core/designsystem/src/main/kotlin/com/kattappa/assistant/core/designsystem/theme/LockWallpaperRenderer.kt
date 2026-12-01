package com.kattappa.assistant.core.designsystem.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import com.kattappa.assistant.core.common.LockTheme
import com.kattappa.assistant.core.designsystem.motion.CoreState

/**
 * One frame of a lock-screen theme as a picture, for phones that will not animate a lock-screen wallpaper. The size is
 * clamped so an odd screen size can never ask for an impossible bitmap.
 */
object LockWallpaperRenderer {
    const val MAX_SIDE = 4096
    private const val STILL_FRAME_SECONDS = 2.2f

    fun render(theme: LockTheme, width: Int, height: Int): Bitmap {
        val w = width.coerceIn(1, MAX_SIDE)
        val h = height.coerceIn(1, MAX_SIDE)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        painterFor(theme).draw(Canvas(bitmap), w.toFloat(), h.toFloat(), STILL_FRAME_SECONDS, ThemeFrame(CoreState.Idle, 0f))
        return bitmap
    }
}
