package com.kattappa.assistant.core.data

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp

/** Everything the owner chooses in Settings or setup. Later phases add fields here. */
data class AssistantSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val messagingApp: MessagingApp = MessagingApp.WHATSAPP,
    val onboardingCompleted: Boolean = false,
    val updateAutoCheck: Boolean = true,
)
