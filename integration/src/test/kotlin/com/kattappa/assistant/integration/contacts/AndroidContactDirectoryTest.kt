package com.kattappa.assistant.integration.contacts

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.command.ContactEntry
import com.kattappa.assistant.domain.command.PhoneNumber
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Stands in for the Contacts Provider: serves whatever rows the test sets. */
class FakeContactsProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? {
        queries++
        // A picked row (".../data/phones/42") is answered like the phone list; check it before plain Data.
        val rows = when {
            uri.toString().startsWith(Phone.CONTENT_URI.toString()) -> phoneRows
            uri == ContactsContract.Data.CONTENT_URI -> nicknameRows
            else -> return null
        }
        val columns = projection ?: return null
        return MatrixCursor(columns).apply { rows.forEach { row -> addRow(columns.map { row[it] }) } }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        var phoneRows: List<Map<String, Any?>> = emptyList()
        var nicknameRows: List<Map<String, Any?>> = emptyList()
        var queries = 0
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidContactDirectoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun phone(key: String, name: String, number: String?, type: Int = Phone.TYPE_MOBILE, label: String? = null, primary: Int = 0) =
        mapOf<String, Any?>(
            Phone.LOOKUP_KEY to key,
            Phone.DISPLAY_NAME to name,
            Phone.NUMBER to number,
            Phone.TYPE to type,
            Phone.LABEL to label,
            Phone.IS_SUPER_PRIMARY to primary,
        )

    @Before fun setUp() {
        FakeContactsProvider.phoneRows = emptyList()
        FakeContactsProvider.nicknameRows = emptyList()
        FakeContactsProvider.queries = 0
        Robolectric.buildContentProvider(FakeContactsProvider::class.java).create(ContactsContract.AUTHORITY)
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CONTACTS)
    }

    @Test fun withoutPermission_saysSo_andReadsNothing() = runTest {
        shadowOf(context as Application).denyPermissions(Manifest.permission.READ_CONTACTS)
        FakeContactsProvider.phoneRows = listOf(phone("k1", "Harsh Patel", "98765 43210"))
        val directory = AndroidContactDirectory(context)
        assertThat(directory.hasPermission()).isFalse()
        assertThat(directory.contacts()).isEmpty()
        assertThat(FakeContactsProvider.queries).isEqualTo(0)
    }

    @Test fun groupsNumbersByContact_withLabelsAndTheDefaultFlag() = runTest {
        FakeContactsProvider.phoneRows = listOf(
            phone("k1", "Harsh Patel", "98765 43210"),
            phone("k2", "Meera Joshi", "98111 22233", Phone.TYPE_MOBILE),
            phone("k2", "Meera Joshi", "022 1234567", Phone.TYPE_WORK, primary = 1),
            phone("k3", "Raj", "98000 00001", Phone.TYPE_CUSTOM, label = "Shop"),
        )
        val contacts = AndroidContactDirectory(context).contacts()
        assertThat(contacts.map { it.displayName }).containsExactly("Harsh Patel", "Meera Joshi", "Raj").inOrder()
        assertThat(contacts[1]).isEqualTo(
            ContactEntry(
                "k2", "Meera Joshi", emptyList(),
                listOf(PhoneNumber("98111 22233", "Mobile", false), PhoneNumber("022 1234567", "Work", true)),
            ),
        )
        assertThat(contacts[2].numbers.single().label).isEqualTo("Shop")
    }

    @Test fun nicknamesAreAttached() = runTest {
        FakeContactsProvider.phoneRows = listOf(phone("k1", "Rajesh Patel", "91234 56789"))
        FakeContactsProvider.nicknameRows = listOf(mapOf(ContactsContract.Data.LOOKUP_KEY to "k1", Nickname.NAME to "Dad"))
        assertThat(AndroidContactDirectory(context).contacts().single().nicknames).containsExactly("Dad")
    }

    @Test fun rowsWithoutANumberOrAName_areSkipped() = runTest {
        FakeContactsProvider.phoneRows = listOf(
            phone("k1", "Harsh Patel", "98765 43210"),
            phone("k2", "No Number", null),
            phone("k3", "  ", "98000 00002"),
            phone("k4", "Blank Number", "   "),
        )
        assertThat(AndroidContactDirectory(context).contacts().map { it.displayName }).containsExactly("Harsh Patel")
    }

    @Test fun readOnce_thenRefreshedWhenContactsChange() = runTest {
        FakeContactsProvider.phoneRows = listOf(phone("k1", "Harsh Patel", "98765 43210"))
        val directory = AndroidContactDirectory(context)
        assertThat(directory.contacts()).hasSize(1)
        val readsAfterFirst = FakeContactsProvider.queries
        assertThat(directory.contacts()).hasSize(1)
        assertThat(FakeContactsProvider.queries).isEqualTo(readsAfterFirst)

        FakeContactsProvider.phoneRows += phone("k2", "Meera Joshi", "98111 22233")
        context.contentResolver.notifyChange(ContactsContract.Contacts.CONTENT_URI, null)
        shadowOf(Looper.getMainLooper()).idle()
        assertThat(directory.contacts().map { it.displayName }).containsExactly("Harsh Patel", "Meera Joshi")
    }

    @Test fun permissionRevokedWhileReading_isHandled() = runTest {
        val directory = AndroidContactDirectory(context)
        shadowOf(context as Application).denyPermissions(Manifest.permission.READ_CONTACTS)
        assertThat(directory.contacts()).isEmpty()
    }
}
