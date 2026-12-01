package com.kattappa.assistant.domain.command

import com.kattappa.assistant.domain.text.NameMatcher
import com.kattappa.assistant.domain.text.TextNormalizer

/** One phone number of a contact; [primary] means the owner marked it as the default for that contact. */
data class PhoneNumber(val number: String, val label: String, val primary: Boolean)

data class ContactEntry(
    val lookupKey: String,
    val displayName: String,
    val nicknames: List<String>,
    val numbers: List<PhoneNumber>,
)

interface ContactDirectory {
    fun hasPermission(): Boolean

    /** Contacts that have at least one phone number. Read from the Contacts Provider, never copied. */
    suspend fun contacts(): List<ContactEntry>
}

sealed interface ContactResolution {
    /** One person and one number: safe to act on. */
    data class Found(val contact: ContactEntry, val number: PhoneNumber) : ContactResolution

    /** Several people match the name: ask which. */
    data class ChooseContact(val options: List<ContactEntry>) : ContactResolution

    /** One person with several numbers and no default: ask which number. */
    data class ChooseNumber(val contact: ContactEntry) : ContactResolution

    /** A likely person that must be confirmed. */
    data class Suggest(val spoken: String, val contact: ContactEntry) : ContactResolution

    data class NotFound(val spoken: String) : ContactResolution

    /** READ_CONTACTS is missing: this is not "no such contact". */
    data object NoPermission : ContactResolution
}

/**
 * Turns a spoken name into one contact and one number, never guessing. In order: an alias the
 * owner taught (a relationship like "Papa"), the full name exactly as saved, a nickname, the first name — and only
 * then a close mishearing, which is just a suggestion.
 */
class ContactResolver(
    private val directory: ContactDirectory,
    private val aliases: AliasStore,
    private val matcher: NameMatcher,
) {
    suspend fun resolve(spoken: String): ContactResolution {
        val said = spoken.trim()
        if (!directory.hasPermission()) return ContactResolution.NoPermission
        if (TextNormalizer.normalize(said).isEmpty()) return ContactResolution.NotFound("")
        val contacts = directory.contacts()

        // 1. A name the owner taught ("Papa" is this person, optionally this number).
        aliases.contactAliases().firstOrNull { matcher.exact(said, it.alias) }?.let { alias ->
            val saved = alias.phoneNumber?.let { e164India(it) ?: it }
            val contact = contacts.firstOrNull { it.lookupKey == alias.lookupKey }
            when {
                contact != null && saved != null -> return ContactResolution.Found(contact, numberMatching(contact, saved))
                contact != null -> return numberFor(contact)
                saved != null -> {
                    val number = PhoneNumber(saved, "", primary = false)
                    return ContactResolution.Found(ContactEntry(alias.lookupKey, alias.displayName, emptyList(), listOf(number)), number)
                }
            }
        }

        // 2–4. Exact, from the most to the least specific. The name exactly as saved on the phone comes first, so
        // saying "Harsh" reaches the contact called "Harsh" even when "Harsh Delhi" shares the nickname or first name.
        val tiers: List<(ContactEntry) -> Boolean> = listOf(
            { c -> matcher.exact(said, c.displayName) },
            { c -> c.nicknames.any { matcher.exact(said, it) } },
            { c -> matcher.exact(said, firstName(c)) },
        )
        for (tier in tiers) {
            val hits = contacts.filter(tier)
            if (hits.size == 1) return numberFor(hits.single())
            if (hits.size > 1) return ContactResolution.ChooseContact(hits)
        }

        // 5. A close mishearing: a suggestion, or a choice when several are about equally close.
        val scored = contacts.map { it to bestScore(said, it) }
            .filter { it.second >= THRESHOLD }
            .sortedByDescending { it.second }
        return when {
            scored.isEmpty() -> ContactResolution.NotFound(said)
            scored.size == 1 || scored[0].second - scored[1].second >= MARGIN -> ContactResolution.Suggest(said, scored[0].first)
            else -> ContactResolution.ChooseContact(
                scored.takeWhile { scored[0].second - it.second < MARGIN }.take(MAX_CHOICES).map { it.first },
            )
        }
    }

    /** The number to use for [contact]: its only number, its default, or a question when there are several. */
    fun numberFor(contact: ContactEntry): ContactResolution {
        val numbers = normalisedNumbers(contact)
        val tidy = contact.copy(numbers = numbers)
        val primary = numbers.filter { it.primary }
        return when {
            numbers.isEmpty() -> ContactResolution.NotFound(contact.displayName)
            numbers.size == 1 -> ContactResolution.Found(tidy, numbers.single())
            primary.size == 1 -> ContactResolution.Found(tidy, primary.single())
            else -> ContactResolution.ChooseNumber(tidy)
        }
    }

    /** E.164 where possible, and the same number written two ways counted once. */
    private fun normalisedNumbers(contact: ContactEntry): List<PhoneNumber> =
        contact.numbers
            .map { it.copy(number = e164India(it.number) ?: dialable(it.number)) }
            .groupBy { it.number }
            .map { (_, same) -> same.first().copy(primary = same.any { it.primary }) }

    /** Anything that isn't an Indian mobile keeps only digits and a leading +, so spaces and brackets can't reach the dialler. */
    private fun dialable(raw: String): String = raw.filterIndexed { i, c -> c.isDigit() || (c == '+' && i == 0) }

    private fun numberMatching(contact: ContactEntry, e164: String): PhoneNumber =
        normalisedNumbers(contact).firstOrNull { it.number == e164 } ?: PhoneNumber(e164, "", primary = false)

    private fun firstName(c: ContactEntry): String = c.displayName.trim().substringBefore(' ')

    private fun bestScore(spoken: String, c: ContactEntry): Double =
        (listOf(c.displayName, firstName(c)) + c.nicknames).maxOf { matcher.score(spoken, it) }

    private companion object {
        /** Slightly under 0.85 so a score of exactly 0.85 isn't lost to floating-point rounding. */
        const val THRESHOLD = 0.85 - 1e-9
        const val MARGIN = 0.05
        const val MAX_CHOICES = 3
    }
}
