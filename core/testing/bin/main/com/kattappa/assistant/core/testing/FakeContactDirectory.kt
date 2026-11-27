package com.kattappa.assistant.core.testing

import com.kattappa.assistant.domain.command.ContactDirectory
import com.kattappa.assistant.domain.command.ContactEntry

/** A fixed contact list; set [permission] to false to simulate READ_CONTACTS not being granted. */
class FakeContactDirectory(
    var contactList: List<ContactEntry> = emptyList(),
    var permission: Boolean = true,
) : ContactDirectory {
    override fun hasPermission(): Boolean = permission
    override suspend fun contacts(): List<ContactEntry> = contactList
}
