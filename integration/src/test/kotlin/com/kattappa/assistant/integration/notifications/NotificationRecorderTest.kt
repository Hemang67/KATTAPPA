package com.kattappa.assistant.integration.notifications

import android.app.Notification
import android.app.NotificationManager
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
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

    // ---- nothing is even looked at while the feature is off

    @Test fun postedWhileOff_neverBuildsTheSnapshot() = runTest {
        on = emptySet()
        var built = 0
        recorder.onPostedLazy { built++; snap() }
        assertThat(built).isEqualTo(0)
        assertThat(store.recent()).isEmpty()
    }

    @Test fun postedWhileOn_buildsAndStores() = runTest {
        recorder.onPostedLazy { snap() }
        assertThat(store.recent()).hasSize(1)
    }

    // ---- the shade is read when the listener connects, so "no notifications" is never a guess

    @Test fun seed_storesWhatIsAlreadyInTheShade_applyingTheSameFilters() = runTest {
        val enabled = recorder.seed {
            listOf(
                snap(key = "a", text = "one"),
                snap(key = "b", text = "two", flags = Notification.FLAG_ONGOING_EVENT),
                snap(key = "c", text = "three", importance = NotificationManager.IMPORTANCE_LOW),
                snap(key = "d", text = "four", groupSummary = true),
            )
        }
        assertThat(enabled).isTrue()
        assertThat(store.recent().map { it.text }).containsExactly("one")
    }

    @Test fun seed_whileOff_readsNothing_andSaysSo() = runTest {
        on = emptySet()
        var read = 0
        val enabled = recorder.seed { read++; listOf(snap()) }
        assertThat(enabled).isFalse()
        assertThat(read).isEqualTo(0)
        assertThat(store.recent()).isEmpty()
    }

    @Test fun syncWithGate_reportsWhetherTheFeatureIsEnabled() = runTest {
        assertThat(recorder.syncWithGate()).isTrue()
        on = emptySet()
        assertThat(recorder.syncWithGate()).isFalse()
    }

    // ---- a switch-off racing an add in flight must not leave anything behind

    @Test fun anAddInFlight_cannotSurviveASwitchOff() = runTest {
        val gateRead = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val slowGate = FeatureGate(
            switchedOn = {
                val value = on // read "on", then wait: the owner switches off in the meantime
                gateRead.complete(Unit)
                release.await()
                value
            },
            requirementMet = { it in met },
        )
        val racing = NotificationRecorder(store, slowGate, ownPackage = "com.kattappa.assistant")
        val add = launch { racing.onPosted(snap()) }
        gateRead.await()
        on = emptySet()
        val sync = launch { racing.syncWithGate() }
        release.complete(Unit)
        advanceUntilIdle()
        add.join()
        sync.join()
        assertThat(store.recent()).isEmpty()
    }
}
