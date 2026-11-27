package com.kattappa.assistant.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.HudPanel
import com.kattappa.assistant.core.designsystem.component.HudSwitch
import com.kattappa.assistant.core.designsystem.theme.KattappaColors

data class ContactActions(
    val onAllowContacts: () -> Unit = {},
    /** The screen asks for CALL_PHONE first when turning on; the view model refuses it without the permission. */
    val onDirectCall: (Boolean) -> Unit = {},
    val onOpenNames: () -> Unit = {},
)

/** Contacts access, direct calling and the learned names. */
@Composable
internal fun ContactsPanel(state: SettingsUiState, actions: ContactActions) {
    HudPanel(
        title = "Contacts & Calling",
        subtitle = if (state.contactsGranted) "KATTAPPA can find people by name" else "Allow contacts to say “call Papa”",
        icon = Icons.Filled.Contacts,
        trailing = {
            if (state.contactsGranted) {
                Icon(Icons.Filled.CheckCircle, contentDescription = "Allowed", tint = KattappaColors.cyan)
            } else {
                HudButton("Allow contacts", actions.onAllowContacts, warning = true)
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Call directly after I confirm", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text)
            HudSwitch(state.directCall, actions.onDirectCall)
        }
        Text(
            if (state.directCall) {
                "KATTAPPA reads the name back and calls only after you say yes."
            } else {
                "Off: KATTAPPA opens the dialler with the number and you press call."
            },
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = KattappaColors.muted,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Names & aliases ›",
            Modifier.clickable(onClick = actions.onOpenNames),
            style = MaterialTheme.typography.labelLarge,
            color = KattappaColors.cyan,
        )
    }
}
