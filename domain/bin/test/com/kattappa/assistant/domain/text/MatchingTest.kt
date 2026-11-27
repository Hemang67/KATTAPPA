package com.kattappa.assistant.domain.text

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MatchingTest {
    private val matcher = NameMatcher(Icu4jTransliterator)

    @Test fun sameWordDifferentCase_sameKey() = assertThat(matcher.key("WhatsApp")).isEqualTo(matcher.key("whatsapp"))

    @Test fun devanagariWhatsApp_isCloseButNotExact() {
        assertThat(matcher.exact("व्हाट्सएप", "WhatsApp")).isFalse()
        assertThat(matcher.score("व्हाट्सएप", "WhatsApp")).isAtLeast(0.85)
    }

    @Test fun devanagariName_matchesLatinName() = assertThat(matcher.exact("हर्ष", "Harsh")).isTrue()

    @Test fun gujaratiName_matchesLatinName() = assertThat(matcher.exact("પપ્પા", "Pappa")).isTrue()

    @Test fun mummyVsMommy_closeButNotExact() {
        assertThat(matcher.exact("Mummy", "Mommy")).isFalse()
        assertThat(matcher.score("Mummy", "Mommy")).isAtLeast(0.85)
    }

    @Test fun unrelatedNames_scoreLow() = assertThat(matcher.score("camera", "harsh")).isLessThan(0.7)

    @Test fun jaroWinkler_knownValue() = assertThat(jaroWinkler("martha", "marhta")).isWithin(0.001).of(0.961)

    @Test fun jaroWinkler_emptyStrings_areIdentical() = assertThat(jaroWinkler("", "")).isEqualTo(1.0)

    @Test fun jaroWinkler_oneEmpty_isZero() = assertThat(jaroWinkler("abc", "")).isEqualTo(0.0)

    @Test fun phoneticKey_rules() {
        assertThat(PhoneticKey.of("Whatsapp")).isEqualTo("vatsap")
        assertThat(PhoneticKey.of("Sheela")).isEqualTo("sil")
        assertThat(PhoneticKey.of("Pappa")).isEqualTo("pap")
    }

    @Test fun skeleton_dropsVowels_exceptInitial() {
        assertThat(PhoneticKey.skeleton("youtube")).isEqualTo("ytb")
        assertThat(PhoneticKey.skeleton("amit")).isEqualTo("amt")
    }
}
