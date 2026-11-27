package com.kattappa.assistant.domain.command

import com.kattappa.assistant.domain.text.TextNormalizer
import kotlinx.coroutines.flow.Flow

/** "papa ka phone" means the Phone app. [alias] is stored normalised. */
data class AppAlias(val alias: String, val packageName: String, val label: String)

/**
 * "Papa" means this contact. Only the contact's lookup key (and optionally the chosen number) is
 * kept: the contact list itself is never copied (design spec §6.5). [alias] is stored normalised.
 */
data class ContactAlias(val alias: String, val lookupKey: String, val displayName: String, val phoneNumber: String?)

/** Names the owner taught KATTAPPA. Implementations normalise aliases with [normalizeAlias]. */
interface AliasStore {
    suspend fun appAliases(): List<AppAlias>
    suspend fun contactAliases(): List<ContactAlias>
    suspend fun saveApp(a: AppAlias)
    suspend fun saveContact(c: ContactAlias)
    suspend fun deleteApp(alias: String)
    suspend fun deleteContact(alias: String)

    /** Emits after every write, so cached lookups can refresh. */
    val changes: Flow<Unit>
}

/** The one way aliases are normalised, so saving "  Papa " and looking up "papa" agree. */
fun normalizeAlias(alias: String): String = TextNormalizer.normalize(alias)
