package com.kattappa.assistant.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.HudPanel
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.domain.speech.SpeechAvailability

/** Something about the phone's set-up that stops KATTAPPA working fully. Home shows no words, so this is where it is named. */
enum class StatusItem { HomeApp, Microphone, SpeechData, OnlineConsent }

/** Only the items that need attention, each once, in the order of [StatusItem]. Android that cannot tell is not nagged. */
fun settingsStatus(isDefaultHome: Boolean, microphoneGranted: Boolean, speech: List<LanguageSpeech>): List<StatusItem> {
    val items = mutableListOf<StatusItem>()
    if (!isDefaultHome) items += StatusItem.HomeApp
    if (!microphoneGranted) items += StatusItem.Microphone
    val english = speech.firstOrNull { it.language == AppLanguage.ENGLISH }
    if (english != null) {
        when (english.availability) {
            SpeechAvailability.DownloadableOffline -> items += StatusItem.SpeechData
            SpeechAvailability.OnlineOnly -> if (!english.onlineConsent) items += StatusItem.OnlineConsent
            else -> Unit
        }
    }
    return items
}

class StatusActions(
    val onSetHome: () -> Unit = {},
    val onAllowMicrophone: () -> Unit = {},
    val onDownloadSpeech: () -> Unit = {},
    val onAllowOnline: () -> Unit = {},
)

/** Shown at the top of Settings only while something needs attention. */
@Composable
internal fun StatusPanel(items: List<StatusItem>, actions: StatusActions) {
    if (items.isEmpty()) return
    HudPanel("Needs attention", "Home turns amber while any of these is open", Icons.Filled.Warning) {
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEach { item ->
                val (text, label, action) = when (item) {
                    StatusItem.HomeApp -> Triple("KATTAPPA is not your Home app.", "Set as Home app", actions.onSetHome)
                    StatusItem.Microphone -> Triple("Microphone permission is off.", "Allow microphone", actions.onAllowMicrophone)
                    StatusItem.SpeechData -> Triple("Offline speech data is not downloaded yet.", "Download", actions.onDownloadSpeech)
                    StatusItem.OnlineConsent -> Triple("Offline speech is not available on this phone.", "Allow online", actions.onAllowOnline)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(text, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.text)
                    HudButton(label, action, warning = true)
                }
            }
        }
    }
}
