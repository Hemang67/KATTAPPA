package com.kattappa.assistant.core.common

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** KATTAPPA speaks English only for now; a stored Hindi or Gujarati choice must quietly become English. */
class AppLanguageTest {
    @Test fun onlyEnglishIsSupported() {
        assertThat(AppLanguage.entries).containsExactly(AppLanguage.ENGLISH)
    }

    @Test fun fromTag_exactTag() = assertThat(AppLanguage.fromTag("en-IN")).isEqualTo(AppLanguage.ENGLISH)
    @Test fun fromTag_storedHindi_becomesEnglish() = assertThat(AppLanguage.fromTag("hi-IN")).isEqualTo(AppLanguage.ENGLISH)
    @Test fun fromTag_storedGujarati_becomesEnglish() = assertThat(AppLanguage.fromTag("GU")).isEqualTo(AppLanguage.ENGLISH)
    @Test fun fromTag_null_fallsBackToEnglish() = assertThat(AppLanguage.fromTag(null)).isEqualTo(AppLanguage.ENGLISH)
    @Test fun fromTag_unsupported_fallsBackToEnglish() = assertThat(AppLanguage.fromTag("fr-FR")).isEqualTo(AppLanguage.ENGLISH)

    @Test fun nativeNames() {
        assertThat(AppLanguage.entries.map { it.nativeName }).containsExactly("English")
    }
}
