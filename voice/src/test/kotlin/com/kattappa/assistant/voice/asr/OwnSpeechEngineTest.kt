package com.kattappa.assistant.voice.asr

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.speech.SttEvent
import com.kattappa.assistant.voice.wakeword.AudioSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.File

private class ScriptedSource(var startResult: Boolean = true, val level: Short = 3_000, var readResult: (Int) -> Int = { 1_600 }) : AudioSource {
    var started = 0
    var closed = 0
    var reads = 0
    val buffers = mutableListOf<Short>()
    override val silenced = false
    override fun start(): Boolean { started++; return startResult }
    override fun read(buffer: ShortArray): Int {
        val n = readResult(reads++)
        if (n > 0) buffer.fill(level)
        return n
    }
    override fun close() { closed++ }
}

/** [heard] gives the text the recogniser holds after chunk n; [endpointAt] says after which chunk it reports an endpoint. */
private class ScriptedRecognizer(val heard: (Int) -> String, val endpointAt: (Int) -> Boolean) : StreamingRecognizer {
    var chunks = 0
    var closed = false
    val received = mutableListOf<FloatArray>()
    var resets = 0
    override fun accept(samples: FloatArray, sampleRate: Int) { received += samples; chunks++ }
    override fun text() = heard(chunks)
    override fun isEndpoint() = endpointAt(chunks)
    override fun reset() { resets++ }
    override fun close() { closed = true }
}

@OptIn(ExperimentalCoroutinesApi::class)
class OwnSpeechEngineTest {
    private val sources = mutableListOf<ScriptedSource>()
    private val recognizers = mutableListOf<ScriptedRecognizer>()
    private var factoryCalls = 0
    private var installed = true
    private var makeSource: () -> ScriptedSource = { ScriptedSource() }
    private var makeRecognizer: () -> Result<StreamingRecognizer> = {
        Result.success(ScriptedRecognizer(heard = { if (it >= 3) "CALL PAPA" else if (it >= 2) "CALL" else "" }, endpointAt = { it >= 8 }).also { r -> recognizers += r })
    }

    private var now = 0L

    private fun engine() = OwnSpeechEngine(
        sourceFactory = { makeSource().also { sources += it } },
        recognizerFactory = { _ -> factoryCalls++; makeRecognizer() },
        modelDir = { File("asr") },
        modelInstalled = { installed },
        clock = { now },
    )

    private suspend fun run(e: OwnSpeechEngine = engine()) = e.listen(AppLanguage.ENGLISH, online = false).toList()

    @Test fun aCommand_isHeardAsItIsSaid_partsFirst_thenTheWholeThing() = runTest {
        val events = run()
        assertThat(events.first()).isEqualTo(SttEvent.Ready)
        assertThat(events.filterIsInstance<SttEvent.Partial>().map { it.text }).containsExactly("call", "call papa").inOrder()
        assertThat(events.last()).isEqualTo(SttEvent.Final(listOf("call papa"), null))
        assertThat(events.filterIsInstance<SttEvent.Error>()).isEmpty()
    }

    @Test fun theTextIsLowerCase_asTheCommandParserExpects() = runTest {
        makeRecognizer = { Result.success(ScriptedRecognizer({ "OPEN CALL OF DUTY" }, { it >= 4 }).also { recognizers += it }) }
        assertThat((run().last() as SttEvent.Final).alternatives).containsExactly("open call of duty")
    }

    @Test fun theMicrophone_isOpenedOnce_andAlwaysGivenBack() = runTest {
        run()
        assertThat(sources).hasSize(1)
        assertThat(sources[0].started).isEqualTo(1)
        assertThat(sources[0].closed).isEqualTo(1)
    }

    @Test fun levels_areReportedBetweenZeroAndOne() = runTest {
        val levels = run().filterIsInstance<SttEvent.Level>().map { it.level }
        assertThat(levels).isNotEmpty()
        assertThat(levels.all { it in 0f..1f }).isTrue()
        assertThat(levels.max()).isGreaterThan(0f)
    }

    @Test fun quietAudio_isTurnedUpBeforeTheRecogniserHearsIt() = runTest {
        makeSource = { ScriptedSource(level = 100) }
        run()
        val first = recognizers[0].received.first()[0]
        assertThat(first).isGreaterThan(100f / 32768f * 5f)
    }

    @Test fun silence_forSixSeconds_isNoSpeech() = runTest {
        makeRecognizer = { Result.success(ScriptedRecognizer({ "" }, { false }).also { recognizers += it }) }
        val events = run()
        assertThat(events.last()).isEqualTo(SttEvent.Error(SttError.NoSpeech))
        assertThat(sources[0].reads).isEqualTo(OwnSpeechEngine.NO_SPEECH_CHUNKS)
        assertThat(sources[0].closed).isEqualTo(1)
    }

    @Test fun anEndpointWithNoWords_isJustSilence_itKeepsListeningForTheCommand() = runTest {
        makeRecognizer = { Result.success(ScriptedRecognizer(heard = { if (it >= 12) "WHAT TIME IS IT" else "" }, endpointAt = { it % 5 == 0 && it < 12 }).also { recognizers += it }) }
        val events = run()
        assertThat(events.filterIsInstance<SttEvent.Final>().map { it.alternatives.single() }).containsExactly("what time is it")
        assertThat(recognizers[0].resets).isAtLeast(1) // the silence was let go of, so it cannot count as part of the command
    }

    @Test fun aLongRamble_isCutOffAndWhatWasHeardIsKept() = runTest {
        makeRecognizer = { Result.success(ScriptedRecognizer({ "TALKING ${it}" }, { false }).also { recognizers += it }) } // still going
        val events = run()
        assertThat(sources[0].reads).isEqualTo(OwnSpeechEngine.MAX_CHUNKS)
        assertThat(events.last()).isEqualTo(SttEvent.Final(listOf("talking ${OwnSpeechEngine.MAX_CHUNKS}"), null))
    }

    /** A television or a fan can keep the recogniser from ever seeing "trailing silence"; words that stop changing end the turn anyway. */
    @Test fun wordsThatStopChanging_endTheTurn_evenIfTheRecogniserNeverSaysEndpoint() = runTest {
        makeRecognizer = { Result.success(ScriptedRecognizer({ if (it >= 3) "CALL PAPA" else "" }, { false }).also { recognizers += it }) }
        val events = run()
        assertThat(events.last()).isEqualTo(SttEvent.Final(listOf("call papa"), null))
        assertThat(sources[0].reads).isEqualTo(3 + OwnSpeechEngine.STALL_CHUNKS)
    }

    @Test fun aMicrophoneThatCannotBeOpened_isBusy_andNothingElseHappens() = runTest {
        makeSource = { ScriptedSource(startResult = false) }
        val events = run()
        assertThat(events).containsExactly(SttEvent.Error(SttError.Busy))
        assertThat(sources[0].closed).isEqualTo(1)
    }

    @Test fun aMicrophoneThatDiesMidWay_isAnErrorNotAHang() = runTest {
        makeSource = { ScriptedSource(readResult = { if (it < 2) 1_600 else -1 }) }
        makeRecognizer = { Result.success(ScriptedRecognizer({ "" }, { false }).also { recognizers += it }) }
        assertThat(run().last()).isEqualTo(SttEvent.Error(SttError.Busy))
        assertThat(sources[0].closed).isEqualTo(1)
    }

    @Test fun withoutTheModel_itIsNotAvailable_andListeningSaysTheServiceIsMissing() = runTest {
        installed = false
        val e = engine()
        assertThat(e.isAvailable()).isFalse()
        assertThat(e.listen(AppLanguage.ENGLISH, false).toList()).containsExactly(SttEvent.Error(SttError.ServiceMissing))
        assertThat(sources).isEmpty() // the microphone was never opened
    }

    @Test fun aModelThatWillNotLoad_isServiceMissing_andTheMicrophoneStaysClosed() = runTest {
        makeRecognizer = { Result.failure(IllegalStateException("bad model")) }
        assertThat(run()).containsExactly(SttEvent.Error(SttError.ServiceMissing))
        assertThat(sources).isEmpty()
    }

    @Test fun theLoadedRecogniser_isKeptForTheNextCommand_soTheSecondOneStartsAtOnce() = runTest {
        val e = engine()
        run(e)
        run(e)
        assertThat(factoryCalls).isEqualTo(1)
        assertThat(recognizers[0].resets).isAtLeast(2) // wiped clean before each command
    }

    @Test fun stoppingTheFlowEarly_givesTheMicrophoneBack() = runTest {
        makeRecognizer = { Result.success(ScriptedRecognizer({ "" }, { false }).also { recognizers += it }) }
        engine().listen(AppLanguage.ENGLISH, false).take(2).toList()
        assertThat(sources[0].closed).isEqualTo(1)
    }

    @Test fun release_closesTheRecogniser_andTheNextCommandLoadsItAgain() = runTest {
        val e = engine()
        run(e)
        e.release()
        assertThat(recognizers[0].closed).isTrue()
        run(e)
        assertThat(factoryCalls).isEqualTo(2)
    }

    @Test fun aRecogniserUsedRecently_isKept() = runTest {
        val e = engine()
        run(e)
        now += 60_000
        e.releaseIfIdle(OwnSpeechEngine.IDLE_RELEASE_MILLIS)
        assertThat(recognizers[0].closed).isFalse()
    }

    @Test fun aRecogniserNobodyUsedForAWhile_isLetGoOf_forTheMemory() = runTest {
        val e = engine()
        run(e)
        now += OwnSpeechEngine.IDLE_RELEASE_MILLIS + 1
        e.releaseIfIdle(OwnSpeechEngine.IDLE_RELEASE_MILLIS)
        assertThat(recognizers[0].closed).isTrue()
        run(e)
        assertThat(factoryCalls).isEqualTo(2) // and the next command simply loads it again
    }

    @Test fun releasingWhenNothingIsLoaded_isHarmless() {
        engine().releaseIfIdle(0)
    }

    @Test fun aRecogniserInTheMiddleOfAListen_isNeverLetGoOf() = runTest {
        val e = engine()
        var checked = false
        makeRecognizer = { Result.success(ScriptedRecognizer({ it.also { if (!checked) { checked = true; now += OwnSpeechEngine.IDLE_RELEASE_MILLIS * 2; e.releaseIfIdle(OwnSpeechEngine.IDLE_RELEASE_MILLIS) } }.let { n -> if (n >= 3) "CALL PAPA" else "" } }, { it >= 8 }).also { recognizers += it }) }
        run(e)
        assertThat(recognizers[0].closed).isFalse()
    }

    @Test fun theEngineIsOnDevice_andEnglishIsInstalled() = runTest {
        val e = engine()
        assertThat(e.isAvailable()).isTrue()
        assertThat(e.hasOnDeviceRecognizer()).isTrue()
        assertThat(e.availability(AppLanguage.ENGLISH)).isEqualTo(SpeechAvailability.InstalledOffline)
    }
}
