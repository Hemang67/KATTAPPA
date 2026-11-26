package com.kattappa.assistant.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.integration.system.PackageChecker
import com.kattappa.assistant.integration.system.SystemStatusReader
import com.kattappa.assistant.integration.system.availableMessagingApps
import com.kattappa.assistant.updater.UpdateConfig
import com.kattappa.assistant.updater.UpdateController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val statusReader: SystemStatusReader,
    private val packages: PackageChecker,
    private val updates: UpdateController,
    private val config: UpdateConfig,
) : ViewModel() {

    private val isDefaultHome = MutableStateFlow(statusReader.read().isDefaultHome)
    private val installed = MutableStateFlow(availableMessagingApps(packages::isInstalled))

    val state: StateFlow<SettingsUiState> =
        combine(settings.settings, isDefaultHome, installed, updates.state) { s, home, apps, update ->
            toUiState(s, home, apps, update)
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            toUiState(AssistantSettings(), isDefaultHome.value, installed.value, updates.state.value),
        )

    init {
        viewModelScope.launch { updates.loadLastChecked() }
    }

    /** System state can change while KATTAPPA is in the background; read it again. */
    fun onResume() {
        isDefaultHome.value = statusReader.read().isDefaultHome
        installed.value = availableMessagingApps(packages::isInstalled)
    }

    fun setLanguage(l: AppLanguage) {
        viewModelScope.launch { settings.setLanguage(l) }
    }

    fun setMessagingApp(a: MessagingApp) {
        viewModelScope.launch { settings.setMessagingApp(a) }
    }

    fun setAutoCheck(on: Boolean) {
        viewModelScope.launch { settings.setUpdateAutoCheck(on) }
    }

    fun checkForUpdates() {
        viewModelScope.launch { updates.checkNow() }
    }

    fun installUpdate() {
        viewModelScope.launch { updates.downloadAndInstall() }
    }

    private fun toUiState(
        s: AssistantSettings,
        home: Boolean,
        apps: List<MessagingApp>,
        update: com.kattappa.assistant.updater.UpdateUiState,
    ) = SettingsUiState(
        language = s.language,
        messagingApp = s.messagingApp,
        messagingOptions = MessagingApp.entries.filter { it in apps || it == s.messagingApp },
        installedMessagingApps = apps,
        isDefaultHome = home,
        versionName = config.currentVersionName,
        update = update,
        autoCheck = s.updateAutoCheck,
    )
}
