package com.kattappa.assistant.integration.calendar

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract
import android.provider.CalendarContract.Instances
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.CalendarEvent
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Stands in for the Calendar Provider: answers "instances between begin and end" from the rows a test sets. */
class FakeCalendarProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? {
        queries++
        val segments = uri.pathSegments
        // content://com.android.calendar/instances/when/{begin}/{end}
        val windowEnd = segments.last().toLong()
        val windowBegin = segments[segments.size - 2].toLong()
        val columns = projection ?: return null
        val inWindow = rows.filter { (it[Instances.BEGIN] as Long) < windowEnd && (it[Instances.END] as Long) > windowBegin }
        // Like the real provider: ordered by the sort order we asked for (BEGIN ASC).
        val ordered = if (sort?.contains("DESC") == true) inWindow.sortedByDescending { it[Instances.BEGIN] as Long } else inWindow.sortedBy { it[Instances.BEGIN] as Long }
        return MatrixCursor(columns).apply { ordered.forEach { row -> addRow(columns.map { row[it] }) } }
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        var rows: List<Map<String, Any?>> = emptyList()
        var queries = 0
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidCalendarSourceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 11, 28)
    private val now = LocalDateTime.of(2026, 11, 28, 7, 0).atZone(zone).toInstant().toEpochMilli()
    private val source = AndroidCalendarSource(context, clock = { now }, zone = { zone })

    private fun at(hour: Int, minute: Int = 0, date: LocalDate = today) = LocalDateTime.of(date, java.time.LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    private fun row(title: String?, begin: Long, end: Long, allDay: Boolean = false) = mapOf<String, Any?>(
        Instances.TITLE to title,
        Instances.BEGIN to begin,
        Instances.END to end,
        Instances.ALL_DAY to if (allDay) 1 else 0,
    )

    /** All-day events are stored as UTC midnight to UTC midnight of their date. */
    private fun allDayRow(title: String, date: LocalDate) =
        row(title, date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(), date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(), allDay = true)

    @Before fun setUp() {
        FakeCalendarProvider.rows = emptyList()
        FakeCalendarProvider.queries = 0
        Robolectric.buildContentProvider(FakeCalendarProvider::class.java).create(CalendarContract.AUTHORITY)
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CALENDAR)
    }

    @Test fun withoutPermission_isEmpty_andNeverQueries() = runTest {
        shadowOf(context as Application).denyPermissions(Manifest.permission.READ_CALENDAR)
        FakeCalendarProvider.rows = listOf(row("Standup", at(9, 30), at(10)))
        assertThat(source.today()).isEmpty()
        assertThat(FakeCalendarProvider.queries).isEqualTo(0)
    }

    @Test fun returnsOnlyTodaysEvents_earliestFirst() = runTest {
        FakeCalendarProvider.rows = listOf(
            row("Dentist", at(16), at(17)),
            row("Yesterday", at(10, date = today.minusDays(1)), at(11, date = today.minusDays(1))),
            row("Standup", at(9, 30), at(10)),
            row("Tomorrow", at(10, date = today.plusDays(1)), at(11, date = today.plusDays(1))),
        )
        assertThat(source.today().map { it.title }).containsExactly("Standup", "Dentist").inOrder()
    }

    @Test fun carriesTimesAndTheAllDayFlag() = runTest {
        FakeCalendarProvider.rows = listOf(row("Standup", at(9, 30), at(10)))
        assertThat(source.today()).containsExactly(CalendarEvent("Standup", at(9, 30), at(10), allDay = false))
    }

    @Test fun anAllDayEventOfToday_isIncluded_butNotOneOfYesterdayOrTomorrow() = runTest {
        // In India (UTC+5:30) the local day window overlaps the UTC days on both sides of it.
        FakeCalendarProvider.rows = listOf(
            allDayRow("Yesterday holiday", today.minusDays(1)),
            allDayRow("Diwali", today),
            allDayRow("Tomorrow holiday", today.plusDays(1)),
        )
        val events = source.today()
        assertThat(events.map { it.title }).containsExactly("Diwali")
        assertThat(events.single().allDay).isTrue()
    }

    @Test fun anUntitledEvent_isCalledEvent_notBlank() = runTest {
        FakeCalendarProvider.rows = listOf(row(null, at(9), at(10)), row("  ", at(11), at(12)))
        assertThat(source.today().map { it.title }).containsExactly("Event", "Event")
    }

    @Test fun isCappedAtTen() = runTest {
        FakeCalendarProvider.rows = (1..14).map { row("E$it", at(6, it), at(7, it)) }
        assertThat(source.today()).hasSize(10)
    }

    @Test fun anEventAlreadyOverButEarlierToday_isStillListed() = runTest {
        FakeCalendarProvider.rows = listOf(row("Early run", at(5), at(6)))
        assertThat(source.today().map { it.title }).containsExactly("Early run")
    }

    @Test fun permissionRevokedWhileReading_isEmpty_notACrash() = runTest {
        val revoking = AndroidCalendarSource(
            object : android.content.ContextWrapper(context) {
                override fun getContentResolver(): android.content.ContentResolver = throw SecurityException("revoked")
            },
            clock = { now },
            zone = { zone },
        )
        assertThat(revoking.today()).isEmpty()
    }
}
