package com.kattappa.assistant.voice.wakeword

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import org.junit.Test

/**
 * The wake phrases are split into the model's tokens here, in Kotlin, before anything reaches native code: the
 * native keyword spotter ends the whole process when a phrase contains a token it does not know.
 */
class UnigramTokenizerTest {
    private fun normal(text: String, score: Float) = SentencePiece(text, score, SentencePiece.NORMAL)

    // A small unigram vocabulary: whole words score better than their parts.
    private val tok = UnigramTokenizer(
        listOf(
            SentencePiece("<blk>", 0f, SentencePiece.USER_DEFINED),
            SentencePiece("<unk>", 0f, SentencePiece.UNKNOWN),
            normal("▁", -3f), normal("▁HE", -4f), normal("Y", -3.5f), normal("▁K", -4f), normal("AT", -4.5f),
            normal("TA", -4.6f), normal("PP", -5f), normal("A", -3f), normal("K", -4f), normal("T", -3.2f),
            normal("P", -3.4f), normal("H", -3.9f), normal("E", -3.1f), normal("▁HEY", -12f),
        ),
    )

    @Test fun splitsIntoTheBestScoringPieces_withTheWordMarker() {
        assertThat(tok.encode("HEY KATTAPPA")).containsExactly("▁HE", "Y", "▁K", "AT", "TA", "PP", "A").inOrder()
    }

    @Test fun aWholeWordPiece_isUsed_onlyWhenItScoresBetterThanItsParts() {
        // "▁HEY" (-12) loses to "▁HE" + "Y" (-7.5).
        assertThat(tok.encode("HEY")).containsExactly("▁HE", "Y").inOrder()
    }

    @Test fun extraSpaces_areCollapsed_andTrimmed() {
        assertThat(tok.encode("  HEY   KATTAPPA ")).isEqualTo(tok.encode("HEY KATTAPPA"))
    }

    @Test fun lowercase_isEncodedAsUppercase() {
        assertThat(tok.encode("hey kattappa")).isEqualTo(tok.encode("HEY KATTAPPA"))
    }

    @Test fun aCharacterTheModelDoesNotKnow_makesThePhraseUnusable() {
        assertThat(tok.encode("HEY 7")).isNull()
        assertThat(tok.encode("KATTAPPA!")).isNull()
    }

    @Test fun controlAndUnknownPieces_areNeverProduced() {
        assertThat(tok.encode("A")).containsExactly("▁", "A").inOrder()
    }

    @Test fun anEmptyPhrase_isUnusable() {
        assertThat(tok.encode("   ")).isNull()
    }

    @Test fun piecesAreReadFromTheModelFile_withTheirTypes() {
        val parsed = SentencePieceVocab.pieces(
            byteArrayOf(
                0x0A, 0x0A, 0x0A, 0x01, 'A'.code.toByte(), 0x15, 0x00, 0x00, 0x40, -0x40, 0x18, 0x01,
            ),
        )
        assertThat(parsed).containsExactly(SentencePiece("A", -3f, SentencePiece.NORMAL))
    }

    // ---- what is written for the keyword spotter

    @Test fun keywordsLines_listTheTokens_thenTuning_thenTheLabel_oneLinePerSpelling() {
        val line = KeywordList.text(
            listOf(
                "HEY KATTAPPA" to listOf("▁HE", "Y", "▁K", "AT", "TA", "PP", "A"),
                "HEY KATTAPPA" to listOf("▁HE", "Y", "▁CA", "TA", "P", "A"),
            ),
            WakeWordSensitivity.Medium,
        )
        assertThat(line.lines()).containsExactly(
            "▁HE Y ▁K AT TA PP A :1.5 #0.25 @HEY_KATTAPPA",
            "▁HE Y ▁CA TA P A :1.5 #0.25 @HEY_KATTAPPA",
        ).inOrder()
    }
}
