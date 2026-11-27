package com.kattappa.assistant.feature.launcher

import com.kattappa.assistant.domain.conversation.ConversationPrompt
import com.kattappa.assistant.integration.system.SystemStatus

/** What actually works right now; Home only advertises these. */
data class Capabilities(val voiceInput: Boolean, val wakeWord: Boolean, val powerButton: Boolean)

/** Big line under the core, e.g. "TAP TO SPEAK". */
fun homeHeadline(c: Capabilities): String = if (c.voiceInput) "TAP TO SPEAK" else "LONG-PRESS TO TYPE"

/** Hint under the headline; never mentions a way to activate that is not on. */
fun homeHint(c: Capabilities): String = when {
    c.wakeWord -> "Say \"Hey Kattappa\" or tap the core"
    c.voiceInput && c.powerButton -> "Tap the core or hold the power button"
    c.voiceInput -> "Tap the core to speak"
    else -> "Long-press the core to type a command"
}

enum class StatusFix { HomeRole, Microphone }

/** The status line under the subtitles. A warning names the fix tapping it starts. */
data class StatusLine(val text: String, val warning: Boolean, val fix: StatusFix?)

/** The first real problem wins. */
fun statusLine(s: SystemStatus): StatusLine = when {
    !s.isDefaultHome -> StatusLine("NOT SET AS HOME APP", warning = true, fix = StatusFix.HomeRole)
    !s.microphoneGranted -> StatusLine("MICROPHONE PERMISSION NEEDED", warning = true, fix = StatusFix.Microphone)
    else -> StatusLine("READY TO ASSIST YOU", warning = false, fix = null)
}

/** Label of the one button a prompt offers. */
fun promptActionLabel(prompt: ConversationPrompt): String = when (prompt) {
    ConversationPrompt.MicPermission -> "Allow microphone"
    is ConversationPrompt.Download -> "Download"
    is ConversationPrompt.OnlineConsent -> "Allow online"
    is ConversationPrompt.VoiceMissing -> "Install voices"
    ConversationPrompt.ContactsPermission -> "Allow contacts"
    ConversationPrompt.CallPermission -> "Allow calling"
    ConversationPrompt.RecognizerMissing -> "OK"
}
