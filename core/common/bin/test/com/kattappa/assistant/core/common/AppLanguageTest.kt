package com.kattappa.assistant.core.common

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppLanguageTest {
    @Test fun fromTag_exactTag() = assertThat(AppLanguage.fromTag("hi-IN")).isEqualTo(AppLanguage.HINDI)
    @Test fun fromTag_languageOnly_caseInsensitive() = assertThat(AppLanguage.fromTag("GU")).isEqualTo(AppLanguage.GUJARATI)
    @Test fun fromTag_null_fallsBackToEnglish() = assertThat(AppLanguage.fromTag(null)).isEqualTo(AppLanguage.ENGLISH)
    @Test fun fromTag_unsupported_fallsBackToEnglish() = assertThat(AppLanguage.fromTag("fr-FR")).isEqualTo(AppLanguage.ENGLISH)
    @Test fun nativeNames() {
        assertThat(AppLanguage.entries.map { it.nativeName }).containsExactly("English", "हिंदी", "ગુજરાતી").inOrder()
    }
}
