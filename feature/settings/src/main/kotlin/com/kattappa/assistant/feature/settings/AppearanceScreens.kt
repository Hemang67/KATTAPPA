package com.kattappa.assistant.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kattappa.assistant.core.common.HomeTheme
import com.kattappa.assistant.core.common.LockTheme
import com.kattappa.assistant.core.designsystem.component.HudBackground
import com.kattappa.assistant.core.designsystem.component.HudHeader
import com.kattappa.assistant.core.designsystem.component.fadeTopEdge
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.integration.wallpaper.liveWallpaperIntent

/** The page of Home themes. Choosing one changes Home at once. */
@Composable
fun HomeScreenSettingsRoute(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeScreenSettingsScreen(selected = state.homeTheme, onBack = onBack, onSelect = viewModel::setHomeTheme)
}

@Composable
fun HomeScreenSettingsScreen(selected: HomeTheme, onBack: () -> Unit, onSelect: (HomeTheme) -> Unit) {
    HudBackground(showFloorRing = false) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            HudHeader("HOME SCREEN", onBack = onBack)
            LazyColumn(
                Modifier.fillMaxSize().fadeTopEdge(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        "Pick the look of your home screen. The previews move; the one you choose is on Home straight away.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KattappaColors.muted,
                    )
                }
                items(HomeTheme.entries) { theme -> HomeThemeCard(theme, theme == selected) { onSelect(theme) } }
            }
        }
    }
}

/** The page of lock-screen themes, and how to put the chosen one on the lock screen. */
@Composable
fun LockScreenSettingsRoute(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LockScreenSettingsScreen(
        state = state,
        onBack = onBack,
        onSelect = viewModel::setLockTheme,
        actions = FeatureActions(
            onApplyWallpaper = viewModel::applyWallpaper,
            onRemoveWallpaper = viewModel::removeWallpaper,
            onDismissWallpaper = viewModel::dismissWallpaperStatus,
        ),
        onSetAnimated = { runCatching { context.startActivity(liveWallpaperIntent(context)) } },
    )
}

@Composable
fun LockScreenSettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onSelect: (LockTheme) -> Unit,
    actions: FeatureActions,
    onSetAnimated: () -> Unit,
) {
    HudBackground(showFloorRing = false) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            HudHeader("LOCK SCREEN", onBack = onBack)
            LazyColumn(
                Modifier.fillMaxSize().fadeTopEdge(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        "Pick the look of your lock screen. Android draws the clock and notifications on top.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KattappaColors.muted,
                    )
                }
                items(LockTheme.entries) { theme -> LockThemeCard(theme, theme == state.lockTheme) { onSelect(theme) } }
                item { WallpaperPanel(state, actions, onSetAnimated) }
            }
        }
    }
}
