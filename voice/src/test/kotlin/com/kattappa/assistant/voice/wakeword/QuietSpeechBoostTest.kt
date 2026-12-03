package com.kattappa.assistant.voice.wakeword

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.abs

/** A far-away voice reaches the microphone very quietly; the wake word hears it better when it is turned up. */
class QuietSpeechBoostTest {
    private val boost = QuietSpeechBoost()

    private fun chunk(peak: Float) = FloatArray(1_600) { if (it % 2 == 0) peak else -peak }
    private fun FloatArray.peak() = maxOf { abs(it) }

    @Test fun aLoudVoice_isLeftAsItIs() {
        assertThat(boost.apply(chunk(0.8f)).peak()).isWithin(1e-4f).of(0.8f)
    }

    @Test fun aQuietVoice_isTurnedUpToTheTargetLevel() {
        assertThat(boost.apply(chunk(0.05f)).peak()).isWithin(1e-4f).of(0.5f)
    }

    @Test fun theBoostIsLimited_soSilenceIsNotBlownUpWithoutEnd() {
        assertThat(boost.apply(chunk(0.001f)).peak()).isWithin(1e-4f).of(0.001f * QuietSpeechBoost.MAX_GAIN)
        assertThat(boost.apply(FloatArray(1_600)).peak()).isEqualTo(0f)
    }

    /** Inside one word the quiet parts must stay quiet next to the loud ones, or the word changes shape. */
    @Test fun rightAfterALoudPart_theQuietPartIsNotPumpedUp() {
        boost.apply(chunk(0.5f))
        assertThat(boost.apply(chunk(0.05f)).peak()).isLessThan(0.06f)
    }

    @Test fun aFewSecondsAfterALoudSound_aQuietVoiceIsTurnedUpAgain() {
        boost.apply(chunk(0.9f))
        repeat(60) { boost.apply(chunk(0.001f)) } // six seconds
        assertThat(boost.apply(chunk(0.05f)).peak()).isWithin(0.02f).of(0.5f)
    }

    @Test fun reset_forgetsTheLoudSound() {
        boost.apply(chunk(0.9f))
        boost.reset()
        assertThat(boost.apply(chunk(0.05f)).peak()).isWithin(1e-4f).of(0.5f)
    }

    @Test fun nothingIsEverClippedBeyondFullScale_andTheInputIsNotChanged() {
        val input = chunk(0.02f)
        val out = boost.apply(input)
        assertThat(out.peak()).isAtMost(1f)
        assertThat(input.peak()).isWithin(1e-6f).of(0.02f)
        assertThat(boost.apply(FloatArray(0))).isEmpty()
    }
}
