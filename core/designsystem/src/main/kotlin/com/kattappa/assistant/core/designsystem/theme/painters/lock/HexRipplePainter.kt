package com.kattappa.assistant.core.designsystem.theme.painters.lock

import android.graphics.Canvas
import android.graphics.Path
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import com.kattappa.assistant.core.designsystem.theme.painters.Palette
import com.kattappa.assistant.core.designsystem.theme.painters.Pen
import com.kattappa.assistant.core.designsystem.theme.painters.phaseOf
import com.kattappa.assistant.core.designsystem.theme.painters.withAlpha
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** Lock E: a honeycomb that sends a glowing ripple outward from the bottom, fading away before the clock. */
internal object HexRipplePainter : ThemePainter {
    private val pen = Pen()
    private val path = Path()

    override fun draw(canvas: Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val s = w / 390f
        val r = 22f * s
        val dx = sqrt(3f) * r
        val originX = w / 2f
        val originY = h * 0.90f
        val reach = h * 0.95f
        // Two ripples at once, half a cycle apart.
        val front1 = phaseOf(timeSeconds, 5f) * reach
        val front2 = phaseOf(timeSeconds + 2.5f, 5f) * reach
        val band = 90f * s

        pen.backdrop(canvas, w, h, originX, originY, glow = 0xFF08262F.toInt())
        pen.stroke.pathEffect = null
        pen.stroke.shader = null
        pen.stroke.strokeWidth = (1f * s).coerceAtLeast(0.5f)
        val rows = (h / (r * 1.5f)).toInt() + 2
        val cols = (w / dx).toInt() + 2
        for (row in 0 until rows) for (col in 0 until cols) {
            val x = col * dx + (if (row % 2 == 1) dx / 2f else 0f) - dx / 2f
            val y = row * r * 1.5f
            val fade = ((y / h - 0.28f) / 0.22f).coerceIn(0f, 1f)
            if (fade <= 0f) continue
            val d = sqrt((x - originX) * (x - originX) + (y - originY) * (y - originY))
            val glow = (ripple(d, front1, band) + ripple(d, front2, band)).coerceAtMost(1f) * (1f - d / reach).coerceIn(0f, 1f)
            hex(x, y, r * 0.92f)
            if (glow > 0.02f) {
                pen.fill.shader = null
                pen.fill.color = Palette.CYAN.withAlpha(0.5f * glow * fade)
                canvas.drawPath(path, pen.fill)
            }
            pen.stroke.color = Palette.CYAN.withAlpha((0.12f + 0.4f * glow) * fade)
            canvas.drawPath(path, pen.stroke)
        }
        pen.corners(canvas, w, h, s)
    }

    private fun ripple(distance: Float, front: Float, band: Float): Float {
        val d = (distance - front) / band
        return exp(-d * d)
    }

    private fun hex(cx: Float, cy: Float, r: Float) {
        path.reset()
        for (k in 0 until 6) {
            val a = (60f * k + 30f) * PI.toFloat() / 180f
            val x = cx + r * cos(a)
            val y = cy + r * sin(a)
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }
}
