package com.kattappa.assistant.integration.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Instances
import androidx.core.content.ContextCompat
import com.kattappa.assistant.domain.feature.CalendarEvent
import com.kattappa.assistant.domain.feature.CalendarSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Today's events from the phone's Calendar Provider (`READ_CALENDAR`). Nothing is copied or stored: each
 * question reads the provider again. Without the permission it returns nothing and never queries.
 */
class AndroidCalendarSource(
    private val context: Context,
    private val clock: () -> Long,
    private val zone: () -> ZoneId,
) : CalendarSource {

    override suspend fun today(): List<CalendarEvent> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return@withContext emptyList()
        }
        try {
            read()
        } catch (_: SecurityException) {
            emptyList() // permission revoked while reading
        }
    }

    private fun read(): List<CalendarEvent> {
        val zone = zone()
        val today = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()
        val begin = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, begin)
            ContentUris.appendId(it, end)
        }.build()

        val events = mutableListOf<CalendarEvent>()
        context.contentResolver.query(
            uri,
            arrayOf(Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY),
            null,
            null,
            "${Instances.BEGIN} ASC",
        )?.use { c ->
            val title = c.getColumnIndexOrThrow(Instances.TITLE)
            val start = c.getColumnIndexOrThrow(Instances.BEGIN)
            val finish = c.getColumnIndexOrThrow(Instances.END)
            val allDay = c.getColumnIndexOrThrow(Instances.ALL_DAY)
            while (c.moveToNext() && events.size < MAX_EVENTS) {
                val isAllDay = c.getInt(allDay) != 0
                val startMillis = c.getLong(start)
                // All-day events are stored in UTC, so a zone east of UTC would pick up the neighbouring day's.
                if (isAllDay && Instant.ofEpochMilli(startMillis).atZone(ZoneOffset.UTC).toLocalDate() != today) continue
                events += CalendarEvent(
                    title = c.getString(title)?.trim().orEmpty().ifEmpty { "Event" },
                    startMillis = startMillis,
                    endMillis = c.getLong(finish),
                    allDay = isAllDay,
                )
            }
        }
        return events
    }

    private companion object {
        const val MAX_EVENTS = 10
    }
}
