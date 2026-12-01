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
import com.kattappa.assistant.core.designsystem.theme.LockWallpaperRenderer
import com.kattappa.assistant.integration.wallpaper.WallpaperResult
import com.kattappa.assistant.integration.wallpaper.WallpaperService
import com.kattappa.assistant.integration.system.SystemStatus
import com.kattappa.assistant.integration.system.SystemStatusReader
import com.kattappa.assistant.integration.system.availableMessagingApps
import com.kattappa.assistant.integration.weather.DeviceLocation
import com.kattappa.assistant.integration.weather.PlaceSearch
import com.kattappa.assistant.updater.UpdateConfig
import com.kattappa.assistant.updater.UpdateController
import com.kattappa.assistant.voice.speaker.EnrolSample
import com.kattappa.assistant.voice.speaker.Enrolment
import com.kattappa.assistant.voice.speaker.OnlyMyVoiceMissing
import com.kattappa.assistant.voice.speaker.SpeakerModelStore
import com.kattappa.assistant.voice.speaker.Strictness
import com.kattappa.assistant.voice.speaker.VoiceEnroller
import com.kattappa.assistant.voice.speaker.VoicePrintStore
import com.kattappa.assistant.voice.speaker.onlyMyVoiceEnabled
import com.kattappa.assistant.voice.speaker.onlyMyVoiceMissing
import com.kattappa.assistant.voice.wakeword.DownloadState
import com.kattappa.assistant.voice.wakeword.HearResult
import com.kattappa.assistant.voice.wakeword.PhraseChecker
import com.kattappa.assistant.voice.wakeword.VoiceCheckState
import com.kattappa.assistant.voice.wakeword.PronunciationListener
import com.kattappa.assistant.voice.wakeword.WakeWordDiagnostics
import com.kattappa.assistant.voice.wakeword.WakeWordTrigger
import com.kattappa.assistant.voice.wakeword.WakeWordModelControl
import com.kattappa.assistant.voice.wakeword.WakeWordSnapshot
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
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
import kotlinx.coroutines.Job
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
    private val modelControl: WakeWordModelControl,
    private val phraseChecker: PhraseChecker,
    private val trainer: PronunciationListener,
    private val diagnostics: WakeWordDiagnostics,
    private val trigger: WakeWordTrigger,
    private val speakerModel: SpeakerModelStore,
    private val prints: VoicePrintStore,
    private val enroller: VoiceEnroller,
    private val wallpaper: WallpaperService,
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

    private val wakeMessage = MutableStateFlow<String?>(null)
    private val wakeStep = MutableStateFlow<WakeWordStep?>(null)
    private val teach = MutableStateFlow<TeachState?>(null)
    private var teachJob: Job? = null
    private val wallpaperUi = MutableStateFlow<Pair<String?, Boolean>>(null to false)
    private val enrolUi = MutableStateFlow<EnrolState?>(null)
    private var enrolJob: Job? = null
    private var voiceWalk = false
    private val voiceParts = combine(speakerModel.state, enrolUi, prints.version) { model, enrol, _ -> Triple(model, enrol, prints.exists()) }
    private val wakeBase = combine(modelControl.state, wakeMessage, wakeStep, teach, diagnostics.snapshot) { model, message, step, teaching, diag ->
        WakeUi(model, message, step, teaching, diag)
    }
    private val wakeParts = combine(wakeBase, voiceParts, wallpaperUi) { base, voice, paper ->
        base.copy(speakerModel = voice.first, enrol = voice.second, enrolled = voice.third, wallpaperStatus = paper.first, wallpaperBusy = paper.second)
    }

    private val featureParts = combine(featureRows, placeUi, wakeParts) { rows, place, wake -> Triple(rows, place, wake) }

    val state: StateFlow<SettingsUiState> =
        combine(settings.settings, system, installed, updates.state, combine(speechParts, featureParts) { sp, fp -> sp to fp }) { s, sys, apps, update, (sp, fp) ->
            toUiState(s, sys, apps, update, sp.first, sp.second, fp.first, fp.second, fp.third)
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            toUiState(AssistantSettings(), system.value, installed.value, updates.state.value, emptyList(), emptyMap(), emptyList(), PlaceSearchState(), WakeUi()),
        )

    init {
        viewModelScope.launch { updates.loadLastChecked() }
        // The voice list always belongs to the current language.
        viewModelScope.launch {
            settings.settings.map { it.language }.distinctUntilChanged().collect { voices.value = tts.voices(it) }
        }
        refreshSpeech()
        // The voice model's download: finishing carries the walk on to enrolment; a failure or a cancel ends it.
        viewModelScope.launch {
            speakerModel.state.collect { st ->
                if (!voiceWalk || enrolJob?.isActive == true) return@collect
                when (st) {
                    DownloadState.Installed -> advanceVoice()
                    is DownloadState.Failed, DownloadState.Idle -> voiceWalk = false
                    else -> Unit
                }
            }
        }
        // The wake word's model step: a finished download carries the setup on; a failure or a cancel ends it.
        viewModelScope.launch {
            modelControl.state.collect { st ->
                if (pendingFeature != AssistantFeature.WakeWord || wakeStep.value != WakeWordStep.Model) return@collect
                when (st) {
                    DownloadState.Installed -> advanceWakeWord()
                    is DownloadState.Failed, DownloadState.Idle -> endWakeWordSetup()
                    else -> Unit
                }
            }
        }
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

    fun setLockTheme(theme: com.kattappa.assistant.core.common.LockTheme) {
        viewModelScope.launch { settings.setLockTheme(theme) }
    }

    fun setHomeTheme(theme: com.kattappa.assistant.core.common.HomeTheme) {
        viewModelScope.launch { settings.setHomeTheme(theme) }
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
            AssistantFeature.PhoneLock -> if (missing) "Switch KATTAPPA on in Android's Accessibility screen" else null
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
                if (feature == AssistantFeature.WakeWord) {
                    if (wakeStep.value == WakeWordStep.Model) modelControl.cancel()
                    wakeStep.value = null
                }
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
                AssistantFeature.WakeWord -> advanceWakeWord()
                AssistantFeature.PhoneLock -> featureEventChannel.send(FeatureSetupEvent.OpenAccessibilitySettings)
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
        if (pendingFeature == AssistantFeature.WakeWord) {
            // A refusal ends the walk; the switch stays off and nothing else is asked.
            if (granted) viewModelScope.launch { advanceWakeWord() } else endWakeWordSetup()
            return
        }
        settlePendingFeature()
    }

    /** Coming back from a permission or a system screen: turn the feature on only if it really got what it needed. */
    private fun settlePendingFeature() {
        val feature = pendingFeature ?: return
        if (feature == AssistantFeature.Weather || pendingLocation) return // the place chooser finishes this one
        if (feature == AssistantFeature.WakeWord) {
            // Only the assistant screen is left by navigating away; permissions and the download report back themselves.
            if (wakeStep.value == WakeWordStep.AssistantRole) {
                viewModelScope.launch { if (statusReader.read().assistantRoleHeld) advanceWakeWord() else endWakeWordSetup() }
            }
            return
        }
        pendingFeature = null
        viewModelScope.launch {
            if (gate.state(feature).requirementMet) settings.setFeatureOn(feature.name, true)
        }
    }

    // ---- the lock-screen wallpaper: only ever on a button press

    fun applyWallpaper() = runWallpaper(set = true)

    fun removeWallpaper() = runWallpaper(set = false)

    private fun runWallpaper(set: Boolean) {
        if (wallpaperUi.value.second) return
        viewModelScope.launch {
            wallpaperUi.value = null to true
            val theme = settings.settings.first().lockTheme
            val result = if (set) wallpaper.apply { w, h -> LockWallpaperRenderer.render(theme, w, h) } else wallpaper.remove()
            val message = when (result) {
                WallpaperResult.Done ->
                    if (set) "A still picture of ${theme.label} is now on your lock screen." else "The lock screen is back to the phone's default picture."
                is WallpaperResult.Failed -> result.reason
            }
            wallpaperUi.value = message to false
        }
    }

    fun dismissWallpaperStatus() {
        if (!wallpaperUi.value.second) wallpaperUi.value = null to false
    }

    // ---- "Only my voice"

    private fun wakeWordEnabledIn(rows: List<FeatureRow>) = rows.firstOrNull { it.feature == AssistantFeature.WakeWord }?.state?.enabled == true

    /** The running service could not load the voice model, so it is accepting anyone: the switch must not read "on". */
    private fun voiceUnusable(wake: WakeUi) = wake.diagnostics.voiceCheck is VoiceCheckState.Unusable

    private fun voiceEnabled(s: AssistantSettings, rows: List<FeatureRow>, wake: WakeUi) =
        onlyMyVoiceEnabled(s.onlyMyVoiceOn, wakeWordEnabledIn(rows), wake.speakerModel is DownloadState.Installed, wake.enrolled)

    /**
     * Off is always immediate. On needs the wake word first, then walks: the voice model (download), then five
     * recordings of the first phrase; the preference is stored only when that is done.
     */
    fun setOnlyMyVoice(on: Boolean) {
        viewModelScope.launch {
            wakeMessage.value = null
            if (!on) {
                if (voiceWalk) speakerModel.cancel()
                voiceWalk = false
                enrolJob?.cancel()
                enrolUi.value = null
                settings.setOnlyMyVoiceOn(false)
                return@launch
            }
            if (!gate.state(AssistantFeature.WakeWord).enabled) {
                wakeMessage.value = "Turn on the wake word first, then Only my voice."
                return@launch
            }
            voiceWalk = true
            advanceVoice()
        }
    }

    private suspend fun advanceVoice() {
        if (!speakerModel.isInstalled()) {
            speakerModel.startDownload()
            return
        }
        if (!prints.exists()) {
            startEnrolment()
            return
        }
        voiceWalk = false
        if (!gate.state(AssistantFeature.WakeWord).enabled) {
            wakeMessage.value = "The wake word was turned off, so Only my voice stays off. Turn the wake word back on first."
            return
        }
        settings.setOnlyMyVoiceOn(true)
    }

    /** Five recordings of the first wake phrase. Also the "Re-enrol" button: it needs the model but not the walk. */
    fun startEnrolment() {
        if (enrolJob?.isActive == true) return
        enrolJob = viewModelScope.launch {
            wakeMessage.value = null
            if (!speakerModel.isInstalled()) {
                wakeMessage.value = "Download the voice model first (turn on Only my voice)."
                return@launch
            }
            if (!statusReader.read().microphoneGranted) {
                wakeMessage.value = "Allow the microphone first."
                return@launch
            }
            val phrase = settings.settings.first().wakeWordPhrases.firstOrNull() ?: "HEY KATTAPPA"
            val good = mutableListOf<FloatArray>()
            var tries = 0
            var note: String? = null
            try {
                while (good.size < Enrolment.ROUNDS) {
                    if (++tries > MAX_ENROL_TRIES) {
                        wakeMessage.value = "That was too hard to hear. Try again in a quiet place, holding the phone about an arm's length away."
                        return@launch
                    }
                    enrolUi.value = EnrolState(good.size + 1, Enrolment.ROUNDS, listening = true, message = note)
                    when (val r = enroller.recordOne(phrase)) {
                        is EnrolSample.Good -> {
                            good += r.embedding
                            note = null
                        }
                        EnrolSample.TooQuiet -> note = "Too quiet. Speak up a little and try this one again."
                        EnrolSample.TooLoud -> note = "Too loud or too close. Move the phone back a little and try this one again."
                        EnrolSample.NoMicrophone -> {
                            wakeMessage.value = "The microphone is busy or not allowed. Close other apps that use it and try again."
                            return@launch
                        }
                        is EnrolSample.Failed -> {
                            wakeMessage.value = r.reason
                            return@launch
                        }
                    }
                }
                try {
                    prints.save(Enrolment.build(good))
                } catch (e: Exception) {
                    voiceWalk = false
                    wakeMessage.value = "Could not save your voice. Please try again."
                    return@launch
                }
                enrolUi.value = EnrolState(Enrolment.ROUNDS, Enrolment.ROUNDS, listening = false, message = "Done. KATTAPPA now knows your voice.", done = true)
                if (voiceWalk) advanceVoice()
            } finally {
                if (enrolUi.value?.done != true) enrolUi.value = null
                enroller.close()
            }
        }
    }

    fun cancelEnrolment() {
        voiceWalk = false
        enrolJob?.cancel()
        enrolUi.value = null
        enroller.close()
    }

    fun dismissEnrolment() {
        if (enrolJob?.isActive != true) enrolUi.value = null
    }

    /** Stops a voice-model download in progress; the walk ends and the switch stays off. */
    fun cancelSpeakerDownload() {
        voiceWalk = false
        speakerModel.cancel()
    }

    /** Removes the enrolled voice. The preference stays, so the switch comes back by itself after re-enrolling. */
    fun deleteMyVoice() {
        viewModelScope.launch {
            enrolJob?.cancel()
            enrolUi.value = null
            voiceWalk = false
            prints.delete()
            // Deleting the voice also switches the check off: otherwise the owner could never turn it off again.
            settings.setOnlyMyVoiceOn(false)
            enroller.close()
        }
    }

    fun setOnlyMyVoiceStrictness(level: Strictness) {
        viewModelScope.launch { settings.setOnlyMyVoiceStrictness(level.name) }
    }

    // ---- wake word

    private data class WakeUi(
        val model: DownloadState = DownloadState.Idle,
        val message: String? = null,
        val step: WakeWordStep? = null,
        val teach: TeachState? = null,
        val diagnostics: WakeWordSnapshot = WakeWordSnapshot(),
        val speakerModel: DownloadState = DownloadState.Idle,
        val enrol: EnrolState? = null,
        val enrolled: Boolean = false,
        val wallpaperStatus: String? = null,
        val wallpaperBusy: Boolean = false,
    )

    /**
     * The owner says [phrase] three times; what the model hears each time is kept as an extra spelling when it is
     * usable. Audio stays in memory inside the trainer and is never saved.
     */
    fun teachPronunciation(phrase: String) {
        if (teachJob?.isActive == true) return
        teachJob = viewModelScope.launch {
            wakeMessage.value = null
            if (!modelControl.isInstalled()) {
                wakeMessage.value = "Finish the wake-word setup first: the listening model must be downloaded."
                return@launch
            }
            if (!statusReader.read().microphoneGranted) {
                wakeMessage.value = "Allow the microphone first."
                return@launch
            }
            val heard = mutableListOf<String>()
            val found = mutableListOf<String>()
            try {
                for (round in 1..TEACH_ROUNDS) {
                    teach.value = TeachState(phrase, round, heard.toList(), listening = true)
                    when (val result = trainer.hear(phrase)) {
                        is HearResult.Heard -> {
                            heard += result.text.ifBlank { "(nothing)" }
                            result.spelling?.let(found::add)
                        }
                        HearResult.NoModel -> {
                            failTeaching("Finish the wake-word setup first: the listening model must be downloaded.")
                            return@launch
                        }
                        HearResult.NoMicrophone -> {
                            failTeaching("The microphone is busy or not allowed. Close other apps that use it and try again.")
                            return@launch
                        }
                        is HearResult.Failed -> {
                            failTeaching(result.reason)
                            return@launch
                        }
                    }
                }
                val now = settings.settings.first()
                val kept = if (found.isEmpty() || phrase !in now.wakeWordPhrases) {
                    null // nothing usable, or the phrase was removed while the owner was speaking
                } else {
                    (found + now.wakeWordLearned[phrase].orEmpty()).distinct().also { settings.setWakeWordLearned(phrase, it) }
                }
                teach.value = TeachState(
                    phrase, TEACH_ROUNDS, heard, listening = false,
                    summary = if (kept == null) {
                        "Nothing usable was heard. Try again in a quiet place, a little closer to the phone."
                    } else {
                        "Learned ${found.distinct().size} way(s) you say it. The wake word now listens for them too."
                    },
                )
            } finally {
                if (teach.value?.listening == true) teach.value = null
            }
        }
    }

    private fun failTeaching(reason: String) {
        teach.value = null
        wakeMessage.value = reason
    }

    fun cancelTeaching() {
        teachJob?.cancel()
        teach.value = null
    }

    fun dismissTeaching() {
        if (teachJob?.isActive != true) teach.value = null
    }

    fun forgetLearnedPronunciations() {
        viewModelScope.launch { settings.clearWakeWordLearned() }
    }

    /** Finds what is still missing and asks for it; switches the wake word on when nothing is. */
    private suspend fun advanceWakeWord() {
        val sys = statusReader.read()
        val step = WakeWordSetup.nextStep(sys.microphoneGranted, sys.notificationsGranted, sys.assistantRoleHeld, modelControl.isInstalled())
        wakeStep.value = step
        when (step) {
            null -> {
                pendingFeature = null
                if (gate.state(AssistantFeature.WakeWord).requirementMet) settings.setFeatureOn(AssistantFeature.WakeWord.name, true)
            }
            WakeWordStep.Microphone -> featureEventChannel.send(FeatureSetupEvent.RequestPermission(Manifest.permission.RECORD_AUDIO))
            WakeWordStep.Notifications -> featureEventChannel.send(FeatureSetupEvent.RequestPermission(Manifest.permission.POST_NOTIFICATIONS))
            WakeWordStep.AssistantRole -> featureEventChannel.send(FeatureSetupEvent.OpenDefaultAssistant)
            WakeWordStep.Model -> modelControl.startDownload()
        }
    }

    private fun endWakeWordSetup() {
        if (pendingFeature == AssistantFeature.WakeWord) pendingFeature = null
        wakeStep.value = null
    }

    fun cancelModelDownload() {
        endWakeWordSetup()
        modelControl.cancel()
    }

    /** Deletes the downloaded model; the wake word cannot run without it, so it is switched off first. */
    fun deleteModel() {
        viewModelScope.launch {
            endWakeWordSetup()
            settings.setFeatureOn(AssistantFeature.WakeWord.name, false)
            modelControl.delete()
        }
    }

    fun setWakeWordSensitivity(level: WakeWordSensitivity) {
        viewModelScope.launch { settings.setWakeWordSensitivity(level.name) }
    }

    fun addPhrase(text: String) {
        viewModelScope.launch {
            val phrase = text.trim().uppercase().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
            val current = settings.settings.first().wakeWordPhrases
            val problem = when {
                phrase.isEmpty() -> "Type a phrase."
                phrase in current -> "“$phrase” is already in the list."
                phrase.length > AssistantSettings.MAX_WAKE_WORD_PHRASE_LENGTH -> "Keep a phrase under ${AssistantSettings.MAX_WAKE_WORD_PHRASE_LENGTH} letters."
                current.size >= AssistantSettings.MAX_WAKE_WORD_PHRASES -> "You can have at most ${AssistantSettings.MAX_WAKE_WORD_PHRASES} phrases. Remove one first."
                else -> phraseChecker.problem(phrase)
            }
            if (problem != null) {
                wakeMessage.value = problem
            } else {
                wakeMessage.value = null
                settings.setWakeWordPhrases(current + phrase)
            }
        }
    }

    fun removePhrase(phrase: String) {
        viewModelScope.launch {
            val current = settings.settings.first().wakeWordPhrases
            if (current.size <= 1) {
                wakeMessage.value = "Keep at least one phrase."
            } else {
                wakeMessage.value = null
                settings.setWakeWordPhrases(current - phrase)
                // What was learned for a phrase that is gone has no use.
                settings.setWakeWordLearned(phrase, emptyList())
            }
        }
    }

    /** Debug builds only: behaves as if the wake word had just been heard. */
    fun simulateWakeWord() {
        if (developerTools.enabled) trigger.fire()
    }

    fun dismissWakeWordMessage() {
        wakeMessage.value = null
    }

    fun requestBatteryExemption() {
        viewModelScope.launch { featureEventChannel.send(FeatureSetupEvent.RequestBatteryExemption) }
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
        wake: WakeUi,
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
        wakeWordPhrases = s.wakeWordPhrases,
        wakeWordSensitivity = WakeWordSensitivity.entries.firstOrNull { it.name == s.wakeWordSensitivity } ?: WakeWordSensitivity.Medium,
        modelState = wake.model,
        wakeWordMessage = wake.message,
        wakeWordStep = wake.step,
        teach = wake.teach,
        wakeDiagnostics = wake.diagnostics,
        onlyMyVoiceOn = s.onlyMyVoiceOn,
        onlyMyVoiceEnabled = voiceEnabled(s, featureRows, wake) && !voiceUnusable(wake),
        onlyMyVoiceMissing = if (voiceEnabled(s, featureRows, wake) && voiceUnusable(wake)) {
            OnlyMyVoiceMissing.ModelUnusable
        } else {
            onlyMyVoiceMissing(s.onlyMyVoiceOn, wakeWordEnabledIn(featureRows), wake.speakerModel is DownloadState.Installed, wake.enrolled)
        },
        onlyMyVoiceStrictness = Strictness.entries.firstOrNull { it.name == s.onlyMyVoiceStrictness } ?: Strictness.Medium,
        speakerModelState = wake.speakerModel,
        enrolled = wake.enrolled,
        enrol = wake.enrol,
        wallpaperStatus = wake.wallpaperStatus,
        wallpaperBusy = wake.wallpaperBusy,
        learned = s.wakeWordLearned,
        batteryExempt = sys.batteryExempt,
        homeTheme = s.homeTheme,
        lockTheme = s.lockTheme,
        microphoneGranted = sys.microphoneGranted,
    )

    private companion object {
        const val TEACH_ROUNDS = 3
        const val MAX_ENROL_TRIES = 12
    }
}
