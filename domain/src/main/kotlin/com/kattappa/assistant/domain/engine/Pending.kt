package com.kattappa.assistant.domain.engine

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.domain.command.AppEntry
import com.kattappa.assistant.domain.command.ContactEntry
import com.kattappa.assistant.domain.command.PhoneNumber

/** The settings the engine needs, as a plain view so :domain doesn't depend on storage. */
data class AssistantSettingsView(val language: AppLanguage, val messagingApp: MessagingApp, val directCall: Boolean)

/** What to do with the person once they (and their number) are settled. */
internal sealed interface Goal {
    data object Call : Goal
    data class Message(val app: MessagingApp, val body: String?) : Goal
}

/** The one question KATTAPPA is waiting for an answer to. */
internal sealed interface Kind {
    data class ConfirmApp(val spoken: String, val app: AppEntry) : Kind
    data class ChooseApp(val spoken: String, val options: List<AppEntry>) : Kind
    data class RememberApp(val spoken: String, val app: AppEntry) : Kind
    data class ConfirmContact(val spoken: String, val contact: ContactEntry, val goal: Goal) : Kind
    data class ChooseContact(val spoken: String, val options: List<ContactEntry>, val goal: Goal) : Kind
    /** [offerAlias] is false when the name already resolved on its own, so there is nothing new to remember. */
    data class ChooseNumber(val spoken: String, val contact: ContactEntry, val goal: Goal, val offerAlias: Boolean) : Kind
    data class RememberContact(val spoken: String, val contact: ContactEntry, val number: PhoneNumber, val goal: Goal) : Kind
    data class AskBody(val name: String, val number: String, val app: MessagingApp) : Kind
    data class ConfirmMessage(val name: String, val number: String, val app: MessagingApp, val body: String) : Kind
    data class ConfirmCall(val number: String, val name: String) : Kind
    data class ConfirmNumber(val number: String) : Kind
    data class OfferSearch(val query: String) : Kind
    data class OfferSms(val number: String, val body: String?, val name: String) : Kind
}

/** A question in flight. It is forgotten after [expiresAt]; [misses] counts answers that weren't answers. */
internal class Pending(val kind: Kind, val expiresAt: Long, val reprompt: String, var misses: Int = 0)
