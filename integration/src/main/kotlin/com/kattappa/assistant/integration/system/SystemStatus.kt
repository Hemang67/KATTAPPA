package com.kattappa.assistant.integration.system

/** Real, current system state. Read again on every resume; never cached as a setting. */
data class SystemStatus(
    val isDefaultHome: Boolean,
    val microphoneGranted: Boolean,
    val notificationsGranted: Boolean,
    val canInstallPackages: Boolean,
    /** READ_CONTACTS: needed to find people by name. */
    val contactsGranted: Boolean = false,
    /** CALL_PHONE: needed only for "call directly after I confirm". */
    val callPhoneGranted: Boolean = false,
    /** KATTAPPA is Android's digital assistant (the wake word opens it through that role). */
    val assistantRoleHeld: Boolean = false,
    /** Android is not restricting KATTAPPA's background running (battery optimisation exemption). */
    val batteryExempt: Boolean = true,
)

fun interface SystemStatusReader {
    fun read(): SystemStatus
}

/** Whether an app package is installed (needs a matching `<queries>` entry). */
fun interface PackageChecker {
    fun isInstalled(packageName: String): Boolean
}
