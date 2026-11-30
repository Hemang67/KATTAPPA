package com.kattappa.assistant.voice.speaker

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.WakeWordPause
import com.kattappa.assistant.voice.wakeword.AudioSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

private class FakeEmbedder(var result: FloatArray? = floatArrayOf(1f, 0f, 0f), var fail: Boolean = false) : SpeakerEmbedder {
    val heard = mutableListOf<FloatArray>()
    var thread: Thread? = null
    var closed = false
    override fun embed(audio: FloatArray, sampleRate: Int): FloatArray? {
        heard += audio
        thread = Thread.currentThread()
        if (fail) throw IllegalStateException("native failure")
        return result
    }
    override fun close() {
        closed = true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class EmbeddingVerifierTest {
    private val print = VoicePrint(floatArrayOf(1f, 0f, 0f))
    private var strictness = Strictness.Medium
    private val embedder = FakeEmbedder()
    private val verifier = EmbeddingVerifier(embedder, print) { strictness }
    private val window = FloatArray(32_000) { 0.1f }

    @Test fun aMatchingVoice_isAccepted_withItsScore() = runTest {
        embedder.result = floatArrayOf(0.9f, 0.1f, 0f)
        val r = verifier.verify(window)
        assertThat(r).isInstanceOf(VerifyResult.Accepted::class.java)
        assertThat((r as VerifyResult.Accepted).score).isGreaterThan(0.9f)
    }

    @Test fun anotherVoice_isRejected_withItsScore() = runTest {
        embedder.result = floatArrayOf(0f, 1f, 0f)
        val r = verifier.verify(window)
        assertThat(r).isInstanceOf(VerifyResult.Rejected::class.java)
        assertThat((r as VerifyResult.Rejected).score).isWithin(1e-5f).of(0f)
    }

    @Test fun theThresholdFollowsTheStrictness_readLive() = runTest {
        // cosine = 0.45: above Medium (0.40), below High (0.50)
        embedder.result = floatArrayOf(0.45f, 0.893f, 0f)
        assertThat(verifier.verify(window)).isInstanceOf(VerifyResult.Accepted::class.java)
        strictness = Strictness.High
        assertThat(verifier.verify(window)).isInstanceOf(VerifyResult.Rejected::class.java)
        strictness = Strictness.Low
        assertThat(verifier.verify(window)).isInstanceOf(VerifyResult.Accepted::class.java)
    }

    @Test fun anEmbedderThatReturnsNothing_isAnError() = runTest {
        embedder.result = null
        assertThat(verifier.verify(window)).isEqualTo(VerifyResult.Error)
    }

    @Test fun anEmbedderThatThrows_isAnError() = runTest {
        embedder.fail = true
        assertThat(verifier.verify(window)).isEqualTo(VerifyResult.Error)
    }

    @Test fun aWindowThatIsTooShort_isAnError_withoutRunningTheModel() = runTest {
        assertThat(verifier.verify(FloatArray(4_000))).isEqualTo(VerifyResult.Error)
        assertThat(embedder.heard).isEmpty()
    }

    @Test fun anEmbeddingOfTheWrongLength_isAnError() = runTest {
        embedder.result = floatArrayOf(1f, 0f)
        assertThat(verifier.verify(window)).isEqualTo(VerifyResult.Error)
    }

    @Test fun theModelRunsOffTheCallingThread_soATimeoutCanDiscardIt() = runTest {
        val caller = Thread.currentThread()
        verifier.verify(window)
        assertThat(embedder.thread).isNotNull()
        assertThat(embedder.thread).isNotSameInstanceAs(caller)
    }

    @Test fun closingTheVerifier_closesTheEmbedder() {
        verifier.close()
        assertThat(embedder.closed).isTrue()
    }
}

/** A microphone that plays back a scripted signal, a chunk per read. */
private class SignalSource(private val sample: (Int) -> Short, private val startOk: Boolean = true) : AudioSource {
    var closed = false
    var started = false
    private var position = 0
    override val silenced = false
    override fun start(): Boolean {
        started = true
        return startOk
    }
    override fun read(buffer: ShortArray): Int {
        for (i in buffer.indices) buffer[i] = sample(position++)
        return buffer.size
    }
    override fun close() {
        closed = true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceEnrollerTest {
    private val log = mutableListOf<String>()
    private val pause = object : WakeWordPause {
        override suspend fun pause() { log += "pause" }
        override fun resume() { log += "resume" }
    }
    private val embedder = FakeEmbedder(result = floatArrayOf(3f, 4f))
    private var modelThere = true
    private var embedderFails = false
    private var source = SignalSource(speech())

    private fun speech(amplitude: Int = 8_000): (Int) -> Short = { i -> (sin(i * 2 * PI * 220 / 16_000) * amplitude).toInt().toShort() }

    private fun enroller() = RecordingVoiceEnroller(
        sourceFactory = { source },
        embedder = { if (embedderFails) Result.failure(IllegalStateException("no model")) else Result.success(embedder) },
        pause = pause,
        modelPresent = { modelThere },
    )

    @Test fun goodRecording_returnsAnEmbedding_andResumesTheWakeWord() = runTest {
        val e = enroller()
        val r = e.recordOne("HEY KATTAPPA")
        e.close()
        assertThat(r).isInstanceOf(EnrolSample.Good::class.java)
        assertThat((r as EnrolSample.Good).embedding.toList()).containsExactly(0.6f, 0.8f).inOrder()
        assertThat(log).containsExactly("pause", "resume").inOrder()
        assertThat(source.closed).isTrue()
        assertThat(embedder.closed).isTrue()
    }

    @Test fun theModelIsLoadedOnceForAWalk_notOncePerRound_andClosedAtTheEnd() = runTest {
        var loads = 0
        val e = RecordingVoiceEnroller(
            sourceFactory = { SignalSource(speech()) },
            embedder = { loads++; Result.success(embedder) },
            pause = pause,
            modelPresent = { modelThere },
        )
        repeat(3) { e.recordOne("HEY KATTAPPA") }
        assertThat(loads).isEqualTo(1)
        assertThat(embedder.closed).isFalse()
        e.close()
        assertThat(embedder.closed).isTrue()
        e.close() // harmless twice
    }

    @Test fun theModelLoadAndTheRecordingRunOffTheCallingThread() = runTest {
        val caller = Thread.currentThread()
        var loadThread: Thread? = null
        val e = RecordingVoiceEnroller(
            sourceFactory = { SignalSource(speech()) },
            embedder = { loadThread = Thread.currentThread(); Result.success(embedder) },
            pause = pause,
            modelPresent = { modelThere },
            readContext = kotlinx.coroutines.Dispatchers.IO,
        )
        e.recordOne("HEY KATTAPPA")
        e.close()
        assertThat(loadThread).isNotSameInstanceAs(caller)
    }

    @Test fun quietRecording_isTooQuiet_andNothingIsEmbedded() = runTest {
        source = SignalSource(speech(amplitude = 20))
        assertThat(enroller().recordOne("HEY KATTAPPA")).isEqualTo(EnrolSample.TooQuiet)
        assertThat(embedder.heard).isEmpty()
        assertThat(log).containsExactly("pause", "resume").inOrder()
    }

    @Test fun clippedRecording_isTooLoud() = runTest {
        source = SignalSource(sample = { i -> if (i % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE })
        assertThat(enroller().recordOne("HEY KATTAPPA")).isEqualTo(EnrolSample.TooLoud)
        assertThat(embedder.heard).isEmpty()
    }

    @Test fun noMicrophone() = runTest {
        source = SignalSource(speech(), startOk = false)
        assertThat(enroller().recordOne("HEY KATTAPPA")).isEqualTo(EnrolSample.NoMicrophone)
        assertThat(log).containsExactly("pause", "resume").inOrder()
        assertThat(source.closed).isTrue()
    }

    @Test fun modelMissing_isFailed_withoutTouchingTheMicrophone() = runTest {
        modelThere = false
        assertThat(enroller().recordOne("HEY KATTAPPA")).isInstanceOf(EnrolSample.Failed::class.java)
        assertThat(source.started).isFalse()
        assertThat(log).isEmpty()
    }

    @Test fun anEmbedderThatCannotLoad_isFailed_andEverythingIsReleased() = runTest {
        embedderFails = true
        assertThat(enroller().recordOne("HEY KATTAPPA")).isInstanceOf(EnrolSample.Failed::class.java)
        assertThat(source.closed).isTrue()
        assertThat(log).containsExactly("pause", "resume").inOrder()
    }

    @Test fun anEmbedderThatReturnsNothing_isFailed() = runTest {
        embedder.result = null
        assertThat(enroller().recordOne("HEY KATTAPPA")).isInstanceOf(EnrolSample.Failed::class.java)
    }

    @Test fun cancelled_resumesTheWakeWord() = runTest {
        val job = launch { enroller().recordOne("HEY KATTAPPA") }
        job.cancel(CancellationException("stop"))
        advanceUntilIdle()
        assertThat(log.count { it == "pause" }).isEqualTo(log.count { it == "resume" })
    }

    @Test fun onlyTheLoudestTwoSecondsAreEmbedded_andNothingElseHoldsTheAudio() = runTest {
        // quiet first second, then speech: the embedded window is the 2 s with the speech
        source = SignalSource(sample = { i -> if (i < 16_000) 30.toShort() else (sin(i * 2 * PI * 220 / 16_000) * 8_000).toInt().toShort() })
        enroller().recordOne("HEY KATTAPPA")
        val window = embedder.heard.single()
        assertThat(window.size).isEqualTo(32_000)
        assertThat(window.maxOf { kotlin.math.abs(it) }).isGreaterThan(0.2f)
        assertThat(window.take(100).maxOf { kotlin.math.abs(it) }).isGreaterThan(0.1f) // starts inside the speech, not the quiet part
    }

    @Test fun buildAveragesFive() {
        val samples = List(Enrolment.ROUNDS) { floatArrayOf(1f, 0f) } + listOf()
        assertThat(Enrolment.ROUNDS).isEqualTo(5)
        val print = Enrolment.build(samples)
        assertThat(print.values.toList()).containsExactly(1f, 0f).inOrder()
        assertThrows(IllegalArgumentException::class.java) { Enrolment.build(emptyList()) }
    }
}
