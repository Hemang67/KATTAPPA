package com.kattappa.assistant.core.common

/**
 * The languages KATTAPPA speaks and understands. English only for now: Hindi and Gujarati were removed because they
 * misbehaved. [tag] is the BCP-47 tag used for speech.
 */
enum class AppLanguage(val tag: String, val nativeName: String) {
    ENGLISH("en-IN", "English");

    companion object {
        /** Anything else, including a Hindi or Gujarati choice stored by an earlier version, becomes English. */
        @Suppress("UNUSED_PARAMETER")
        fun fromTag(tag: String?): AppLanguage = ENGLISH
    }
}
