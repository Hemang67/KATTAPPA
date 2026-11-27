package com.kattappa.assistant.domain.command

import com.kattappa.assistant.domain.text.NameMatcher
import com.kattappa.assistant.domain.text.TextNormalizer

/** An app that can be launched. */
data class AppEntry(val label: String, val packageName: String, val activity: String)

/** Roles whose real holder is looked up on the phone instead of matched by name. */
enum class DefaultAppKind { Phone, Messages, Camera }

interface AppCatalog {
    /** Installed, launchable apps. */
    suspend fun apps(): List<AppEntry>

    /** The app currently holding [kind] (default dialer, default SMS app, default camera), if any. */
    suspend fun defaultApp(kind: DefaultAppKind): AppEntry?
}

sealed interface AppResolution {
    /** Exactly one app: safe to launch. */
    data class Found(val app: AppEntry) : AppResolution

    /** Several equally good apps: ask which one. */
    data class Choose(val options: List<AppEntry>) : AppResolution

    /** A likely app that must be confirmed ("I couldn't find Call. Did you mean Phone?"). */
    data class Suggest(val spoken: String, val app: AppEntry) : AppResolution

    data class NotFound(val spoken: String) : AppResolution
}

/**
 * Turns a spoken app name into an installed app, never guessing:
 * 1. an alias the owner taught, 2. an exact match (label, known native spelling, or the same sound)
 * — launched directly, 3. a synonym or a close mishearing — only ever a suggestion or a choice.
 */
class AppResolver(
    private val catalog: AppCatalog,
    private val aliases: AliasStore,
    private val matcher: NameMatcher,
) {
    private val spellingsByLabel: Map<String, List<String>> =
        Lexicon.knownAppSpellings.mapKeys { it.key.lowercase() }

    private val synonyms: Map<String, String> = Lexicon.appSynonyms.mapKeys { TextNormalizer.normalize(it.key) }

    suspend fun resolve(spoken: String): AppResolution {
        val said = spoken.trim()
        if (TextNormalizer.normalize(said).isEmpty()) return AppResolution.NotFound("")
        val apps = catalog.apps()

        // 1. The owner's own name for it.
        aliases.appAliases().firstOrNull { matcher.exact(said, it.alias) }?.let { alias ->
            apps.firstOrNull { it.packageName == alias.packageName }?.let { return AppResolution.Found(it) }
        }

        // 2. Exact. Phone, Messages and Camera mean whichever app holds that role.
        canonicalLabelOf(said)?.let { canonical ->
            defaultFor(canonical)?.let { return AppResolution.Found(it) }
        }
        val exact = apps.filter { app -> matcher.exact(said, app.label) || spellingsOf(app).any { matcher.exact(said, it) } }
        when {
            exact.size == 1 -> return AppResolution.Found(exact.single())
            exact.size > 1 -> return AppResolution.Choose(exact)
        }

        // 3a. A word people use for the app ("call" for Phone): only a suggestion.
        synonyms[TextNormalizer.normalize(said)]?.let { canonical ->
            val target = defaultFor(canonical) ?: apps.firstOrNull { it.label.equals(canonical, ignoreCase = true) }
            if (target != null) return AppResolution.Suggest(said, target)
        }

        // 3b. A close mishearing: a suggestion, or a choice when several are about equally close.
        val scored = apps.map { it to bestScore(said, it) }
            .filter { it.second >= THRESHOLD }
            .sortedByDescending { it.second }
        return when {
            scored.isEmpty() -> AppResolution.NotFound(said)
            scored.size == 1 || scored[0].second - scored[1].second >= MARGIN -> AppResolution.Suggest(said, scored[0].first)
            else -> AppResolution.Choose(scored.takeWhile { scored[0].second - it.second < MARGIN }.take(MAX_CHOICES).map { it.first })
        }
    }

    private fun spellingsOf(app: AppEntry): List<String> = spellingsByLabel[app.label.lowercase()].orEmpty()

    private fun bestScore(spoken: String, app: AppEntry): Double =
        (listOf(app.label) + spellingsOf(app)).maxOf { matcher.score(spoken, it) }

    /** The known-app label ("Phone") the spoken words exactly name, if any. */
    private fun canonicalLabelOf(spoken: String): String? =
        Lexicon.knownAppSpellings.entries.firstOrNull { (label, spellings) ->
            matcher.exact(spoken, label) || spellings.any { matcher.exact(spoken, it) }
        }?.key

    private suspend fun defaultFor(canonicalLabel: String): AppEntry? {
        val kind = when (canonicalLabel) {
            "Phone" -> DefaultAppKind.Phone
            "Messages" -> DefaultAppKind.Messages
            "Camera" -> DefaultAppKind.Camera
            else -> return null
        }
        return catalog.defaultApp(kind)
    }

    private companion object {
        /** Slightly under 0.85 so a score of exactly 0.85 isn't lost to floating-point rounding. */
        const val THRESHOLD = 0.85 - 1e-9
        const val MARGIN = 0.05
        const val MAX_CHOICES = 3
    }
}
