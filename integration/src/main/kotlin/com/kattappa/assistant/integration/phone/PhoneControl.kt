package com.kattappa.assistant.integration.phone

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.provider.Settings

/** The Android service class that presses the global buttons. Addressed by name so Settings can check it is switched on. */
const val ACCESSIBILITY_SERVICE_CLASS = "com.kattappa.assistant.integration.phone.KattappaAccessibilityService"

/** Presses one of Android's own global buttons; true when Android accepted it. */
fun interface GlobalActionPerformer {
    fun perform(globalAction: Int): Boolean
}

/**
 * The few things KATTAPPA asks Android to do for the owner that no ordinary app may do: press the lock-screen button,
 * take a screenshot, pull down the notification shade or quick settings. Each returns false when it did not happen.
 */
interface PhoneControl {
    fun lockScreen(): Boolean
    fun screenshot(): Boolean
    fun notifications(): Boolean
    fun quickSettings(): Boolean

    /** True while KATTAPPA's accessibility service is switched on and running. */
    fun isConnected(): Boolean
}

/** Forwards to the accessibility service while it is connected; with no service every call is a plain "no". */
object PhoneControlRegistry : PhoneControl {
    @Volatile private var performer: GlobalActionPerformer? = null

    fun register(p: GlobalActionPerformer) {
        performer = p
    }

    /** Only the service that registered itself can remove itself, so a stale one never disconnects the current one. */
    fun unregister(p: GlobalActionPerformer) {
        if (performer === p) performer = null
    }

    override fun lockScreen() = press(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
    override fun screenshot() = press(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
    override fun notifications() = press(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
    override fun quickSettings() = press(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)
    override fun isConnected() = performer != null

    private fun press(action: Int): Boolean = performer?.let { runCatching { it.perform(action) }.getOrDefault(false) } ?: false
}

/** Whether the owner has switched KATTAPPA's accessibility service on in Android's Accessibility screen. */
fun isAccessibilityServiceEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
    val ours = ComponentName(context.packageName, ACCESSIBILITY_SERVICE_CLASS)
    return enabled.split(':').filter { it.isNotBlank() }.any { entry ->
        ComponentName.unflattenFromString(entry) == ours
    }
}
