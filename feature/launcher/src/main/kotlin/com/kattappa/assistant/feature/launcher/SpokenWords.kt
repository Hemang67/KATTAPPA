package com.kattappa.assistant.feature.launcher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Where the words start, as a share of the screen height: just under the ring. */
private const val WORDS_TOP = 0.68f

/** How tall they may be (same share): they end above the strip at the bottom; a longer reply scrolls inside. */
private const val WORDS_HEIGHT = 0.20f

/**
 * The only text Home and the listening screen ever show: what the owner said and what KATTAPPA answered, in white
 * under the ring. Nothing is drawn while there is nothing to show, and never a hint, a label or a button.
 */
@Composable
fun SpokenWords(userLine: String?, replyLine: String?, modifier: Modifier = Modifier) {
    val said = userLine?.trim().orEmpty()
    val answered = replyLine?.trim().orEmpty()
    if (said.isEmpty() && answered.isEmpty()) return
    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = maxHeight * WORDS_TOP, start = 24.dp, end = 24.dp)
                .fillMaxWidth()
                .heightIn(max = maxHeight * WORDS_HEIGHT)
                .testTag("spokenWords")
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (said.isNotEmpty()) {
                Text(said, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (answered.isNotEmpty()) {
                Text(answered, color = Color.White, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
        }
    }
}
