package com.kattappa.assistant.domain

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.AppLanguage.ENGLISH
import com.kattappa.assistant.domain.command.ClockTime
import com.kattappa.assistant.domain.feature.CalendarEvent
import com.kattappa.assistant.domain.feature.NotificationItem
import com.kattappa.assistant.domain.feature.WeatherReport
import com.kattappa.assistant.domain.command.VolumeChange
import org.junit.Test
import java.time.LocalDate

class ActionPhrasesTest {
    private val date = LocalDate.of(2026, 11, 27) // a Friday

    /** Every phrase about actions, with sample arguments. */
    private val all: Map<String, (AppLanguage) -> String> = mapOf(
        "opening" to { l -> Phrases.opening("WhatsApp", l) },
        "appNotFound" to { l -> Phrases.appNotFound("Zorg", l) },
        "didYouMeanApp" to { l -> Phrases.didYouMeanApp("Call", "Phone", l) },
        "whichOne" to { l -> Phrases.whichOne(listOf("Messages", "Messenger"), l) },
        "rememberAlias" to { l -> Phrases.rememberAlias("Call", "Phone", l) },
        "remembered" to { l -> Phrases.remembered(l) },
        "contactNotFound" to { l -> Phrases.contactNotFound("Zorg", l) },
        "didYouMeanContact" to { l -> Phrases.didYouMeanContact("Harsj", "Harsh Patel", l) },
        "contactsPermission" to { l -> Phrases.contactsPermission(l) },
        "whichNumber" to { l -> Phrases.whichNumber("Meera", listOf("Mobile", "Work"), l) },
        "dialerOpen" to { l -> Phrases.dialerOpen("Harsh Patel", l) },
        "confirmCall" to { l -> Phrases.confirmCall("Harsh Patel", l) },
        "calling" to { l -> Phrases.calling("Harsh Patel", l) },
        "confirmNumber" to { l -> Phrases.confirmNumber("9 8 7 6 5 4 3 2 1 0", l) },
        "noCallToRepeat" to { l -> Phrases.noCallToRepeat(l) },
        "callPermission" to { l -> Phrases.callPermission(l) },
        "askBody" to { l -> Phrases.askBody("Harsh", l) },
        "confirmMessage" to { l -> Phrases.confirmMessage("WhatsApp", "Harsh", "I will be late", l) },
        "messageReady" to { l -> Phrases.messageReady("WhatsApp", "Harsh", l) },
        "telegramChooseChat" to { l -> Phrases.telegramChooseChat("Harsh", l) },
        "appNotInstalled" to { l -> Phrases.appNotInstalled("WhatsApp", l) },
        "offerSms" to { l -> Phrases.offerSms("WhatsApp", l) },
        "flashlightOn" to { l -> Phrases.flashlight(true, l) },
        "flashlightOff" to { l -> Phrases.flashlight(false, l) },
        "noFlashlight" to { l -> Phrases.noFlashlight(l) },
        "volumeUp" to { l -> Phrases.volume(VolumeChange.Up, l) },
        "volumeDown" to { l -> Phrases.volume(VolumeChange.Down, l) },
        "volumeMute" to { l -> Phrases.volume(VolumeChange.Mute, l) },
        "alarmSet" to { l -> Phrases.alarmSet(ClockTime(6, 30), l) },
        "timerSet" to { l -> Phrases.timerSet(600, l) },
        "timeNow" to { l -> Phrases.timeNow(ClockTime(18, 30), l) },
        "dateToday" to { l -> Phrases.dateToday(date, l) },
        "languageChanged" to { l -> Phrases.languageChanged(l) },
        "checkingUpdates" to { l -> Phrases.checkingUpdates(l) },
        "questionOffline" to { l -> Phrases.questionOffline(l) },
        "searching" to { l -> Phrases.searching("quantum computing", l) },
        "notUnderstood" to { l -> Phrases.notUnderstood(l) },
        "weatherNow" to { l -> Phrases.weatherNow(report, l) },
        "weatherNoLocation" to { l -> Phrases.weatherNoLocation(l) },
        "weatherUnreachable" to { l -> Phrases.weatherUnreachable(l) },
        "noNotifications" to { l -> Phrases.noNotifications(l) },
        "noNotificationsFrom" to { l -> Phrases.noNotificationsFrom("Harsh", l) },
        "briefingReady" to { l -> Phrases.briefingReady(l) },
        "wakeWordListening" to { l -> Phrases.wakeWordListening(l) },
        "wakeWordStop" to { l -> Phrases.wakeWordStop(l) },
        "calendarEmpty" to { l -> Phrases.calendarEmpty(l) },
        "needUnlock" to { l -> Phrases.needUnlock(l) },
        "cancelled" to { l -> Phrases.cancelled(l) },
        "sayYesOrNo" to { l -> Phrases.sayYesOrNo(l) },
        "failed" to { l -> Phrases.failed(l) },
    )

    private fun hasDevanagari(s: String) = s.any { it in 'ऀ'..'ॿ' }
    private fun hasGujarati(s: String) = s.any { it in '઀'..'૿' }

    @Test fun variantsOfOnePhrase_differ() {
        for (l in AppLanguage.entries) {
            assertThat(setOf(Phrases.flashlight(true, l), Phrases.flashlight(false, l))).hasSize(2)
            assertThat(setOf(Phrases.volume(VolumeChange.Up, l), Phrases.volume(VolumeChange.Down, l), Phrases.volume(VolumeChange.Mute, l))).hasSize(3)
            assertThat(setOf(Phrases.weatherNoLocation(l), Phrases.weatherUnreachable(l))).hasSize(2)
        }
    }

    @Test fun arguments_appearInTheSpokenText() {
        for (l in AppLanguage.entries) {
            assertThat(Phrases.opening("WhatsApp", l)).contains("WhatsApp")
            assertThat(Phrases.appNotFound("Zorg", l)).contains("Zorg")
            assertThat(Phrases.didYouMeanApp("Call", "Phone", l)).contains("Call")
            assertThat(Phrases.didYouMeanApp("Call", "Phone", l)).contains("Phone")
            assertThat(Phrases.didYouMeanContact("Harsj", "Harsh Patel", l)).contains("Harsj")
            assertThat(Phrases.didYouMeanContact("Harsj", "Harsh Patel", l)).contains("Harsh Patel")
            assertThat(Phrases.contactNotFound("Zorg", l)).contains("Zorg")
            assertThat(Phrases.rememberAlias("Call", "Phone", l)).contains("Call")
            assertThat(Phrases.rememberAlias("Call", "Phone", l)).contains("Phone")
            assertThat(Phrases.dialerOpen("Harsh Patel", l)).contains("Harsh Patel")
            assertThat(Phrases.confirmCall("Harsh Patel", l)).contains("Harsh Patel")
            assertThat(Phrases.calling("Harsh Patel", l)).contains("Harsh Patel")
            assertThat(Phrases.confirmNumber("9 8 7 6", l)).contains("9 8 7 6")
            assertThat(Phrases.askBody("Harsh", l)).contains("Harsh")
            assertThat(Phrases.messageReady("WhatsApp", "Harsh", l)).contains("WhatsApp")
            assertThat(Phrases.messageReady("WhatsApp", "Harsh", l)).contains("Harsh")
            assertThat(Phrases.telegramChooseChat("Harsh", l)).contains("Harsh")
            assertThat(Phrases.appNotInstalled("WhatsApp", l)).contains("WhatsApp")
            assertThat(Phrases.offerSms("WhatsApp", l)).contains("WhatsApp")
            assertThat(Phrases.searching("quantum computing", l)).contains("quantum computing")
        }
    }

    @Test fun confirmMessage_readsTheMessageBackExactly() {
        val body = "I'll be home at 5, okay?"
        for (l in AppLanguage.entries) {
            val text = Phrases.confirmMessage("WhatsApp", "Harsh", body, l)
            assertThat(text).contains(body)
            assertThat(text).contains("WhatsApp")
            assertThat(text).contains("Harsh")
        }
    }

    @Test fun lists_areSpokenWithEveryItem() {
        for (l in AppLanguage.entries) {
            val which = Phrases.whichOne(listOf("Messages", "Messenger", "Chat"), l)
            listOf("Messages", "Messenger", "Chat").forEach { assertThat(which).contains(it) }
            val numbers = Phrases.whichNumber("Meera", listOf("Mobile", "Work"), l)
            listOf("Meera", "Mobile", "Work").forEach { assertThat(numbers).contains(it) }
        }
    }

    // ---- exact English wording where the design pins it
    @Test fun english_exactWording() {
        assertThat(Phrases.dialerOpen("Harsh Patel", ENGLISH)).isEqualTo("The dialler is open for Harsh Patel.")
        assertThat(Phrases.opening("WhatsApp", ENGLISH)).isEqualTo("Opening WhatsApp.")
        assertThat(Phrases.didYouMeanApp("Call", "Phone", ENGLISH)).isEqualTo("I couldn't find Call. Did you mean Phone?")
        assertThat(Phrases.notUnderstood(ENGLISH)).isEqualTo("I didn't understand that. You can say \"open WhatsApp\" or \"call Papa\".")
        assertThat(Phrases.questionOffline(ENGLISH)).isEqualTo("I can't answer that offline. Shall I search the web?")
        assertThat(Phrases.cancelled(ENGLISH)).isEqualTo("Cancelled.")
        assertThat(Phrases.sayYesOrNo(ENGLISH)).isEqualTo("Please say yes or no.")
    }

    @Test fun messageReady_neverClaimsTheMessageWasSent() {
        for (l in AppLanguage.entries) {
            val text = Phrases.messageReady("WhatsApp", "Harsh", l).lowercase()
            assertThat(text).doesNotContain("sent")
            assertThat(text).doesNotContain("delivered")
        }
        assertThat(Phrases.messageReady("WhatsApp", "Harsh", ENGLISH)).isEqualTo("WhatsApp is open with your message to Harsh. Tap send.")
    }

    // ---- durations, times and dates
    @Test fun duration_english() {
        assertThat(Phrases.durationText(600, ENGLISH)).isEqualTo("10 minutes")
        assertThat(Phrases.durationText(5400, ENGLISH)).isEqualTo("1 hour 30 minutes")
        assertThat(Phrases.durationText(30, ENGLISH)).isEqualTo("30 seconds")
        assertThat(Phrases.durationText(1, ENGLISH)).isEqualTo("1 second")
        assertThat(Phrases.durationText(3600, ENGLISH)).isEqualTo("1 hour")
        assertThat(Phrases.durationText(3661, ENGLISH)).isEqualTo("1 hour 1 minute 1 second")
    }

    @Test fun timer_andAlarm_sayWhatTheyAreDoing_notThatItIsDone() {
        assertThat(Phrases.timerSet(600, ENGLISH)).isEqualTo("Setting a timer for 10 minutes.")
        assertThat(Phrases.alarmSet(ClockTime(6, 0), ENGLISH)).isEqualTo("Setting an alarm for 6:00 AM.")
        assertThat(Phrases.alarmSet(ClockTime(18, 30), ENGLISH)).isEqualTo("Setting an alarm for 6:30 PM.")
    }

    @Test fun clockTime_english_twelveHour() {
        assertThat(Phrases.timeNow(ClockTime(18, 30), ENGLISH)).isEqualTo("It's 6:30 PM.")
        assertThat(Phrases.timeNow(ClockTime(0, 5), ENGLISH)).isEqualTo("It's 12:05 AM.")
        assertThat(Phrases.timeNow(ClockTime(12, 0), ENGLISH)).isEqualTo("It's 12:00 PM.")
        assertThat(Phrases.timeNow(ClockTime(9, 7), ENGLISH)).isEqualTo("It's 9:07 AM.")
    }

    private val report = WeatherReport(31, 33, 0, 34, 24, 10, "Ahmedabad")

    @Test fun weatherNow_english_readsTheWholeReport() {
        assertThat(Phrases.weatherNow(report, AppLanguage.ENGLISH)).isEqualTo(
            "In Ahmedabad it is 31 degrees and clear. Feels like 33. Today's high is 34, low 24, with a 10 percent chance of rain.",
        )
    }

    @Test fun weatherNow_containsThePlaceAndTemperature_inEveryLanguage() {
        for (l in AppLanguage.entries) {
            val text = Phrases.weatherNow(report, l)
            assertThat(text).contains("Ahmedabad")
            assertThat(text).contains("31")
        }
    }

    @Test fun weatherCondition_english_clear() = assertThat(Phrases.weatherCondition(0, AppLanguage.ENGLISH)).isEqualTo("clear")

    @Test fun weatherCondition_everyWmoCode_hasAPhraseInEveryLanguage() {
        val codes = listOf(0, 1, 2, 3, 45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99)
        for (code in codes) for (l in AppLanguage.entries) assertThat(Phrases.weatherCondition(code, l)).isNotEmpty()
    }

    @Test fun weatherCondition_unknownCode_isNeutral_notBlank() {
        for (l in AppLanguage.entries) assertThat(Phrases.weatherCondition(1234, l)).isNotEmpty()
    }

    private val utc = java.time.ZoneOffset.UTC
    private fun at(hour: Int, minute: Int) = java.time.LocalDateTime.of(2026, 11, 28, hour, minute).toInstant(utc).toEpochMilli()
    private fun event(title: String, hour: Int, minute: Int, allDay: Boolean = false) =
        CalendarEvent(title, at(hour, minute), at(hour + 1, minute), allDay)

    @Test fun calendarToday_english_twoEvents() {
        val text = Phrases.calendarToday(listOf(event("Standup", 9, 30), event("Dentist", 16, 0)), AppLanguage.ENGLISH, utc)
        assertThat(text).isEqualTo("You have 2 events today. Standup at 9:30 AM, then Dentist at 4 PM.")
    }

    @Test fun calendarToday_english_oneEvent() {
        assertThat(Phrases.calendarToday(listOf(event("Standup", 9, 30)), AppLanguage.ENGLISH, utc))
            .isEqualTo("You have 1 event today: Standup at 9:30 AM.")
    }

    @Test fun calendarToday_allDayEventsSayAllDay() {
        val text = Phrases.calendarToday(listOf(event("Diwali", 0, 0, allDay = true)), AppLanguage.ENGLISH, utc)
        assertThat(text).contains("Diwali all day")
        assertThat(text).doesNotContain("AM")
    }

    @Test fun calendarToday_manyEvents_readsFiveThenCountsTheRest() {
        val many = (1..8).map { event("E$it", 8 + it, 0) }
        val text = Phrases.calendarToday(many, AppLanguage.ENGLISH, utc)
        assertThat(text).contains("You have 8 events today.")
        assertThat(text).contains("E5")
        assertThat(text).doesNotContain("E6")
        assertThat(text).contains("and 3 more")
    }

    private fun note(app: String, sender: String?, text: String, at: Long = 0) = NotificationItem(app, sender, text, at)

    @Test fun notificationsSummary_english_countsPerApp_mostRecentAppFirst() {
        val items = listOf(note("WhatsApp", "Harsh", "hi"), note("Gmail", null, "Invoice"), note("WhatsApp", "Meera", "ok"))
        assertThat(Phrases.notificationsSummary(items, AppLanguage.ENGLISH)).isEqualTo("You have 3 notifications: 2 from WhatsApp, 1 from Gmail.")
    }

    @Test fun notificationsSummary_oneNotification() {
        assertThat(Phrases.notificationsSummary(listOf(note("Gmail", null, "x")), AppLanguage.ENGLISH))
            .isEqualTo("You have 1 notification, from Gmail.")
    }

    @Test fun notificationsSummary_everyLanguage_nameTheAppsAndCount() {
        val items = listOf(note("WhatsApp", "Harsh", "hi"), note("Gmail", null, "x"), note("WhatsApp", "Meera", "ok"))
        for (l in AppLanguage.entries) {
            val text = Phrases.notificationsSummary(items, l)
            assertThat(text).contains("WhatsApp")
            assertThat(text).contains("Gmail")
            assertThat(text).contains("3")
        }
    }

    @Test fun notificationsSummary_manyApps_namesFiveThenCountsTheOthers() {
        val items = (1..8).map { note("App$it", null, "x") }
        val text = Phrases.notificationsSummary(items, AppLanguage.ENGLISH)
        assertThat(text).contains("App5")
        assertThat(text).doesNotContain("App6")
        assertThat(text).contains("3 more apps")
    }

    @Test fun notificationsFrom_english_readsTheLatestTexts() {
        assertThat(Phrases.notificationsFrom("Harsh", listOf("Are you coming?", "I am outside."), AppLanguage.ENGLISH))
            .isEqualTo("From Harsh: Are you coming? I am outside.")
    }

    @Test fun notificationsFrom_everyLanguage_containsNameAndText() {
        for (l in AppLanguage.entries) {
            val text = Phrases.notificationsFrom("Harsh", listOf("Are you coming?"), l)
            assertThat(text).contains("Harsh")
            assertThat(text).contains("Are you coming?")
        }
    }
}
