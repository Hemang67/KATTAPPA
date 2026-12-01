package com.kattappa.assistant.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.HudPanel
import com.kattappa.assistant.core.designsystem.component.HudSwitch
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.voice.speaker.OnlyMyVoiceMissing
import com.kattappa.assistant.voice.speaker.Strictness
import com.kattappa.assistant.voice.wakeword.DownloadState

/** What the "Only my voice" section leads with. */
enum class OnlyMyVoiceLead { NeedsWakeWord, Controls }

/**
 * A short guide with one button while nothing is set up; the controls as soon as any part exists. The switch being on
 * (its warning must show) or a voice print being stored (it must stay deletable) count as "set up" even when the wake
 * word has since been turned off.
 */
fun onlyMyVoiceLead(wakeWordEnabled: Boolean, switchOn: Boolean, enrolled: Boolean): OnlyMyVoiceLead =
    if (wakeWordEnabled || switchOn || enrolled) OnlyMyVoiceLead.Controls else OnlyMyVoiceLead.NeedsWakeWord

/** True when the Wake word row says it is switched on and everything it needs is in place. */
fun SettingsUiState.wakeWordEnabled(): Boolean = features.firstOrNull { it.feature == AssistantFeature.WakeWord }?.state?.enabled == true

/** "Only my voice": its own always-visible section; off by default; when on, only the enrolled voice starts the wake word. */
@Composable
internal fun OnlyMyVoicePanel(state: SettingsUiState, actions: FeatureActions) {
    HudPanel("Only my voice", "Only your voice starts the wake word", Icons.Filled.RecordVoiceOver) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when (onlyMyVoiceLead(state.wakeWordEnabled(), state.onlyMyVoiceOn, state.enrolled)) {
                OnlyMyVoiceLead.NeedsWakeWord -> {
                    Info("It needs the wake word set up first. Then you download a small voice model once and say the phrase 5 times.")
                    HudButton("Set up the wake word", { actions.onToggle(AssistantFeature.WakeWord, true) })
                }
                OnlyMyVoiceLead.Controls -> OnlyMyVoiceControls(state, actions)
            }
            state.wakeWordMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.warning) }
        }
    }
}

@Composable
private fun OnlyMyVoiceControls(state: SettingsUiState, actions: FeatureActions) {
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
