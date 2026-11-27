# KATTAPPA Phase 3: Phone Actions Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** KATTAPPA understands everyday commands in English, Hindi, Gujarati and mixes of them. It opens apps, calls people, prepares messages, and controls the flashlight, volume, alarms and timers. It asks when unsure, confirms before calls and messages, and always says what actually happened.

**Architecture:**
- **Understanding (pure Kotlin, `:domain`):** a rule-based `CommandParser` (no LLM), matching across scripts (transliteration plus phonetic keys), app and contact resolvers, and a stateful `RuleAssistantEngine` that runs confirmations, clarifications and alias learning.
- **Android work (`:integration`):** an app catalogue, a contacts directory and an `ActionExecutor` that returns truthful results.
- **Storage:** aliases live in Room (`:core:data`).
- **Flow:** the Phase 2 `ConversationController` executes actions, speaks the result, and listens again automatically when the engine asks a question.

**Tech stack:** as Phase 2, plus Room 2.8.5 (KSP), Android ICU `Transliterator` (production) and ICU4J (JVM tests only).

**Spec:** `docs/superpowers/specs/2026-11-25-kattappa-design.md` §6.2–§6.6.

## Global Constraints

- **Earlier phases still apply:** all Phase 1 and Phase 2 Global Constraints.
- **Never act on a guess** (spec §6.4). Exact matches only: a user alias, the label, a known native spelling, or an equal phonetic key. Synonyms and fuzzy matches are **suggestions** that need a "yes".
- **Calls and messages:**
  - The dialler (`ACTION_DIAL`) needs no spoken confirmation; the owner presses call.
  - Direct calling (`ACTION_CALL`, setting off by default, needs `CALL_PHONE`) and every message handoff need a spoken "yes".
  - Unsaved numbers are always read back and confirmed.
- **Messages are never sent by KATTAPPA.** Replies say the app is open with the message and the owner taps send. KATTAPPA never says "sent".
- **Pending actions:** held in memory only and expire after 30 s. "Cancel", "रद्द करो", "રહેવા દો", "stop" or "no" clears them.
- **Contacts:** read through the Contacts Provider with `READ_CONTACTS` and never copied into Room. Aliases store the contact's lookup key.
- **No forbidden permissions:** no `SEND_SMS`, `READ_SMS`, `READ_CALL_LOG` or Accessibility service. `CALL_PHONE` is requested only when direct calling is switched on.
- **Wording:** every new spoken phrase exists in EN, HI and GU in `Phrases`. Hindi and Gujarati are drafted by the builder and listed in `docs/phase3-wording-review.md` for the owner.
- **Version:** `kattappa.versionName=0.3.0` at the end of the phase.

## Review Focus

1. **The same name matching several contacts or apps** (two "Harsh", two "Messages"). Ask which one; never pick the first. Tested in Tasks 5, 6 and 8.
2. **Contacts permission missing or revoked** at the moment "call Papa" is spoken. Give the contacts prompt; don't crash and don't say "not found". Tested in Tasks 6 and 8.
3. **An answer that isn't yes or no** during a confirmation ("maybe", silence, an unrelated command). Unclear → "Please say yes or no" once; a new command replaces the pending one; silence keeps it until expiry. Tested in Task 8.
4. **The target app not installed** (WhatsApp missing, no SMS app, no camera flash). Say so truthfully and offer SMS for WhatsApp. Tested in Tasks 8 and 9.
5. **Mixed-script and code-switched speech** ("Papa ko call karo", "हर्ष को WhatsApp करो", digits in Devanagari or Gujarati). Parse correctly. Tested in Tasks 2 and 3.

---

### Task 1: Cross-script matching (`:domain` + `:integration`)

**Files:**
- Create `domain/src/main/kotlin/com/kattappa/assistant/domain/text/Matching.kt`.
- Create `integration/src/main/kotlin/com/kattappa/assistant/integration/text/IcuTransliterator.kt`.
- Test:
  - `domain/src/test/.../text/MatchingTest.kt`
  - `domain/src/test/.../text/Icu4jTransliterator.kt` (test helper)

**Interfaces (produces):**
- `fun interface Transliterator { fun toLatin(text: String): String }`. The Android implementation uses `android.icu.text.Transliterator.getInstance("Devanagari-Latin; Gujarati-Latin; Latin-ASCII; Lower")`.
- `object PhoneticKey`:
  - `fun of(latin: String): String`. Lowercase, keep letters, digits and spaces, then apply in order: `wh→v`, `w→v`, `ph→f`, `sh→s`, `ch→c`, `th→t`, `dh→d`, `bh→b`, `kh→k`, `gh→g`, `ck→k`, `q→k`, `z→j`, `ee→i`, `oo→u`, `aa→a`. Collapse doubled letters. Drop a final `a` from words of 4 or more letters. Collapse spaces.
  - `fun skeleton(latin: String): String`. The key with vowels (`aeiou`) removed, except a word-initial vowel.
- `fun jaroWinkler(a: String, b: String): Double`, in the range 0..1, with standard prefix scale 0.1 and maximum prefix 4.
- `class NameMatcher(private val transliterator: Transliterator)`:
  - `fun key(text: String): String`: `PhoneticKey.of(transliterator.toLatin(TextNormalizer.normalize(text)))`
  - `fun exact(spoken: String, name: String): Boolean`: equal normalised text, or equal keys
  - `fun score(spoken: String, name: String): Double`: `jaroWinkler` of the keys

- [ ] **Step 1:** Write `MatchingTest`, using ICU4J (`testImplementation("com.ibm.icu:icu4j:<latest>")`) behind the same ID string:
  - `key("WhatsApp") == key("Whatsapp")`
  - `exact("व्हाट्सएप", "WhatsApp")` is false (needs the lexicon of Task 3), but `score("व्हाट्सएप", "WhatsApp") >= 0.85`
  - `exact("हर्ष", "Harsh")` is true
  - `exact("પપ્પા", "Pappa")` is true
  - `exact("Mummy", "Mommy")` is false and `score("Mummy", "Mommy") >= 0.85`
  - `jaroWinkler("martha", "marhta")` within 0.001 of 0.961
  - `jaroWinkler("", "") == 1.0`
  - `PhoneticKey.skeleton("youtube") == "ytb"`
- [ ] **Step 2:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement. Add `IcuTransliterator` in `:integration`.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(domain): cross-script name matching`.

### Task 2: Numbers, times and durations (`:domain`)

**Files:**
- Create `domain/src/main/kotlin/com/kattappa/assistant/domain/command/Quantities.kt`.
- Test: `QuantitiesTest.kt`.

**Interfaces (produces):**
- `fun phoneDigits(text: String): String?`: runs of digits after `TextNormalizer.normalize` (which also joins digit groups). Returns digits only when the result has 7–13 digits, keeping a leading `+`.
- `fun e164India(raw: String): String?`:
  - 10 digits starting 6–9 → `+91…`
  - `0` + 10 digits → `+91…`
  - `91` + 10 digits → `+91…`
  - `+` followed by 8–15 digits → as is
  - 7–8 digit landlines → as is
  - otherwise null
- `fun spokenDigits(e164OrDigits: String): String`: the digits separated by spaces (for TTS read-back), dropping `+91`.
- `data class ClockTime(val hour: Int, val minute: Int)` and `fun parseClockTime(text: String): ClockTime?`:
  - accepts `6`, `6:30`, `6.30` and `06 30`
  - am markers: `am`, `a.m.`, सुबह, સવારે
  - pm markers: `pm`, `p.m.`, शाम, रात, दोपहर, સાંજે, રાત્રે, બપોરે
  - pm adds 12 when the hour is under 12; 12 am becomes 0
  - no marker leaves the hour as given
- `fun parseDurationSeconds(text: String): Int?`:
  - number + seconds|second|sec|सेकंड|સેકન્ડ
  - minutes|minute|min|मिनट|મિનિટ
  - hours|hour|घंटे|घंटा|કલાક
  - sums several parts ("1 hour 30 minutes")
- `fun ordinalChoice(text: String): Int?` (1-based):
  - first|one|1|पहला|पहले|पहली|एक|પહેલો|પહેલું|પહેલી|એક → 1
  - second|two|2|दूसरा|दूसरे|दूसरी|दो|બીજો|બીજું|બીજી|બે → 2
  - third|three|3|तीसरा|तीन|ત્રીજો|ત્રીજું|ત્રણ → 3

- [ ] **Step 1:** Write the tests, one per rule, including:
  - `phoneDigits("call ९८७६५ ४३२१०") == "9876543210"`
  - `e164India("09876543210") == "+919876543210"`
  - `e164India("12345") == null`
  - `parseClockTime("set an alarm for 6 am") == ClockTime(6,0)`
  - `parseClockTime("शाम 7:30 बजे") == ClockTime(19,30)`
  - `parseClockTime("સવારે 6 વાગ્યાનું") == ClockTime(6,0)`
  - `parseClockTime("12 am") == ClockTime(0,0)`
  - `parseDurationSeconds("10 मिनट") == 600`
  - `parseDurationSeconds("1 hour 30 minutes") == 5400`
  - `parseDurationSeconds("no number") == null`
  - `spokenDigits("+919876543210") == "9 8 7 6 5 4 3 2 1 0"`
  - `ordinalChoice("दूसरा वाला") == 2`
- [ ] **Step 2:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(domain): numbers, times and durations in EN/HI/GU`.

### Task 3: Commands, lexicons and the parser (`:domain`)

**Files:**
- Create under `domain/src/main/kotlin/com/kattappa/assistant/domain/command/`:
  - `Command.kt`
  - `Lexicon.kt`
  - `CommandParser.kt`
- Test: `CommandParserTest.kt`, with the 90-phrase `PhraseTestSet` as an oracle.

**Interfaces (produces):**
- `enum class SystemPanel { Main, WiFi, Bluetooth }`
- `enum class VolumeChange { Up, Down, Mute }`
- `enum class Upcoming { Weather, Briefing, Notifications }`
- `sealed interface Command`, with these cases:
  - `OpenApp(name)`
  - `OpenKattappaSettings`
  - `OpenSystemSettings(panel)`
  - `Call(target)`
  - `CallNumber(digits)`
  - `CallAgain`
  - `Message(target: String?, body: String?, app: MessagingApp?)`
  - `Flashlight(on)`
  - `Volume(change)`
  - `SetAlarm(time: ClockTime)`
  - `SetTimer(seconds)`
  - `TimeNow`
  - `DateToday`
  - `ChangeLanguage(language)`
  - `CheckUpdates`
  - `Cancel`
  - `ComingLater(feature: Upcoming)`
  - `Question(text)`
  - `Unknown`
- `object Lexicon`. Trigger words for all three languages together, so code-switching works: verbs, particles (को/ने/ને/ko/ne), message separators (that/saying/कि/કે/ke), app names, and `knownAppSpellings: Map<String, List<String>>`. That map goes from the canonical English label (WhatsApp, YouTube, Camera, Settings, Maps, Google Maps, Gmail, Chrome, Instagram, Facebook, Telegram, Calculator, Calendar, Clock, Gallery, Photos, Play Store, Phone, Messages, Contacts, Paytm, PhonePe, Google Pay) to Devanagari and Gujarati spellings (at least 2 each where common variants exist).
- `object CommandParser`:
  - `fun parse(text: String): Command`
  - `fun parseBest(alternatives: List<String>): Pair<Command, String>`: the first alternative giving something other than `Unknown`/`Question`; otherwise the first alternative's command
- **Rule order** (first match wins, on `TextNormalizer.normalize`d text):
  1. Cancel (the whole utterance is a cancel word)
  2. CheckUpdates
  3. ChangeLanguage
  4. ComingLater (weather, मौसम, હવામાન → Weather; briefing, ब्रीफिंग, બ્રીફિંગ → Briefing; message(s) arrived/read message, मैसेज आए/पढ़ो, મેસેજ આવ્યા/વાંચો → Notifications)
  5. Flashlight
  6. Volume
  7. SetAlarm
  8. SetTimer
  9. TimeNow and DateToday
  10. CallAgain
  11. CallNumber
  12. Message (an explicit app or "sms" sets `app`; body after a separator; without a separator, the first word is the target and the rest is the body)
  13. Call
  14. OpenSystemSettings
  15. OpenKattappaSettings
  16. OpenApp
  17. Question (starts with a question word: what/why/how/who/explain/tell me/क्या/कैसे/क्यों/कौन/समझाओ/बताओ/શું/કેમ/કેવી રીતે/સમજાવો/કહો)
  18. Unknown

  Gujarati target suffixes ને/નો/ની/નું are stripped from the target ("પપ્પાને" → "પપ્પા").

- [ ] **Step 1:** Write the tests:
  - **A table test** mapping all 90 `PhraseTestSet` phrases to the expected command. For example:
    - `"open WhatsApp"` → `OpenApp("whatsapp")`
    - `"call 98765 43210"` → `CallNumber("9876543210")`
    - `"message Harsh on WhatsApp that I will be late"` → `Message("harsh","i will be late",WHATSAPP)`
    - `"what messages arrived"` → `ComingLater(Notifications)`
    - `"हर्ष को व्हाट्सएप पर मैसेज भेजो कि मैं लेट हो जाऊंगा"` → `Message("हर्ष","मैं लेट हो जाऊंगा",WHATSAPP)`
    - `"સવારે 6 વાગ્યાનું એલાર્મ મૂકો"` → `SetAlarm(ClockTime(6,0))`
    - `"રહેવા દો"` → `Cancel`
    - `"ક્વોન્ટમ કમ્પ્યુટિંગ સમજાવો"` → `Question(...)`
  - Extra cases:
    - `"Papa ko call karo"` → `Call("papa")`
    - `"हर्ष को WhatsApp करो"` → `Message("हर्ष", null, WHATSAPP)`
    - `"sms papa i am on my way"` → `Message("papa","i am on my way",SMS)`
    - `"text Harsh"` → `Message("harsh", null, null)`
    - `"open call"` → `OpenApp("call")`
    - `"open wifi settings"` → `OpenSystemSettings(WiFi)`
    - `"settings"` → `OpenKattappaSettings`
    - `parseBest(["cold papaya", "call papa"])` → `Call("papa")`
    - `"blah blah"` → `Unknown`
- [ ] **Step 2:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(domain): rule-based command parser for EN/HI/GU`.

### Task 4: Aliases and calling settings (`:core:data`)

**Files:**
- Create under `core/data/src/main/kotlin/com/kattappa/assistant/core/data/`:
  - `alias/AliasDatabase.kt`
  - `alias/AliasDao.kt`
  - `alias/RoomAliasStore.kt`
  - `alias/InMemoryAliasStore.kt`
- Modify `di/DataModule.kt`, `AssistantSettings.kt` and the two repositories (adding `directCall`).
- Test: `RoomAliasStoreTest.kt` (Robolectric in-memory Room) and the settings tests.

**Interfaces:**
- The domain-side contract (`:domain`, in `command/AliasStore.kt`):
  - `data class AppAlias(val alias: String, val packageName: String, val label: String)`
  - `data class ContactAlias(val alias: String, val lookupKey: String, val displayName: String, val phoneNumber: String?)`
  - `interface AliasStore`:
    - `suspend fun appAliases(): List<AppAlias>`
    - `suspend fun contactAliases(): List<ContactAlias>`
    - `suspend fun saveApp(a: AppAlias)`
    - `suspend fun saveContact(c: ContactAlias)`
    - `suspend fun deleteApp(alias: String)`
    - `suspend fun deleteContact(alias: String)`
    - `val changes: Flow<Unit>`
- Room entities with the primary key `alias` (stored normalised), table names `app_alias` and `contact_alias`, database `aliases.db` at version 1.
- `AssistantSettings.directCall: Boolean = false` and `SettingsRepository.setDirectCall(on: Boolean)`.

- [ ] **Step 1:** Write the tests:
  - save, list and delete for both kinds
  - saving the same alias again replaces it
  - aliases are stored normalised (`"  Papa "` → `"papa"`)
  - the `directCall` round trip
- [ ] **Step 2:** Run `./gradlew :core:data:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. Add Room (`room-runtime`, `room-ktx`, KSP `room-compiler`) to the catalogue.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(data): app and contact aliases in Room, direct-calling setting`.

### Task 5: Apps (`:integration` catalogue + `:domain` resolver)

**Files:**
- Create:
  - `domain/.../command/AppResolver.kt`
  - `integration/.../apps/LauncherAppCatalog.kt`
- Test:
  - `AppResolverTest.kt`
  - `LauncherAppCatalogTest.kt` (Robolectric)

**Interfaces:**
- `data class AppEntry(val label: String, val packageName: String, val activity: String)` and `interface AppCatalog { suspend fun apps(): List<AppEntry> }`. The Android implementation uses `LauncherApps.getActivityList(null, myUserHandle())`, cached until `onPackage*` callbacks or 5 minutes.
- `sealed interface AppResolution`:
  - `Found(app)`
  - `Choose(options: List<AppEntry>)`
  - `Suggest(spoken: String, app: AppEntry)`
  - `NotFound(spoken)`
- `class AppResolver(catalog, aliases: AliasStore, matcher: NameMatcher)` with `suspend fun resolve(spoken: String): AppResolution`. Tiers:
  1. user alias
  2. exact label (`matcher.exact`) or a `knownAppSpellings` spelling of an installed label; several exact matches → Choose
  3. a synonym (`Lexicon.appSynonyms`: call/dialer/कॉल/डायलर/કૉલ → the Phone label, sms/text → Messages, photos/pictures → Gallery) → Suggest
  4. the best `matcher.score ≥ 0.85` with a margin of 0.05 over the second-best → Suggest
  5. otherwise NotFound
- The Phone, Messages and Camera roles resolve to the actual default apps: `ROLE_DIALER`, `Telephony.Sms.getDefaultSmsPackage` and `MediaStore.ACTION_IMAGE_CAPTURE`. The catalogue exposes `suspend fun defaultApp(kind: DefaultAppKind): AppEntry?`.

- [ ] **Step 1:** Write the tests (fake catalogue):
  - `"whatsapp"` → Found
  - `"व्हाट्सएप"` → Found (through the spelling)
  - `"call"` → Suggest(Phone)
  - `"watsap"` → Suggest(WhatsApp)
  - `"messages"` with two apps labelled Messages → Choose
  - the alias `"papa ka phone"` → Found(Phone)
  - `"xyz"` → NotFound
  - `LauncherAppCatalog` lists the launchable activities Robolectric registers
- [ ] **Step 2:** Run `./gradlew :domain:test :integration:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat: app resolver with aliases, spellings, synonyms and suggestions`.

### Task 6: Contacts (`:integration` directory + `:domain` resolver)

**Files:**
- Create:
  - `domain/.../command/ContactResolver.kt`
  - `integration/.../contacts/AndroidContactDirectory.kt`
- Test:
  - `ContactResolverTest.kt`
  - `AndroidContactDirectoryTest.kt` (Robolectric `ContentProvider` fixture)

**Interfaces:**
- `data class PhoneNumber(val number: String, val label: String, val primary: Boolean)` and `data class ContactEntry(val lookupKey: String, val displayName: String, val nicknames: List<String>, val numbers: List<PhoneNumber>)`.
- `interface ContactDirectory`:
  - `fun hasPermission(): Boolean`
  - `suspend fun contacts(): List<ContactEntry>`: only contacts with at least one number; cached and refreshed by a `ContentObserver`
- `sealed interface ContactResolution`:
  - `Found(contact, number)`
  - `ChooseContact(options)`
  - `ChooseNumber(contact)`
  - `Suggest(spoken, contact)`
  - `NotFound(spoken)`
  - `NoPermission`
- `class ContactResolver(directory, aliases, matcher)` with `suspend fun resolve(spoken: String): ContactResolution`. Order:
  1. relationship alias (uses its saved number if one is set)
  2. nickname exact
  3. full name exact
  4. first name exact (unique) — several contacts → ChooseContact
  5. fuzzy ≥ 0.85 with a margin → Suggest

  Several numbers: the super-primary one if set, otherwise ChooseNumber. Numbers are normalised with `e164India` (falling back to the raw number).

- [ ] **Step 1:** Write the tests:
  - no permission → NoPermission
  - `"papa"` alias → Found(the alias number)
  - `"हर्ष"` → Found(Harsh Patel) when there is one Harsh
  - two Harsh → ChooseContact
  - a contact with mobile and work numbers → ChooseNumber, but Found when one is primary
  - `"harsj"` → Suggest
  - `"nobody"` → NotFound
  - the directory test reads name, nickname, numbers, labels and primary from the fixture
- [ ] **Step 2:** Run `./gradlew :domain:test :integration:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat: contact resolver with relationships, duplicates and numbers`.

### Task 7: What KATTAPPA says about actions (`:domain`)

**Files:**
- Modify `Phrases.kt`.
- Create `docs/phase3-wording-review.md`.
- Test: extend `PhrasesTest`.

**Interfaces (produces):** functions taking `l: AppLanguage` plus the arguments shown:
- Apps:
  - `opening(app)`
  - `appNotFound(name)`
  - `didYouMeanApp(name, suggestion)`
  - `whichOne(options: List<String>)`
  - `rememberAlias(alias, target)`
  - `remembered`
- Contacts and calls:
  - `contactNotFound(name)`
  - `didYouMeanContact(name, suggestion)`
  - `contactsPermission`
  - `whichNumber(name, labels)`
  - `dialerOpen(name)`
  - `confirmCall(name)`
  - `calling(name)`
  - `confirmNumber(spokenDigits)`
  - `noCallToRepeat`
  - `callPermission`
- Messages:
  - `askBody(name)`
  - `confirmMessage(app, name, body)`
  - `messageReady(app, name)`
  - `telegramChooseChat(name)`
  - `appNotInstalled(app)`
  - `offerSms(app)`
- Device:
  - `flashlight(on)`
  - `noFlashlight`
  - `volume(change)`
  - `alarmSet(time)`
  - `timerSet(seconds)`
  - `timeNow(time)`
  - `dateToday(date)`
- Preferences and updates:
  - `languageChanged(newLanguage)`
  - `checkingUpdates`
- Questions:
  - `questionOffline`
  - `searching(query)`
- Conversation:
  - `notUnderstood`
  - `comingLater(feature)`
  - `cancelled`
  - `sayYesOrNo`
  - `failed`
- The copy is written by the builder and listed in the review doc as a three-column table. Every function must exist in all three languages, in the right script.

- [ ] **Step 1:** Extend `PhrasesTest` to cover every new function (non-blank, right script, three different strings), plus `confirmMessage` containing the body verbatim.
- [ ] **Step 2:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement. Write the review doc.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(domain): spoken replies for phone actions in EN/HI/GU`.

### Task 8: The dialog engine (`:domain`)

**Files:**
- Create under `domain/.../`:
  - `AssistantEngine.kt` (the contract changes)
  - `engine/RuleAssistantEngine.kt`
  - `engine/Pending.kt`
- Modify `EchoAssistantEngine.kt` and `ConversationController.kt`.
- Test: `RuleAssistantEngineTest.kt`; update `ConversationControllerTest`.

**Interfaces:**
- **Engine contract** (replaces the Phase 1 version):
  - `data class Utterance(val alternatives: List<String>, val language: AppLanguage)`
  - `data class EngineReply(val text: String, val action: AssistantAction = AssistantAction.None, val listenAgain: Boolean = false, val prompt: ConversationPrompt? = null)`
  - `interface AssistantEngine`:
    - `suspend fun handle(u: Utterance): EngineReply?`
    - `fun describe(action: AssistantAction, result: ActionResult, language: AppLanguage): String`
- **`AssistantAction`** gains:
  - `OpenApp(packageName, activity, label)`
  - `Dial(number, name)`
  - `CallNow(number, name)`
  - `Sms(number, body, name)`
  - `WhatsApp(numberE164, body, name, business: Boolean)`
  - `TelegramShare(body, name)`
  - `WebSearch(query)`
  - `Flashlight(on)`
  - `Volume(change)`
  - `SetAlarm(time)`
  - `SetTimer(seconds)`
  - `OpenSystemSettings(panel)`
  - `CheckUpdates`
  - `SetLanguage(language)`
- **`ActionResult`**:
  - `Done`
  - `HandedOff`
  - `NotInstalled(appName)`
  - `NeedsPermission(permission: String)`
  - `Unavailable` (for example, no flash)
  - `Failed(reason)`
- **`ConversationPrompt`** gains `ContactsPermission` and `CallPermission`.
- **`RuleAssistantEngine(apps: AppResolver, contacts: ContactResolver, aliases: AliasStore, settings: suspend () -> AssistantSettingsView, clock: () -> Long, today: () -> LocalDateTime)`**, where `AssistantSettingsView(language, messagingApp, directCall)` is a domain view of the settings.
  - **Pending state** (one at a time, expiring after 30 s): `ConfirmApp(suggestion, spoken)`, `ChooseApp(options)`, `ConfirmContact(...)`, `ChooseContact`, `ChooseNumber`, `AskBody(target, app)`, `ConfirmMessage(...)`, `ConfirmCall(...)`, `ConfirmNumber(...)`, `OfferSearch(query)`, `RememberAlias(alias, target)`, `OfferSms(...)`.
  - **With something pending:**

    | Answer | Effect |
    |---|---|
    | yes | Do it |
    | no / cancel | `cancelled` |
    | an ordinal or a name from the options | That choice |
    | a body (AskBody) | Store it, then ConfirmMessage |
    | any other recognisable command | Drops the pending state and is handled fresh |
    | anything else | `sayYesOrNo` (once; the second time → `cancelled`) |

    Questions set `listenAgain = true`.
  - Accepting an app or contact suggestion leads to RememberAlias ("Should I remember that X means Y?").
  - Each command:

    | Command | Behaviour |
    |---|---|
    | Call | Dial when `directCall` is off; ConfirmCall when it is on |
    | CallNumber | Always ConfirmNumber first |
    | CallAgain | Uses the last dialled target, or `noCallToRepeat` |
    | Message | The app defaults to `messagingApp` |
    | Flashlight / Volume / SetAlarm / SetTimer / OpenSystemSettings / CheckUpdates | The action directly |
    | TimeNow / DateToday | Text only |
    | ChangeLanguage | Action `AssistantAction.SetLanguage(l)`; the app persists it and the reply is `languageChanged` in the new language |
    | Question | OfferSearch |
    | ComingLater | Text |
    | Unknown | `notUnderstood` |
  - `describe` maps (action, result) to the right phrase. For example: `WhatsApp + HandedOff` → `messageReady`; `NotInstalled` → `appNotInstalled` + OfferSms; `Dial + HandedOff` → `dialerOpen`.
- **`ConversationController`:**
  - Passes `Utterance(alternatives, language)`.
  - For a non-None action: `executor.execute(action)`, then `engine.describe(...)` is spoken. `OpenSettings`, `SetLanguage` and `CheckUpdates` also go to the `actions` channel for the UI or app.
  - `listenAgain`: after speaking, start listening again once.
  - A reply's `prompt` is shown.
  - Constructor: `ConversationController(stt, tts, engine, executor: ActionExecutor, prefs, micGranted, scope)`. `interface ActionExecutor { suspend fun execute(action: AssistantAction): ActionResult }` lives in `:domain`; `:core:testing` gains `FakeActionExecutor`.

- [ ] **Step 1:** Write `RuleAssistantEngineTest` with fakes (at least these):
  - `openWhatsApp_launches`
  - `openCall_suggestsPhone_yesOpens_thenOffersAlias_yesRemembers`
  - `callPapa_alias_dials_noConfirmation`
  - `callPapa_directCallOn_confirms_yesCalls`
  - `twoHarsh_asksWhich_secondPicked`
  - `callUnsavedNumber_readsBackDigits_yesDials`
  - `message_withoutBody_asksBody_thenConfirms_yesHandsOff`
  - `message_notInstalled_offersSms`
  - `contactsPermissionMissing_givesPrompt`
  - `pending_expiresAfter30s`
  - `unclearAnswer_saysYesOrNo_thenCancels`
  - `newCommand_replacesPending`
  - `question_offersSearch_yesSearches`
  - `flashlightOn_action`
  - `alarm_action`
  - `timeNow_text`
  - `callAgain_withoutHistory`
  - `hindiCommand_repliesInHindi`

  Update the controller tests: action executed → described text spoken; listenAgain re-listens once.
- [ ] **Step 2:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement. Keep `EchoAssistantEngine` (a debug stub) on the new contract.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(domain): dialog engine with confirmations, choices and alias learning`.

### Task 9: Doing it on Android (`:integration`)

**Files:**
- Create `integration/.../actions/AndroidActionExecutor.kt`.
- Test: `AndroidActionExecutorTest.kt` (Robolectric).

**Interfaces:** `class AndroidActionExecutor(context: Context, packages: PackageChecker) : ActionExecutor`. Each action and the result it reports:

| Action | What it does | Result |
|---|---|---|
| OpenApp | `getLaunchIntentForPackage`/component | `NotInstalled` if gone |
| Dial | `ACTION_DIAL tel:` | `HandedOff` |
| CallNow | `ACTION_CALL` | `NeedsPermission(CALL_PHONE)` without the permission |
| Sms | `ACTION_SENDTO smsto:` + `sms_body` | `NotInstalled("SMS")` if nothing resolves |
| WhatsApp | `ACTION_VIEW https://api.whatsapp.com/send?phone=<digits>&text=<urlencoded>`, `setPackage(com.whatsapp or w4b)` | `NotInstalled` |
| TelegramShare | `ACTION_SEND text/plain` to `org.telegram.messenger` | |
| WebSearch | `Intent.ACTION_WEB_SEARCH` with query; fallback `ACTION_VIEW https://www.google.com/search?q=` | |
| Flashlight | `CameraManager.setTorchMode` on the first camera with a flash | `Unavailable` if none |
| Volume | `AudioManager.adjustStreamVolume(STREAM_MUSIC, RAISE/LOWER/MUTE, FLAG_SHOW_UI)` | |
| SetAlarm | `AlarmClock.ACTION_SET_ALARM` with hour, minutes and SKIP_UI=false | |
| SetTimer | `AlarmClock.ACTION_SET_TIMER` with length and SKIP_UI=false | |
| OpenSystemSettings | Main/WiFi/Bluetooth `Settings.Panel` or settings actions | |
| CheckUpdates, OpenSettings, SetLanguage | `Done` (handled by the app) | |

Every `startActivity` is wrapped: `ActivityNotFoundException` → `NotInstalled`/`Failed`, never a crash. Starts use `FLAG_ACTIVITY_NEW_TASK`. Manifest additions: `<queries>` for `ACTION_DIAL`, `ACTION_SENDTO smsto`, `ACTION_VIEW https`, `ACTION_WEB_SEARCH`, `AlarmClock`; `SET_ALARM` permission; `CALL_PHONE` (requested at runtime only when direct calling is on).

- [ ] **Step 1:** Write the tests (Robolectric, checking `shadowOf(app).nextStartedActivity`):
  - the WhatsApp intent uri and package
  - WhatsApp missing → NotInstalled
  - Dial intent
  - CallNow without permission → NeedsPermission
  - the SMS intent extras
  - alarm and timer extras
  - flashlight with no camera → Unavailable
  - every action survives an `ActivityNotFoundException`
- [ ] **Step 2:** Run `./gradlew :integration:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(integration): truthful Android action executor`.

### Task 10: Home and wiring

**Files:**
- Modify:
  - `HomeViewModel`, `HomeScreen` (contacts and call-permission prompts)
  - `HomeUiState` (`promptActionLabel` for the new prompts)
  - `app/di/AppModule.kt` (bind `RuleAssistantEngine`, `AndroidActionExecutor`, `IcuTransliterator`, `LauncherAppCatalog`, `AndroidContactDirectory`, `RoomAliasStore`)
  - `KattappaApp` (handle the `SetLanguage` and `CheckUpdates` actions)
  - the app manifest (`READ_CONTACTS`)
- Test: update `HomeViewModelTest`.

**Behaviour:**
- `ContactsPermission` prompt → "Allow contacts" requests `READ_CONTACTS`, then retries the last utterance.
- `CallPermission` → "Allow calling" requests `CALL_PHONE`.
- The `SetLanguage` action persists the language through `SettingsRepository`.
- The `CheckUpdates` action runs `UpdateController.checkNow()` and the reply speaks the resulting state.

- [ ] **Step 1:** Write the tests:
  - `contactsPrompt_requestsPermission_thenRetries`
  - `setLanguageAction_persists`
  - `actionResult_isSpoken`
- [ ] **Step 2:** Run `./gradlew :feature:launcher:testDebugUnitTest :app:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat: home understands commands and acts`.

### Task 11: Settings and setup for names and calling

**Files:**
- Modify `SettingsViewModel`, `SettingsScreen` and the onboarding step, VM and screen.
- Create `feature/settings/.../NamesScreen.kt` and `NamesViewModel.kt`.
- Test: `NamesViewModelTest.kt`; extend the settings and onboarding tests.

**Behaviour:**
- **The Settings › Contacts & Calling panel:**
  - contacts access status, with a button to grant it
  - "Call directly after I confirm" (`directCall`). Switching it on requests `CALL_PHONE`; a denial leaves it off.
  - "Names & aliases ›"
- **`NamesScreen`:**
  - two lists (people: alias → name and number; apps: alias → label), each row with delete
  - "Add a person": the system contact picker (`ACTION_PICK` `Phone.CONTENT_URI`), then type the alias (for example Papa / पापा / પપ્પા), then save
- **Setup** gains a Contacts step after Voice: "Allow contacts".

- [ ] **Step 1:** Write the tests:
  - `NamesViewModel` lists, deletes and adds (fake picker result)
  - `directCall` toggles only after permission is granted
  - the onboarding contacts step is satisfied by permission
- [ ] **Step 2:** Run `./gradlew :feature:settings:testDebugUnitTest :feature:onboarding:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(settings): names and aliases, direct calling, contacts in setup`.

### Task 12: Version 0.3.0, checks and docs

- [ ] **Step 1:**
  - Version 0.3.0
  - `CHANGELOG` `## [0.3.0]`
  - README status
  - `docs/phase3-device-check.md`: commands to try in each language, duplicates, permissions, WhatsApp/SMS/Telegram handoff, flashlight/volume/alarm/timer, cancel and expiry, the alias learning flow
- [ ] **Step 2:** Run `./gradlew testDebugUnitTest :core:common:test :domain:test`, then `lintDebug`, then `assembleRelease`, as three separate invocations. Expected: all pass; lint has 0 errors.
- [ ] **Step 3:** Emulator: type "open settings", "open camera", "flashlight on", "set a timer for 1 minute", "call 9876543210" (the read-back, then "no"). Screenshots go to `docs/screenshots/phase3/`.
- [ ] **Step 4:** Commit: `build: version 0.3.0`.
