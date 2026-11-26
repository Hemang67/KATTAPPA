package com.kattappa.assistant.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import java.io.File
import java.security.MessageDigest

/** Reads package name, version and signing certificates from a downloaded APK. */
class AndroidApkInfoReader(private val context: Context) : ApkInfoReader {
    override fun read(file: File): ApkInfo? {
        val info = context.packageManager.getPackageArchiveInfo(
            file.path,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
        ) ?: return null
        val signers = info.signingInfo?.apkContentsSigners ?: return null
        return ApkInfo(info.packageName, info.longVersionCode, signers.map(::certSha256).toSet())
    }
}

/** This app as installed, including its signing-certificate history (key rotation). */
fun readInstalledApp(context: Context): InstalledApp {
    val info: PackageInfo = context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
    )
    val signing = info.signingInfo
    val certs = when {
        signing == null -> emptyArray()
        signing.hasMultipleSigners() -> signing.apkContentsSigners
        else -> signing.signingCertificateHistory
    }
    return InstalledApp(info.packageName, info.longVersionCode, certs.map(::certSha256).toSet())
}

internal fun certSha256(signature: Signature): String =
    MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) }
