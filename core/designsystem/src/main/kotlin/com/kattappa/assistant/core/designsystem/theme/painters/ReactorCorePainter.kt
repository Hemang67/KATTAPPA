package com.kattappa.assistant.core.designsystem.theme.painters

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter

/** Home A: four counter-rotating rings round a pulsing core, a scan beam, side equalisers and a pulsing floor. */
internal object ReactorCorePainter : ThemePainter {
    private val pen = Pen()
    private var dots = FloatArray(0)
    private var dotsFor = ""

    override fun draw(canvas: Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val s = w / 390f
        val cx = w / 2f
        val cy = h * 0.47f
        val e = frame.energy()
        val t = timeSeconds
        val level = frame.safeLevel()
        val accent = frame.accent()

        pen.backdrop(canvas, w, h, cx, cy)
        drawDots(canvas, w, h, s)
        drawRuler(canvas, w, s, t)
        drawScan(canvas, w, h, s, t)
        pen.corners(canvas, w, h, s)

        pen.ring(canvas, cx, cy, 162f * s, 1f * s, Palette.TEAL, 3f * s, 9f * s, t / 60f * e)
        pen.ring(canvas, cx, cy, 148f * s, 4f * s, accent, 170f * s, 62.5f * s, -t / 22f * e)
        pen.ring(canvas, cx, cy, 128f * s, 8f * s, Palette.TEXT.withAlpha(0.55f), 1.5f * s, 6f * s, t / 60f * e)
        pen.ring(canvas, cx, cy, 106f * s, 2f * s, accent, 300f * s, 66f * s, t / 14f * e)

        val pulse = 0.94f + 0.10f * wave(t, 3.2f / e) + (if (frame.state == CoreState.Speaking) level * 0.15f else 0f)
        pen.glowDisc(canvas, cx, cy, 88f * s * pulse, accent, 0.55f)
        pen.disc(canvas, cx, cy, 62f * s, Palette.BG_TOP.withAlpha(0.7f))
        pen.ring(canvas, cx, cy, 62f * s, 1.5f * s, accent)

        drawEqualisers(canvas, w, cy, s, t, e, level, frame.state)
        drawFloor(canvas, w, h, s, t)
    }

    private fun drawDots(canvas: Canvas, w: Float, h: Float, s: Float) {
        val key = "${w.toInt()}x${h.toInt()}"
        if (key != dotsFor) {
            val step = (24f * s).coerceAtLeast(8f)
            val xs = (w / step).toInt() + 1
            val ys = (h / step).toInt() + 1
            dots = FloatArray(xs * ys * 2)
            var n = 0
            for (iy in 0 until ys) for (ix in 0 until xs) {
                dots[n++] = ix * step + 2f * s
                dots[n++] = iy * step + 2f * s
            }
            dotsFor = key
        }
        pen.stroke.pathEffect = null
        pen.stroke.shader = null
        pen.stroke.color = Palette.CYAN.withAlpha(0.16f)
        pen.stroke.strokeWidth = (2f * s).coerceAtLeast(1f)
        pen.stroke.strokeCap = Paint.Cap.ROUND
        canvas.drawPoints(dots, pen.stroke)
        pen.stroke.strokeCap = Paint.Cap.BUTT
    }

    private fun drawRuler(canvas: Canvas, w: Float, s: Float, t: Float) {
        val step = (12f * s).coerceAtLeast(3f)
        val offset = (t * 12f * s) % (4f * step)
        pen.stroke.pathEffect = null
        pen.stroke.shader = null
        pen.stroke.color = Palette.CYAN.withAlpha(0.5f)
        pen.stroke.strokeWidth = (1f * s).coerceAtLeast(0.5f)
        var x = offset - 4f * step
        while (x < w) {
            canvas.drawLine(x, 64f * s, x, 74f * s, pen.stroke)
            x += step
        }
    }

    private fun drawScan(canvas: Canvas, w: Float, h: Float, s: Float, t: Float) {
        val beam = (140f * s).coerceAtLeast(2f)
        val top = phaseOf(t, 7f) * (h + beam + 20f * s) - beam
        pen.fill.shader = LinearGradient(
            0f, top, 0f, top + beam,
            intArrayOf(0x0022E4FF, Palette.CYAN.withAlpha(0.10f), 0x0022E4FF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, top, w, top + beam, pen.fill)
        pen.fill.shader = null
    }

    private fun drawEqualisers(canvas: Canvas, w: Float, cy: Float, s: Float, t: Float, e: Float, level: Float, state: CoreState) {
        val boost = if (state == CoreState.Listening) 0.4f + level else 1f
        pen.stroke.pathEffect = null
        pen.stroke.shader = null
        pen.stroke.strokeCap = Paint.Cap.ROUND
        pen.stroke.strokeWidth = (3f * s).coerceAtLeast(1f)
        for (side in 0..1) for (i in 0 until 6) {
            val seed = if (side == 0) 3 else 5
            val v = i * seed
            val full = (14f + (v % 5) * 9f) * s
            val lively = 0.25f + 0.75f * wave(t * e, 1.8f, (v % 7) * 0.17f)
            val half = full * lively * boost.coerceAtMost(1.6f) / 2f
            val x = if (side == 0) (14f + i * 8f) * s else w - (14f + i * 8f) * s
            pen.stroke.color = Palette.CYAN.withAlpha(0.5f + (v % 4) * 0.12f)
            canvas.drawLine(x, cy - half, x, cy + half, pen.stroke)
        }
        pen.stroke.strokeCap = Paint.Cap.BUTT
    }

    private fun drawFloor(canvas: Canvas, w: Float, h: Float, s: Float, t: Float) {
        val pulse = 0.55f + 0.45f * wave(t, 4f)
        val cx = w / 2f
        val cy = h - 96f * s
        pen.ellipse(canvas, cx, cy, 176f * s, 48f * s, 2f * s, Palette.CYAN.withAlpha(0.7f * pulse))
        pen.ellipse(canvas, cx, cy, 132f * s, 34f * s, 1.5f * s, Palette.CYAN.withAlpha(0.6f * pulse))
        pen.ellipse(canvas, cx, cy, 88f * s, 22f * s, 1.5f * s, Palette.CYAN.withAlpha(0.5f * pulse))
        pen.ellipse(canvas, cx, cy, 44f * s, 10f * s, 2f * s, Palette.CYAN.withAlpha(0.8f * pulse))
    }
}
