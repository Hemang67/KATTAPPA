package com.kattappa.assistant.integration.contacts

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone

/** The person and number the owner chose in the system contact picker. */
data class PickedContact(val lookupKey: String, val displayName: String, val number: String)

/**
 * Android's own contact picker. The system hands back a one-time read grant for just the chosen
 * row, so choosing someone here needs no contacts permission and shows KATTAPPA nothing else.
 */
object ContactPicker {
    fun pickIntent(): Intent = Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)

    fun read(context: Context, picked: Uri): PickedContact? = try {
        context.contentResolver.query(picked, arrayOf(Phone.LOOKUP_KEY, Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use { c ->
            if (!c.moveToFirst()) return null
            val key = c.getString(c.getColumnIndexOrThrow(Phone.LOOKUP_KEY))?.takeIf { it.isNotBlank() } ?: return null
            val name = c.getString(c.getColumnIndexOrThrow(Phone.DISPLAY_NAME))?.trim().orEmpty().ifEmpty { return null }
            val number = c.getString(c.getColumnIndexOrThrow(Phone.NUMBER))?.trim().orEmpty().ifEmpty { return null }
            PickedContact(key, name, number)
        }
    } catch (_: SecurityException) {
        null
    }
}
