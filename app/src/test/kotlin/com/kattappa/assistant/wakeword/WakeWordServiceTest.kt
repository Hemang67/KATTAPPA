package com.kattappa.assistant.wakeword

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.InMemorySettingsRepository
import com.kattappa.assistant.core.data.featureGate
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.voice.wakeword.AudioSource
import com.kattappa.assistant.voice.wakeword.KeywordDetector
import com.kattappa.assistant.voice.wakeword.KeywordDetectorFactory
import com.kattappa.assistant.voice.wakeword.MicArbiter
import com.kattappa.assistant.voice.wakeword.WakeWordModel
import com.kattappa.assistant.voice.wakeword.WakeWordDiagnostics
import com.kattappa.assistant.voice.wakeword.VoiceCheckState
import com.kattappa.assistant.voice.speaker.AesGcmCipher
import com.kattappa.assistant.voice.speaker.EncryptedVoicePrintStore
import com.kattappa.assistant.voice.speaker.SpeakerEmbedder
import com.kattappa.assistant.voice.speaker.Strictness
import com.kattappa.assistant.voice.speaker.VoiceCheckSupervisor
import com.kattappa.assistant.voice.speaker.VoicePrint
import kotlinx.coroutines.flow.MutableStateFlow
import javax.crypto.spec.SecretKeySpec
import com.kattappa.assistant.voice.wakeword.WakeWordModelStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import okhttp3.OkHttpClient
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

class WakeWordTestApp : Application(), WakeWordDepsProvider {
    lateinit var deps: WakeWordDeps
    override fun wakeWordDeps(): WakeWordDeps = deps
}

private class FakeSource : AudioSource {
    var started = 0
    var closed = false
    override val silenced = false
    override fun start(): Boolean {
        started++
        return true
    }

    override fun read(buffer: ShortArray): Int {
        buffer.fill(0)
        return buffer.size
    }

    override fun close() {
        closed = true
    }
}

private class FakeDetector(private val hit: (Int) -> String? = { null }) : KeywordDetector {
    var closed = false
    private var calls = 0
    override fun accept(samples: FloatArray, sampleRate: Int): String? = hit(calls++)
    override fun close() {
        closed = true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = WakeWordTestApp::class, sdk = [35])
class WakeWordServiceTest {
    private val app: WakeWordTestApp = ApplicationProvider.getApplicationContext()
    private val scheduler = TestCoroutineScheduler()
    private val sources = mutableListOf<FakeSource>()
    private val detectors = mutableListOf<FakeDetector>()
    private val settings = InMemorySettingsRepository(AssistantSettings(wakeWordOn = true))
    private var gateOpen = true
    private val detections = mutableListOf<String>()
    private lateinit var arbiter: MicArbiter
    private var detectorHit: (Int) -> String? = { null }
    private var voiceCheck: VoiceCheckSupervisor? = null
    private val diagnostics = WakeWordDiagnostics()
    private val wakeLock = FakeWakeLock()

    @Before fun setUp() {
        val dir = Files.createTempDirectory("wakeword-test").toFile()
        installFakeModel(dir)
        arbiter = MicArbiter()
        install(settings, WakeWordModelStore(dir, OkHttpClient()))
    }

    private fun install(settings: InMemorySettingsRepository, store: WakeWordModelStore) {
        app.deps = WakeWordDeps(
            gate = settings.featureGate { gateOpen || it != AssistantFeature.WakeWord },
            settings = settings,
            arbiter = arbiter,
            modelStore = store,
            onDetected = { detections += it },
            audioSource = { FakeSource().also { sources += it } },
            detectorFactory = KeywordDetectorFactory { _, _, _, _ -> Result.success(FakeDetector(detectorHit).also { detectors += it }) },
            dispatcher = StandardTestDispatcher(scheduler),
            readDispatcher = StandardTestDispatcher(scheduler),
            chunkDelayMillis = 100,
            diagnostics = diagnostics,
            voiceCheck = voiceCheck,
            wakeLock = wakeLock,
        )
    }

    /** A model folder the store accepts as installed: the marker and every kept file with the recorded size. */
    private fun installFakeModel(dir: File) {
        val model = File(dir, "model").apply { mkdirs() }
        WakeWordModel.spec.keep.forEach { File(model, it).writeText("x") }
        File(dir, "installed.marker").writeText(WakeWordModel.spec.keep.sorted().joinToString("\n") { "$it=1" } + "\n")
    }

    private fun build(action: String? = null) =
        Robolectric.buildService(WakeWordService::class.java, Intent(app, WakeWordService::class.java).setAction(action))

    private fun text(n: Notification) = n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    @Test fun startsInTheForeground_withMicrophoneType_andTheListeningNotification() {
        val controller = build().create().startCommand(0, 1)
        val shadow = shadowOf(controller.get())
        val notification = shadow.lastForegroundNotification
        assertThat(notification).isNotNull()
        assertThat(text(notification)).contains("Hey Kattappa")
        assertThat(notification.flags and Notification.FLAG_ONGOING_EVENT).isNotEqualTo(0)
        assertThat(notification.actions).hasLength(1) // the "Turn off" button
        controller.destroy()
    }

    @Test fun theManifestDeclaresTheServiceAsMicrophoneOnly_andNotExported() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val service = manifest.substringAfter("<service").substringBefore("/>")
        assertThat(service).contains("android:name=\".wakeword.WakeWordService\"")
        assertThat(service).contains("android:foregroundServiceType=\"microphone\"")
        assertThat(service).contains("android:exported=\"false\"")
        assertThat(manifest).contains("android.permission.FOREGROUND_SERVICE_MICROPHONE")
    }

    @Test fun itStopsItselfAtOnce_ifTheGateIsOff() {
        gateOpen = false
        val controller = build().create().startCommand(0, 1)
        scheduler.advanceUntilIdle()
        assertThat(shadowOf(controller.get()).isStoppedBySelf).isTrue()
        assertThat(sources).isEmpty() // the microphone was never opened
    }

    @Test fun whileTheGateIsOn_itListens_andOnDestroyReleasesTheMicrophoneAndTheDetector() {
        val controller = build().create().startCommand(0, 1)
        scheduler.advanceTimeBy(500)
        scheduler.runCurrent()
        assertThat(sources).isNotEmpty()
        assertThat(sources.last().closed).isFalse()
        assertThat(WakeWordService.running).isTrue()
        controller.destroy()
        scheduler.runCurrent()
        assertThat(sources.all { it.closed }).isTrue()
        assertThat(detectors.all { it.closed }).isTrue()
        assertThat(WakeWordService.running).isFalse()
    }

    @Test fun theListenerIsAttachedToTheArbiter_soAConversationTakesTheMicrophone() {
        val controller = build().create().startCommand(0, 1)
        scheduler.advanceTimeBy(500)
        scheduler.runCurrent()
        val opened = sources.size
        runBlocking { arbiter.pause() }
        scheduler.advanceTimeBy(500)
        scheduler.runCurrent()
        assertThat(sources.last().closed).isTrue()
        arbiter.resume()
        scheduler.advanceTimeBy(1_500)
        scheduler.runCurrent()
        assertThat(sources.size).isGreaterThan(opened)
        controller.destroy()
    }

    @Test fun stopAction_turnsTheSwitchOff_andStopsTheService() {
        val controller = build(WakeWordService.ACTION_STOP).create().startCommand(0, 1)
        scheduler.advanceUntilIdle()
        assertThat(shadowOf(controller.get()).isStoppedBySelf).isTrue()
        assertThat(runBlocking { settings.settings.first().wakeWordOn }).isFalse()
    }

    @Test fun theChannelIsLowImportance() {
        val controller = build().create().startCommand(0, 1)
        val manager = app.getSystemService(NotificationManager::class.java)
        assertThat(manager.getNotificationChannel(WakeWordService.CHANNEL_ID).importance).isEqualTo(NotificationManager.IMPORTANCE_LOW)
        controller.destroy()
    }

    @Test fun anUnknownSensitivityName_fallsBackToMedium() {
        assertThat(sensitivityOf("High")).isEqualTo(com.kattappa.assistant.domain.feature.WakeWordSensitivity.High)
        assertThat(sensitivityOf("nonsense")).isEqualTo(com.kattappa.assistant.domain.feature.WakeWordSensitivity.Medium)
    }

    @Test fun whenTheGateClosesWhileRunning_itStopsItself_andReleasesTheMicrophone() {
        val controller = build().create().startCommand(0, 1)
        scheduler.advanceTimeBy(500)
        scheduler.runCurrent()
        assertThat(shadowOf(controller.get()).isStoppedBySelf).isFalse()
        gateOpen = false // for example the owner picked another digital assistant in Android's settings
        scheduler.advanceTimeBy(WakeWordService.GATE_RECHECK_MILLIS + 1_000)
        scheduler.runCurrent()
        assertThat(shadowOf(controller.get()).isStoppedBySelf).isTrue()
    }

    // ---- listening with the screen off: a wake lock, held only while the service runs

    @Test fun theWakeLock_isHeldOnceListeningBegins_andReleasedWhenTheServiceEnds() {
        assertThat(wakeLock.held).isFalse()
        val controller = build().create().startCommand(0, 1)
        scheduler.advanceTimeBy(500)
        scheduler.runCurrent()
        assertThat(wakeLock.held).isTrue()
        controller.destroy()
        assertThat(wakeLock.held).isFalse()
    }

    @Test fun theWakeLock_isRefreshedWhileRunning_soACrashedServiceCannotHoldItForever() {
        val controller = build().create().startCommand(0, 1)
        scheduler.advanceTimeBy(500)
        scheduler.runCurrent()
        val holds = wakeLock.holds
        scheduler.advanceTimeBy(WakeWordService.GATE_RECHECK_MILLIS * 3 + 1_000)
        scheduler.runCurrent()
        assertThat(wakeLock.holds).isGreaterThan(holds)
        assertThat(wakeLock.lastTimeoutMillis).isAtMost(WakeWordService.WAKE_LOCK_TIMEOUT_MILLIS)
        assertThat(WakeWordService.WAKE_LOCK_TIMEOUT_MILLIS).isGreaterThan(WakeWordService.GATE_RECHECK_MILLIS)
        controller.destroy()
    }

    @Test fun whenTheGateCloses_theServiceEnds_andTheWakeLockGoes() {
        val controller = build().create().startCommand(0, 1)
        scheduler.advanceTimeBy(500)
        scheduler.runCurrent()
        gateOpen = false
        scheduler.advanceTimeBy(WakeWordService.GATE_RECHECK_MILLIS + 1_000)
        scheduler.runCurrent()
        controller.destroy()
        assertThat(wakeLock.held).isFalse()
    }

    @Test fun aSwitchThatIsAlreadyOff_neverTakesTheWakeLock() {
        gateOpen = false
        val controller = build().create().startCommand(0, 1)
        scheduler.advanceTimeBy(500)
        scheduler.runCurrent()
        assertThat(wakeLock.holds).isEqualTo(0)
        controller.destroy()
    }

    // ---- "Only my voice" in the running service

    private class FixedEmbedder(val vector: FloatArray) : SpeakerEmbedder {
        override fun embed(audio: FloatArray, sampleRate: Int): FloatArray = vector
        override fun close() = Unit
    }

    private fun voiceCheckWith(embedding: FloatArray, switchOn: Boolean = true, enrolled: Boolean = true): VoiceCheckSupervisor {
        val store = EncryptedVoicePrintStore(java.io.File(Files.createTempDirectory("print").toFile(), "p"), AesGcmCipher { SecretKeySpec(ByteArray(32) { 5 }, "AES") })
        if (enrolled) store.save(VoicePrint(floatArrayOf(1f, 0f, 0f)))
        return VoiceCheckSupervisor(
            switchOn = MutableStateFlow(switchOn),
            strictness = MutableStateFlow(Strictness.Medium),
            modelInstalled = MutableStateFlow(true),
            prints = store,
            embedderFactory = { Result.success(FixedEmbedder(embedding)) },
            diagnostics = diagnostics,
        )
    }

    private fun reinstall() = install(settings, WakeWordModelStore(Files.createTempDirectory("wakeword-test").toFile().also(::installFakeModel), OkHttpClient()))

    @Test fun anotherVoice_isTurnedAway_andCounted() {
        detectorHit = { if (it == 12) "KATTAPPA" else null }
        voiceCheck = voiceCheckWith(floatArrayOf(0f, 1f, 0f))
        reinstall()
        val controller = build().create().startCommand(0, 1)
        scheduler.runCurrent()
        scheduler.advanceTimeBy(2_500)
        scheduler.runCurrent()
        assertThat(detections).isEmpty()
        assertThat(diagnostics.snapshot.value.voiceCheck).isEqualTo(VoiceCheckState.On)
        assertThat(diagnostics.snapshot.value.verifyErrors).isEqualTo(0)
        assertThat(diagnostics.snapshot.value.rejected).isEqualTo(1)
        controller.destroy()
    }

    @Test fun theOwnersVoice_isAccepted() {
        detectorHit = { if (it == 12) "KATTAPPA" else null }
        voiceCheck = voiceCheckWith(floatArrayOf(1f, 0f, 0f))
        reinstall()
        val controller = build().create().startCommand(0, 1)
        scheduler.runCurrent()
        scheduler.advanceTimeBy(2_500)
        scheduler.runCurrent()
        assertThat(detections).containsExactly("KATTAPPA")
        assertThat(diagnostics.snapshot.value.voiceCheck).isEqualTo(VoiceCheckState.On)
        assertThat(diagnostics.snapshot.value.verifyErrors).isEqualTo(0)
        controller.destroy()
    }

    @Test fun whenTheCheckIsOff_anyoneIsAccepted() {
        detectorHit = { if (it == 12) "KATTAPPA" else null }
        voiceCheck = voiceCheckWith(floatArrayOf(0f, 1f, 0f), switchOn = false) // a voice that would be rejected
        reinstall()
        val controller = build().create().startCommand(0, 1)
        scheduler.runCurrent()
        scheduler.advanceTimeBy(2_500)
        scheduler.runCurrent()
        assertThat(detections).containsExactly("KATTAPPA")
        assertThat(diagnostics.snapshot.value.voiceCheck).isEqualTo(VoiceCheckState.Off)
        controller.destroy()
    }

    @Test fun notEnrolled_anyoneIsAccepted_andItIsReported() {
        detectorHit = { if (it == 12) "KATTAPPA" else null }
        voiceCheck = voiceCheckWith(floatArrayOf(0f, 1f, 0f), enrolled = false)
        reinstall()
        val controller = build().create().startCommand(0, 1)
        scheduler.runCurrent()
        scheduler.advanceTimeBy(2_500)
        scheduler.runCurrent()
        assertThat(detections).containsExactly("KATTAPPA")
        assertThat(diagnostics.snapshot.value.voiceCheck).isInstanceOf(VoiceCheckState.OffBecause::class.java)
        controller.destroy()
    }

    @Test fun noVoiceCheckAtAll_behavesAsBefore() {
        detectorHit = { if (it == 12) "KATTAPPA" else null }
        voiceCheck = null
        reinstall()
        val controller = build().create().startCommand(0, 1)
        scheduler.runCurrent()
        scheduler.advanceTimeBy(2_500)
        scheduler.runCurrent()
        assertThat(detections).containsExactly("KATTAPPA")
        controller.destroy()
    }
}

private class FakeWakeLock : ListeningWakeLock {
    var held = false
        private set
    var holds = 0
        private set
    var lastTimeoutMillis = 0L
        private set

    override fun hold(timeoutMillis: Long) {
        held = true
        holds++
        lastTimeoutMillis = timeoutMillis
    }

    override fun release() {
        held = false
    }
}
