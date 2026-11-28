package com.kattappa.assistant.feature.settings

/** The things the wake word needs, in the order the owner is walked through them. */
enum class WakeWordStep { Microphone, Notifications, AssistantRole, Model }

object WakeWordSetup {
    /**
     * The first thing still missing, or null when the wake word can be switched on. The notification permission
     * counts as granted below Android 13 (the status reader already reports it that way).
     */
    fun nextStep(micGranted: Boolean, notificationsGranted: Boolean, roleHeld: Boolean, modelInstalled: Boolean): WakeWordStep? = when {
        !micGranted -> WakeWordStep.Microphone
        !notificationsGranted -> WakeWordStep.Notifications
        !roleHeld -> WakeWordStep.AssistantRole
        !modelInstalled -> WakeWordStep.Model
        else -> null
    }
}
