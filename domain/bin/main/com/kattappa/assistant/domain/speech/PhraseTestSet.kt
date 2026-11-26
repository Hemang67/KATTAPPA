package com.kattappa.assistant.domain.speech

import com.kattappa.assistant.core.common.AppLanguage

/**
 * The phrase test: 30 everyday commands per language, written the way the phone's recogniser
 * is expected to transcribe them. The owner reads them aloud to measure recognition on the phone.
 */
object PhraseTestSet {
    val en: List<String> = listOf(
        "open WhatsApp", "open YouTube", "open camera", "open settings", "open Google Maps",
        "call Papa", "call Mummy", "call Harsh", "call 98765 43210", "message Harsh on WhatsApp that I will be late",
        "send SMS to Papa I am on my way", "what messages arrived", "read Harsh's message", "give me today's briefing",
        "what's the weather", "what time is it", "turn on the flashlight", "turn off the flashlight", "volume up",
        "set an alarm for 6 am", "set a timer for 10 minutes", "speak Gujarati", "speak Hindi", "cancel that",
        "yes", "no", "open phone settings", "check for updates", "call again", "explain quantum computing",
    )

    val hi: List<String> = listOf(
        "व्हाट्सएप खोलो", "यूट्यूब खोलो", "कैमरा खोलो", "सेटिंग्स खोलो", "पापा को कॉल करो",
        "मम्मी को फोन लगाओ", "हर्ष को कॉल करो", "हर्ष को व्हाट्सएप पर मैसेज भेजो कि मैं लेट हो जाऊंगा",
        "पापा को एसएमएस भेजो कि मैं रास्ते में हूं", "कौन से मैसेज आए हैं", "हर्ष का मैसेज पढ़ो", "आज की ब्रीफिंग सुनाओ",
        "मौसम कैसा है", "कितने बजे हैं", "टॉर्च चालू करो", "टॉर्च बंद करो", "आवाज़ बढ़ाओ", "सुबह 6 बजे का अलार्म लगाओ",
        "10 मिनट का टाइमर लगाओ", "गुजराती में बोलो", "अंग्रेज़ी में बोलो", "रद्द करो", "हाँ", "नहीं", "फिर से कॉल करो",
        "अपडेट चेक करो", "फोन की सेटिंग्स खोलो", "मम्मी को व्हाट्सएप करो", "कैमरा चालू करो", "क्वांटम कंप्यूटिंग समझाओ",
    )

    val gu: List<String> = listOf(
        "વોટ્સએપ ખોલો", "યુટ્યુબ ખોલો", "કેમેરા ખોલો", "સેટિંગ્સ ખોલો", "પપ્પાને ફોન કરો",
        "મમ્મીને કોલ કરો", "હર્ષને ફોન કરો", "હર્ષને વોટ્સએપ પર મેસેજ કરો કે હું મોડો આવીશ",
        "પપ્પાને એસએમએસ મોકલો કે હું રસ્તામાં છું", "કયા મેસેજ આવ્યા છે", "હર્ષનો મેસેજ વાંચો", "આજની બ્રીફિંગ સંભળાવો",
        "હવામાન કેવું છે", "કેટલા વાગ્યા છે", "ટોર્ચ ચાલુ કરો", "ટોર્ચ બંધ કરો", "અવાજ વધારો", "સવારે 6 વાગ્યાનું એલાર્મ મૂકો",
        "10 મિનિટનું ટાઈમર મૂકો", "હિન્દીમાં બોલો", "અંગ્રેજીમાં બોલો", "રહેવા દો", "હા", "ના", "ફરીથી ફોન કરો",
        "અપડેટ ચેક કરો", "ફોનના સેટિંગ્સ ખોલો", "મમ્મીને વોટ્સએપ કરો", "કેમેરા ચાલુ કરો", "ક્વોન્ટમ કમ્પ્યુટિંગ સમજાવો",
    )

    fun forLanguage(l: AppLanguage): List<String> = when (l) {
        AppLanguage.ENGLISH -> en
        AppLanguage.HINDI -> hi
        AppLanguage.GUJARATI -> gu
    }
}
