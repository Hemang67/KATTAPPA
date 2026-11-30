package com.kattappa.assistant.voice.speaker

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.voice.wakeword.VoiceCheckState
import com.kattappa.assistant.voice.wakeword.WakeWordDiagnostics
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.spec.SecretKeySpec

private class CountingEmbedder(var result: FloatArray? = floatArrayOf(1f, 0f, 0f)) : SpeakerEmbedder {
    var closed = false
    override fun embed(audio: FloatArray, sampleRate: Int): FloatArray? = result
    override fun close() {
        closed = true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceCheckSupervisorTest {
    @get:Rule val tmp = TemporaryFolder()

    private val on = MutableStateFlow(true)
    private val strictness = MutableStateFlow(Strictness.Medium)
    private val modelInstalled = MutableStateFlow(true)
    private val diagnostics = WakeWordDiagnostics()
    private val embedders = mutableListOf<CountingEmbedder>()
    private var factoryFails = false
    private var duringBuild: (() -> Unit)? = null
    private val window = FloatArray(32_000) { 0.1f }

    private val store: VoicePrintStore by lazy {
        EncryptedVoicePrintStore(File(tmp.root, "voice.print"), AesGcmCipher { SecretKeySpec(ByteArray(32) { 3 }, "AES") })
    }

    private fun enrol() = store.save(VoicePrint(floatArrayOf(1f, 0f, 0f)))

    private fun supervisor() = VoiceCheckSupervisor(
        switchOn = on,
        strictness = strictness,
        modelInstalled = modelInstalled,
        prints = store,
        embedderFactory = {
            duringBuild?.invoke()
            if (factoryFails) Result.failure(IllegalStateException("no model")) else Result.success(CountingEmbedder().also { embedders += it })
        },
        diagnostics = diagnostics,
    )

    private fun kotlinx.coroutines.test.TestScope.running(): VoiceCheckSupervisor {
        val s = supervisor()
        backgroundScope.launch { s.run() }
        runCurrent()
        return s
    }

    @Test fun switchOff_noVerifier_andTheCheckReportsOff() = runTest {
        on.value = false
        enrol()
        val s = running()
        assertThat(s.current()).isNull()
        assertThat(diagnostics.snapshot.value.voiceCheck).isEqualTo(VoiceCheckState.Off)
        assertThat(embedders).isEmpty() // off means the model is never even loaded
    }

    @Test fun everythingThere_buildsAVerifier_andReportsOn() = runTest {
        enrol()
        val s = running()
        assertThat(s.current()).isNotNull()
        assertThat(diagnostics.snapshot.value.voiceCheck).isEqualTo(VoiceCheckState.On)
    }

    @Test fun theVerifierActuallyChecksAgainstTheStoredPrint() = runTest {
        enrol()
        val s = running()
        embedders.single().result = floatArrayOf(0f, 1f, 0f)
        assertThat(s.current()!!.verify(window)).isInstanceOf(VerifyResult.Rejected::class.java)
        embedders.single().result = floatArrayOf(1f, 0f, 0f)
        assertThat(s.current()!!.verify(window)).isInstanceOf(VerifyResult.Accepted::class.java)
    }

    @Test fun modelMissing_noVerifier_withTheReason() = runTest {
        modelInstalled.value = false
        enrol()
        val s = running()
        assertThat(s.current()).isNull()
        val state = diagnostics.snapshot.value.voiceCheck
        assertThat(state).isInstanceOf(VoiceCheckState.OffBecause::class.java)
        assertThat((state as VoiceCheckState.OffBecause).reason).contains("model")
    }

    @Test fun notEnrolled_noVerifier_withTheReason() = runTest {
        val s = running()
        assertThat(s.current()).isNull()
        assertThat((diagnostics.snapshot.value.voiceCheck as VoiceCheckState.OffBecause).reason).contains("enrol")
    }

    @Test fun anEmbedderThatCannotLoad_meansNoVerifier_andIsReported() = runTest {
        factoryFails = true
        enrol()
        val s = running()
        assertThat(s.current()).isNull()
        assertThat((diagnostics.snapshot.value.voiceCheck as VoiceCheckState.Unusable).reason).contains("could not be loaded")
    }

    @Test fun deletingThePrint_dropsTheVerifier_andClosesTheModel() = runTest {
        enrol()
        val s = running()
        store.delete()
        runCurrent()
        assertThat(s.current()).isNull()
        assertThat(embedders.single().closed).isTrue()
        assertThat((diagnostics.snapshot.value.voiceCheck as VoiceCheckState.OffBecause).reason).contains("enrol")
    }

    @Test fun enrollingLater_buildsTheVerifier() = runTest {
        val s = running()
        assertThat(s.current()).isNull()
        enrol()
        runCurrent()
        assertThat(s.current()).isNotNull()
        assertThat(diagnostics.snapshot.value.voiceCheck).isEqualTo(VoiceCheckState.On)
    }

    @Test fun switchingOff_closesTheVerifier() = runTest {
        enrol()
        val s = running()
        on.value = false
        runCurrent()
        assertThat(s.current()).isNull()
        assertThat(embedders.single().closed).isTrue()
    }

    @Test fun changingTheStrictness_doesNotReloadTheModel_butIsUsedAtOnce() = runTest {
        enrol()
        val s = running()
        embedders.single().result = floatArrayOf(0.45f, 0.893f, 0f) // cosine 0.45: above Medium (0.40), below High (0.50)
        assertThat(s.current()!!.verify(window)).isInstanceOf(VerifyResult.Accepted::class.java)
        strictness.value = Strictness.High
        runCurrent()
        assertThat(embedders).hasSize(1)
        assertThat(s.current()!!.verify(window)).isInstanceOf(VerifyResult.Rejected::class.java)
    }

    @Test fun reEnrolling_replacesTheVerifier_withTheNewPrint() = runTest {
        enrol()
        val s = running()
        val first = s.current()
        store.save(VoicePrint(floatArrayOf(0f, 1f, 0f)))
        runCurrent()
        assertThat(s.current()).isNotSameInstanceAs(first)
        assertThat(embedders).hasSize(2)
        assertThat(embedders[0].closed).isTrue()
    }

    @Test fun cancellingTheSupervisor_closesTheVerifier() = runTest {
        enrol()
        val s = supervisor()
        val job = launch { s.run() }
        runCurrent()
        job.cancel()
        runCurrent()
        assertThat(embedders.single().closed).isTrue()
        assertThat(s.current()).isNull()
    }

    @Test fun rebuilding_keepsTheOldVerifier_untilTheNewOneIsReady_soNoStrangerWindowOpens() = runTest {
        enrol()
        val s = running()
        val first = s.current()
        var seen: DetectionVerifier? = null
        duringBuild = { seen = s.current() }
        store.save(VoicePrint(floatArrayOf(0f, 1f, 0f))) // re-enrol: the new verifier is being built...
        runCurrent()
        assertThat(seen).isSameInstanceAs(first) // ...and the old one was still in force while it was
        assertThat(s.current()).isNotSameInstanceAs(first)
        assertThat(embedders[0].closed).isTrue() // closed only after the swap
    }

    @Test fun anOlderRunEndingAfterANewerOneStarted_doesNotDropTheNewVerifier() = runTest {
        enrol()
        val s = supervisor()
        val older = launch { s.run() }
        runCurrent()
        val newer = backgroundScope.launch { s.run() } // a new service instance starts using the same supervisor
        runCurrent()
        val current = s.current()
        assertThat(current).isNotNull()
        older.cancel() // the old service goes away afterwards
        runCurrent()
        assertThat(s.current()).isSameInstanceAs(current)
        assertThat(embedders.last().closed).isFalse()
        newer.cancel()
    }

    @Test fun aModelThatWillNotLoad_isReportedAsUnusable_notJustOff() = runTest {
        factoryFails = true
        enrol()
        running()
        assertThat(diagnostics.snapshot.value.voiceCheck).isInstanceOf(VoiceCheckState.Unusable::class.java)
    }
}
