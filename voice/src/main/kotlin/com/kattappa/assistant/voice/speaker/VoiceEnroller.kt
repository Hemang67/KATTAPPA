package com.kattappa.assistant.voice.speaker

import com.kattappa.assistant.domain.feature.WakeWordPause
import com.kattappa.assistant.voice.wakeword.AudioSource
import com.kattappa.assistant.voice.wakeword.WakeWordAudio
import com.kattappa.assistant.voice.wakeword.readSamples
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.abs
import kotlin.math.sqrt

/** One enrolment recording: either a usable voice embedding, or why it was refused. */
sealed interface EnrolSample {
    data class Good(val embedding: FloatArray) : EnrolSample
    data object TooQuiet : EnrolSample
    /** Clipped: too close to the microphone or too loud. */
    data object TooLoud : EnrolSample
    data object NoMicrophone : EnrolSample
    data class Failed(val reason: String) : EnrolSample
}

/** What Settings needs to enrol the owner: one recording at a time. */
interface VoiceEnroller {
    suspend fun recordOne(phrase: String): EnrolSample

    /** Ends a walk: lets go of the voice model that was loaded for it. Safe to call twice. */
    fun close() {}
}

/** Five good recordings become one voice print. */
object Enrolment {
    const val ROUNDS = 5

    fun build(samples: List<FloatArray>): VoicePrint = VoicePrint(VoiceMatch.average(samples))
}

/**
 * Records about three seconds (in memory only, never saved or logged), keeps the loudest two seconds, refuses it if it
 * is too quiet or clipped, embeds it and drops the audio. The wake word is paused for the duration and always given back.
 */
class RecordingVoiceEnroller(
    private val sourceFactory: () -> AudioSource,
    private val embedder: () -> Result<SpeakerEmbedder>,
    private val pause: WakeWordPause,
    private val modelPresent: () -> Boolean,
    private val readContext: CoroutineContext = EmptyCoroutineContext,
) : VoiceEnroller {
    /** Loaded on the first recording of a walk and kept for the rest of it (loading takes a moment). */
    private var loaded: SpeakerEmbedder? = null

    override fun close() {
        loaded?.close()
        loaded = null
    }

    override suspend fun recordOne(phrase: String): EnrolSample {
        if (!modelPresent()) return EnrolSample.Failed("Download the voice model first.")
        pause.pause()
        val source = sourceFactory()
        try {
            // All of it off the calling (main) thread: opening the microphone and loading the model both take a moment.
            return withContext(readContext) {
                if (!source.start()) return@withContext EnrolSample.NoMicrophone
                val engine = loaded ?: embedder().getOrNull()?.also { loaded = it }
                    ?: return@withContext EnrolSample.Failed("The voice model could not be loaded.")
                val recording = source.readSamples(RECORD_SAMPLES)
                val window = loudestWindow(recording, WINDOW_SAMPLES)
                if (clippedFraction(window) > MAX_CLIPPED_FRACTION) return@withContext EnrolSample.TooLoud
                if (rms(window) < MIN_RMS) return@withContext EnrolSample.TooQuiet
                val embedding = engine.embed(window, WakeWordAudio.SAMPLE_RATE)
                    ?: return@withContext EnrolSample.Failed("The voice model could not read that recording.")
                EnrolSample.Good(VoiceMatch.normalise(embedding))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return EnrolSample.Failed("The microphone or the voice model stopped working. Please try again.")
        } finally {
            source.close()
            pause.resume()
        }
    }

    companion object {
        /** Three seconds at 16 kHz. */
        const val RECORD_SAMPLES = 3 * WakeWordAudio.SAMPLE_RATE
        const val WINDOW_SAMPLES = 2 * WakeWordAudio.SAMPLE_RATE

        /** Quieter than this (about -40 dB) is background, not a voice. */
        const val MIN_RMS = 0.01f

        /** More than 1% of the samples at full scale is clipping. */
        const val MAX_CLIPPED_FRACTION = 0.01f

        /** The [length] samples with the most energy (the whole recording when it is shorter). */
        internal fun loudestWindow(x: FloatArray, length: Int): FloatArray {
            if (x.size <= length) return x
            val prefix = DoubleArray(x.size + 1)
            for (i in x.indices) prefix[i + 1] = prefix[i] + x[i] * x[i]
            var best = 0
            var bestEnergy = -1.0
            for (start in 0..x.size - length) {
                val energy = prefix[start + length] - prefix[start]
                if (energy > bestEnergy) {
                    bestEnergy = energy
                    best = start
                }
            }
            return x.copyOfRange(best, best + length)
        }

        private fun rms(x: FloatArray): Float = if (x.isEmpty()) 0f else sqrt(x.sumOf { (it * it).toDouble() } / x.size).toFloat()

        private fun clippedFraction(x: FloatArray): Float = if (x.isEmpty()) 0f else x.count { abs(it) >= 0.99f }.toFloat() / x.size
    }
}
