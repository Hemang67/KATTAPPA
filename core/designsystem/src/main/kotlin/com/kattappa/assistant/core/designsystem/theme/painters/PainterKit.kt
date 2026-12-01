package com.kattappa.assistant.core.designsystem.theme.painters

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.ThemeFrame
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** The HUD colours as packed ARGB ints, for painters that draw on a plain canvas. */
internal object Palette {
    const val BG_TOP = 0xFF03070D.toInt()
    const val BG_BOTTOM = 0xFF071426.toInt()
    const val CYAN = 0xFF22E4FF.toInt()
    const val TEAL = 0xFF0A8FA8.toInt()
    const val TEXT = 0xFFDFF8FF.toInt()
    const val WARNING = 0xFFFFB020.toInt()
    const val VIOLET = 0xFF7A5CFF.toInt()
    const val DEEP = 0xFF0B3040.toInt()
}

internal fun Int.withAlpha(alpha: Float): Int {
    val a = if (alpha.isNaN()) 0f else alpha.coerceIn(0f, 1f)
    return (this and 0x00FFFFFF) or ((a * 255f + 0.5f).toInt() shl 24)
}

/** The microphone level made safe: NaN, negative or huge values become something drawable. */
internal fun ThemeFrame.safeLevel(): Float = if (level.isNaN()) 0f else level.coerceIn(0f, 1f)

/** How lively the theme should look: calmer when idle, faster while listening or thinking. */
internal fun ThemeFrame.energy(): Float = when (state) {
    CoreState.Listening, CoreState.Understanding -> 1.6f
    CoreState.Speaking -> 1.3f
    CoreState.AwaitingConfirmation -> 1.2f
    CoreState.Idle, CoreState.Attention -> 1f
}

/** The main ring colour: amber while something needs attention, cyan otherwise. */
internal fun ThemeFrame.accent(): Int = if (state == CoreState.Attention) Palette.WARNING else Palette.CYAN

/** A small repeatable pseudo-random source, so seeded layouts (cells, stars, nodes) are the same on every frame. */
internal class Seeded(seed: Int) {
    private var s = seed
    fun next(): Float {
        s = (s * 9301 + 49297) % 233280
        if (s < 0) s += 233280
        return s / 233280f
    }
}

/** 0..1 sine wave with the given period; [phase] shifts it by a fraction of a period. */
internal fun wave(timeSeconds: Float, periodSeconds: Float, phase: Float = 0f): Float =
    0.5f + 0.5f * sin((timeSeconds / periodSeconds + phase) * 2f * PI.toFloat())

/** 0..1 sawtooth: how far through the current period we are. */
internal fun phaseOf(timeSeconds: Float, periodSeconds: Float): Float {
    val p = timeSeconds / periodSeconds
    return p - floor(p)
}

internal fun cosDeg(deg: Float): Float = cos(deg * PI.toFloat() / 180f)
internal fun sinDeg(deg: Float): Float = sin(deg * PI.toFloat() / 180f)

/** Paints and drawing helpers one painter reuses every frame (painters draw on the main thread, one at a time). */
internal class Pen {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.BUTT }

    fun backdrop(canvas: Canvas, w: Float, h: Float, cx: Float, cy: Float, glow: Int = Palette.DEEP) {
        fill.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(Palette.BG_TOP, Palette.BG_BOTTOM, Palette.BG_TOP), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, fill)
        fill.shader = RadialGradient(cx, cy, (w * 1.1f).coerceAtLeast(1f), glow.withAlpha(0.9f), 0x00000000, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, fill)
        fill.shader = null
    }

    fun corners(canvas: Canvas, w: Float, h: Float, s: Float, color: Int = Palette.TEAL) {
        stroke.shader = null
        stroke.pathEffect = null
        stroke.color = color
        stroke.strokeWidth = (2f * s).coerceAtLeast(0.5f)
        val inset = 24f * s
        val len = 40f * s
        for ((x, dx) in listOf(inset to 1f, (w - inset) to -1f)) for ((y, dy) in listOf(inset to 1f, (h - inset) to -1f)) {
            canvas.drawLine(x, y, x + len * dx, y, stroke)
            canvas.drawLine(x, y, x, y + len * dy, stroke)
        }
    }

    /** A ring whose dashes travel round it: [turns] is the rotation as a number of full turns (any value). */
    fun ring(canvas: Canvas, cx: Float, cy: Float, r: Float, width: Float, color: Int, on: Float = 0f, off: Float = 0f, turns: Float = 0f) {
        if (r <= 0f) return
        stroke.shader = null
        stroke.color = color
        stroke.strokeWidth = width.coerceAtLeast(0.5f)
        stroke.pathEffect = if (on > 0f && off > 0f) {
            val circumference = 2f * PI.toFloat() * r
            DashPathEffect(floatArrayOf(on, off), (turns - floor(turns)) * circumference)
        } else {
            null
        }
        canvas.drawCircle(cx, cy, r, stroke)
        stroke.pathEffect = null
    }

    fun glowDisc(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, alpha: Float) {
        if (r <= 0f) return
        fill.shader = RadialGradient(
            cx, cy, r, intArrayOf(color.withAlpha(alpha), color.withAlpha(alpha * 0.3f), 0x00000000), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, fill)
        fill.shader = null
    }

    fun disc(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        if (r <= 0f) return
        fill.shader = null
        fill.color = color
        canvas.drawCircle(cx, cy, r, fill)
    }

    fun line(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int) {
        stroke.shader = null
        stroke.pathEffect = null
        stroke.color = color
        stroke.strokeWidth = width.coerceAtLeast(0.5f)
        canvas.drawLine(x1, y1, x2, y2, stroke)
    }

    fun ellipse(canvas: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, width: Float, color: Int) {
        if (rx <= 0f || ry <= 0f) return
        stroke.shader = null
        stroke.pathEffect = null
        stroke.color = color
        stroke.strokeWidth = width.coerceAtLeast(0.5f)
        canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, stroke)
    }
}
