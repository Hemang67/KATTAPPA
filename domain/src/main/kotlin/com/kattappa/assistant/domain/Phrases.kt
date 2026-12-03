package com.kattappa.assistant.domain

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.AppLanguage.ENGLISH
import com.kattappa.assistant.domain.command.ClockTime
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.BriefingSource
import com.kattappa.assistant.domain.feature.CalendarEvent
import com.kattappa.assistant.domain.feature.SkipReason
import com.kattappa.assistant.domain.feature.NotificationItem
import java.time.ZoneId
import com.kattappa.assistant.domain.feature.WeatherReport
import com.kattappa.assistant.domain.command.VolumeChange
import com.kattappa.assistant.domain.command.BrightnessChange
import com.kattappa.assistant.domain.command.GlobalPhoneAction
import com.kattappa.assistant.domain.command.MediaKey
import com.kattappa.assistant.domain.command.SystemPanel
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * Everything KATTAPPA says, in English, Hindi and Gujarati.
 * The Hindi and Gujarati wording is a first draft for the owner to review.
 */
object Phrases {

    fun heard(text: String, l: AppLanguage): String = when (l) {
        ENGLISH -> "I heard: \"$text\". Understanding commands arrives in phase 3."
    }

    /** Said (and shown) as a turn starts, so the owner knows KATTAPPA woke and is about to listen. */
    fun listening(l: AppLanguage) = pick(l, "Yes boss, I'm listening.", "जी बॉस, मैं सुन रहा हूँ।", "હા બોસ, હું સાંભળું છું.")

    fun didNotHear(l: AppLanguage) = pick(l, "I didn't hear anything.", "मुझे कुछ सुनाई नहीं दिया।", "મને કંઈ સંભળાયું નહીં.")

    fun didNotCatch(l: AppLanguage) = pick(
        l,
        "I didn't catch that. Please try again.",
        "मैं समझ नहीं पाया। फिर से कहिए।",
        "હું સમજી ન શક્યો. ફરી કહો.",
    )

    fun micNeeded(l: AppLanguage) = pick(
        l,
        "I need microphone permission to listen.",
        "सुनने के लिए मुझे माइक्रोफ़ोन की अनुमति चाहिए।",
        "સાંભળવા માટે મને માઇક્રોફોનની પરવાનગી જોઈએ.",
    )

    fun downloadNeeded(l: AppLanguage) = pick(
        l,
        "This language isn't downloaded for offline use yet.",
        "यह भाषा अभी ऑफ़लाइन उपयोग के लिए डाउनलोड नहीं हुई है।",
        "આ ભાષા હજી ઑફલાઇન ઉપયોગ માટે ડાઉનલોડ થઈ નથી.",
    )

    fun onlineConsentNeeded(l: AppLanguage) = pick(
        l,
        "This language needs Google's online recognition. Allow it?",
        "इस भाषा के लिए Google की ऑनलाइन पहचान चाहिए। अनुमति दें?",
        "આ ભાષા માટે Google ની ઑનલાઇન ઓળખ જોઈએ. મંજૂરી આપશો?",
    )

    fun network(l: AppLanguage) = pick(
        l,
        "I couldn't reach the speech service. Check your connection.",
        "स्पीच सेवा से जुड़ नहीं पाया। इंटरनेट जाँचिए।",
        "સ્પીચ સેવા સાથે જોડાઈ ન શક્યો. ઇન્ટરનેટ તપાસો.",
    )

    fun busy(l: AppLanguage) = pick(
        l,
        "Speech recognition is busy. Try again in a moment.",
        "स्पीच पहचान अभी व्यस्त है। थोड़ी देर में फिर कोशिश करें।",
        "સ્પીચ ઓળખ હમણાં વ્યસ્ત છે. થોડી વારમાં ફરી પ્રયાસ કરો.",
    )

    fun recognizerMissing(l: AppLanguage) = pick(
        l,
        "Speech recognition isn't available on this phone. You can still type.",
        "इस फ़ोन पर स्पीच पहचान उपलब्ध नहीं है। आप टाइप कर सकते हैं।",
        "આ ફોન પર સ્પીચ ઓળખ ઉપલબ્ધ નથી. તમે ટાઇપ કરી શકો છો.",
    )

    fun unavailable(l: AppLanguage) = pick(
        l,
        "I can't recognise this language on this phone.",
        "मैं इस फ़ोन पर यह भाषा नहीं पहचान सकता।",
        "હું આ ફોન પર આ ભાષા ઓળખી શકતો નથી.",
    )

    fun voiceMissing(l: AppLanguage) = pick(
        l,
        "No voice is installed for this language.",
        "इस भाषा के लिए कोई आवाज़ इंस्टॉल नहीं है।",
        "આ ભાષા માટે કોઈ અવાજ ઇન્સ્ટોલ નથી.",
    )

    /** Spoken by the voice preview. */
    fun sample(l: AppLanguage) = pick(
        l,
        "Hello, I am KATTAPPA. How can I help you?",
        "नमस्ते, मैं कटप्पा हूँ। मैं आपकी क्या मदद कर सकता हूँ?",
        "નમસ્તે, હું કટપ્પા છું. હું તમારી શું મદદ કરી શકું?",
    )

    fun openingSettings(l: AppLanguage) = pick(l, "Opening settings.", "सेटिंग्स खोल रहा हूँ।", "સેટિંગ્સ ખોલું છું.")

    // ======================================================================================
    // Phone actions (phase 3)
    // ======================================================================================

    // ---- apps

    fun opening(app: String, l: AppLanguage) = pick(l, "Opening $app.", "$app खोल रहा हूँ।", "$app ખોલું છું.")

    fun appNotFound(name: String, l: AppLanguage) =
        pick(l, "I couldn't find $name.", "मुझे $name नहीं मिला।", "મને $name મળ્યું નહીં.")

    fun didYouMeanApp(name: String, suggestion: String, l: AppLanguage) = pick(
        l,
        "I couldn't find $name. Did you mean $suggestion?",
        "मुझे $name नहीं मिला। क्या आपका मतलब $suggestion है?",
        "મને $name મળ્યું નહીં. શું તમારો મતલબ $suggestion છે?",
    )

    fun whichOne(options: List<String>, l: AppLanguage): String {
        val choices = orList(options, l)
        return pick(l, "Which one: $choices?", "कौन सा: $choices?", "કયું: $choices?")
    }

    fun rememberAlias(alias: String, target: String, l: AppLanguage) = pick(
        l,
        "Should I remember that $alias means $target?",
        "क्या मैं याद रखूँ कि $alias का मतलब $target है?",
        "શું હું યાદ રાખું કે $alias એટલે $target?",
    )

    fun remembered(l: AppLanguage) = pick(l, "Okay, I'll remember that.", "ठीक है, मैं याद रखूँगा।", "ઠીક છે, હું યાદ રાખીશ.")

    // ---- contacts and calls

    fun contactNotFound(name: String, l: AppLanguage) = pick(
        l,
        "I couldn't find $name in your contacts.",
        "आपके कॉन्टैक्ट्स में मुझे $name नहीं मिला।",
        "તમારા કોન્ટેક્ટ્સમાં મને $name મળ્યું નહીં.",
    )

    fun didYouMeanContact(name: String, suggestion: String, l: AppLanguage) = pick(
        l,
        "I couldn't find $name. Did you mean $suggestion?",
        "मुझे $name नहीं मिला। क्या आपका मतलब $suggestion है?",
        "મને $name મળ્યું નહીં. શું તમારો મતલબ $suggestion છે?",
    )

    fun contactsPermission(l: AppLanguage) = pick(
        l,
        "I need permission to read your contacts.",
        "आपके कॉन्टैक्ट्स देखने के लिए मुझे अनुमति चाहिए।",
        "તમારા કોન્ટેક્ટ્સ જોવા માટે મને પરવાનગી જોઈએ.",
    )

    fun whichNumber(name: String, labels: List<String>, l: AppLanguage): String {
        val choices = orList(labels, l)
        return pick(l, "Which number for $name: $choices?", "$name का कौन सा नंबर: $choices?", "$name નો કયો નંબર: $choices?")
    }

    fun dialerOpen(name: String, l: AppLanguage) =
        pick(l, "The dialler is open for $name.", "$name के लिए डायलर खुला है।", "$name માટે ડાયલર ખુલ્લું છે.")

    fun confirmCall(name: String, l: AppLanguage) = pick(l, "Call $name?", "$name को कॉल करूँ?", "$name ને કૉલ કરું?")

    fun calling(name: String, l: AppLanguage) =
        pick(l, "Calling $name.", "$name को कॉल कर रहा हूँ।", "$name ને કૉલ કરું છું.")

    fun confirmNumber(spokenDigits: String, l: AppLanguage) = pick(
        l,
        "Call $spokenDigits? Say yes to dial.",
        "$spokenDigits पर कॉल करूँ? डायल करने के लिए हाँ कहिए।",
        "$spokenDigits પર કૉલ કરું? ડાયલ કરવા માટે હા કહો.",
    )

    fun noCallToRepeat(l: AppLanguage) = pick(
        l,
        "I haven't called anyone yet.",
        "मैंने अभी तक किसी को कॉल नहीं किया है।",
        "મેં હજી સુધી કોઈને કૉલ કર્યો નથી.",
    )

    fun callPermission(l: AppLanguage) = pick(
        l,
        "I need permission to place calls directly.",
        "सीधे कॉल करने के लिए मुझे अनुमति चाहिए।",
        "સીધો કૉલ કરવા માટે મને પરવાનગી જોઈએ.",
    )

    // ---- messages (KATTAPPA prepares them; the owner taps send, so nothing here says "sent")

    fun askBody(name: String, l: AppLanguage) =
        pick(l, "What should I tell $name?", "$name को क्या संदेश भेजूँ?", "$name ને શું સંદેશ મોકલું?")

    fun confirmMessage(app: String, name: String, body: String, l: AppLanguage) = pick(
        l,
        "$app message to $name: $body. Say yes to open it.",
        "$app पर $name को संदेश: $body। खोलने के लिए हाँ कहिए।",
        "$app પર $name ને સંદેશ: $body. ખોલવા માટે હા કહો.",
    )

    fun messageReady(app: String, name: String, l: AppLanguage) = pick(
        l,
        "$app is open with your message to $name. Tap send.",
        "$app में $name के लिए संदेश तैयार है। भेजें दबाइए।",
        "$app માં $name માટે સંદેશ તૈયાર છે. મોકલો દબાવો.",
    )

    fun telegramChooseChat(name: String, l: AppLanguage) = pick(
        l,
        "Telegram is open with your message. Choose $name's chat.",
        "टेलीग्राम में संदेश तैयार है। $name की चैट चुनिए।",
        "ટેલિગ્રામમાં સંદેશ તૈયાર છે. $name ની ચેટ પસંદ કરો.",
    )

    fun appNotInstalled(app: String, l: AppLanguage) = pick(
        l,
        "$app isn't installed on this phone.",
        "इस फ़ोन में $app इंस्टॉल नहीं है।",
        "આ ફોનમાં $app ઇન્સ્ટોલ નથી.",
    )

    fun offerSms(app: String, l: AppLanguage) = pick(
        l,
        "Shall I prepare it as an SMS instead of $app?",
        "क्या मैं इसे $app की जगह एसएमएस के रूप में तैयार करूँ?",
        "શું હું તેને $app ને બદલે એસએમએસ તરીકે તૈયાર કરું?",
    )

    // ---- device

    fun flashlight(on: Boolean, l: AppLanguage) =
        if (on) pick(l, "Flashlight on.", "टॉर्च चालू।", "ટોર્ચ ચાલુ.") else pick(l, "Flashlight off.", "टॉर्च बंद।", "ટોર્ચ બંધ.")

    fun noFlashlight(l: AppLanguage) = pick(
        l,
        "This phone doesn't have a flashlight I can use.",
        "इस फ़ोन में मेरे उपयोग लायक टॉर्च नहीं है।",
        "આ ફોનમાં મારા ઉપયોગ માટે ટોર્ચ નથી.",
    )

    fun volume(change: VolumeChange, l: AppLanguage) = when (change) {
        VolumeChange.Up -> pick(l, "Volume up.", "आवाज़ बढ़ा दी।", "અવાજ વધાર્યો.")
        VolumeChange.Down -> pick(l, "Volume down.", "आवाज़ कम कर दी।", "અવાજ ઘટાડ્યો.")
        VolumeChange.Mute -> pick(l, "Muted.", "आवाज़ बंद कर दी।", "અવાજ બંધ કર્યો.")
    }

    /** Says what is being done, not that it is finished: the Clock app has the last word. */
    fun alarmSet(time: ClockTime, l: AppLanguage): String {
        val at = timeBase(time, l)
        return pick(l, "Setting an alarm for $at.", "$at बजे का अलार्म लगा रहा हूँ।", "$at વાગ્યાનું એલાર્મ મૂકું છું.")
    }

    fun timerSet(seconds: Int, l: AppLanguage): String {
        val length = durationText(seconds, l)
        return pick(l, "Setting a timer for $length.", "$length का टाइमर लगा रहा हूँ।", "$length નું ટાઈમર મૂકું છું.")
    }

    fun timeNow(time: ClockTime, l: AppLanguage): String {
        val at = timeBase(time, l)
        return pick(l, "It's $at.", "अभी $at बजे हैं।", "અત્યારે $at વાગ્યા છે.")
    }

    fun dateToday(date: LocalDate, l: AppLanguage): String {
        val day = date.dayOfMonth
        val year = date.year
        return when (l) {
            ENGLISH -> {
                val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                val month = date.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                "Today is $weekday, $day $month $year."
            }
        }
    }

    /** "10 minutes", "1 hour 30 minutes", "10 मिनट", "1 કલાક 30 મિનિટ". */
    fun durationText(seconds: Int, l: AppLanguage): String {
        val hours = seconds / 3600
        val minutes = seconds % 3600 / 60
        val secs = seconds % 60
        val parts = buildList {
            if (hours > 0) add(unitText(hours, l, "hour", "hours", "घंटा", "घंटे", "કલાક"))
            if (minutes > 0) add(unitText(minutes, l, "minute", "minutes", "मिनट", "मिनट", "મિનિટ"))
            if (secs > 0 || isEmpty()) add(unitText(secs, l, "second", "seconds", "सेकंड", "सेकंड", "સેકન્ડ"))
        }
        return parts.joinToString(" ")
    }

    // ---- preferences and updates

    /** Spoken in the language that was just chosen. */
    fun languageChanged(l: AppLanguage) =
        pick(l, "I'll speak English now.", "अब मैं हिंदी में बोलूँगा।", "હવે હું ગુજરાતીમાં બોલીશ.")

    fun checkingUpdates(l: AppLanguage) = pick(l, "Checking for updates.", "अपडेट जाँच रहा हूँ।", "અપડેટ તપાસું છું.")

    // ---- questions

    fun questionOffline(l: AppLanguage) = pick(
        l,
        "I can't answer that offline. Shall I search the web?",
        "मैं इसका जवाब ऑफ़लाइन नहीं दे सकता। क्या वेब पर खोजूँ?",
        "હું તેનો જવાબ ઑફલાઇન આપી શકતો નથી. શું વેબ પર શોધું?",
    )

    fun searching(query: String, l: AppLanguage) =
        pick(l, "Searching the web for $query.", "वेब पर $query खोज रहा हूँ।", "વેબ પર $query શોધું છું.")

    // ---- conversation

    fun notUnderstood(l: AppLanguage) = pick(
        l,
        "I didn't understand that. You can say \"open WhatsApp\" or \"call Papa\".",
        "मैं समझ नहीं पाया। आप कह सकते हैं \"व्हाट्सएप खोलो\" या \"पापा को कॉल करो\"।",
        "હું સમજી શક્યો નહીં. તમે કહી શકો છો \"વોટ્સએપ ખોલો\" અથવા \"પપ્પાને ફોન કરો\".",
    )

    // ---- weather

    fun weatherNow(r: WeatherReport, l: AppLanguage): String {
        val condition = weatherCondition(r.code, l)
        return pick(
            l,
            "In ${r.placeName} it is ${r.temperatureC} degrees and $condition. Feels like ${r.feelsLikeC}. " +
                "Today's high is ${r.highC}, low ${r.lowC}, with a ${r.rainChancePercent} percent chance of rain.",
            "${r.placeName} में अभी ${r.temperatureC} डिग्री है और मौसम $condition है। महसूस ${r.feelsLikeC} डिग्री जैसा हो रहा है। " +
                "आज का अधिकतम ${r.highC}, न्यूनतम ${r.lowC} डिग्री है, और बारिश की संभावना ${r.rainChancePercent} प्रतिशत है।",
            "${r.placeName} માં અત્યારે ${r.temperatureC} ડિગ્રી છે અને હવામાન $condition છે. ${r.feelsLikeC} ડિગ્રી જેવું લાગે છે. " +
                "આજનું મહત્તમ ${r.highC}, લઘુત્તમ ${r.lowC} ડિગ્રી છે, અને વરસાદની શક્યતા ${r.rainChancePercent} ટકા છે.",
        )
    }

    /** A WMO weather code as an adjective that fits "it is 31 degrees and …". Unknown codes read as "mixed". */
    fun weatherCondition(code: Int, l: AppLanguage): String = when (code) {
        0 -> pick(l, "clear", "साफ़", "સ્વચ્છ")
        1 -> pick(l, "mostly clear", "ज़्यादातर साफ़", "મોટે ભાગે સ્વચ્છ")
        2 -> pick(l, "partly cloudy", "आंशिक रूप से बादल वाला", "આંશિક વાદળછાયું")
        3 -> pick(l, "cloudy", "बादलों से घिरा", "વાદળછાયું")
        45, 48 -> pick(l, "foggy", "कोहरे वाला", "ધુમ્મસવાળું")
        51, 53, 55 -> pick(l, "drizzly", "बूँदाबाँदी वाला", "ઝરમર વરસાદવાળું")
        56, 57, 66, 67 -> pick(l, "icy with freezing rain", "जमने वाली बारिश वाला", "થીજવી દેતા વરસાદવાળું")
        61, 63, 65 -> pick(l, "rainy", "बारिश वाला", "વરસાદી")
        71, 73, 75, 77, 85, 86 -> pick(l, "snowy", "बर्फ़ीला", "બરફવાળું")
        80, 81, 82 -> pick(l, "showery", "बौछारों वाला", "ઝાપટાંવાળું")
        95, 96, 99 -> pick(l, "stormy", "आंधी-तूफ़ान वाला", "વાવાઝોડાવાળું")
        else -> pick(l, "mixed", "मिला-जुला", "મિશ્ર")
    }

    fun weatherNoLocation(l: AppLanguage) = pick(
        l,
        "I don't know where you are. Choose a place for the weather in Settings.",
        "मुझे नहीं पता आप कहाँ हैं। सेटिंग्स में मौसम के लिए जगह चुनिए।",
        "મને ખબર નથી તમે ક્યાં છો. સેટિંગ્સમાં હવામાન માટે જગ્યા પસંદ કરો.",
    )

    fun weatherUnreachable(l: AppLanguage) = pick(
        l,
        "I couldn't reach the weather service just now. Please try again later.",
        "मैं अभी मौसम सेवा तक नहीं पहुँच पाया। कृपया बाद में फिर कोशिश कीजिए।",
        "હું હમણાં હવામાન સેવા સુધી પહોંચી શક્યો નહીં. કૃપા કરીને પછી ફરી પ્રયાસ કરો.",
    )

    // ---- calendar

    fun calendarEmpty(l: AppLanguage) = pick(
        l,
        "You have nothing scheduled today.",
        "आज आपका कुछ भी तय नहीं है।",
        "આજે તમારું કંઈ નક્કી નથી.",
    )

    /** Reads up to five events, then counts the rest. [zone] is where the times are said. */
    fun calendarToday(events: List<CalendarEvent>, l: AppLanguage, zone: ZoneId): String {
        val n = events.size
        val spoken = events.take(MAX_SPOKEN_EVENTS)
        val rest = n - spoken.size
        val parts = spoken.map { eventPart(it, l, zone) }
        return when (l) {
            ENGLISH -> {
                val list = if (n == 1) ": ${parts.single()}." else ". " + parts.joinToString(", then ") + (if (rest > 0) ", and $rest more" else "") + "."
                (if (n == 1) "You have 1 event today" else "You have $n events today") + list
            }
        }
    }

    private fun eventPart(e: CalendarEvent, l: AppLanguage, zone: ZoneId): String {
        if (e.allDay) return pick(l, "${e.title} all day", "${e.title} पूरे दिन", "${e.title} આખો દિવસ")
        val start = java.time.Instant.ofEpochMilli(e.startMillis).atZone(zone)
        val time = eventTime(ClockTime(start.hour, start.minute), l)
        return pick(l, "${e.title} at $time", "${e.title} $time बजे", "${e.title} $time વાગ્યે")
    }

    /** "9:30 AM", "4 PM" (a whole hour drops ":00"); Hindi and Gujarati name the part of the day. */
    private fun eventTime(time: ClockTime, l: AppLanguage): String = timeBase(time, l).replace(":00", "")

    // ---- morning briefing

    fun briefingIntro(date: LocalDate, l: AppLanguage): String =
        pick(l, "Good morning.", "सुप्रभात।", "સુપ્રભાત.") + " " + dateToday(date, l)

    /** The notification text posted at the briefing time. */
    fun briefingReady(l: AppLanguage) = pick(
        l,
        "Good morning, your briefing is ready ▶",
        "सुप्रभात, आपकी ब्रीफिंग तैयार है ▶",
        "સુપ્રભાત, તમારી બ્રીફિંગ તૈયાર છે ▶",
    )

    /** The always-visible notification while the wake word is listening. */
    fun wakeWordListening(l: AppLanguage) = pick(
        l,
        "KATTAPPA is listening for “Hey Kattappa”",
        "KATTAPPA “हे कट्टप्पा” सुनने के लिए तैयार है",
        "KATTAPPA “હે કટ્ટપ્પા” સાંભળવા તૈયાર છે",
    )

    /** The notification's button that switches the wake word off. */
    fun wakeWordStop(l: AppLanguage) = pick(l, "Turn off", "बंद करें", "બંધ કરો")

    /** One sentence naming a briefing source that was left out, and why. */
    fun briefingSkipped(source: BriefingSource, reason: SkipReason, l: AppLanguage): String {
        val what = when (source) {
            BriefingSource.Weather -> pick(l, "the weather", "मौसम", "હવામાન")
            BriefingSource.Calendar -> pick(l, "your calendar", "आपका कैलेंडर", "તમારું કેલેન્ડર")
            BriefingSource.Notifications -> pick(l, "your notifications", "आपके नोटिफिकेशन", "તમારા નોટિફિકેશન")
        }
        val why = when (reason) {
            SkipReason.Off -> pick(l, "it is off", "यह बंद है", "તે બંધ છે")
            SkipReason.Locked -> pick(l, "your phone is locked", "आपका फ़ोन लॉक है", "તમારો ફોન લૉક છે")
            SkipReason.Failed -> pick(l, "I couldn't get it", "मैं इसे नहीं ला पाया", "હું તે મેળવી શક્યો નહીં")
        }
        return pick(l, "I skipped $what because $why.", "मैंने $what छोड़ दिया क्योंकि $why।", "મેં $what છોડી દીધું કારણ કે $why.")
    }

    // ---- notifications

    fun noNotifications(l: AppLanguage) = pick(l, "You have no new notifications.", "आपके कोई नए नोटिफिकेशन नहीं हैं।", "તમારા કોઈ નવા નોટિફિકેશન નથી.")

    fun noNotificationsFrom(sender: String, l: AppLanguage) = pick(
        l,
        "I don't see any notifications from $sender.",
        "मुझे $sender का कोई नोटिफिकेशन नहीं दिख रहा।",
        "મને $sender તરફથી કોઈ નોટિફિકેશન દેખાતું નથી.",
    )

    /** "You have 3 notifications: 2 from WhatsApp, 1 from Gmail." Apps are ordered by their newest notification. */
    fun notificationsSummary(items: List<NotificationItem>, l: AppLanguage): String {
        val n = items.size
        val perApp = items.groupingBy { it.appLabel }.eachCount().entries.toList() // keeps first-seen (newest) order
        val shown = perApp.take(MAX_SPOKEN_APPS)
        val moreApps = perApp.size - shown.size
        if (n == 1) {
            val app = shown.single().key
            return pick(l, "You have 1 notification, from $app.", "आपके पास 1 नोटिफिकेशन है, $app से।", "તમારી પાસે 1 નોટિફિકેશન છે, $app તરફથી.")
        }
        val en = shown.joinToString(", ") { "${it.value} from ${it.key}" } + (if (moreApps > 0) ", and $moreApps more apps" else "")
        val hi = shown.joinToString(", ") { "${it.key} से ${it.value}" } + (if (moreApps > 0) ", और $moreApps और ऐप" else "")
        val gu = shown.joinToString(", ") { "${it.key} તરફથી ${it.value}" } + (if (moreApps > 0) ", અને $moreApps વધુ એપ" else "")
        return pick(
            l,
            "You have $n notifications: $en.",
            "आपके $n नोटिफिकेशन हैं: $hi।",
            "તમારી પાસે $n નોટિફિકેશન છે: $gu.",
        )
    }

    /** [texts] are in the order to be read (oldest first). */
    fun notificationsFrom(sender: String, texts: List<String>, l: AppLanguage): String {
        val body = texts.joinToString(" ") { if (it.trimEnd().last() in ".!?।") it.trim() else it.trim() + "." }
        return pick(l, "From $sender: $body", "$sender की ओर से: $body", "$sender તરફથી: $body")
    }

    /** Said instead of reading private information while the phone is locked. */
    fun needUnlock(l: AppLanguage) = pick(
        l,
        "Please unlock your phone first, then ask again.",
        "कृपया पहले अपना फ़ोन अनलॉक कीजिए, फिर दोबारा पूछिए।",
        "કૃપા કરીને પહેલા તમારો ફોન અનલૉક કરો, પછી ફરી પૂછો.",
    )

    /** What KATTAPPA says when a feature is asked for but is not switched on (or its permission is gone). */
    fun featureOff(feature: AssistantFeature, l: AppLanguage) = when (feature) {
        AssistantFeature.Weather -> pick(
            l,
            "Weather is off. You can turn it on in Settings.",
            "मौसम बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं।",
            "હવામાન બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો.",
        )
        AssistantFeature.Calendar -> pick(
            l,
            "Calendar is off. You can turn it on in Settings.",
            "कैलेंडर बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं।",
            "કેલેન્ડર બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો.",
        )
        AssistantFeature.Briefing -> pick(
            l,
            "The morning briefing is off. You can turn it on in Settings.",
            "सुबह की ब्रीफिंग बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं।",
            "સવારની બ્રીફિંગ બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો.",
        )
        AssistantFeature.Notifications -> pick(
            l,
            "Notification reading is off. You can turn it on in Settings.",
            "नोटिफिकेशन पढ़ना बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं।",
            "નોટિફિકેશન વાંચવાનું બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો.",
        )
        AssistantFeature.WakeWord -> pick(
            l,
            "The wake word is off. You can turn it on in Settings.",
            "वेक वर्ड बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं।",
            "વેક વર્ડ બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો.",
        )
        AssistantFeature.PhoneLock -> pick(
            l,
            "Phone lock is off. You can turn it on in Settings.",
            "",
            "",
        )
        AssistantFeature.PowerButton -> pick(
            l,
            "The power-button assistant is off. You can turn it on in Settings.",
            "पावर-बटन असिस्टेंट बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं।",
            "પાવર-બટન આસિસ્ટન્ટ બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો.",
        )
    }

    fun cancelled(l: AppLanguage) = pick(l, "Cancelled.", "रद्द कर दिया।", "રદ કર્યું.")

    fun sayYesOrNo(l: AppLanguage) = pick(l, "Please say yes or no.", "कृपया हाँ या नहीं कहिए।", "કૃપા કરીને હા કે ના કહો.")

    fun failed(l: AppLanguage) = pick(l, "Sorry, that didn't work.", "माफ़ कीजिए, यह नहीं हो पाया।", "માફ કરજો, આ થઈ શક્યું નહીં.")

    // ---- helpers

    /** "A, B or C" in the language's own word for "or". */
    private fun orList(items: List<String>, l: AppLanguage): String {
        if (items.size <= 1) return items.firstOrNull().orEmpty()
        val or = pick(l, "or", "या", "અથવા")
        return items.dropLast(1).joinToString(", ") + " $or " + items.last()
    }

    /** 12-hour time; Hindi and Gujarati also name the part of the day ("शाम 6:30", "સાંજે 6:30"). */
    private fun timeBase(time: ClockTime, l: AppLanguage): String {
        val hour12 = if (time.hour % 12 == 0) 12 else time.hour % 12
        val clock = "$hour12:${time.minute.toString().padStart(2, '0')}"
        return when (l) {
            ENGLISH -> "$clock ${if (time.hour < 12) "AM" else "PM"}"
        }
    }

    private fun hindiPartOfDay(hour: Int) = when (hour) {
        in 5..11 -> "सुबह"
        in 12..15 -> "दोपहर"
        in 16..19 -> "शाम"
        else -> "रात"
    }

    private fun gujaratiPartOfDay(hour: Int) = when (hour) {
        in 5..11 -> "સવારે"
        in 12..15 -> "બપોરે"
        in 16..19 -> "સાંજે"
        else -> "રાત્રે"
    }

    private fun unitText(n: Int, l: AppLanguage, one: String, many: String, hindiOne: String, hindiMany: String, gujarati: String) =
        when (l) {
            ENGLISH -> "$n ${if (n == 1) one else many}"
        }

    private val HINDI_WEEKDAYS = listOf("सोमवार", "मंगलवार", "बुधवार", "गुरुवार", "शुक्रवार", "शनिवार", "रविवार")
    private val HINDI_MONTHS = listOf(
        "जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर",
    )
    private val GUJARATI_WEEKDAYS = listOf("સોમવાર", "મંગળવાર", "બુધવાર", "ગુરુવાર", "શુક્રવાર", "શનિવાર", "રવિવાર")
    private val GUJARATI_MONTHS = listOf(
        "જાન્યુઆરી", "ફેબ્રુઆરી", "માર્ચ", "એપ્રિલ", "મે", "જૂન", "જુલાઈ", "ઑગસ્ટ", "સપ્ટેમ્બર", "ઑક્ટોબર", "નવેમ્બર", "ડિસેમ્બર",
    )

    // ======================================================================================
    // Phone controls (phase 6c). Each says what is being done, never more than that.
    // ======================================================================================

    fun openingPanel(panel: SystemPanel, l: AppLanguage) = when (panel) {
        SystemPanel.Main -> openingSettings(l)
        SystemPanel.WiFi -> english(l, "Opening Wi-Fi settings.")
        SystemPanel.Bluetooth -> english(l, "Opening Bluetooth settings.")
        SystemPanel.Hotspot -> english(l, "Opening hotspot settings.")
        SystemPanel.Airplane -> english(l, "Opening airplane mode settings.")
        SystemPanel.Nfc -> english(l, "Opening NFC settings.")
        SystemPanel.Location -> english(l, "Opening location settings.")
    }

    fun brightness(change: BrightnessChange, l: AppLanguage) = when (change) {
        BrightnessChange.Up -> english(l, "Brightness up.")
        BrightnessChange.Down -> english(l, "Brightness down.")
        BrightnessChange.Max -> english(l, "Brightness at maximum.")
        BrightnessChange.Min -> english(l, "Brightness at minimum.")
    }

    fun brightnessNeedsAccess(l: AppLanguage) =
        english(l, "I need permission to change settings first. I've opened the screen: allow KATTAPPA, then ask again.")

    fun media(key: MediaKey, l: AppLanguage) = when (key) {
        MediaKey.PlayPause -> english(l, "Okay.")
        MediaKey.Next -> english(l, "Next track.")
        MediaKey.Previous -> english(l, "Previous track.")
    }

    fun batteryLevel(percent: String, l: AppLanguage) = english(l, "Battery is at $percent percent.")

    fun phoneAction(action: GlobalPhoneAction, l: AppLanguage) = when (action) {
        GlobalPhoneAction.Lock -> ""
        GlobalPhoneAction.Screenshot -> english(l, "Taking a screenshot.")
        GlobalPhoneAction.Notifications -> english(l, "Opening your notifications.")
        GlobalPhoneAction.QuickSettings -> english(l, "Opening quick settings.")
    }

    fun phoneLockUnavailable(l: AppLanguage) =
        english(l, "Phone lock isn't ready. Turn on Phone lock in Settings and allow KATTAPPA in Android's Accessibility screen.")

    private fun english(l: AppLanguage, text: String) = when (l) {
        ENGLISH -> text
    }

    private fun pick(l: AppLanguage, english: String, hindi: String, gujarati: String) = when (l) {
        ENGLISH -> english
    }

    private const val MAX_SPOKEN_EVENTS = 5
    private const val MAX_SPOKEN_APPS = 5
}
