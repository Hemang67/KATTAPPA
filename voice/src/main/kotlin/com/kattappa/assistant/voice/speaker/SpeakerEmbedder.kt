package com.kattappa.assistant.voice.speaker

import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import java.io.File

/** Turns a piece of speech into a voice embedding. Native behind the interface, so the rest is tested with a fake. */
interface SpeakerEmbedder : AutoCloseable {
    /** The embedding of [audio] (mono, -1..1), or null when it could not be computed. */
    fun embed(audio: FloatArray, sampleRate: Int): FloatArray?
}

/** The sherpa-onnx speaker-embedding extractor running the downloaded model on the phone. */
class SherpaSpeakerEmbedder private constructor(private val extractor: SpeakerEmbeddingExtractor) : SpeakerEmbedder {
    private var closed = false

    @Synchronized
    override fun embed(audio: FloatArray, sampleRate: Int): FloatArray? {
        // A check that was already under way when the embedder was closed (the check was switched off or replaced)
        // must not touch the released native object.
        if (closed) return null
        val stream = extractor.createStream()
        return try {
            stream.acceptWaveform(audio, sampleRate)
            stream.inputFinished()
            if (extractor.isReady(stream)) extractor.compute(stream) else null
        } finally {
            stream.release()
        }
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        extractor.release()
    }

    companion object {
        fun create(modelFile: File): Result<SherpaSpeakerEmbedder> = runCatching {
            require(modelFile.isFile) { "The speaker model is not on the phone." }
            SherpaSpeakerEmbedder(
                SpeakerEmbeddingExtractor(config = SpeakerEmbeddingExtractorConfig(model = modelFile.path, numThreads = 1, debug = false, provider = "cpu")),
            )
        }
    }
}
