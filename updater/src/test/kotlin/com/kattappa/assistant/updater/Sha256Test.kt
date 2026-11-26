package com.kattappa.assistant.updater

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class Sha256Test {
    @get:Rule val tmp = TemporaryFolder()

    private val abcHash = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Test fun hex_ofFile() {
        val f = tmp.newFile("abc.txt").apply { writeText("abc") }
        assertThat(Sha256.hex(f)).isEqualTo(abcHash)
    }

    @Test fun parse_bareHash() = assertThat(Sha256.parseChecksumFile(abcHash)).isEqualTo(abcHash)

    @Test fun parse_uppercase_isLowercased() =
        assertThat(Sha256.parseChecksumFile(abcHash.uppercase())).isEqualTo(abcHash)

    @Test fun parse_sha256sumFormat_withFilenameAndNewline() =
        assertThat(Sha256.parseChecksumFile("$abcHash  kattappa-0.2.0.apk\n")).isEqualTo(abcHash)

    @Test fun parse_noHash_isNull() = assertThat(Sha256.parseChecksumFile("nothing here")).isNull()

    @Test fun parse_tooLongHexRun_isNull() = assertThat(Sha256.parseChecksumFile(abcHash + "ff")).isNull()
}
