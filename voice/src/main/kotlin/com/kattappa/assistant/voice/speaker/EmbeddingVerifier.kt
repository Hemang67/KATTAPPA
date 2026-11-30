package com.kattappa.assistant.voice.speaker

import com.kattappa.assistant.voice.wakeword.WakeWordAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

/**
 * Checks the audio before a detection against the owner's [print]: its embedding must be at least as similar as the
 * current strictness asks. Any failure (no embedding, a wrong length, an exception) is an [VerifyResult.Error], so a
 * broken check never lets a stranger in; the owner just says the phrase again.
 */
class EmbeddingVerifier(
    private val embedder: SpeakerEmbedder,
    private val print: VoicePrint,
    /** Where the (blocking, uninterruptible) native model runs, so a timeout can discard it instead of waiting. */
    private val context: CoroutineContext = Dispatchers.Default,
    private val strictness: () -> Strictness,
) : DetectionVerifier {

    override suspend fun verify(audio: FloatArray): VerifyResult {
        if (audio.size < MIN_SAMPLES) return VerifyResult.Error
        return try {
            val embedding = withContext(context) { embedder.embed(audio, WakeWordAudio.SAMPLE_RATE) } ?: return VerifyResult.Error
            if (embedding.size != print.values.size) return VerifyResult.Error
            val score = VoiceMatch.cosine(print.values, embedding)
            if (score >= VoiceMatch.threshold(strictness())) VerifyResult.Accepted(score) else VerifyResult.Rejected(score)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            VerifyResult.Error
        }
    }

    override fun close() = embedder.close()

    companion object {
        /** Half a second: less than that is not enough speech to tell a voice. */
        const val MIN_SAMPLES = WakeWordAudio.SAMPLE_RATE / 2
    }
}
