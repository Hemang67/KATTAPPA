package com.kattappa.assistant.domain.engine

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.EngineReply
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.Utterance
import com.kattappa.assistant.domain.command.AliasStore
import com.kattappa.assistant.domain.command.AppAlias
import com.kattappa.assistant.domain.command.AppEntry
import com.kattappa.assistant.domain.command.AppResolution
import com.kattappa.assistant.domain.command.AppResolver
import com.kattappa.assistant.domain.command.ClockTime
import com.kattappa.assistant.domain.command.Command
import com.kattappa.assistant.domain.command.CommandParser
import com.kattappa.assistant.domain.command.ContactAlias
import com.kattappa.assistant.domain.command.ContactEntry
import com.kattappa.assistant.domain.command.ContactResolution
import com.kattappa.assistant.domain.command.ContactResolver
import com.kattappa.assistant.domain.command.Lexicon
import com.kattappa.assistant.domain.command.PhoneNumber
import com.kattappa.assistant.domain.command.e164India
import com.kattappa.assistant.domain.command.normalizeAlias
import com.kattappa.assistant.domain.command.ordinalChoice
import com.kattappa.assistant.domain.command.spokenDigits
import com.kattappa.assistant.domain.conversation.ConversationPrompt
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.BriefingBuilder
import com.kattappa.assistant.domain.feature.FeatureServices
import com.kattappa.assistant.domain.feature.WeatherResult
import com.kattappa.assistant.domain.text.NameMatcher
import com.kattappa.assistant.domain.text.TextNormalizer
import java.time.LocalDateTime

/**
 * KATTAPPA's understanding and dialog, with no AI model. It parses what was said, resolves apps
 * and people, asks when unsure, confirms before calls and messages, and never says an action
 * worked until the phone says it did.
 *
 * Holds at most one pending question (forgotten after 30 s). An answer is used exactly once; a new
 * command replaces the question; an answer that is neither is asked about once more, then dropped.
 */
class RuleAssistantEngine(
    private val apps: AppResolver,
    private val contacts: ContactResolver,
    private val aliases: AliasStore,
    private val matcher: NameMatcher,
    private val settings: suspend () -> AssistantSettingsView,
    private val clock: () -> Long,
    private val today: () -> LocalDateTime,
    private val features: FeatureServices,
) : AssistantEngine {

    private var pending: Pending? = null
    private var lastCall: Pair<String, String>? = null // number, name

    override suspend fun handle(u: Utterance): EngineReply? {
        if (u.alternatives.none { it.isNotBlank() }) return null
        directCall = settings().directCall
        pending?.let { if (clock() > it.expiresAt) pending = null }
        val question = pending
        return if (question != null) answer(question, u) else fresh(u)
    }

    // ======================================================================== answering a question

    private enum class Answer { Yes, No, Other }

    private fun answerOf(alternatives: List<String>): Answer {
        for (alternative in alternatives) {
            val text = TextNormalizer.normalize(alternative)
            val first = text.substringBefore(' ')
            when {
                text in Lexicon.yesWords || first in Lexicon.yesWords -> return Answer.Yes
                text in Lexicon.noWords || first in Lexicon.noWords -> return Answer.No
            }
        }
        return Answer.Other
    }

    private suspend fun answer(p: Pending, u: Utterance): EngineReply {
        val l = u.language
        val command = CommandParser.parseBest(u.alternatives).first
        val answer = answerOf(u.alternatives)
        if (command is Command.Cancel) return cancel(l)
        // Every pending question leads to a call, a message, an app or a search. If the phone locked before the
        // answer came, nothing runs: the question is dropped and the owner is asked to unlock.
        if (features.lock.isLocked()) {
            pending = null
            return EngineReply(Phrases.needUnlock(l))
        }

        val kind = p.kind
        if (kind is Kind.AskBody) { // free text: anything but a refusal is the message
            if (answer == Answer.No) return cancel(l)
            pending = null
            return confirmMessage(kind.name, kind.number, kind.app, u.alternatives.first { it.isNotBlank() }.trim(), l)
        }

        val reply: EngineReply? = when (kind) {
            is Kind.AskBody -> null
            is Kind.ConfirmApp -> if (answer == Answer.Yes) done { offerAppAlias(kind.spoken, kind.app, l) } else null
            is Kind.ChooseApp -> pick(u, kind.options.map { it.label })?.let { i -> done { offerAppAlias(kind.spoken, kind.options[i], l) } }
            is Kind.RememberApp -> when (answer) {
                Answer.Yes -> done {
                    aliases.saveApp(AppAlias(kind.spoken, kind.app.packageName, kind.app.label))
                    EngineReply(Phrases.remembered(l), openApp(kind.app))
                }
                Answer.No -> done { EngineReply("", openApp(kind.app)) }
                Answer.Other -> null
            }
            is Kind.ConfirmContact -> if (answer == Answer.Yes) done { afterContactChosen(kind.spoken, kind.contact, kind.goal, l) } else null
            is Kind.ChooseContact ->
                pick(u, kind.options.map { it.displayName })?.let { i -> done { afterContactChosen(kind.spoken, kind.options[i], kind.goal, l) } }
            is Kind.ChooseNumber ->
                pick(u, kind.contact.numbers.map { it.label })?.let { i ->
                    done {
                        val number = kind.contact.numbers[i]
                        if (kind.offerAlias) offerContactAlias(kind.spoken, kind.contact, number, kind.goal, l)
                        else proceed(kind.goal, kind.contact, number, l)
                    }
                }
            is Kind.RememberContact -> when (answer) {
                Answer.Yes -> done {
                    val saved = kind.number.number.takeIf { kind.contact.numbers.size > 1 }
                    aliases.saveContact(ContactAlias(kind.spoken, kind.contact.lookupKey, kind.contact.displayName, saved))
                    val next = proceed(kind.goal, kind.contact, kind.number, l)
                    next.copy(text = listOf(Phrases.remembered(l), next.text).filter { it.isNotBlank() }.joinToString(" "))
                }
                Answer.No -> done { proceed(kind.goal, kind.contact, kind.number, l) }
                Answer.Other -> null
            }
            is Kind.ConfirmMessage ->
                if (answer == Answer.Yes) done { EngineReply("", messageAction(kind.app, kind.number, kind.body, kind.name)) } else null
            is Kind.ConfirmCall ->
                if (answer == Answer.Yes) done {
                    lastCall = kind.number to kind.name
                    EngineReply("", AssistantAction.CallNow(kind.number, kind.name))
                } else null
            is Kind.ConfirmNumber ->
                if (answer == Answer.Yes) done {
                    lastCall = kind.number to kind.number
                    EngineReply("", if (directCall) AssistantAction.CallNow(kind.number, kind.number) else AssistantAction.Dial(kind.number, kind.number))
                } else null
            is Kind.OfferSearch -> if (answer == Answer.Yes) done { EngineReply("", AssistantAction.WebSearch(kind.query)) } else null
            is Kind.OfferSms -> if (answer == Answer.Yes) done { EngineReply("", AssistantAction.Sms(kind.number, kind.body, kind.name)) } else null
        }
        if (reply != null) return reply

        if (answer == Answer.No) return cancel(l)
        if (command !is Command.Unknown) { // a new request replaces the question
            pending = null
            return fresh(u)
        }
        p.misses++
        if (p.misses >= 2) return cancel(l)
        return EngineReply(p.reprompt, listenAgain = true)
    }

    /** Clears the question, then runs [block]: an answer is used exactly once. */
    private inline fun done(block: () -> EngineReply): EngineReply {
        pending = null
        return block()
    }

    /** The option the owner chose: "the second one", or part of a name ("shah"); null when unclear or ambiguous. */
    private fun pick(u: Utterance, labels: List<String>): Int? {
        for (alternative in u.alternatives) {
            ordinalChoice(alternative)?.let { n -> if (n in 1..labels.size) return n - 1 }
        }
        for (alternative in u.alternatives) {
            val single = TextNormalizer.normalize(alternative).split(' ').size == 1
            val hits = labels.indices.filter { i ->
                matcher.exact(alternative, labels[i]) ||
                    (single && labels[i].split(' ').any { word -> matcher.exact(alternative, word) })
            }
            if (hits.size == 1) return hits.single()
        }
        return null
    }

    // ======================================================================== new requests

    private suspend fun fresh(u: Utterance): EngineReply {
        val l = u.language
        val command = CommandParser.parseBest(u.alternatives).first
        if (features.lock.isLocked() && !LockPolicy.allowedWhileLocked(command)) return EngineReply(Phrases.needUnlock(l))
        val now = today()
        return when (command) {
            is Command.OpenApp -> resolveApp(command.name, l)
            Command.OpenKattappaSettings -> EngineReply("", AssistantAction.OpenSettings)
            is Command.OpenSystemSettings -> EngineReply("", AssistantAction.OpenSystemSettings(command.panel))
            is Command.Call -> callOrApp(command.target, l)
            is Command.CallNumber -> {
                val number = e164India(command.digits) ?: command.digits
                ask(Kind.ConfirmNumber(number), Phrases.confirmNumber(spokenDigits(number), l), Phrases.sayYesOrNo(l))
            }
            Command.CallAgain -> lastCall?.let { (number, name) -> callFlow(number, name, l) } ?: EngineReply(Phrases.noCallToRepeat(l))
            // (settings were read at the start of this turn)
            is Command.Message -> message(command, l)
            is Command.Flashlight -> EngineReply("", AssistantAction.Flashlight(command.on))
            is Command.Volume -> EngineReply("", AssistantAction.Volume(command.change))
            is Command.Brightness -> EngineReply("", AssistantAction.Brightness(command.change))
            is Command.Media -> EngineReply("", AssistantAction.Media(command.key))
            Command.BatteryLevel -> EngineReply("", AssistantAction.BatteryLevel)
            is Command.PhoneAction -> phoneAction(command.action, l)
            is Command.SetAlarm -> EngineReply("", AssistantAction.SetAlarm(command.time))
            is Command.SetTimer -> EngineReply("", AssistantAction.SetTimer(command.seconds))
            Command.TimeNow -> EngineReply(Phrases.timeNow(ClockTime(now.hour, now.minute), l))
            Command.DateToday -> EngineReply(Phrases.dateToday(now.toLocalDate(), l))
            is Command.ChangeLanguage -> EngineReply("", AssistantAction.SetLanguage(command.language))
            Command.CheckUpdates -> EngineReply("", AssistantAction.CheckUpdates)
            Command.Cancel -> cancel(l)
            Command.Weather -> weather(l)
            Command.CalendarToday -> calendarToday(l)
            Command.Briefing -> briefing(l, now)
            is Command.ReadNotifications -> readNotifications(command.from, l)
            is Command.Question -> ask(Kind.OfferSearch(command.text), Phrases.questionOffline(l), Phrases.sayYesOrNo(l))
            Command.Unknown -> EngineReply(Phrases.notUnderstood(l))
        }
    }

    /** Pressing the lock button, taking a screenshot and the like need the Phone lock switch (and its accessibility service). */
    private suspend fun phoneAction(action: com.kattappa.assistant.domain.command.GlobalPhoneAction, l: AppLanguage): EngineReply {
        if (!features.gate.isEnabled(AssistantFeature.PhoneLock)) return EngineReply(Phrases.featureOff(AssistantFeature.PhoneLock, l))
        return EngineReply("", AssistantAction.PhoneAction(action))
    }

    private suspend fun weather(l: AppLanguage): EngineReply {
        if (!features.gate.isEnabled(AssistantFeature.Weather)) return EngineReply(Phrases.featureOff(AssistantFeature.Weather, l))
        return EngineReply(
            when (val r = features.weather.today()) {
                is WeatherResult.Ok -> Phrases.weatherNow(r.report, l)
                WeatherResult.NoLocation -> Phrases.weatherNoLocation(l)
                WeatherResult.Unreachable -> Phrases.weatherUnreachable(l)
            },
        )
    }

    /**
     * "Today's briefing": the date, the weather and today's calendar, whenever it is asked for. It needs no briefing
     * switch (that one is for the scheduled morning briefing); weather and calendar each follow their own switch, and a
     * source that is off or locked is named, never skipped silently.
     */
    private suspend fun briefing(l: AppLanguage, now: LocalDateTime): EngineReply =
        EngineReply(BriefingBuilder(features, { now }, features.zone).build(l, TODAYS_BRIEFING))

    private suspend fun readNotifications(from: String?, l: AppLanguage): EngineReply {
        if (!features.gate.isEnabled(AssistantFeature.Notifications)) return EngineReply(Phrases.featureOff(AssistantFeature.Notifications, l))
        // Message text is private: never read aloud from a locked phone.
        if (features.lock.isLocked()) return EngineReply(Phrases.needUnlock(l))
        val items = features.notifications.recent() // newest first
        if (from == null) {
            return if (items.isEmpty()) EngineReply(Phrases.noNotifications(l)) else EngineReply(Phrases.notificationsSummary(items, l), loud = true)
        }
        val theirs = items.filter { item -> item.sender?.let { sameSender(from, it) } == true }
        if (theirs.isEmpty()) return EngineReply(Phrases.noNotificationsFrom(from, l))
        val latest = theirs.take(MAX_NOTIFICATIONS_READ).reversed() // oldest first reads naturally
        return EngineReply(Phrases.notificationsFrom(theirs.first().sender!!, latest.map { it.text }, l), loud = true)
    }

    /** "harsh", "हर्ष" or "harsj" all find "Harsh Patel": the whole name or any single word of it, same rule as contacts. */
    private fun sameSender(spoken: String, sender: String): Boolean =
        (listOf(sender) + sender.split(' ').filter { it.isNotBlank() }).any { candidate ->
            matcher.exact(spoken, candidate) || matcher.score(spoken, candidate) >= NAME_THRESHOLD
        }

    private suspend fun calendarToday(l: AppLanguage): EngineReply {
        if (!features.gate.isEnabled(AssistantFeature.Calendar)) return EngineReply(Phrases.featureOff(AssistantFeature.Calendar, l))
        // Private information is never read aloud from a locked phone.
        if (features.lock.isLocked()) return EngineReply(Phrases.needUnlock(l))
        val events = features.calendar.today()
        return EngineReply(if (events.isEmpty()) Phrases.calendarEmpty(l) else Phrases.calendarToday(events, l, features.zone))
    }

    private fun cancel(l: AppLanguage): EngineReply {
        pending = null
        return EngineReply(Phrases.cancelled(l))
    }

    private fun ask(kind: Kind, text: String, reprompt: String): EngineReply {
        pending = Pending(kind, clock() + PENDING_TTL_MILLIS, reprompt)
        return EngineReply(text, listenAgain = true)
    }

    // ---- apps

    private fun openApp(app: AppEntry) = AssistantAction.OpenApp(app.packageName, app.activity, app.label)

    private suspend fun resolveApp(name: String, l: AppLanguage): EngineReply = when (val r = apps.resolve(name)) {
        is AppResolution.Found -> EngineReply("", openApp(r.app))
        is AppResolution.Choose -> {
            val question = Phrases.whichOne(r.options.map { it.label }, l)
            ask(Kind.ChooseApp(name, r.options), question, question)
        }
        is AppResolution.Suggest ->
            ask(Kind.ConfirmApp(name, r.app), Phrases.didYouMeanApp(title(name), r.app.label, l), Phrases.sayYesOrNo(l))
        is AppResolution.NotFound -> EngineReply(Phrases.appNotFound(title(name), l))
    }

    /** After a clarification, offer to remember it. Asked before the app opens: once it is open KATTAPPA can no longer listen. */
    private fun offerAppAlias(spoken: String, app: AppEntry, l: AppLanguage): EngineReply {
        if (normalizeAlias(spoken).isEmpty()) return EngineReply("", openApp(app))
        return ask(Kind.RememberApp(spoken, app), Phrases.rememberAlias(title(spoken), app.label, l), Phrases.sayYesOrNo(l))
    }

    // ---- people

    /**
     * "call of duty" is a call to "of duty" only when there is such a contact. When nobody by that name exists and the
     * whole phrase is (or closely matches) an installed app's name, it is that app, not a contact search.
     */
    private suspend fun callOrApp(target: String, l: AppLanguage): EngineReply {
        val phrase = "call $target"
        val asApp = apps.resolve(phrase)
        if (asApp is AppResolution.Found || asApp is AppResolution.Suggest) {
            val asContact = contacts.resolve(target)
            if (asContact is ContactResolution.NotFound || asContact == ContactResolution.NoPermission) return resolveApp(phrase, l)
        }
        return withContact(target, Goal.Call, l)
    }

    private suspend fun withContact(target: String, goal: Goal, l: AppLanguage): EngineReply = when (val r = contacts.resolve(target)) {
        ContactResolution.NoPermission ->
            EngineReply(Phrases.contactsPermission(l), prompt = ConversationPrompt.ContactsPermission)
        is ContactResolution.NotFound -> EngineReply(Phrases.contactNotFound(title(target), l))
        is ContactResolution.Suggest ->
            ask(Kind.ConfirmContact(target, r.contact, goal), Phrases.didYouMeanContact(title(target), r.contact.displayName, l), Phrases.sayYesOrNo(l))
        is ContactResolution.ChooseContact -> {
            val question = Phrases.whichOne(r.options.map { it.displayName }, l)
            ask(Kind.ChooseContact(target, r.options, goal), question, question)
        }
        is ContactResolution.ChooseNumber -> askWhichNumber(target, r.contact, goal, offerAlias = false, l)
        is ContactResolution.Found -> proceed(goal, r.contact, r.number, l)
    }

    private fun askWhichNumber(spoken: String, contact: ContactEntry, goal: Goal, offerAlias: Boolean, l: AppLanguage): EngineReply {
        val question = Phrases.whichNumber(contact.displayName, contact.numbers.map { it.label }, l)
        return ask(Kind.ChooseNumber(spoken, contact, goal, offerAlias), question, question)
    }

    /** The owner settled who they meant (a suggestion accepted or a choice made): find the number, then offer to remember. */
    private fun afterContactChosen(spoken: String, contact: ContactEntry, goal: Goal, l: AppLanguage): EngineReply =
        when (val r = contacts.numberFor(contact)) {
            is ContactResolution.Found -> offerContactAlias(spoken, r.contact, r.number, goal, l)
            is ContactResolution.ChooseNumber -> askWhichNumber(spoken, r.contact, goal, offerAlias = true, l)
            else -> EngineReply(Phrases.contactNotFound(title(spoken), l))
        }

    private fun offerContactAlias(spoken: String, contact: ContactEntry, number: PhoneNumber, goal: Goal, l: AppLanguage): EngineReply =
        if (normalizeAlias(spoken).isEmpty()) {
            proceed(goal, contact, number, l)
        } else {
            ask(Kind.RememberContact(spoken, contact, number, goal), Phrases.rememberAlias(title(spoken), contact.displayName, l), Phrases.sayYesOrNo(l))
        }

    private fun proceed(goal: Goal, contact: ContactEntry, number: PhoneNumber, l: AppLanguage): EngineReply = when (goal) {
        Goal.Call -> callFlow(number.number, contact.displayName, l)
        is Goal.Message -> messageFlow(goal, contact.displayName, number.number, l)
    }

    // ---- calls

    /** Read at the start of every turn, so a changed setting applies to the very next request. */
    private var directCall = false

    private fun callFlow(number: String, name: String, l: AppLanguage): EngineReply =
        if (directCall) {
            ask(Kind.ConfirmCall(number, name), Phrases.confirmCall(name, l), Phrases.sayYesOrNo(l))
        } else {
            lastCall = number to name
            EngineReply("", AssistantAction.Dial(number, name))
        }

    // ---- messages

    private suspend fun message(command: Command.Message, l: AppLanguage): EngineReply {
        val goal = Goal.Message(command.app ?: settings().messagingApp, command.body)
        val number = command.target.takeIf { target -> target.all(Char::isDigit) }?.let(::e164India)
        if (number != null) return messageFlow(goal, spokenDigits(number), number, l)
        return withContact(command.target, goal, l)
    }

    private fun messageFlow(goal: Goal.Message, name: String, number: String, l: AppLanguage): EngineReply {
        val body = goal.body ?: return ask(Kind.AskBody(name, number, goal.app), Phrases.askBody(name, l), Phrases.askBody(name, l))
        return confirmMessage(name, number, goal.app, body, l)
    }

    private fun confirmMessage(name: String, number: String, app: MessagingApp, body: String, l: AppLanguage): EngineReply =
        ask(Kind.ConfirmMessage(name, number, app, body), Phrases.confirmMessage(app.displayName, name, body, l), Phrases.sayYesOrNo(l))

    private fun messageAction(app: MessagingApp, number: String, body: String, name: String): AssistantAction = when (app) {
        MessagingApp.WHATSAPP -> AssistantAction.WhatsApp(number, body, name, business = false)
        MessagingApp.WHATSAPP_BUSINESS -> AssistantAction.WhatsApp(number, body, name, business = true)
        MessagingApp.TELEGRAM -> AssistantAction.TelegramShare(body, name)
        MessagingApp.SMS -> AssistantAction.Sms(number, body, name)
    }

    // ======================================================================== describing what happened

    override fun describe(action: AssistantAction, result: ActionResult, language: AppLanguage): EngineReply {
        val l = language
        if (action == AssistantAction.None) return EngineReply("")
        if (result is ActionResult.Failed) return EngineReply(Phrases.failed(l))
        return when (action) {
            AssistantAction.None -> EngineReply("")
            is AssistantAction.OpenApp -> when (result) {
                is ActionResult.NotInstalled -> EngineReply(Phrases.appNotInstalled(action.label, l))
                else -> EngineReply(Phrases.opening(action.label, l))
            }
            is AssistantAction.Dial -> EngineReply(Phrases.dialerOpen(action.name, l))
            is AssistantAction.CallNow -> when (result) {
                is ActionResult.NeedsPermission -> {
                    pending = Pending(Kind.ConfirmCall(action.number, action.name), clock() + PENDING_TTL_MILLIS, Phrases.sayYesOrNo(l))
                    EngineReply(Phrases.callPermission(l), prompt = ConversationPrompt.CallPermission)
                }
                else -> EngineReply(Phrases.calling(action.name, l))
            }
            is AssistantAction.Sms -> when (result) {
                is ActionResult.NotInstalled -> EngineReply(Phrases.appNotInstalled(MessagingApp.SMS.displayName, l))
                else -> EngineReply(Phrases.messageReady(MessagingApp.SMS.displayName, action.name, l))
            }
            is AssistantAction.WhatsApp -> {
                val app = if (action.business) MessagingApp.WHATSAPP_BUSINESS.displayName else MessagingApp.WHATSAPP.displayName
                when (result) {
                    is ActionResult.NotInstalled -> {
                        pending = Pending(Kind.OfferSms(action.numberE164, action.body, action.name), clock() + PENDING_TTL_MILLIS, Phrases.sayYesOrNo(l))
                        EngineReply(Phrases.appNotInstalled(app, l) + " " + Phrases.offerSms(app, l), listenAgain = true)
                    }
                    else -> EngineReply(Phrases.messageReady(app, action.name, l))
                }
            }
            is AssistantAction.TelegramShare -> when (result) {
                is ActionResult.NotInstalled -> EngineReply(Phrases.appNotInstalled(MessagingApp.TELEGRAM.displayName, l))
                else -> EngineReply(Phrases.telegramChooseChat(action.name, l))
            }
            is AssistantAction.WebSearch -> EngineReply(Phrases.searching(action.query, l))
            is AssistantAction.Flashlight -> when (result) {
                ActionResult.Unavailable -> EngineReply(Phrases.noFlashlight(l))
                else -> EngineReply(Phrases.flashlight(action.on, l))
            }
            is AssistantAction.Volume -> EngineReply(Phrases.volume(action.change, l))
            is AssistantAction.Brightness -> when (result) {
                is ActionResult.NeedsPermission -> EngineReply(Phrases.brightnessNeedsAccess(l))
                is ActionResult.Done, is ActionResult.HandedOff, is ActionResult.Value -> EngineReply(Phrases.brightness(action.change, l))
                else -> EngineReply(Phrases.failed(l))
            }
            is AssistantAction.Media -> when (result) {
                is ActionResult.Done, is ActionResult.HandedOff -> EngineReply(Phrases.media(action.key, l))
                else -> EngineReply(Phrases.failed(l))
            }
            AssistantAction.BatteryLevel -> when (result) {
                is ActionResult.Value -> EngineReply(Phrases.batteryLevel(result.text, l))
                else -> EngineReply(Phrases.failed(l))
            }
            is AssistantAction.PhoneAction -> when (result) {
                is ActionResult.Done, is ActionResult.HandedOff -> EngineReply(Phrases.phoneAction(action.action, l))
                ActionResult.Unavailable -> EngineReply(Phrases.phoneLockUnavailable(l))
                else -> EngineReply(Phrases.failed(l))
            }
            is AssistantAction.SetAlarm -> when (result) {
                is ActionResult.Done, is ActionResult.HandedOff -> EngineReply(Phrases.alarmSet(action.time, l))
                else -> EngineReply(Phrases.failed(l))
            }
            is AssistantAction.SetTimer -> when (result) {
                is ActionResult.Done, is ActionResult.HandedOff -> EngineReply(Phrases.timerSet(action.seconds, l))
                else -> EngineReply(Phrases.failed(l))
            }
            AssistantAction.OpenSettings -> EngineReply(Phrases.openingSettings(l))
            is AssistantAction.OpenSystemSettings -> EngineReply(Phrases.openingPanel(action.panel, l))
            AssistantAction.CheckUpdates -> EngineReply(Phrases.checkingUpdates(l))
            is AssistantAction.SetLanguage -> EngineReply(Phrases.languageChanged(action.language))
        }
    }

    /** "harsh patel" → "Harsh Patel" (only Latin letters change), so a spoken name reads naturally. */
    private fun title(s: String) = s.split(' ').joinToString(" ") { word -> word.replaceFirstChar { it.uppercaseChar() } }

    private companion object {
        const val PENDING_TTL_MILLIS = 30_000L
        const val MAX_NOTIFICATIONS_READ = 3
        val TODAYS_BRIEFING = setOf(com.kattappa.assistant.domain.feature.BriefingSource.Weather, com.kattappa.assistant.domain.feature.BriefingSource.Calendar)

        /** The same slightly-under-0.85 threshold the contact resolver uses. */
        const val NAME_THRESHOLD = 0.85 - 1e-9
    }
}
