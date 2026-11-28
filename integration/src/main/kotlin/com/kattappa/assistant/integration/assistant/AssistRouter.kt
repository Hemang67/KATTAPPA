package com.kattappa.assistant.integration.assistant

import android.content.ComponentName
import android.content.Intent
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate

/** Sent to the overlay by the assistant session: "start listening now". */
const val ACTION_LISTEN = "com.kattappa.assistant.LISTEN"

/** The overlay lives in :app, which this module cannot see, so it is addressed by name. */
const val OVERLAY_ACTIVITY_CLASS = "com.kattappa.assistant.AssistantOverlayActivity"

/** What asked KATTAPPA to listen: holding the power button, or the wake word. Each has its own switch. */
enum class AssistTrigger(val feature: AssistantFeature) {
    PowerButton(AssistantFeature.PowerButton),
    WakeWord(AssistantFeature.WakeWord),
}

/**
 * Decides what a trigger does. Only when that trigger's own switch is on and its requirements (the assistant
 * role among them) still hold does it route to the overlay; otherwise it routes nowhere, so the gesture does
 * nothing visible even if the owner left KATTAPPA selected as the assistant in Android's settings.
 */
class AssistRouter(private val gate: FeatureGate, private val packageName: String) {
    suspend fun route(trigger: AssistTrigger = AssistTrigger.PowerButton): Intent? {
        if (!gate.isEnabled(trigger.feature)) return null
        return Intent(ACTION_LISTEN)
            .setComponent(ComponentName(packageName, OVERLAY_ACTIVITY_CLASS))
            .setPackage(packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
