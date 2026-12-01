package com.kattappa.assistant.core.designsystem.theme.painters

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Path
import android.graphics.RectF
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter

/** Home I: a targeting reticle with gauges, level bars, live traces and a mini equaliser round it. */
internal object TelemetryPainter : ThemePainter {
    private val pen = Pen()
    private val path = Path()
    private val oval = RectF()

    private val barWidths: FloatArray = Seeded(3).let { r -> FloatArray(18) { 40f + r.next() * 40f } }
    private val barPeriods: FloatArray = Seeded(11).let { r -> FloatArray(18) { 2f + r.next() * 3f } }
    private val eqPeriods: FloatArray = Seeded(5).let { r -> FloatArray(32) { 1f + r.next() * 2f } }
    private val trace1 = floatArrayOf(0f, 40f, 20f, 20f, 40f, 45f, 70f, 15f, 100f, 35f, 130f, 10f, 160f, 40f, 190f, 22f, 220f, 48f, 250f, 18f, 280f, 38f, 310f, 12f, 346f, 30f)
    private val trace2 = floatArrayOf(0f, 50f, 30f, 40f, 60f, 52f, 90f, 30f, 120f, 46f, 150f, 28f, 180f, 50f, 210f, 34f, 240f, 52f, 270f, 30f, 300f, 46f, 346f, 40f)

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
        drawGauges(canvas, w, s, t, e)
        drawBars(canvas, w, s, t, e, cy)
        drawTrace(canvas, trace1, 22f * s, h * 0.664f, s, t, accent, 1.6f)
        drawTrace(canvas, trace2, 22f * s, h * 0.664f + 6f * s, s, -t, Palette.TEAL, 1.6f)
        drawEqualiser(canvas, w, h, s, t, e)

        // Reticle.
        pen.ring(canvas, cx, cy, 116f * s, 1f * s, accent.withAlpha(0.5f), 2f * s, 8f * s, t / 50f * e)
        canvas.save()
        canvas.rotate(-t / 22f * e * 360f, cx, cy)
        for (k in 0 until 4) {
            val a = k * 90f
            pen.line(canvas, cx + cosDeg(a) * 100f * s, cy + sinDeg(a) * 100f * s, cx + cosDeg(a) * 126f * s, cy + sinDeg(a) * 126f * s, 3f * s, accent)
        }
        canvas.restore()
        pen.ring(canvas, cx, cy, 82f * s, 2f * s, accent.withAlpha(0.8f))
        canvas.save()
        canvas.rotate(t / 14f * e * 360f, cx, cy)
        val corner = 65f * s
        val arm = 18f * s
        for ((sx, sy) in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) {
            pen.line(canvas, cx + sx * corner, cy + sy * corner, cx + sx * (corner - arm), cy + sy * corner, 3f * s, Palette.TEXT)
            pen.line(canvas, cx + sx * corner, cy + sy * corner, cx + sx * corner, cy + sy * (corner - arm), 3f * s, Palette.TEXT)
        }
        canvas.restore()
        pen.glowDisc(canvas, cx, cy, 44f * s * (0.94f + 0.1f * wave(t, 3.2f / e)), accent, 0.35f)
    }

    private fun drawGauges(canvas: Canvas, w: Float, s: Float, t: Float, e: Float) {
        for (i in 0 until 3) {
            val gx = w / 2f + (i - 1) * 100f * s
            val gy = 100f * s
            val r = 14f * s
            pen.ring(canvas, gx, gy, r, 4f * s, Palette.TEAL.withAlpha(0.6f))
            val v = 0.1f + 0.68f * wave(t * e, 3f + i, i * 0.17f)
            pen.stroke.pathEffect = null
            pen.stroke.shader = null
            pen.stroke.color = Palette.CYAN
            pen.stroke.strokeWidth = (4f * s).coerceAtLeast(0.5f)
            oval.set(gx - r, gy - r, gx + r, gy + r)
            canvas.drawArc(oval, -90f, v * 360f, false, pen.stroke)
        }
    }

    private fun drawBars(canvas: Canvas, w: Float, s: Float, t: Float, e: Float, cy: Float) {
        val top = cy - 150f * s
        for (side in 0..1) for (i in 0 until 9) {
            val idx = side * 9 + i
            val scale = 0.18f + 0.82f * wave(t * e, barPeriods[idx])
            val full = barWidths[idx] * s
            val y = top + i * 21f * s
            val x0 = if (side == 0) 22f * s else w - 22f * s - full * scale
            pen.fill.shader = null
            pen.fill.color = Palette.CYAN.withAlpha(0.85f)
            canvas.drawRoundRect(x0, y, x0 + full * scale, y + 7f * s, 2f * s, 2f * s, pen.fill)
        }
    }

    private fun drawTrace(canvas: Canvas, points: FloatArray, x0: Float, y0: Float, s: Float, t: Float, color: Int, width: Float) {
        path.reset()
        for (i in points.indices step 2) {
            val x = x0 + points[i] * s
            val y = y0 + points[i + 1] * s
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        pen.stroke.shader = null
        pen.stroke.color = color
        pen.stroke.strokeWidth = (width * s).coerceAtLeast(0.5f)
        pen.stroke.pathEffect = DashPathEffect(floatArrayOf(60f * s, 20f * s), -t * 50f * s)
        canvas.drawPath(path, pen.stroke)
        pen.stroke.pathEffect = null
    }

    private fun drawEqualiser(canvas: Canvas, w: Float, h: Float, s: Float, t: Float, e: Float) {
        val left = 40f * s
        val right = w - 40f * s
        val cell = ((right - left) / 32f).coerceAtLeast(1f)
        val baseline = h * 0.84f
        pen.fill.shader = null
        pen.fill.color = Palette.CYAN.withAlpha(0.7f)
        for (i in 0 until 32) {
            val height = 50f * s * (0.2f + 0.8f * wave(t * e, eqPeriods[i], i * 0.07f))
            canvas.drawRect(left + i * cell, baseline - height, left + i * cell + cell - 4f * s.coerceAtMost(1f), baseline, pen.fill)
        }
    }
}
