package com.kattappa.assistant.domain.engine

import com.kattappa.assistant.domain.command.Command

/**
 * What may run while the phone is locked (spec §6.2): the time and date, the weather, the device actions
 * (flashlight, volume, alarm, timer), changing language, checking for updates and cancel. Everything that opens
 * an app, places a call, prepares a message or reads private information needs the phone unlocked first.
 * The `when` is exhaustive on purpose: a new command does not compile until it is classified here.
 */
object LockPolicy {
    fun allowedWhileLocked(c: Command): Boolean = when (c) {
        Command.TimeNow, Command.DateToday, Command.Weather,
        is Command.Flashlight, is Command.Volume, is Command.SetAlarm, is Command.SetTimer,
        is Command.ChangeLanguage, Command.CheckUpdates, Command.Cancel, Command.Unknown,
        -> true

        is Command.OpenApp, Command.OpenKattappaSettings, is Command.OpenSystemSettings,
        is Command.Call, is Command.CallNumber, Command.CallAgain, is Command.Message,
        Command.CalendarToday, Command.Briefing, is Command.ReadNotifications,
        // A question can only be answered by a web search, which opens a browser.
        is Command.Question,
        -> false
    }
}
