package com.kattappa.assistant.core.designsystem.theme.painters.lock

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Path
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import com.kattappa.assistant.core.designsystem.theme.painters.Palette
import com.kattappa.assistant.core.designsystem.theme.painters.Pen
import com.kattappa.assistant.core.designsystem.theme.painters.wave
import com.kattappa.assistant.core.designsystem.theme.painters.withAlpha
import kotlin.math.cos
import kotlin.math.sin

/** Lock B: glowing circuit traces with pulses of light running up them toward a shield emblem. */
internal object CircuitPulsePainter : ThemePainter {
    private val pen = Pen()
    private val path = Path()

    /** Trace corner points in a 390 x 844 box (x, y pairs), from the bottom edge upward. */
    private val traces = listOf(
        floatArrayOf(30f, 844f, 30f, 700f, 90f, 640f, 90f, 560f, 60f, 530f, 60f, 440f),
        floatArrayOf(110f, 844f, 110f, 740f, 150f, 700f, 150f, 620f),
        floatArrayOf(195f, 844f, 195f, 700f),
        floatArrayOf(280f, 844f, 280f, 740f, 240f, 700f, 240f, 620f),
        floatArrayOf(360f, 844f, 360f, 700f, 300f, 640f, 300f, 560f, 330f, 530f, 330f, 440f),
        floatArrayOf(60f, 440f, 60f, 400f, 120f, 340f),
        floatArrayOf(330f, 440f, 330f, 400f, 270f, 340f),
    )

    override fun draw(canvas: Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val sx = w / 390f
        val sy = h / 844f
        val s = sx
        val t = timeSeconds

        pen.backdrop(canvas, w, h, w / 2f, h * 0.7f, glow = 0xFF0A2236.toInt())
        for ((i, trace) in traces.withIndex()) {
            buildPath(trace, sx, sy)
            pen.stroke.pathEffect = null
            pen.stroke.shader = null
            pen.stroke.color = Palette.TEAL.withAlpha(0.5f)
            pen.stroke.strokeWidth = (1.5f * s).coerceAtLeast(0.5f)
            canvas.drawPath(path, pen.stroke)
            pen.stroke.color = Palette.CYAN
            pen.stroke.strokeWidth = (3f * s).coerceAtLeast(0.8f)
            pen.stroke.pathEffect = DashPathEffect(floatArrayOf(40f * s, 200f * s), -t * (60f + i * 9f) * s)
            canvas.drawPath(path, pen.stroke)
            pen.stroke.pathEffect = null
        }
        for ((x, y) in listOf(60f to 440f, 330f to 440f, 120f to 340f, 270f to 340f, 150f to 620f, 240f to 620f)) {
            pen.disc(canvas, x * sx, y * sy, (4f * s).coerceAtLeast(1.5f), Palette.CYAN)
        }

        // The shield.
        val cx = w / 2f
        val cy = h * 0.62f
        val r = 62f * s * (0.97f + 0.06f * wave(t, 3.2f))
        pen.glowDisc(canvas, cx, cy, r * 1.8f, Palette.CYAN, 0.28f)
        path.reset()
        for (k in 0 until 6) {
            val a = (-90f + 60f * k) * Math.PI.toFloat() / 180f
            val x = cx + r * cos(a)
            val y = cy + r * 1.1f * sin(a)
            if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        pen.fill.shader = null
        pen.fill.color = Palette.CYAN.withAlpha(0.08f)
        canvas.drawPath(path, pen.fill)
        pen.stroke.color = Palette.CYAN
        pen.stroke.strokeWidth = (2.5f * s).coerceAtLeast(0.8f)
        canvas.drawPath(path, pen.stroke)
        pen.ring(canvas, cx, cy, r * 0.6f, 1.5f * s, Palette.TEAL, 4f * s, 5f * s, t / 30f)
        pen.corners(canvas, w, h, s)
    }

    private fun buildPath(points: FloatArray, sx: Float, sy: Float) {
        path.reset()
        for (i in points.indices step 2) {
            val x = points[i] * sx
            val y = points[i + 1] * sy
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
    }
}
