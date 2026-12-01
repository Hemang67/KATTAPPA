package com.kattappa.assistant.domain.feature

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.testing.FakeFeatures
import com.kattappa.assistant.core.testing.fakeFeatures
import com.kattappa.assistant.core.testing.sampleWeather
import com.kattappa.assistant.domain.Phrases
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class BriefingBuilderTest {
    private val date = LocalDate.of(2026, 11, 28)
    private fun builder(f: FakeFeatures) = BriefingBuilder(f.services, today = { LocalDateTime.of(date, java.time.LocalTime.of(8, 0)) }, zone = ZoneOffset.UTC)

    private val standup = CalendarEvent(
        "Standup",
        LocalDateTime.of(2026, 11, 28, 9, 30).toInstant(ZoneOffset.UTC).toEpochMilli(),
        LocalDateTime.of(2026, 11, 28, 10, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        false,
    )
    private val mail = NotificationItem("Gmail", null, "Invoice", 1)

    private fun allOn(): FakeFeatures = fakeFeatures(AssistantFeature.Weather, AssistantFeature.Calendar, AssistantFeature.Notifications).also {
        it.weather.result = WeatherResult.Ok(sampleWeather())
        it.calendar.events = listOf(standup)
        it.notifications.items = listOf(mail)
    }

    private suspend fun FakeFeatures.text(l: AppLanguage = AppLanguage.ENGLISH) = builder(this).build(l)

    @Test fun dateAlwaysFirst() = runTest {
        val f = allOn()
        assertThat(f.text()).startsWith(Phrases.briefingIntro(date, AppLanguage.ENGLISH))
    }

    @Test fun allSourcesEnabled_includesWeatherCalendarNotifications_inThatOrder() = runTest {
        val text = allOn().text()
        val weather = text.indexOf("Ahmedabad")
        val calendar = text.indexOf("Standup")
        val notifications = text.indexOf("1 notification")
        assertThat(weather).isGreaterThan(0)
        assertThat(calendar).isGreaterThan(weather)
        assertThat(notifications).isGreaterThan(calendar)
        assertThat(text).doesNotContain("skipped")
    }

    @Test fun locked_givesDateAndWeather_namesCalendarAndNotificationsAsSkippedLocked() = runTest {
        val f = allOn().also { it.lock.locked = true }
        val text = f.text()
        assertThat(text).contains("Ahmedabad")
        assertThat(text).doesNotContain("Standup")
        assertThat(text).doesNotContain("Invoice")
        assertThat(text).contains(Phrases.briefingSkipped(BriefingSource.Calendar, SkipReason.Locked, AppLanguage.ENGLISH))
        assertThat(text).contains(Phrases.briefingSkipped(BriefingSource.Notifications, SkipReason.Locked, AppLanguage.ENGLISH))
        assertThat(f.calendar.calls).isEqualTo(0)
        assertThat(f.notifications.calls).isEqualTo(0)
    }

    @Test fun weatherUnreachable_isSkippedWithFailedReason() = runTest {
        val f = allOn().also { it.weather.result = WeatherResult.Unreachable }
        val text = f.text()
        assertThat(text).contains(Phrases.briefingSkipped(BriefingSource.Weather, SkipReason.Failed, AppLanguage.ENGLISH))
        assertThat(text).doesNotContain("degrees")
    }

    @Test fun noSavedPlace_isSkippedWithFailedReason() = runTest {
        val f = allOn().also { it.weather.result = WeatherResult.NoLocation }
        assertThat(f.text()).contains(Phrases.briefingSkipped(BriefingSource.Weather, SkipReason.Failed, AppLanguage.ENGLISH))
    }

    @Test fun everySourceOff_stillSpeaksTheDate_andNamesEachSkip() = runTest {
        val f = fakeFeatures()
        val text = f.text()
        assertThat(text).startsWith(Phrases.briefingIntro(date, AppLanguage.ENGLISH))
        for (source in BriefingSource.entries) assertThat(text).contains(Phrases.briefingSkipped(source, SkipReason.Off, AppLanguage.ENGLISH))
        assertThat(text).doesNotContain("all clear")
    }

    @Test fun onlySelectedSources_areUsed() = runTest {
        val f = allOn().also { it.briefingSources.retainAll(setOf(BriefingSource.Weather)) }
        val text = f.text()
        assertThat(text).contains("Ahmedabad")
        assertThat(f.calendar.calls).isEqualTo(0)
        assertThat(f.notifications.calls).isEqualTo(0)
        assertThat(text).doesNotContain("calendar")
        assertThat(text).doesNotContain("notification")
    }

    @Test fun noSourcesSelected_isJustTheDate() = runTest {
        val f = allOn().also { it.briefingSources.clear() }
        assertThat(f.text()).isEqualTo(Phrases.briefingIntro(date, AppLanguage.ENGLISH))
    }

    @Test fun nothingIsSpoken_thatWasNotFetched() = runTest {
        val f = allOn().also { it.on.remove(AssistantFeature.Weather) }
        val text = f.text()
        assertThat(f.weather.calls).isEqualTo(0)
        assertThat(text).doesNotContain("Ahmedabad")
    }

    @Test fun aSwitchedOnFeatureWhosePermissionIsGone_isSkippedAsOff() = runTest {
        val f = allOn().also { it.requirementMet = { feature -> feature != AssistantFeature.Calendar } }
        val text = f.text()
        assertThat(f.calendar.calls).isEqualTo(0)
        assertThat(text).contains(Phrases.briefingSkipped(BriefingSource.Calendar, SkipReason.Off, AppLanguage.ENGLISH))
    }

    @Test fun calendarWithNoEvents_isAnAnswer_notASkip() = runTest {
        val f = allOn().also { it.calendar.events = emptyList() }
        val text = f.text()
        assertThat(text).contains(Phrases.calendarEmpty(AppLanguage.ENGLISH))
        assertThat(text).doesNotContain("skipped")
    }

    @Test fun hindiAndGujarati_areBuiltInTheirOwnLanguage() = runTest {
        for (l in listOf(AppLanguage.ENGLISH, AppLanguage.ENGLISH)) {
            val f = allOn()
            val text = f.text(l)
            assertThat(text).startsWith(Phrases.briefingIntro(date, l))
            assertThat(text).contains("Ahmedabad")
            assertThat(text).contains("Standup")
            val skippedText = fakeFeatures().text(l)
            assertThat(skippedText).contains(Phrases.briefingSkipped(BriefingSource.Calendar, SkipReason.Off, l))
        }
    }


    @Test fun explicitSources_beatTheOwnersChoice_andLeaveTheOthersUnread() = runTest {
        val f = allOn()
        val text = builder(f).build(AppLanguage.ENGLISH, sources = setOf(BriefingSource.Weather, BriefingSource.Calendar))
        assertThat(text).contains("Ahmedabad")
        assertThat(text).contains("Standup")
        assertThat(text).doesNotContain("Invoice")
        assertThat(f.notifications.calls).isEqualTo(0)
    }
}
