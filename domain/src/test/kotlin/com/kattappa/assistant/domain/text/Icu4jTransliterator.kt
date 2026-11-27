package com.kattappa.assistant.domain.text

import com.ibm.icu.text.Transliterator as IcuTransliterator

/** JVM stand-in for Android's ICU transliterator, used by unit tests. */
object Icu4jTransliterator : Transliterator {
    private val icu: IcuTransliterator =
        IcuTransliterator.getInstance("Devanagari-Latin; Gujarati-Latin; Latin-ASCII; Lower")

    override fun toLatin(text: String): String = icu.transliterate(text)
}
