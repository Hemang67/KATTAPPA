package com.kattappa.assistant.updater

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SemVerTest {
    @Test fun parse_withLeadingV() = assertThat(SemVer.parse("v1.2.3")).isEqualTo(SemVer(1, 2, 3))
    @Test fun parse_plain() = assertThat(SemVer.parse("0.1.0")).isEqualTo(SemVer(0, 1, 0))
    @Test fun parse_twoParts_isNull() = assertThat(SemVer.parse("1.2")).isNull()
    @Test fun parse_suffix_isNull() = assertThat(SemVer.parse("1.2.3-beta")).isNull()
    @Test fun parse_garbage_isNull() = assertThat(SemVer.parse("beta-7")).isNull()
    @Test fun ordering_isNumericNotLexical() = assertThat(SemVer(1, 10, 0)).isGreaterThan(SemVer(1, 9, 9))
    @Test fun versionCode() = assertThat(SemVer(1, 2, 3).versionCode).isEqualTo(10203)
    @Test fun toString_isPlainVersion() = assertThat(SemVer(0, 2, 0).toString()).isEqualTo("0.2.0")
}
