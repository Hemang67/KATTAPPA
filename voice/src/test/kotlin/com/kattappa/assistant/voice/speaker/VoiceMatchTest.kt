package com.kattappa.assistant.voice.speaker

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.math.sqrt

class VoiceMatchTest {
    private fun norm(v: FloatArray) = sqrt(v.sumOf { (it * it).toDouble() }).toFloat()

    @Test fun cosineOfIdenticalIs1() = assertThat(VoiceMatch.cosine(floatArrayOf(1f, 2f, 3f), floatArrayOf(1f, 2f, 3f))).isWithin(1e-5f).of(1f)

    @Test fun cosineOfOrthogonalIs0() = assertThat(VoiceMatch.cosine(floatArrayOf(1f, 0f), floatArrayOf(0f, 5f))).isWithin(1e-6f).of(0f)

    @Test fun cosineIsScaleInvariant() =
        assertThat(VoiceMatch.cosine(floatArrayOf(1f, 2f), floatArrayOf(10f, 20f))).isWithin(1e-5f).of(1f)

    @Test fun averageIsUnitLength() {
        val avg = VoiceMatch.average(listOf(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f), floatArrayOf(1f, 1f)))
        assertThat(norm(avg)).isWithin(1e-5f).of(1f)
    }

    @Test fun averageOfNothingThrows() {
        assertThrows(IllegalArgumentException::class.java) { VoiceMatch.average(emptyList()) }
    }

    @Test fun zeroVectorNormalisesToZeroNotNaN() {
        val n = VoiceMatch.normalise(floatArrayOf(0f, 0f, 0f))
        assertThat(n.toList()).containsExactly(0f, 0f, 0f)
        assertThat(VoiceMatch.cosine(floatArrayOf(0f, 0f), floatArrayOf(1f, 1f))).isEqualTo(0f)
    }

    @Test fun lengthMismatchCosineIs0() = assertThat(VoiceMatch.cosine(floatArrayOf(1f, 2f), floatArrayOf(1f, 2f, 3f))).isEqualTo(0f)

    @Test fun thresholdFollowsTheStrictness() {
        assertThat(VoiceMatch.threshold(Strictness.Low)).isLessThan(VoiceMatch.threshold(Strictness.High))
        assertThat(VoiceMatch.threshold(Strictness.Medium)).isEqualTo(SpeakerModel.defaultThresholds.getValue(Strictness.Medium))
    }
}
