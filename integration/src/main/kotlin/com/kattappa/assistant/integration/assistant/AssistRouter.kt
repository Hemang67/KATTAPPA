package com.kattappa.assistant.integration.assistant

import android.content.Intent
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate

/** Sent to Home by the assistant session: "start listening now". */
const val ACTION_LISTEN = "com.kattappa.assistant.LISTEN"

/**
 * Decides what holding the power button does. Only when the Power-button assistant switch is on and KATTAPPA
 * actually holds the assistant role does it route to Home; otherwise it routes nowhere, so the gesture does
 * nothing visible even if the owner left KATTAPPA selected as the assistant in Android's settings.
 */
class AssistRouter(private val gate: FeatureGate, private val packageName: String) {
    suspend fun route(): Intent? {
        if (!gate.isEnabled(AssistantFeature.PowerButton)) return null
        return Intent(ACTION_LISTEN).setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
