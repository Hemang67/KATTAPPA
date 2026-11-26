package com.kattappa.assistant.core.designsystem.motion

import androidx.compose.ui.graphics.Color
import com.kattappa.assistant.core.designsystem.theme.KattappaColors

/** What the core is doing; drives its animation. */
enum class CoreState { Idle, Listening, Understanding, AwaitingConfirmation, Speaking, Attention }

/** Animation parameters for one [CoreState]. A rotation of 0 means "do not rotate". */
data class CoreMotion(
    val ringRotationMillis: Int,
    val glowAlpha: Float,
    val pulseScale: Float,
    val accent: Color,
)

fun coreMotionFor(state: CoreState, reducedMotion: Boolean): CoreMotion {
    val base = when (state) {
        CoreState.Idle -> CoreMotion(24000, 0.55f, 1.0f, KattappaColors.cyan)
        CoreState.Listening -> CoreMotion(8000, 0.9f, 1.03f, KattappaColors.cyan)
        CoreState.Understanding -> CoreMotion(3000, 0.75f, 1.0f, KattappaColors.cyan)
        CoreState.AwaitingConfirmation -> CoreMotion(16000, 0.7f, 1.0f, KattappaColors.cyan)
        CoreState.Speaking -> CoreMotion(12000, 0.8f, 1.06f, KattappaColors.cyan)
        CoreState.Attention -> CoreMotion(24000, 0.6f, 1.0f, KattappaColors.warning)
    }
    return if (reducedMotion) base.copy(ringRotationMillis = 0, pulseScale = 1.0f) else base
}
