package com.kattappa.assistant.core.testing

import com.kattappa.assistant.domain.command.AliasStore
import com.kattappa.assistant.domain.command.AppAlias
import com.kattappa.assistant.domain.command.ContactAlias
import com.kattappa.assistant.domain.command.normalizeAlias
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/** In-memory [AliasStore] with the same rules as the Room one (normalised keys, replace on save). */
class FakeAliasStore(apps: List<AppAlias> = emptyList(), contacts: List<ContactAlias> = emptyList()) : AliasStore {
    private val appMap = linkedMapOf<String, AppAlias>()
    private val contactMap = linkedMapOf<String, ContactAlias>()
    private val changed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    init {
        apps.forEach { appMap[normalizeAlias(it.alias)] = it.copy(alias = normalizeAlias(it.alias)) }
        contacts.forEach { contactMap[normalizeAlias(it.alias)] = it.copy(alias = normalizeAlias(it.alias)) }
    }

    override val changes: Flow<Unit> = changed

    override suspend fun appAliases(): List<AppAlias> = appMap.values.sortedBy { it.alias }
    override suspend fun contactAliases(): List<ContactAlias> = contactMap.values.sortedBy { it.alias }

    override suspend fun saveApp(a: AppAlias) {
        val key = normalizeAlias(a.alias)
        appMap[key] = a.copy(alias = key)
        changed.tryEmit(Unit)
    }

    override suspend fun saveContact(c: ContactAlias) {
        val key = normalizeAlias(c.alias)
        contactMap[key] = c.copy(alias = key)
        changed.tryEmit(Unit)
    }

    override suspend fun deleteApp(alias: String) {
        appMap.remove(normalizeAlias(alias))
        changed.tryEmit(Unit)
    }

    override suspend fun deleteContact(alias: String) {
        contactMap.remove(normalizeAlias(alias))
        changed.tryEmit(Unit)
    }
}
