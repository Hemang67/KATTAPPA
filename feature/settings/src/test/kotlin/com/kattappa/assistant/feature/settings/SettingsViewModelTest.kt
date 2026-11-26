package com.kattappa.assistant.feature.settings

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.SettingsRepository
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
    private val settings = FakeSettings()
    private var status = SystemStatus(isDefaultHome = true, microphoneGranted = true, notificationsGranted = true, canInstallPackages = true)
    private var installed = setOf("com.whatsapp")
    private val updates = FakeUpdates()
    private val config = UpdateConfig("", "https://api.github.com", "0.1.0", 100, null)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = SettingsViewModel(settings, { status }, { it in installed }, updates, config)

    @Test fun initialState_reflectsRepositoryAndSystem() = runTest(dispatcher) {
        settings.flow.value = AssistantSettings(language = AppLanguage.HINDI, messagingApp = MessagingApp.SMS)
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
        assertThat(settings.flow.first().language).isEqualTo(AppLanguage.GUJARATI)
        assertThat(vm.state.value.language).isEqualTo(AppLanguage.GUJARATI)
    }

    @Test fun setAutoCheck_persists() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setAutoCheck(false)
        advanceUntilIdle()
        assertThat(settings.flow.value.updateAutoCheck).isFalse()
    }

    @Test fun resume_rereadsHomeRole() = runTest(dispatcher) {
        val vm = viewModel()
        status = status.copy(isDefaultHome = false)
        vm.onResume()
        assertThat(vm.state.value.isDefaultHome).isFalse()
    }

    @Test fun savedAppNoLongerInstalled_staysListedButMarked() = runTest(dispatcher) {
        settings.flow.value = AssistantSettings(messagingApp = MessagingApp.TELEGRAM)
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

    private class FakeSettings : SettingsRepository {
        val flow = MutableStateFlow(AssistantSettings())
        override val settings: Flow<AssistantSettings> = flow
        override suspend fun setLanguage(language: AppLanguage) { flow.value = flow.value.copy(language = language) }
        override suspend fun setMessagingApp(app: MessagingApp) { flow.value = flow.value.copy(messagingApp = app) }
        override suspend fun setOnboardingCompleted(done: Boolean) { flow.value = flow.value.copy(onboardingCompleted = done) }
        override suspend fun setUpdateAutoCheck(on: Boolean) { flow.value = flow.value.copy(updateAutoCheck = on) }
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
}
