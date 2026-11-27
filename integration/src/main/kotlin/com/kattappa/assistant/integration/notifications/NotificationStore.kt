package com.kattappa.assistant.integration.notifications

import com.kattappa.assistant.domain.feature.NotificationItem
import com.kattappa.assistant.domain.feature.NotificationSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The last 50 notifications, in memory only. Nothing is written to disk or to logs, and the list is gone
 * when the process ends or [clear] is called (notification reading switched off, access lost).
 */
@Singleton
class NotificationStore @Inject constructor() : NotificationSource {
    private val items = LinkedHashMap<String, NotificationItem>() // by system key, so an update replaces

    @Synchronized fun add(key: String, item: NotificationItem) {
        items.remove(key)
        items[key] = item
        while (items.size > MAX_ITEMS) {
            val oldest = items.entries.minByOrNull { it.value.postedAtMillis }?.key ?: break
            items.remove(oldest)
        }
    }

    @Synchronized fun remove(key: String) {
        items.remove(key)
    }

    @Synchronized fun clear() = items.clear()

    @Synchronized override fun recent(): List<NotificationItem> = items.values.sortedByDescending { it.postedAtMillis }

    private companion object {
        const val MAX_ITEMS = 50
    }
}
