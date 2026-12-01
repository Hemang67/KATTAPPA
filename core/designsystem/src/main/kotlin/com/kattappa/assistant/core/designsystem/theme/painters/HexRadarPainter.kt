package com.kattappa.assistant.core.designsystem.theme.painters

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.SweepGradient
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/** Home B: a honeycomb whose cells light up at random, a radar sweep, a hexagonal core and a tick dial. */
internal object HexRadarPainter : ThemePainter {
    private val pen = Pen()
    private val path = Path()

    /** Cell centres as fractions of the screen, with a flag and phase for the lit ones. Built once. */
    private class Cell(val fx: Float, val fy: Float, val lit: Boolean, val phase: Float)

    private val cells: List<Cell> = run {
        val rnd = Seeded(7)
        val list = ArrayList<Cell>()
        val dx = sqrt(3f) * 22f
        for (row in 0 until 26) for (col in 0 until 14) {
            val x = col * dx + (if (row % 2 == 1) dx / 2f else 0f) - 8f
            val y = row * 22f * 1.5f + 4f
            val lit = rnd.next() < 0.16f
            list += Cell(x / 390f, y / 844f, lit, rnd.next())
        }
        list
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

        pen.backdrop(canvas, w, h, cx, cy)
        drawCells(canvas, w, h, s, cx, cy, t)

        // Radar sweep: a fading wedge turning round the core.
        canvas.save()
        canvas.rotate(phaseOf(t, 5f / e) * 360f, cx, cy)
        pen.fill.shader = SweepGradient(cx, cy, intArrayOf(0x0022E4FF, 0x0022E4FF, Palette.CYAN.withAlpha(0.38f), 0x0022E4FF), floatArrayOf(0f, 0.69f, 0.995f, 1f))
        canvas.drawCircle(cx, cy, 180f * s, pen.fill)
        pen.fill.shader = null
        canvas.restore()

        pen.corners(canvas, w, h, s)
        drawLadder(canvas, 18f * s, cy, s)
        drawLadder(canvas, w - 24f * s, cy, s)

        // The hexagonal core.
        pen.glowDisc(canvas, cx, cy, 64f * s * (0.94f + 0.1f * wave(t, 3.2f / e)), accent, 0.6f)
        hexRing(canvas, cx, cy, 140f * s, 2.5f * s, accent, t / 60f * e * 360f, floatArrayOf(120f * s, 30f * s))
        hexRing(canvas, cx, cy, 110f * s, 2f * s, Palette.TEAL, -t / 22f * e * 360f, null)
        hexRing(canvas, cx, cy, 82f * s, 1.5f * s, Palette.TEXT.withAlpha(0.7f), t / 14f * e * 360f, floatArrayOf(4f * s, 8f * s))
        pen.fill.color = Palette.BG_TOP.withAlpha(0.8f)
        hexPath(cx, cy, 38f * s, 0f)
        canvas.drawPath(path, pen.fill)
        pen.stroke.color = accent
        pen.stroke.strokeWidth = (2f * s).coerceAtLeast(0.5f)
        pen.stroke.pathEffect = null
        canvas.drawPath(path, pen.stroke)

        drawDial(canvas, cx, h - 66f * s, s)
    }

    private fun hexPath(cx: Float, cy: Float, r: Float, rotationDeg: Float) {
        path.reset()
        for (k in 0 until 6) {
            val a = (-90f + 60f * k + rotationDeg) * PI.toFloat() / 180f
            val x = cx + r * kotlin.math.cos(a)
            val y = cy + r * sin(a)
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun hexRing(canvas: Canvas, cx: Float, cy: Float, r: Float, width: Float, color: Int, rotationDeg: Float, dash: FloatArray?) {
        if (r <= 0f) return
        hexPath(cx, cy, r, rotationDeg)
        pen.stroke.shader = null
        pen.stroke.color = color
        pen.stroke.strokeWidth = width.coerceAtLeast(0.5f)
        pen.stroke.pathEffect = dash?.let { DashPathEffect(it, 0f) }
        canvas.drawPath(path, pen.stroke)
        pen.stroke.pathEffect = null
    }

    private fun drawCells(canvas: Canvas, w: Float, h: Float, s: Float, cx: Float, cy: Float, t: Float) {
        val r = 22f * s * 0.92f
        val clear = 185f * s
        pen.stroke.pathEffect = null
        pen.stroke.shader = null
        pen.stroke.strokeWidth = (1f * s).coerceAtLeast(0.5f)
        for (cell in cells) {
            val x = cell.fx * w
            val y = cell.fy * h
            val dx = x - cx
            val dy = y - cy
            if (sqrt(dx * dx + dy * dy) < clear) continue
            hexPath(x, y, r, 30f)
            if (cell.lit) {
                val glow = wave(t, 3.5f, cell.phase)
                pen.fill.color = Palette.CYAN.withAlpha(0.28f * glow)
                canvas.drawPath(path, pen.fill)
                pen.stroke.color = Palette.CYAN.withAlpha(0.4f)
            } else {
                pen.stroke.color = Palette.CYAN.withAlpha(0.14f)
            }
            canvas.drawPath(path, pen.stroke)
        }
    }

    private fun drawLadder(canvas: Canvas, x: Float, cy: Float, s: Float) {
        pen.stroke.pathEffect = null
        pen.stroke.shader = null
        pen.stroke.color = Palette.CYAN.withAlpha(0.5f)
        pen.stroke.strokeWidth = (1f * s).coerceAtLeast(0.5f)
        for (i in -10..10) canvas.drawLine(x, cy + i * 10f * s, x + 6f * s, cy + i * 10f * s, pen.stroke)
    }

    private fun drawDial(canvas: Canvas, cx: Float, baseY: Float, s: Float) {
        pen.stroke.pathEffect = null
        pen.stroke.shader = null
        pen.stroke.strokeCap = Paint.Cap.ROUND
        for (i in 0..24) {
            val a = (PI - PI * i / 24.0).toFloat()
            val major = i % 4 == 0
            val outerX = cx + 130f * s * kotlin.math.cos(a)
            val outerY = baseY - 85f * s * sin(a)
            val innerX = cx + (if (major) 106f else 116f) * s * kotlin.math.cos(a)
            val innerY = baseY - (if (major) 70f else 78f) * s * sin(a)
            pen.stroke.color = Palette.CYAN.withAlpha(0.35f + 0.65f * abs(sin(i / 3f)))
            pen.stroke.strokeWidth = ((if (major) 2.5f else 1.2f) * s).coerceAtLeast(0.5f)
            canvas.drawLine(outerX, outerY, innerX, innerY, pen.stroke)
        }
        pen.stroke.strokeCap = Paint.Cap.BUTT
    }
}
