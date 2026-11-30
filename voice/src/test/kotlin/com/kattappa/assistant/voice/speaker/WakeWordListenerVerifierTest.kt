package com.kattappa.assistant.voice.speaker

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import com.kattappa.assistant.voice.wakeword.AudioSource
import com.kattappa.assistant.voice.wakeword.KeywordDetector
import com.kattappa.assistant.voice.wakeword.KeywordDetectorFactory
import com.kattappa.assistant.voice.wakeword.WakeWordListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File

/** Each read fills the chunk with a value that counts the reads (1, 2, 3...), so a window shows which chunks it holds. */
private class CountingSource : AudioSource {
    var reads = 0
    override val silenced = false
    override fun start() = true
    override fun read(buffer: ShortArray): Int {
        reads++
        buffer.fill((reads * 100).toShort())
        return buffer.size
    }
    override fun close() = Unit
}

private class HitDetector(private val hit: (Int) -> String?) : KeywordDetector {
    var calls = 0
    override fun accept(samples: FloatArray, sampleRate: Int): String? = hit(calls++)
    override fun close() = Unit
}

private class ScriptedVerifier(var verify: suspend (FloatArray) -> VerifyResult) : DetectionVerifier {
    val windows = mutableListOf<FloatArray>()
    override suspend fun verify(audio: FloatArray): VerifyResult {
        windows += audio
        return verify.invoke(audio)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WakeWordListenerVerifierTest {
    private var hit: (Int) -> String? = { null }
    private val detections = mutableListOf<String>()
    private var verifier: DetectionVerifier? = null
    private val sources = mutableListOf<CountingSource>()
    private var skew = 0L // moves the listener's clock without suspending, like a blocking native call

    private fun TestScope.listener() = WakeWordListener(
        sourceFactory = { CountingSource().also { sources += it } },
        detectorFactory = KeywordDetectorFactory { _, _, _, _ -> Result.success(HitDetector { hit(it) }) },
        modelDir = { File("model") },
        phrases = { listOf("KATTAPPA") },
        sensitivity = { WakeWordSensitivity.Medium },
        callGuard = { false },
        clock = { currentTime + skew },
        onDetected = { detections += it },
        verifier = { verifier },
        ringSamples = 4_800,
        verifyWindowSamples = 3_200,
        chunkDelayMillis = 100,
    )

    private fun TestScope.start(): Pair<WakeWordListener, Job> {
        val l = listener()
        return l to backgroundScope.launch { l.run() }
    }

    private fun accepting(score: Float = 0.9f) = ScriptedVerifier { VerifyResult.Accepted(score) }

    @Test fun noVerifier_behavesLikeBefore_andAllocatesNoRing() = runTest {
        hit = { if (it == 1) "KATTAPPA" else null }
        val (l, _) = start()
        advanceTimeBy(1_000)
        assertThat(detections).containsExactly("KATTAPPA")
        assertThat(l.ringAllocations).isEqualTo(0)
    }

    @Test fun accepted_callsOnDetected_once_andStartsCooldown() = runTest {
        verifier = accepting(0.8f)
        hit = { if (it == 1 || it == 10) "KATTAPPA" else null } // the second hit is ~1 s later, inside the 3 s cooldown
        val (l, _) = start()
        advanceTimeBy(2_000)
        assertThat(detections).containsExactly("KATTAPPA")
        assertThat(l.stats.value.lastScore).isEqualTo(0.8f)
        assertThat(l.stats.value.rejected).isEqualTo(0)
    }

    @Test fun rejected_neverCallsOnDetected_countsIt_andDoesNotStartCooldown() = runTest {
        val results = ArrayDeque(listOf<VerifyResult>(VerifyResult.Rejected(0.2f), VerifyResult.Accepted(0.9f)))
        verifier = ScriptedVerifier { results.removeFirst() }
        hit = { if (it == 1 || it == 10) "KATTAPPA" else null } // 1 s apart: a rejection must not block the second
        val (l, _) = start()
        advanceTimeBy(2_000)
        assertThat(detections).containsExactly("KATTAPPA") // only the accepted second one
        assertThat(l.stats.value.rejected).isEqualTo(1)
        assertThat(l.stats.value.detections).isEqualTo(1)
        assertThat(l.stats.value.lastScore).isEqualTo(0.9f)
    }

    @Test fun rejected_alone_firesNothing() = runTest {
        verifier = ScriptedVerifier { VerifyResult.Rejected(0.1f) }
        hit = { if (it == 1) "KATTAPPA" else null }
        val (l, _) = start()
        advanceTimeBy(2_000)
        assertThat(detections).isEmpty()
        assertThat(l.stats.value.rejected).isEqualTo(1)
        assertThat(l.stats.value.lastScore).isEqualTo(0.1f)
    }

    @Test fun error_isCounted_andIgnored() = runTest {
        verifier = ScriptedVerifier { VerifyResult.Error }
        hit = { if (it == 1) "KATTAPPA" else null }
        val (l, _) = start()
        advanceTimeBy(2_000)
        assertThat(detections).isEmpty()
        assertThat(l.stats.value.verifyErrors).isEqualTo(1)
    }

    @Test fun aThrowingVerifier_isCountedAsAnError_notACrash() = runTest {
        verifier = ScriptedVerifier { throw IllegalStateException("native failure") }
        hit = { if (it == 1) "KATTAPPA" else null }
        val (l, job) = start()
        advanceTimeBy(2_000)
        assertThat(job.isActive).isTrue()
        assertThat(detections).isEmpty()
        assertThat(l.stats.value.verifyErrors).isEqualTo(1)
    }

    @Test fun timeout_isCountedAsAnError_andIgnored() = runTest {
        verifier = ScriptedVerifier { delay(5_000); VerifyResult.Accepted(0.9f) }
        hit = { if (it == 1) "KATTAPPA" else null }
        val (l, _) = start()
        advanceTimeBy(900)
        assertThat(l.stats.value.verifyErrors).isEqualTo(0) // still within the 1 s limit
        advanceTimeBy(1_500)
        assertThat(detections).isEmpty()
        assertThat(l.stats.value.verifyErrors).isEqualTo(1)
    }

    @Test fun listeningContinues_whileAVerificationIsRunning() = runTest {
        val release = CompletableDeferred<Unit>()
        verifier = ScriptedVerifier { release.await(); VerifyResult.Accepted(0.9f) }
        hit = { if (it == 1) "KATTAPPA" else null }
        start()
        advanceTimeBy(500)
        val readsSoFar = sources.single().reads
        advanceTimeBy(300)
        assertThat(sources.single().reads).isGreaterThan(readsSoFar) // the read loop was not blocked by the check
        release.complete(Unit)
        advanceTimeBy(100)
        assertThat(detections).containsExactly("KATTAPPA")
    }

    @Test fun aHitWhileVerifying_isIgnored() = runTest {
        val release = CompletableDeferred<Unit>()
        val v = ScriptedVerifier { release.await(); VerifyResult.Accepted(0.9f) }
        verifier = v
        hit = { if (it == 1 || it == 4) "KATTAPPA" else null }
        start()
        advanceTimeBy(900)
        assertThat(v.windows).hasSize(1)
        release.complete(Unit)
        advanceTimeBy(100)
        assertThat(detections).containsExactly("KATTAPPA")
    }

    @Test fun resultAfterPause_isDropped_evenIfResumedBeforeItArrives() = runTest {
        val release = CompletableDeferred<Unit>()
        verifier = ScriptedVerifier { release.await(); VerifyResult.Accepted(0.9f) }
        hit = { if (it == 1) "KATTAPPA" else null }
        val (l, _) = start()
        advanceTimeBy(500)
        l.pause()
        l.resume() // the conversation was over before the check finished: still a different moment
        release.complete(Unit)
        advanceTimeBy(500)
        assertThat(detections).isEmpty()
    }

    @Test fun resultAfterCancel_isDropped() = runTest {
        val release = CompletableDeferred<Unit>()
        verifier = ScriptedVerifier { release.await(); VerifyResult.Accepted(0.9f) }
        hit = { if (it == 1) "KATTAPPA" else null }
        val (_, job) = start()
        advanceTimeBy(500)
        job.cancel()
        release.complete(Unit)
        advanceTimeBy(500)
        assertThat(detections).isEmpty()
    }

    @Test fun verifierReceivesTheLastWindowOfAudio() = runTest {
        val v = accepting()
        verifier = v
        hit = { if (it == 3) "KATTAPPA" else null } // the 4th chunk
        start()
        advanceTimeBy(800)
        val w = v.windows.single()
        assertThat(w.size).isEqualTo(3_200) // two chunks
        assertThat(w[0]).isEqualTo(300 / 32768f) // chunk 3
        assertThat(w[1_599]).isEqualTo(300 / 32768f)
        assertThat(w[1_600]).isEqualTo(400 / 32768f) // chunk 4, the one the phrase ended in
        assertThat(w[3_199]).isEqualTo(400 / 32768f)
    }

    @Test fun ringIsClearedOnPause() = runTest {
        val v = accepting()
        verifier = v
        var hitNext = false
        hit = { if (hitNext) { hitNext = false; "KATTAPPA" } else null }
        val (l, _) = start()
        advanceTimeBy(1_000) // plenty of audio in the ring
        l.pause()
        advanceTimeBy(300)
        l.resume()
        hitNext = true
        advanceTimeBy(300)
        assertThat(v.windows).hasSize(1)
        assertThat(v.windows.single().size).isEqualTo(1_600) // only the chunk heard after the pause
    }

    @Test fun changingTheVerifier_dropsTheOldCheck_andStartsAFreshWindow() = runTest {
        val release = CompletableDeferred<Unit>()
        val old = ScriptedVerifier { release.await(); VerifyResult.Accepted(0.9f) }
        verifier = old
        hit = { if (it == 1) "KATTAPPA" else null }
        val (l, _) = start()
        advanceTimeBy(500)
        assertThat(l.ringAllocations).isEqualTo(1)
        verifier = accepting() // for example the strictness changed and a new verifier was built
        advanceTimeBy(300)
        assertThat(l.ringAllocations).isEqualTo(2)
        release.complete(Unit)
        advanceTimeBy(300)
        assertThat(detections).isEmpty() // the old check belonged to the old verifier
    }

    @Test fun verifierRemoved_goesBackToAcceptingEveryDetection_andFreesTheRing() = runTest {
        verifier = ScriptedVerifier { VerifyResult.Rejected(0.0f) }
        var hitNext = false
        hit = { if (hitNext) { hitNext = false; "KATTAPPA" } else null }
        val (l, _) = start()
        advanceTimeBy(500)
        verifier = null // "Only my voice" was switched off
        advanceTimeBy(300)
        hitNext = true
        advanceTimeBy(300)
        assertThat(detections).containsExactly("KATTAPPA")
        assertThat(l.ringAllocations).isEqualTo(1) // allocated once, never again
    }

    @Test fun aBlockingVerifierThatOverruns_isIgnored_evenThoughItNeverSuspended() = runTest {
        // A native call cannot be interrupted by the timeout, so the time it took is measured instead.
        verifier = ScriptedVerifier { skew += 3_000; VerifyResult.Accepted(0.9f) }
        hit = { if (it == 1) "KATTAPPA" else null }
        val (l, _) = start()
        advanceTimeBy(1_000)
        assertThat(detections).isEmpty()
        assertThat(l.stats.value.verifyErrors).isEqualTo(1)
    }

    @Test fun aVerifierThatTakesJustUnderTheLimit_isStillAccepted() = runTest {
        verifier = ScriptedVerifier { skew += 900; VerifyResult.Accepted(0.9f) }
        hit = { if (it == 1) "KATTAPPA" else null }
        start()
        advanceTimeBy(1_000)
        assertThat(detections).containsExactly("KATTAPPA")
    }
}
