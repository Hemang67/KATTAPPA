package com.kattappa.assistant.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.kattappa.assistant.core.designsystem.theme.KattappaColors

/** Navy gradient with thin HUD corner frames and a glowing floor ring. */
@Composable
fun HudBackground(
    modifier: Modifier = Modifier,
    showFloorRing: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(KattappaColors.bgTop, KattappaColors.bgBottom, KattappaColors.bgTop)))
            .drawBehind {
                drawCornerFrames()
                if (showFloorRing) drawFloorRing()
            },
        content = content,
    )
}

private fun DrawScope.drawCornerFrames() {
    val line = KattappaColors.cyan.copy(alpha = 0.35f)
    val inset = size.minDimension * 0.04f
    val len = size.minDimension * 0.16f
    val w = size.minDimension * 0.004f
    listOf(
        Offset(inset, inset) to Offset(1f, 1f),
        Offset(size.width - inset, inset) to Offset(-1f, 1f),
        Offset(inset, size.height - inset) to Offset(1f, -1f),
        Offset(size.width - inset, size.height - inset) to Offset(-1f, -1f),
    ).forEach { (corner, dir) ->
        drawLine(line, corner, corner + Offset(len * dir.x, 0f), w)
        drawLine(line, corner, corner + Offset(0f, len * dir.y), w)
    }
}

private fun DrawScope.drawFloorRing() {
    val cx = size.width / 2
    val cy = size.height * 0.93f
    for (i in 0 until 4) {
        val rx = size.width * (0.42f - i * 0.09f)
        val ry = rx * 0.16f
        drawOval(
            color = KattappaColors.cyan.copy(alpha = 0.55f - i * 0.1f),
            topLeft = Offset(cx - rx, cy - ry),
            size = Size(rx * 2, ry * 2),
            style = Stroke(width = size.minDimension * (0.004f - i * 0.0006f)),
        )
    }
    val glowW = size.width * 0.18f
    drawOval(
        brush = Brush.radialGradient(
            listOf(KattappaColors.cyan.copy(alpha = 0.45f), Color.Transparent),
            center = Offset(cx, cy),
            radius = glowW,
        ),
        topLeft = Offset(cx - glowW, cy - size.width * 0.03f),
        size = Size(glowW * 2, size.width * 0.06f),
    )
}
