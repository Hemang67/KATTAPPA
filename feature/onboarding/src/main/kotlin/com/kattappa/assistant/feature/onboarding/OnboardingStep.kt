package com.kattappa.assistant.feature.onboarding

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.integration.system.SystemStatus

/** First-run steps, in order. Later phases add steps (speech packs, assistant role, wake word…). */
enum class OnboardingStep { Language, Microphone, Notifications, HomeApp, Updates, Summary }

/** Whether the system already has what [step] asks for. Language and Summary are never "granted". */
fun isSatisfied(step: OnboardingStep, status: SystemStatus): Boolean = when (step) {
    OnboardingStep.Microphone -> status.microphoneGranted
    OnboardingStep.Notifications -> status.notificationsGranted
    OnboardingStep.HomeApp -> status.isDefaultHome
    OnboardingStep.Updates -> status.canInstallPackages
    OnboardingStep.Language, OnboardingStep.Summary -> false
}

data class OnboardingUiState(
    val step: OnboardingStep,
    val satisfied: Boolean,
    val language: AppLanguage,
    /** Each grantable item with its real current state. */
    val summary: List<Pair<String, Boolean>>,
)

internal fun summaryOf(status: SystemStatus): List<Pair<String, Boolean>> = listOf(
    "Microphone" to status.microphoneGranted,
    "Notifications" to status.notificationsGranted,
    "Home app" to status.isDefaultHome,
    "Install updates" to status.canInstallPackages,
)
