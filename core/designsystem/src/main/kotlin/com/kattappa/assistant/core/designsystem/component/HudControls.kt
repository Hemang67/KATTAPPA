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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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

/** Screen title with an optional back button, e.g. "KATTAPPA SETTINGS". */
@Composable
fun HudHeader(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .size(44.dp)
                    .border(1.dp, KattappaColors.panelStroke, PanelShape)
                    .clickable(onClickLabel = "Back", role = Role.Button, onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = KattappaColors.cyan)
            }
        }
        Text(
            title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge.copy(shadow = CyanGlow),
            color = KattappaColors.cyan,
            textAlign = TextAlign.Center,
        )
        if (onBack != null) Spacer(Modifier.width(44.dp))
    }
}
