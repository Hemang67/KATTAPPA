package com.kattappa.assistant.voice.wakeword

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SentencePieceVocabTest {
    @get:Rule val tmp = TemporaryFolder()

    // ---- a tiny hand-built sentencepiece ModelProto: field 1 = repeated SentencePiece { 1: piece, 2: score (float), 3: type }

    private fun varint(out: ByteArrayOutputStream, value: Long) {
        var v = value
        while (v and 0x7FL.inv() != 0L) {
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        out.write(v.toInt())
    }

    private fun piece(text: String, score: Float?, type: Int?): ByteArray {
        val out = ByteArrayOutputStream()
        val bytes = text.toByteArray(Charsets.UTF_8)
        out.write((1 shl 3) or 2); varint(out, bytes.size.toLong()); out.write(bytes)
        if (score != null) {
            out.write((2 shl 3) or 5)
            out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(score).array())
        }
        if (type != null) { out.write((3 shl 3) or 0); varint(out, type.toLong()) }
        return out.toByteArray()
    }

    private fun model(vararg pieces: ByteArray, trailer: Boolean = true): ByteArray {
        val out = ByteArrayOutputStream()
        for (p in pieces) { out.write((1 shl 3) or 2); varint(out, p.size.toLong()); out.write(p) }
        if (trailer) {
            // An unrelated field the parser must skip: field 2 (trainer_spec), length-delimited, plus a varint field 9.
            out.write((2 shl 3) or 2); varint(out, 3); out.write(byteArrayOf(8, 1, 16))
            out.write((9 shl 3) or 0); varint(out, 300)
        }
        return out.toByteArray()
    }

    @Test fun piecesAreReadInOrder_withScores_andMissingScoresAreZero() {
        val bytes = model(piece("<blk>", null, 3), piece("▁HE", -2.5f, 1), piece("Y", -3.75f, null))
        assertThat(SentencePieceVocab.pieces(bytes)).containsExactly(
            SentencePiece("<blk>", 0f, 3), SentencePiece("▁HE", -2.5f, 1), SentencePiece("Y", -3.75f, SentencePiece.NORMAL),
        ).inOrder()
    }

    @Test fun unknownFieldsAreSkipped() {
        assertThat(SentencePieceVocab.pieces(model(piece("A", -1f, 1)))).containsExactly(SentencePiece("A", -1f, 1))
    }

    @Test fun aTruncatedModel_isRejected_notMisread() {
        val bytes = model(piece("A", -1f, 1)).let { it.copyOf(it.size - 4) }
        runCatching { SentencePieceVocab.pieces(bytes.copyOf(5)) }.let { assertThat(it.isFailure).isTrue() }
    }

    // ---- the keyword list handed to the spotter

    @Test fun sensitivityLevels_areOrdered_highIsMostEager() {
        val low = KeywordList.tuning(WakeWordSensitivity.Low)
        val medium = KeywordList.tuning(WakeWordSensitivity.Medium)
        val high = KeywordList.tuning(WakeWordSensitivity.High)
        assertThat(low.threshold).isGreaterThan(medium.threshold)
        assertThat(medium.threshold).isGreaterThan(high.threshold)
        assertThat(high.boost).isGreaterThan(low.boost)
    }

    /** The owner had to say the phrase two or three times: the middle setting must hear an ordinary voice first time. */
    @Test fun medium_isEagerEnoughToHearAnOrdinaryVoiceFirstTime() {
        val medium = KeywordList.tuning(WakeWordSensitivity.Medium)
        assertThat(medium.threshold).isAtMost(0.20f)
        assertThat(medium.boost).isAtLeast(2.0f)
    }

    @Test fun labelsMapBackToThePhrase() {
        assertThat(KeywordList.phraseOf("HEY_KATTAPPA")).isEqualTo("HEY KATTAPPA")
    }
}
