package com.kattappa.assistant.core.designsystem.theme.painters.lock

import android.graphics.Canvas
import android.graphics.SweepGradient
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import com.kattappa.assistant.core.designsystem.theme.painters.Palette
import com.kattappa.assistant.core.designsystem.theme.painters.Pen
import com.kattappa.assistant.core.designsystem.theme.painters.phaseOf
import com.kattappa.assistant.core.designsystem.theme.painters.wave
import com.kattappa.assistant.core.designsystem.theme.painters.withAlpha

/** Lock A: a large radar low on the screen with a sweep beam and blips that appear and fade; the top stays clear for the clock. */
internal object RadarSweepPainter : ThemePainter {
    private val pen = Pen()
    private val blips = listOf(
        floatArrayOf(0.62f, -0.30f, 0.0f), floatArrayOf(-0.35f, -0.55f, 0.3f),
        floatArrayOf(0.30f, 0.45f, 0.55f), floatArrayOf(-0.55f, 0.30f, 0.8f),
    )

    override fun draw(canvas: Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val s = w / 390f
        val cx = w / 2f
        val cy = h * 0.72f
        val t = timeSeconds

        pen.backdrop(canvas, w, h, cx, cy, glow = 0xFF0A2D3B.toInt())
        for ((r, a) in listOf(60f to 0.5f, 130f to 0.34f, 200f to 0.28f, 270f to 0.22f)) pen.ring(canvas, cx, cy, r * s, 1.5f * s, Palette.CYAN.withAlpha(a))
        pen.line(canvas, cx, cy - 270f * s, cx, cy + 270f * s, 1f * s, Palette.CYAN.withAlpha(0.18f))
        pen.line(canvas, cx - 270f * s, cy, cx + 270f * s, cy, 1f * s, Palette.CYAN.withAlpha(0.18f))
        pen.ring(canvas, cx, cy, 235f * s, 6f * s, Palette.CYAN.withAlpha(0.5f), 1.5f * s, 9f * s, t / 100f)

        canvas.save()
        canvas.rotate(phaseOf(t, 5f) * 360f, cx, cy)
        pen.fill.shader = SweepGradient(cx, cy, intArrayOf(0x0022E4FF, 0x0022E4FF, Palette.CYAN.withAlpha(0.38f), 0x0022E4FF), floatArrayOf(0f, 0.69f, 0.995f, 1f))
        canvas.drawCircle(cx, cy, 270f * s, pen.fill)
        pen.fill.shader = null
        canvas.restore()

        for (b in blips) {
            val glow = wave(t, 5f, b[2])
            val alpha = if (glow > 0.8f) (glow - 0.8f) * 5f else 0f
            pen.glowDisc(canvas, cx + b[0] * 270f * s, cy + b[1] * 270f * s, 12f * s, Palette.CYAN, 0.6f * alpha)
            pen.disc(canvas, cx + b[0] * 270f * s, cy + b[1] * 270f * s, (4f * s).coerceAtLeast(1f), Palette.CYAN.withAlpha(alpha))
        }
        pen.corners(canvas, w, h, s)
    }
}
