package com.kattappa.assistant.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kattappa.assistant.core.designsystem.theme.CyanGlow
import com.kattappa.assistant.core.designsystem.theme.KattappaColors

private val PanelShape = CutCornerShape(10.dp)

/** A bordered HUD panel: icon, title, subtitle, a trailing control and optional content below. */
@Composable
fun HudPanel(
    title: String,
    subtitle: String?,
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(KattappaColors.panelFill, PanelShape)
            .border(1.dp, KattappaColors.panelStroke, PanelShape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = KattappaColors.cyan, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = KattappaColors.text)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted)
                }
            }
            trailing()
        }
        content()
    }
}

/** Segmented choice, e.g. English | हिंदी | ગુજરાતી. */
@Composable
fun <T> HudSegmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.border(1.dp, KattappaColors.panelStroke, PanelShape)) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                Modifier
                    .weight(1f)
                    .clickable(role = Role.RadioButton) { onSelect(option) }
                    .background(
                        if (isSelected) KattappaColors.cyan.copy(alpha = 0.18f) else KattappaColors.panelFill,
                        PanelShape,
                    )
                    .then(if (isSelected) Modifier.border(1.dp, KattappaColors.cyan, PanelShape) else Modifier)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) KattappaColors.text else KattappaColors.muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Switch in HUD colours. A null [onCheckedChange] renders it disabled (read-only status). */
@Composable
fun HudSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = onCheckedChange != null,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = KattappaColors.cyan,
            checkedTrackColor = KattappaColors.cyan.copy(alpha = 0.35f),
            checkedBorderColor = KattappaColors.cyan,
            uncheckedThumbColor = KattappaColors.muted,
            uncheckedTrackColor = KattappaColors.bgTop,
            uncheckedBorderColor = KattappaColors.panelStroke,
        ),
    )
}

/** Outlined HUD button; [warning] switches it to the amber "needs attention" colour. */
@Composable
fun HudButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, warning: Boolean = false) {
    val color = if (warning) KattappaColors.warning else KattappaColors.cyan
    OutlinedButton(onClick = onClick, modifier = modifier, shape = PanelShape, border = BorderStroke(1.dp, color)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/**
 * Screen header, e.g. "KATTAPPA SETTINGS". Follows the usual top-app-bar pattern (back arrow at the start in a 48 dp
 * touch target, one-line title after it, announced as a heading) in the HUD style: no solid background, only a soft
 * cyan glow behind the title and a fading hairline with a bright notch under the bar, so whatever is behind shows
 * through.
 */
@Composable
fun HudHeader(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                // A glow that rises from the hairline and fades to nothing at the top (no hard edge), then the hairline
                // itself: transparent at the far end, brightest on the left.
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, KattappaColors.cyan.copy(alpha = 0.13f))))
                val y = size.height - 1.dp.toPx()
                drawLine(
                    Brush.horizontalGradient(listOf(KattappaColors.cyan.copy(alpha = 0.7f), KattappaColors.cyan.copy(alpha = 0.15f), Color.Transparent)),
                    Offset(0f, y),
                    Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
                drawRect(KattappaColors.cyan, Offset(16.dp.toPx(), y - 1.dp.toPx()), Size(40.dp.toPx(), 3.dp.toPx()))
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .size(48.dp)
                    .background(KattappaColors.panelFill, PanelShape)
                    .border(1.dp, KattappaColors.panelStroke, PanelShape)
                    .clickable(onClickLabel = "Back", role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = KattappaColors.cyan)
            }
            Spacer(Modifier.width(16.dp))
        }
        Text(
            title,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
                .semantics { heading() },
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 15.sp, letterSpacing = 1.sp, shadow = CyanGlow),
            color = KattappaColors.cyan,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Fades the top [height] of a scrolling list to transparent, so rows slide softly under a transparent header instead
 * of being cut off in a hard line.
 */
fun Modifier.fadeTopEdge(height: Dp = 20.dp): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = height.toPx()),
            size = Size(size.width, height.toPx()),
            blendMode = BlendMode.DstIn,
        )
    }
