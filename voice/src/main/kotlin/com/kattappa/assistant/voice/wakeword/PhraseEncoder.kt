package com.kattappa.assistant.voice.wakeword

import java.io.File

/**
 * Turns a wake phrase into the token sequences the keyword spotter needs, one per spelling the model can say.
 * Done in Kotlin and checked against the model's own token list, because the native spotter ends the whole
 * process on a token it does not know.
 */
class PhraseEncoder(private val tokenizer: UnigramTokenizer, private val known: Set<String>) {

    /** (label, tokens) for every usable spelling; the label is always the phrase as written. Empty when none works. */
    fun encode(phrase: String): List<Pair<String, List<String>>> {
        val label = PhraseVariants.tidy(phrase)
        return PhraseVariants.of(phrase).mapNotNull { spelling ->
            tokenizer.encode(spelling)?.takeIf { tokens -> tokens.all { it in known } }
        }.map { label to it }
    }

    companion object {
        fun load(modelDir: File): PhraseEncoder {
            val tokenizer = UnigramTokenizer(SentencePieceVocab.pieces(File(modelDir, WakeWordModelFiles.BPE_MODEL).readBytes()))
            val known = File(modelDir, WakeWordModelFiles.TOKENS).readLines(Charsets.UTF_8)
                .mapNotNull { line -> line.substringBeforeLast(' ', "").ifEmpty { null } }
                .toSet()
            return PhraseEncoder(tokenizer, known)
        }
    }
}

/** Checks a phrase the owner typed against the real model, once the model is on the phone. */
class ModelPhraseChecker(
    private val encoder: () -> PhraseEncoder,
    private val installed: () -> Boolean,
) : PhraseChecker {
    override fun problem(phrase: String): String? {
        if (PhraseVariants.tidy(phrase).isEmpty()) return "Type a phrase."
        if (!installed()) return null // checked again, against the model, before listening starts
        return if (encoder().encode(phrase).isEmpty()) "“${PhraseVariants.tidy(phrase)}” can't be used as a wake phrase. Use plain English letters." else null
    }
}
