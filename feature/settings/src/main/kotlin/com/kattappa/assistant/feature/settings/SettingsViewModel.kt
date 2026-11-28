package com.kattappa.assistant.feature.settings

import androidx.lifecycle.ViewModel
import android.Manifest
import androidx.lifecycle.viewModelScope
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.DeveloperTools
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.core.common.WeatherPlace
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.BriefingSource
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.domain.feature.FeatureResync
import com.kattappa.assistant.domain.feature.FeatureState
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.TextToSpeechEngine
import com.kattappa.assistant.domain.speech.VoiceOption
import com.kattappa.assistant.integration.system.PackageChecker
import com.kattappa.assistant.integration.system.SystemStatus
import com.kattappa.assistant.integration.system.SystemStatusReader
import com.kattappa.assistant.integration.system.availableMessagingApps
import com.kattappa.assistant.integration.weather.DeviceLocation
import com.kattappa.assistant.integration.weather.PlaceSearch
import com.kattappa.assistant.updater.UpdateConfig
import com.kattappa.assistant.updater.UpdateController
import com.kattappa.assistant.updater.UpdateUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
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
    private val gate: FeatureGate,
    private val places: PlaceSearch,
    private val location: DeviceLocation,
    private val resync: FeatureResync,
) : ViewModel() {

    private val system = MutableStateFlow(statusReader.read())
    private val installed = MutableStateFlow(availableMessagingApps(packages::isInstalled))
    private val voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    private val availability = MutableStateFlow<Map<AppLanguage, SpeechAvailability>>(emptyMap())

    private val speechParts = combine(voices, availability) { v, a -> v to a }

    // ---- the opt-in assistant features

    /** Bumped whenever the phone's real state may have changed, so the rows are read again. */
    private val refresh = MutableStateFlow(0)
    private val placeUi = MutableStateFlow(PlaceSearchState())
    private var pendingFeature: AssistantFeature? = null
    private var pendingLocation = false
    private val featureEventChannel = Channel<FeatureSetupEvent>(Channel.BUFFERED)
    val featureEvents: Flow<FeatureSetupEvent> = featureEventChannel.receiveAsFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val featureRows: Flow<List<FeatureRow>> =
        combine(settings.settings, system, refresh) { s, _, _ -> s }.mapLatest { s -> rows(s) }

    private val featureParts = combine(featureRows, placeUi) { rows, place -> rows to place }

    val state: StateFlow<SettingsUiState> =
        combine(settings.settings, system, installed, updates.state, combine(speechParts, featureParts) { sp, fp -> sp to fp }) { s, sys, apps, update, (sp, fp) ->
            toUiState(s, sys, apps, update, sp.first, sp.second, fp.first, fp.second)
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            toUiState(AssistantSettings(), system.value, installed.value, updates.state.value, emptyList(), emptyMap(), emptyList(), PlaceSearchState()),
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
        refresh.value++
        settlePendingFeature()
        viewModelScope.launch { resync.resync(visible = true) }
        installed.value = availableMessagingApps(packages::isInstalled)
        refreshSpeech()
    }

    fun setLanguage(l: AppLanguage) {
        viewModelScope.launch { settings.setLanguage(l) }
    }

    fun setMessagingApp(a: MessagingApp) {
        viewModelScope.launch { settings.setMessagingApp(a) }
    }

    // ======================================================================== assistant features

    private suspend fun rows(s: AssistantSettings): List<FeatureRow> {
        val states = gate.states()
        return AssistantFeature.entries.map { f -> FeatureRow(f, states.getValue(f), detailOf(f, s, states.getValue(f))) }
    }

    private fun detailOf(f: AssistantFeature, s: AssistantSettings, st: FeatureState): String? {
        val missing = st.switchOn && !st.requirementMet
        return when (f) {
            AssistantFeature.Weather -> s.weatherPlace?.name ?: if (st.switchOn) "Choose a place" else null
            AssistantFeature.Calendar -> if (missing) "Permission needed" else null
            AssistantFeature.Briefing -> when {
                missing -> "Permission needed"
                st.switchOn -> briefingTimeText(s.briefingMinutes) + if (s.briefingSources.isEmpty()) " · date only" else ""
                else -> null
            }
            AssistantFeature.Notifications -> if (missing) "Notification access needed" else null
            AssistantFeature.PowerButton -> if (missing) "Set KATTAPPA as your digital assistant" else null
            AssistantFeature.WakeWord -> if (missing) "Setup needed" else null
        }
    }

    private fun briefingTimeText(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)

    /**
     * Off is always immediate. On is only stored once what the feature needs is really there: if it is missing
     * the owner is taken to the right place first, and the feature stays off until they come back with it granted.
     */
    fun onFeatureToggle(feature: AssistantFeature, on: Boolean) {
        viewModelScope.launch {
            if (!on) {
                if (pendingFeature == feature) pendingFeature = null
                if (feature == AssistantFeature.Weather) placeUi.value = PlaceSearchState()
                settings.setFeatureOn(feature.name, false)
                return@launch
            }
            if (gate.state(feature).requirementMet) {
                settings.setFeatureOn(feature.name, true)
                return@launch
            }
            pendingFeature = feature
            when (feature) {
                AssistantFeature.Weather -> placeUi.value = PlaceSearchState(choosing = true)
                AssistantFeature.Calendar -> featureEventChannel.send(FeatureSetupEvent.RequestPermission(Manifest.permission.READ_CALENDAR))
                AssistantFeature.Briefing -> featureEventChannel.send(FeatureSetupEvent.RequestPermission(Manifest.permission.POST_NOTIFICATIONS))
                AssistantFeature.Notifications -> featureEventChannel.send(FeatureSetupEvent.OpenNotificationAccess)
                AssistantFeature.PowerButton -> featureEventChannel.send(FeatureSetupEvent.OpenDefaultAssistant)
                // The guided wake-word setup is the next task; until then it cannot be turned on.
                AssistantFeature.WakeWord -> pendingFeature = null
            }
        }
    }

    /** The owner answered a permission dialog we asked for. */
    fun onFeaturePermissionResult(granted: Boolean) {
        system.value = statusReader.read()
        refresh.value++
        if (pendingLocation) {
            pendingLocation = false
            if (granted) viewModelScope.launch { useLocationFix() }
            return
        }
        settlePendingFeature()
    }

    /** Coming back from a permission or a system screen: turn the feature on only if it really got what it needed. */
    private fun settlePendingFeature() {
        val feature = pendingFeature ?: return
        if (feature == AssistantFeature.Weather || pendingLocation) return // the place chooser finishes this one
        pendingFeature = null
        viewModelScope.launch {
            if (gate.state(feature).requirementMet) settings.setFeatureOn(feature.name, true)
        }
    }

    // ---- weather place

    fun changePlace() {
        placeUi.value = PlaceSearchState(choosing = true)
    }

    fun cancelPlaceChooser() {
        placeUi.value = PlaceSearchState()
        if (pendingFeature == AssistantFeature.Weather) pendingFeature = null
    }

    fun searchCity(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            placeUi.update { it.copy(searching = true, noMatches = false, locationFailed = false) }
            val found = places.search(query)
            placeUi.update { it.copy(results = found, searching = false, noMatches = found.isEmpty()) }
        }
    }

    fun choosePlace(place: WeatherPlace) {
        viewModelScope.launch {
            settings.setWeatherPlace(place)
            if (pendingFeature == AssistantFeature.Weather) {
                pendingFeature = null
                settings.setFeatureOn(AssistantFeature.Weather.name, true)
            }
            placeUi.value = PlaceSearchState()
            refresh.value++
        }
    }

    fun useMyLocation() {
        pendingLocation = true
        viewModelScope.launch { featureEventChannel.send(FeatureSetupEvent.RequestPermission(Manifest.permission.ACCESS_COARSE_LOCATION)) }
    }

    private suspend fun useLocationFix() {
        val fix = location.coarse()
        if (fix == null) {
            placeUi.update { it.copy(locationFailed = true) }
        } else {
            choosePlace(WeatherPlace("My location", fix.first, fix.second))
        }
    }

    // ---- briefing options

    fun setBriefingTime(minutes: Int) {
        viewModelScope.launch { settings.setBriefingMinutes(minutes) }
    }

    fun toggleBriefingSource(source: BriefingSource) {
        viewModelScope.launch {
            val current = settings.settings.first().briefingSources
            settings.setBriefingSources(if (source.name in current) current - source.name else current + source.name)
        }
    }

    fun setBriefingSpeak(on: Boolean) {
        viewModelScope.launch { settings.setBriefingSpeak(on) }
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
        featureRows: List<FeatureRow>,
        placeSearch: PlaceSearchState,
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
        features = featureRows,
        placeSearch = placeSearch,
        weatherPlace = s.weatherPlace,
        briefingMinutes = s.briefingMinutes,
        briefingSources = s.briefingSources.mapNotNull { name -> BriefingSource.entries.firstOrNull { it.name == name } }.toSet(),
        briefingSpeak = s.briefingSpeak,
    )
}
