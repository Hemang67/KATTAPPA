package com.kattappa.assistant.voice.wakeword

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import java.io.File

/** The files the keyword spotter needs, inside the downloaded model directory. */
object WakeWordModelFiles {
    const val ENCODER = "encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
    const val DECODER = "decoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
    const val JOINER = "joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
    const val TOKENS = "tokens.txt"
    const val BPE_MODEL = "bpe.model"

    /** Written on the phone for every detector, from the owner's phrases. */
    const val KEYWORDS = "keywords.txt"

    val downloaded = setOf(ENCODER, DECODER, JOINER, TOKENS, BPE_MODEL)
}

/** sherpa-onnx open-vocabulary keyword spotting with the English zipformer model. Runs fully on the phone. */
class SherpaKeywordDetectorFactory : KeywordDetectorFactory {

    override fun create(modelDir: File, phrases: List<String>, sensitivity: WakeWordSensitivity): Result<KeywordDetector> = runCatching {
        val missing = WakeWordModelFiles.downloaded.filterNot { File(modelDir, it).isFile }
        require(missing.isEmpty()) { "The wake-word model is incomplete; download it again in Settings." }
        require(phrases.isNotEmpty()) { "Add at least one wake phrase." }

        // Tokenise here and check every token, because the native spotter ends the whole app on an unknown one.
        val tokenizer = UnigramTokenizer(SentencePieceVocab.pieces(File(modelDir, WakeWordModelFiles.BPE_MODEL).readBytes()))
        val known = File(modelDir, WakeWordModelFiles.TOKENS).readLines(Charsets.UTF_8)
            .mapNotNull { line -> line.substringBeforeLast(' ', "").ifEmpty { null } }
            .toSet()
        // Every phrase is listened for under several spellings; each one must be spellable with the model's tokens.
        val encoded = phrases.flatMap { phrase ->
            val usable = PhraseVariants.of(phrase).mapNotNull { spelling ->
                tokenizer.encode(spelling)?.takeIf { tokens -> tokens.all { it in known } }?.let { spelling to it }
            }
            require(usable.isNotEmpty()) { "“$phrase” can't be used as a wake phrase. Use plain English letters." }
            // The label is the phrase as the owner wrote it, whichever spelling was heard.
            usable.map { (_, tokens) -> PhraseVariants.tidy(phrase) to tokens }
        }
        val keywordsFile = File(modelDir, WakeWordModelFiles.KEYWORDS).apply { writeText(KeywordList.text(encoded, sensitivity) + "\n") }

        val tuning = KeywordList.tuning(sensitivity)
        val config = KeywordSpotterConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = File(modelDir, WakeWordModelFiles.ENCODER).path,
                    decoder = File(modelDir, WakeWordModelFiles.DECODER).path,
                    joiner = File(modelDir, WakeWordModelFiles.JOINER).path,
                ),
                tokens = File(modelDir, WakeWordModelFiles.TOKENS).path,
                numThreads = 1,
                modelType = "zipformer2",
            ),
            keywordsFile = keywordsFile.path,
            keywordsScore = tuning.boost,
            keywordsThreshold = tuning.threshold,
        )
        val spotter = KeywordSpotter(config = config)
        SherpaKeywordDetector(spotter, spotter.createStream())
    }

    companion object {
        const val SAMPLE_RATE = 16_000
    }
}

private class SherpaKeywordDetector(private val spotter: KeywordSpotter, private val stream: OnlineStream) : KeywordDetector {

    override fun accept(samples: FloatArray, sampleRate: Int): String? {
        stream.acceptWaveform(samples, sampleRate)
        while (spotter.isReady(stream)) {
            spotter.decode(stream)
            val keyword = spotter.getResult(stream).keyword
            if (keyword.isNotBlank()) {
                spotter.reset(stream) // start afresh so the same words are not reported twice
                return KeywordList.phraseOf(keyword)
            }
        }
        return null
    }

    override fun close() {
        stream.release()
        spotter.release()
    }
}
