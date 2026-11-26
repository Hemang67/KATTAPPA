package com.kattappa.assistant.voice.stt

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability

/**
 * Turns Android's RecognitionSupport lists into one availability for [tag]. Languages are
 * compared on their language part ("gu" in "gu-IN"), ignoring case.
 */
fun availabilityOf(
    tag: String,
    installed: List<String>,
    supported: List<String>,
    pending: List<String>,
    online: List<String>,
): SpeechAvailability {
    val language = languagePart(tag)
    fun List<String>.has() = any { languagePart(it) == language }
    return when {
        installed.has() -> SpeechAvailability.InstalledOffline
        pending.has() -> SpeechAvailability.Downloading
        supported.has() -> SpeechAvailability.DownloadableOffline
        online.has() -> SpeechAvailability.OnlineOnly
        else -> SpeechAvailability.NotSupported
    }
}

/** The KATTAPPA language for a BCP-47 tag, or null for languages KATTAPPA doesn't speak. */
fun languageOfTag(tag: String?): AppLanguage? {
    val language = tag?.let(::languagePart) ?: return null
    return AppLanguage.entries.firstOrNull { languagePart(it.tag) == language }
}

private fun languagePart(tag: String) = tag.substringBefore('-').substringBefore('_').lowercase()
