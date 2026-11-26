package com.kattappa.assistant.updater

import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ApkVerifierTest {
    @get:Rule val tmp = TemporaryFolder()

    private val ourKey = "a".repeat(64)
    private val otherKey = "b".repeat(64)
    private val installed = InstalledApp("com.kattappa.assistant", versionCode = 100, signerSha256 = setOf(ourKey))

    private lateinit var apk: File
    private lateinit var apkHash: String
    private var readerResult: ApkInfo? = null
    private val verifier = ApkVerifier { readerResult }

    @Before fun setUp() {
        apk = tmp.newFile("kattappa-0.2.0.apk").apply { writeText("pretend apk bytes") }
        apkHash = Sha256.hex(apk)
        readerResult = ApkInfo("com.kattappa.assistant", versionCode = 200, signerSha256 = setOf(ourKey))
    }

    @Test fun ok() =
        assertThat(verifier.verify(apk, apkHash, installed, pinnedCertSha256 = null)).isEqualTo(VerifyResult.Ok)

    @Test fun ok_expectedHashInUppercase() =
        assertThat(verifier.verify(apk, apkHash.uppercase(), installed, null)).isEqualTo(VerifyResult.Ok)

    @Test fun hashMismatch_isCheckedFirst() {
        readerResult = null // would be Unreadable, but the hash check comes first
        assertThat(verifier.verify(apk, "0".repeat(64), installed, null)).isEqualTo(VerifyResult.HashMismatch)
    }

    @Test fun unreadable() {
        readerResult = null
        assertThat(verifier.verify(apk, apkHash, installed, null)).isEqualTo(VerifyResult.Unreadable)
    }

    @Test fun wrongPackage() {
        readerResult = readerResult!!.copy(packageName = "com.example.evil")
        assertThat(verifier.verify(apk, apkHash, installed, null)).isEqualTo(VerifyResult.WrongPackage)
    }

    @Test fun notNewer_sameVersion() {
        readerResult = readerResult!!.copy(versionCode = 100)
        assertThat(verifier.verify(apk, apkHash, installed, null)).isEqualTo(VerifyResult.NotNewer)
    }

    @Test fun signatureMismatch_differentKey() {
        readerResult = readerResult!!.copy(signerSha256 = setOf(otherKey))
        assertThat(verifier.verify(apk, apkHash, installed, null)).isEqualTo(VerifyResult.SignatureMismatch)
    }

    @Test fun signatureMismatch_matchesInstalledButNotPin() {
        assertThat(verifier.verify(apk, apkHash, installed, pinnedCertSha256 = otherKey))
            .isEqualTo(VerifyResult.SignatureMismatch)
    }

    @Test fun ok_matchesInstalledAndPin() =
        assertThat(verifier.verify(apk, apkHash, installed, pinnedCertSha256 = ourKey.uppercase())).isEqualTo(VerifyResult.Ok)

    @Test fun blankPin_isIgnored() =
        assertThat(verifier.verify(apk, apkHash, installed, pinnedCertSha256 = "")).isEqualTo(VerifyResult.Ok)
}
