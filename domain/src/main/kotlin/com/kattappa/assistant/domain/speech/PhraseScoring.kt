package com.kattappa.assistant.domain.speech

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.text.TextNormalizer

/** How well one spoken phrase was recognised. */
data class PhraseScore(val expected: String, val heard: List<String>, val exact: Boolean, val bestSimilarity: Double)

data class PhraseTestSummary(val language: AppLanguage, val attempted: Int, val exact: Int, val meanSimilarity: Double)

/** Exact = any alternative equals the phrase after normalising; similarity = best across alternatives. */
fun score(expected: String, heard: List<String>): PhraseScore {
    val target = TextNormalizer.normalize(expected)
    return PhraseScore(
        expected = expected,
        heard = heard,
        exact = heard.any { TextNormalizer.normalize(it) == target },
        bestSimilarity = heard.maxOfOrNull { TextNormalizer.similarity(expected, it) } ?: 0.0,
    )
}

fun summarize(language: AppLanguage, scores: List<PhraseScore>): PhraseTestSummary = PhraseTestSummary(
    language = language,
    attempted = scores.size,
    exact = scores.count { it.exact },
    meanSimilarity = if (scores.isEmpty()) 0.0 else scores.sumOf { it.bestSimilarity } / scores.size,
)
