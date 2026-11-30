package com.kattappa.assistant.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.HudSwitch
import com.kattappa.assistant.voice.speaker.OnlyMyVoiceMissing
import com.kattappa.assistant.voice.speaker.Strictness
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import com.kattappa.assistant.voice.wakeword.DownloadState

/** What the owner sees under the Wake word switch: the setup walk while it is off, the controls once it is on. */
@Composable
internal fun WakeWordDetails(state: SettingsUiState, row: FeatureRow, actions: FeatureActions) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (val step = state.wakeWordStep) {
            WakeWordStep.Microphone -> Info("Step 1 of 4: allow the microphone.")
            WakeWordStep.Notifications -> Info("Step 2 of 4: allow notifications. Android needs one to show that KATTAPPA is listening.")
            WakeWordStep.AssistantRole -> Info("Step 3 of 4: choose KATTAPPA as your digital assistant. This is how it opens over other apps and the lock screen.")
            WakeWordStep.Model -> Info("Step 4 of 4: downloading the wake-word model (about 17 MB, once). It is checked before it is used.")
            null -> if (!row.state.switchOn) {
                Info(
                    "Turning this on walks you through four steps: microphone, notifications, digital assistant, and a one-time " +
                        "download of the listening model. Nothing listens and nothing is downloaded until you finish them.",
                )
            }
        }
        ModelProgress(state.modelState, actions)
        if (row.state.switchOn) {
            Info(
                if (row.state.enabled) {
                    "Listening while KATTAPPA is open or after you have opened it. Audio is processed on the phone and never stored."
                } else {
                    "On, but not listening: something it needs is missing. Turn it off and on again to finish setup."
                },
            )
            Sensitivity(state.wakeWordSensitivity, actions)
            Phrases(state, actions)
            OnlyMyVoice(state, actions)
            if (!state.batteryExempt) {
                Info("Android may stop KATTAPPA listening to save battery. You can allow it to keep running (optional).")
                HudButton("Allow background running", actions.onBatteryExemption)
            }
        }
        if (state.modelState is DownloadState.Installed || row.state.switchOn) {
            HudButton("Delete the model", actions.onDeleteModel, warning = true)
        }
        if (state.enrolled && !row.state.switchOn) {
            // The voice print can always be deleted, even while the wake word itself is off.
            HudButton("Delete my voice", actions.onDeleteMyVoice, warning = true)
        }
        Info("The wake word is a convenience, not a lock: while Only my voice is off, anyone nearby can say it.")
    }
}

@Composable
private fun ModelProgress(model: DownloadState, actions: FeatureActions) {
    when (model) {
        is DownloadState.Downloading -> {
            LinearProgressIndicator(progress = { model.fraction }, Modifier.fillMaxWidth(), color = KattappaColors.cyan)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Downloading… ${(model.fraction * 100).toInt()}%", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.text)
                TextButton(onClick = actions.onCancelModel) { Text("Cancel", color = KattappaColors.muted) }
            }
        }
        DownloadState.Verifying -> Info("Checking the download…")
        is DownloadState.Failed -> Text(model.reason, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.warning)
        DownloadState.Installed, DownloadState.Idle -> Unit
    }
}

@Composable
private fun Sensitivity(selected: WakeWordSensitivity, actions: FeatureActions) {
    Text("Sensitivity", style = MaterialTheme.typography.labelLarge, color = KattappaColors.muted)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WakeWordSensitivity.entries.forEach { level ->
            TextButton(onClick = { actions.onSensitivity(level) }) {
                Text(
                    if (level == selected) "● ${level.name}" else level.name,
                    color = if (level == selected) KattappaColors.cyan else KattappaColors.muted,
                )
            }
        }
    }
    Info("Higher hears you more often but may react to the TV. If it misses you, try High; if it reacts to other talk, try Low.")
}

@Composable
private fun Phrases(state: SettingsUiState, actions: FeatureActions) {
    var text by remember { mutableStateOf("") }
    Text("Wake phrases", style = MaterialTheme.typography.labelLarge, color = KattappaColors.muted)
    state.wakeWordPhrases.forEach { phrase ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(phrase, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text)
            TextButton(onClick = { actions.onTeach(phrase) }, enabled = state.teach == null) { Text("Teach", color = KattappaColors.cyan) }
            TextButton(onClick = { actions.onRemovePhrase(phrase) }) { Text("Remove", color = KattappaColors.muted) }
        }
        state.learned[phrase]?.let { spellings ->
            Info("Learned from you: ${spellings.joinToString(" · ")}")
        }
    }
    Teaching(state, actions)
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            actions.onDismissWakeMessage()
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Add a phrase (English letters)", color = KattappaColors.muted) },
        singleLine = true,
        shape = CutCornerShape(8.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {
            actions.onAddPhrase(text)
            text = ""
        }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = KattappaColors.cyan,
            unfocusedBorderColor = KattappaColors.panelStroke,
            cursorColor = KattappaColors.cyan,
            focusedTextColor = KattappaColors.text,
            unfocusedTextColor = KattappaColors.text,
        ),
    )
    state.wakeWordMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.warning) }
    HudButton("Add phrase", {
        actions.onAddPhrase(text)
        text = ""
    })
}

/** "Only my voice": off by default; when on, only the enrolled voice starts the wake word. */
@Composable
private fun OnlyMyVoice(state: SettingsUiState, actions: FeatureActions) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Only my voice", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = KattappaColors.text)
            HudSwitch(state.onlyMyVoiceEnabled || (state.onlyMyVoiceOn && state.onlyMyVoiceMissing == null), actions.onOnlyMyVoice)
        }
        Info(
            "Only your voice starts it. It is not a lock: a recording can fool it, and it may sometimes miss you. " +
                "Tapping always works. It needs a one-time voice model (about 26 MB) and you saying the phrase 5 times.",
        )
        if (state.onlyMyVoiceOn && !state.onlyMyVoiceEnabled) {
            Text(
                "Switched on, but not checking right now: " + when (state.onlyMyVoiceMissing) {
                    OnlyMyVoiceMissing.WakeWord -> "the wake word is off. Anyone can wake KATTAPPA until it is back."
                    OnlyMyVoiceMissing.Model -> "the voice model is missing. Anyone can wake KATTAPPA until it is downloaded."
                    OnlyMyVoiceMissing.Enrolment -> "your voice is not enrolled. Anyone can wake KATTAPPA until you re-enrol."
                    OnlyMyVoiceMissing.ModelUnusable -> "the voice model could not be loaded. Anyone can wake KATTAPPA until it works again (try deleting the voice and enrolling again)."
                    null -> "getting ready."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = KattappaColors.warning,
            )
            TextButton(onClick = { actions.onOnlyMyVoice(false) }) { Text("Turn Only my voice off", color = KattappaColors.muted) }
        }
        when (val model = state.speakerModelState) {
            is DownloadState.Downloading -> {
                LinearProgressIndicator(progress = { model.fraction }, Modifier.fillMaxWidth(), color = KattappaColors.cyan)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Downloading the voice model… ${(model.fraction * 100).toInt()}%", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.text)
                    TextButton(onClick = actions.onCancelSpeakerDownload) { Text("Cancel", color = KattappaColors.muted) }
                }
            }
            DownloadState.Verifying -> Info("Checking the download…")
            is DownloadState.Failed -> Text(model.reason, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.warning)
            DownloadState.Installed, DownloadState.Idle -> Unit
        }
        state.enrol?.let { enrol ->
            if (enrol.listening) {
                Text("Say “${state.wakeWordPhrases.firstOrNull() ?: "Hey Kattappa"}” now (${enrol.round} of ${enrol.total})…", style = MaterialTheme.typography.bodyLarge, color = KattappaColors.cyan)
            }
            enrol.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = if (enrol.done) KattappaColors.text else KattappaColors.warning) }
            TextButton(onClick = if (enrol.listening) actions.onCancelEnrolment else actions.onDismissEnrolment) {
                Text(if (enrol.listening) "Cancel" else "Done", color = KattappaColors.muted)
            }
        }
        if (state.onlyMyVoiceOn || state.enrolled) {
            Text("Strictness", style = MaterialTheme.typography.labelLarge, color = KattappaColors.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Strictness.entries.forEach { level ->
                    TextButton(onClick = { actions.onStrictness(level) }) {
                        Text(if (level == state.onlyMyVoiceStrictness) "● ${level.name}" else level.name, color = if (level == state.onlyMyVoiceStrictness) KattappaColors.cyan else KattappaColors.muted)
                    }
                }
            }
            Info("Higher turns away more strangers but may miss you more often. If it misses you, try Low.")
        }
        if (state.enrolled && state.enrol == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HudButton("Re-enrol", actions.onReEnrol)
                HudButton("Delete my voice", actions.onDeleteMyVoice, warning = true)
            }
        }
    }
}

/** "Teach it my pronunciation": say the phrase three times; shows what the model heard each time. */
@Composable
private fun Teaching(state: SettingsUiState, actions: FeatureActions) {
    val teach = state.teach
    if (teach == null) {
        Info("Teach: say a phrase three times so KATTAPPA also listens for how the model hears you. Audio is used once and never saved.")
        if (state.learned.isNotEmpty()) TextButton(onClick = actions.onForgetLearned) { Text("Forget learned pronunciations", color = KattappaColors.muted) }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (teach.listening) {
            Text("Say “${teach.phrase}” now (${teach.round} of 3)…", style = MaterialTheme.typography.bodyLarge, color = KattappaColors.cyan)
        }
        teach.heard.forEachIndexed { i, text ->
            Text("${i + 1}. heard “$text”", style = MaterialTheme.typography.bodyMedium, color = KattappaColors.text)
        }
        teach.summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.text) }
        TextButton(onClick = if (teach.listening) actions.onCancelTeaching else actions.onDismissTeaching) {
            Text(if (teach.listening) "Cancel" else "Done", color = KattappaColors.muted)
        }
    }
}

@Composable
private fun Info(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted)
}
