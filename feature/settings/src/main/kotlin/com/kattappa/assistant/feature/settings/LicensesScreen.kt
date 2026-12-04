package com.kattappa.assistant.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kattappa.assistant.core.designsystem.component.HudBackground
import com.kattappa.assistant.core.designsystem.component.HudHeader
import com.kattappa.assistant.core.designsystem.theme.KattappaColors

private val LIBRARIES = listOf(
    "AndroidX and Jetpack Compose" to "Apache License 2.0",
    "Kotlin, kotlinx.coroutines, kotlinx.serialization" to "Apache License 2.0",
    "Dagger / Hilt" to "Apache License 2.0",
    "OkHttp" to "Apache License 2.0",
    "sherpa-onnx (wake-word detection)" to "Apache License 2.0",
    "ONNX Runtime" to "MIT License",
    "Wake-word model (downloaded when you turn the wake word on, not part of KATTAPPA)" to
        "Model card says Apache License 2.0; the licence of its training data (GigaSpeech) is not confirmed upstream",
    "Speech model for KATTAPPA's voice engine (downloaded when you switch the engine on, not part of KATTAPPA)" to
        "From the sherpa-onnx project (streaming zipformer, English); its licence terms have not been confirmed upstream",
)

private val FONTS = listOf(
    "Zen Dots" to "licenses/OFL-ZenDots.txt",
    "Orbitron" to "licenses/OFL-Orbitron.txt",
    "Exo 2" to "licenses/OFL-Exo2.txt",
)

/** Licences of everything KATTAPPA ships; font licence texts come from the bundled assets. */
@Composable
fun LicensesRoute(onBack: () -> Unit) {
    val assets = LocalContext.current.assets
    val fontTexts = remember {
        FONTS.map { (name, path) -> name to assets.open(path).bufferedReader().use { it.readText() } }
    }
    HudBackground(showFloorRing = false) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            HudHeader("LICENCES", onBack = onBack)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                LIBRARIES.forEach { (name, licence) ->
                    Text(name, style = MaterialTheme.typography.titleMedium, color = KattappaColors.text)
                    Text(licence, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted)
                    Text("", style = MaterialTheme.typography.bodyMedium)
                }
                fontTexts.forEach { (name, text) ->
                    Text("$name font — SIL Open Font License 1.1", style = MaterialTheme.typography.titleMedium, color = KattappaColors.text)
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = KattappaColors.muted)
                    Text("", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
