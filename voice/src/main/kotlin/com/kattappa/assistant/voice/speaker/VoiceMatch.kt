package com.kattappa.assistant.voice.speaker

import kotlin.math.sqrt

/** How readily "Only my voice" accepts a voice: Low accepts more (and lets more strangers in), High accepts less. */
enum class Strictness { Low, Medium, High }

/** The arithmetic of comparing voices: unit-length embeddings and their cosine similarity. */
object VoiceMatch {
    /** Scales [v] to length 1; a zero vector stays zero (never NaN). */
    fun normalise(v: FloatArray): FloatArray {
        val n = sqrt(v.sumOf { (it * it).toDouble() }).toFloat()
        return if (n == 0f) FloatArray(v.size) else FloatArray(v.size) { v[it] / n }
    }

    /** The mean of the embeddings, scaled to length 1: the print of a voice enrolled from several recordings. */
    fun average(vs: List<FloatArray>): FloatArray {
        require(vs.isNotEmpty()) { "Nothing to average." }
        val size = vs.first().size
        require(vs.all { it.size == size }) { "Embeddings differ in length." }
        val mean = FloatArray(size) { i -> vs.sumOf { it[i].toDouble() }.toFloat() / vs.size }
        return normalise(mean)
    }

    /** Similarity of two voices from -1 to 1; 0 when either is silent or their lengths differ. */
    fun cosine(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        if (na == 0.0 || nb == 0.0) return 0f
        return (dot / (sqrt(na) * sqrt(nb))).toFloat()
    }

    fun threshold(s: Strictness): Float = SpeakerModel.defaultThresholds.getValue(s)
}
