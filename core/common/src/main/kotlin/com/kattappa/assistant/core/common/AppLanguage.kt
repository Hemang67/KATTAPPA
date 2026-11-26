package com.kattappa.assistant.core.common

/** The three languages KATTAPPA speaks and understands. [tag] is the BCP-47 tag used for speech. */
enum class AppLanguage(val tag: String, val nativeName: String) {
    ENGLISH("en-IN", "English"),
    HINDI("hi-IN", "हिंदी"),
    GUJARATI("gu-IN", "ગુજરાતી");

    companion object {
        /** Matches on the language part of [tag] ("hi", "hi-IN", "GU"); anything else is English. */
        fun fromTag(tag: String?): AppLanguage {
            val language = tag?.substringBefore('-')?.lowercase() ?: return ENGLISH
            return entries.firstOrNull { it.tag.substringBefore('-') == language } ?: ENGLISH
        }
    }
}
