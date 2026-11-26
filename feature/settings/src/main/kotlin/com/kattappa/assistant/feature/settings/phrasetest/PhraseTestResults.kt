package com.kattappa.assistant.feature.settings.phrasetest

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.PhraseScore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Where phrase-test results go. */
interface PhraseResultWriter {
    fun append(language: AppLanguage, score: PhraseScore)

    /** Path of the current session's file for [language], or null before the first result. */
    fun location(language: AppLanguage): String?
}

/**
 * One CSV per language per session in app-private storage
 * (`files/phrase-tests/<tag>-<yyyyMMdd-HHmm>.csv`); pull it with
 * `adb shell run-as com.kattappa.assistant.debug cat files/phrase-tests/<name>`.
 */
class CsvPhraseResultWriter(
    private val dir: File,
    private val clock: () -> Long = System::currentTimeMillis,
) : PhraseResultWriter {
    private val files = mutableMapOf<AppLanguage, File>()

    @Synchronized
    override fun append(language: AppLanguage, score: PhraseScore) {
        val file = files.getOrPut(language) {
            dir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date(clock()))
            File(dir, "${language.tag}-$stamp.csv").apply { writeText(HEADER + "\n") }
        }
        file.appendText(csvLine(score) + "\n")
    }

    override fun location(language: AppLanguage): String? = files[language]?.path

    private companion object {
        const val HEADER = "expected,heard_1,heard_2,heard_3,exact,similarity"
    }
}

/** expected, up to three alternatives, exact, similarity (3 decimals). Fields with , " or newline are quoted. */
fun csvLine(score: PhraseScore): String {
    val heard = (score.heard + List(3) { "" }).take(3)
    val fields = listOf(score.expected) + heard + listOf(score.exact.toString(), "%.3f".format(Locale.ROOT, score.bestSimilarity))
    return fields.joinToString(",") { field ->
        if (field.any { it == ',' || it == '"' || it == '\n' }) "\"" + field.replace("\"", "\"\"") + "\"" else field
    }
}
