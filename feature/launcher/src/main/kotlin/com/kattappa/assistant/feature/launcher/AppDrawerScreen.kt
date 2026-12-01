package com.kattappa.assistant.feature.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kattappa.assistant.core.designsystem.component.HudBackground
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.domain.command.AppEntry

/** The plain list of every installed app. Reached only by a quiet gesture on Home; nothing in the app points to it. */
@Composable
fun AppDrawerRoute(onOpenSettings: () -> Unit = {}, viewModel: AppDrawerViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ownPackage = androidx.compose.ui.platform.LocalContext.current.packageName
    // New or removed apps show up when the drawer is opened again.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    // KATTAPPA's own entry opens its Settings (opening its launcher activity would only return to Home).
    val onOpen: (AppEntry) -> Unit = { app -> if (app.packageName == ownPackage) onOpenSettings() else viewModel.open(app) }
    AppDrawerScreen(state, viewModel::onQuery, onOpen) { app -> viewModel.icon(app)?.asImageBitmap() }
}

@Composable
fun AppDrawerScreen(
    state: AppDrawerState,
    onQuery: (String) -> Unit,
    onOpen: (AppEntry) -> Unit,
    iconOf: suspend (AppEntry) -> ImageBitmap?,
) {
    HudBackground(showFloorRing = false) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
                placeholder = { Text("Search", color = KattappaColors.muted) },
                singleLine = true,
                shape = CutCornerShape(8.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = KattappaColors.cyan,
                    unfocusedBorderColor = KattappaColors.panelStroke,
                    cursorColor = KattappaColors.cyan,
                    focusedTextColor = KattappaColors.text,
                    unfocusedTextColor = KattappaColors.text,
                ),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.apps, key = { it.packageName + "/" + it.activity }) { app -> AppCell(app, onOpen, iconOf) }
            }
        }
    }
}

@Composable
private fun AppCell(app: AppEntry, onOpen: (AppEntry) -> Unit, iconOf: suspend (AppEntry) -> ImageBitmap?) {
    val icon by produceState<ImageBitmap?>(null, app) { value = iconOf(app) }
    Column(
        Modifier.fillMaxWidth().clickable { onOpen(app) }.padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp)) {
            icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(56.dp)) }
        }
        Text(
            app.label,
            Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = KattappaColors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
