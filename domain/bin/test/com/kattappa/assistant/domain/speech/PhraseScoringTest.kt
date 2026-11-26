package com.kattappa.assistant.domain.speech

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.text.TextNormalizer
import org.junit.Test

class PhraseScoringTest {
    @Test fun exact_afterNormalising() {
        val s = score("open WhatsApp", listOf("Open WhatsApp."))
        assertThat(s.exact).isTrue()
        assertThat(s.bestSimilarity).isEqualTo(1.0)
    }

    @Test fun noAlternatives_isZero() {
        val s = score("open camera", emptyList())
        assertThat(s.exact).isFalse()
        assertThat(s.bestSimilarity).isEqualTo(0.0)
    }

    @Test fun bestOfSeveralAlternatives_counts() {
        val s = score("call papa", listOf("cold papaya", "call papa"))
        assertThat(s.exact).isTrue()
        assertThat(s.heard).containsExactly("cold papaya", "call papa").inOrder()
    }

    @Test fun nearMiss_isNotExact_butScored() {
        val s = score("call mummy", listOf("call mommy"))
        assertThat(s.exact).isFalse()
        assertThat(s.bestSimilarity).isWithin(0.001).of(0.9)
    }

    @Test fun summary_countsAndAverages() {
        val summary = summarize(AppLanguage.HINDI, listOf(score("a b", listOf("a b")), score("abcd", listOf("abce"))))
        assertThat(summary).isEqualTo(PhraseTestSummary(AppLanguage.HINDI, attempted = 2, exact = 1, meanSimilarity = 0.875))
    }

    @Test fun summary_empty() =
        assertThat(summarize(AppLanguage.ENGLISH, emptyList())).isEqualTo(PhraseTestSummary(AppLanguage.ENGLISH, 0, 0, 0.0))

    @Test fun phraseSets_have30Each_noBlanks_noDuplicates() {
        for (l in AppLanguage.entries) {
            val phrases = PhraseTestSet.forLanguage(l)
            assertThat(phrases).hasSize(30)
            assertThat(phrases.none { it.isBlank() }).isTrue()
            assertThat(phrases.map(TextNormalizer::normalize).toSet()).hasSize(30)
        }
    }

    @Test fun phraseSets_areInTheirScript() {
        assertThat(PhraseTestSet.forLanguage(AppLanguage.HINDI).all { p -> p.any { it in '\u0900'..'\u097F' } }).isTrue()
        assertThat(PhraseTestSet.forLanguage(AppLanguage.GUJARATI).all { p -> p.any { it in '\u0A80'..'\u0AFF' } }).isTrue()
    }
}
