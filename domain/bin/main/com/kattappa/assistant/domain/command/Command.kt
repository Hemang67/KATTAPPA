package com.kattappa.assistant.domain.command

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp

enum class SystemPanel { Main, WiFi, Bluetooth }

enum class VolumeChange { Up, Down, Mute }

/** Things KATTAPPA will do in later phases; for now it says so honestly. */
enum class Upcoming { Weather, Briefing, Notifications }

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
    data class SetAlarm(val time: ClockTime) : Command
    data class SetTimer(val seconds: Int) : Command
    data object TimeNow : Command
    data object DateToday : Command
    data class ChangeLanguage(val language: AppLanguage) : Command
    data object CheckUpdates : Command
    data object Cancel : Command
    data class ComingLater(val feature: Upcoming) : Command
    data class Question(val text: String) : Command
    data object Unknown : Command
}
