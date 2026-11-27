package com.kattappa.assistant.core.testing

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.command.AppAlias
import com.kattappa.assistant.domain.command.ContactAlias
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** The fake must behave like RoomAliasStore, or tests that use it prove nothing. */
class FakeAliasStoreTest {
    private val papa = ContactAlias("papa", "k1", "Rajesh Patel", "+919876543210")

    @Test fun normalisesOnSave_replacesAndDeletes() = runTest {
        val store = FakeAliasStore()
        store.saveContact(papa.copy(alias = "  Papa "))
        store.saveContact(papa.copy(alias = "PAPA", displayName = "Suresh Patel"))
        assertThat(store.contactAliases().map { it.alias to it.displayName }).containsExactly("papa" to "Suresh Patel")
        store.deleteContact(" Papa")
        assertThat(store.contactAliases()).isEmpty()
    }

    @Test fun appsBehaveTheSame() = runTest {
        val store = FakeAliasStore(apps = listOf(AppAlias("Call", "com.dialer", "Phone")))
        assertThat(store.appAliases().single().alias).isEqualTo("call")
        store.deleteApp("CALL")
        assertThat(store.appAliases()).isEmpty()
    }
}
