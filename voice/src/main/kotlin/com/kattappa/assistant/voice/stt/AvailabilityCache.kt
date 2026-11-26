package com.kattappa.assistant.voice.stt

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability

/**
 * Remembers what Android reported about each language for [ttlMillis], so tapping the core
 * doesn't wait for a support check every time. Unknown (a failed or timed-out check) is never
 * remembered, so the next tap asks again.
 */
class AvailabilityCache(private val ttlMillis: Long, private val clock: () -> Long) {
    private val entries = mutableMapOf<AppLanguage, Pair<SpeechAvailability, Long>>()

    @Synchronized
    fun get(language: AppLanguage): SpeechAvailability? {
        val (value, at) = entries[language] ?: return null
        return if (clock() - at < ttlMillis) value else null.also { entries.remove(language) }
    }

    @Synchronized
    fun put(language: AppLanguage, value: SpeechAvailability) {
        if (value == SpeechAvailability.Unknown) entries.remove(language) else entries[language] = value to clock()
    }

    @Synchronized
    fun invalidate(language: AppLanguage) {
        entries.remove(language)
    }
}
