package com.kattappa.assistant.voice.wakeword

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** One entry of a sentencepiece vocabulary. [type] follows sentencepiece: 1 normal, 2 unknown, 3 control, 4 user-defined. */
data class SentencePiece(val text: String, val score: Float, val type: Int = NORMAL) {
    companion object {
        const val NORMAL = 1
        const val UNKNOWN = 2
        const val CONTROL = 3
        const val USER_DEFINED = 4
    }
}

/**
 * Reads the vocabulary from the model's `bpe.model`, a sentencepiece ModelProto (protobuf): field 1 is the
 * repeated piece list, and each piece has its text in field 1, its score (float) in field 2 and its type in field 3.
 * Checked against Python sentencepiece on the real model: identical, piece for piece.
 */
object SentencePieceVocab {

    fun pieces(bytes: ByteArray): List<SentencePiece> {
        val out = mutableListOf<SentencePiece>()
        val r = Reader(bytes, 0, bytes.size)
        while (r.hasMore()) {
            val (field, wire) = r.tag()
            if (field == 1 && wire == 2) out += piece(r.slice()) else r.skip(wire)
        }
        return out
    }

    private fun piece(r: Reader): SentencePiece {
        var text = ""
        var score = 0f
        var type = SentencePiece.NORMAL
        while (r.hasMore()) {
            val (field, wire) = r.tag()
            when {
                field == 1 && wire == 2 -> text = r.string()
                field == 2 && wire == 5 -> score = r.float()
                field == 3 && wire == 0 -> type = r.varint().toInt()
                else -> r.skip(wire)
            }
        }
        return SentencePiece(text, score, type)
    }

    /** A minimal protobuf reader; anything malformed throws instead of producing a wrong vocabulary. */
    private class Reader(private val b: ByteArray, private var pos: Int, private val end: Int) {
        fun hasMore() = pos < end

        fun tag(): Pair<Int, Int> {
            val t = varint().toInt()
            return (t ushr 3) to (t and 7)
        }

        fun varint(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                require(pos < end && shift < 64) { "Malformed model file" }
                val byte = b[pos++].toInt() and 0xFF
                result = result or ((byte and 0x7F).toLong() shl shift)
                if (byte and 0x80 == 0) return result
                shift += 7
            }
        }

        fun slice(): Reader {
            val len = varint().toInt()
            require(len >= 0 && pos + len <= end) { "Malformed model file" }
            return Reader(b, pos, pos + len).also { pos += len }
        }

        fun string(): String {
            val s = slice()
            return String(b, s.pos, s.end - s.pos, Charsets.UTF_8)
        }

        fun float(): Float {
            require(pos + 4 <= end) { "Malformed model file" }
            return ByteBuffer.wrap(b, pos, 4).order(ByteOrder.LITTLE_ENDIAN).float.also { pos += 4 }
        }

        fun skip(wire: Int) {
            when (wire) {
                0 -> varint()
                1 -> { require(pos + 8 <= end) { "Malformed model file" }; pos += 8 }
                2 -> slice()
                5 -> { require(pos + 4 <= end) { "Malformed model file" }; pos += 4 }
                else -> throw IllegalArgumentException("Malformed model file")
            }
        }
    }
}

/**
 * Splits a phrase into the model's tokens the way sentencepiece's unigram model does: the text gets the word
 * marker "▁" before each word, then the split with the highest total piece score wins (Viterbi). Returns null
 * when the phrase is empty or contains a character no piece covers, so it can never reach the native spotter.
 */
class UnigramTokenizer(pieces: List<SentencePiece>) {
    private val scores: Map<String, Float> = pieces.filter { it.type == SentencePiece.NORMAL }.associate { it.text to it.score }
    private val maxLen = scores.keys.maxOfOrNull { it.length } ?: 0

    fun encode(phrase: String): List<String>? {
        val words = phrase.trim().uppercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        val s = words.joinToString("") { "▁$it" }
        val n = s.length
        val best = DoubleArray(n + 1) { Double.NEGATIVE_INFINITY }
        val from = IntArray(n + 1) { -1 }
        best[0] = 0.0
        for (end in 1..n) {
            for (start in maxOf(0, end - maxLen) until end) {
                if (best[start] == Double.NEGATIVE_INFINITY) continue
                val score = scores[s.substring(start, end)] ?: continue
                val total = best[start] + score
                if (total > best[end]) {
                    best[end] = total
                    from[end] = start
                }
            }
        }
        if (from[n] < 0) return null
        val tokens = ArrayDeque<String>()
        var end = n
        while (end > 0) {
            val start = from[end]
            tokens.addFirst(s.substring(start, end))
            end = start
        }
        return tokens.toList()
    }
}
