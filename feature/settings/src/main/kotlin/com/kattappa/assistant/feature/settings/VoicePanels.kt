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
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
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
import kotlin.math.abs
import kotlin.math.roundToInt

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
