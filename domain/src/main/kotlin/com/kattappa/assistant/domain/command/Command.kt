package com.kattappa.assistant.domain.command

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp

enum class SystemPanel { Main, WiFi, Bluetooth, Hotspot, Airplane, Nfc, Location }

enum class BrightnessChange { Up, Down, Max, Min }

enum class MediaKey { PlayPause, Next, Previous }

/** Things only the accessibility service can press: the lock button, a screenshot, the notification shade, quick settings. */
enum class GlobalPhoneAction { Lock, Screenshot, Notifications, QuickSettings }

enum class VolumeChange { Up, Down, Mute }

/**
 * What the owner asked for, before anything is looked up. Names are the spoken (normalised)
 * words: matching them to real apps and contacts is the resolvers' job. Message bodies keep the
 * dictated text exactly.
 */
sealed interface Command {
    data class OpenApp(val name: String) : Command
    data object OpenKattappaSettings : Command
    data class OpenSystemSettings(val panel: SystemPanel) : Command
    data class Call(val target: String) : Command
    data class CallNumber(val digits: String) : Command
    data object CallAgain : Command
    data class Message(val target: String, val body: String?, val app: MessagingApp?) : Command
    data class Flashlight(val on: Boolean) : Command
    data class Volume(val change: VolumeChange) : Command
    data class Brightness(val change: BrightnessChange) : Command
    data class Media(val key: MediaKey) : Command
    data object BatteryLevel : Command
    data class PhoneAction(val action: GlobalPhoneAction) : Command
    data class SetAlarm(val time: ClockTime) : Command
    data class SetTimer(val seconds: Int) : Command
    data object TimeNow : Command
    data object DateToday : Command
    data class ChangeLanguage(val language: AppLanguage) : Command
    data object CheckUpdates : Command
    data object Cancel : Command
    data object Weather : Command
    data object Briefing : Command
    data object CalendarToday : Command

    /** [from] is the spoken name of the person whose messages to read, or null for a summary of everything. */
    data class ReadNotifications(val from: String?) : Command
    data class Question(val text: String) : Command
    data object Unknown : Command
}
