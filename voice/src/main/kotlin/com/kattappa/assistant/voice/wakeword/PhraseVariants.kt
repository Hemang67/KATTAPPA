package com.kattappa.assistant.voice.wakeword

/**
 * The spellings a phrase is listened for under. A made-up word is heard differently by every listener: measured
 * with this model, "Kattappa" comes out as CATAPA, KATAPA, "KATH EVER"... So a phrase is registered with several
 * spellings, all reporting the same label, and the owner's own pronunciation can be tuned on the phone.
 */
object PhraseVariants {
    private const val MAX = 12

    /** How the model was measured to hear "Kattappa" (Windows voices, several tries); the original spelling comes first. */
    private val KATTAPPA = listOf("KATTAPPA", "KATTAPA", "KATAPPA", "KATAPA", "CATAPA", "CATTAPA", "CATAPPA", "CUTAPPA")

    /** [learned] are spellings the model heard from the owner themselves: they come right after the phrase. */
    fun of(phrase: String, learned: List<String> = emptyList()): List<String> {
        val base = tidy(phrase)
        if (base.isEmpty()) return emptyList()
        val words = base.split(' ')
        val variants = mutableListOf(base)
        variants += learned.map(::tidy).filter { it.isNotEmpty() }
        variants += if ("KATTAPPA" in words) {
            KATTAPPA.map { spelling -> words.joinToString(" ") { if (it == "KATTAPPA") spelling else it } }
        } else {
            listOf(collapseDoubledLetters(base))
        }
        return variants.distinct().take(MAX)
    }

    /** Upper case, single spaces, no leading or trailing space: the form phrases are stored and labelled in. */
    fun tidy(phrase: String): String = phrase.trim().uppercase().split(Regex("""\s+""")).filter { it.isNotEmpty() }.joinToString(" ")

    /** "GOOGLE" -> "GOGLE": the model often hears a doubled letter as a single one. */
    private fun collapseDoubledLetters(text: String) = text.replace(Regex("""([A-Z])\1+"""), "$1")
}
