package com.kattappa.assistant.core.designsystem.theme.painters

import android.graphics.Canvas
import android.graphics.Paint
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter

/** Home H: a ring of 72 bars that dance like a voice visualiser, following the microphone while listening or speaking. */
internal object VoiceRingPainter : ThemePainter {
    private val pen = Pen()
    private const val BARS = 72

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
        val follow = if (frame.state == CoreState.Listening || frame.state == CoreState.Speaking) 0.6f else 0f

        pen.backdrop(canvas, w, h, cx, cy)
        pen.corners(canvas, w, h, s)
        pen.glowDisc(canvas, cx, cy, 170f * s, Palette.CYAN, 0.16f)

        pen.stroke.pathEffect = null
        pen.stroke.shader = null
        pen.stroke.strokeCap = Paint.Cap.ROUND
        pen.stroke.strokeWidth = (3f * s).coerceAtLeast(1f)
        val inner = 88f * s
        for (i in 0 until BARS) {
            val angle = (i.toFloat() / BARS) * 2f * Math.PI.toFloat() - Math.PI.toFloat() / 2f
            val idle = wave(t, 2.99f / e, i * 0.08f) *
                wave(t, 4.83f / e, i * 0.027f)
            val v = idle * (1f - follow) + level * follow * (0.6f + 0.4f * wave(t, 0.4f, i * 0.13f))
            val length = (8f + 46f * v) * s
            val ca = kotlin.math.cos(angle)
            val sa = kotlin.math.sin(angle)
            pen.stroke.color = accent.withAlpha(0.45f + 0.55f * v)
            canvas.drawLine(cx + ca * inner, cy + sa * inner, cx + ca * (inner + length), cy + sa * (inner + length), pen.stroke)
        }
        pen.stroke.strokeCap = Paint.Cap.BUTT

        pen.ring(canvas, cx, cy, 78f * s, 2f * s, accent.withAlpha(0.5f))
        pen.ring(canvas, cx, cy, 66f * s, 1.5f * s, Palette.TEXT.withAlpha(0.45f), 3f * s, 9f * s, t / 25f * e)
        pen.ring(canvas, cx, cy, 162f * s, 2f * s, Palette.TEAL.withAlpha(0.9f), 60f * s, 30f * s, -t / 40f * e)
        pen.disc(canvas, cx, cy, 58f * s * (0.96f + 0.06f * wave(t, 3.2f / e)), Palette.BG_TOP.withAlpha(0.6f))
    }
}
