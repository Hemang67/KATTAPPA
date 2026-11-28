package com.kattappa.assistant.voice.wakeword

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PhraseEncoderTest {
    private fun normal(text: String, score: Float) = SentencePiece(text, score, SentencePiece.NORMAL)

    private val tokenizer = UnigramTokenizer(
        listOf(
            SentencePiece("<blk>", 0f, SentencePiece.USER_DEFINED), SentencePiece("<unk>", 0f, SentencePiece.UNKNOWN),
            normal("▁", -3f), normal("▁K", -4f), normal("A", -3f), normal("T", -3.2f), normal("P", -3.4f), normal("▁J", -4f),
            normal("R", -3f), normal("V", -3f), normal("I", -3f), normal("S", -3f), normal("▁HE", -4f), normal("Y", -3.5f),
        ),
    )
    private val known = setOf("▁", "▁K", "A", "T", "P", "▁J", "R", "V", "I", "S", "▁HE", "Y")
    private val encoder = PhraseEncoder(tokenizer, known)

    @Test fun aPhrase_isEncodedUnderEverySpellingTheModelCanSay_allLabelledWithThePhrase() {
        val encoded = encoder.encode("hey kattappa")
        assertThat(encoded).isNotEmpty()
        assertThat(encoded.map { it.first }.toSet()).containsExactly("HEY KATTAPPA")
        assertThat(encoded.size).isAtLeast(2) // the original and at least one other spelling
    }

    @Test fun aSpellingWithAnUnknownToken_isLeftOut_butTheOthersStay() {
        val narrow = PhraseEncoder(tokenizer, known - "P")
        // Every KATTAPPA spelling needs P, so the phrase cannot be used at all.
        assertThat(narrow.encode("kattappa")).isEmpty()
        // A phrase without P is unaffected.
        assertThat(narrow.encode("jarvis")).isNotEmpty()
    }

    @Test fun aPhraseTheModelCannotSpell_givesNothing() {
        assertThat(encoder.encode("hey 7")).isEmpty()
        assertThat(encoder.encode("   ")).isEmpty()
    }

    @Test fun theChecker_explainsWhy_andIsSilentWhenTheModelIsNotThereYet() {
        val installed = ModelPhraseChecker(encoder = { encoder }, installed = { true })
        assertThat(installed.problem("jarvis")).isNull()
        assertThat(installed.problem("hey 7")).contains("plain English letters")
        assertThat(installed.problem("   ")).contains("Type a phrase")
        val notYet = ModelPhraseChecker(encoder = { error("must not be loaded") }, installed = { false })
        assertThat(notYet.problem("hey 7")).isNull() // checked when the model arrives, before the detector starts
        assertThat(notYet.problem("   ")).contains("Type a phrase")
    }
}
