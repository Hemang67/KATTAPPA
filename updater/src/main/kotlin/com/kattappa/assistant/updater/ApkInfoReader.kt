package com.kattappa.assistant.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.security.MessageDigest

/** Reads package name, version and signing certificates from a downloaded APK. */
class AndroidApkInfoReader(private val context: Context) : ApkInfoReader {
    override fun read(file: File): ApkInfo? {
        val info = context.packageManager.archiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return null
        val signers = info.signingInfo?.apkContentsSigners ?: return null
        return ApkInfo(info.packageName, info.longVersionCode, signers.map(::certSha256).toSet())
    }
}

/** This app as installed, including its signing-certificate history (key rotation). */
fun readInstalledApp(context: Context): InstalledApp {
    val info: PackageInfo = context.packageManager.packageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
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

// The PackageInfoFlags overloads are Android 13+; minSdk is 31, so pick the call by version.
@Suppress("DEPRECATION")
private fun PackageManager.packageInfo(packageName: String, flags: Int): PackageInfo =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
    } else {
        getPackageInfo(packageName, flags)
    }

@Suppress("DEPRECATION")
private fun PackageManager.archiveInfo(path: String, flags: Int): PackageInfo? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(flags.toLong()))
    } else {
        getPackageArchiveInfo(path, flags)
    }
