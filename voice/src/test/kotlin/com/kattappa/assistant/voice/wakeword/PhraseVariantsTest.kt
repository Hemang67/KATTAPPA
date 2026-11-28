package com.kattappa.assistant.voice.wakeword

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * A made-up word is heard differently by every listener (measured: the model hears "Kattappa" as CATAPA, KATAPA,
 * "KATH EVER"...). So each phrase is registered with several spellings; they all report the same label.
 */
class PhraseVariantsTest {
    @Test fun theOriginalSpelling_isAlwaysFirst() {
        assertThat(PhraseVariants.of("hey kattappa").first()).isEqualTo("HEY KATTAPPA")
    }

    @Test fun kattappa_hasTheSpellingsTheModelActuallyHears() {
        val v = PhraseVariants.of("KATTAPPA")
        assertThat(v).containsAtLeast("KATTAPPA", "KATAPPA", "KATAPA", "CATAPA", "CATTAPA")
    }

    @Test fun heyKattappa_getsTheSameSpellingsWithHeyInFront() {
        val v = PhraseVariants.of("HEY KATTAPPA")
        assertThat(v).containsAtLeast("HEY KATTAPPA", "HEY KATAPA", "HEY CATAPA")
        assertThat(v.all { it.startsWith("HEY ") }).isTrue()
    }

    @Test fun anyOtherPhrase_getsItselfAndItsDoubledLettersCollapsed() {
        assertThat(PhraseVariants.of("OK GOOGLE")).containsExactly("OK GOOGLE", "OK GOGLE").inOrder()
        assertThat(PhraseVariants.of("JARVIS")).containsExactly("JARVIS")
    }

    @Test fun noDuplicates_andAtMostTwelve() {
        for (p in listOf("KATTAPPA", "HEY KATTAPPA", "OK KATTAPPA", "WAKE UP KATTAPPA")) {
            val v = PhraseVariants.of(p)
            assertThat(v).containsNoDuplicates()
            assertThat(v.size).isAtMost(12)
        }
    }

    @Test fun spaces_areTidied() {
        assertThat(PhraseVariants.of("  hey   kattappa ").first()).isEqualTo("HEY KATTAPPA")
    }

    @Test fun labelRoundTrips() {
        assertThat(KeywordList.phraseOf(KeywordList.labelOf("HEY KATTAPPA"))).isEqualTo("HEY KATTAPPA")
    }
}
