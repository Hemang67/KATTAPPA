package com.kattappa.assistant.domain.text

import java.text.Normalizer

/**
 * Makes recognised text comparable across the small spelling differences speech recognisers
 * produce in English, Hindi and Gujarati.
 */
object TextNormalizer {
    private val PUNCTUATION = Regex("""[.,!?;:'"’‘“”।॥()\-]""")
    private val SPACES = Regex("""\s+""")
    private val DIGIT_GROUPS = Regex("""(?<=\d) (?=\d)""")

    fun normalize(s: String): String {
        val sb = StringBuilder()
        for (ch in Normalizer.normalize(s, Normalizer.Form.NFC).lowercase()) {
            when (ch) {
                in '०'..'९' -> sb.append('0' + (ch - '०'))
                in '૦'..'૯' -> sb.append('0' + (ch - '૦'))
                '़', '઼' -> Unit // nukta
                'ँ' -> sb.append('ं') // Devanagari chandrabindu → anusvara
                'ઁ' -> sb.append('ં') // Gujarati chandrabindu → anusvara
                else -> sb.append(ch)
            }
        }
        val cleaned = PUNCTUATION.replace(Normalizer.normalize(sb, Normalizer.Form.NFC), " ")
        val collapsed = SPACES.replace(cleaned, " ").trim()
        return DIGIT_GROUPS.replace(collapsed, "")
    }

    /** 1.0 = identical after normalising; 0.0 = nothing in common (Levenshtein-based). */
    fun similarity(a: String, b: String): Double {
        val x = normalize(a)
        val y = normalize(b)
        val longest = maxOf(x.length, y.length)
        if (longest == 0) return 1.0
        return 1.0 - levenshtein(x, y).toDouble() / longest
    }

    private fun levenshtein(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            }
            previous = current
        }
        return previous[b.length]
    }
}
