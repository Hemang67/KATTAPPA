package com.kattappa.assistant.updater

import java.io.File

/** What an APK file says about itself. */
data class ApkInfo(val packageName: String, val versionCode: Long, val signerSha256: Set<String>)

/** The app currently installed (this app). */
data class InstalledApp(val packageName: String, val versionCode: Long, val signerSha256: Set<String>)

fun interface ApkInfoReader {
    fun read(file: File): ApkInfo?
}

sealed interface VerifyResult {
    data object Ok : VerifyResult
    data object HashMismatch : VerifyResult
    data object Unreadable : VerifyResult
    data object WrongPackage : VerifyResult
    data object NotNewer : VerifyResult
    data object SignatureMismatch : VerifyResult
}

/**
 * Refuses anything that is not a newer KATTAPPA build signed with KATTAPPA's key.
 * Order: file hash → readable → package name → version → signer (installed key, and pin if set).
 */
class ApkVerifier(private val reader: ApkInfoReader) {

    fun verify(apk: File, expectedSha256: String, installed: InstalledApp, pinnedCertSha256: String?): VerifyResult {
        if (Sha256.hex(apk) != expectedSha256.lowercase()) return VerifyResult.HashMismatch
        val info = reader.read(apk) ?: return VerifyResult.Unreadable
        if (info.packageName != installed.packageName) return VerifyResult.WrongPackage
        if (info.versionCode <= installed.versionCode) return VerifyResult.NotNewer
        val signers = info.signerSha256.map { it.lowercase() }.toSet()
        if (signers.none { it in installed.signerSha256.map(String::lowercase) }) return VerifyResult.SignatureMismatch
        val pin = pinnedCertSha256?.takeIf { it.isNotBlank() }?.lowercase()
        if (pin != null && pin !in signers) return VerifyResult.SignatureMismatch
        return VerifyResult.Ok
    }
}
