package com.kattappa.assistant.core.designsystem.theme

import com.kattappa.assistant.core.designsystem.motion.CoreState

/** How often the animation is redrawn. A phone screen runs at 60 or 120 Hz; redrawing that often all day costs battery. */
object ThemeFramePace {
    fun fps(state: CoreState): Float = when (state) {
        CoreState.Listening, CoreState.Speaking -> 40f
        CoreState.Understanding, CoreState.Attention -> 30f
        else -> 20f
    }
}
