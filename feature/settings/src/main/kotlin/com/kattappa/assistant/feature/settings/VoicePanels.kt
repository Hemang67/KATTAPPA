package com.kattappa.assistant.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.HudPanel
import com.kattappa.assistant.core.designsystem.component.HudSegmented
import com.kattappa.assistant.core.designsystem.component.HudSwitch
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.availabilityText
import com.kattappa.assistant.voice.wakeword.DownloadState
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * KATTAPPA's own voice engine for commands. It listens through the app itself instead of the phone's speech service,
 * shows your words as you speak and turns a quiet voice up. It needs a one-time download; until that finishes the switch
 * stays off and the phone's own recogniser keeps working.
 */
@Composable
internal fun OwnEnginePanel(state: SettingsUiState, actions: VoiceActions) {
    val model = state.ownEngineModel
    HudPanel("Voice engine", "How KATTAPPA hears your commands", Icons.Filled.Mic) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Use KATTAPPA's own voice engine", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text)
            HudSwitch(state.ownVoiceEngineOn || model is DownloadState.Downloading || model == DownloadState.Verifying, actions.onOwnEngine)
        }
        Text(
            "English only. Hears from the app itself, shows your words as you say them and turns a quiet voice up. " +
                "A one-time download of about 296 MB (71 MB stays on the phone), best on Wi-Fi. Audio is never saved or sent.",
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = KattappaColors.muted,
        )
        when (model) {
            is DownloadState.Downloading -> {
                LinearProgressIndicator(progress = { model.fraction }, Modifier.fillMaxWidth().padding(top = 8.dp), color = KattappaColors.cyan)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Downloading… ${(model.fraction * 100).toInt()}%", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.text)
                    TextButton(onClick = actions.onCancelOwnEngine) { Text("Cancel", color = KattappaColors.muted) }
                }
            }
            DownloadState.Verifying -> Text("Checking the download…", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.text)
            is DownloadState.Failed -> Text(model.reason, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.warning)
            DownloadState.Installed -> {
                Text(
                    if (state.ownVoiceEngineOn) "On: commands are heard by KATTAPPA's own engine." else "Downloaded. Switch it on to use it.",
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = KattappaColors.text,
                )
                HudButton("Delete the voice engine", actions.onDeleteOwnEngine, warning = true)
            }
            DownloadState.Idle -> Unit
        }
    }
}

/** The five depth (TTS pitch) steps, 0.80 (deepest) to 1.00. */
internal val DEPTH_STEPS = listOf(0.8f, 0.85f, 0.9f, 0.95f, 1.0f)

/** Callbacks for the voice and speech panels. */
data class VoiceActions(
    val onSelectVoice: (String) -> Unit = {},
    val onDepth: (Float) -> Unit = {},
    val onPreview: () -> Unit = {},
    val onInstallVoices: () -> Unit = {},
    val onDownload: (AppLanguage) -> Unit = {},
    val onConsent: (AppLanguage, Boolean) -> Unit = { _, _ -> },
    val onOpenPhraseTest: () -> Unit = {},
    val onOwnEngine: (Boolean) -> Unit = {},
    val onCancelOwnEngine: () -> Unit = {},
    val onDeleteOwnEngine: () -> Unit = {},
)

/** Pick a voice by ear (▶ Preview) and set its depth. */
@Composable
internal fun VoiceResponsePanel(state: SettingsUiState, actions: VoiceActions) {
    HudPanel("Voice Response", "KATTAPPA's voice for ${state.language.nativeName}", Icons.Filled.GraphicEq) {
        Spacer(Modifier.height(8.dp))
        if (state.voiceOptions.isEmpty()) {
            Text(Phrases.voiceMissing(AppLanguage.ENGLISH), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.warning)
            Spacer(Modifier.height(8.dp))
            HudButton("Install voice data", actions.onInstallVoices)
            return@HudPanel
        }
        val selected = state.selectedVoiceId ?: state.voiceOptions.firstOrNull { it.offline }?.id
        state.voiceOptions.forEach { option ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(selected = option.id == selected, role = Role.RadioButton, onClick = { actions.onSelectVoice(option.id) })
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = option.id == selected,
                    onClick = null,
                    colors = RadioButtonDefaults.colors(selectedColor = KattappaColors.cyan, unselectedColor = KattappaColors.muted),
                )
                Text(option.label, style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Depth (lower is deeper)", style = MaterialTheme.typography.labelLarge, color = KattappaColors.text)
        Spacer(Modifier.height(6.dp))
        HudSegmented(
            options = DEPTH_STEPS,
            selected = DEPTH_STEPS.minBy { abs(it - state.voiceDepth) },
            label = { "${(it * 100).roundToInt()}%" },
            onSelect = actions.onDepth,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        HudButton("▶ Preview", actions.onPreview)
    }
}

/** Per language: what the phone reports, a download button, and the online-recognition consent. */
@Composable
internal fun SpeechPrivacyPanel(state: SettingsUiState, actions: VoiceActions) {
    HudPanel("Speech & Privacy", "Recordings are never stored.", Icons.Filled.Shield) {
        if (state.speech.isEmpty()) {
            Text("Checking…", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted)
        }
        state.speech.forEach { item ->
            Column(Modifier.padding(top = 12.dp)) {
                Text(item.language.nativeName, style = MaterialTheme.typography.titleMedium, color = KattappaColors.text)
                Text(availabilityText(item.availability), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted)
                if (item.availability == SpeechAvailability.DownloadableOffline) {
                    Spacer(Modifier.height(4.dp))
                    HudButton("Download", { actions.onDownload(item.language) })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Allow Google online recognition",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = KattappaColors.text,
                    )
                    HudSwitch(item.onlineConsent, { actions.onConsent(item.language, it) })
                }
            }
        }
    }
}

/** Debug builds only. */
@Composable
internal fun DeveloperPanel(state: SettingsUiState, onOpenPhraseTest: () -> Unit, onSimulateWakeWord: () -> Unit) {
    HudPanel("Developer", "Debug build tools", Icons.Filled.Build) {
        Spacer(Modifier.height(8.dp))
        HudButton("Phrase test", onOpenPhraseTest)
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.Text("Wake word diagnostics", style = androidx.compose.material3.MaterialTheme.typography.labelLarge, color = com.kattappa.assistant.core.designsystem.theme.KattappaColors.cyan)
        wakeWordDiagnosticsLines(state.wakeDiagnostics).forEach {
            androidx.compose.material3.Text(it, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = com.kattappa.assistant.core.designsystem.theme.KattappaColors.text)
        }
        Spacer(Modifier.height(8.dp))
        HudButton("Simulate “Hey Kattappa”", onSimulateWakeWord)
    }
}
