package com.kattappa.assistant.core.data

import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import kotlinx.coroutines.flow.first

/** The features whose switch the owner has turned on. */
fun AssistantSettings.switchedOnFeatures(): Set<AssistantFeature> = buildSet {
    if (weatherOn) add(AssistantFeature.Weather)
    if (calendarOn) add(AssistantFeature.Calendar)
    if (briefingOn) add(AssistantFeature.Briefing)
    if (notificationsOn) add(AssistantFeature.Notifications)
    if (powerButtonOn) add(AssistantFeature.PowerButton)
    if (wakeWordOn) add(AssistantFeature.WakeWord)
    if (phoneLockOn) add(AssistantFeature.PhoneLock)
}

/**
 * The one [FeatureGate] the app uses: the switches come from these settings (read on every call), and the
 * weather additionally needs a saved place. Every other requirement is the real state of the phone, supplied
 * by [requirementMet].
 */
fun SettingsRepository.featureGate(requirementMet: suspend (AssistantFeature) -> Boolean): FeatureGate = FeatureGate(
    switchedOn = { settings.first().switchedOnFeatures() },
    requirementMet = { feature ->
        if (feature == AssistantFeature.Weather) settings.first().weatherPlace != null else requirementMet(feature)
    },
)
