package com.kattappa.assistant.domain.text

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TextNormalizerTest {
    @Test fun digitGroupsJoin_punctuationDropped() =
        assertThat(TextNormalizer.normalize("Call 98765 43210!")).isEqualTo("call 9876543210")

    @Test fun devanagariDigits() = assertThat(TextNormalizer.normalize("९८७६५")).isEqualTo("98765")

    @Test fun gujaratiDigits() = assertThat(TextNormalizer.normalize("૧૦ મિનિટ")).isEqualTo("10 મિનિટ")

    @Test fun chandrabindu_equalsAnusvara() =
        assertThat(TextNormalizer.normalize("हूँ")).isEqualTo(TextNormalizer.normalize("हूं"))

    @Test fun nukta_isIgnored() = assertThat(TextNormalizer.normalize("ज़")).isEqualTo(TextNormalizer.normalize("ज"))

    @Test fun whitespaceAndCase() = assertThat(TextNormalizer.normalize("  Open   WhatsApp. ")).isEqualTo("open whatsapp")

    @Test fun danda_isPunctuation() = assertThat(TextNormalizer.normalize("मैं रास्ते में हूं।")).isEqualTo("मैं रास्ते में हूं")

    @Test fun similarity_identicalAfterNormalising() =
        assertThat(TextNormalizer.similarity("open whatsapp", "Open WhatsApp")).isEqualTo(1.0)

    @Test fun similarity_oneEditInThree() =
        assertThat(TextNormalizer.similarity("abc", "abd")).isWithin(0.001).of(0.667)

    @Test fun similarity_emptyStrings() = assertThat(TextNormalizer.similarity("", "")).isEqualTo(1.0)

    @Test fun similarity_completelyDifferent() = assertThat(TextNormalizer.similarity("abc", "xyz")).isEqualTo(0.0)
}
