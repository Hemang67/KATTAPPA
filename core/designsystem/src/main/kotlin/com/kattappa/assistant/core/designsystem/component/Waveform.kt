package com.kattappa.assistant.core.designsystem.component

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.kattappa.assistant.core.designsystem.motion.rememberReducedMotion
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import kotlin.math.PI
import kotlin.math.sin

private const val BARS = 18

/** Fixed bar profile: tall near the core, tapering outwards. */
private val profile = FloatArray(BARS) { i ->
    val t = i / (BARS - 1f)
    val wobble = sin(i * 1.7f)
    (0.25f + 0.75f * (1f - t)) * (0.6f + 0.4f * wobble * wobble)
}

/** Audio bars beside the core. [level] is 0..1; [mirrored] puts the tall end on the left. Width comes from [modifier]. */
@Composable
fun Waveform(level: Float, active: Boolean, mirrored: Boolean, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val phase by rememberInfiniteTransition(label = "wave").animateFloat(
        initialValue = 0f,
        targetValue = if (active && !reduced) (2 * PI).toFloat() else 0f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Restart),
        label = "phase",
    )
    val amplitude = if (active) 0.25f + 0.75f * level.coerceIn(0f, 1f) else 0.18f
    Canvas(modifier.height(56.dp)) {
        val gap = size.width / BARS
        for (i in 0 until BARS) {
            val idx = if (mirrored) i else BARS - 1 - i
            val jitter = if (active) 0.85f + 0.15f * sin(phase + idx * 0.9f) else 1f
            val h = size.height * profile[idx] * amplitude * jitter
            val x = gap * i + gap / 2
            drawLine(
                color = KattappaColors.cyan.copy(alpha = 0.35f + 0.6f * profile[idx]),
                start = Offset(x, size.height / 2 - h / 2),
                end = Offset(x, size.height / 2 + h / 2),
                strokeWidth = gap * 0.45f,
                cap = StrokeCap.Round,
            )
        }
    }
}
