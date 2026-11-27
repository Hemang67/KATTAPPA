package com.kattappa.assistant.integration.text

import com.kattappa.assistant.domain.text.Transliterator
import android.icu.text.Transliterator as IcuTransliterator

/** Android's built-in ICU: Devanagari and Gujarati to plain lowercase Latin. */
class IcuTransliterator : Transliterator {
    private val icu: IcuTransliterator by lazy {
        IcuTransliterator.getInstance("Devanagari-Latin; Gujarati-Latin; Latin-ASCII; Lower")
    }

    override fun toLatin(text: String): String = icu.transliterate(text)
}
