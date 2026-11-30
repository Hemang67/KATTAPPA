package com.kattappa.assistant.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.HudPanel
import com.kattappa.assistant.core.designsystem.theme.KattappaColors

/** The optional lock-screen picture. Nothing is changed until a button here is pressed. */
@Composable
internal fun WallpaperPanel(state: SettingsUiState, actions: FeatureActions) {
    HudPanel("Lock-screen wallpaper", "A KATTAPPA picture for your lock screen", Icons.Filled.Wallpaper) {
        Spacer(Modifier.height(8.dp))
        Text(
            "Draws the HUD artwork at your screen size and puts it on the lock screen only. Your home screen is not touched. " +
                "Remove puts the lock screen back to the phone's default picture, not the one you had before.",
            style = MaterialTheme.typography.bodyMedium,
            color = KattappaColors.muted,
        )
        Spacer(Modifier.height(8.dp))
        // Stacked: side by side, the long label squeezes "Remove" into a thin strip on a narrow screen.
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HudButton("Set HUD lock-screen wallpaper", actions.onApplyWallpaper)
            HudButton("Remove", actions.onRemoveWallpaper, warning = true)
        }
        if (state.wallpaperBusy) {
            Text("Working…", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.cyan)
        }
        state.wallpaperStatus?.let { status ->
            Text(status, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.text)
            TextButton(onClick = actions.onDismissWallpaper) { Text("OK", color = KattappaColors.muted) }
        }
    }
}
