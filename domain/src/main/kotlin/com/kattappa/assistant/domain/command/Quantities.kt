package com.kattappa.assistant.domain.command

import com.kattappa.assistant.domain.text.TextNormalizer
import java.text.Normalizer

/** Digits, clock times, durations and "the second one" in English, Hindi and Gujarati. */

/** Hindi (०–९) and Gujarati (૦–૯) digits to ASCII; everything else is left alone (":" and "." matter in times). */
private fun asciiDigits(s: String): String = buildString {
    for (ch in Normalizer.normalize(s, Normalizer.Form.NFC)) {
        when (ch) {
            in '०'..'९' -> append('0' + (ch - '०'))
            in '૦'..'૯' -> append('0' + (ch - '૦'))
            else -> append(ch)
        }
    }
}

private val PHONE_RUN = Regex("""\+?\d+""")

/**
 * A spoken phone number: the longest run of 7–13 digits (spoken groups joined, native digits
 * converted), keeping a leading "+". Null when there isn't one.
 */
fun phoneDigits(text: String): String? =
    PHONE_RUN.findAll(TextNormalizer.normalize(text)).map { it.value }
        .filter { it.count(Char::isDigit) in 7..13 }
        .maxByOrNull { it.count(Char::isDigit) }

private val MOBILE_START = '6'..'9'

/** India-first E.164: bare mobiles get +91, "0…" and "91…" are normalised, other countries need "+". Null if it isn't a number. */
fun e164India(raw: String): String? {
    val cleaned = raw.filter { it.isDigit() || it == '+' }
    if (cleaned.startsWith("+")) {
        val digits = cleaned.drop(1)
        return if (digits.all(Char::isDigit) && digits.length in 8..15) cleaned else null
    }
    if (!cleaned.all(Char::isDigit)) return null
    return when {
        cleaned.length == 10 && cleaned[0] in MOBILE_START -> "+91$cleaned"
        cleaned.length == 11 && cleaned[0] == '0' && cleaned[1] in MOBILE_START -> "+91${cleaned.drop(1)}"
        cleaned.length == 12 && cleaned.startsWith("91") && cleaned[2] in MOBILE_START -> "+$cleaned"
        cleaned.length in 7..8 -> cleaned
        else -> null
    }
}

/** Digits separated by spaces, for reading a number back aloud ("+91" is dropped). */
fun spokenDigits(e164OrDigits: String): String =
    e164OrDigits.removePrefix("+91").filter(Char::isDigit).toList().joinToString(" ")

data class ClockTime(val hour: Int, val minute: Int)

private val CLOCK = Regex("""(?<!\d)(\d{1,2})(?:[:. ](\d{2}))?(?!\d)""")
private val AM_WORD = Regex("""(?<![a-z])a\.?m\.?(?![a-z])""")
private val PM_WORD = Regex("""(?<![a-z])p\.?m\.?(?![a-z])""")
private val AM_MARKERS = listOf("सुबह", "સવારે")
private val PM_MARKERS = listOf("शाम", "रात", "दोपहर", "સાંજે", "રાત્રે", "બપોરે")

/** "6 am", "7:30 pm", "शाम 7:30", "સવારે 6": the first time in the text. No marker keeps the hour as spoken (24-hour). */
fun parseClockTime(text: String): ClockTime? {
    val s = asciiDigits(text).lowercase()
    val match = CLOCK.find(s) ?: return null
    val hour = match.groupValues[1].toInt()
    val minute = match.groupValues[2].ifEmpty { "0" }.toInt()
    if (hour !in 0..23 || minute !in 0..59) return null
    val am = AM_WORD.containsMatchIn(s) || AM_MARKERS.any { it in s }
    val pm = PM_WORD.containsMatchIn(s) || PM_MARKERS.any { it in s }
    val resolved = when {
        pm && !am && hour < 12 -> hour + 12
        am && !pm && hour == 12 -> 0
        else -> hour
    }
    return ClockTime(resolved, minute)
}

private val DURATION = Regex(
    """(\d+)\s*(seconds|second|secs|sec|सेकंड|सेकण्ड|સેકન્ડ|minutes|minute|mins|min|मिनट|મિનિટ|મિનીટ|hours|hour|hrs|hr|घंटे|घंटा|કલાક)""",
)

private fun secondsPer(unit: String): Int = when (unit) {
    "seconds", "second", "secs", "sec", "सेकंड", "सेकण्ड", "સેકન્ડ" -> 1
    "minutes", "minute", "mins", "min", "मिनट", "મિનિટ", "મિનીટ" -> 60
    else -> 3600
}

/** "10 minutes", "1 hour 30 minutes", "10 मिनट": parts are summed; a number without a unit is not a duration. */
fun parseDurationSeconds(text: String): Int? {
    val total = DURATION.findAll(asciiDigits(text).lowercase())
        .sumOf { it.groupValues[1].toInt() * secondsPer(it.groupValues[2]) }
    return total.takeIf { it > 0 }
}

private val ORDINALS: Map<String, Int> = buildMap {
    fun add(n: Int, vararg words: String) = words.forEach { put(it, n) }
    add(1, "first", "one", "1", "पहला", "पहले", "पहली", "एक", "પહેલો", "પહેલું", "પહેલી", "એક")
    add(2, "second", "two", "2", "दूसरा", "दूसरे", "दूसरी", "दो", "બીજો", "બીજું", "બીજી", "બે")
    add(3, "third", "three", "3", "तीसरा", "तीन", "ત્રીજો", "ત્રીજું", "ત્રણ")
}

/** "the second one", "दूसरा वाला", "ત્રીજો": the first number or ordinal word in the text, 1-based. */
fun ordinalChoice(text: String): Int? =
    TextNormalizer.normalize(text).split(' ').firstNotNullOfOrNull { ORDINALS[it] }
