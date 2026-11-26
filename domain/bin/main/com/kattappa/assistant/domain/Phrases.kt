package com.kattappa.assistant.domain

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.AppLanguage.ENGLISH
import com.kattappa.assistant.core.common.AppLanguage.GUJARATI
import com.kattappa.assistant.core.common.AppLanguage.HINDI

/**
 * Everything KATTAPPA says, in English, Hindi and Gujarati.
 * The Hindi and Gujarati wording is a first draft for the owner to review.
 */
object Phrases {

    fun heard(text: String, l: AppLanguage): String = when (l) {
        ENGLISH -> "I heard: \"$text\". Understanding commands arrives in phase 3."
        HINDI -> "मैंने सुना: \"$text\"। कमांड समझना फ़ेज़ 3 में आएगा।"
        GUJARATI -> "મેં સાંભળ્યું: \"$text\". કમાન્ડ સમજવાનું ફેઝ 3 માં આવશે."
    }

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

    private fun pick(l: AppLanguage, english: String, hindi: String, gujarati: String) = when (l) {
        ENGLISH -> english
        HINDI -> hindi
        GUJARATI -> gujarati
    }
}
