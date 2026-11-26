package com.kattappa.assistant.core.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.motion.coreMotionFor
import com.kattappa.assistant.core.designsystem.motion.rememberReducedMotion
import com.kattappa.assistant.core.designsystem.theme.KattappaColors

/**
 * The single interactive element of the home screen: concentric HUD rings around a glowing
 * microphone. [level] (0..1) is the live microphone level and brightens the glow.
 */
@Composable
fun KattappaCore(
    state: CoreState,
    level: Float,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 240.dp,
) {
    val motion = coreMotionFor(state, rememberReducedMotion())
    val transition = rememberInfiniteTransition(label = "core")
    val rotation: State<Float> = if (motion.ringRotationMillis > 0) {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(motion.ringRotationMillis, easing = LinearEasing)),
            label = "rotation",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val pulse: State<Float> = if (motion.pulseScale > 1f) {
        transition.animateFloat(
            initialValue = 1f,
            targetValue = motion.pulseScale,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "pulse",
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }
    val glow by animateFloatAsState(
        targetValue = (motion.glowAlpha + level.coerceIn(0f, 1f) * 0.3f).coerceAtMost(1f),
        label = "glow",
    )

    Box(
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = "KATTAPPA core"
                stateDescription = state.name
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap,
                onLongClick = onLongPress,
            ),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCore(motion.accent, glow, rotation.value, pulse.value)
        }
    }
}

private fun DrawScope.drawCore(accent: Color, glow: Float, rotation: Float, pulse: Float) {
    val r = size.minDimension / 2f
    val c = center

    // Halo
    drawCircle(
        brush = Brush.radialGradient(
            0f to accent.copy(alpha = glow * 0.55f),
            0.55f to accent.copy(alpha = glow * 0.18f),
            1f to Color.Transparent,
            center = c,
            radius = r,
        ),
        radius = r,
    )

    // Outer segmented ring, slowly rotating
    val outer = r * 0.86f
    rotate(rotation, c) {
        for (i in 0 until 24) {
            val major = i % 6 == 0
            drawArc(
                color = accent.copy(alpha = if (major) 0.95f else 0.55f),
                startAngle = i * 15f,
                sweepAngle = if (major) 11f else 7f,
                useCenter = false,
                topLeft = Offset(c.x - outer, c.y - outer),
                size = Size(outer * 2, outer * 2),
                style = Stroke(width = r * if (major) 0.045f else 0.028f, cap = StrokeCap.Butt),
            )
        }
    }

    // Counter-rotating dashed ring
    rotate(-rotation * 1.5f, c) {
        drawCircle(
            color = KattappaColors.teal.copy(alpha = 0.9f),
            radius = r * 0.74f,
            center = c,
            style = Stroke(
                width = r * 0.012f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * 0.06f, r * 0.04f)),
            ),
        )
    }

    // Thin steady ring
    drawCircle(accent.copy(alpha = 0.45f), radius = r * 0.66f, center = c, style = Stroke(width = r * 0.008f))

    // Inner glowing disc + microphone
    scale(pulse, c) {
        val inner = r * 0.5f
        drawCircle(
            brush = Brush.radialGradient(
                0f to accent.copy(alpha = 0.35f * glow + 0.1f),
                1f to KattappaColors.bgBottom.copy(alpha = 0.9f),
                center = c,
                radius = inner,
            ),
            radius = inner,
            center = c,
        )
        drawCircle(accent, radius = inner, center = c, style = Stroke(width = r * 0.025f))
        drawMicGlyph(c, inner * 0.62f, KattappaColors.text)
    }
}

/** Simple microphone: capsule, cradle arc, stem and base. */
private fun DrawScope.drawMicGlyph(c: Offset, h: Float, color: Color) {
    val w = h * 0.42f
    val stroke = h * 0.07f
    drawRoundRect(
        color = color,
        topLeft = Offset(c.x - w / 2, c.y - h * 0.55f),
        size = Size(w, h * 0.68f),
        cornerRadius = CornerRadius(w / 2, w / 2),
    )
    val arcW = w * 1.75f
    drawArc(
        color = color,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(c.x - arcW / 2, c.y - h * 0.32f),
        size = Size(arcW, h * 0.6f),
        style = Stroke(width = stroke, cap = StrokeCap.Round),
    )
    drawLine(color, Offset(c.x, c.y + h * 0.28f), Offset(c.x, c.y + h * 0.42f), stroke, StrokeCap.Round)
    drawLine(color, Offset(c.x - w * 0.6f, c.y + h * 0.42f), Offset(c.x + w * 0.6f, c.y + h * 0.42f), stroke, StrokeCap.Round)
}
