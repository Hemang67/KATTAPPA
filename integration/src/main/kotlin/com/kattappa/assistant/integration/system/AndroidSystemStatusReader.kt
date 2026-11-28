package com.kattappa.assistant.integration.system

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class AndroidSystemStatusReader(private val context: Context) : SystemStatusReader {

    override fun read(): SystemStatus = SystemStatus(
        isDefaultHome = context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true,
        microphoneGranted = granted(Manifest.permission.RECORD_AUDIO),
        // Covers both the Android 13+ runtime permission and the user switching notifications off.
        notificationsGranted = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        canInstallPackages = context.packageManager.canRequestPackageInstalls(),
        contactsGranted = granted(Manifest.permission.READ_CONTACTS),
        callPhoneGranted = granted(Manifest.permission.CALL_PHONE),
        assistantRoleHeld = context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true,
        batteryExempt = context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true,
    )

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

class AndroidPackageChecker(private val context: Context) : PackageChecker {
    override fun isInstalled(packageName: String): Boolean = try {
        context.packageManager.packageInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}

/** getPackageInfo without the Android 13-only PackageInfoFlags overload (minSdk is 31). */
@Suppress("DEPRECATION")
internal fun PackageManager.packageInfo(packageName: String, flags: Int): PackageInfo =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
    } else {
        getPackageInfo(packageName, flags)
    }
