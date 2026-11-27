package com.kattappa.assistant.briefing

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.InMemorySettingsRepository
import com.kattappa.assistant.core.data.featureGate
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.TimeSource
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class BriefingSyncTest {
    private class Work : BriefingWork {
        val calls = mutableListOf<SchedulePolicy>()
        var cancels = 0
        override fun enqueue(delayMillis: Long, policy: SchedulePolicy) {
            calls += policy
        }
        override fun cancel() {
            cancels++
        }
    }

    private val work = Work()
    private val zone = ZoneId.of("Asia/Kolkata")
    private val scheduler = BriefingScheduler(work, TimeSource { ZonedDateTime.of(LocalDateTime.of(2026, 11, 28, 8, 5), zone) })
    private var settings = InMemorySettingsRepository(AssistantSettings(briefingOn = true, briefingMinutes = 480))
    private var permission = true
    private fun sync() = BriefingSync(settings.featureGate { permission || it != AssistantFeature.Briefing }, settings, scheduler)

    @Test fun enabled_atStartup_keepsTheJobThatIsAlreadyPending() = runTest {
        sync().sync(replace = false)
        assertThat(work.calls).containsExactly(SchedulePolicy.Keep) // 08:05 start: replacing would cancel today's run
        assertThat(work.cancels).isEqualTo(0)
    }

    @Test fun enabled_afterTheTimeWasChanged_replacesIt() = runTest {
        sync().sync(replace = true)
        assertThat(work.calls).containsExactly(SchedulePolicy.Replace)
    }

    @Test fun switchOff_cancels() = runTest {
        settings = InMemorySettingsRepository(AssistantSettings(briefingOn = false))
        sync().sync(replace = false)
        assertThat(work.cancels).isEqualTo(1)
        assertThat(work.calls).isEmpty()
    }

    @Test fun permissionRevoked_cancels_andWhenGrantedAgainTheNextSyncBringsTheJobBack() = runTest {
        permission = false
        sync().sync(replace = false)
        assertThat(work.cancels).isEqualTo(1)
        permission = true // re-granted in Android's App info: the process was not restarted
        sync().sync(replace = false)
        assertThat(work.calls).containsExactly(SchedulePolicy.Keep)
    }
}
