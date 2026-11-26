package com.kattappa.assistant.domain

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import org.junit.Test

class PhrasesTest {
    private val all: List<(AppLanguage) -> String> = listOf(
        { Phrases.heard("x", it) }, Phrases::didNotHear, Phrases::didNotCatch, Phrases::micNeeded,
        Phrases::downloadNeeded, Phrases::onlineConsentNeeded, Phrases::network, Phrases::busy,
        Phrases::recognizerMissing, Phrases::unavailable, Phrases::voiceMissing, Phrases::sample, Phrases::openingSettings,
    )

    @Test fun everyPhrase_existsInEveryLanguage() {
        for (phrase in all) for (l in AppLanguage.entries) assertThat(phrase(l)).isNotEmpty()
    }

    @Test fun heard_english() = assertThat(Phrases.heard("x", AppLanguage.ENGLISH))
        .isEqualTo("I heard: \"x\". Understanding commands arrives in phase 3.")

    @Test fun hindi_isWrittenInDevanagari() {
        for (phrase in all) assertThat(phrase(AppLanguage.HINDI).any { it in '\u0900'..'\u097F' }).isTrue()
    }

    @Test fun gujarati_isWrittenInGujaratiScript() {
        for (phrase in all) assertThat(phrase(AppLanguage.GUJARATI).any { it in '\u0A80'..'\u0AFF' }).isTrue()
    }

    @Test fun languages_differ() {
        for (phrase in all) assertThat(setOf(phrase(AppLanguage.ENGLISH), phrase(AppLanguage.HINDI), phrase(AppLanguage.GUJARATI))).hasSize(3)
    }
}
