package com.kattappa.assistant.feature.launcher

import com.kattappa.assistant.integration.system.SystemStatus

/** What actually works right now. */
data class Capabilities(val voiceInput: Boolean, val wakeWord: Boolean, val powerButton: Boolean)

enum class StatusFix { HomeRole, Microphone }

/** The first real problem with the phone's set-up, if any; Home turns the core amber for it, Settings names it. */
data class StatusLine(val warning: Boolean, val fix: StatusFix?)

/** The first real problem wins. */
fun statusLine(s: SystemStatus): StatusLine = when {
    !s.isDefaultHome -> StatusLine(warning = true, fix = StatusFix.HomeRole)
    !s.microphoneGranted -> StatusLine(warning = true, fix = StatusFix.Microphone)
    else -> StatusLine(warning = false, fix = null)
}
