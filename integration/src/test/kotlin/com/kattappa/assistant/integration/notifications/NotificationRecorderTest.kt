package com.kattappa.assistant.integration.notifications

import android.app.Notification
import android.app.NotificationManager
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import kotlinx.coroutines.test.runTest
import org.junit.Test

class NotificationRecorderTest {
    private var on = setOf(AssistantFeature.Notifications)
    private var met = setOf(AssistantFeature.Notifications)
    private val gate = FeatureGate({ on }, { it in met })
    private val store = NotificationStore()
    private val recorder = NotificationRecorder(store, gate, ownPackage = "com.kattappa.assistant")

    private fun snap(
        key: String = "k1",
        pkg: String = "com.whatsapp",
        flags: Int = 0,
        groupSummary: Boolean = false,
        importance: Int = NotificationManager.IMPORTANCE_DEFAULT,
        title: String? = "Harsh",
        text: String? = "Are you coming?",
        sender: String? = null,
    ) = NotificationSnapshot(key, pkg, "WhatsApp", flags, groupSummary, importance, title, text, sender, postedAtMillis = 100)

    @Test fun switchOff_storesNothing() = runTest {
        on = emptySet()
        recorder.onPosted(snap())
        assertThat(store.recent()).isEmpty()
    }

    @Test fun switchOnButAccessMissing_storesNothing() = runTest {
        met = emptySet()
        recorder.onPosted(snap())
        assertThat(store.recent()).isEmpty()
    }

    @Test fun anOrdinaryMessage_isStored_withTitleAsSender() = runTest {
        recorder.onPosted(snap())
        val item = store.recent().single()
        assertThat(item.appLabel).isEqualTo("WhatsApp")
        assertThat(item.sender).isEqualTo("Harsh")
        assertThat(item.text).isEqualTo("Are you coming?")
        assertThat(item.postedAtMillis).isEqualTo(100)
    }

    @Test fun messagingStyle_usesTheSenderName_notTheConversationTitle() = runTest {
        recorder.onPosted(snap(title = "Family group", sender = "Meera"))
        assertThat(store.recent().single().sender).isEqualTo("Meera")
    }

    @Test fun ongoing_isExcluded() = runTest {
        recorder.onPosted(snap(flags = Notification.FLAG_ONGOING_EVENT))
        assertThat(store.recent()).isEmpty()
    }

    @Test fun groupSummary_isExcluded() = runTest {
        recorder.onPosted(snap(groupSummary = true))
        assertThat(store.recent()).isEmpty()
    }

    @Test fun silent_isExcluded() = runTest {
        recorder.onPosted(snap(importance = NotificationManager.IMPORTANCE_LOW))
        recorder.onPosted(snap(key = "k2", importance = NotificationManager.IMPORTANCE_MIN))
        assertThat(store.recent()).isEmpty()
    }

    @Test fun ownPackage_isExcluded() = runTest {
        recorder.onPosted(snap(pkg = "com.kattappa.assistant"))
        recorder.onPosted(snap(key = "k2", pkg = "com.kattappa.assistant.debug"))
        assertThat(store.recent()).isEmpty()
    }

    @Test fun aNotificationWithNoText_isExcluded() = runTest {
        recorder.onPosted(snap(text = null))
        recorder.onPosted(snap(key = "k2", text = "  "))
        assertThat(store.recent()).isEmpty()
    }

    @Test fun removed_leavesTheStore() = runTest {
        recorder.onPosted(snap())
        recorder.onRemoved("k1")
        assertThat(store.recent()).isEmpty()
    }

    @Test fun gateTurnsOff_clearsTheStore() = runTest {
        recorder.onPosted(snap())
        on = emptySet()
        recorder.syncWithGate()
        assertThat(store.recent()).isEmpty()
    }

    @Test fun syncWithGate_whileStillOn_keepsTheStore() = runTest {
        recorder.onPosted(snap())
        recorder.syncWithGate()
        assertThat(store.recent()).hasSize(1)
    }

    @Test fun postingWhileOff_alsoClearsAnythingOldLeftBehind() = runTest {
        recorder.onPosted(snap())
        on = emptySet()
        recorder.onPosted(snap(key = "k2"))
        assertThat(store.recent()).isEmpty()
    }
}
