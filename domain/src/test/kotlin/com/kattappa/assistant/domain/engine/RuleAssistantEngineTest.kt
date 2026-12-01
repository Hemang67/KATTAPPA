package com.kattappa.assistant.domain.engine

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.AppLanguage.ENGLISH
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.testing.FakeAliasStore
import com.kattappa.assistant.core.testing.FakeAppCatalog
import com.kattappa.assistant.core.testing.FakeContactDirectory
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.EngineReply
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.Utterance
import com.kattappa.assistant.domain.command.AppAlias
import com.kattappa.assistant.domain.command.AppEntry
import com.kattappa.assistant.domain.command.AppResolver
import com.kattappa.assistant.domain.command.ClockTime
import com.kattappa.assistant.domain.command.ContactAlias
import com.kattappa.assistant.domain.command.ContactEntry
import com.kattappa.assistant.domain.command.ContactResolver
import com.kattappa.assistant.domain.command.DefaultAppKind
import com.kattappa.assistant.domain.command.PhoneNumber
import com.kattappa.assistant.domain.command.SystemPanel
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.WeatherResult
import com.kattappa.assistant.domain.command.VolumeChange
import com.kattappa.assistant.domain.conversation.ConversationPrompt
import com.kattappa.assistant.domain.text.Icu4jTransliterator
import com.kattappa.assistant.domain.text.NameMatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDateTime

class RuleAssistantEngineTest {
    private val whatsapp = AppEntry("WhatsApp", "com.whatsapp", "com.whatsapp.Main")
    private val camera = AppEntry("Camera", "com.cam", "cam.Main")
    private val dialer = AppEntry("Phone", "com.dialer", "dial.Main")
    private val harsh = ContactEntry("k-harsh", "Harsh Patel", emptyList(), listOf(PhoneNumber("98765 43210", "Mobile", false)))
    private val harshShah = ContactEntry("k-shah", "Harsh Shah", emptyList(), listOf(PhoneNumber("99887 76655", "Mobile", false)))
    private val rajesh = ContactEntry("k-rajesh", "Rajesh Patel", listOf("Dad"), listOf(PhoneNumber("91234 56789", "Mobile", false)))
    private val meera = ContactEntry(
        "k-meera", "Meera Joshi", emptyList(),
        listOf(PhoneNumber("98111 22233", "Mobile", false), PhoneNumber("022 1234567", "Work", false)),
    )

    private var now = 1_000_000L
    private var settings = AssistantSettingsView(ENGLISH, MessagingApp.WHATSAPP, directCall = false)
    private val matcher = NameMatcher(Icu4jTransliterator)
    private val aliases = FakeAliasStore()
    private val directory = FakeContactDirectory(listOf(harsh, rajesh, meera))
    private val catalog = FakeAppCatalog(listOf(whatsapp, camera, dialer), mapOf(DefaultAppKind.Phone to dialer.packageName))

    private val features = com.kattappa.assistant.core.testing.fakeFeatures()

    private val engine = RuleAssistantEngine(
        apps = AppResolver(catalog, aliases, matcher),
        contacts = ContactResolver(directory, aliases, matcher),
        aliases = aliases,
        matcher = matcher,
        settings = { settings },
        clock = { now },
        today = { LocalDateTime.of(2026, 11, 27, 18, 30) },
        features = features.services,
    )

    private suspend fun say(vararg alternatives: String, language: AppLanguage = ENGLISH): EngineReply =
        engine.handle(Utterance(alternatives.toList(), language))!!

    private val papaAlias get() = ContactAlias("papa", "k-rajesh", "Rajesh Patel", null)

    // ======================================================================== apps

    @Test fun openWhatsApp_launches() = runTest {
        val r = say("open WhatsApp")
        assertThat(r.action).isEqualTo(AssistantAction.OpenApp("com.whatsapp", "com.whatsapp.Main", "WhatsApp"))
        assertThat(r.text).isEmpty()
        assertThat(r.listenAgain).isFalse()
    }

    @Test fun openCall_suggestsPhone_thenAsksToRemember_beforeOpening() = runTest {
        val suggestion = say("open call")
        assertThat(suggestion.text).isEqualTo(Phrases.didYouMeanApp("Call", "Phone", ENGLISH))
        assertThat(suggestion.listenAgain).isTrue()
        assertThat(suggestion.action).isEqualTo(AssistantAction.None)

        val remember = say("yes")
        assertThat(remember.text).isEqualTo(Phrases.rememberAlias("Call", "Phone", ENGLISH))
        assertThat(remember.listenAgain).isTrue()
        assertThat(remember.action).isEqualTo(AssistantAction.None)

        val done = say("yes")
        assertThat(done.text).isEqualTo(Phrases.remembered(ENGLISH))
        assertThat(done.action).isEqualTo(AssistantAction.OpenApp("com.dialer", "dial.Main", "Phone"))
        assertThat(aliases.appAliases()).containsExactly(AppAlias("call", "com.dialer", "Phone"))

        // From now on "call" is the owner's own word for Phone.
        assertThat(say("open call").action).isEqualTo(AssistantAction.OpenApp("com.dialer", "dial.Main", "Phone"))
    }

    @Test fun suggestionAccepted_butNotRemembered_stillOpens() = runTest {
        say("open call")
        say("yes")
        val r = say("no")
        assertThat(r.action).isEqualTo(AssistantAction.OpenApp("com.dialer", "dial.Main", "Phone"))
        assertThat(r.text).isEmpty()
        assertThat(aliases.appAliases()).isEmpty()
    }

    @Test fun suggestionDeclined_cancelsAndForgets() = runTest {
        say("open call")
        assertThat(say("no").text).isEqualTo(Phrases.cancelled(ENGLISH))
        assertThat(say("yes").text).isEqualTo(Phrases.notUnderstood(ENGLISH)) // nothing is pending any more
    }

    @Test fun unknownApp_isNotFound() = runTest {
        assertThat(say("open zorgblax").text).isEqualTo(Phrases.appNotFound("Zorgblax", ENGLISH))
    }

    @Test fun twoAppsWithTheSameName_askWhich_thenAnswerByNumber() = runTest {
        val other = AppEntry("Camera", "com.other.cam", "other.Main")
        val twoCameras = RuleAssistantEngine(
            AppResolver(FakeAppCatalog(listOf(camera, other)), aliases, matcher),
            ContactResolver(directory, aliases, matcher), aliases, matcher, { settings }, { now }, { LocalDateTime.of(2026, 11, 27, 18, 30) }, features.services,
        )
        val ask = twoCameras.handle(Utterance(listOf("open camera"), ENGLISH))!!
        assertThat(ask.text).isEqualTo(Phrases.whichOne(listOf("Camera", "Camera"), ENGLISH))
        val remember = twoCameras.handle(Utterance(listOf("the second one"), ENGLISH))!!
        assertThat(remember.text).isEqualTo(Phrases.rememberAlias("Camera", "Camera", ENGLISH))
        val open = twoCameras.handle(Utterance(listOf("no"), ENGLISH))!!
        assertThat(open.action).isEqualTo(AssistantAction.OpenApp("com.other.cam", "other.Main", "Camera"))
    }

    // ======================================================================== calls

    @Test fun callByAlias_opensTheDialer_withoutAsking() = runTest {
        aliases.saveContact(papaAlias)
        val r = say("call papa")
        assertThat(r.action).isEqualTo(AssistantAction.Dial("+919123456789", "Rajesh Patel"))
        assertThat(r.text).isEmpty()
        assertThat(r.listenAgain).isFalse()
    }

    @Test fun directCallOn_confirmsFirst_thenCallsNow() = runTest {
        settings = settings.copy(directCall = true)
        val ask = say("call harsh")
        assertThat(ask.text).isEqualTo(Phrases.confirmCall("Harsh Patel", ENGLISH))
        assertThat(ask.listenAgain).isTrue()
        assertThat(ask.action).isEqualTo(AssistantAction.None)
        assertThat(say("yes").action).isEqualTo(AssistantAction.CallNow("+919876543210", "Harsh Patel"))
    }

    @Test fun directCallOn_no_cancels() = runTest {
        settings = settings.copy(directCall = true)
        say("call harsh")
        val r = say("no")
        assertThat(r.text).isEqualTo(Phrases.cancelled(ENGLISH))
        assertThat(r.action).isEqualTo(AssistantAction.None)
    }

    @Test fun twoPeopleWithTheName_askWhich_offerToRemember_thenDial() = runTest {
        directory.contactList = listOf(harsh, harshShah)
        val ask = say("call harsh")
        assertThat(ask.text).isEqualTo(Phrases.whichOne(listOf("Harsh Patel", "Harsh Shah"), ENGLISH))
        assertThat(ask.listenAgain).isTrue()

        val remember = say("the second one")
        assertThat(remember.text).isEqualTo(Phrases.rememberAlias("Harsh", "Harsh Shah", ENGLISH))

        val dial = say("no")
        assertThat(dial.action).isEqualTo(AssistantAction.Dial("+919988776655", "Harsh Shah"))
        assertThat(aliases.contactAliases()).isEmpty()
    }

    @Test fun twoPeopleWithTheName_answerWithTheFullName() = runTest {
        directory.contactList = listOf(harsh, harshShah)
        say("call harsh")
        val remember = say("harsh shah")
        assertThat(remember.text).isEqualTo(Phrases.rememberAlias("Harsh", "Harsh Shah", ENGLISH))
    }

    @Test fun twoPeopleWithTheName_rememberingSavesTheAlias() = runTest {
        directory.contactList = listOf(harsh, harshShah)
        say("call harsh")
        say("first")
        val r = say("yes")
        assertThat(r.text).isEqualTo(Phrases.remembered(ENGLISH))
        assertThat(r.action).isEqualTo(AssistantAction.Dial("+919876543210", "Harsh Patel"))
        assertThat(aliases.contactAliases()).containsExactly(ContactAlias("harsh", "k-harsh", "Harsh Patel", null))
    }

    @Test fun unclearChoice_isAskedAgainOnce_thenCancelled() = runTest {
        directory.contactList = listOf(harsh, harshShah)
        val ask = say("call harsh")
        val again = say("banana")
        assertThat(again.text).isEqualTo(ask.text)
        assertThat(again.listenAgain).isTrue()
        assertThat(say("banana").text).isEqualTo(Phrases.cancelled(ENGLISH))
    }

    @Test fun contactSuggestion_yes_offersAlias_yesSavesIt_thenDials() = runTest {
        val suggestion = say("call harsj")
        assertThat(suggestion.text).isEqualTo(Phrases.didYouMeanContact("Harsj", "Harsh Patel", ENGLISH))
        val remember = say("yes")
        assertThat(remember.text).isEqualTo(Phrases.rememberAlias("Harsj", "Harsh Patel", ENGLISH))
        val dial = say("yes")
        assertThat(dial.action).isEqualTo(AssistantAction.Dial("+919876543210", "Harsh Patel"))
        assertThat(aliases.contactAliases()).containsExactly(ContactAlias("harsj", "k-harsh", "Harsh Patel", null))
    }

    @Test fun severalNumbers_askWhich_andTheChosenOneIsSavedWithTheAlias() = runTest {
        val ask = say("call meera")
        assertThat(ask.text).isEqualTo(Phrases.whichNumber("Meera Joshi", listOf("Mobile", "Work"), ENGLISH))
        assertThat(ask.listenAgain).isTrue()
        val dial = say("work")
        assertThat(dial.action).isEqualTo(AssistantAction.Dial("0221234567", "Meera Joshi"))
    }

    @Test fun severalNumbers_answerByNumber() = runTest {
        say("call meera")
        assertThat(say("the first one").action).isEqualTo(AssistantAction.Dial("+919811122233", "Meera Joshi"))
    }

    @Test fun unsavedNumber_isReadBackAndConfirmed_beforeDialling() = runTest {
        val ask = say("call 98765 43210")
        assertThat(ask.text).isEqualTo(Phrases.confirmNumber("9 8 7 6 5 4 3 2 1 0", ENGLISH))
        assertThat(ask.listenAgain).isTrue()
        assertThat(ask.action).isEqualTo(AssistantAction.None)
        assertThat(say("yes").action).isEqualTo(AssistantAction.Dial("+919876543210", "+919876543210"))
    }

    @Test fun unsavedNumber_withDirectCallOn_callsNowAfterTheYes() = runTest {
        settings = settings.copy(directCall = true)
        say("call 98765 43210")
        assertThat(say("yes").action).isEqualTo(AssistantAction.CallNow("+919876543210", "+919876543210"))
    }

    @Test fun callAgain_withoutAnyCall_saysSo() = runTest {
        assertThat(say("call again").text).isEqualTo(Phrases.noCallToRepeat(ENGLISH))
    }

    @Test fun callAgain_repeatsTheLastCall() = runTest {
        say("call harsh")
        val r = say("call again")
        assertThat(r.action).isEqualTo(AssistantAction.Dial("+919876543210", "Harsh Patel"))
    }

    @Test fun contactsPermissionMissing_givesThePrompt_notNotFound() = runTest {
        directory.permission = false
        val r = say("call harsh")
        assertThat(r.text).isEqualTo(Phrases.contactsPermission(ENGLISH))
        assertThat(r.prompt).isEqualTo(ConversationPrompt.ContactsPermission)
        assertThat(r.action).isEqualTo(AssistantAction.None)
    }

    @Test fun unknownContact_isNotFound() = runTest {
        assertThat(say("call nobody").text).isEqualTo(Phrases.contactNotFound("Nobody", ENGLISH))
    }

    // ======================================================================== messages

    @Test fun messageWithBody_isPreviewedAndConfirmed_beforeHandOff() = runTest {
        val preview = say("message Harsh on WhatsApp that I will be late")
        assertThat(preview.text).isEqualTo(Phrases.confirmMessage("WhatsApp", "Harsh Patel", "I will be late", ENGLISH))
        assertThat(preview.listenAgain).isTrue()
        assertThat(preview.action).isEqualTo(AssistantAction.None)

        val sent = say("yes")
        assertThat(sent.action).isEqualTo(AssistantAction.WhatsApp("+919876543210", "I will be late", "Harsh Patel", business = false))
    }

    @Test fun messageWithoutBody_asksForIt_andKeepsTheDictatedTextExactly() = runTest {
        val ask = say("whatsapp harsh")
        assertThat(ask.text).isEqualTo(Phrases.askBody("Harsh Patel", ENGLISH))
        assertThat(ask.listenAgain).isTrue()

        val preview = say("I'll be late, okay?")
        assertThat(preview.text).isEqualTo(Phrases.confirmMessage("WhatsApp", "Harsh Patel", "I'll be late, okay?", ENGLISH))
        assertThat(say("yes").action)
            .isEqualTo(AssistantAction.WhatsApp("+919876543210", "I'll be late, okay?", "Harsh Patel", business = false))
    }

    @Test fun messageToThePreferredApp_whenNoneIsNamed() = runTest {
        settings = settings.copy(messagingApp = MessagingApp.TELEGRAM)
        say("text harsh hello")
        assertThat(say("yes").action).isEqualTo(AssistantAction.TelegramShare("hello", "Harsh Patel"))
    }

    @Test fun smsIsHandedToTheSmsApp() = runTest {
        say("sms harsh hello")
        assertThat(say("yes").action).isEqualTo(AssistantAction.Sms("+919876543210", "hello", "Harsh Patel"))
    }

    @Test fun whatsAppBusinessIsHandedToTheBusinessApp() = runTest {
        say("WhatsApp Business message Harsh hello")
        assertThat(say("yes").action)
            .isEqualTo(AssistantAction.WhatsApp("+919876543210", "hello", "Harsh Patel", business = true))
    }

    @Test fun messageToANumber_isPreviewedWithTheDigits() = runTest {
        val preview = say("send sms to 9876543210 hello")
        assertThat(preview.text).isEqualTo(Phrases.confirmMessage("SMS", "9 8 7 6 5 4 3 2 1 0", "hello", ENGLISH))
        assertThat(say("yes").action).isEqualTo(AssistantAction.Sms("+919876543210", "hello", "9 8 7 6 5 4 3 2 1 0"))
    }

    @Test fun cancelWhileAskingForTheBody() = runTest {
        say("whatsapp harsh")
        assertThat(say("cancel").text).isEqualTo(Phrases.cancelled(ENGLISH))
        assertThat(say("yes").text).isEqualTo(Phrases.notUnderstood(ENGLISH))
    }

    @Test fun declineThePreview_cancels() = runTest {
        say("message harsh that hi")
        val r = say("no")
        assertThat(r.text).isEqualTo(Phrases.cancelled(ENGLISH))
        assertThat(r.action).isEqualTo(AssistantAction.None)
    }

    // ======================================================================== conversation rules

    @Test fun pendingQuestion_expiresAfterThirtySeconds() = runTest {
        say("open call")
        now += 31_000
        assertThat(say("yes").text).isEqualTo(Phrases.notUnderstood(ENGLISH))
    }

    @Test fun pendingQuestion_survivesTwentyNineSeconds() = runTest {
        say("open call")
        now += 29_000
        assertThat(say("yes").text).isEqualTo(Phrases.rememberAlias("Call", "Phone", ENGLISH))
    }

    @Test fun unclearAnswer_saysYesOrNoOnce_thenCancels() = runTest {
        say("open call")
        val first = say("banana")
        assertThat(first.text).isEqualTo(Phrases.sayYesOrNo(ENGLISH))
        assertThat(first.listenAgain).isTrue()
        assertThat(say("banana").text).isEqualTo(Phrases.cancelled(ENGLISH))
    }

    @Test fun aNewCommand_replacesTheQuestion() = runTest {
        say("open call")
        assertThat(say("open camera").action).isEqualTo(AssistantAction.OpenApp("com.cam", "cam.Main", "Camera"))
        assertThat(say("yes").text).isEqualTo(Phrases.notUnderstood(ENGLISH))
    }

    @Test fun cancel_clearsThePendingQuestion() = runTest {
        say("open call")
        assertThat(say("cancel that").text).isEqualTo(Phrases.cancelled(ENGLISH))
        assertThat(say("yes").text).isEqualTo(Phrases.notUnderstood(ENGLISH))
    }

    @Test fun cancel_withNothingPending() = runTest {
        assertThat(say("cancel that").text).isEqualTo(Phrases.cancelled(ENGLISH))
    }

    @Test fun aYesWithNothingPending_isNotACommand() = runTest {
        assertThat(say("yes").text).isEqualTo(Phrases.notUnderstood(ENGLISH))
    }

    @Test fun anAnswerIsUsed_onlyOnce() = runTest {
        say("message harsh that hi")
        say("yes")
        assertThat(say("yes").text).isEqualTo(Phrases.notUnderstood(ENGLISH))
    }

    @Test fun blankInput_isIgnored() = runTest {
        assertThat(engine.handle(Utterance(listOf("  ", ""), ENGLISH))).isNull()
        assertThat(engine.handle(Utterance(emptyList(), ENGLISH))).isNull()
    }

    @Test fun otherRecogniserGuesses_areUsed() = runTest {
        val r = say("cold papaya", "call harsh")
        assertThat(r.action).isEqualTo(AssistantAction.Dial("+919876543210", "Harsh Patel"))
    }

    @Test fun nothingUnderstood() = runTest {
        assertThat(say("blah blah").text).isEqualTo(Phrases.notUnderstood(ENGLISH))
    }

    // ======================================================================== questions, device and information

    @Test fun question_offersAWebSearch_yesSearches() = runTest {
        val ask = say("explain quantum computing")
        assertThat(ask.text).isEqualTo(Phrases.questionOffline(ENGLISH))
        assertThat(ask.listenAgain).isTrue()
        assertThat(say("yes").action).isEqualTo(AssistantAction.WebSearch("explain quantum computing"))
    }

    @Test fun question_no_cancels() = runTest {
        say("explain quantum computing")
        assertThat(say("no").text).isEqualTo(Phrases.cancelled(ENGLISH))
    }

    @Test fun flashlight() = runTest { assertThat(say("turn on the flashlight").action).isEqualTo(AssistantAction.Flashlight(true)) }
    @Test fun volume() = runTest { assertThat(say("volume up").action).isEqualTo(AssistantAction.Volume(VolumeChange.Up)) }
    @Test fun alarm() = runTest { assertThat(say("set an alarm for 6 am").action).isEqualTo(AssistantAction.SetAlarm(ClockTime(6, 0))) }
    @Test fun timer() = runTest { assertThat(say("set a timer for 10 minutes").action).isEqualTo(AssistantAction.SetTimer(600)) }
    @Test fun checkUpdates() = runTest { assertThat(say("check for updates").action).isEqualTo(AssistantAction.CheckUpdates) }
    @Test fun kattappaSettings() = runTest {
        val r = say("settings")
        assertThat(r.action).isEqualTo(AssistantAction.OpenSettings)
        assertThat(r.text).isEmpty()
    }
    @Test fun systemSettings() = runTest {
        assertThat(say("open wifi settings").action).isEqualTo(AssistantAction.OpenSystemSettings(SystemPanel.WiFi))
    }
    @Test fun time() = runTest { assertThat(say("what time is it").text).isEqualTo(Phrases.timeNow(ClockTime(18, 30), ENGLISH)) }
    @Test fun date() = runTest {
        assertThat(say("what's the date today").text).isEqualTo(Phrases.dateToday(java.time.LocalDate.of(2026, 11, 27), ENGLISH))
    }

    // ======================================================================== weather (opt-in)

    @Test fun weather_whenOff_saysOff_andNeverAsksTheSource() = runTest {
        features.weather.result = WeatherResult.Ok(com.kattappa.assistant.core.testing.sampleWeather())
        assertThat(say("what's the weather").text).isEqualTo(Phrases.featureOff(AssistantFeature.Weather, ENGLISH))
        assertThat(features.weather.calls).isEqualTo(0)
    }

    @Test fun weather_whenSwitchOnButRequirementMissing_saysOff() = runTest {
        features.on += AssistantFeature.Weather
        features.requirementMet = { false }
        assertThat(say("what's the weather").text).isEqualTo(Phrases.featureOff(AssistantFeature.Weather, ENGLISH))
        assertThat(features.weather.calls).isEqualTo(0)
    }

    @Test fun weather_whenOn_speaksTheReport() = runTest {
        features.on += AssistantFeature.Weather
        val report = com.kattappa.assistant.core.testing.sampleWeather()
        features.weather.result = WeatherResult.Ok(report)
        assertThat(say("what's the weather").text).isEqualTo(Phrases.weatherNow(report, ENGLISH))
    }

    @Test fun weather_noPlace_saysNoPlaceIsSet() = runTest {
        features.on += AssistantFeature.Weather
        features.weather.result = WeatherResult.NoLocation
        assertThat(say("what's the weather").text).isEqualTo(Phrases.weatherNoLocation(ENGLISH))
    }

    @Test fun weather_unreachable_saysCouldNotReach_andSpeaksNoForecast() = runTest {
        features.on += AssistantFeature.Weather
        features.weather.result = WeatherResult.Unreachable
        val reply = say("what's the weather")
        assertThat(reply.text).isEqualTo(Phrases.weatherUnreachable(ENGLISH))
        assertThat(reply.text).doesNotContain("degrees")
    }

    @Test fun weather_whileLocked_stillWorks() = runTest {
        features.on += AssistantFeature.Weather
        features.lock.locked = true
        val report = com.kattappa.assistant.core.testing.sampleWeather()
        features.weather.result = WeatherResult.Ok(report)
        assertThat(say("what's the weather").text).isEqualTo(Phrases.weatherNow(report, ENGLISH))
    }

    @Test fun weather_isAnsweredInTheOwnersLanguage() = runTest {
        features.on += AssistantFeature.Weather
        assertThat(say("मौसम कैसा है", language = ENGLISH).text).isEqualTo(Phrases.weatherNoLocation(ENGLISH))
        assertThat(say("હવામાન કેવું છે", language = com.kattappa.assistant.core.common.AppLanguage.ENGLISH).text)
            .isEqualTo(Phrases.weatherNoLocation(com.kattappa.assistant.core.common.AppLanguage.ENGLISH))
    }

    // ======================================================================== calendar (opt-in)

    private val standup = com.kattappa.assistant.domain.feature.CalendarEvent(
        "Standup",
        java.time.LocalDateTime.of(2026, 11, 27, 9, 30).toInstant(java.time.ZoneOffset.UTC).toEpochMilli(),
        java.time.LocalDateTime.of(2026, 11, 27, 10, 0).toInstant(java.time.ZoneOffset.UTC).toEpochMilli(),
        false,
    )

    @Test fun calendar_whenOff_saysOff_andNeverReadsEvents() = runTest {
        features.calendar.events = listOf(standup)
        assertThat(say("what's on my calendar").text).isEqualTo(Phrases.featureOff(AssistantFeature.Calendar, ENGLISH))
        assertThat(features.calendar.calls).isEqualTo(0)
    }

    @Test fun calendar_switchOnButPermissionRevoked_saysOff() = runTest {
        features.on += AssistantFeature.Calendar
        features.requirementMet = { it != AssistantFeature.Calendar }
        features.calendar.events = listOf(standup)
        assertThat(say("what's on my calendar").text).isEqualTo(Phrases.featureOff(AssistantFeature.Calendar, ENGLISH))
        assertThat(features.calendar.calls).isEqualTo(0)
    }

    @Test fun calendar_whileLocked_asksToUnlock_andReadsNothing() = runTest {
        features.on += AssistantFeature.Calendar
        features.lock.locked = true
        features.calendar.events = listOf(standup)
        assertThat(say("what's on my calendar").text).isEqualTo(Phrases.needUnlock(ENGLISH))
        assertThat(features.calendar.calls).isEqualTo(0)
    }

    @Test fun calendar_unlocked_listsEventsWithTimes() = runTest {
        features.on += AssistantFeature.Calendar
        features.calendar.events = listOf(standup)
        assertThat(say("what's on my calendar").text)
            .isEqualTo(Phrases.calendarToday(listOf(standup), ENGLISH, features.services.zone))
    }

    @Test fun calendar_noEvents_saysNothingScheduled() = runTest {
        features.on += AssistantFeature.Calendar
        assertThat(say("what's on my calendar").text).isEqualTo(Phrases.calendarEmpty(ENGLISH))
    }

    @Test fun calendar_isAnsweredInHindi() = runTest {
        features.on += AssistantFeature.Calendar
        assertThat(say("आज का कैलेंडर", language = ENGLISH).text).isEqualTo(Phrases.calendarEmpty(ENGLISH))
    }

    // ======================================================================== notifications (opt-in)

    private fun note(app: String, sender: String?, text: String, at: Long) =
        com.kattappa.assistant.domain.feature.NotificationItem(app, sender, text, at)

    private val inbox = listOf( // newest first
        note("WhatsApp", "Harsh Patel", "I am outside.", 30),
        note("Gmail", null, "Invoice 1042", 20),
        note("WhatsApp", "Harsh Patel", "Are you coming?", 10),
        note("WhatsApp", "Meera Joshi", "Thanks!", 5),
    )

    @Test fun notifications_whenOff_saysOff_andReadsNothing() = runTest {
        features.notifications.items = inbox
        assertThat(say("what messages arrived").text).isEqualTo(Phrases.featureOff(AssistantFeature.Notifications, ENGLISH))
        assertThat(features.notifications.calls).isEqualTo(0)
    }

    @Test fun notifications_accessRevoked_saysOff() = runTest {
        features.on += AssistantFeature.Notifications
        features.requirementMet = { it != AssistantFeature.Notifications }
        features.notifications.items = inbox
        assertThat(say("what messages arrived").text).isEqualTo(Phrases.featureOff(AssistantFeature.Notifications, ENGLISH))
        assertThat(features.notifications.calls).isEqualTo(0)
    }

    @Test fun notifications_whileLocked_asksToUnlock_andReadsNothing() = runTest {
        features.on += AssistantFeature.Notifications
        features.lock.locked = true
        features.notifications.items = inbox
        assertThat(say("what messages arrived").text).isEqualTo(Phrases.needUnlock(ENGLISH))
        assertThat(features.notifications.calls).isEqualTo(0)
    }

    @Test fun notifications_summary_countsPerApp() = runTest {
        features.on += AssistantFeature.Notifications
        features.notifications.items = inbox
        assertThat(say("what messages arrived").text).isEqualTo("You have 4 notifications: 3 from WhatsApp, 1 from Gmail.")
    }

    @Test fun notifications_fromSender_readsTheirLatestTexts_oldestFirst() = runTest {
        features.on += AssistantFeature.Notifications
        features.notifications.items = inbox
        assertThat(say("read Harsh's message").text).isEqualTo("From Harsh Patel: Are you coming? I am outside.")
    }

    @Test fun notifications_fromSender_matchesByFirstName_andByHindiSpelling() = runTest {
        features.on += AssistantFeature.Notifications
        features.notifications.items = inbox
        assertThat(say("read messages from meera").text).isEqualTo("From Meera Joshi: Thanks!")
        assertThat(say("हर्ष का मैसेज पढ़ो", language = ENGLISH).text).contains("Harsh Patel")
    }

    @Test fun notifications_none_saysNone() = runTest {
        features.on += AssistantFeature.Notifications
        assertThat(say("what messages arrived").text).isEqualTo(Phrases.noNotifications(ENGLISH))
    }

    @Test fun notifications_fromSenderWithNone_saysNoneFromThem() = runTest {
        features.on += AssistantFeature.Notifications
        features.notifications.items = inbox
        assertThat(say("read Suresh's message").text).isEqualTo(Phrases.noNotificationsFrom("suresh", ENGLISH))
    }

    @Test fun briefing_isAnsweredInHindi() = runTest {
        features.on += AssistantFeature.Briefing
        assertThat(say("आज की ब्रीफिंग सुनाओ", language = ENGLISH).text)
            .startsWith(Phrases.briefingIntro(java.time.LocalDate.of(2026, 11, 27), ENGLISH))
    }

    // ======================================================================== Hindi and Gujarati

    @Test fun hindi_isAnsweredInHindi() = runTest {
        aliases.saveContact(ContactAlias("पापा", "k-rajesh", "Rajesh Patel", null))
        val call = say("पापा को कॉल करो", language = ENGLISH)
        assertThat(call.action).isEqualTo(AssistantAction.Dial("+919123456789", "Rajesh Patel"))
        assertThat(engine.describe(call.action, ActionResult.HandedOff, ENGLISH).text).isEqualTo(Phrases.dialerOpen("Rajesh Patel", ENGLISH))
                assertThat(say("कैमरा खोलो", language = ENGLISH).action).isEqualTo(AssistantAction.OpenApp("com.cam", "cam.Main", "Camera"))
    }

    @Test fun hindiYes_isUnderstood() = runTest {
        settings = settings.copy(language = ENGLISH, directCall = true)
        val ask = say("हर्ष को कॉल करो", language = ENGLISH)
        assertThat(ask.text).isEqualTo(Phrases.confirmCall("Harsh Patel", ENGLISH))
        assertThat(say("हाँ", language = ENGLISH).action).isEqualTo(AssistantAction.CallNow("+919876543210", "Harsh Patel"))
    }

    @Test fun gujaratiYes_andNo() = runTest {
        settings = settings.copy(language = ENGLISH, directCall = true)
        directory.contactList = listOf(harsh)
        val ask = say("હર્ષને ફોન કરો", language = ENGLISH)
        assertThat(ask.text).isEqualTo(Phrases.confirmCall("Harsh Patel", ENGLISH))
        assertThat(say("ના", language = ENGLISH).text).isEqualTo(Phrases.cancelled(ENGLISH))
        say("હર્ષને ફોન કરો", language = ENGLISH)
        assertThat(say("હા", language = ENGLISH).action).isEqualTo(AssistantAction.CallNow("+919876543210", "Harsh Patel"))
    }

    // ======================================================================== describing what happened

    private fun describe(action: AssistantAction, result: ActionResult, l: AppLanguage = ENGLISH) = engine.describe(action, result, l)

    @Test fun describe_openApp() {
        val open = AssistantAction.OpenApp("com.whatsapp", "x", "WhatsApp")
        assertThat(describe(open, ActionResult.HandedOff).text).isEqualTo(Phrases.opening("WhatsApp", ENGLISH))
        assertThat(describe(open, ActionResult.Done).text).isEqualTo(Phrases.opening("WhatsApp", ENGLISH))
        assertThat(describe(open, ActionResult.NotInstalled("WhatsApp")).text).isEqualTo(Phrases.appNotInstalled("WhatsApp", ENGLISH))
    }

    @Test fun describe_dialAndCall() {
        assertThat(describe(AssistantAction.Dial("+91", "Harsh"), ActionResult.HandedOff).text).isEqualTo(Phrases.dialerOpen("Harsh", ENGLISH))
        assertThat(describe(AssistantAction.CallNow("+91", "Harsh"), ActionResult.Done).text).isEqualTo(Phrases.calling("Harsh", ENGLISH))
    }

    @Test fun describe_callWithoutPermission_showsThePrompt_andKeepsTheCallPending() = runTest {
        val reply = describe(AssistantAction.CallNow("+919876543210", "Harsh Patel"), ActionResult.NeedsPermission("android.permission.CALL_PHONE"))
        assertThat(reply.text).isEqualTo(Phrases.callPermission(ENGLISH))
        assertThat(reply.prompt).isEqualTo(ConversationPrompt.CallPermission)
        // after the permission is granted, a plain "yes" places the call
        assertThat(say("yes").action).isEqualTo(AssistantAction.CallNow("+919876543210", "Harsh Patel"))
    }

    @Test fun describe_messages() {
        assertThat(describe(AssistantAction.WhatsApp("+91", "hi", "Harsh", false), ActionResult.HandedOff).text)
            .isEqualTo(Phrases.messageReady("WhatsApp", "Harsh", ENGLISH))
        assertThat(describe(AssistantAction.WhatsApp("+91", "hi", "Harsh", true), ActionResult.HandedOff).text)
            .isEqualTo(Phrases.messageReady("WhatsApp Business", "Harsh", ENGLISH))
        assertThat(describe(AssistantAction.Sms("+91", "hi", "Harsh"), ActionResult.HandedOff).text)
            .isEqualTo(Phrases.messageReady("SMS", "Harsh", ENGLISH))
        assertThat(describe(AssistantAction.TelegramShare("hi", "Harsh"), ActionResult.HandedOff).text)
            .isEqualTo(Phrases.telegramChooseChat("Harsh", ENGLISH))
    }

    @Test fun describe_whatsAppMissing_offersSms_andYesPreparesIt() = runTest {
        val reply = describe(AssistantAction.WhatsApp("+919876543210", "hello", "Harsh Patel", false), ActionResult.NotInstalled("WhatsApp"))
        assertThat(reply.text).isEqualTo(Phrases.appNotInstalled("WhatsApp", ENGLISH) + " " + Phrases.offerSms("WhatsApp", ENGLISH))
        assertThat(reply.listenAgain).isTrue()
        assertThat(say("yes").action).isEqualTo(AssistantAction.Sms("+919876543210", "hello", "Harsh Patel"))
    }

    @Test fun describe_whatsAppMissing_noDeclinesTheSms() = runTest {
        describe(AssistantAction.WhatsApp("+919876543210", "hello", "Harsh Patel", false), ActionResult.NotInstalled("WhatsApp"))
        assertThat(say("no").text).isEqualTo(Phrases.cancelled(ENGLISH))
    }

    @Test fun describe_smsMissing_justSaysSo() {
        val reply = describe(AssistantAction.Sms("+91", "hi", "Harsh"), ActionResult.NotInstalled("SMS"))
        assertThat(reply.text).isEqualTo(Phrases.appNotInstalled("SMS", ENGLISH))
        assertThat(reply.listenAgain).isFalse()
    }

    @Test fun describe_device() {
        assertThat(describe(AssistantAction.Flashlight(true), ActionResult.Done).text).isEqualTo(Phrases.flashlight(true, ENGLISH))
        assertThat(describe(AssistantAction.Flashlight(true), ActionResult.Unavailable).text).isEqualTo(Phrases.noFlashlight(ENGLISH))
        assertThat(describe(AssistantAction.Volume(VolumeChange.Mute), ActionResult.Done).text).isEqualTo(Phrases.volume(VolumeChange.Mute, ENGLISH))
        assertThat(describe(AssistantAction.SetAlarm(ClockTime(6, 0)), ActionResult.HandedOff).text).isEqualTo(Phrases.alarmSet(ClockTime(6, 0), ENGLISH))
        assertThat(describe(AssistantAction.SetTimer(600), ActionResult.Done).text).isEqualTo(Phrases.timerSet(600, ENGLISH))
        assertThat(describe(AssistantAction.SetAlarm(ClockTime(6, 0)), ActionResult.NotInstalled("Clock")).text).isEqualTo(Phrases.failed(ENGLISH))
    }

    @Test fun describe_appHandledActions() {
        assertThat(describe(AssistantAction.OpenSettings, ActionResult.Done).text).isEqualTo(Phrases.openingSettings(ENGLISH))
        assertThat(describe(AssistantAction.OpenSystemSettings(SystemPanel.Main), ActionResult.HandedOff).text)
            .isEqualTo(Phrases.openingSettings(ENGLISH))
        assertThat(describe(AssistantAction.CheckUpdates, ActionResult.Done).text).isEqualTo(Phrases.checkingUpdates(ENGLISH))
        assertThat(describe(AssistantAction.SetLanguage(ENGLISH), ActionResult.Done, ENGLISH).text).isEqualTo(Phrases.languageChanged(ENGLISH))
        assertThat(describe(AssistantAction.WebSearch("quantum"), ActionResult.HandedOff).text).isEqualTo(Phrases.searching("quantum", ENGLISH))
    }

    @Test fun describe_failureIsNeverReportedAsSuccess() {
        for (action in listOf(
            AssistantAction.OpenApp("p", "a", "X"), AssistantAction.Dial("1", "X"), AssistantAction.Flashlight(true),
            AssistantAction.Volume(VolumeChange.Up), AssistantAction.SetTimer(60), AssistantAction.WebSearch("q"),
        )) {
            assertThat(describe(action, ActionResult.Failed("boom")).text).isEqualTo(Phrases.failed(ENGLISH))
        }
    }

    @Test fun describe_noAction_isSilent() {
        assertThat(describe(AssistantAction.None, ActionResult.Done).text).isEmpty()
    }

    @Test fun describe_isSpokenInTheGivenLanguage() {
        assertThat(describe(AssistantAction.Dial("+91", "Harsh"), ActionResult.HandedOff, ENGLISH).text)
            .isEqualTo(Phrases.dialerOpen("Harsh", ENGLISH))
    }

    // ======================================================================== locked phone (phase 5a)

    private fun locked() { features.lock.locked = true }

    @Test fun locked_callPapa_asksToUnlock_andDoesNothing_andAYesAfterwardsDoesNotCall() = runTest {
        aliases.saveContact(papaAlias)
        locked()
        val reply = say("call papa")
        assertThat(reply.text).isEqualTo(Phrases.needUnlock(ENGLISH))
        assertThat(reply.action).isEqualTo(AssistantAction.None)
        assertThat(reply.listenAgain).isFalse()
        assertThat(say("yes").action).isEqualTo(AssistantAction.None)
    }

    @Test fun locked_openApp_message_settings_askToUnlock() = runTest {
        locked()
        for (said in listOf("open whatsapp", "message harsh that I am late", "open settings", "open wifi settings", "call 9876543210", "call again")) {
            val reply = say(said)
            assertThat(reply.text).isEqualTo(Phrases.needUnlock(ENGLISH))
            assertThat(reply.action).isEqualTo(AssistantAction.None)
        }
    }

    @Test fun locked_calendar_notifications_briefing_askToUnlock() = runTest {
        features.on += setOf(AssistantFeature.Calendar, AssistantFeature.Notifications, AssistantFeature.Briefing)
        locked()
        for (said in listOf("what is on my calendar", "what messages arrived", "give me today's briefing")) {
            assertThat(say(said).text).isEqualTo(Phrases.needUnlock(ENGLISH))
        }
    }

    @Test fun locked_time_date_weather_work() = runTest {
        features.on += AssistantFeature.Weather
        locked()
        assertThat(say("what time is it").text).isEqualTo(Phrases.timeNow(ClockTime(18, 30), ENGLISH))
        assertThat(say("what's the date today").text).isEqualTo(Phrases.dateToday(java.time.LocalDate.of(2026, 11, 27), ENGLISH))
        assertThat(say("what's the weather").text).isEqualTo(Phrases.weatherNoLocation(ENGLISH))
    }

    @Test fun locked_flashlight_volume_alarm_timer_work() = runTest {
        locked()
        assertThat(say("turn on the flashlight").action).isEqualTo(AssistantAction.Flashlight(true))
        assertThat(say("volume up").action).isInstanceOf(AssistantAction.Volume::class.java)
        assertThat(say("set an alarm for 6:30 am").action).isInstanceOf(AssistantAction.SetAlarm::class.java)
        assertThat(say("set a timer for 5 minutes").action).isInstanceOf(AssistantAction.SetTimer::class.java)
    }

    @Test fun locked_cancel_works() = runTest {
        locked()
        assertThat(say("cancel").text).isEqualTo(Phrases.cancelled(ENGLISH))
    }

    @Test fun locked_unknownCommand_saysNotUnderstood_notUnlock() = runTest {
        locked()
        assertThat(say("banana").text).isEqualTo(Phrases.notUnderstood(ENGLISH))
    }

    @Test fun locked_question_asksToUnlock_insteadOfOfferingASearch() = runTest {
        locked()
        val reply = say("who is the prime minister of india")
        assertThat(reply.text).isEqualTo(Phrases.needUnlock(ENGLISH))
        assertThat(reply.listenAgain).isFalse()
    }

    @Test fun aQuestionAskedWhileUnlocked_answeredAfterTheLock_doesNothing() = runTest {
        settings = settings.copy(directCall = true)
        aliases.saveContact(papaAlias)
        val ask = say("call papa") // "Call Rajesh Patel?" while unlocked
        assertThat(ask.listenAgain).isTrue()
        locked() // the phone locked before the owner answered
        val yes = say("yes")
        assertThat(yes.action).isEqualTo(AssistantAction.None)
        assertThat(yes.text).isEqualTo(Phrases.needUnlock(ENGLISH))
    }

    @Test fun unlocked_everythingWorksAsBefore() = runTest {
        aliases.saveContact(papaAlias)
        assertThat(say("call papa").action).isEqualTo(AssistantAction.Dial("+919123456789", "Rajesh Patel"))
        assertThat(say("open whatsapp").action).isInstanceOf(AssistantAction.OpenApp::class.java)
    }

    @Test fun locked_hindiAndGujarati_askToUnlockInTheirLanguage() = runTest {
        aliases.saveContact(ContactAlias("पापा", "k-rajesh", "Rajesh Patel", null))
        locked()
        assertThat(say("पापा को कॉल करो", language = ENGLISH).text).isEqualTo(Phrases.needUnlock(ENGLISH))
        assertThat(say("વોટ્સએપ ખોલો", language = com.kattappa.assistant.core.common.AppLanguage.ENGLISH).text)
            .isEqualTo(Phrases.needUnlock(com.kattappa.assistant.core.common.AppLanguage.ENGLISH))
    }

    private val callOfDuty = AppEntry("Call of Duty", "com.activision.cod", "cod.Main")

    private fun engineWith(apps: List<AppEntry>) = RuleAssistantEngine(
        apps = AppResolver(FakeAppCatalog(apps, emptyMap()), aliases, matcher),
        contacts = ContactResolver(directory, aliases, matcher),
        aliases = aliases,
        matcher = matcher,
        settings = { settings },
        clock = { now },
        today = { LocalDateTime.of(2026, 11, 27, 18, 30) },
        features = features.services,
    )

    @Test fun openCallOfDuty_opensTheGame() = runTest {
        val r = engineWith(listOf(callOfDuty)).handle(Utterance(listOf("Open Call Of Duty"), ENGLISH))!!
        assertThat(r.action).isEqualTo(AssistantAction.OpenApp("com.activision.cod", "cod.Main", "Call of Duty"))
    }

    @Test fun callOfDuty_withNoSuchContact_opensTheGame_notAContactSearch() = runTest {
        val r = engineWith(listOf(callOfDuty)).handle(Utterance(listOf("call of duty"), ENGLISH))!!
        assertThat(r.action).isEqualTo(AssistantAction.OpenApp("com.activision.cod", "cod.Main", "Call of Duty"))
    }

    // ---- "today's briefing" is weather and calendar, anytime; "notification brief" is read loudly

    private val calendarEvent = com.kattappa.assistant.domain.feature.CalendarEvent("Standup", 1_795_000_000_000L, 1_795_003_600_000L, false)

    @Test fun briefing_isWeatherAndCalendarOnly_evenWhenNotificationsAreChosen_andNeedsNoBriefingSwitch() = runTest {
        features.on += setOf(AssistantFeature.Weather, AssistantFeature.Calendar, AssistantFeature.Notifications)
        val report = com.kattappa.assistant.core.testing.sampleWeather()
        features.weather.result = WeatherResult.Ok(report)
        features.calendar.events = listOf(calendarEvent)
        features.notifications.items = inbox
        val text = say("give me today's briefing").text
        assertThat(text).contains(Phrases.weatherNow(report, ENGLISH))
        assertThat(text).contains("Standup")
        assertThat(text).doesNotContain("WhatsApp")
        assertThat(features.notifications.calls).isEqualTo(0)
    }

    @Test fun briefing_saysWhichSourceIsOff_insteadOfSkippingIt() = runTest {
        features.on += AssistantFeature.Weather
        features.weather.result = WeatherResult.Ok(com.kattappa.assistant.core.testing.sampleWeather())
        val text = say("give me today's briefing").text
        assertThat(text).contains(Phrases.briefingSkipped(com.kattappa.assistant.domain.feature.BriefingSource.Calendar, com.kattappa.assistant.domain.feature.SkipReason.Off, ENGLISH))
    }

    @Test fun briefing_isNotLoud() = runTest {
        features.on += AssistantFeature.Weather
        features.weather.result = WeatherResult.Ok(com.kattappa.assistant.core.testing.sampleWeather())
        assertThat(say("give me today's briefing").loud).isFalse()
    }

    @Test fun notificationBrief_isReadLoud() = runTest {
        features.on += AssistantFeature.Notifications
        features.notifications.items = inbox
        val reply = say("what messages arrived")
        assertThat(reply.text).isEqualTo("You have 4 notifications: 3 from WhatsApp, 1 from Gmail.")
        assertThat(reply.loud).isTrue()
    }

    @Test fun notificationsFromOnePerson_areReadLoud_too() = runTest {
        features.on += AssistantFeature.Notifications
        features.notifications.items = inbox
        assertThat(say("read Harsh's message").loud).isTrue()
    }

    @Test fun noNotifications_isNotShouted() = runTest {
        features.on += AssistantFeature.Notifications
        assertThat(say("what messages arrived").loud).isFalse()
    }

    @Test fun notificationsOff_isNotShouted() = runTest {
        assertThat(say("what messages arrived").loud).isFalse()
    }
}
