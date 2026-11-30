package com.kattappa.assistant.voice.speaker

import com.kattappa.assistant.voice.wakeword.VoiceCheckState
import com.kattappa.assistant.voice.wakeword.WakeWordDiagnostics
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Keeps the voice check in step with what it needs while the wake-word service runs: it builds the verifier when the
 * owner's switch is on, the speaker model is on the phone and a readable print exists, and drops it (closing the model)
 * the moment any of those goes away. Switching it off never loads the model at all. Nothing here keeps audio.
 *
 * The wake word is by definition enabled while the service runs, so only the model and the enrolment can be missing.
 */
class VoiceCheckSupervisor(
    private val switchOn: Flow<Boolean>,
    private val strictness: Flow<Strictness>,
    private val modelInstalled: Flow<Boolean>,
    private val prints: VoicePrintStore,
    private val embedderFactory: () -> Result<SpeakerEmbedder>,
    private val diagnostics: WakeWordDiagnostics,
) {
    @Volatile private var verifier: DetectionVerifier? = null
    @Volatile private var live = Strictness.Medium

    /** The verifier to use right now, or null for "anyone" (read by the listener on every audio chunk). */
    fun current(): DetectionVerifier? = verifier

    /** Runs until cancelled; the verifier is closed on the way out. */
    suspend fun run() = coroutineScope {
        launch { strictness.collect { live = it } }
        try {
            combine(switchOn, modelInstalled, prints.version) { on, installed, _ -> on to installed }
                .collect { (on, installed) -> rebuild(on, installed) }
        } finally {
            drop()
        }
    }

    private fun rebuild(on: Boolean, installed: Boolean) {
        drop()
        if (!on) {
            diagnostics.reportVoiceCheck(VoiceCheckState.Off)
            return
        }
        val print = prints.load()
        when (onlyMyVoiceMissing(switchOn = true, wakeWordEnabled = true, modelInstalled = installed, enrolled = print != null)) {
            OnlyMyVoiceMissing.Model -> return report("the voice model is not downloaded")
            OnlyMyVoiceMissing.Enrolment -> return report("your voice is not enrolled yet")
            OnlyMyVoiceMissing.WakeWord, null -> Unit
        }
        val embedder = embedderFactory().getOrNull() ?: return report("the voice model could not be loaded")
        verifier = EmbeddingVerifier(embedder, print!!) { live }
        diagnostics.reportVoiceCheck(VoiceCheckState.On)
    }

    private fun report(reason: String) = diagnostics.reportVoiceCheck(VoiceCheckState.OffBecause(reason))

    private fun drop() {
        val old = verifier
        verifier = null
        old?.close()
    }
}
