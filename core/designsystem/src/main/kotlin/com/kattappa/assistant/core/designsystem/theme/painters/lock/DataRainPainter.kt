package com.kattappa.assistant.core.designsystem.theme.painters.lock

import android.graphics.Canvas
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import com.kattappa.assistant.core.designsystem.theme.painters.Palette
import com.kattappa.assistant.core.designsystem.theme.painters.Pen
import com.kattappa.assistant.core.designsystem.theme.painters.Seeded
import com.kattappa.assistant.core.designsystem.theme.painters.withAlpha

/** Lock C: columns of glowing code-like cells falling down the screen, fading out well before the clock. */
internal object DataRainPainter : ThemePainter {
    private val pen = Pen()
    private const val COLUMNS = 24
    private const val TAIL = 12

    private val speeds: FloatArray = Seeded(21).let { r -> FloatArray(COLUMNS) { 90f + r.next() * 140f } }
    private val offsets: FloatArray = Seeded(33).let { r -> FloatArray(COLUMNS) { r.next() } }
    private val widths: FloatArray = Seeded(8).let { r -> FloatArray(COLUMNS * TAIL) { 4f + r.next() * 4f } }

    override fun draw(canvas: Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val s = w / 390f
        val cell = (14f * s).coerceAtLeast(3f)
        val column = w / COLUMNS
        val span = h + TAIL * cell

        pen.backdrop(canvas, w, h, w / 2f, h * 0.75f, glow = 0xFF08242F.toInt())
        pen.fill.shader = null
        for (c in 0 until COLUMNS) {
            val head = ((offsets[c] * span + timeSeconds * speeds[c] * s) % span)
            for (k in 0 until TAIL) {
                val y = head - k * cell
                if (y < 0f || y > h) continue
                // Nothing is drawn near the top, and it fades in below it, so the clock stays readable.
                val fade = ((y / h - 0.30f) / 0.25f).coerceIn(0f, 1f)
                if (fade <= 0f) continue
                val strength = (1f - k / TAIL.toFloat()) * fade
                pen.fill.color = (if (k == 0) Palette.TEXT else Palette.CYAN).withAlpha(0.15f + 0.8f * strength)
                val cw = widths[c * TAIL + k] * s
                canvas.drawRect(c * column + (column - cw) / 2f, y, c * column + (column + cw) / 2f, y + cell * 0.7f, pen.fill)
            }
        }
        pen.corners(canvas, w, h, s)
    }
}
