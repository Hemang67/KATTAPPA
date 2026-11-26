package com.kattappa.assistant.integration.system

/** Real, current system state. Read again on every resume; never cached as a setting. */
data class SystemStatus(
    val isDefaultHome: Boolean,
    val microphoneGranted: Boolean,
    val notificationsGranted: Boolean,
    val canInstallPackages: Boolean,
)

fun interface SystemStatusReader {
    fun read(): SystemStatus
}

/** Whether an app package is installed (needs a matching `<queries>` entry). */
fun interface PackageChecker {
    fun isInstalled(packageName: String): Boolean
}
