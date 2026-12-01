package com.kattappa.assistant.core.designsystem.theme.painters

import android.graphics.Canvas
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.sqrt

/** Home D: a web of drifting nodes that link up, with pulses of light running to a glowing centre. */
internal object NeuralNetPainter : ThemePainter {
    private val pen = Pen()
    private const val COUNT = 44
    private const val PULSES = 5

    private class Node(val fx: Float, val fy: Float, val speedX: Float, val speedY: Float, val phaseX: Float, val phaseY: Float)

    private val nodes: List<Node> = run {
        val rnd = Seeded(9)
        List(COUNT) { Node(rnd.next(), rnd.next(), 0.15f + rnd.next() * 0.35f, 0.15f + rnd.next() * 0.35f, rnd.next() * 6.28f, rnd.next() * 6.28f) }
    }
    private val xs = FloatArray(COUNT)
    private val ys = FloatArray(COUNT)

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
        for ((i, n) in nodes.withIndex()) {
            xs[i] = n.fx * w + 24f * s * sin(t * n.speedX * e + n.phaseX)
            ys[i] = n.fy * h + 24f * s * cos(t * n.speedY * e + n.phaseY)
        }

        // Links between nodes that are close, fading with distance.
        val reach = 120f * s
        pen.stroke.pathEffect = null
        pen.stroke.shader = null
        pen.stroke.strokeWidth = (1f * s).coerceAtLeast(0.5f)
        for (i in 0 until COUNT) for (j in i + 1 until COUNT) {
            val dx = xs[i] - xs[j]
            val dy = ys[i] - ys[j]
            val d = sqrt(dx * dx + dy * dy)
            if (d < reach) {
                pen.stroke.color = Palette.CYAN.withAlpha(0.28f * (1f - d / reach))
                canvas.drawLine(xs[i], ys[i], xs[j], ys[j], pen.stroke)
            }
        }
        pen.fill.shader = null
        pen.fill.color = Palette.TEXT.withAlpha(0.8f)
        for (i in 0 until COUNT) canvas.drawCircle(xs[i], ys[i], (1.8f * s).coerceAtLeast(0.8f), pen.fill)

        // Pulses travelling from a node to the centre.
        for (k in 0 until PULSES) {
            val p = phaseOf(t * e + k * 0.7f, 3.5f)
            val from = (k * 9 + 3) % COUNT
            val px = xs[from] + (cx - xs[from]) * p
            val py = ys[from] + (cy - ys[from]) * p
            pen.line(canvas, xs[from], ys[from], px, py, 1f * s, Palette.CYAN.withAlpha(0.35f * (1f - p)))
            pen.disc(canvas, px, py, (3f * s).coerceAtLeast(1f), Palette.CYAN.withAlpha(1f - p))
        }

        pen.corners(canvas, w, h, s)

        // The centre.
        pen.glowDisc(canvas, cx, cy, 90f * s * (0.94f + 0.1f * wave(t, 3.2f / e)), accent, 0.45f)
        pen.ring(canvas, cx, cy, 80f * s, 2f * s, accent, 60f * s, 20f * s, t / 30f * e)
        pen.ring(canvas, cx, cy, 64f * s, 1.5f * s, Palette.TEAL, 3f * s, 6f * s, -t / 22f * e)
        pen.disc(canvas, cx, cy, 44f * s, Palette.BG_TOP.withAlpha(0.75f))
        pen.ring(canvas, cx, cy, 44f * s, 2f * s, accent)
    }
}
