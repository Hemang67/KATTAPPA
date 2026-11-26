package com.kattappa.assistant.feature.launcher

import com.kattappa.assistant.integration.system.SystemStatus

/** What actually works right now; Home only advertises these. Phase 1 has none of them. */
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

/** Status line text and whether it is a warning. The first real problem wins. */
fun statusLine(s: SystemStatus): Pair<String, Boolean> = when {
    !s.isDefaultHome -> "NOT SET AS HOME APP" to true
    else -> "READY TO ASSIST YOU" to false
}
