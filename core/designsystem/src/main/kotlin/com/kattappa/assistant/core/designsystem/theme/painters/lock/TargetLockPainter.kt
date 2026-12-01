package com.kattappa.assistant.core.designsystem.theme.painters.lock

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.Shader
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import com.kattappa.assistant.core.designsystem.theme.painters.Palette
import com.kattappa.assistant.core.designsystem.theme.painters.Pen
import com.kattappa.assistant.core.designsystem.theme.painters.cosDeg
import com.kattappa.assistant.core.designsystem.theme.painters.phaseOf
import com.kattappa.assistant.core.designsystem.theme.painters.sinDeg
import com.kattappa.assistant.core.designsystem.theme.painters.wave
import com.kattappa.assistant.core.designsystem.theme.painters.withAlpha

/** Lock I: a large reticle in the lower half with a rotating compass ring, brackets, a pulsing lock marker and a scan line. */
internal object TargetLockPainter : ThemePainter {
    private val pen = Pen()
    private val path = Path()

    override fun draw(canvas: Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val s = w / 390f
        val cx = w / 2f
        val cy = h * 0.69f
        val t = timeSeconds

        pen.backdrop(canvas, w, h, cx, cy, glow = 0xFF0A2A3A.toInt())
        pen.ring(canvas, cx, cy, 230f * s, 1f * s, Palette.CYAN.withAlpha(0.25f))
        pen.ring(canvas, cx, cy, 210f * s, 10f * s, Palette.TEXT.withAlpha(0.45f), 1.5f * s, 9.5f * s, t / 50f)
        pen.ring(canvas, cx, cy, 170f * s, 3f * s, Palette.CYAN, 120f * s, 54f * s, -t / 30f)
        pen.ring(canvas, cx, cy, 120f * s, 1f * s, Palette.CYAN.withAlpha(0.5f))
        for (k in 0 until 4) {
            val a = k * 90f
            pen.line(canvas, cx + cosDeg(a) * 150f * s, cy + sinDeg(a) * 150f * s, cx + cosDeg(a) * 230f * s, cy + sinDeg(a) * 230f * s, 1.5f * s, Palette.CYAN.withAlpha(0.7f))
        }

        canvas.save()
        canvas.rotate(t / 14f * 360f, cx, cy)
        val corner = 130f * s
        val arm = 26f * s
        for ((sx, sy) in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) {
            pen.line(canvas, cx + sx * corner, cy + sy * corner, cx + sx * (corner - arm), cy + sy * corner, 3f * s, Palette.TEXT)
            pen.line(canvas, cx + sx * corner, cy + sy * corner, cx + sx * corner, cy + sy * (corner - arm), 3f * s, Palette.TEXT)
        }
        canvas.restore()

        // The lock marker pulses.
        val pulse = 0.35f + 0.65f * wave(t, 2.4f)
        val mark = 38f * s * (0.9f + 0.2f * pulse)
        path.reset()
        path.moveTo(cx, cy - mark)
        path.lineTo(cx + mark * 0.85f, cy + mark * 0.6f)
        path.lineTo(cx - mark * 0.85f, cy + mark * 0.6f)
        path.close()
        pen.fill.shader = null
        pen.fill.color = Palette.CYAN.withAlpha(0.12f * pulse)
        canvas.drawPath(path, pen.fill)
        pen.stroke.pathEffect = null
        pen.stroke.shader = null
        pen.stroke.color = Palette.CYAN.withAlpha(0.4f + 0.6f * pulse)
        pen.stroke.strokeWidth = (2f * s).coerceAtLeast(0.6f)
        canvas.drawPath(path, pen.stroke)

        // A scan line sweeping down through the lower part of the screen.
        val top = h * 0.30f
        val y = top + phaseOf(t, 5f) * (h - top)
        pen.stroke.shader = LinearGradient(0f, 0f, w, 0f, intArrayOf(0x0022E4FF, Palette.CYAN.withAlpha(0.8f), 0x0022E4FF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        pen.stroke.strokeWidth = (2f * s).coerceAtLeast(0.6f)
        canvas.drawLine(0f, y, w, y, pen.stroke)
        pen.stroke.shader = null
        pen.corners(canvas, w, h, s)
    }
}
