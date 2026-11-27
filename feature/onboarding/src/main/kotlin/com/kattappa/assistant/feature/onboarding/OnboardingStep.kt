package com.kattappa.assistant.feature.onboarding

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.integration.system.SystemStatus

/** First-run steps, in order. Later phases add steps (assistant role, wake word…). */
enum class OnboardingStep { Language, Microphone, Speech, Voice, Contacts, Extras, Notifications, HomeApp, Updates, Summary }

/**
 * Whether the phone already has what [step] asks for. Speech is ready when the language works
 * offline, when Android can't tell yet (Android 12), or when the owner allowed online recognition.
 * Language, Voice and Summary are never "granted".
 */
fun isSatisfied(step: OnboardingStep, status: SystemStatus, speech: SpeechAvailability, onlineConsent: Boolean): Boolean =
    when (step) {
        OnboardingStep.Microphone -> status.microphoneGranted
        OnboardingStep.Speech -> speech == SpeechAvailability.InstalledOffline || speech == SpeechAvailability.Unknown || onlineConsent
        OnboardingStep.Contacts -> status.contactsGranted
        OnboardingStep.Notifications -> status.notificationsGranted
        OnboardingStep.HomeApp -> status.isDefaultHome
        OnboardingStep.Updates -> status.canInstallPackages
        // Extras only explains: it requests nothing, so there is nothing to be satisfied.
        OnboardingStep.Language, OnboardingStep.Voice, OnboardingStep.Extras, OnboardingStep.Summary -> false
    }

data class OnboardingUiState(
    val step: OnboardingStep,
    val satisfied: Boolean,
    val language: AppLanguage,
    /** Each grantable item with its real current state. */
    val summary: List<Pair<String, Boolean>>,
    val speechAvailability: SpeechAvailability = SpeechAvailability.Unknown,
    val onlineConsent: Boolean = false,
)

internal fun summaryOf(status: SystemStatus, language: AppLanguage, speech: SpeechAvailability): List<Pair<String, Boolean>> = listOf(
    "Microphone" to status.microphoneGranted,
    "Offline speech (${englishName(language)})" to (speech == SpeechAvailability.InstalledOffline),
    "Contacts" to status.contactsGranted,
    "Notifications" to status.notificationsGranted,
    "Home app" to status.isDefaultHome,
    "Install updates" to status.canInstallPackages,
)

internal fun englishName(l: AppLanguage) = when (l) {
    AppLanguage.ENGLISH -> "English"
    AppLanguage.HINDI -> "Hindi"
    AppLanguage.GUJARATI -> "Gujarati"
}
