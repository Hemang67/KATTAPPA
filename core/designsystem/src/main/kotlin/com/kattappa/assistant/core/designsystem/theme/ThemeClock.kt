package com.kattappa.assistant.core.designsystem.theme

/**
 * The animation time of a theme. It only moves while [running] (the screen is resumed), and one step is capped, so a
 * long pause between two frames never makes the animation jump.
 */
class ThemeClock {
    var running: Boolean = false
    var seconds: Float = 0f
        private set

    fun advance(deltaSeconds: Float) {
        if (!running || !(deltaSeconds > 0f)) return
        seconds += deltaSeconds.coerceAtMost(MAX_STEP_SECONDS)
    }

    private companion object {
        const val MAX_STEP_SECONDS = 1f
    }
}
