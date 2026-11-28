package com.kattappa.assistant.voice.speaker

/** What checking a wake-word detection against the owner's voice concluded. */
sealed interface VerifyResult {
    /** The voice matches; [score] is the cosine similarity. */
    data class Accepted(val score: Float) : VerifyResult

    /** The voice does not match. */
    data class Rejected(val score: Float) : VerifyResult

    /** The check itself failed (the model, the extractor, or the audio). The detection is ignored. */
    data object Error : VerifyResult
}

/** Decides whether the audio just before a detection is the owner's voice. Whoever creates one closes it. */
fun interface DetectionVerifier : AutoCloseable {
    suspend fun verify(audio: FloatArray): VerifyResult

    override fun close() {}
}
