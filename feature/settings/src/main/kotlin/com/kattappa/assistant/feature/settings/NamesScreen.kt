package com.kattappa.assistant.feature.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kattappa.assistant.core.designsystem.component.HudBackground
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.HudHeader
import com.kattappa.assistant.core.designsystem.component.HudPanel
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.integration.contacts.ContactPicker

@Composable
fun NamesRoute(onBack: () -> Unit, viewModel: NamesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.data?.let { uri -> ContactPicker.read(context, uri)?.let(viewModel::onContactPicked) }
    }
    NamesScreen(
        state = state,
        onBack = onBack,
        onAddPerson = { picker.launch(ContactPicker.pickIntent()) },
        onDeletePerson = viewModel::deletePerson,
        onDeleteApp = viewModel::deleteApp,
        onDraftAlias = viewModel::setDraftAlias,
        onSaveDraft = viewModel::savePerson,
        onCancelDraft = viewModel::cancelDraft,
    )
}

@Composable
fun NamesScreen(
    state: NamesUiState,
    onBack: () -> Unit,
    onAddPerson: () -> Unit,
    onDeletePerson: (String) -> Unit,
    onDeleteApp: (String) -> Unit,
    onDraftAlias: (String) -> Unit,
    onSaveDraft: () -> Unit,
    onCancelDraft: () -> Unit,
) {
    HudBackground(showFloorRing = false) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            HudHeader("NAMES & ALIASES", onBack = onBack)
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        "KATTAPPA learns names when you confirm them aloud (“remember that Papa means Rajesh?”). " +
                            "You can also teach or remove them here. Only the contact's ID is kept, never your contact list.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KattappaColors.muted,
                    )
                }
                item {
                    HudPanel("People", "Say “call Papa” and KATTAPPA knows who", Icons.Filled.People) {
                        Spacer(Modifier.height(8.dp))
                        if (state.people.isEmpty()) EmptyHint("No names yet")
                        state.people.forEach { person ->
                            AliasRow(
                                title = person.alias,
                                subtitle = person.name + (person.number?.let { " · $it" } ?: ""),
                                deleteDescription = "Forget ${person.alias}",
                                onDelete = { onDeletePerson(person.alias) },
                            )
                        }
                        val draft = state.draft
                        if (draft == null) {
                            Spacer(Modifier.height(8.dp))
                            HudButton("Add a person", onAddPerson)
                        } else {
                            DraftEditor(draft, onDraftAlias, onSaveDraft, onCancelDraft)
                        }
                    }
                }
                item {
                    HudPanel("Apps", "Names for apps, like “watsap” for WhatsApp", Icons.Filled.Apps) {
                        Spacer(Modifier.height(8.dp))
                        if (state.apps.isEmpty()) EmptyHint("No names yet. Say “open …” and confirm what you meant.")
                        state.apps.forEach { app ->
                            AliasRow(
                                title = app.alias,
                                subtitle = app.label,
                                deleteDescription = "Forget ${app.alias}",
                                onDelete = { onDeleteApp(app.alias) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyHint(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted)

@Composable
private fun AliasRow(title: String, subtitle: String, deleteDescription: String, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted)
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = deleteDescription, tint = KattappaColors.muted)
        }
    }
}

@Composable
private fun DraftEditor(draft: PersonDraft, onAlias: (String) -> Unit, onSave: () -> Unit, onCancel: () -> Unit) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "${draft.contactName} · ${draft.number}",
            style = MaterialTheme.typography.bodyLarge,
            color = KattappaColors.cyan,
        )
        OutlinedTextField(
            value = draft.alias,
            onValueChange = onAlias,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("What do you call them? (Papa, पापा, પપ્પા…)", color = KattappaColors.muted) },
            singleLine = true,
            shape = CutCornerShape(8.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (draft.canSave) onSave() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = KattappaColors.cyan,
                unfocusedBorderColor = KattappaColors.panelStroke,
                cursorColor = KattappaColors.cyan,
                focusedTextColor = KattappaColors.text,
                unfocusedTextColor = KattappaColors.text,
            ),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (draft.canSave) HudButton("Save", onSave)
            TextButton(onClick = onCancel) { Text("Cancel", color = KattappaColors.muted) }
        }
    }
}
