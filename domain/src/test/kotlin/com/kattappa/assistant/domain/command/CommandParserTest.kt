package com.kattappa.assistant.domain.command

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp.SMS
import com.kattappa.assistant.core.common.MessagingApp.TELEGRAM
import com.kattappa.assistant.core.common.MessagingApp.WHATSAPP
import com.kattappa.assistant.core.common.MessagingApp.WHATSAPP_BUSINESS
import com.kattappa.assistant.domain.command.Command.Call
import com.kattappa.assistant.domain.command.Command.CallNumber
import com.kattappa.assistant.domain.command.Command.ReadNotifications
import com.kattappa.assistant.domain.command.Command.Flashlight
import com.kattappa.assistant.domain.command.Command.Message
import com.kattappa.assistant.domain.command.Command.OpenApp
import com.kattappa.assistant.domain.command.Command.OpenSystemSettings
import com.kattappa.assistant.domain.command.Command.Question
import com.kattappa.assistant.domain.command.Command.SetAlarm
import com.kattappa.assistant.domain.command.Command.SetTimer
import com.kattappa.assistant.domain.command.Command.Volume
import com.kattappa.assistant.domain.speech.PhraseTestSet
import org.junit.Test

class CommandParserTest {
    private fun parse(s: String) = CommandParser.parse(s)

    // The 90 phrases of the phrase test: every one must be understood as written below.
    private val english: Map<String, Command> = mapOf(
        "open WhatsApp" to OpenApp("whatsapp"),
        "open YouTube" to OpenApp("youtube"),
        "open camera" to OpenApp("camera"),
        "open settings" to Command.OpenKattappaSettings,
        "open Google Maps" to OpenApp("google maps"),
        "call Papa" to Call("papa"),
        "call Mummy" to Call("mummy"),
        "call Harsh" to Call("harsh"),
        "call 98765 43210" to CallNumber("9876543210"),
        "message Harsh on WhatsApp that I will be late" to Message("harsh", "I will be late", WHATSAPP),
        "send SMS to Papa I am on my way" to Message("papa", "I am on my way", SMS),
        "what messages arrived" to ReadNotifications(null),
        "read Harsh's message" to ReadNotifications("harsh"),
        "give me today's briefing" to Command.Briefing,
        "what's the weather" to Command.Weather,
        "what time is it" to Command.TimeNow,
        "turn on the flashlight" to Flashlight(true),
        "turn off the flashlight" to Flashlight(false),
        "volume up" to Volume(VolumeChange.Up),
        "set an alarm for 6 am" to SetAlarm(ClockTime(6, 0)),
        "set a timer for 10 minutes" to SetTimer(600),
        "what's the date today" to Command.DateToday,
        "volume down" to Volume(VolumeChange.Down),
        "cancel that" to Command.Cancel,
        "yes" to Command.Unknown,
        "no" to Command.Unknown,
        "open phone settings" to OpenSystemSettings(SystemPanel.Main),
        "check for updates" to Command.CheckUpdates,
        "call again" to Command.CallAgain,
        "explain quantum computing" to Question("explain quantum computing"),
    )

    @Test fun theTableCoversExactlyThePhraseTest() {
        assertThat(english.keys).containsExactlyElementsIn(PhraseTestSet.forLanguage(AppLanguage.ENGLISH))
    }

    @Test fun english_everyPhrase() = english.forEach { (phrase, expected) -> assertThat(parse(phrase)).isEqualTo(expected) }

    // ---- mixed and romanised speech
    @Test fun romanisedHindi_call() = assertThat(parse("Papa ko call karo")).isEqualTo(Call("papa"))
    @Test fun romanisedHindi_message() =
        assertThat(parse("Harsh ko message karo ki main late hoon")).isEqualTo(Message("harsh", "main late hoon", null))
    @Test fun mixedScript_whatsApp() = assertThat(parse("हर्ष को WhatsApp करो")).isEqualTo(Message("हर्ष", null, WHATSAPP))

    // ---- messages
    @Test fun sms_noSeparator_restIsTheBody() = assertThat(parse("sms papa i am on my way")).isEqualTo(Message("papa", "i am on my way", SMS))
    @Test fun text_noBody() = assertThat(parse("text Harsh")).isEqualTo(Message("harsh", null, null))
    @Test fun appFirst_isAMessage() = assertThat(parse("WhatsApp Harsh")).isEqualTo(Message("harsh", null, WHATSAPP))
    @Test fun telegram() = assertThat(parse("message Harsh on Telegram that hello")).isEqualTo(Message("harsh", "hello", TELEGRAM))
    @Test fun whatsAppBusiness() =
        assertThat(parse("WhatsApp Business message Harsh hello")).isEqualTo(Message("harsh", "hello", WHATSAPP_BUSINESS))
    @Test fun multiWordName_withSeparator() =
        assertThat(parse("message Harsh Patel that I am here")).isEqualTo(Message("harsh patel", "I am here", null))
    @Test fun bodyKeepsTheDictatedCaseAndPunctuation() =
        assertThat(parse("message Mom that I'll be home at 5, okay?")).isEqualTo(Message("mom", "I'll be home at 5, okay?", null))
    @Test fun bodyMayContainDeviceWords_andStaysAMessage() =
        assertThat(parse("message Harsh that turn on the flashlight")).isEqualTo(Message("harsh", "turn on the flashlight", null))
    @Test fun messageWithoutATarget_isNotAMessage() = assertThat(parse("send message")).isEqualTo(Command.Unknown)

    // ---- apps and settings
    @Test fun openCall_isAnAppName() = assertThat(parse("open call")).isEqualTo(OpenApp("call"))
    @Test fun openPhone_isAnAppName() = assertThat(parse("open phone")).isEqualTo(OpenApp("phone"))
    @Test fun openCallOfDuty_isAnAppName() = assertThat(parse("Open Call Of Duty")).isEqualTo(OpenApp("call of duty"))
    @Test fun wifiSettings() = assertThat(parse("open wifi settings")).isEqualTo(OpenSystemSettings(SystemPanel.WiFi))
    @Test fun bluetoothSettings() = assertThat(parse("open bluetooth settings")).isEqualTo(OpenSystemSettings(SystemPanel.Bluetooth))
    @Test fun settingsAlone() = assertThat(parse("settings")).isEqualTo(Command.OpenKattappaSettings)
    @Test fun politeOpen() = assertThat(parse("hey Kattappa can you please open camera")).isEqualTo(OpenApp("camera"))

    // ---- calls
    @Test fun callWithFullName() = assertThat(parse("call Harsh Patel")).isEqualTo(Call("harsh patel"))
    @Test fun callNumber_withCountryCode() = assertThat(parse("call +91 98765 43210")).isEqualTo(CallNumber("+919876543210"))
    @Test fun callNumber_gujaratiDigits() = assertThat(parse("૯૮૭૬૫૪૩૨૧૦ પર ફોન કરો")).isEqualTo(CallNumber("9876543210"))
    @Test fun redial() = assertThat(parse("redial")).isEqualTo(Command.CallAgain)

    // ---- device and information
    @Test fun volumeDown_mute() {
        assertThat(parse("volume down")).isEqualTo(Volume(VolumeChange.Down))
        assertThat(parse("mute")).isEqualTo(Command.Unknown) // needs the word volume/sound
        assertThat(parse("mute the volume")).isEqualTo(Volume(VolumeChange.Mute))
    }
    @Test fun alarmWithoutATime_isNotUnderstood() = assertThat(parse("set an alarm")).isEqualTo(Command.Unknown)
    @Test fun timerWithoutADuration_isNotUnderstood() = assertThat(parse("set a timer")).isEqualTo(Command.Unknown)
    @Test fun date() = assertThat(parse("what's the date today")).isEqualTo(Command.DateToday)
    @Test fun trailingQuestionMark_isAQuestion() = assertThat(parse("is the sky blue?")).isEqualTo(Question("is the sky blue?"))

    // ---- nothing understood
    @Test fun gibberish() = assertThat(parse("blah blah")).isEqualTo(Command.Unknown)
    @Test fun blank() = assertThat(parse("   ")).isEqualTo(Command.Unknown)

    // ---- alternatives
    @Test fun parseBest_prefersTheFirstUnderstoodAlternative() {
        val (command, heard) = CommandParser.parseBest(listOf("cold papaya", "call papa"))
        assertThat(command).isEqualTo(Call("papa"))
        assertThat(heard).isEqualTo("call papa")
    }

    @Test fun parseBest_questionDoesNotBeatARealCommand() {
        val (command, _) = CommandParser.parseBest(listOf("what is camera", "open camera"))
        assertThat(command).isEqualTo(OpenApp("camera"))
    }

    @Test fun parseBest_nothingUnderstood_usesTheFirst() {
        val (command, heard) = CommandParser.parseBest(listOf("blah", "bleh"))
        assertThat(command).isEqualTo(Command.Unknown)
        assertThat(heard).isEqualTo("blah")
    }

    @Test fun parseBest_noAlternatives() = assertThat(CommandParser.parseBest(emptyList())).isEqualTo(Command.Unknown to "")

    // ---- lexicon
    @Test fun knownSpellings_coverTheCommonApps() {
        val whatsapp = Lexicon.knownAppSpellings.getValue("WhatsApp")
        assertThat(whatsapp).contains("व्हाट्सएप")
        assertThat(whatsapp).contains("વોટ્સએપ")
        assertThat(Lexicon.knownAppSpellings.keys).containsAtLeast("YouTube", "Camera", "Google Maps", "Gmail", "Play Store", "Phone", "Messages")
        assertThat(Lexicon.knownAppSpellings.values.all { it.size >= 2 }).isTrue()
    }

    @Test fun synonyms_pointAtTheRightApp() {
        assertThat(Lexicon.appSynonyms["call"]).isEqualTo("Phone")
        assertThat(Lexicon.appSynonyms["sms"]).isEqualTo("Messages")
        assertThat(Lexicon.appSynonyms["photos"]).isEqualTo("Gallery")
    }

    @Test fun weatherAndNotificationVariants() {
        assertThat(CommandParser.parse("temperature")).isEqualTo(Command.Weather)
        assertThat(CommandParser.parse("read messages from harsh")).isEqualTo(ReadNotifications("harsh"))
        assertThat(CommandParser.parse("send a message to harsh")).isInstanceOf(Message::class.java)
    }

    @Test fun calendarToday_inAllThreeLanguages() {
        for (phrase in listOf("what's on my calendar", "do I have any meetings today", "आज का कैलेंडर", "आज की मीटिंग क्या हैं", "મારું કેલેન્ડર", "આજના કાર્યક્રમો શું છે")) {
            assertThat(CommandParser.parse(phrase)).isEqualTo(Command.CalendarToday)
        }
    }

    @Test fun calendarWords_doNotStealOtherCommands() {
        assertThat(CommandParser.parse("set an alarm for the meeting at 6:30 am")).isInstanceOf(Command.SetAlarm::class.java)
        assertThat(CommandParser.parse("message Harsh that the meeting is at 5")).isInstanceOf(Message::class.java)
        assertThat(CommandParser.parse("open calendar")).isEqualTo(OpenApp("calendar"))
    }

    @Test fun briefing_bareWordsAndPhrases() {
        for (phrase in listOf("briefing", "morning briefing", "ब्रीफिंग", "બ્રીફિંગ")) {
            assertThat(CommandParser.parse(phrase)).isEqualTo(Command.Briefing)
        }
    }
}
