package com.kattappa.assistant.feature.settings

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.common.WeatherPlace
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.BriefingSource
import com.kattappa.assistant.domain.feature.FeatureState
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

/** What the screen must do to finish turning a feature on. */
sealed interface FeatureSetupEvent {
    data class RequestPermission(val permission: String) : FeatureSetupEvent
    data object OpenNotificationAccess : FeatureSetupEvent
    data object OpenDefaultAssistant : FeatureSetupEvent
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

