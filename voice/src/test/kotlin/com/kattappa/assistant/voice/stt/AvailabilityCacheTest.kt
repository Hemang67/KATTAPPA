package com.kattappa.assistant.voice.stt

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability
import org.junit.Test

/** Review finding: every tap re-ran Android's support check (up to 3 s, twice for online-only languages). */
class AvailabilityCacheTest {
    private var now = 0L
    private val cache = AvailabilityCache(ttlMillis = 600_000) { now }

    @Test fun remembersWithinTheTtl() {
        cache.put(AppLanguage.ENGLISH, SpeechAvailability.OnlineOnly)
        now = 599_999
        assertThat(cache.get(AppLanguage.ENGLISH)).isEqualTo(SpeechAvailability.OnlineOnly)
    }

    @Test fun forgetsAfterTheTtl() {
        cache.put(AppLanguage.ENGLISH, SpeechAvailability.OnlineOnly)
        now = 600_000
        assertThat(cache.get(AppLanguage.ENGLISH)).isNull()
    }

    @Test fun unknownIsNeverRemembered() {
        cache.put(AppLanguage.ENGLISH, SpeechAvailability.Unknown)
        assertThat(cache.get(AppLanguage.ENGLISH)).isNull()
    }

}
