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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kattappa.assistant.core.designsystem.component.HudBackground
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.KattappaCore
import com.kattappa.assistant.core.designsystem.component.Waveform
import com.kattappa.assistant.core.designsystem.motion.CoreState
import com.kattappa.assistant.core.designsystem.theme.CyanGlow
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.domain.conversation.ConversationPrompt
import com.kattappa.assistant.integration.system.SystemIntents
import com.kattappa.assistant.integration.system.rememberHomeRoleRequest

@Composable
fun HomeRoute(onOpenSettings: () -> Unit, onOpenDrawer: () -> Unit = {}, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val splashStep by viewModel.splashStep.collectAsStateWithLifecycle()
    val requestHomeRole = rememberHomeRoleRequest(onResult = viewModel::onResume)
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
                HomeEvent.FixHomeRole -> requestHomeRole()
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
            onCoreTap = viewModel::onCoreTap,
            onCoreLongPress = viewModel::onCoreLongPress,
            onTypedSubmit = viewModel::onTypedSubmit,
            onTypingDismiss = viewModel::onTypingDismiss,
            onStatusTap = viewModel::onStatusTap,
            onPromptAction = viewModel::onPromptAction,
            onPromptDismiss = viewModel::onPromptDismiss,
            onFloorTripleTap = onOpenDrawer,
        )
    }
}

/** The approved home layout: title, the core between waveforms, hint, subtitles, status, floor ring. */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onCoreTap: () -> Unit,
    onCoreLongPress: () -> Unit,
    onTypedSubmit: (String) -> Unit,
    onTypingDismiss: () -> Unit,
    onStatusTap: () -> Unit,
    onPromptAction: () -> Unit = {},
    onPromptDismiss: () -> Unit = {},
    onFloorTripleTap: () -> Unit = {},
) {
    HudBackground {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.6f))
            Text(
                "KATTAPPA",
                style = MaterialTheme.typography.displayMedium.copy(shadow = CyanGlow),
                color = KattappaColors.cyan,
            )
            Text(
                "YOUR PERSONAL AI ASSISTANT",
                style = MaterialTheme.typography.labelMedium,
                color = KattappaColors.muted,
            )
            Spacer(Modifier.weight(0.5f))
            // The waveforms share whatever width the core leaves, so the core stays centred on any phone.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val listening = state.coreState == CoreState.Listening
                Waveform(level = state.level, active = listening, mirrored = false, modifier = Modifier.weight(1f))
                KattappaCore(
                    state = state.coreState,
                    level = state.level,
                    onTap = onCoreTap,
                    onLongPress = onCoreLongPress,
                    size = 220.dp,
                )
                Waveform(level = state.level, active = listening, mirrored = true, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.weight(0.35f))
            Text(
                state.headline,
                style = MaterialTheme.typography.headlineMedium.copy(shadow = CyanGlow),
                color = KattappaColors.cyan,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(state.hint, style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .width(120.dp)
                    .height(1.dp)
                    .background(KattappaColors.cyan.copy(alpha = 0.7f)),
            )
            Subtitles(state.userLine, state.replyLine)
            state.prompt?.let { prompt ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    HudButton(promptActionLabel(prompt), onPromptAction)
                    if (prompt != ConversationPrompt.RecognizerMissing) {
                        TextButton(onClick = onPromptDismiss) { Text("Not now", color = KattappaColors.muted) }
                    }
                }
            }
            Spacer(Modifier.weight(0.3f))
            Text(
                state.status,
                modifier = if (state.statusWarning) Modifier.clickable(onClick = onStatusTap) else Modifier,
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 3.sp),
                color = if (state.statusWarning) KattappaColors.warning else KattappaColors.text,
            )
            Text(
                if (state.statusWarning) "TAP TO FIX" else "ALL SYSTEMS STANDBY",
                style = MaterialTheme.typography.labelMedium,
                color = KattappaColors.muted,
            )
            Spacer(Modifier.weight(1.3f))
        }

        // A quiet shortcut: three quick taps on the glowing ring at the very bottom. It has no label, no ripple and no
        // click action, so nothing on screen or in the accessibility tree says it exists.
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

@Composable
private fun Subtitles(userLine: String?, replyLine: String?) {
    // A reply can be long (the morning briefing is several sentences): it is shown in full and scrolls inside this
    // area instead of being cut off after two lines.
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .heightIn(min = 84.dp, max = 220.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (userLine != null) {
            Text(
                "“$userLine”",
                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                color = KattappaColors.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        if (replyLine != null) {
            Text(
                replyLine,
                style = MaterialTheme.typography.bodyLarge,
                color = KattappaColors.text,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Hidden typing fallback, opened by long-pressing the core. Back or the IME's Send closes it. */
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
