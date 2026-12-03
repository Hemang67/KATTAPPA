package com.kattappa.assistant.feature.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kattappa.assistant.core.designsystem.component.KMark
import com.kattappa.assistant.core.designsystem.component.ThemedBackground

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

/**
 * The overlay: the look dimmed under a dark scrim, with the K mark in the middle and, in white under it, what was said
 * and answered (never a hint). A tap on the core listens again (or stops listening); a tap anywhere else closes it.
 */
@Composable
fun OverlayScreen(state: OverlayUiState, onCoreTap: () -> Unit, onDismiss: () -> Unit) {
    val noRipple = remember { MutableInteractionSource() }
    val tapCore by rememberUpdatedState(onCoreTap)
    ThemedBackground(
        state = state.coreState,
        level = state.level,
        modifier = Modifier.clickable(interactionSource = noRipple, indication = null, onClick = onDismiss),
    ) {
        Box(Modifier.fillMaxSize().background(Color(0xB3050A12)))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val centre = BiasAlignment(0f, -0.06f)
            KMark(size = maxWidth * 0.23f, modifier = Modifier.align(centre))
            Box(
                Modifier
                    .align(centre)
                    .size(maxWidth * 0.56f)
                    .testTag("overlayCore")
                    .pointerInput(Unit) { detectTapGestures(onTap = { tapCore() }) },
            )
        }
        SpokenWords(state.userLine, state.replyLine)
    }
}
