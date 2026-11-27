package com.kattappa.assistant.core.data.alias

import com.kattappa.assistant.domain.command.AliasStore
import com.kattappa.assistant.domain.command.AppAlias
import com.kattappa.assistant.domain.command.ContactAlias
import com.kattappa.assistant.domain.command.normalizeAlias
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

class RoomAliasStore(private val dao: AliasDao) : AliasStore {
    private val changed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changes: Flow<Unit> = changed

    override suspend fun appAliases(): List<AppAlias> = dao.apps().map { AppAlias(it.alias, it.packageName, it.label) }

    override suspend fun contactAliases(): List<ContactAlias> =
        dao.contacts().map { ContactAlias(it.alias, it.lookupKey, it.displayName, it.phoneNumber) }

    override suspend fun saveApp(a: AppAlias) {
        dao.upsert(AppAliasEntity(normalizeAlias(a.alias), a.packageName, a.label))
        changed.tryEmit(Unit)
    }

    override suspend fun saveContact(c: ContactAlias) {
        dao.upsert(ContactAliasEntity(normalizeAlias(c.alias), c.lookupKey, c.displayName, c.phoneNumber))
        changed.tryEmit(Unit)
    }

    override suspend fun deleteApp(alias: String) {
        dao.deleteApp(normalizeAlias(alias))
        changed.tryEmit(Unit)
    }

    override suspend fun deleteContact(alias: String) {
        dao.deleteContact(normalizeAlias(alias))
        changed.tryEmit(Unit)
    }
}
