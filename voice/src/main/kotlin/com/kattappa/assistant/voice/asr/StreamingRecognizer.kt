package com.kattappa.assistant.voice.asr

import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.io.File

/** What the engine needs from a speech recogniser that reads audio as it arrives. Everything above it is tested with a fake. */
interface StreamingRecognizer : AutoCloseable {
    fun accept(samples: FloatArray, sampleRate: Int)

    /** Everything recognised so far in this utterance (empty while nothing has been said). */
    fun text(): String

    /** The recogniser decided the speaker has finished (or, with no words, that it has heard only silence). */
    fun isEndpoint(): Boolean

    /** Forgets the utterance and starts a new one. */
    fun reset()
}

/** The files of the recognition model that are kept on the phone. */
object AsrModelFiles {
    const val ENCODER = "encoder-epoch-99-avg-1-chunk-16-left-128.int8.onnx"
    const val DECODER = "decoder-epoch-99-avg-1-chunk-16-left-128.int8.onnx"
    const val JOINER = "joiner-epoch-99-avg-1-chunk-16-left-128.int8.onnx"
    const val TOKENS = "tokens.txt"
    val downloaded = setOf(ENCODER, DECODER, JOINER, TOKENS)
}

/** sherpa-onnx streaming recognition with the English zipformer (about 70 M parameters), fully on the phone. */
fun sherpaStreamingRecognizer(modelDir: File): Result<StreamingRecognizer> = runCatching {
    val missing = AsrModelFiles.downloaded.filterNot { File(modelDir, it).isFile }
    require(missing.isEmpty()) { "The voice engine's model is incomplete." }
    val config = OnlineRecognizerConfig(
        featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
        modelConfig = OnlineModelConfig(
            transducer = OnlineTransducerModelConfig(
                encoder = File(modelDir, AsrModelFiles.ENCODER).path,
                decoder = File(modelDir, AsrModelFiles.DECODER).path,
                joiner = File(modelDir, AsrModelFiles.JOINER).path,
            ),
            tokens = File(modelDir, AsrModelFiles.TOKENS).path,
            numThreads = 2,
        ),
        // Silence alone ends nothing here (the engine has its own wait); a finished command ends after a second of quiet.
        endpointConfig = EndpointConfig(
            rule1 = EndpointRule(false, 3.0f, 0f),
            rule2 = EndpointRule(true, 1.0f, 0f),
            rule3 = EndpointRule(false, 0f, 14f),
        ),
        enableEndpoint = true,
        decodingMethod = "greedy_search",
    )
    val recognizer = OnlineRecognizer(config = config)
    SherpaStreamingRecognizer(recognizer, recognizer.createStream())
}

private const val SAMPLE_RATE = 16_000

private class SherpaStreamingRecognizer(
    private val recognizer: OnlineRecognizer,
    private val stream: OnlineStream,
) : StreamingRecognizer {
    override fun accept(samples: FloatArray, sampleRate: Int) {
        stream.acceptWaveform(samples, sampleRate)
        while (recognizer.isReady(stream)) recognizer.decode(stream)
    }

    override fun text(): String = recognizer.getResult(stream).text

    override fun isEndpoint(): Boolean = recognizer.isEndpoint(stream)

    override fun reset() = recognizer.reset(stream)

    override fun close() {
        stream.release()
        recognizer.release()
    }
}
