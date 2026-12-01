package com.kattappa.assistant.domain.command

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.text.TextNormalizer

/**
 * The words the parser listens for, in English, Hindi and Gujarati together (so mixed sentences
 * work). Every entry is normalised the same way as the spoken text, so spelling variants that
 * the normaliser folds together (nukta, chandrabindu) match automatically.
 */
object Lexicon {
    private fun words(vararg w: String): Set<String> = w.map(TextNormalizer::normalize).toSet()

    // ---- answers to a question
    val yesWords = words(
        "yes", "yeah", "yep", "yup", "ok", "okay", "sure", "haan", "han", "ha", "haa",
        "हाँ", "हां", "हा", "ठीक", "ठीक है", "जी", "जी हाँ", "जी हां", "बिल्कुल",
        "હા", "જી", "બરાબર", "ઠીક છે", "ચોક્કસ",
    )
    val noWords = words("no", "nope", "nah", "nahi", "na", "नहीं", "नही", "ना", "ના", "નહીં", "નહિ")

    // ---- whole-utterance and simple triggers
    val cancelPhrases = words(
        "cancel", "cancel that", "cancel it", "stop", "never mind", "nevermind", "forget it",
        "रद्द करो", "रद्द", "रहने दो", "रुको", "रुक जाओ", "छोड़ो", "बस",
        "રહેવા દો", "રદ કરો", "જવા દો",
    )
    val updateWords = words("update", "updates", "अपडेट", "અપડેટ")
    val checkWords = words("check", "चेक", "जांच", "ચેક", "તપાસ")
    val speakVerbs = words("speak", "talk", "switch", "change", "बोलो", "बोलिए", "बात", "बदलो", "બોલો", "વાત", "સ્વિચ", "bolo", "boliye")

    /** Language word stems (a stem also matches Gujarati suffixes: "ગુજરાતીમાં"). */
    val languageStems: List<Pair<AppLanguage, Set<String>>> = listOf(
        AppLanguage.ENGLISH to words("english", "इंग्लिश", "अंग्रेजी", "અંગ્રેજી", "ઇંગ્લિશ"),
    )

    // ---- information, coming in later phases
    val weatherWords = words("weather", "temperature", "मौसम", "तापमान", "હવામાન", "તાપમાન")
    val briefingWords = words("briefing", "brief", "ब्रीफिंग", "ब्रिफिंग", "બ્રીફિંગ", "બ્રિફિંગ")
    val messageNouns = words("message", "messages", "msg", "notification", "notifications", "मैसेज", "नोटिफिकेशन", "મેસેજ", "નોટિફિકેશન")
    val readOrArrive = words(
        "arrived", "arrive", "arrives", "read", "new", "received", "आए", "आये", "आया", "आई", "पढ़ो", "सुनाओ",
        "આવ્યા", "આવ્યો", "આવી", "વાંચો", "સંભળાવો",
    )

    // ---- device
    val torchWords = words("flashlight", "torch", "flash", "फ्लैशलाइट", "फ्लैश", "टॉर्च", "टोर्च", "ટોર્ચ", "ફ્લેશલાઇટ", "ફ્લેશ")
    val onWords = words("on", "start", "चालू", "शुरू", "जलाओ", "जला", "ચાલુ", "શરૂ")
    val offWords = words("off", "stop", "बंद", "बुझाओ", "बुझा", "બંધ", "બુઝાવો")
    val volumeWords = words("volume", "sound", "आवाज़", "ध्वनि", "वॉल्यूम", "वोल्यूम", "અવાજ", "વોલ્યુમ", "વૉલ્યુમ")
    val volumeUp = words("up", "increase", "raise", "louder", "higher", "बढ़ाओ", "बढ़ा", "बढ़ाइए", "बढ़ाना", "વધારો", "વધાર")
    val volumeDown = words("down", "decrease", "lower", "reduce", "quieter", "softer", "कम", "घटाओ", "घटा", "घटाइए", "ઘટાડો", "ઘટાડ", "ઓછો")
    val volumeMute = words("mute", "silent", "म्यूट", "खामोश", "મ્યુટ", "શાંત")
    val alarmWords = words("alarm", "अलार्म", "अलारम", "એલાર્મ", "અલાર્મ")
    val timerWords = words("timer", "countdown", "टाइमर", "टायमर", "ટાઈમર", "ટાઇમર")
    val whatWords = words("what", "whats", "which", "current", "tell")
    val dateWords = words("date", "तारीख", "તારીખ")

    /** "what's on my calendar", "any meetings today". */
    val calendarWords = words(
        "calendar", "schedule", "agenda", "meeting", "meetings", "appointment", "appointments", "events",
        "कैलेंडर", "कैलेण्डर", "शेड्यूल", "मीटिंग", "मीटिंग्स", "अपॉइंटमेंट", "कार्यक्रम",
        "કેલેન્ડર", "કૅલેન્ડર", "શેડ્યૂલ", "મીટિંગ", "મીટિંગ્સ", "એપોઇન્ટમેન્ટ", "કાર્યક્રમ", "કાર્યક્રમો",
    )

    /** "add / set up a meeting" is not a question about the calendar. */
    val calendarWriteVerbs = words("add", "create", "set", "book", "make", "सेट", "जोड़ो", "બનાવો", "ઉમેરો")

    // ---- calls and messages
    val callWords = words("call", "dial", "ring", "phone", "कॉल", "फोन", "डायल", "કૉલ", "કોલ", "ફોન", "ડાયલ")
    val againWords = words("again", "redial", "फिर", "दोबारा", "ફરીથી", "ફરી")
    val messageVerbs = words(
        "send", "message", "msg", "text", "sms", "भेजो", "भेज", "भेजना", "भेजें", "भेजिए", "मैसेज", "संदेश", "एसएमएस",
        "મોકલો", "મોકલ", "મોકલવું", "મેસેજ", "એસએમએસ",
    )
    val strictSendVerbs = words("send", "भेजो", "भेज", "भेजना", "भेजें", "भेजिए", "મોકલો", "મોકલ")
    val whatsappWords = words(
        "whatsapp", "व्हाट्सएप", "व्हाट्सऐप", "वॉट्सएप", "वाट्सएप", "व्हॉट्सएप", "वॉट्सऐप",
        "વોટ્સએપ", "વૉટ્સએપ", "વોટ્સઍપ", "વૉટ્સઍપ",
    )
    val telegramWords = words("telegram", "टेलीग्राम", "टेलिग्राम", "ટેલિગ્રામ", "ટેલીગ્રામ")
    val smsWords = words("sms", "एसएमएस", "એસએમએસ")
    val businessWords = words("business", "बिजनेस", "બિઝનેસ", "બિજનેસ")
    val messagingAppWords: Set<String> = whatsappWords + telegramWords + smsWords
    val separators = words("that", "saying", "says", "कि", "કે", "ki", "ke")

    /** Hindi "को" and a separate Gujarati "ને" mark the person; attached "ને" is handled by the parser. */
    val particles = words("को", "ko", "ને")

    // ---- phone controls (phase 6c)
    val lockWords = words("lock")
    val showWords = words("show")
    val phoneNouns = words("phone", "screen", "mobile", "device", "it")
    val screenshotWords = words("screenshot", "screenshots")
    val shadeWords = words("shade", "panel", "drawer", "tray", "bar", "pull")
    val quickWords = words("quick")
    val brightnessWords = words("brightness", "brighter", "bright", "dim", "dimmer", "dimmed")
    val brightnessUp = words("up", "increase", "raise", "more", "higher", "brighter", "boost")
    val brightnessDown = words("down", "decrease", "lower", "less", "reduce", "dim", "dimmer", "dimmed")
    val maxWords = words("max", "maximum", "full", "highest")
    val minWords = words("min", "minimum", "lowest")
    val playWords = words("play", "pause", "resume")
    val nextWords = words("next", "skip")
    val previousWords = words("previous", "last", "back")
    val mediaNouns = words("music", "song", "songs", "track", "tracks", "video", "audio", "playback")
    val batteryWords = words("battery", "charge", "charging")
    val batteryAsks = words("level", "percent", "percentage", "much", "left", "how", "what", "check", "status", "remaining")
    val hotspotWords = words("hotspot", "tethering")
    val airplaneWords = words("airplane", "aeroplane", "flight")
    val modeWords = words("mode")
    val nfcWords = words("nfc")
    val locationWords = words("location", "gps")
    val controlWords = words("settings", "setting", "on", "off", "turn", "enable", "disable", "open", "switch", "toggle", "mode")

    // ---- settings and apps
    val settingsWords = words("settings", "setting", "सेटिंग्स", "सेटिंग", "સેટિંગ્સ", "સેટિંગ")
    val systemStems = listOf("phone", "system", "android", "mobile", "फोन", "मोबाइल", "ફોન", "મોબાઇલ").map(TextNormalizer::normalize)
    val wifiWords = words("wifi", "वाईफाई", "वाईफ़ाई", "वाई", "વાઈફાઈ", "વાઇફાઇ")
    val bluetoothWords = words("bluetooth", "ब्लूटूथ", "બ્લૂટૂથ", "બ્લુટૂથ")
    val openVerbs = words(
        "open", "launch", "start", "run", "खोलो", "खोल", "खोलिए", "ओपन", "चालू", "शुरू",
        "ખોલો", "ખોલ", "ખોલવું", "ઓપન", "ચાલુ", "શરૂ", "kholo", "khol",
    )

    // ---- questions (answered by offering a web search)
    val questionStarters = words(
        "what", "whats", "why", "how", "who", "when", "where", "which", "explain", "tell", "define",
        "क्या", "कैसे", "क्यों", "कौन", "कब", "कहाँ", "समझाओ", "बताओ",
        "શું", "કેમ", "કેવી", "કોણ", "ક્યારે", "ક્યાં", "સમજાવો", "કહો", "જણાવો",
    )
    val questionVerbs = words("explain", "समझाओ", "समझाइए", "बताओ", "बताइए", "સમજાવો", "જણાવો")

    // ---- filler that never names a person or an app
    val doVerbs = words(
        "करो", "कर", "करें", "कीजिए", "कीजिये", "दो", "लगाओ", "लगा", "लगाइए", "लगाना", "कराओ", "करना",
        "કરો", "કર", "કરી", "આપો", "લગાવો", "લગાડો", "મૂકો", "karo", "kar", "do", "lagao", "lagana",
    )
    val fillers = words(
        "to", "on", "via", "using", "through", "in", "at", "a", "an", "the", "my", "please", "kindly", "hey", "kattappa",
        "ok", "okay", "can", "could", "you", "will", "would", "now", "app", "application",
        "एप", "एप्प", "ऐप", "एप्लीकेशन", "એપ", "એપ્લિકેશન", "पर", "से", "का", "की", "के", "में", "ने", "પર", "થી", "માં",
    )

    /** Words to skip when looking for the person in a message. */
    val messageSkip: Set<String> = messageVerbs + messagingAppWords + businessWords + doVerbs + fillers + particles + separators

    /** Never part of a person's name in "read Harsh's message from …". */
    val notificationSkip: Set<String> = words("read", "from", "of", "s", "tell", "me", "what", "which", "any", "new", "latest", "show", "get", "have", "has", "is", "are", "i", "my",
        "कौन", "से", "कोई", "क्या", "नए", "नया", "नई", "हैं", "है", "मेरे", "मेरा", "મારા", "કયા", "કોઈ", "શું", "નવા", "નવો", "છે", "છો") +
        messageNouns + fillers + particles

    /** Words to skip when looking for the person in a call. */
    val callSkip: Set<String> = callWords + doVerbs + fillers + openVerbs + particles

    /** Words to skip when looking for the app in an "open" command. */
    val openSkip: Set<String> = openVerbs + doVerbs + fillers

    // ---- app names
    /** Canonical English label → Devanagari and Gujarati spellings people use for it. */
    val knownAppSpellings: Map<String, List<String>> = mapOf(
        "WhatsApp" to listOf("व्हाट्सएप", "व्हाट्सऐप", "वॉट्सएप", "वाट्सएप", "વોટ્સએપ", "વૉટ્સએપ", "વોટ્સઍપ"),
        "YouTube" to listOf("यूट्यूब", "यू ट्यूब", "યુટ્યુબ", "યૂટ્યૂબ"),
        "Camera" to listOf("कैमरा", "कैमेरा", "કેમેરા", "કૅમેરા"),
        "Settings" to listOf("सेटिंग्स", "सेटिंग", "સેટિંગ્સ", "સેટિંગ"),
        "Maps" to listOf("मैप्स", "मैप", "મેપ્સ", "નકશો"),
        "Google Maps" to listOf("गूगल मैप्स", "गूगल मैप", "ગૂગલ મેપ્સ", "ગૂગલ મેપ"),
        "Gmail" to listOf("जीमेल", "જીમેલ"),
        "Chrome" to listOf("क्रोम", "ક્રોમ"),
        "Instagram" to listOf("इंस्टाग्राम", "ઇન્સ્ટાગ્રામ", "ઈન્સ્ટાગ્રામ"),
        "Facebook" to listOf("फेसबुक", "ફેસબુક"),
        "Telegram" to listOf("टेलीग्राम", "टेलिग्राम", "ટેલિગ્રામ", "ટેલીગ્રામ"),
        "Calculator" to listOf("कैलकुलेटर", "कैल्कुलेटर", "કેલ્ક્યુલેટર", "કૅલ્ક્યુલેટર"),
        "Calendar" to listOf("कैलेंडर", "कैलेण्डर", "કેલેન્ડર", "કૅલેન્ડર"),
        "Clock" to listOf("घड़ी", "क्लॉक", "ઘડિયાળ", "ક્લોક"),
        "Gallery" to listOf("गैलरी", "गैलेरी", "ગેલેરી", "ગૅલેરી"),
        "Photos" to listOf("फोटोज", "फोटो", "ફોટોઝ", "ફોટા"),
        "Play Store" to listOf("प्ले स्टोर", "प्ले स्टोअर", "પ્લે સ્ટોર", "પ્લે સ્ટૉર"),
        "Phone" to listOf("फोन", "डायलर", "ફોન", "ડાયલર"),
        "Messages" to listOf("मैसेज", "मैसेजेस", "મેસેજ", "મેસેજીસ"),
        "Contacts" to listOf("कॉन्टैक्ट्स", "संपर्क", "કોન્ટેક્ટ્સ", "સંપર્ક"),
        "Paytm" to listOf("पेटीएम", "પેટીએમ"),
        "PhonePe" to listOf("फोनपे", "फोन पे", "ફોનપે", "ફોન પે"),
        "Google Pay" to listOf("गूगल पे", "ગૂગલ પે"),
    )

    /** A word people say for an app, and the app's canonical label. Only ever a suggestion. */
    val appSynonyms: Map<String, String> = mapOf(
        "call" to "Phone", "dialer" to "Phone", "dial" to "Phone", "कॉल" to "Phone", "डायलर" to "Phone", "કૉલ" to "Phone", "કોલ" to "Phone", "ડાયલર" to "Phone",
        "sms" to "Messages", "text" to "Messages", "texts" to "Messages", "एसएमएस" to "Messages", "એસએમએસ" to "Messages",
        "photos" to "Gallery", "photo" to "Gallery", "pictures" to "Gallery", "फोटो" to "Gallery", "ફોટો" to "Gallery",
        "map" to "Maps", "नक्शा" to "Maps", "નકશો" to "Maps",
        "browser" to "Chrome", "ब्राउज़र" to "Chrome", "બ્રાઉઝર" to "Chrome",
    )
}
