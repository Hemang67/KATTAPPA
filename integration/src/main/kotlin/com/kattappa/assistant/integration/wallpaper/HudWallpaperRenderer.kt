package com.kattappa.assistant.integration.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.min

/**
 * KATTAPPA's own lock-screen artwork, drawn in code at the phone's real screen size (so it is never stretched and no
 * picture ships in the app): dark navy, concentric cyan rings and a glowing K emblem. The emblem sits above the middle
 * so the system's own clock stays clear. The same size always gives the same picture.
 */
object HudWallpaperRenderer {
    /** The corners and most of the picture are exactly this navy. */
    private val NAVY = Color.rgb(0x05, 0x0A, 0x12)
    private val CYAN = Color.rgb(0x22, 0xE4, 0xFF)

    /** The largest side drawn; anything bigger is clamped (a bitmap that large would not fit in memory anyway). */
    const val MAX_SIDE = 4096

    /** Where the emblem's centre sits, as a fraction of the height (a little above the middle). */
    const val CENTRE_Y = 0.46f

    fun render(width: Int, height: Int): Bitmap {
        val w = width.coerceIn(1, MAX_SIDE)
        val h = height.coerceIn(1, MAX_SIDE)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(NAVY)

        val cx = w / 2f
        val cy = h * CENTRE_Y
        val unit = min(w, h) / 2f // the rings and emblem scale with the narrower side

        // A soft glow behind the emblem that fades back into the navy well before the corners.
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, unit * 0.9f, Color.argb(70, 0x22, 0xE4, 0xFF), Color.argb(0, 0x22, 0xE4, 0xFF), Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(cx, cy, unit * 0.9f, glow)

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = CYAN
        }
        for ((radius, alpha, stroke) in listOf(Triple(0.38f, 230, 0.012f), Triple(0.58f, 130, 0.008f), Triple(0.80f, 70, 0.006f))) {
            ring.alpha = alpha
            ring.strokeWidth = unit * stroke
            canvas.drawCircle(cx, cy, unit * radius, ring)
        }

        // The K: a bar and two arms.
        val k = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = CYAN
            strokeWidth = unit * 0.055f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val r = unit * 0.2f
        val path = Path().apply {
            moveTo(cx - r * 0.55f, cy - r)
            lineTo(cx - r * 0.55f, cy + r)
            moveTo(cx + r * 0.7f, cy - r)
            lineTo(cx - r * 0.55f, cy + r * 0.05f)
            moveTo(cx - r * 0.1f, cy - r * 0.3f)
            lineTo(cx + r * 0.75f, cy + r)
        }
        canvas.drawPath(path, k)
        return bitmap
    }
}
