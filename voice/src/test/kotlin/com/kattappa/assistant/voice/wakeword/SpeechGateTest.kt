package com.kattappa.assistant.voice.wakeword

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.util.Random

/** The wake word listens all day: while the room is quiet the (expensive) detector is not fed, and speech opens the gate. */
class SpeechGateTest {
    private val gate = SpeechGate()
    private val random = Random(3)

    private fun noise(amplitude: Float) = FloatArray(1_600) { random.nextGaussian().toFloat() * amplitude }
    private fun voice(amplitude: Float) = FloatArray(1_600) { (if (it % 40 < 20) amplitude else -amplitude) + random.nextGaussian().toFloat() * 0.0003f }

    /** Chunks handed to the detector for this stretch of audio. */
    private fun feed(vararg stretch: FloatArray): Int = stretch.sumOf { gate.offer(it, it).size }

    private fun quietRoom(chunks: Int, amplitude: Float = 0.0004f) = List(chunks) { noise(amplitude) }.toTypedArray()

    @Test fun aQuietRoom_isNotFedToTheDetector() {
        val fed = feed(*quietRoom(600)) // a minute
        assertThat(fed).isAtMost(3)
    }

    @Test fun whenSomeoneSpeaks_theGateOpens_andTheLeadInIsIncluded() {
        feed(*quietRoom(50))
        val out = gate.offer(voice(0.05f), voice(0.05f))
        assertThat(out.size).isEqualTo(SpeechGate.PRE_ROLL_CHUNKS + 1) // the quiet chunks just before, then the first loud one
    }

    @Test fun theLeadIn_isTheAudioJustBeforeTheVoice_inOrder() {
        feed(*quietRoom(50))
        // Each chunk carries a marker in its first sample, far too small to change how loud the chunk is.
        val before = (1..SpeechGate.PRE_ROLL_CHUNKS).map { i -> noise(0.0004f).also { it[0] = 1e-5f * i } }
        for (c in before) gate.offer(c, c)
        val out = gate.offer(voice(0.05f), voice(0.05f))
        assertThat(out.dropLast(1).map { it[0] }).containsExactlyElementsIn(before.map { it[0] }).inOrder()
    }

    @Test fun aVeryQuietVoice_inAQuietRoom_stillOpensIt() {
        feed(*quietRoom(50))
        assertThat(gate.offer(voice(0.004f), voice(0.004f))).isNotEmpty()
    }

    @Test fun theGateStaysOpenThroughTheWordsAndTheirPauses_thenCloses() {
        feed(*quietRoom(50))
        gate.offer(voice(0.05f), voice(0.05f))
        var fed = 0
        repeat(SpeechGate.HANGOVER_CHUNKS) { fed += gate.offer(noise(0.0004f), noise(0.0004f)).size }
        assertThat(fed).isEqualTo(SpeechGate.HANGOVER_CHUNKS) // a pause inside a phrase is still fed
        assertThat(gate.offer(noise(0.0004f), noise(0.0004f))).isEmpty() // then it closes again
    }

    @Test fun aSecondPhraseAfterAPause_opensItAgain() {
        feed(*quietRoom(50))
        gate.offer(voice(0.05f), voice(0.05f))
        feed(*quietRoom(40))
        assertThat(gate.offer(voice(0.05f), voice(0.05f))).isNotEmpty()
    }

    @Test fun aSteadyLoudNoise_isLearnedAsTheRoom_soItDoesNotKeepTheGateOpenAllDay() {
        feed(*quietRoom(10))
        val fed = feed(*Array(1_200) { noise(0.02f) }) // two minutes of a fan
        assertThat(fed).isLessThan(200) // under a sixth of the chunks, mostly while it was still being learned
    }

    @Test fun aVoice_overASteadyNoise_stillOpensIt() {
        feed(*Array(300) { noise(0.01f) })
        assertThat(gate.offer(voice(0.12f), voice(0.12f))).isNotEmpty()
    }

    @Test fun theGateDecidesOnTheRawAudio_butHandsOnTheOtherChunk() {
        feed(*quietRoom(50))
        val raw = voice(0.05f)
        val turnedUp = FloatArray(raw.size) { raw[it] * 10f }
        val out = gate.offer(raw, turnedUp)
        assertThat(out.last()).isSameInstanceAs(turnedUp)
    }

    @Test fun reset_forgetsTheLeadInAndTheRoom() {
        feed(*quietRoom(50))
        gate.reset()
        // Right after a reset there is no lead-in to hand over, and the first chunk only teaches the room.
        assertThat(gate.offer(voice(0.05f), voice(0.05f))).isEmpty()
    }

    @Test fun anEmptyChunk_isHarmless() {
        assertThat(gate.offer(FloatArray(0), FloatArray(0))).isEmpty()
    }
}
