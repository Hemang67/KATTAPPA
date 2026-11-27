package com.kattappa.assistant.integration.notifications

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.NotificationItem
import org.junit.Test

class NotificationStoreTest {
    private val store = NotificationStore()

    private fun item(text: String, at: Long) = NotificationItem("WhatsApp", "Harsh", text, at)

    @Test fun startsEmpty() = assertThat(store.recent()).isEmpty()

    @Test fun newestFirst() {
        store.add("a", item("first", 1))
        store.add("b", item("third", 3))
        store.add("c", item("second", 2))
        assertThat(store.recent().map { it.text }).containsExactly("third", "second", "first").inOrder()
    }

    @Test fun capsAt50_dropsOldest() {
        repeat(60) { store.add("k$it", item("n$it", it.toLong())) }
        val kept = store.recent()
        assertThat(kept).hasSize(50)
        assertThat(kept.first().text).isEqualTo("n59")
        assertThat(kept.last().text).isEqualTo("n10")
    }

    @Test fun sameKeyReplaces() {
        store.add("a", item("old", 1))
        store.add("a", item("updated", 2))
        assertThat(store.recent().map { it.text }).containsExactly("updated")
    }

    @Test fun removeByKey() {
        store.add("a", item("x", 1))
        store.add("b", item("y", 2))
        store.remove("a")
        assertThat(store.recent().map { it.text }).containsExactly("y")
        store.remove("missing")
        assertThat(store.recent()).hasSize(1)
    }

    @Test fun clear_forgetsEverything() {
        store.add("a", item("x", 1))
        store.clear()
        assertThat(store.recent()).isEmpty()
    }
}
