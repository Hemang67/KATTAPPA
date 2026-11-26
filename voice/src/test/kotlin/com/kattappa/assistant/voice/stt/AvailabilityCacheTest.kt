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
        cache.put(AppLanguage.GUJARATI, SpeechAvailability.OnlineOnly)
        now = 599_999
        assertThat(cache.get(AppLanguage.GUJARATI)).isEqualTo(SpeechAvailability.OnlineOnly)
    }

    @Test fun forgetsAfterTheTtl() {
        cache.put(AppLanguage.GUJARATI, SpeechAvailability.OnlineOnly)
        now = 600_000
        assertThat(cache.get(AppLanguage.GUJARATI)).isNull()
    }

    @Test fun unknownIsNeverRemembered() {
        cache.put(AppLanguage.HINDI, SpeechAvailability.Unknown)
        assertThat(cache.get(AppLanguage.HINDI)).isNull()
    }

    @Test fun invalidate_forgetsOneLanguage() {
        cache.put(AppLanguage.HINDI, SpeechAvailability.DownloadableOffline)
        cache.put(AppLanguage.ENGLISH, SpeechAvailability.InstalledOffline)
        cache.invalidate(AppLanguage.HINDI)
        assertThat(cache.get(AppLanguage.HINDI)).isNull()
        assertThat(cache.get(AppLanguage.ENGLISH)).isEqualTo(SpeechAvailability.InstalledOffline)
    }
}
