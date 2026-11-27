package com.kattappa.assistant.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.DeveloperTools
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.TextToSpeechEngine
import com.kattappa.assistant.domain.speech.VoiceOption
import com.kattappa.assistant.integration.system.PackageChecker
import com.kattappa.assistant.integration.system.SystemStatus
import com.kattappa.assistant.integration.system.SystemStatusReader
import com.kattappa.assistant.integration.system.availableMessagingApps
import com.kattappa.assistant.updater.UpdateConfig
import com.kattappa.assistant.updater.UpdateController
import com.kattappa.assistant.updater.UpdateUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    private val stt: SpeechToTextEngine,
    private val tts: TextToSpeechEngine,
    private val developerTools: DeveloperTools,
) : ViewModel() {

    private val system = MutableStateFlow(statusReader.read())
    private val installed = MutableStateFlow(availableMessagingApps(packages::isInstalled))
    private val voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    private val availability = MutableStateFlow<Map<AppLanguage, SpeechAvailability>>(emptyMap())

    private val speechParts = combine(voices, availability) { v, a -> v to a }

    val state: StateFlow<SettingsUiState> =
        combine(settings.settings, system, installed, updates.state, speechParts) { s, home, apps, update, (v, a) ->
            toUiState(s, home, apps, update, v, a)
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            toUiState(AssistantSettings(), system.value, installed.value, updates.state.value, emptyList(), emptyMap()),
        )

    init {
        viewModelScope.launch { updates.loadLastChecked() }
        // The voice list always belongs to the current language.
        viewModelScope.launch {
            settings.settings.map { it.language }.distinctUntilChanged().collect { voices.value = tts.voices(it) }
        }
        refreshSpeech()
    }

    /** System state can change while KATTAPPA is in the background; read it again. */
    fun onResume() {
        system.value = statusReader.read()
        installed.value = availableMessagingApps(packages::isInstalled)
        refreshSpeech()
    }

    fun setLanguage(l: AppLanguage) {
        viewModelScope.launch { settings.setLanguage(l) }
    }

    fun setMessagingApp(a: MessagingApp) {
        viewModelScope.launch { settings.setMessagingApp(a) }
    }

    /** Turning it on needs the calling permission (the screen asks for it first); turning it off is always allowed. */
    fun setDirectCall(on: Boolean) {
        viewModelScope.launch {
            if (on && !statusReader.read().callPhoneGranted) return@launch
            settings.setDirectCall(on)
        }
    }

    /** After the calling-permission dialog: granting it is the owner asking for direct calls. */
    fun onCallPermissionResult(granted: Boolean) {
        system.value = statusReader.read()
        if (granted) setDirectCall(true)
    }

    /** After the contacts dialog. */
    fun onContactsPermissionResult() {
        system.value = statusReader.read()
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

    fun selectVoice(id: String) {
        viewModelScope.launch { settings.setVoice(settings.settings.first().language, id) }
    }

    fun setDepth(depth: Float) {
        viewModelScope.launch { settings.setVoiceDepth(depth) }
    }

    /** Speaks the sample sentence with the chosen voice and depth, so the owner can pick by ear. */
    fun previewVoice() {
        viewModelScope.launch {
            val s = settings.settings.first()
            tts.stop()
            tts.speak(Phrases.sample(s.language), s.language, s.voiceIds[s.language], s.voiceDepth)
        }
    }

    fun downloadSpeech(l: AppLanguage) {
        stt.requestOfflineDownload(l)
        refreshSpeech()
    }

    fun setOnlineConsent(l: AppLanguage, allowed: Boolean) {
        viewModelScope.launch { settings.setOnlineSpeechConsent(l, allowed) }
    }

    fun refreshSpeech() {
        viewModelScope.launch {
            availability.value = AppLanguage.entries.associateWith { stt.availability(it) }
        }
    }

    private fun toUiState(
        s: AssistantSettings,
        sys: SystemStatus,
        apps: List<MessagingApp>,
        update: UpdateUiState,
        voiceOptions: List<VoiceOption>,
        speech: Map<AppLanguage, SpeechAvailability>,
    ) = SettingsUiState(
        language = s.language,
        messagingApp = s.messagingApp,
        messagingOptions = MessagingApp.entries.filter { it in apps || it == s.messagingApp },
        installedMessagingApps = apps,
        isDefaultHome = sys.isDefaultHome,
        versionName = config.currentVersionName,
        update = update,
        autoCheck = s.updateAutoCheck,
        voiceOptions = voiceOptions,
        selectedVoiceId = s.voiceIds[s.language],
        voiceDepth = s.voiceDepth,
        speech = if (speech.isEmpty()) {
            emptyList()
        } else {
            AppLanguage.entries.map { LanguageSpeech(it, speech[it] ?: SpeechAvailability.Unknown, it in s.onlineSpeechConsent) }
        },
        developerTools = developerTools.enabled,
        contactsGranted = sys.contactsGranted,
        callPhoneGranted = sys.callPhoneGranted,
        directCall = s.directCall,
    )
}
