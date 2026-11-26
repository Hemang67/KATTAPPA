package com.kattappa.assistant.core.common

/** Apps KATTAPPA can hand a prepared message to. [packageName] is null for the default SMS app. */
enum class MessagingApp(val packageName: String?, val displayName: String) {
    WHATSAPP("com.whatsapp", "WhatsApp"),
    WHATSAPP_BUSINESS("com.whatsapp.w4b", "WhatsApp Business"),
    TELEGRAM("org.telegram.messenger", "Telegram"),
    SMS(null, "SMS");

    companion object {
        fun fromName(name: String?): MessagingApp = entries.firstOrNull { it.name == name } ?: WHATSAPP
    }
}
