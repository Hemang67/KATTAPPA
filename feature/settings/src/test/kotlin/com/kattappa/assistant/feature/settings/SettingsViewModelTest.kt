package com.kattappa.assistant.feature.settings

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.DeveloperTools
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.testing.FakeSpeechToTextEngine
import com.kattappa.assistant.core.testing.FakeTextToSpeechEngine
import com.kattappa.assistant.core.testing.Spoken
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.availabilityText
import com.kattappa.assistant.domain.speech.VoiceOption
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.InMemorySettingsRepository
import com.kattappa.assistant.core.data.featureGate
import com.kattappa.assistant.integration.system.SystemStatus
import com.kattappa.assistant.updater.SemVer
import com.kattappa.assistant.updater.UpdateConfig
import com.kattappa.assistant.updater.UpdateController
import com.kattappa.assistant.updater.UpdateInfo
import com.kattappa.assistant.updater.UpdateUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private var settings = InMemorySettingsRepository()
    private var status = SystemStatus(isDefaultHome = true, microphoneGranted = true, notificationsGranted = true, canInstallPackages = true)
    private var installed = setOf("com.whatsapp")
    private val updates = FakeUpdates()
    private val config = UpdateConfig("", "https://api.github.com", "0.1.0", 100, null)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val stt = FakeSpeechToTextEngine()
    private val tts = FakeTextToSpeechEngine()
    private var developer = DeveloperTools(enabled = false)

    private fun viewModel() =
        SettingsViewModel(
            settings, { status }, { it in installed }, updates, config, stt, tts, developer,
            settings.featureGate { true }, { emptyList() }, { null }, { },
            object : com.kattappa.assistant.voice.wakeword.WakeWordModelControl {
                override val state = kotlinx.coroutines.flow.MutableStateFlow<com.kattappa.assistant.voice.wakeword.DownloadState>(com.kattappa.assistant.voice.wakeword.DownloadState.Idle)
                override fun isInstalled() = false
                override fun startDownload() = Unit
                override fun cancel() = Unit
                override fun delete() = Unit
            },
            { null },
            object : com.kattappa.assistant.voice.wakeword.PronunciationListener {
                override suspend fun hear(phrase: String) = com.kattappa.assistant.voice.wakeword.HearResult.NoModel
            },
            com.kattappa.assistant.voice.wakeword.WakeWordDiagnostics(),
            { },
            com.kattappa.assistant.voice.speaker.SpeakerModelStore(
                object : com.kattappa.assistant.voice.wakeword.WakeWordModelControl {
                    override val state = kotlinx.coroutines.flow.MutableStateFlow<com.kattappa.assistant.voice.wakeword.DownloadState>(com.kattappa.assistant.voice.wakeword.DownloadState.Idle)
                    override fun isInstalled() = false
                    override fun startDownload() = Unit
                    override fun cancel() = Unit
                    override fun delete() = Unit
                },
                { java.io.File("model") },
            ),
            object : com.kattappa.assistant.voice.speaker.VoicePrintStore {
                override val version = kotlinx.coroutines.flow.MutableStateFlow(0)
                override fun load() = null
                override fun save(p: com.kattappa.assistant.voice.speaker.VoicePrint) = Unit
                override fun delete() = Unit
                override fun exists() = false
            },
            object : com.kattappa.assistant.voice.speaker.VoiceEnroller {
                override suspend fun recordOne(phrase: String) = com.kattappa.assistant.voice.speaker.EnrolSample.NoMicrophone
            },
            object : com.kattappa.assistant.integration.wallpaper.WallpaperService {
                override suspend fun apply() = com.kattappa.assistant.integration.wallpaper.WallpaperResult.Done
                override suspend fun remove() = com.kattappa.assistant.integration.wallpaper.WallpaperResult.Done
            },
        )

    @Test fun initialState_reflectsRepositoryAndSystem() = runTest(dispatcher) {
        settings = InMemorySettingsRepository(AssistantSettings(language = AppLanguage.HINDI, messagingApp = MessagingApp.SMS))
        val s = viewModel().state.value
        assertThat(s.language).isEqualTo(AppLanguage.HINDI)
        assertThat(s.messagingApp).isEqualTo(MessagingApp.SMS)
        assertThat(s.isDefaultHome).isTrue()
        assertThat(s.versionName).isEqualTo("0.1.0")
        assertThat(s.autoCheck).isTrue()
        assertThat(s.messagingOptions).containsExactly(MessagingApp.WHATSAPP, MessagingApp.SMS).inOrder()
    }

    @Test fun setLanguage_persists() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setLanguage(AppLanguage.GUJARATI)
        advanceUntilIdle()
        assertThat(settings.current.language).isEqualTo(AppLanguage.GUJARATI)
        assertThat(vm.state.value.language).isEqualTo(AppLanguage.GUJARATI)
    }

    @Test fun setAutoCheck_persists() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setAutoCheck(false)
        advanceUntilIdle()
        assertThat(settings.current.updateAutoCheck).isFalse()
    }

    @Test fun resume_rereadsHomeRole() = runTest(dispatcher) {
        val vm = viewModel()
        status = status.copy(isDefaultHome = false)
        vm.onResume()
        assertThat(vm.state.value.isDefaultHome).isFalse()
    }

    @Test fun savedAppNoLongerInstalled_staysListedButMarked() = runTest(dispatcher) {
        settings = InMemorySettingsRepository(AssistantSettings(messagingApp = MessagingApp.TELEGRAM))
        val s = viewModel().state.value
        assertThat(s.messagingOptions).containsExactly(MessagingApp.WHATSAPP, MessagingApp.TELEGRAM, MessagingApp.SMS).inOrder()
        assertThat(s.installedMessagingApps).doesNotContain(MessagingApp.TELEGRAM)
    }

    @Test fun updateState_isForwarded_andActionsReachTheUpdater() = runTest(dispatcher) {
        val vm = viewModel()
        updates.mutable.value = UpdateUiState.NotConfigured
        assertThat(vm.state.value.update).isEqualTo(UpdateUiState.NotConfigured)
        vm.checkForUpdates()
        vm.installUpdate()
        advanceUntilIdle()
        assertThat(updates.checks).isEqualTo(1)
        assertThat(updates.installs).isEqualTo(1)
    }

    @Test fun contactsAccess_isReflected_andRereadOnResume() = runTest(dispatcher) {
        val vm = viewModel()
        assertThat(vm.state.value.contactsGranted).isFalse()
        status = status.copy(contactsGranted = true)
        vm.onResume()
        assertThat(vm.state.value.contactsGranted).isTrue()
    }

    @Test fun directCall_cannotBeTurnedOn_withoutCallPermission() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setDirectCall(true)
        advanceUntilIdle()
        assertThat(settings.current.directCall).isFalse()
        assertThat(vm.state.value.directCall).isFalse()
    }

    @Test fun directCall_canBeTurnedOn_onceCallPermissionIsGranted() = runTest(dispatcher) {
        status = status.copy(callPhoneGranted = true)
        val vm = viewModel()
        vm.setDirectCall(true)
        advanceUntilIdle()
        assertThat(settings.current.directCall).isTrue()
        assertThat(vm.state.value.directCall).isTrue()
    }

    @Test fun directCall_canAlwaysBeTurnedOff() = runTest(dispatcher) {
        settings = InMemorySettingsRepository(AssistantSettings(directCall = true))
        val vm = viewModel()
        vm.setDirectCall(false)
        advanceUntilIdle()
        assertThat(settings.current.directCall).isFalse()
    }

    @Test fun callPermissionGranted_turnsDirectCallOn() = runTest(dispatcher) {
        val vm = viewModel()
        status = status.copy(callPhoneGranted = true)
        vm.onCallPermissionResult(granted = true)
        advanceUntilIdle()
        assertThat(settings.current.directCall).isTrue()
        assertThat(vm.state.value.callPhoneGranted).isTrue()
    }

    @Test fun callPermissionDenied_leavesDirectCallOff() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onCallPermissionResult(granted = false)
        advanceUntilIdle()
        assertThat(settings.current.directCall).isFalse()
    }

    @Test fun updateStatusText_everyState() {
        val t: (Long) -> String = { "T$it" }
        val info = UpdateInfo(SemVer(0, 2, 0), "a", "b", "n", 1)
        assertThat(updateStatusText(UpdateUiState.NotConfigured, t)).isEqualTo("Update source not configured")
        assertThat(updateStatusText(UpdateUiState.Idle(null), t)).isEqualTo("Not checked yet")
        assertThat(updateStatusText(UpdateUiState.Idle(5), t)).isEqualTo("Last checked T5")
        assertThat(updateStatusText(UpdateUiState.Checking, t)).isEqualTo("Checking GitHub…")
        assertThat(updateStatusText(UpdateUiState.UpToDate(7), t)).isEqualTo("Up to date · checked T7")
        assertThat(updateStatusText(UpdateUiState.Available(info), t)).isEqualTo("Version 0.2.0 is available")
        assertThat(updateStatusText(UpdateUiState.Downloading(0.42f), t)).isEqualTo("Downloading… 42%")
        assertThat(updateStatusText(UpdateUiState.Verifying, t)).isEqualTo("Verifying download…")
        assertThat(updateStatusText(UpdateUiState.Installing, t)).isEqualTo("Installing… confirm if Android asks")
        assertThat(updateStatusText(UpdateUiState.NeedsInstallPermission, t)).isEqualTo("Allow KATTAPPA to install updates")
        assertThat(updateStatusText(UpdateUiState.Failed("No connection to GitHub."), t)).isEqualTo("No connection to GitHub.")
    }


    private class FakeUpdates : UpdateController {
        val mutable = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle(null))
        override val state: StateFlow<UpdateUiState> = mutable
        var checks = 0
        var installs = 0
        override suspend fun loadLastChecked() {}
        override suspend fun checkNow() { checks++ }
        override suspend fun downloadAndInstall() { installs++ }
    }

    private fun voice(id: String, l: com.kattappa.assistant.core.common.AppLanguage, n: Int) =
        VoiceOption(id, "Voice $n", l, offline = true)

    @Test fun voices_listedForSelectedLanguage_andSelectionPersists() = runTest(dispatcher) {
        settings = InMemorySettingsRepository(AssistantSettings(language = AppLanguage.HINDI))
        tts.voices = mapOf(AppLanguage.HINDI to listOf(voice("h1", AppLanguage.HINDI, 1), voice("h2", AppLanguage.HINDI, 2)))
        val vm = viewModel()
        assertThat(vm.state.value.voiceOptions.map { it.id }).containsExactly("h1", "h2").inOrder()
        vm.selectVoice("h2")
        assertThat(settings.current.voiceIds[AppLanguage.HINDI]).isEqualTo("h2")
        assertThat(vm.state.value.selectedVoiceId).isEqualTo("h2")
    }

    @Test fun voices_followTheLanguage() = runTest(dispatcher) {
        tts.voices = mapOf(AppLanguage.GUJARATI to listOf(voice("g1", AppLanguage.GUJARATI, 1)))
        val vm = viewModel()
        assertThat(vm.state.value.voiceOptions).isEmpty()
        vm.setLanguage(AppLanguage.GUJARATI)
        assertThat(vm.state.value.voiceOptions.map { it.id }).containsExactly("g1")
    }

    @Test fun depth_persists() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setDepth(0.85f)
        assertThat(settings.current.voiceDepth).isEqualTo(0.85f)
        assertThat(vm.state.value.voiceDepth).isEqualTo(0.85f)
    }

    @Test fun preview_speaksSampleWithChosenVoiceAndDepth() = runTest(dispatcher) {
        settings = InMemorySettingsRepository(
            AssistantSettings(language = AppLanguage.GUJARATI, voiceIds = mapOf(AppLanguage.GUJARATI to "g1"), voiceDepth = 0.8f),
        )
        val vm = viewModel()
        vm.previewVoice()
        assertThat(tts.spoken).containsExactly(Spoken(Phrases.sample(AppLanguage.GUJARATI), AppLanguage.GUJARATI, "g1", 0.8f))
    }

    @Test fun speechStatus_readForAllThreeLanguages() = runTest(dispatcher) {
        stt.availabilityOf = {
            when (it) {
                AppLanguage.ENGLISH -> SpeechAvailability.InstalledOffline
                AppLanguage.HINDI -> SpeechAvailability.DownloadableOffline
                AppLanguage.GUJARATI -> SpeechAvailability.OnlineOnly
            }
        }
        val vm = viewModel()
        vm.onResume()
        assertThat(vm.state.value.speech).containsExactly(
            LanguageSpeech(AppLanguage.ENGLISH, SpeechAvailability.InstalledOffline, onlineConsent = false),
            LanguageSpeech(AppLanguage.HINDI, SpeechAvailability.DownloadableOffline, onlineConsent = false),
            LanguageSpeech(AppLanguage.GUJARATI, SpeechAvailability.OnlineOnly, onlineConsent = false),
        ).inOrder()
    }

    @Test fun onlineConsent_toggles() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setOnlineConsent(AppLanguage.GUJARATI, allowed = true)
        assertThat(vm.state.value.speech.single { it.language == AppLanguage.GUJARATI }.onlineConsent).isTrue()
        vm.setOnlineConsent(AppLanguage.GUJARATI, allowed = false)
        assertThat(settings.current.onlineSpeechConsent).isEmpty()
    }

    @Test fun downloadSpeech_requestsThePack() = runTest(dispatcher) {
        val vm = viewModel()
        vm.downloadSpeech(AppLanguage.HINDI)
        assertThat(stt.downloads).containsExactly(AppLanguage.HINDI)
    }

    @Test fun availabilityText_everyValue() {
        assertThat(availabilityText(SpeechAvailability.InstalledOffline)).isEqualTo("Works offline")
        assertThat(availabilityText(SpeechAvailability.DownloadableOffline)).isEqualTo("Offline pack available to download")
        assertThat(availabilityText(SpeechAvailability.Downloading)).isEqualTo("Downloading offline pack…")
        assertThat(availabilityText(SpeechAvailability.OnlineOnly)).isEqualTo("Needs Google's online recognition")
        assertThat(availabilityText(SpeechAvailability.NotSupported)).isEqualTo("Not supported on this phone")
        assertThat(availabilityText(SpeechAvailability.Unknown)).isEqualTo("Checked when you speak")
    }

    @Test fun developerPanel_onlyWhenEnabled() = runTest(dispatcher) {
        assertThat(viewModel().state.value.developerTools).isFalse()
        developer = DeveloperTools(enabled = true)
        assertThat(viewModel().state.value.developerTools).isTrue()
    }
}
