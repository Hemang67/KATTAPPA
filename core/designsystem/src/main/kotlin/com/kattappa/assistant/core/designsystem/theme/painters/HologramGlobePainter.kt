package com.kattappa.assistant.core.designsystem.theme.painters

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import kotlin.math.abs
import kotlin.math.sqrt

/** Home E: a wireframe globe whose meridians really turn, a tilted orbit ring, tick ladders and a glowing horizon. */
internal object HologramGlobePainter : ThemePainter {
    private val pen = Pen()
    private const val STARS = 60

    private class Star(val fx: Float, val fy: Float, val big: Boolean, val phase: Float, val period: Float)

    private val stars: List<Star> = run {
        val rnd = Seeded(5)
        List(STARS) { Star(rnd.next(), rnd.next() * 0.97f, rnd.next() < 0.15f, rnd.next(), 2f + rnd.next() * 3f) }
    }

    override fun draw(canvas: Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val s = w / 390f
        val cx = w / 2f
        val cy = h * 0.47f
        val e = frame.energy()
        val t = timeSeconds
        val accent = frame.accent()
        val r = 120f * s

        pen.backdrop(canvas, w, h, cx, cy)
        for (star in stars) {
            pen.disc(canvas, star.fx * w, star.fy * h, ((if (star.big) 3f else 2f) * s).coerceAtLeast(0.8f), Palette.TEXT.withAlpha(0.15f + 0.8f * wave(t, star.period, star.phase)))
        }

        // Globe: outline, latitude lines, meridians turning with time.
        pen.glowDisc(canvas, cx, cy, r * 1.25f, Palette.CYAN, 0.18f)
        pen.ring(canvas, cx, cy, r, 2f * s, accent.withAlpha(0.9f))
        for (dy in listOf(0f, 50f, -50f, 92f, -92f)) {
            val rx = sqrt((r * r - (dy * s) * (dy * s)).coerceAtLeast(0f))
            pen.ellipse(canvas, cx, cy + dy * s, rx, rx * 0.25f, 1f * s, Palette.CYAN.withAlpha(0.28f))
        }
        pen.line(canvas, cx - r, cy, cx + r, cy, 1f * s, Palette.CYAN.withAlpha(0.28f))
        for (k in 0 until 6) {
            val angle = Math.toRadians((k * 30f + t * 20f * e).toDouble())
            val rx = r * abs(kotlin.math.cos(angle)).toFloat()
            pen.ellipse(canvas, cx, cy, rx, r, 1f * s, Palette.CYAN.withAlpha(0.6f))
        }

        // Tilted orbit ring and a ring of ticks.
        canvas.save()
        canvas.rotate(-25f, cx, cy)
        pen.stroke.pathEffect = android.graphics.DashPathEffect(floatArrayOf(90f * s, 30f * s), -t * 25f * s * e)
        pen.stroke.shader = null
        pen.stroke.color = accent
        pen.stroke.strokeWidth = (2f * s).coerceAtLeast(0.5f)
        canvas.drawOval(cx - 160f * s, cy - 48f * s, cx + 160f * s, cy + 48f * s, pen.stroke)
        pen.stroke.pathEffect = null
        canvas.restore()
        pen.ring(canvas, cx, cy, 158f * s, 6f * s, Palette.CYAN.withAlpha(0.5f), 1.5f * s, 7f * s, t / 120f * e)

        // Centre.
        pen.disc(canvas, cx, cy, (8f * s).coerceAtLeast(1f), accent)
        pen.ring(canvas, cx, cy, 20f * s * (0.94f + 0.1f * wave(t, 3.2f / e)), 1.5f * s, accent)

        drawLadder(canvas, 20f * s, cy - 100f * s, s, false)
        drawLadder(canvas, w - 20f * s, cy - 100f * s, s, true)
        drawHorizon(canvas, w, h, s)
        pen.corners(canvas, w, h, s)
    }

    private fun drawLadder(canvas: Canvas, x: Float, top: Float, s: Float, mirrored: Boolean) {
        val dir = if (mirrored) -1f else 1f
        for (i in 0..10) {
            val len = (if (i % 2 == 0) 14f else 8f) * s * dir
            pen.line(canvas, x, top + i * 20f * s, x + len, top + i * 20f * s, 1f * s, Palette.CYAN.withAlpha(0.5f))
        }
    }

    private fun drawHorizon(canvas: Canvas, w: Float, h: Float, s: Float) {
        for ((y, width, alpha, inset) in listOf(
            Quad(h - 90f * s, 2f * s, 0.8f, 60f * s),
            Quad(h - 70f * s, 1f * s, 0.5f, 100f * s),
        )) {
            pen.stroke.pathEffect = null
            pen.stroke.shader = LinearGradient(
                inset, 0f, (w - inset).coerceAtLeast(inset + 1f), 0f,
                intArrayOf(0x0022E4FF, Palette.CYAN.withAlpha(alpha), 0x0022E4FF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
            )
            pen.stroke.strokeWidth = width.coerceAtLeast(0.5f)
            canvas.drawLine(inset, y, (w - inset).coerceAtLeast(inset), y, pen.stroke)
            pen.stroke.shader = null
        }
    }

    private data class Quad(val y: Float, val width: Float, val alpha: Float, val inset: Float)
}
