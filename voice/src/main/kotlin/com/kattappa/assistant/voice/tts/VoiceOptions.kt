package com.kattappa.assistant.voice.tts

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.VoiceOption

/** The parts of an Android TTS voice KATTAPPA cares about. */
data class VoiceInfo(val name: String, val localeTag: String, val networkRequired: Boolean, val notInstalled: Boolean)

/**
 * Voices for [language] (same language and country, e.g. hi-IN; en-IN only for English),
 * installed ones only, offline first, labelled with our own neutral names.
 */
fun voiceOptions(voices: List<VoiceInfo>, language: AppLanguage): List<VoiceOption> {
    val wanted = canonicalTag(language.tag)
    val languageName = when (language) {
        AppLanguage.ENGLISH -> "English"
        AppLanguage.HINDI -> "Hindi"
        AppLanguage.GUJARATI -> "Gujarati"
    }
    return voices
        .filter { canonicalTag(it.localeTag) == wanted && !it.notInstalled }
        .sortedWith(compareBy<VoiceInfo> { it.networkRequired }.thenBy { it.name })
        .mapIndexed { index, voice ->
            val where = if (voice.networkRequired) "online" else "offline"
            VoiceOption(voice.name, "Voice ${index + 1} · $languageName · $where", language, offline = !voice.networkRequired)
        }
}

private fun canonicalTag(tag: String) = tag.replace('_', '-').lowercase()
