package com.kattappa.assistant.domain

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.command.ClockTime
import com.kattappa.assistant.domain.command.SystemPanel
import com.kattappa.assistant.domain.command.VolumeChange
import com.kattappa.assistant.domain.conversation.ConversationPrompt

/** Something to do on the phone as a result of a turn. */
sealed interface AssistantAction {
    data object None : AssistantAction

    /** KATTAPPA's own settings screen (handled by the app). */
    data object OpenSettings : AssistantAction
    data class OpenApp(val packageName: String, val activity: String, val label: String) : AssistantAction

    /** Open the dialler with [number] filled in; the owner presses call. */
    data class Dial(val number: String, val name: String) : AssistantAction

    /** Place the call straight away (needs CALL_PHONE and a spoken yes). */
    data class CallNow(val number: String, val name: String) : AssistantAction
    data class Sms(val number: String, val body: String?, val name: String) : AssistantAction
    data class WhatsApp(val numberE164: String, val body: String?, val name: String, val business: Boolean) : AssistantAction
    data class TelegramShare(val body: String?, val name: String) : AssistantAction
    data class WebSearch(val query: String) : AssistantAction
    data class Flashlight(val on: Boolean) : AssistantAction
    data class Volume(val change: VolumeChange) : AssistantAction
    data class Brightness(val change: com.kattappa.assistant.domain.command.BrightnessChange) : AssistantAction
    data class Media(val key: com.kattappa.assistant.domain.command.MediaKey) : AssistantAction
    data object BatteryLevel : AssistantAction
    data class PhoneAction(val action: com.kattappa.assistant.domain.command.GlobalPhoneAction) : AssistantAction
    data class SetAlarm(val time: ClockTime) : AssistantAction
    data class SetTimer(val seconds: Int) : AssistantAction
    data class OpenSystemSettings(val panel: SystemPanel) : AssistantAction
    data object CheckUpdates : AssistantAction

    /** Changes the conversation language (persisted by the app). */
    data class SetLanguage(val language: AppLanguage) : AssistantAction
}

/** What really happened when an action was carried out. */
sealed interface ActionResult {
    data object Done : ActionResult

    /** Done, with something to say (the battery level). */
    data class Value(val text: String) : ActionResult

    /** Another app was opened with the request; what happens next is up to the owner or that app. */
    data object HandedOff : ActionResult
    data class NotInstalled(val appName: String) : ActionResult
    data class NeedsPermission(val permission: String) : ActionResult

    /** The phone can't do it (for example, no flashlight). */
    data object Unavailable : ActionResult
    data class Failed(val reason: String) : ActionResult
}

/** Carries out an [AssistantAction] on the phone and reports truthfully what happened. */
fun interface ActionExecutor {
    suspend fun execute(action: AssistantAction): ActionResult
}

/** One thing the owner said: the recogniser's guesses, best first, and the language it was said in. */
data class Utterance(val alternatives: List<String>, val language: AppLanguage)

/**
 * KATTAPPA's answer. [text] is spoken first; then [action] (if any) is carried out and its outcome
 * described. [listenAgain] means a question was asked and the answer should be listened for.
 */
data class EngineReply(
    val text: String,
    val action: AssistantAction = AssistantAction.None,
    val listenAgain: Boolean = false,
    val prompt: ConversationPrompt? = null,
    /** Spoken at a raised volume: the owner asked for it to be heard (notifications, for one). */
    val loud: Boolean = false,
)

/** Understands what was said and decides what to do and say. Returns null for blank input. */
interface AssistantEngine {
    suspend fun handle(u: Utterance): EngineReply?

    /** What to say about [action] now that [result] is known (and, if needed, what to ask next). */
    fun describe(action: AssistantAction, result: ActionResult, language: AppLanguage): EngineReply
}
