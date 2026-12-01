package com.kattappa.assistant.core.designsystem.theme

import android.graphics.Canvas
import com.kattappa.assistant.core.designsystem.motion.CoreState

/** What a theme needs to know besides the time: what the assistant is doing and how loud the microphone is (0..1). */
data class ThemeFrame(val state: CoreState, val level: Float)

/**
 * One Home theme, drawn on a plain Android canvas so the same drawing can be shown in Compose (Home, the previews in
 * Settings) and, later, behind the lock screen. It must draw something sensible at any size, in any state, at any time.
 */
fun interface ThemePainter {
    fun draw(canvas: Canvas, width: Float, height: Float, timeSeconds: Float, frame: ThemeFrame)
}
