package com.kattappa.assistant.feature.settings

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.common.WeatherPlace
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.BriefingSource
import com.kattappa.assistant.domain.feature.FeatureState
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import com.kattappa.assistant.voice.speaker.OnlyMyVoiceMissing
import com.kattappa.assistant.voice.speaker.Strictness
import com.kattappa.assistant.voice.wakeword.DownloadState
import com.kattappa.assistant.voice.wakeword.WakeWordSnapshot
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.VoiceOption
import com.kattappa.assistant.updater.UpdateUiState

/** One opt-in feature: the owner's switch and the real state of what it needs, plus a line of detail. */
data class FeatureRow(val feature: AssistantFeature, val state: FeatureState, val detail: String?)

/** The weather place chooser: typing a city, or using the phone's location. */
data class PlaceSearchState(
    val choosing: Boolean = false,
    val results: List<WeatherPlace> = emptyList(),
    val searching: Boolean = false,
    val noMatches: Boolean = false,
    val locationFailed: Boolean = false,
)

/** Teaching the wake word the owner's pronunciation: three tries, what the model heard each time, and the result. */
data class TeachState(
    val phrase: String,
    /** 1-based number of the try under way (or the last one). */
    val round: Int,
    val heard: List<String>,
    val listening: Boolean,
    val summary: String? = null,
)

/** Enrolling the owner's voice: five recordings, one at a time. */
data class EnrolState(
    /** 1-based number of the recording under way (or the last one). */
    val round: Int,
    val total: Int,
    val listening: Boolean,
    /** What to tell the owner about the last recording (refused as too quiet, too loud...). */
    val message: String? = null,
    val done: Boolean = false,
)

/** What the screen must do to finish turning a feature on. */
sealed interface FeatureSetupEvent {
    data class RequestPermission(val permission: String) : FeatureSetupEvent
    data object OpenNotificationAccess : FeatureSetupEvent
    data object OpenDefaultAssistant : FeatureSetupEvent
    data object OpenAccessibilitySettings : FeatureSetupEvent
    data object RequestBatteryExemption : FeatureSetupEvent
}

/** Speech recognition status of one language, as the phone reports it. */
data class LanguageSpeech(val language: AppLanguage, val availability: SpeechAvailability, val onlineConsent: Boolean)

data class SettingsUiState(
    val language: AppLanguage,
    val messagingApp: MessagingApp,
    /** Installed choices plus the saved one even if it was uninstalled (shown as "not installed"). */
    val messagingOptions: List<MessagingApp>,
    val installedMessagingApps: List<MessagingApp>,
    val isDefaultHome: Boolean,
    val versionName: String,
    val update: UpdateUiState,
    val autoCheck: Boolean,
    /** Voices for the current language, offline first. */
    val voiceOptions: List<VoiceOption> = emptyList(),
    val selectedVoiceId: String? = null,
    val voiceDepth: Float = AssistantSettings.DEFAULT_DEPTH,
    val speech: List<LanguageSpeech> = emptyList(),
    val developerTools: Boolean = false,
    val contactsGranted: Boolean = false,
    val callPhoneGranted: Boolean = false,
    /** The five opt-in assistant features with their real state. */
    val features: List<FeatureRow> = emptyList(),
    val placeSearch: PlaceSearchState = PlaceSearchState(),
    val weatherPlace: WeatherPlace? = null,
    val briefingMinutes: Int = AssistantSettings.DEFAULT_BRIEFING_MINUTES,
    val briefingSources: Set<BriefingSource> = BriefingSource.entries.toSet(),
    val briefingSpeak: Boolean = false,
    /** Place calls straight after a spoken yes. */
    val directCall: Boolean = false,
    val wakeWordPhrases: List<String> = AssistantSettings.DEFAULT_WAKE_WORD_PHRASES,
    val wakeWordSensitivity: WakeWordSensitivity = WakeWordSensitivity.Medium,
    val modelState: DownloadState = DownloadState.Idle,
    /** The setup step the wake word is waiting on right now, if the owner is part-way through turning it on. */
    val wakeWordStep: WakeWordStep? = null,
    /** A sentence about the last phrase the owner tried to add or remove. */
    val wakeWordMessage: String? = null,
    val teach: TeachState? = null,
    /** "Only my voice": the owner's stored preference, whether it is really in force, and what it still waits for. */
    val onlyMyVoiceOn: Boolean = false,
    val onlyMyVoiceEnabled: Boolean = false,
    val onlyMyVoiceMissing: OnlyMyVoiceMissing? = null,
    val onlyMyVoiceStrictness: Strictness = Strictness.Medium,
    val speakerModelState: DownloadState = DownloadState.Idle,
    val enrolled: Boolean = false,
    val enrol: EnrolState? = null,
    /** What happened the last time the owner pressed a lock-screen wallpaper button (null before any press). */
    val wallpaperStatus: String? = null,
    val wallpaperBusy: Boolean = false,
    /** Debug builds only: what the wake word is doing right now. */
    val wakeDiagnostics: WakeWordSnapshot = WakeWordSnapshot(),
    val learned: Map<String, List<String>> = emptyMap(),
    /** Android is not restricting KATTAPPA in the background (the wake word runs more reliably when it is not). */
    val batteryExempt: Boolean = true,
    val homeTheme: com.kattappa.assistant.core.common.HomeTheme = com.kattappa.assistant.core.common.HomeTheme.ReactorCore,
    val microphoneGranted: Boolean = true,
    val lockTheme: com.kattappa.assistant.core.common.LockTheme = com.kattappa.assistant.core.common.LockTheme.RadarSweep,
)

/** One line describing the updater's real state. */
fun updateStatusText(u: UpdateUiState, formatTime: (Long) -> String): String = when (u) {
    UpdateUiState.NotConfigured -> "Update source not configured"
    is UpdateUiState.Idle -> u.lastCheckedMillis?.let { "Last checked ${formatTime(it)}" } ?: "Not checked yet"
    UpdateUiState.Checking -> "Checking GitHub…"
    is UpdateUiState.UpToDate -> "Up to date · checked ${formatTime(u.lastCheckedMillis)}"
    is UpdateUiState.Available -> "Version ${u.info.version} is available"
    is UpdateUiState.Downloading -> "Downloading… ${(u.progress * 100).toInt()}%"
    UpdateUiState.Verifying -> "Verifying download…"
    UpdateUiState.Installing -> "Installing… confirm if Android asks"
    UpdateUiState.NeedsInstallPermission -> "Allow KATTAPPA to install updates"
    is UpdateUiState.Failed -> u.reason
}

