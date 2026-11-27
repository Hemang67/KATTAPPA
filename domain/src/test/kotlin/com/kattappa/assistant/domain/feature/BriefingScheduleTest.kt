package com.kattappa.assistant.domain.feature

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class BriefingScheduleTest {
    private val kolkata = ZoneId.of("Asia/Kolkata")
    private fun at(h: Int, m: Int, zone: ZoneId = kolkata, day: Int = 28) = ZonedDateTime.of(LocalDateTime.of(2026, 11, day, h, m), zone)
    private val eight = 8 * 60

    @Test fun nextBriefingTime_laterToday_isToday() {
        assertThat(nextBriefingTime(at(6, 0), eight)).isEqualTo(at(8, 0))
    }

    @Test fun nextBriefingTime_alreadyPassed_isTomorrow() {
        assertThat(nextBriefingTime(at(9, 0), eight)).isEqualTo(at(8, 0, day = 29))
    }

    @Test fun nextBriefingTime_exactlyNow_isTomorrow() {
        assertThat(nextBriefingTime(at(8, 0), eight)).isEqualTo(at(8, 0, day = 29))
    }

    @Test fun nextBriefingTime_midnightAndLastMinute() {
        assertThat(nextBriefingTime(at(23, 30), 0)).isEqualTo(at(0, 0, day = 29))
        assertThat(nextBriefingTime(at(23, 58), 1439)).isEqualTo(at(23, 59))
    }

    @Test fun nextBriefingTime_acrossDstSpringForward_stays0800Local() {
        val london = ZoneId.of("Europe/London") // clocks go forward on 2026-03-29
        val now = ZonedDateTime.of(LocalDateTime.of(2026, 3, 28, 9, 0), london)
        val next = nextBriefingTime(now, eight)
        assertThat(next.toLocalDate()).isEqualTo(java.time.LocalDate.of(2026, 3, 29))
        assertThat(next.toLocalTime()).isEqualTo(java.time.LocalTime.of(8, 0))
        // 08:00 BST is 07:00 UTC: 22 hours after 09:00 GMT, not 23 (the day was 23 hours long).
        assertThat(Duration.between(now, next).toHours()).isEqualTo(22)
    }

    @Test fun nextBriefingTime_acrossDstFallBack_stays0800Local() {
        val london = ZoneId.of("Europe/London") // clocks go back on 2026-10-25
        val now = ZonedDateTime.of(LocalDateTime.of(2026, 10, 24, 9, 0), london)
        val next = nextBriefingTime(now, eight)
        assertThat(next.toLocalTime()).isEqualTo(java.time.LocalTime.of(8, 0))
        assertThat(Duration.between(now, next).toHours()).isEqualTo(24)
    }

    // ---- is it due

    @Test fun briefingDue_afterTheTime_notYetToday_isTrue() = assertThat(briefingDue(at(9, 0), eight, null)).isTrue()
    @Test fun briefingDue_beforeTheTime_isFalse() = assertThat(briefingDue(at(7, 59), eight, null)).isFalse()
    @Test fun briefingDue_alreadyToday_isFalse() = assertThat(briefingDue(at(9, 0), eight, "2026-11-28")).isFalse()
    @Test fun briefingDue_lastWasYesterday_isTrue() = assertThat(briefingDue(at(9, 0), eight, "2026-11-27")).isTrue()

    // ---- auto-speak

    private fun speak(
        now: ZonedDateTime = at(9, 0),
        minutes: Int = eight,
        last: String? = null,
        on: Boolean = true,
        ringerNormal: Boolean = true,
        inCall: Boolean = false,
    ) = shouldAutoSpeak(now, minutes, last, on, ringerNormal, inCall)

    @Test fun shouldAutoSpeak_allConditionsMet_isTrue() = assertThat(speak()).isTrue()

    @Test fun shouldAutoSpeak_autoSpeakOff_isFalse() = assertThat(speak(on = false)).isFalse()

    @Test fun shouldAutoSpeak_beforeTheTime_isFalse() = assertThat(speak(now = at(7, 59))).isFalse()

    @Test fun shouldAutoSpeak_exactlyAtTheTime_isTrue() = assertThat(speak(now = at(8, 0))).isTrue()

    @Test fun shouldAutoSpeak_alreadySpokenToday_isFalse() = assertThat(speak(last = "2026-11-28")).isFalse()

    @Test fun shouldAutoSpeak_spokenYesterday_isTrue() = assertThat(speak(last = "2026-11-27")).isTrue()

    @Test fun shouldAutoSpeak_ringerNotNormal_isFalse() = assertThat(speak(ringerNormal = false)).isFalse()

    @Test fun shouldAutoSpeak_inACall_isFalse() = assertThat(speak(inCall = true)).isFalse()
}
