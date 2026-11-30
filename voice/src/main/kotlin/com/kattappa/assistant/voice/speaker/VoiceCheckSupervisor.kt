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
 * A new verifier is built BEFORE the old one is let go, so re-enrolling never opens a window in which anyone is
 * accepted. Only one [run] owns the verifier at a time: a service that is shutting down cannot drop the verifier a
 * newer service has just built.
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
    private val lock = Any()
    @Volatile private var verifier: DetectionVerifier? = null
    @Volatile private var owner: Any? = null
    @Volatile private var live = Strictness.Medium

    /** The verifier to use right now, or null for "anyone" (read by the listener on every audio chunk). */
    fun current(): DetectionVerifier? = verifier

    /** Runs until cancelled; the verifier it owns is closed on the way out. */
    suspend fun run() = coroutineScope {
        val me = Any()
        synchronized(lock) { owner = me }
        launch { strictness.collect { live = it } }
        try {
            combine(switchOn, modelInstalled, prints.version) { on, installed, _ -> on to installed }
                .collect { (on, installed) -> rebuild(me, on, installed) }
        } finally {
            synchronized(lock) {
                if (owner === me) {
                    owner = null
                    swap(null)
                }
            }
        }
    }

    private fun rebuild(me: Any, on: Boolean, installed: Boolean) {
        if (!on) return settle(me, null, VoiceCheckState.Off)
        val print = prints.load()
        when (onlyMyVoiceMissing(switchOn = true, wakeWordEnabled = true, modelInstalled = installed, enrolled = print != null)) {
            OnlyMyVoiceMissing.Model -> return settle(me, null, VoiceCheckState.OffBecause("the voice model is not downloaded"))
            OnlyMyVoiceMissing.Enrolment -> return settle(me, null, VoiceCheckState.OffBecause("your voice is not enrolled yet"))
            OnlyMyVoiceMissing.WakeWord, OnlyMyVoiceMissing.ModelUnusable, null -> Unit
        }
        // Built first (it takes a moment), swapped in afterwards.
        val embedder = embedderFactory().getOrNull()
            ?: return settle(me, null, VoiceCheckState.Unusable("the voice model could not be loaded"))
        settle(me, EmbeddingVerifier(embedder, print!!, strictness = { live }), VoiceCheckState.On)
    }

    /** Applies the result only if this run still owns the verifier; otherwise the result is thrown away. */
    private fun settle(me: Any, next: DetectionVerifier?, state: VoiceCheckState) {
        synchronized(lock) {
            if (owner !== me) {
                next?.close()
                return
            }
            swap(next)
            diagnostics.reportVoiceCheck(state)
        }
    }

    private fun swap(next: DetectionVerifier?) {
        val old = verifier
        verifier = next
        old?.close()
    }
}
