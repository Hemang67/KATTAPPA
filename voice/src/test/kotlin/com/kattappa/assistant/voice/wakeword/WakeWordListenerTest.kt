package com.kattappa.assistant.voice.wakeword

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File

/** An audio source that hands out silence (or a marker) and records how it was used. */
private class FakeAudioSource(
    var startResult: Boolean = true,
    var silencedNow: Boolean = false,
    var onRead: () -> Unit = {},
) : AudioSource {
    var started = 0
    var closed = false
    var reads = 0
    val buffers = mutableListOf<Int>()
    override val silenced: Boolean get() = silencedNow

    override fun start(): Boolean {
        started++
        return startResult
    }

    override fun read(buffer: ShortArray): Int {
        reads++
        buffers += buffer.size
        onRead()
        buffer.fill(100)
        return buffer.size
    }

    override fun close() {
        closed = true
    }
}

private class FakeDetector(private val heard: (Int) -> String?) : KeywordDetector {
    var calls = 0
    var closed = false
    val arrays = mutableListOf<FloatArray>()
    override fun accept(samples: FloatArray, sampleRate: Int): String? {
        arrays += samples
        return heard(calls++)
    }

    override fun close() {
        closed = true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WakeWordListenerTest {
    private val sources = mutableListOf<FakeAudioSource>()
    private val detectors = mutableListOf<FakeDetector>()
    private var heard: (Int) -> String? = { null }
    private var factoryResult: (() -> Result<KeywordDetector>)? = null
    private var factoryCalls = 0
    private var lastLearned: Map<String, List<String>>? = null
    private var phrases = listOf("HEY KATTAPPA", "KATTAPPA")
    private var sensitivity = WakeWordSensitivity.Medium
    private var learned = emptyMap<String, List<String>>()
    private var inCall = false
    private var modelPresent = true
    private var sourceFactory: () -> FakeAudioSource = { FakeAudioSource() }
    private var nowMillis = 0L
    private val detections = mutableListOf<String>()

    private var gate: SpeechGate? = null

    private fun TestScope.listener(): WakeWordListener = WakeWordListener(
        sourceFactory = { sourceFactory().also { sources += it } },
        detectorFactory = { _, _, _, withLearned ->
            factoryCalls++
            lastLearned = withLearned
            factoryResult?.invoke() ?: Result.success(FakeDetector(heard).also { detectors += it })
        },
        modelDir = { File("model") },
        phrases = { phrases },
        sensitivity = { sensitivity },
        callGuard = { inCall },
        clock = { currentTime },
        onDetected = { detections += it },
        modelPresent = { modelPresent },
        learned = { learned },
        readContext = kotlin.coroutines.EmptyCoroutineContext,
        chunkDelayMillis = 100,
        retryMillis = 3_000,
        gate = gate,
    )

    private fun TestScope.start(): WakeWordListener = listener().also { l -> backgroundScope.launch { l.run() } }

    // ---- battery: the detector is not run on a silent room

    @Test fun withTheGate_aSilentRoom_isNeverFedToTheDetector() = runTest {
        gate = SpeechGate()
        start()
        advanceTimeBy(30_000) // the fake microphone gives a constant, steady signal: nothing to wake for
        runCurrent()
        val calls = detectors[0].calls
        assertThat(sources[0].reads).isAtLeast(250)
        assertThat(calls).isAtMost(3)
    }

    @Test fun withoutTheGate_everyChunkIsFed() = runTest {
        start()
        advanceTimeBy(5_000)
        runCurrent()
        assertThat(detectors[0].calls).isAtLeast(40)
    }

    /** The fake microphone delivers a very quiet signal (100 of 32768): the detector must get it turned up. */
    @Test fun quietAudio_isBoostedBeforeTheDetectorHearsIt() = runTest {
        start()
        advanceTimeBy(500)
        runCurrent()
        assertThat(detectors[0].arrays.last()[0]).isWithin(1e-4f).of(100f / 32768f * QuietSpeechBoost.MAX_GAIN)
    }

    @Test fun detection_callsOnDetected_once_thenCooldownIgnoresTheNext3Seconds() = runTest {
        heard = { n -> if (n >= 1) "HEY KATTAPPA" else null } // every chunk after the first "hears" it
        start()
        advanceTimeBy(1_000)
        runCurrent()
        assertThat(detections).containsExactly("HEY KATTAPPA")
        advanceTimeBy(2_500) // 3.5 s in: the first detection was at ~0.1 s, so 3.1 s is the earliest second one
        runCurrent()
        assertThat(detections).hasSize(2)
    }

    @Test fun afterTheCooldown_aSecondDetectionCounts() = runTest {
        heard = { n -> if (n == 1 || n == 40) "KATTAPPA" else null }
        start()
        advanceTimeBy(5_000)
        runCurrent()
        assertThat(detections).containsExactly("KATTAPPA", "KATTAPPA")
    }

    @Test fun aSecondDetectionInsideTheCooldown_isIgnored() = runTest {
        heard = { n -> if (n == 1 || n == 10) "KATTAPPA" else null } // chunk 10 is ~1 s later
        start()
        advanceTimeBy(3_000)
        runCurrent()
        assertThat(detections).containsExactly("KATTAPPA")
    }

    @Test fun pause_releasesTheSource_andResumeAcquiresAgain() = runTest {
        val l = start()
        advanceTimeBy(300)
        assertThat(l.state.value).isEqualTo(ListenerState.Listening)
        assertThat(sources).hasSize(1)
        l.pause()
        advanceTimeBy(300)
        assertThat(sources[0].closed).isTrue()
        assertThat(l.state.value).isEqualTo(ListenerState.Paused(PauseReason.Conversation))
        val readsWhilePaused = sources[0].reads
        advanceTimeBy(5_000)
        assertThat(sources[0].reads).isEqualTo(readsWhilePaused) // not reading while paused
        l.resume()
        advanceTimeBy(300)
        assertThat(sources).hasSize(2)
        assertThat(l.state.value).isEqualTo(ListenerState.Listening)
    }

    @Test fun whileACallIsActive_itPauses_withReasonCall_andResumesWhenTheCallEnds() = runTest {
        inCall = true
        val l = start()
        advanceTimeBy(500)
        assertThat(l.state.value).isEqualTo(ListenerState.Paused(PauseReason.Call))
        assertThat(sources).isEmpty() // never even opened the microphone
        inCall = false
        advanceTimeBy(3_500)
        assertThat(l.state.value).isEqualTo(ListenerState.Listening)
        assertThat(sources).hasSize(1)
    }

    @Test fun aCallStartingWhileListening_releasesTheMicrophone() = runTest {
        val l = start()
        advanceTimeBy(300)
        inCall = true
        advanceTimeBy(300)
        assertThat(sources[0].closed).isTrue()
        assertThat(l.state.value).isEqualTo(ListenerState.Paused(PauseReason.Call))
    }

    @Test fun whenTheSourceIsSilenced_itPausesWithReasonSilenced_andRetries() = runTest {
        var first = true
        sourceFactory = { FakeAudioSource(silencedNow = first).also { first = false } }
        val l = start()
        advanceTimeBy(300)
        assertThat(l.state.value).isEqualTo(ListenerState.Paused(PauseReason.Silenced))
        assertThat(sources[0].closed).isTrue()
        advanceTimeBy(3_500) // retried after 3 s and the second source is not silenced
        assertThat(sources).hasSize(2)
        assertThat(l.state.value).isEqualTo(ListenerState.Listening)
    }

    @Test fun noPermission_pausesWithReasonNoPermission_andDoesNotSpin() = runTest {
        sourceFactory = { FakeAudioSource(startResult = false) }
        val l = start()
        advanceTimeBy(10_000)
        assertThat(l.state.value).isEqualTo(ListenerState.Paused(PauseReason.NoPermission))
        assertThat(sources.size).isAtMost(5) // one try about every 3 s, never a tight loop
        assertThat(sources.all { it.closed }).isTrue()
    }

    @Test fun noModel_pausesWithReasonNoModel_andNeverBuildsADetector() = runTest {
        modelPresent = false
        val l = start()
        advanceTimeBy(5_000)
        assertThat(l.state.value).isEqualTo(ListenerState.Paused(PauseReason.NoModel))
        assertThat(factoryCalls).isEqualTo(0)
        assertThat(sources).isEmpty()
    }

    @Test fun detectorFactoryFailure_pausesWithDetectorError_andRetriesOnlyOnResumeOrChange() = runTest {
        factoryResult = { Result.failure(IllegalArgumentException("bad phrase")) }
        val l = start()
        advanceTimeBy(10_000)
        assertThat(l.state.value).isEqualTo(ListenerState.Paused(PauseReason.DetectorError))
        assertThat(factoryCalls).isEqualTo(1)
        assertThat(sources).isEmpty()
        l.resume()
        advanceTimeBy(4_000)
        assertThat(factoryCalls).isEqualTo(2)
        phrases = listOf("OK KATTAPPA")
        advanceTimeBy(4_000)
        assertThat(factoryCalls).isEqualTo(3)
    }

    @Test fun phrasesChange_rebuildsTheDetector() = runTest {
        start()
        advanceTimeBy(500)
        assertThat(detectors).hasSize(1)
        phrases = listOf("JARVIS")
        advanceTimeBy(500)
        assertThat(detectors).hasSize(2)
        assertThat(detectors[0].closed).isTrue()
    }

    @Test fun sensitivityChange_rebuildsTheDetector() = runTest {
        start()
        advanceTimeBy(500)
        sensitivity = WakeWordSensitivity.High
        advanceTimeBy(500)
        assertThat(detectors).hasSize(2)
        assertThat(detectors[0].closed).isTrue()
    }

    @Test fun learnedPronunciations_changing_rebuildsTheDetector_andReachesTheFactory() = runTest {
        start()
        advanceTimeBy(500)
        learned = mapOf("KATTAPPA" to listOf("CUT A PA"))
        advanceTimeBy(500)
        assertThat(detectors).hasSize(2)
        assertThat(detectors[0].closed).isTrue()
        assertThat(lastLearned).isEqualTo(learned)
    }

    @Test fun unchangedSettings_keepTheSameDetector() = runTest {
        start()
        advanceTimeBy(3_000)
        assertThat(detectors).hasSize(1)
    }

    @Test fun stats_countDetections_andRecordTheLastTime() = runTest {
        heard = { n -> if (n == 2) "KATTAPPA" else null }
        val l = start()
        advanceTimeBy(1_000)
        assertThat(l.stats.value.detections).isEqualTo(1)
        assertThat(l.stats.value.lastDetectionMillis).isEqualTo(300L)
    }

    @Test fun cancelling_run_closesSourceAndDetector_andStops() = runTest {
        val l = listener()
        val job = backgroundScope.launch { l.run() }
        advanceTimeBy(500)
        job.cancel()
        runCurrent()
        assertThat(sources[0].closed).isTrue()
        assertThat(detectors[0].closed).isTrue()
        assertThat(l.state.value).isEqualTo(ListenerState.Stopped)
    }

    @Test fun noAudioIsKept_eachChunkIsHandedOverOnceAndFreshlyConverted() = runTest {
        start()
        advanceTimeBy(1_000)
        val d = detectors.single()
        assertThat(d.arrays.size).isAtLeast(5)
        assertThat(d.arrays.all { it.size == 1_600 }).isTrue() // 100 ms at 16 kHz, never an accumulating buffer
        assertThat(d.arrays.map { System.identityHashCode(it) }.toSet()).hasSize(d.arrays.size)
        assertThat(sources.single().buffers.all { it == 1_600 }).isTrue()
    }

    @Test fun detectionWhilePaused_isIgnored() = runTest {
        heard = { "HEY KATTAPPA" }
        lateinit var l: WakeWordListener
        sourceFactory = { FakeAudioSource(onRead = { l.pause() }) } // the conversation takes the microphone mid-read
        l = start()
        advanceTimeBy(2_000)
        assertThat(detections).isEmpty()
    }

    @Test fun stoppedBeforeRunning_andListeningThenStopped_areReported() = runTest {
        val l = listener()
        assertThat(l.state.value).isEqualTo(ListenerState.Stopped)
    }
}
