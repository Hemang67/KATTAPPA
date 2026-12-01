package com.kattappa.assistant.domain.speech

import com.kattappa.assistant.core.common.AppLanguage

/**
 * The phrase test: 30 everyday commands per language, written the way the phone's recogniser
 * is expected to transcribe them. The owner reads them aloud to measure recognition on the phone.
 */
object PhraseTestSet {
    val en: List<String> = listOf(
        "open WhatsApp", "open YouTube", "open camera", "open settings", "open Google Maps",
        "call Papa", "call Mummy", "call Harsh", "call 98765 43210", "message Harsh on WhatsApp that I will be late",
        "send SMS to Papa I am on my way", "what messages arrived", "read Harsh's message", "give me today's briefing",
        "what's the weather", "what time is it", "turn on the flashlight", "turn off the flashlight", "volume up",
        "set an alarm for 6 am", "set a timer for 10 minutes", "what's the date today", "volume down", "cancel that",
        "yes", "no", "open phone settings", "check for updates", "call again", "explain quantum computing",
    )

    fun forLanguage(l: AppLanguage): List<String> = when (l) {
        AppLanguage.ENGLISH -> en
    }
}
