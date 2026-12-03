package com.kattappa.assistant.voice.wakeword

import kotlin.math.abs
import kotlin.math.max

/**
 * Automatic gain for the wake word: a voice from across the room arrives very quietly (the recogniser's microphone
 * source applies no gain of its own), and the detector hears it better turned up. Only ever turns up, never past
 * [MAX_GAIN] and never past full scale. It follows the loudest recent sound, which it forgets slowly, so the quiet
 * parts of one word are not pumped up against its loud parts. It cannot lift a voice out of noise: both get louder.
 */
class QuietSpeechBoost {
    private var envelope = 0f

    /** Forgets what it has heard (a new microphone session). */
    fun reset() {
        envelope = 0f
    }

    /** A louder copy of one chunk of mono audio in [-1, 1]. */
    fun apply(samples: FloatArray): FloatArray {
        var peak = 0f
        for (s in samples) peak = max(peak, abs(s))
        envelope = max(peak, envelope * RELEASE_PER_CHUNK)
        val gain = if (envelope > 0f) (TARGET_PEAK / envelope).coerceIn(1f, MAX_GAIN) else 1f
        return FloatArray(samples.size) { (samples[it] * gain).coerceIn(-1f, 1f) }
    }

    companion object {
        const val MAX_GAIN = 30f
        private const val TARGET_PEAK = 0.5f

        /** Applied once per chunk (100 ms): the memory of a loud sound halves in about 1.4 seconds. */
        private const val RELEASE_PER_CHUNK = 0.95f
    }
}
