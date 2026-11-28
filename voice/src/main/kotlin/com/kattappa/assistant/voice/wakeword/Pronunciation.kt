package com.kattappa.assistant.voice.wakeword

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.kattappa.assistant.domain.feature.WakeWordPause
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

/** Turns what the model heard into something worth remembering as an extra spelling of a phrase. */
object PronunciationRules {
    /**
     * The spelling to learn from [heard] when the owner said [phrase], or null. Only letters and spaces, at most
     * two words more than the phrase has (a made-up word is often heard as several), never what the phrase already
     * is, and every token must be one the model can spell ([canSpell]).
     */
    fun spellingFrom(heard: String, phrase: String, canSpell: (String) -> Boolean): String? {
        val spelling = PhraseVariants.tidy(heard)
        if (spelling.isEmpty() || spelling.length > MAX_LENGTH) return null
        if (!spelling.all { it in 'A'..'Z' || it == ' ' }) return null
        val words = spelling.split(' ').size
        if (words > PhraseVariants.tidy(phrase).split(' ').size + MAX_EXTRA_WORDS) return null
        if (spelling == PhraseVariants.tidy(phrase)) return null
        return spelling.takeIf(canSpell)
    }

    private const val MAX_LENGTH = 40
    private const val MAX_EXTRA_WORDS = 2
}

/** Turns a short recording into text with the downloaded model. Used only to learn the owner's pronunciation. */
interface Transcriber : AutoCloseable {
    fun transcribe(samples: FloatArray, sampleRate: Int): String
}

/** The same model files as the wake word, run as an ordinary (greedy) recogniser. Nothing is written anywhere. */
class SherpaTranscriberFactory(private val modelDir: () -> File) {
    fun create(): Result<Transcriber> = runCatching {
        val dir = modelDir()
        val config = OnlineRecognizerConfig(
            featConfig = FeatureConfig(sampleRate = WakeWordAudio.SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = File(dir, WakeWordModelFiles.ENCODER).path,
                    decoder = File(dir, WakeWordModelFiles.DECODER).path,
                    joiner = File(dir, WakeWordModelFiles.JOINER).path,
                ),
                tokens = File(dir, WakeWordModelFiles.TOKENS).path,
                numThreads = 1,
                modelType = "zipformer2",
            ),
            enableEndpoint = false,
            decodingMethod = "greedy_search",
        )
        val recognizer = OnlineRecognizer(config = config)
        object : Transcriber {
            override fun transcribe(samples: FloatArray, sampleRate: Int): String {
                val stream = recognizer.createStream()
                try {
                    stream.acceptWaveform(samples, sampleRate)
                    // Half a second of silence so the last word is flushed out of the model.
                    stream.acceptWaveform(FloatArray(sampleRate / 2), sampleRate)
                    stream.inputFinished()
                    while (recognizer.isReady(stream)) recognizer.decode(stream)
                    return recognizer.getResult(stream).text
                } finally {
                    stream.release()
                }
            }

            override fun close() = recognizer.release()
        }
    }
}

sealed interface HearResult {
    /** What the model heard, and the spelling worth keeping from it (null when it was not usable). */
    data class Heard(val text: String, val spelling: String?) : HearResult
    data object NoModel : HearResult
    data object NoMicrophone : HearResult
    data class Failed(val reason: String) : HearResult
}

/** What Settings needs to teach the wake word the owner's pronunciation. */
interface PronunciationListener {
    /** Listens for about three seconds while the owner says [phrase], and reports what the model heard. */
    suspend fun hear(phrase: String): HearResult
}

/**
 * Records [RECORD_SAMPLES] of audio (about three seconds, in memory only, never saved or logged), has the model
 * write down what it heard, and drops the audio. The wake word is paused for the duration and always given back.
 */
class PronunciationTrainer(
    private val sourceFactory: () -> AudioSource,
    private val transcriber: () -> Result<Transcriber>,
    private val canSpell: (phrase: String, spelling: String) -> Boolean,
    private val pause: WakeWordPause,
    private val modelPresent: () -> Boolean,
    private val readContext: CoroutineContext = EmptyCoroutineContext,
) : PronunciationListener {

    override suspend fun hear(phrase: String): HearResult {
        if (!modelPresent()) return HearResult.NoModel
        pause.pause()
        val source = sourceFactory()
        var engine: Transcriber? = null
        try {
            if (!source.start()) return HearResult.NoMicrophone
            engine = transcriber().getOrNull() ?: return HearResult.Failed("The wake-word model could not be loaded.")
            val samples = withContext(readContext) { record(source) }
            val text = withContext(readContext) { engine.transcribe(samples, WakeWordAudio.SAMPLE_RATE) }.trim()
            return HearResult.Heard(text, PronunciationRules.spellingFrom(text, phrase) { canSpell(phrase, it) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return HearResult.Failed("The microphone or the model stopped working. Please try again.")
        } finally {
            source.close()
            engine?.close()
            pause.resume()
        }
    }

    private fun record(source: AudioSource): FloatArray {
        val out = FloatArray(RECORD_SAMPLES)
        val chunk = ShortArray(WakeWordAudio.CHUNK_SAMPLES)
        var filled = 0
        while (filled < RECORD_SAMPLES) {
            val n = source.read(chunk)
            if (n < 0) throw IllegalStateException("The microphone stopped.")
            val take = minOf(n, RECORD_SAMPLES - filled)
            for (i in 0 until take) out[filled + i] = chunk[i] / PCM_SCALE
            filled += take
        }
        return out
    }

    companion object {
        /** Three seconds at 16 kHz. */
        const val RECORD_SAMPLES = 3 * WakeWordAudio.SAMPLE_RATE
        private const val PCM_SCALE = 32768f
    }
}
