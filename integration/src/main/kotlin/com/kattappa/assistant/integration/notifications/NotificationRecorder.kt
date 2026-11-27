package com.kattappa.assistant.integration.notifications

import android.app.Notification
import android.app.NotificationManager
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.domain.feature.NotificationItem
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the recorder needs to know about one notification, as plain values. */
data class NotificationSnapshot(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val flags: Int,
    val isGroupSummary: Boolean,
    val importance: Int,
    val title: String?,
    val text: String?,
    /** The person in a messaging notification, when the app says so. */
    val sender: String?,
    val postedAtMillis: Long,
)

/**
 * Decides what is worth remembering. Nothing is stored unless Notification reading is switched on and its
 * access is still granted, and the moment it is not, everything held is forgotten.
 */
class NotificationRecorder(
    private val store: NotificationStore,
    private val gate: FeatureGate,
    private val ownPackage: String,
) {
    /**
     * Every change to the store happens under this lock together with the gate check it depends on, so a switch-off
     * (which clears) can never interleave with an add that already passed the gate and leave something behind.
     */
    private val lock = Mutex()

    suspend fun onPosted(s: NotificationSnapshot) = onPostedLazy { s }

    /** The snapshot is built only after the gate says yes, so while the feature is off no text is even read. */
    suspend fun onPostedLazy(build: () -> NotificationSnapshot) = lock.withLock {
        if (!gate.isEnabled(AssistantFeature.Notifications)) {
            store.clear()
            return@withLock
        }
        remember(build())
    }

    /**
     * Reads what is already in the notification shade (when the listener connects), so "no new notifications" is
     * never said while messages are waiting. Returns whether the feature is enabled; if not, nothing is read.
     */
    suspend fun seed(active: () -> List<NotificationSnapshot>): Boolean = lock.withLock {
        if (!gate.isEnabled(AssistantFeature.Notifications)) {
            store.clear()
            return@withLock false
        }
        active().forEach(::remember)
        true
    }

    suspend fun onRemoved(key: String) = lock.withLock { store.remove(key) }

    /** Forgets everything when the feature is no longer enabled (switched off, or access taken away). Returns whether it is enabled. */
    suspend fun syncWithGate(): Boolean = lock.withLock {
        val enabled = gate.isEnabled(AssistantFeature.Notifications)
        if (!enabled) store.clear()
        enabled
    }

    suspend fun clear() = lock.withLock { store.clear() }

    private fun remember(s: NotificationSnapshot) {
        if (!worthRemembering(s)) return
        store.add(
            s.key,
            NotificationItem(appLabel = s.appLabel, sender = s.sender ?: s.title, text = s.text!!.trim(), postedAtMillis = s.postedAtMillis),
        )
    }

    private fun worthRemembering(s: NotificationSnapshot): Boolean =
        s.packageName != ownPackage && !s.packageName.startsWith("$ownPackage.") &&
            s.flags and Notification.FLAG_ONGOING_EVENT == 0 &&
            !s.isGroupSummary &&
            s.importance >= NotificationManager.IMPORTANCE_DEFAULT &&
            !s.text.isNullOrBlank()
}
