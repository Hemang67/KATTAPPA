package com.kattappa.assistant.integration.contacts

import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ContactPickerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val picked = "content://com.android.contacts/data/phones/42".toUri()

    private fun row(key: String?, name: String?, number: String?) = mapOf<String, Any?>(
        Phone.LOOKUP_KEY to key,
        Phone.DISPLAY_NAME to name,
        Phone.NUMBER to number,
        Phone.TYPE to Phone.TYPE_MOBILE,
        Phone.LABEL to null,
        Phone.IS_SUPER_PRIMARY to 0,
    )

    @Before fun setUp() {
        FakeContactsProvider.phoneRows = emptyList()
        Robolectric.buildContentProvider(FakeContactsProvider::class.java).create(ContactsContract.AUTHORITY)
    }

    @Test fun pickIntent_choosesAPhoneNumber() {
        val intent = ContactPicker.pickIntent()
        assertThat(intent.action).isEqualTo(Intent.ACTION_PICK)
        assertThat(intent.data).isEqualTo(Phone.CONTENT_URI)
    }

    @Test fun read_returnsTheLookupKeyNameAndNumber() {
        FakeContactsProvider.phoneRows = listOf(row("k-papa", " Papa ", " 98765 43210 "))
        assertThat(ContactPicker.read(context, picked)).isEqualTo(PickedContact("k-papa", "Papa", "98765 43210"))
    }

    @Test fun read_ofAnIncompleteRow_isNull() {
        FakeContactsProvider.phoneRows = listOf(row(null, "Papa", "98765 43210"))
        assertThat(ContactPicker.read(context, picked)).isNull()
        FakeContactsProvider.phoneRows = listOf(row("k", "", "98765 43210"))
        assertThat(ContactPicker.read(context, picked)).isNull()
        FakeContactsProvider.phoneRows = listOf(row("k", "Papa", null))
        assertThat(ContactPicker.read(context, picked)).isNull()
    }

    @Test fun read_withNothingThere_isNull() {
        assertThat(ContactPicker.read(context, picked)).isNull()
    }
}
