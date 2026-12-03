package com.kattappa.assistant.voice.wakeword

import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import java.io.File

/** Listens to audio for the wake phrases. Everything above it is tested with a fake. */
interface KeywordDetector : AutoCloseable {
    /** Feeds a chunk of mono audio in [-1, 1]; returns the phrase if it was just heard, else null. */
    fun accept(samples: FloatArray, sampleRate: Int): String?
}

fun interface KeywordDetectorFactory {
    /** A failure carries a message the owner can read (a phrase the model cannot spell, or a missing model file). */
    fun create(
        modelDir: File,
        phrases: List<String>,
        sensitivity: WakeWordSensitivity,
        /** What the model heard when the owner said each phrase (their own pronunciation), by phrase. */
        learned: Map<String, List<String>>,
    ): Result<KeywordDetector>
}

/** How the phrases are written for sherpa-onnx's keyword spotter, and how eager each sensitivity is. */
object KeywordList {
    data class Tuning(val boost: Float, val threshold: Float)

    /** The owner had to repeat the phrase two or three times, so each level hears more readily than it first did (docs/decisions.md). */
    fun tuning(s: WakeWordSensitivity): Tuning = when (s) {
        WakeWordSensitivity.Low -> Tuning(boost = 1.5f, threshold = 0.30f)
        WakeWordSensitivity.Medium -> Tuning(boost = 2.0f, threshold = 0.20f)
        WakeWordSensitivity.High -> Tuning(boost = 2.5f, threshold = 0.12f)
    }

    /**
     * One line per spelling of a phrase: its model tokens, then ":boost #threshold", then "@LABEL" (the phrase with
     * spaces as underscores), which is what the spotter reports back. Several spellings of one phrase share a label.
     * The spotter needs tokens, not plain words.
     */
    fun text(phrases: List<Pair<String, List<String>>>, s: WakeWordSensitivity): String {
        val t = tuning(s)
        return phrases.joinToString("\n") { (phrase, tokens) ->
            "${tokens.joinToString(" ")} :${t.boost} #${t.threshold} @${labelOf(phrase)}"
        }
    }

    /** The label a phrase is reported under (spaces become underscores, which the spotter needs). */
    fun labelOf(phrase: String): String = phrase.replace(' ', '_')

    fun phraseOf(label: String): String = label.replace('_', ' ')
}
