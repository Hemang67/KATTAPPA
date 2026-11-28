package com.kattappa.assistant.briefing

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.data.AssistantSettings
import com.kattappa.assistant.core.data.InMemorySettingsRepository
import com.kattappa.assistant.core.data.featureGate
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.TimeSource
import com.kattappa.assistant.voice.wakeword.WakeWordRunner
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class FeatureSyncTest {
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
    private var wakeWordReady = true
    private val runner = FakeRunner()

    private class FakeRunner : WakeWordRunner {
        var starts = 0
        var stops = 0
        override var running = false
        override fun start() {
            starts++
            running = true
        }
        override fun stop() {
            stops++
            running = false
        }
    }

    private fun sync() = FeatureSync(
        settings.featureGate { (permission || it != AssistantFeature.Briefing) && (wakeWordReady || it != AssistantFeature.WakeWord) },
        settings,
        scheduler,
        runner,
    )
    private fun wakeWordOn(on: Boolean = true) = InMemorySettingsRepository(AssistantSettings(wakeWordOn = on))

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

    // ---- the wake-word service (Phase 5a)

    @Test fun wakeWord_enabled_andVisible_startsTheService() = runTest {
        settings = wakeWordOn()
        sync().sync(replace = false, visible = true)
        assertThat(runner.starts).isEqualTo(1)
    }

    @Test fun wakeWord_enabled_butNotVisible_doesNotStartIt() = runTest {
        settings = wakeWordOn()
        sync().sync(replace = false, visible = false)
        assertThat(runner.starts).isEqualTo(0)
    }

    @Test fun wakeWord_alreadyRunning_isNotStartedTwice() = runTest {
        settings = wakeWordOn()
        sync().sync(replace = false, visible = true)
        sync().sync(replace = false, visible = true)
        assertThat(runner.starts).isEqualTo(1)
    }

    @Test fun wakeWord_switchedOff_stopsIt_whetherOrNotVisible() = runTest {
        settings = wakeWordOn()
        sync().sync(replace = false, visible = true)
        settings.setFeatureOn("WakeWord", false)
        sync().sync(replace = false, visible = false)
        assertThat(runner.stops).isEqualTo(1)
        assertThat(runner.running).isFalse()
    }

    @Test fun wakeWord_roleLostOrPermissionRevokedOrModelDeleted_stopsIt() = runTest {
        settings = wakeWordOn()
        sync().sync(replace = false, visible = true)
        wakeWordReady = false // the gate folds the role, the microphone/notification permission and the model into one answer
        sync().sync(replace = false, visible = true)
        assertThat(runner.stops).isEqualTo(1)
        assertThat(runner.running).isFalse()
        wakeWordReady = true
        sync().sync(replace = false, visible = false) // restarted only when Home is visible again
        assertThat(runner.starts).isEqualTo(1)
        sync().sync(replace = false, visible = true)
        assertThat(runner.starts).isEqualTo(2)
    }

    @Test fun wakeWord_neverStarted_whileOff_noCallsToTheRunnerAtAll() = runTest {
        settings = wakeWordOn(false)
        sync().sync(replace = false, visible = true)
        sync().sync(replace = false, visible = false)
        assertThat(runner.starts).isEqualTo(0)
        assertThat(runner.stops).isEqualTo(0)
    }

    @Test fun briefing_isUnaffectedByTheWakeWord() = runTest {
        settings = InMemorySettingsRepository(AssistantSettings(briefingOn = true, briefingMinutes = 480, wakeWordOn = true))
        sync().sync(replace = false, visible = true)
        assertThat(work.calls).containsExactly(SchedulePolicy.Keep)
        assertThat(runner.starts).isEqualTo(1)
    }
}
