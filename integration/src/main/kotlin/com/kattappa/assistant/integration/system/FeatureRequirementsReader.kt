package com.kattappa.assistant.integration.system

import android.Manifest
import android.app.KeyguardManager
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.DeviceLock

/** Whether the phone is locked, read at the moment of asking. */
class AndroidDeviceLock(private val context: Context) : DeviceLock {
    override fun isLocked(): Boolean = context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked ?: true
}

/**
 * The real state of what each opt-in feature needs, read every time. A permission taken away in Android's
 * settings is noticed on the next question, not remembered as "on".
 */
class FeatureRequirementsReader(
    private val context: Context,
    /** Whether the wake-word model is downloaded and verified. */
    private val modelInstalled: () -> Boolean = { false },
) {

    fun isMet(feature: AssistantFeature): Boolean = when (feature) {
        AssistantFeature.Calendar -> granted(Manifest.permission.READ_CALENDAR)
        AssistantFeature.Notifications -> NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        AssistantFeature.PowerButton -> assistantRoleHeld()
        // The wake word opens KATTAPPA through the assistant session, listens with the microphone, shows a
        // persistent notification, and needs its downloaded model.
        AssistantFeature.WakeWord -> assistantRoleHeld() && granted(Manifest.permission.RECORD_AUDIO) &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS)) &&
            modelInstalled()
        // Android 13 introduced the runtime permission; before that, posting a notification needs nothing.
        AssistantFeature.Briefing -> Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(Manifest.permission.POST_NOTIFICATIONS)
        // The weather needs a saved place, which lives in settings; the gate wiring checks it there.
        AssistantFeature.Weather -> true
        // Phone lock presses buttons through KATTAPPA's accessibility service, which the owner must switch on in Android.
        AssistantFeature.PhoneLock -> com.kattappa.assistant.integration.phone.isAccessibilityServiceEnabled(context)
    }

    private fun assistantRoleHeld() = context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
