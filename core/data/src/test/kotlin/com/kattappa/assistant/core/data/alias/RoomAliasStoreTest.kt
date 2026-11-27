package com.kattappa.assistant.core.data.alias

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.command.AppAlias
import com.kattappa.assistant.domain.command.ContactAlias
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomAliasStoreTest {
    private lateinit var db: AliasDatabase
    private lateinit var store: RoomAliasStore

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AliasDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = RoomAliasStore(db.dao())
    }

    @After fun tearDown() = db.close()

    private val callApp = AppAlias("papa ka phone", "com.google.android.dialer", "Phone")
    private val papa = ContactAlias("papa", "lookup-1", "Rajesh Patel", "+919876543210")

    @Test fun apps_saveAndList() = runTest {
        store.saveApp(callApp)
        assertThat(store.appAliases()).containsExactly(callApp)
    }

    @Test fun contacts_saveAndList() = runTest {
        store.saveContact(papa)
        assertThat(store.contactAliases()).containsExactly(papa)
    }

    @Test fun contactWithoutANumber_isKept() = runTest {
        val noNumber = papa.copy(phoneNumber = null)
        store.saveContact(noNumber)
        assertThat(store.contactAliases()).containsExactly(noNumber)
    }

    @Test fun savingTheSameAliasAgain_replacesIt() = runTest {
        store.saveContact(papa)
        store.saveContact(papa.copy(lookupKey = "lookup-2", displayName = "Suresh Patel"))
        assertThat(store.contactAliases().map { it.displayName }).containsExactly("Suresh Patel")
    }

    @Test fun aliasesAreStoredNormalised() = runTest {
        store.saveContact(papa.copy(alias = "  Papa "))
        assertThat(store.contactAliases().single().alias).isEqualTo("papa")
        store.saveApp(callApp.copy(alias = "Papa Ka PHONE."))
        assertThat(store.appAliases().single().alias).isEqualTo("papa ka phone")
    }

    @Test fun nativeScriptAliases_roundTrip() = runTest {
        store.saveContact(papa.copy(alias = "पापा"))
        store.saveContact(papa.copy(alias = "પપ્પા", lookupKey = "lookup-3"))
        assertThat(store.contactAliases().map { it.alias }).containsExactly("पापा", "પપ્પા")
    }

    @Test fun delete_matchesRegardlessOfCaseAndSpaces() = runTest {
        store.saveContact(papa)
        store.saveApp(callApp)
        store.deleteContact(" PAPA ")
        store.deleteApp("papa ka phone")
        assertThat(store.contactAliases()).isEmpty()
        assertThat(store.appAliases()).isEmpty()
    }

    @Test fun deletingAnUnknownAlias_isHarmless() = runTest {
        store.saveContact(papa)
        store.deleteContact("nobody")
        assertThat(store.contactAliases()).hasSize(1)
    }

    @Test fun changes_emitsAfterAWrite() = runTest {
        val emitted = async(start = CoroutineStart.UNDISPATCHED) { store.changes.first() }
        store.saveContact(papa)
        emitted.await()
    }
}
