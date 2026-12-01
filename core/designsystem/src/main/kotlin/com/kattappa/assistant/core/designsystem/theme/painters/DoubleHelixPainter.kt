package com.kattappa.assistant.core.designsystem.theme.painters

import android.graphics.Canvas
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import kotlin.math.cos
import kotlin.math.sin

/** Home K: a rotating double helix running the height of the screen, with a badge circle at the centre. */
internal object DoubleHelixPainter : ThemePainter {
    private val pen = Pen()
    private const val ROWS = 70
    private const val STRAND_TWO = 0xFFA08CFF.toInt()

    override fun draw(canvas: Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val s = w / 390f
        val cx = w / 2f
        val cy = h * 0.47f
        val e = frame.energy()
        val t = timeSeconds
        val accent = frame.accent()

        pen.backdrop(canvas, w, h, cx, cy)
        pen.corners(canvas, w, h, s)

        val top = h * 0.13f
        val bottom = h * 0.88f
        for (row in 0 until ROWS) {
            val y = top + (bottom - top) * row / (ROWS - 1)
            val phase = (y / s) * 0.028f + t * 1.6f * e
            val sway = 70f * s * sin(phase)
            val depth = cos(phase)
            val x1 = cx + sway
            val x2 = cx - sway
            if (row % 3 == 0) pen.line(canvas, x1, y, x2, y, 1.5f * s, Palette.CYAN.withAlpha(0.28f))
            dot(canvas, x1, y, depth, accent, s)
            dot(canvas, x2, y, -depth, STRAND_TWO, s)
        }

        // The badge the helix passes behind.
        pen.glowDisc(canvas, cx, cy, 100f * s, accent, 0.4f)
        pen.disc(canvas, cx, cy, 60f * s, Palette.BG_TOP)
        pen.ring(canvas, cx, cy, 60f * s, 2f * s, accent)
    }

    private fun dot(canvas: Canvas, x: Float, y: Float, depth: Float, color: Int, s: Float) {
        val near = (depth + 1f) / 2f
        pen.glowDisc(canvas, x, y, (8f + 6f * near) * s, color, 0.25f * near)
        pen.disc(canvas, x, y, ((2f + 3f * near) * s).coerceAtLeast(0.8f), color.withAlpha(0.35f + 0.65f * near))
    }
}
