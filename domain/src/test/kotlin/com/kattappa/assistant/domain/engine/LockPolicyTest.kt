package com.kattappa.assistant.domain.engine

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.command.ClockTime
import com.kattappa.assistant.domain.command.Command
import com.kattappa.assistant.domain.command.SystemPanel
import com.kattappa.assistant.domain.command.VolumeChange
import org.junit.Test

/** LockPolicy is an exhaustive `when`, so a new command cannot compile until it is classified; this pins the classification. */
class LockPolicyTest {
    @Test fun safeCommands_runWhileLocked() {
        val safe = listOf(
            Command.TimeNow, Command.DateToday, Command.Weather, Command.Flashlight(true), Command.Volume(VolumeChange.Up),
            Command.SetAlarm(ClockTime(6, 30)), Command.SetTimer(60), Command.ChangeLanguage(AppLanguage.HINDI),
            Command.CheckUpdates, Command.Cancel, Command.Unknown,
        )
        for (c in safe) assertThat(LockPolicy.allowedWhileLocked(c)).isTrue()
    }

    @Test fun everythingThatOpensAnAppOrReadsPrivateThings_needsUnlock() {
        val unsafe = listOf(
            Command.OpenApp("whatsapp"), Command.OpenKattappaSettings, Command.OpenSystemSettings(SystemPanel.WiFi),
            Command.Call("papa"), Command.CallNumber("9876543210"), Command.CallAgain,
            Command.Message("harsh", "hi", null), Command.CalendarToday, Command.Briefing, Command.ReadNotifications(null),
            Command.Question("who is the prime minister"),
        )
        for (c in unsafe) assertThat(LockPolicy.allowedWhileLocked(c)).isFalse()
    }
}
