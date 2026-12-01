package com.kattappa.assistant.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kattappa.assistant.core.common.WeatherPlace
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.HudPanel
import com.kattappa.assistant.core.designsystem.component.HudSwitch
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.BriefingSource
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import com.kattappa.assistant.voice.speaker.Strictness

/** Everything the five opt-in feature panels can ask the screen to do. */
data class FeatureActions(
    val onToggle: (AssistantFeature, Boolean) -> Unit = { _, _ -> },
    val onChangePlace: () -> Unit = {},
    val onCancelPlace: () -> Unit = {},
    val onSearchCity: (String) -> Unit = {},
    val onChoosePlace: (WeatherPlace) -> Unit = {},
    val onUseMyLocation: () -> Unit = {},
    val onBriefingTime: (Int) -> Unit = {},
    val onBriefingSource: (BriefingSource) -> Unit = {},
    val onBriefingSpeak: (Boolean) -> Unit = {},
    val onSensitivity: (WakeWordSensitivity) -> Unit = {},
    val onAddPhrase: (String) -> Unit = {},
    val onRemovePhrase: (String) -> Unit = {},
    val onDismissWakeMessage: () -> Unit = {},
    val onCancelModel: () -> Unit = {},
    val onDeleteModel: () -> Unit = {},
    val onBatteryExemption: () -> Unit = {},
    val onTeach: (String) -> Unit = {},
    val onApplyWallpaper: () -> Unit = {},
    val onRemoveWallpaper: () -> Unit = {},
    val onDismissWallpaper: () -> Unit = {},
    val onOnlyMyVoice: (Boolean) -> Unit = {},
    val onStrictness: (Strictness) -> Unit = {},
    val onReEnrol: () -> Unit = {},
    val onDeleteMyVoice: () -> Unit = {},
    val onCancelEnrolment: () -> Unit = {},
    val onDismissEnrolment: () -> Unit = {},
    val onCancelSpeakerDownload: () -> Unit = {},
    val onSimulateWakeWord: () -> Unit = {},
    val onCancelTeaching: () -> Unit = {},
    val onDismissTeaching: () -> Unit = {},
    val onForgetLearned: () -> Unit = {},
)

private fun iconOf(f: AssistantFeature): ImageVector = when (f) {
    AssistantFeature.Weather -> Icons.Filled.WbSunny
    AssistantFeature.Calendar -> Icons.Filled.CalendarMonth
    AssistantFeature.Briefing -> Icons.Filled.WbTwilight
    AssistantFeature.Notifications -> Icons.Filled.Notifications
    AssistantFeature.PowerButton -> Icons.Filled.Mic
    AssistantFeature.WakeWord -> Icons.Filled.RecordVoiceOver
    AssistantFeature.PhoneLock -> Icons.Filled.Lock
}

private fun titleOf(f: AssistantFeature) = when (f) {
    AssistantFeature.Weather -> "Weather"
    AssistantFeature.Calendar -> "Calendar"
    AssistantFeature.Briefing -> "Morning briefing"
    AssistantFeature.Notifications -> "Notification reading"
    AssistantFeature.PowerButton -> "Power-button assistant"
    AssistantFeature.WakeWord -> "Wake word"
    AssistantFeature.PhoneLock -> "Phone lock"
}

/** What the feature does, shown while it is off. */
private fun blurbOf(f: AssistantFeature) = when (f) {
    AssistantFeature.Weather -> "Today's weather for a place you choose"
    AssistantFeature.Calendar -> "Hear today's events when you ask"
    AssistantFeature.Briefing -> "A good-morning summary at a time you choose"
    AssistantFeature.Notifications -> "Hear your latest messages when you ask"
    AssistantFeature.PowerButton -> "Hold the power button to talk to KATTAPPA"
    AssistantFeature.WakeWord -> "Say “Hey Kattappa” to start listening"
    AssistantFeature.PhoneLock -> "Lock the phone by voice, and by double-tapping the home screen"
}

/** Off until you turn it on; each switch shows what is really allowed right now. */
@Composable
internal fun AssistantFeaturePanel(state: SettingsUiState, row: FeatureRow, actions: FeatureActions) {
    val f = row.feature
    HudPanel(
        title = titleOf(f),
        subtitle = row.detail ?: blurbOf(f),
        icon = iconOf(f),
        trailing = { HudSwitch(row.state.enabled, { on -> actions.onToggle(f, on) }) },
    ) {
        when (f) {
            AssistantFeature.Weather -> WeatherDetails(state, row, actions)
            AssistantFeature.Calendar -> Note("Read only when you ask, from your phone's calendar. Turning this on asks for calendar permission.")
            AssistantFeature.Briefing -> BriefingDetails(state, row, actions)
            AssistantFeature.Notifications -> Note(
                "Turning this on opens Android's notification access: find KATTAPPA and switch it on. " +
                    "If it is greyed out, open KATTAPPA's App info, tap ⋮ and choose Allow restricted settings first. " +
                    "Notification text is kept only in memory and is never saved or sent.",
            )
            AssistantFeature.WakeWord -> WakeWordDetails(state, row, actions)
            AssistantFeature.PhoneLock -> Note(
                "Turning this on opens Android's Accessibility screen: find KATTAPPA and switch it on. If it is greyed out, " +
                    "open KATTAPPA's App info, tap ⋮ and choose Allow restricted settings first. The service only presses " +
                    "the lock button (and screenshot, notification panel and quick settings) when you ask; it cannot read " +
                    "your screen or what you type. It also lets you say \"take a screenshot\" and \"open quick settings\".",
            )
            AssistantFeature.PowerButton -> Note(
                "Turning this on opens Android's default assistant setting: choose KATTAPPA. On Nothing OS, also check " +
                    "Settings › Special features › Press and hold power button › Digital assistant.",
            )
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted)
}

// ---- weather

@Composable
private fun WeatherDetails(state: SettingsUiState, row: FeatureRow, actions: FeatureActions) {
    val search = state.placeSearch
    if (search.choosing) {
        PlaceChooser(search, actions)
    } else if (row.state.switchOn) {
        Spacer(Modifier.height(8.dp))
        HudButton("Change place", actions.onChangePlace)
    } else {
        Note("Turning this on asks where you are: type a city or use your location once.")
    }
}

@Composable
private fun PlaceChooser(search: PlaceSearchState, actions: FeatureActions) {
    var query by remember { mutableStateOf("") }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("City", color = KattappaColors.muted) },
            singleLine = true,
            shape = CutCornerShape(8.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { actions.onSearchCity(query) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = KattappaColors.cyan,
                unfocusedBorderColor = KattappaColors.panelStroke,
                cursorColor = KattappaColors.cyan,
                focusedTextColor = KattappaColors.text,
                unfocusedTextColor = KattappaColors.text,
            ),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            HudButton("Search", { actions.onSearchCity(query) })
            HudButton("Use my location", actions.onUseMyLocation)
        }
        if (search.searching) Note("Searching…")
        if (search.noMatches) Note("No places found. Try another spelling.")
        if (search.locationFailed) Note("Couldn't get your location. Type a city instead.")
        search.results.forEach { place ->
            Text(
                place.name,
                Modifier.fillMaxWidth().clickable { actions.onChoosePlace(place) }.padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = KattappaColors.cyan,
            )
        }
        TextButton(onClick = actions.onCancelPlace) { Text("Cancel", color = KattappaColors.muted) }
    }
}

// ---- briefing

@Composable
private fun BriefingDetails(state: SettingsUiState, row: FeatureRow, actions: FeatureActions) {
    if (!row.state.switchOn) {
        Note("Turning this on asks for notification permission, then you choose the time and what it includes.")
        return
    }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Time", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text)
            TextButton(onClick = { actions.onBriefingTime((state.briefingMinutes - TIME_STEP + MINUTES_PER_DAY) % MINUTES_PER_DAY) }) {
                Text("−", color = KattappaColors.cyan)
            }
            Text("%02d:%02d".format(state.briefingMinutes / 60, state.briefingMinutes % 60), style = MaterialTheme.typography.titleMedium, color = KattappaColors.text)
            TextButton(onClick = { actions.onBriefingTime((state.briefingMinutes + TIME_STEP) % MINUTES_PER_DAY) }) {
                Text("+", color = KattappaColors.cyan)
            }
        }
        Text("Includes", style = MaterialTheme.typography.labelLarge, color = KattappaColors.muted)
        BriefingSource.entries.forEach { source ->
            Row(
                Modifier.fillMaxWidth().clickable { actions.onBriefingSource(source) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = source in state.briefingSources,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(checkedColor = KattappaColors.cyan, uncheckedColor = KattappaColors.muted),
                )
                Text(
                    when (source) {
                        BriefingSource.Weather -> "Weather"
                        BriefingSource.Calendar -> "Today's calendar"
                        BriefingSource.Notifications -> "Notification summary"
                    },
                    Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = KattappaColors.text,
                )
            }
        }
        Text(
            "The date is always included. A source that is off or unavailable is skipped and named.",
            style = MaterialTheme.typography.bodyMedium,
            color = KattappaColors.muted,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Speak it aloud when I open KATTAPPA", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text)
            HudSwitch(state.briefingSpeak, actions.onBriefingSpeak)
        }
    }
}

private const val TIME_STEP = 15
private const val MINUTES_PER_DAY = 24 * 60
