package com.kattappa.assistant.briefing

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.feature.TimeSource
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

private class RecordingWork : BriefingWork {
    val delays = mutableListOf<Long>()
    var cancels = 0
    override fun enqueue(delayMillis: Long) {
        delays += delayMillis
    }
    override fun cancel() {
        cancels++
    }
}

class BriefingSchedulerTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private var now = ZonedDateTime.of(LocalDateTime.of(2026, 11, 28, 6, 0), zone)
    private val work = RecordingWork()
    private val scheduler = BriefingScheduler(work, TimeSource { now })

    @Test fun schedule_delaysUntilTheNextBriefingTime() {
        scheduler.schedule(8 * 60)
        assertThat(work.delays).containsExactly(2 * 60 * 60_000L)
    }

    @Test fun schedule_afterTheTimeHasPassed_waitsUntilTomorrow() {
        now = ZonedDateTime.of(LocalDateTime.of(2026, 11, 28, 9, 0), zone)
        scheduler.schedule(8 * 60)
        assertThat(work.delays).containsExactly(23 * 60 * 60_000L)
    }

    @Test fun schedule_exactlyNow_waitsAFullDay() {
        now = ZonedDateTime.of(LocalDateTime.of(2026, 11, 28, 8, 0), zone)
        scheduler.schedule(8 * 60)
        assertThat(work.delays).containsExactly(24 * 60 * 60_000L)
    }

    @Test fun cancel_cancels() {
        scheduler.cancel()
        assertThat(work.cancels).isEqualTo(1)
    }
}

/** The real WorkManager adapter: one unique request, replaced on every schedule, removed on cancel. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkManagerBriefingWorkTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var manager: WorkManager
    private lateinit var work: WorkManagerBriefingWork

    @Before fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        manager = WorkManager.getInstance(context)
        work = WorkManagerBriefingWork(context)
    }

    private fun scheduled() = manager.getWorkInfosForUniqueWork(BRIEFING_WORK_NAME).get()
        .filter { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }

    @Test fun enqueue_createsOneUniqueRequest() {
        work.enqueue(60_000L)
        assertThat(scheduled()).hasSize(1)
    }

    @Test fun enqueueTwice_replacesTheFirst() {
        work.enqueue(60_000L)
        work.enqueue(120_000L)
        assertThat(scheduled()).hasSize(1)
    }

    @Test fun cancel_removesIt() {
        work.enqueue(60_000L)
        work.cancel()
        assertThat(scheduled()).isEmpty()
    }
}
