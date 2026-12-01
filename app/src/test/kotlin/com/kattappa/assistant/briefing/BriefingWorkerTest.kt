package com.kattappa.assistant.briefing

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.InMemorySettingsRepository
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.domain.feature.TimeSource
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

private class FakeWork : BriefingWork {
    val delays = mutableListOf<Long>()
    val policies = mutableListOf<SchedulePolicy>()
    override fun enqueue(delayMillis: Long, policy: SchedulePolicy) {
        delays += delayMillis
        policies += policy
    }
    override fun cancel() = Unit
}

private class RecordingNotice : BriefingNotice {
    val posted = mutableListOf<AppLanguage>()
    override fun postReady(language: AppLanguage) {
        posted += language
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BriefingWorkerTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private var on = setOf(AssistantFeature.Briefing)
    private var met = setOf(AssistantFeature.Briefing)
    private val gate = FeatureGate({ on }, { it in met })
    private val settings = InMemorySettingsRepository(AssistantSettings(language = AppLanguage.ENGLISH, briefingOn = true, briefingMinutes = 8 * 60))
    private val notice = RecordingNotice()
    private val work = FakeWork()
    private val zone = ZoneId.of("Asia/Kolkata")
    private val scheduler = BriefingScheduler(work, TimeSource { ZonedDateTime.of(LocalDateTime.of(2026, 11, 28, 8, 0), zone) })

    private fun worker(): BriefingWorker {
        val factory = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
                BriefingWorker(appContext, workerParameters, gate, settings, notice, scheduler)
        }
        return TestListenableWorkerBuilder<BriefingWorker>(context).setWorkerFactory(factory).build()
    }

    @Test fun gateOff_postsNothing_andDoesNotReschedule() = runTest {
        on = emptySet()
        val result = worker().doWork()
        assertThat(result).isEqualTo(ListenableWorker.Result.success())
        assertThat(notice.posted).isEmpty()
        assertThat(work.delays).isEmpty()
    }

    @Test fun switchOnButPermissionRevoked_postsNothing_andDoesNotReschedule() = runTest {
        met = emptySet()
        worker().doWork()
        assertThat(notice.posted).isEmpty()
        assertThat(work.delays).isEmpty()
    }

    @Test fun gateOn_postsOneNotification_inTheOwnersLanguage_andReschedulesTomorrow() = runTest {
        worker().doWork()
        assertThat(notice.posted).containsExactly(AppLanguage.ENGLISH)
        assertThat(work.delays).containsExactly(24 * 60 * 60_000L)
        assertThat(work.policies).containsExactly(SchedulePolicy.Append) // replacing would cancel the very job that is running
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BriefingNotifierTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val notifier = BriefingNotifier(context)

    @Test fun postReady_postsTheLocalisedGoodMorning_withTheBriefingLink() {
        notifier.postReady(AppLanguage.ENGLISH)
        val posted = shadowOf(manager).allNotifications.single()
        assertThat(posted.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString()).isEqualTo("KATTAPPA")
        assertThat(posted.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString()).isEqualTo(Phrases.briefingReady(AppLanguage.ENGLISH))
        val tap = shadowOf(posted.contentIntent).savedIntent
        assertThat(tap.data.toString()).isEqualTo("kattappa://briefing")
        assertThat(tap.`package`).isEqualTo(context.packageName)
    }

    @Test fun postReady_withNotificationsBlocked_postsNothing() {
        shadowOf(manager).setNotificationsEnabled(false)
        notifier.postReady(AppLanguage.ENGLISH)
        assertThat(shadowOf(manager).allNotifications).isEmpty()
    }

    @Test fun theNotificationContentIsOnlyTheGreeting_noBriefingDataIsStored() {
        notifier.postReady(AppLanguage.ENGLISH)
        val text = shadowOf(manager).allNotifications.single().extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString()
        assertThat(text).isEqualTo("Good morning, your briefing is ready ▶")
    }
}
