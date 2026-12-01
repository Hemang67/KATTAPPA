package com.kattappa.assistant.core.designsystem.theme.painters.lock

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import com.kattappa.assistant.core.designsystem.theme.ThemePainter
import com.kattappa.assistant.core.designsystem.theme.painters.Palette
import com.kattappa.assistant.core.designsystem.theme.painters.Pen
import com.kattappa.assistant.core.designsystem.theme.painters.Seeded
import com.kattappa.assistant.core.designsystem.theme.painters.phaseOf
import com.kattappa.assistant.core.designsystem.theme.painters.wave
import com.kattappa.assistant.core.designsystem.theme.painters.withAlpha
import kotlin.math.cos
import kotlin.math.sin

/** Lock D: the glowing edge of a planet, an aurora drifting above it, a satellite crossing and a field of stars. */
internal object PlanetHorizonPainter : ThemePainter {
    private val pen = Pen()
    private const val STARS = 90

    private class Star(val fx: Float, val fy: Float, val big: Boolean, val phase: Float, val period: Float)

    private val stars: List<Star> = Seeded(11).let { r -> List(STARS) { Star(r.next(), r.next() * 0.62f, r.next() < 0.15f, r.next(), 2f + r.next() * 3f) } }

    override fun draw(canvas: Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        val s = w / 390f
        val t = timeSeconds

        pen.fill.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0xFF010308.toInt(), 0xFF04112A.toInt(), 0xFF07203A.toInt()), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, pen.fill)
        pen.fill.shader = null
        for (star in stars) {
            val a = 0.15f + 0.45f * wave(t, star.period, star.phase)
            pen.disc(canvas, star.fx * w, star.fy * h, ((if (star.big) 2.6f else 1.8f) * s).coerceAtLeast(0.8f), Palette.TEXT.withAlpha(a))
        }

        // Aurora: soft blobs drifting sideways above the horizon.
        aurora(canvas, w / 2f + 90f * s * (wave(t, 9f) - 0.5f) * 2f, h * 0.56f, w * 0.7f, 70f * s, Palette.CYAN, 0.35f)
        aurora(canvas, w / 2f - 110f * s * (wave(t, 12f, 0.3f) - 0.5f) * 2f, h * 0.60f, w * 0.75f, 65f * s, Palette.VIOLET, 0.30f)
        aurora(canvas, w / 2f + 70f * s * (wave(t, 15f, 0.6f) - 0.5f) * 2f, h * 0.64f, w * 0.6f, 55f * s, 0xFF3CFFBE.toInt(), 0.22f)

        // The planet: a huge disc whose top edge glows.
        val cx = w / 2f
        val r = h * 0.62f
        val cy = h * 0.67f + r
        pen.fill.shader = RadialGradient(cx, cy, r * 1.25f, intArrayOf(0x00000000, Palette.CYAN.withAlpha(0.35f), 0x00000000), floatArrayOf(0.78f, 0.82f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r * 1.25f, pen.fill)
        pen.fill.shader = RadialGradient(cx, cy - r * 0.8f, r * 1.2f, intArrayOf(0xFF0B3A4E.toInt(), 0xFF051A2C.toInt(), 0xFF02070D.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, pen.fill)
        pen.fill.shader = null
        pen.ring(canvas, cx, cy, r, 3f * s, Palette.CYAN)

        // A satellite on a wide orbit.
        val angle = (phaseOf(t, 40f) * 2f - 1f) * Math.PI.toFloat() * 0.45f - Math.PI.toFloat() / 2f
        val orbit = r * 1.12f
        pen.ring(canvas, cx, cy, orbit, 1f * s, Palette.CYAN.withAlpha(0.25f), 6f * s, 8f * s)
        val sx = cx + orbit * cos(angle)
        val sy = cy + orbit * sin(angle)
        pen.glowDisc(canvas, sx, sy, 16f * s, Palette.CYAN, 0.7f)
        pen.disc(canvas, sx, sy, (3.5f * s).coerceAtLeast(1.2f), Palette.TEXT)
    }

    private fun aurora(canvas: Canvas, cx: Float, cy: Float, width: Float, height: Float, color: Int, alpha: Float) {
        pen.fill.shader = RadialGradient(cx, cy, (width / 2f).coerceAtLeast(1f), color.withAlpha(alpha), 0x00000000, Shader.TileMode.CLAMP)
        canvas.save()
        canvas.scale(1f, (height / (width / 2f)).coerceAtLeast(0.05f), cx, cy)
        canvas.drawCircle(cx, cy, width / 2f, pen.fill)
        canvas.restore()
        pen.fill.shader = null
    }
}
