package com.kattappa.assistant.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import com.kattappa.assistant.core.designsystem.theme.KattappaColors

private val Violet = Color(0xFF7A5CFF)

/** The K in a 100 x 100 box: a stem and two arms, drawn as a heavy stroke. */
private fun kPath(): Path = Path().apply {
    moveTo(32f, 20f); lineTo(32f, 80f)
    moveTo(34f, 55f); lineTo(66f, 20f)
    moveTo(44f, 48f); lineTo(68f, 80f)
}

/**
 * The KATTAPPA mark, the "Glitch K": a heavy K cut into three horizontal slices that slip sideways (cyan, white in the
 * middle, cyan), with a violet ghost behind. With a [tint] every part uses that one colour.
 */
@Composable
fun KMark(size: Dp, modifier: Modifier = Modifier, tint: Color? = null) {
    Canvas(modifier.size(size)) {
        val unit = this.size.minDimension / 100f
        scale(unit, unit, pivot = Offset.Zero) {
            drawK(4f, 2f, (tint ?: Violet).copy(alpha = 0.75f))
            slice(0f, 40f, -3f, tint ?: KattappaColors.cyan)
            slice(40f, 60f, 4f, tint ?: Color.White)
            slice(60f, 100f, -2f, tint ?: KattappaColors.cyan)
        }
    }
}

private fun DrawScope.slice(top: Float, bottom: Float, dx: Float, color: Color) {
    clipRect(left = 0f, top = top, right = 100f, bottom = bottom) { drawK(dx, 0f, color) }
}

private fun DrawScope.drawK(dx: Float, dy: Float, color: Color) {
    translate(dx, dy) { drawPath(kPath(), color, style = Stroke(width = 10f, join = StrokeJoin.Miter)) }
}
