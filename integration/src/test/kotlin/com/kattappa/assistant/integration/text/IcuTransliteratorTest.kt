package com.kattappa.assistant.integration.text

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.text.NameMatcher
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The app uses Android's ICU, not ICU4J: prove the same names match with it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class IcuTransliteratorTest {
    private val matcher = NameMatcher(IcuTransliterator())

    @Test fun devanagariAndGujaratiBecomeLatin() {
        assertThat(IcuTransliterator().toLatin("हर्ष")).startsWith("hars")
        assertThat(IcuTransliterator().toLatin("પપ્પા")).startsWith("pap")
    }

    @Test fun namesMatchAcrossScripts() {
        assertThat(matcher.exact("हर्ष", "Harsh")).isTrue()
        assertThat(matcher.exact("પપ્પા", "Pappa")).isTrue()
        assertThat(matcher.score("व्हाट्सएप", "WhatsApp")).isAtLeast(0.85)
    }
}
