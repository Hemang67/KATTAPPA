package com.kattappa.assistant.integration.phone

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Lets KATTAPPA press Android's lock-screen, screenshot, notification-shade and quick-settings buttons. It listens to no
 * events and cannot read the screen or perform gestures (see its configuration); it exists only to carry out
 * [performGlobalAction] when the owner asks, and only while the "Phone lock" switch is on.
 */
class KattappaAccessibilityService : AccessibilityService() {
    private val performer = GlobalActionPerformer { action -> performGlobalAction(action) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        PhoneControlRegistry.register(performer)
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        PhoneControlRegistry.unregister(performer)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        PhoneControlRegistry.unregister(performer)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit
}
