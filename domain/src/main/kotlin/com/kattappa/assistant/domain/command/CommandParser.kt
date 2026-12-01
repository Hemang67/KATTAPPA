package com.kattappa.assistant.domain.command

import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.domain.text.TextNormalizer

/**
 * Rule-based understanding of what the owner said (no AI model). Rules are tried in order and the
 * first match wins. Matching uses normalised words; message bodies and questions keep the dictated text.
 */
object CommandParser {
    private val L = Lexicon

    fun parse(raw: String): Command {
        val u = Utterance(raw)
        if (u.words.isEmpty()) return Command.Unknown
        return cancel(u)
            ?: messageWithBody(u) // first, so a body like "turn on the flashlight" can never trigger the flashlight
            ?: checkUpdates(u)
            ?: changeLanguage(u)
            ?: information(u)
            ?: flashlight(u)
            ?: volume(u)
            ?: phoneAction(u)
            ?: brightness(u)
            ?: media(u)
            ?: battery(u)
            ?: panel(u)
            ?: alarm(u)
            ?: timer(u)
            ?: clock(u)
            ?: calendar(u)
            ?: callAgain(u)
            ?: callNumber(u)
            ?: message(u)
            ?: settings(u)
            ?: call(u)
            ?: openApp(u)
            ?: question(u)
            ?: Command.Unknown
    }

    /**
     * Speech recognisers return several guesses. The first guess that is a real command wins;
     * a bare question or nothing at all falls back to the first guess.
     */
    fun parseBest(alternatives: List<String>): Pair<Command, String> {
        if (alternatives.isEmpty()) return Command.Unknown to ""
        val parsed = alternatives.map { parse(it) to it }
        return parsed.firstOrNull { (command, _) -> command !is Command.Unknown && command !is Command.Question } ?: parsed.first()
    }

    // ---- the utterance, as normalised words that remember where they came from

    private class Utterance(rawText: String) {
        val raw: String = rawText.trim()
        val rawTokens: List<String> = raw.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        val words: List<String>
        private val rawIndexOfWord: List<Int>

        init {
            val w = mutableListOf<String>()
            val index = mutableListOf<Int>()
            rawTokens.forEachIndexed { i, token ->
                TextNormalizer.normalize(token).split(' ').filter { it.isNotEmpty() }.forEach {
                    w += it
                    index += i
                }
            }
            words = w
            rawIndexOfWord = index
        }

        val normalized: String get() = TextNormalizer.normalize(raw)

        /** The dictated words after the raw word that contains normalised word [wordIndex]; null if none. */
        fun rawAfter(wordIndex: Int): String? =
            rawTokens.drop(rawIndexOfWord[wordIndex] + 1).joinToString(" ").ifBlank { null }
    }

    private fun List<String>.hasAny(set: Set<String>) = any { it in set }
    private fun List<String>.hasStem(stems: Collection<String>) = any { word -> stems.any { word.startsWith(it) } }

    // ---- the rules

    private fun cancel(u: Utterance): Command? = Command.Cancel.takeIf { u.normalized in L.cancelPhrases }

    private fun checkUpdates(u: Utterance): Command? =
        Command.CheckUpdates.takeIf { u.words.hasAny(L.updateWords) && u.words.hasAny(L.checkWords) }

    private fun changeLanguage(u: Utterance): Command? {
        if (!u.words.hasAny(L.speakVerbs)) return null
        for (word in u.words) {
            for ((language, stems) in L.languageStems) {
                if (stems.any { word.startsWith(it) }) return Command.ChangeLanguage(language)
            }
        }
        return null
    }

    private fun information(u: Utterance): Command? {
        val w = u.words
        return when {
            w.hasAny(L.weatherWords) -> Command.Weather
            // "notification brief": the notifications, not the weather and calendar briefing.
            w.hasAny(L.briefingWords) && w.hasAny(L.messageNouns) -> Command.ReadNotifications(null)
            w.hasAny(L.briefingWords) -> Command.Briefing
            w.hasAny(L.messageNouns) && w.hasAny(L.readOrArrive) && !w.hasAny(L.strictSendVerbs) && !w.hasAny(L.separators) ->
                Command.ReadNotifications(notificationSender(w))
            else -> null
        }
    }

    /** The person whose messages to read ("harsh" in "read Harsh's message"), or null for "what messages arrived". */
    private fun notificationSender(words: List<String>): String? {
        gujaratiPossessive(words)?.let { return it }
        val name = nameSpan(words, L.notificationSkip + L.readOrArrive)
        // A name is at most three words; anything longer is a sentence the rules did not understand, so read everything.
        return if (name.size in 1..3) name.joinToString(" ") else null
    }

    /** Gujarati "હર્ષનો મેસેજ" ("Harsh's message"): the person carries the suffix ના/નો/ની/નું. */
    private fun gujaratiPossessive(words: List<String>): String? =
        words.firstOrNull { w -> w.length > 2 && w !in L.notificationSkip && listOf("નો", "ની", "નું", "ના").any { w.endsWith(it) } }
            ?.dropLast(2)

    private fun flashlight(u: Utterance): Command? {
        if (!u.words.hasAny(L.torchWords)) return null
        return Command.Flashlight(on = !u.words.hasAny(L.offWords))
    }

    private fun volume(u: Utterance): Command? {
        val w = u.words
        if (!w.hasAny(L.volumeWords)) return null
        return when {
            w.hasAny(L.volumeMute) || w.hasAny(L.offWords) -> Command.Volume(VolumeChange.Mute)
            w.hasAny(L.volumeUp) -> Command.Volume(VolumeChange.Up)
            w.hasAny(L.volumeDown) -> Command.Volume(VolumeChange.Down)
            else -> null
        }
    }

    // ---- phone controls (phase 6c)

    private fun phoneAction(u: Utterance): Command? {
        val w = u.words
        return when {
            w.hasAny(L.screenshotWords) -> Command.PhoneAction(GlobalPhoneAction.Screenshot)
            w.hasAny(L.quickWords) && w.hasAny(L.settingsWords) -> Command.PhoneAction(GlobalPhoneAction.QuickSettings)
            w.hasAny(L.messageNouns) && w.hasAny(L.shadeWords) -> Command.PhoneAction(GlobalPhoneAction.Notifications)
            w.hasAny(L.messageNouns) && w.hasAny(L.openVerbs + L.showWords) && !w.hasAny(L.readOrArrive) ->
                Command.PhoneAction(GlobalPhoneAction.Notifications)
            // "lock my phone", "lock the screen", "lock it": the word lock alone as a verb, never "unlock".
            w.hasAny(L.lockWords) && (w.size <= 2 || w.hasAny(L.phoneNouns)) -> Command.PhoneAction(GlobalPhoneAction.Lock)
            else -> null
        }
    }

    private fun brightness(u: Utterance): Command? {
        val w = u.words
        if (!w.hasAny(L.brightnessWords)) return null
        return when {
            w.hasAny(L.maxWords) -> Command.Brightness(BrightnessChange.Max)
            w.hasAny(L.minWords) -> Command.Brightness(BrightnessChange.Min)
            w.hasAny(L.brightnessDown) -> Command.Brightness(BrightnessChange.Down)
            w.hasAny(L.brightnessUp) -> Command.Brightness(BrightnessChange.Up)
            else -> null
        }
    }

    /** Play, pause and skip: only on their own or with a media noun, so "open Play Store" stays an app. */
    private fun media(u: Utterance): Command? {
        val w = u.words
        val aboutMedia = w.size == 1 || w.hasAny(L.mediaNouns)
        if (!aboutMedia) return null
        return when {
            w.hasAny(L.playWords) -> Command.Media(MediaKey.PlayPause)
            w.hasAny(L.nextWords) -> Command.Media(MediaKey.Next)
            w.hasAny(L.previousWords) && w.hasAny(L.mediaNouns) -> Command.Media(MediaKey.Previous)
            else -> null
        }
    }

    private fun battery(u: Utterance): Command? =
        Command.BatteryLevel.takeIf { u.words.hasAny(L.batteryWords) && u.words.hasAny(L.batteryAsks) }

    /** "turn on hotspot", "airplane mode", "location settings": Android lets only its own screens flip these, so they are opened. */
    private fun panel(u: Utterance): Command? {
        val w = u.words
        val panel = when {
            w.hasAny(L.hotspotWords) -> SystemPanel.Hotspot
            w.hasAny(L.airplaneWords) && w.hasAny(L.modeWords + L.controlWords) -> SystemPanel.Airplane
            w.hasAny(L.nfcWords) -> SystemPanel.Nfc
            w.hasAny(L.locationWords) && w.hasAny(L.controlWords) -> SystemPanel.Location
            w.hasAny(L.wifiWords) || "wi fi" in w.joinToString(" ") -> SystemPanel.WiFi
            w.hasAny(L.bluetoothWords) -> SystemPanel.Bluetooth
            else -> return null
        }
        return if (w.hasAny(L.controlWords)) Command.OpenSystemSettings(panel) else null
    }

    private fun alarm(u: Utterance): Command? {
        if (!u.words.hasAny(L.alarmWords)) return null
        return parseClockTime(u.raw)?.let { Command.SetAlarm(it) }
    }

    private fun timer(u: Utterance): Command? {
        if (!u.words.hasAny(L.timerWords)) return null
        return parseDurationSeconds(u.raw)?.let { Command.SetTimer(it) }
    }

    private fun clock(u: Utterance): Command? {
        val w = u.words
        val asksTime = ("time" in w && w.hasAny(L.whatWords)) ||
            ("कितने" in w && "बजे" in w) ||
            ("समय" in w && ("क्या" in w || "बताओ" in w)) ||
            ("કેટલા" in w && "વાગ્યા" in w) ||
            ("સમય" in w && "શું" in w)
        if (asksTime) return Command.TimeNow
        if (w.hasAny(L.dateWords) || ("day" in w && w.hasAny(L.whatWords))) return Command.DateToday
        return null
    }

    /** "what's on my calendar": only when no more specific rule (alarm, message, open) claimed it first. */
    private fun calendar(u: Utterance): Command? {
        val w = u.words
        if (!w.hasAny(L.calendarWords) || w.hasAny(L.calendarWriteVerbs) || w.hasAny(L.openVerbs)) return null
        return Command.CalendarToday
    }

    private fun callAgain(u: Utterance): Command? {
        val w = u.words
        return Command.CallAgain.takeIf { "redial" in w || (w.hasAny(L.callWords) && w.hasAny(L.againWords)) }
    }

    private fun callNumber(u: Utterance): Command? {
        if (!u.words.hasAny(L.callWords)) return null
        return phoneDigits(u.normalized)?.let { Command.CallNumber(it) }
    }

    // ---- messages

    private fun appOf(words: List<String>): MessagingApp? {
        for (word in words) {
            when (word) {
                in L.whatsappWords -> return if (words.hasAny(L.businessWords)) MessagingApp.WHATSAPP_BUSINESS else MessagingApp.WHATSAPP
                in L.telegramWords -> return MessagingApp.TELEGRAM
                in L.smsWords -> return MessagingApp.SMS
            }
        }
        return null
    }

    /** The span from the first to the last word that isn't command filler ("harsh patel" in "message harsh patel on whatsapp"). */
    private fun nameSpan(words: List<String>, skip: Set<String>): List<String> {
        val first = words.indexOfFirst { it !in skip }
        if (first < 0) return emptyList()
        return words.subList(first, words.indexOfLast { it !in skip } + 1)
    }

    /** Gujarati attaches "ને" ("to") to the person: "પપ્પાને" → "પપ્પા". */
    private fun gujaratiTarget(words: List<String>, skip: Set<String>): String? =
        words.firstOrNull { it.length > 2 && it.endsWith("ને") && it !in skip }?.dropLast(2)

    /** A message that says what to send ("… that/કે/कि …"): recognised before anything else. */
    private fun messageWithBody(u: Utterance): Command? {
        val sep = u.words.indexOfFirst { it in L.separators }
        if (sep <= 0) return null
        val head = u.words.subList(0, sep)
        if (!head.hasAny(L.messageVerbs) && !head.hasAny(L.messagingAppWords)) return null
        val target = targetBeforeSeparator(head) ?: return null
        return Command.Message(target, u.rawAfter(sep), appOf(head))
    }

    private fun targetBeforeSeparator(head: List<String>): String? {
        val particle = head.indexOfFirst { it in L.particles }
        if (particle > 0) return nameSpan(head.subList(0, particle), L.messageSkip).joinToString(" ").ifEmpty { null }
        gujaratiTarget(head, L.messageSkip)?.let { return it }
        return nameSpan(head, L.messageSkip).joinToString(" ").ifEmpty { null }
    }

    /** A message without a separator: "text Harsh", "WhatsApp Harsh", "sms papa i am on my way", "मम्मी को व्हाट्सएप करो". */
    private fun message(u: Utterance): Command? {
        val w = u.words
        val hasApp = w.hasAny(L.messagingAppWords)
        val isMessage = w.hasAny(L.messageVerbs) ||
            (hasApp && !w.hasAny(L.openVerbs) && (w.hasAny(L.doVerbs) || w.first() in L.messagingAppWords))
        if (!isMessage) return null
        val app = appOf(w)

        val particle = w.indexOfFirst { it in L.particles }
        if (particle > 0) {
            val target = nameSpan(w.subList(0, particle), L.messageSkip).joinToString(" ")
            return if (target.isEmpty()) null else Command.Message(target, null, app)
        }
        gujaratiTarget(w, L.messageSkip)?.let { return Command.Message(it, null, app) }

        // English style: the first word after the command words is the person, the rest is the message.
        val start = w.indexOfFirst { it !in L.messageSkip }
        if (start < 0) return null
        return Command.Message(w[start], u.rawAfter(start), app)
    }

    // ---- settings, calls, apps, questions

    private fun settings(u: Utterance): Command? {
        val w = u.words
        if (!w.hasAny(L.settingsWords)) return null
        if (!w.hasAny(L.openVerbs) && w.size > 3) return null
        val joined = w.joinToString(" ")
        return when {
            w.hasAny(L.wifiWords) || "wi fi" in joined -> Command.OpenSystemSettings(SystemPanel.WiFi)
            w.hasAny(L.bluetoothWords) -> Command.OpenSystemSettings(SystemPanel.Bluetooth)
            w.hasStem(L.systemStems) -> Command.OpenSystemSettings(SystemPanel.Main)
            else -> Command.OpenKattappaSettings
        }
    }

    private fun call(u: Utterance): Command? {
        val w = u.words
        if (!w.hasAny(L.callWords)) return null
        // "open Call of Duty": an open verb before the call word means the call word is part of an app's name.
        val firstCallWord = w.indexOfFirst { it in L.callWords }
        if (w.take(firstCallWord).any { it in L.openVerbs }) return null
        val particle = w.indexOfFirst { it in L.particles }
        if (particle > 0) {
            val target = nameSpan(w.subList(0, particle), L.callSkip).joinToString(" ")
            return if (target.isEmpty()) null else Command.Call(target)
        }
        gujaratiTarget(w, L.callSkip)?.let { return Command.Call(it) }
        val target = nameSpan(w, L.callSkip).joinToString(" ")
        return if (target.isEmpty()) null else Command.Call(target)
    }

    private fun openApp(u: Utterance): Command? {
        if (!u.words.hasAny(L.openVerbs)) return null
        val name = nameSpan(u.words, L.openSkip).joinToString(" ")
        return if (name.isEmpty()) null else Command.OpenApp(name)
    }

    private fun question(u: Utterance): Command? {
        val w = u.words
        val isQuestion = w.first() in L.questionStarters || w.hasAny(L.questionVerbs) || u.raw.endsWith("?")
        return if (isQuestion) Command.Question(u.raw) else null
    }
}
