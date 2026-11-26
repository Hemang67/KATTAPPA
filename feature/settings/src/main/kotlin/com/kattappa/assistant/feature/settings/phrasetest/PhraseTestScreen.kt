package com.kattappa.assistant.feature.settings.phrasetest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.designsystem.component.HudBackground
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.HudHeader
import com.kattappa.assistant.core.designsystem.component.HudPanel
import com.kattappa.assistant.core.designsystem.component.HudSegmented
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import kotlin.math.roundToInt

@Composable
fun PhraseTestRoute(onBack: () -> Unit, viewModel: PhraseTestViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        onPauseOrDispose { viewModel.stop() }
    }
    PhraseTestScreen(state, onBack, viewModel::selectLanguage, viewModel::listen, viewModel::next, viewModel::skip)
}

@Composable
fun PhraseTestScreen(
    state: PhraseTestUiState,
    onBack: () -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onListen: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
) {
    HudBackground(showFloorRing = false) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            HudHeader("PHRASE TEST", onBack = onBack)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                HudSegmented(AppLanguage.entries, state.language, { it.nativeName }, onLanguage, Modifier.fillMaxWidth())
                val phrase = state.phrase
                if (phrase == null) {
                    Text("All ${state.total} phrases done.", style = MaterialTheme.typography.titleLarge, color = KattappaColors.cyan)
                } else {
                    Text("${state.index + 1} / ${state.total}", style = MaterialTheme.typography.labelMedium, color = KattappaColors.muted)
                    Text(
                        phrase,
                        Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = KattappaColors.text,
                        textAlign = TextAlign.Center,
                    )
                    HudButton(if (state.listening) "Listening…" else "Listen", onListen)
                }
                state.lastScore?.let { score ->
                    HudPanel(
                        title = if (score.exact) "✓ Exact" else "Similarity ${(score.bestSimilarity * 100).roundToInt()}%",
                        subtitle = null,
                        icon = null,
                    ) {
                        score.heard.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, color = KattappaColors.text) }
                    }
                }
                state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.warning) }
                if (phrase != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HudButton("Next", onNext)
                        HudButton("Skip", onSkip)
                    }
                }
                val summary = state.summary
                Text(
                    "Exact ${summary.exact} / ${summary.attempted} · mean similarity ${(summary.meanSimilarity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyLarge,
                    color = KattappaColors.cyan,
                )
                state.resultsFile?.let {
                    Text("Saved to $it", style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted)
                }
            }
        }
    }
}
