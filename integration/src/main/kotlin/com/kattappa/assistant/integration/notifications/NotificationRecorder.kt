package com.kattappa.assistant.integration.notifications

import android.app.Notification
import android.app.NotificationManager
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.domain.feature.NotificationItem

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
    suspend fun onPosted(s: NotificationSnapshot) {
        if (!gate.isEnabled(AssistantFeature.Notifications)) {
            store.clear()
            return
        }
        if (!worthRemembering(s)) return
        store.add(
            s.key,
            NotificationItem(appLabel = s.appLabel, sender = s.sender ?: s.title, text = s.text!!.trim(), postedAtMillis = s.postedAtMillis),
        )
    }

    fun onRemoved(key: String) = store.remove(key)

    /** Forgets everything when the feature is no longer enabled (switched off, or access taken away). */
    suspend fun syncWithGate() {
        if (!gate.isEnabled(AssistantFeature.Notifications)) store.clear()
    }

    fun clear() = store.clear()

    private fun worthRemembering(s: NotificationSnapshot): Boolean =
        s.packageName != ownPackage && !s.packageName.startsWith("$ownPackage.") &&
            s.flags and Notification.FLAG_ONGOING_EVENT == 0 &&
            !s.isGroupSummary &&
            s.importance >= NotificationManager.IMPORTANCE_DEFAULT &&
            !s.text.isNullOrBlank()
}
