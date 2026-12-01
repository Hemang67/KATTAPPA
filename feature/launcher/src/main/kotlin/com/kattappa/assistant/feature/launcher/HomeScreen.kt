package com.kattappa.assistant.feature.launcher

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kattappa.assistant.core.designsystem.component.KMark
import com.kattappa.assistant.core.designsystem.component.ThemedBackground
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.integration.system.SystemIntents
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun HomeRoute(onOpenSettings: () -> Unit, onOpenDrawer: () -> Unit = {}, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val splashStep by viewModel.splashStep.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val activity = context.findActivity()
        val canAskAgain = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
        viewModel.onMicPermissionResult(granted, canAskAgain)
    }

    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), viewModel::onContactsPermissionResult)
    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), viewModel::onCallPermissionResult)

    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        // Leaving the home screen stops listening/speaking and releases the microphone.
        onPauseOrDispose { viewModel.onPause() }
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                HomeEvent.OpenSettings -> onOpenSettings()
                HomeEvent.RequestMicPermission -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
                HomeEvent.RequestContactsPermission -> contactsPermission.launch(Manifest.permission.READ_CONTACTS)
                HomeEvent.RequestCallPermission -> callPermission.launch(Manifest.permission.CALL_PHONE)
                HomeEvent.OpenAppSettings -> context.startActivity(SystemIntents.appDetails(context))
                HomeEvent.InstallVoiceData -> runCatching {
                    context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }

    val step = splashStep
    if (step != null) {
        SplashContent(stepIndex = step, steps = viewModel.splashSteps)
    } else {
        HomeScreen(
            state = state,
            onOwnerListen = viewModel::onOwnerListen,
            onTypedSubmit = viewModel::onTypedSubmit,
            onTypingDismiss = viewModel::onTypingDismiss,
            onFloorTripleTap = onOpenDrawer,
            onDoubleTapLock = viewModel::onDoubleTapLock,
        )
    }
}

/** How long the owner holds the core before it listens. */
const val OWNER_HOLD_MILLIS = 1000L

/**
 * Home: the chosen theme with the K mark in the middle, and nothing else. No text, no buttons, no labels: what the
 * screen does is for the owner to know. The core area and the strip at the bottom answer quiet gestures; neither has a
 * label, a ripple or a click action.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onOwnerListen: () -> Unit,
    onTypedSubmit: (String) -> Unit,
    onTypingDismiss: () -> Unit,
    onFloorTripleTap: () -> Unit = {},
    onDoubleTapLock: () -> Unit = {},
) {
    val lockTap = remember { DoubleTapDetector() }
    val onLock by rememberUpdatedState(onDoubleTapLock)
    ThemedBackground(
        theme = state.theme,
        state = state.coreState,
        level = state.level,
        modifier = Modifier.doubleTapToLock(lockTap) { onLock() },
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight()) {
            val centre = BiasAlignment(0f, -0.06f)
            KMark(size = maxWidth * 0.23f, modifier = Modifier.align(centre))
            Box(
                Modifier
                    .align(centre)
                    .size(maxWidth * 0.56f)
                    .testTag("coreZone")
                    .holdToTrigger(OWNER_HOLD_MILLIS, onOwnerListen),
            )
        }

        val tripleTap = remember { TripleTapDetector() }
        val onTriple by rememberUpdatedState(onFloorTripleTap)
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.11f)
                .testTag("floorZone")
                .pointerInput(Unit) { detectTapGestures(onTap = { if (tripleTap.onTap()) onTriple() }) },
        )

        if (state.typing) {
            TypingBar(
                onSubmit = onTypedSubmit,
                onDismiss = onTypingDismiss,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** Calls [onHold] once when a finger stays down for [holdMillis]; a shorter touch, a tap or a drag away does nothing. */
internal fun Modifier.holdToTrigger(holdMillis: Long, onHold: () -> Unit): Modifier = composed {
    val current by rememberUpdatedState(onHold)
    pointerInput(holdMillis) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var held = true
            withTimeoutOrNull(holdMillis) {
                waitForUpOrCancellation()
                held = false
            }
            if (held) {
                current()
                waitForUpOrCancellation()
            }
        }
    }
}

/** The typing fallback, shown only when voice input is not available. Back or the keyboard's Send closes it. */
@Composable
private fun TypingBar(onSubmit: (String) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    BackHandler(onBack = onDismiss)
    LaunchedEffect(Unit) { focus.requestFocus() }

    Row(
        modifier
            .fillMaxWidth()
            .background(KattappaColors.bgTop.copy(alpha = 0.92f))
            .navigationBarsPadding()
            .imePadding()
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus),
            placeholder = { Text("Type a command", color = KattappaColors.muted) },
            singleLine = true,
            shape = CutCornerShape(8.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSubmit(text) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = KattappaColors.cyan,
                unfocusedBorderColor = KattappaColors.panelStroke,
                cursorColor = KattappaColors.cyan,
                focusedTextColor = KattappaColors.text,
                unfocusedTextColor = KattappaColors.text,
            ),
        )
        IconButton(onClick = { onSubmit(text) }) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = KattappaColors.cyan)
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Share of the screen height, from the top, above which a tap counts for the double-tap (the bottom strip is excluded). */
private const val BOTTOM_STRIP_START = 0.89f

/**
 * Calls [onLock] when two quick taps land anywhere except the bottom strip. It watches before the children do
 * (so it works over the core too), never consumes anything, and ignores holds, drags and swipes. No label, no click action.
 */
internal fun Modifier.doubleTapToLock(detector: DoubleTapDetector, onLock: () -> Unit): Modifier = composed {
    val current by rememberUpdatedState(onLock)
    pointerInput(detector) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation(PointerEventPass.Initial) }
            val isTap = up != null && (up.position - down.position).getDistance() <= viewConfiguration.touchSlop
            if (isTap && detector.onTap(inBottomStrip = down.position.y >= size.height * BOTTOM_STRIP_START)) current()
        }
    }
}
