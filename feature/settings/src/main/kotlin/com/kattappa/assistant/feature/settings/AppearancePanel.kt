package com.kattappa.assistant.feature.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kattappa.assistant.core.common.HomeTheme
import com.kattappa.assistant.core.common.LockTheme
import com.kattappa.assistant.core.designsystem.component.HudPanel
import com.kattappa.assistant.core.designsystem.component.ThemedBackground
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.core.designsystem.theme.painterFor

private val CardShape = CutCornerShape(10.dp)

/** A row in Settings that opens a page of its own, showing what is chosen now. */
@Composable
internal fun AppearanceLink(title: String, current: String, home: Boolean, onClick: () -> Unit) {
    HudPanel(
        title = title,
        subtitle = current,
        icon = if (home) Icons.Filled.Home else Icons.Filled.Lock,
        modifier = Modifier.clip(CardShape).clickable(role = Role.Button, onClick = onClick),
        trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = KattappaColors.cyan) },
    )
}

/** One theme: a small live preview, its name and a radio mark. Choosing it changes the screen at once. */
@Composable
private fun ThemeCard(label: String, selected: Boolean, onSelect: () -> Unit, preview: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .border(1.dp, if (selected) KattappaColors.cyan else KattappaColors.panelStroke, CardShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 64.dp, height = 112.dp).clip(CutCornerShape(6.dp))) { preview() }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = KattappaColors.text)
            Text(if (selected) "In use" else "Tap to use", style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted)
        }
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = KattappaColors.cyan, unselectedColor = KattappaColors.muted),
        )
    }
}

@Composable
internal fun HomeThemeCard(theme: HomeTheme, selected: Boolean, onSelect: () -> Unit) {
    ThemeCard(theme.label, selected, onSelect) { ThemedBackground(theme = theme, state = CoreState.Idle, level = 0f) }
}

@Composable
internal fun LockThemeCard(theme: LockTheme, selected: Boolean, onSelect: () -> Unit) {
    val painter = remember(theme) { painterFor(theme) }
    ThemeCard(theme.label, selected, onSelect) { ThemedBackground(painter = painter, state = CoreState.Idle, level = 0f) }
}
