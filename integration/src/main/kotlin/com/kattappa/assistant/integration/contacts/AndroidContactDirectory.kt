package com.kattappa.assistant.integration.contacts

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Nickname
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.core.content.ContextCompat
import com.kattappa.assistant.domain.command.ContactDirectory
import com.kattappa.assistant.domain.command.ContactEntry
import com.kattappa.assistant.domain.command.PhoneNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads people and numbers from Android's Contacts Provider (design spec §6.5: the provider stays
 * the source of truth, nothing is copied into a database). The result is kept in memory and
 * dropped whenever Contacts changes.
 */
class AndroidContactDirectory(private val context: Context) : ContactDirectory {

    @Volatile private var cache: List<ContactEntry>? = null
    @Volatile private var observing = false

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            cache = null
        }
    }

    override fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    override suspend fun contacts(): List<ContactEntry> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        cache?.let { return@withContext it }
        observeChanges()
        try {
            load().also { cache = it }
        } catch (_: SecurityException) {
            emptyList() // permission revoked while reading
        }
    }

    private fun observeChanges() {
        if (observing) return
        observing = true
        context.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
    }

    private fun load(): List<ContactEntry> {
        val names = linkedMapOf<String, String>()
        val numbers = mutableMapOf<String, MutableList<PhoneNumber>>()
        val resolver = context.contentResolver

        resolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.LOOKUP_KEY, Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE, Phone.LABEL, Phone.IS_SUPER_PRIMARY),
            null,
            null,
            "${Phone.DISPLAY_NAME} COLLATE NOCASE ASC",
        )?.use { c ->
            val key = c.getColumnIndexOrThrow(Phone.LOOKUP_KEY)
            val name = c.getColumnIndexOrThrow(Phone.DISPLAY_NAME)
            val number = c.getColumnIndexOrThrow(Phone.NUMBER)
            val type = c.getColumnIndexOrThrow(Phone.TYPE)
            val label = c.getColumnIndexOrThrow(Phone.LABEL)
            val primary = c.getColumnIndexOrThrow(Phone.IS_SUPER_PRIMARY)
            while (c.moveToNext()) {
                val lookup = c.getString(key)?.takeIf { it.isNotBlank() } ?: continue
                val display = c.getString(name)?.trim().orEmpty()
                val value = c.getString(number)?.trim().orEmpty()
                if (display.isEmpty() || value.isEmpty()) continue
                names.putIfAbsent(lookup, display)
                val typeLabel = Phone.getTypeLabel(context.resources, c.getInt(type), c.getString(label)).toString()
                numbers.getOrPut(lookup) { mutableListOf() } += PhoneNumber(value, typeLabel, c.getInt(primary) != 0)
            }
        }

        val nicknames = mutableMapOf<String, MutableList<String>>()
        resolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.LOOKUP_KEY, Nickname.NAME),
            "${ContactsContract.Data.MIMETYPE} = ?",
            arrayOf(Nickname.CONTENT_ITEM_TYPE),
            null,
        )?.use { c ->
            val key = c.getColumnIndexOrThrow(ContactsContract.Data.LOOKUP_KEY)
            val nick = c.getColumnIndexOrThrow(Nickname.NAME)
            while (c.moveToNext()) {
                val lookup = c.getString(key) ?: continue
                val value = c.getString(nick)?.trim().orEmpty()
                if (value.isNotEmpty()) nicknames.getOrPut(lookup) { mutableListOf() } += value
            }
        }

        return names.map { (lookup, display) ->
            ContactEntry(lookup, display, nicknames[lookup].orEmpty(), numbers[lookup].orEmpty())
        }
    }
}
