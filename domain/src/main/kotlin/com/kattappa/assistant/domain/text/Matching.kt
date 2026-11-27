package com.kattappa.assistant.domain.text

/** Turns Devanagari and Gujarati text into plain Latin letters (Android ICU in the app, ICU4J in tests). */
fun interface Transliterator {
    fun toLatin(text: String): String
}

/**
 * A rough "how it sounds" form of a Latin word, so "WhatsApp", "Whatsapp" and the Devanagari
 * "व्हाट्सएप" can be compared. Deliberately lossy: two names with the same key count as the same name.
 */
object PhoneticKey {
    private val replacements = listOf(
        "wh" to "v", "w" to "v", "ph" to "f", "sh" to "s", "ch" to "c", "th" to "t", "dh" to "d", "bh" to "b",
        "kh" to "k", "gh" to "g", "ck" to "k", "q" to "k", "z" to "j", "ee" to "i", "oo" to "u", "aa" to "a",
    )

    fun of(latin: String): String {
        var s = latin.lowercase().filter { it.isLetterOrDigit() || it == ' ' }
        for ((from, to) in replacements) s = s.replace(from, to)
        return s.split(' ')
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word -> dropFinalA(collapseDoubles(word)) }
    }

    /** The key without vowels (aeiou), except a vowel at the start of the word. */
    fun skeleton(latin: String): String = of(latin).split(' ').joinToString(" ") { word ->
        word.filterIndexed { index, c -> index == 0 || c !in VOWELS }
    }

    private val VOWELS = "aeiou"

    private fun collapseDoubles(word: String): String {
        val sb = StringBuilder()
        for (c in word) if (sb.isEmpty() || sb.last() != c) sb.append(c)
        return sb.toString()
    }

    /** Hindi and Gujarati words end in a silent "a" when written in Latin ("harsa" ≈ "Harsh"). */
    private fun dropFinalA(word: String): String = if (word.length >= 4 && word.endsWith('a')) word.dropLast(1) else word
}

/** Jaro–Winkler similarity, 0 (nothing in common) to 1 (identical); prefix scale 0.1, prefix up to 4. */
fun jaroWinkler(a: String, b: String): Double {
    if (a == b) return 1.0
    if (a.isEmpty() || b.isEmpty()) return 0.0
    val window = (maxOf(a.length, b.length) / 2 - 1).coerceAtLeast(0)
    val matchedA = BooleanArray(a.length)
    val matchedB = BooleanArray(b.length)
    var matches = 0
    for (i in a.indices) {
        val from = (i - window).coerceAtLeast(0)
        val to = (i + window).coerceAtMost(b.length - 1)
        for (j in from..to) {
            if (!matchedB[j] && a[i] == b[j]) {
                matchedA[i] = true
                matchedB[j] = true
                matches++
                break
            }
        }
    }
    if (matches == 0) return 0.0
    var transpositions = 0
    var k = 0
    for (i in a.indices) {
        if (!matchedA[i]) continue
        while (!matchedB[k]) k++
        if (a[i] != b[k]) transpositions++
        k++
    }
    val m = matches.toDouble()
    val jaro = (m / a.length + m / b.length + (m - transpositions / 2.0) / m) / 3.0
    var prefix = 0
    while (prefix < minOf(4, a.length, b.length) && a[prefix] == b[prefix]) prefix++
    return jaro + prefix * 0.1 * (1.0 - jaro)
}

/** Compares a spoken (or typed) name with a name on the phone, across English, Hindi and Gujarati scripts. */
class NameMatcher(private val transliterator: Transliterator) {

    fun key(text: String): String = PhoneticKey.of(transliterator.toLatin(TextNormalizer.normalize(text)))

    /** Same text after normalising, or the same sound. Anything weaker is only a suggestion. */
    fun exact(spoken: String, name: String): Boolean =
        TextNormalizer.normalize(spoken) == TextNormalizer.normalize(name) || key(spoken) == key(name)

    fun score(spoken: String, name: String): Double = jaroWinkler(key(spoken), key(name))
}
