package com.kattappa.assistant.feature.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kattappa.assistant.core.designsystem.component.KattappaCore
import com.kattappa.assistant.core.designsystem.component.Waveform
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.CyanGlow
import com.kattappa.assistant.core.designsystem.theme.KattappaColors

/** Hosts the overlay: starts listening whenever it comes on screen, goes away when the view model says so. */
@Composable
fun OverlayRoute(onClose: () -> Unit, viewModel: OverlayViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onShown()
        onPauseOrDispose { viewModel.onHidden() }
    }
    LaunchedEffect(viewModel) { viewModel.closeRequests.collect { onClose() } }
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.openSettingsRequests.collect {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("kattappa://settings"))
                        .setPackage(context.packageName)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            onClose()
        }
    }
    OverlayScreen(state = state, onCoreTap = viewModel::onCoreTap, onDismiss = onClose)
}

/** The core and the two subtitle lines over a dark scrim; a tap outside the core closes it. */
@Composable
fun OverlayScreen(state: OverlayUiState, onCoreTap: () -> Unit, onDismiss: () -> Unit) {
    val noRipple = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xE6050A12))
            .clickable(interactionSource = noRipple, indication = null, onClick = onDismiss)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Text(
            "KATTAPPA",
            style = MaterialTheme.typography.headlineMedium.copy(shadow = CyanGlow),
            color = KattappaColors.cyan,
        )
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val listening = state.coreState == CoreState.Listening
            Waveform(level = state.level, active = listening, mirrored = false, modifier = Modifier.weight(1f))
            KattappaCore(state = state.coreState, level = state.level, onTap = onCoreTap, onLongPress = {}, size = 180.dp)
            Waveform(level = state.level, active = listening, mirrored = true, modifier = Modifier.weight(1f))
        }
        Subtitles(state.userLine, state.replyLine)
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Subtitles(userLine: String?, replyLine: String?) {
    Column(
        Modifier.fillMaxWidth().padding(top = 24.dp).heightIn(min = 96.dp, max = 240.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (userLine != null) {
            Text("“$userLine”", style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted, textAlign = TextAlign.Center, maxLines = 2)
        }
        if (replyLine != null) {
            Text(replyLine, style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text, textAlign = TextAlign.Center)
        }
    }
}
