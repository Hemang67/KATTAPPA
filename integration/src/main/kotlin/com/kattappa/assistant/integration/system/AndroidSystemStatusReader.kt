package com.kattappa.assistant.integration.system

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class AndroidSystemStatusReader(private val context: Context) : SystemStatusReader {

    override fun read(): SystemStatus = SystemStatus(
        isDefaultHome = context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true,
        microphoneGranted = granted(Manifest.permission.RECORD_AUDIO),
        // Covers both the Android 13+ runtime permission and the user switching notifications off.
        notificationsGranted = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        canInstallPackages = context.packageManager.canRequestPackageInstalls(),
    )

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

class AndroidPackageChecker(private val context: Context) : PackageChecker {
    override fun isInstalled(packageName: String): Boolean = try {
        context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}
