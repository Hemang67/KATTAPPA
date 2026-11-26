package com.kattappa.assistant.feature.launcher

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kattappa.assistant.core.designsystem.component.HudBackground
import com.kattappa.assistant.core.designsystem.motion.rememberReducedMotion
import com.kattappa.assistant.core.designsystem.theme.CyanGlow
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.core.designsystem.theme.Orbitron

/** Cold-start splash. [stepIndex] is the real start-up step running now; progress follows it. */
@Composable
fun SplashContent(stepIndex: Int, steps: List<String>) {
    HudBackground {
        Column(
            Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            KEmblem(size = 200.dp)
            Spacer(Modifier.height(28.dp))
            Text("KATTAPPA", style = MaterialTheme.typography.displayMedium.copy(shadow = CyanGlow), color = KattappaColors.cyan)
            Text("YOUR PERSONAL AI ASSISTANT", style = MaterialTheme.typography.labelMedium, color = KattappaColors.muted)
            Spacer(Modifier.weight(0.8f))
            val step = steps.getOrNull(stepIndex).orEmpty()
            Text("${step.uppercase()}…", style = MaterialTheme.typography.labelMedium, color = KattappaColors.text)
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { (stepIndex + 1f) / steps.size.coerceAtLeast(1) },
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(6.dp),
                color = KattappaColors.cyan,
                trackColor = KattappaColors.cyan.copy(alpha = 0.15f),
                drawStopIndicator = {},
            )
            Spacer(Modifier.weight(0.6f))
        }
    }
}

/** Original KATTAPPA emblem: a "K" inside segmented HUD rings. */
@Composable
fun KEmblem(size: Dp, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val rotation by rememberInfiniteTransition(label = "emblem").animateFloat(
        initialValue = 0f,
        targetValue = if (reduced) 0f else 360f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing)),
        label = "rotation",
    )
    Box(modifier.size(size).semantics { contentDescription = "KATTAPPA emblem" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(
                Brush.radialGradient(listOf(KattappaColors.cyan.copy(alpha = 0.45f), Color.Transparent), center, r),
                radius = r,
            )
            rotate(rotation) {
                for (i in 0 until 12) {
                    drawArc(
                        color = KattappaColors.cyan.copy(alpha = if (i % 3 == 0) 0.95f else 0.5f),
                        startAngle = i * 30f,
                        sweepAngle = 18f,
                        useCenter = false,
                        topLeft = Offset(center.x - r * 0.88f, center.y - r * 0.88f),
                        size = Size(r * 1.76f, r * 1.76f),
                        style = Stroke(width = r * 0.07f),
                    )
                }
            }
            drawCircle(KattappaColors.cyan, radius = r * 0.6f, style = Stroke(width = r * 0.03f))
            drawCircle(KattappaColors.bgBottom.copy(alpha = 0.85f), radius = r * 0.58f)
        }
        Text(
            "K",
            fontFamily = Orbitron,
            fontSize = (size.value * 0.36f).sp,
            color = KattappaColors.text,
            style = MaterialTheme.typography.displayLarge.copy(shadow = CyanGlow),
        )
    }
}
