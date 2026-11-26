# KATTAPPA Phase 2: Voice Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** tap the core, speak English, Hindi or Gujarati, see the live transcript, and hear KATTAPPA reply in a voice the owner picked by ear. All of it on-device where the phone allows, and online only with per-language consent.

**Architecture:**
- **`:domain`** gains the speech contracts, the routing policy (on-device / download / ask consent), localized phrases and a pure-Kotlin `ConversationController` state machine that drives one turn: listen → understand → speak.
- **A new `:voice` module** implements those contracts with Android's `SpeechRecognizer` and `TextToSpeech`.
- **Feature screens** render controller state.
- **No command understanding yet:** the Phase 1 echo engine stays, now localized, and Phase 3 replaces it.

**Tech stack:** as Phase 1, plus Android `android.speech` and `android.speech.tts`. No new third-party libraries.

**Spec:** `docs/superpowers/specs/2026-11-25-kattappa-design.md`, sections §6.1–§6.3 and §6.9. The roadmap is `docs/superpowers/plans/2026-11-26-kattappa-roadmap.md`.

## Global Constraints

- **Phase 1 still applies:** all its Global Constraints (`docs/superpowers/plans/2026-11-26-kattappa-phase1-foundation.md`).
- **Recognition order:** use the on-device recognizer first. The default (possibly online) recognizer is used **only** for a language in `AssistantSettings.onlineSpeechConsent`. Consent defaults to none and is asked the first time it is needed.
- **No audio is stored**, ever. Release builds never log transcripts.
- **Voices:**
  - Prefer offline voices.
  - Labels have the form `Voice N · <Language> · offline` or `… · online` (N starting at 1, ordered offline first, then by engine name). Never use a character's name.
  - Pitch ("depth") ranges 0.80–1.00, default 0.90. Speech rate is 0.95.
- **Reply language:** the language the recogniser detected for the turn (Android 14+ when supported), else the selected language.
- **Text:** UI chrome stays English. Spoken replies and subtitles are EN/HI/GU from `Phrases`. The Hindi and Gujarati wording is drafted by the builder and **marked for the owner's review** (the checkpoint is in Phase 3).
- **No fake states:**
  - Speech availability shows what Android reports; on Android 12 (no support API) it is "Checked when you speak".
  - A voice list that's empty says so and offers "Install voice data".
- **Package visibility:** `<queries>` for `android.speech.RecognitionService` and `android.intent.action.TTS_SERVICE`.
- **Version:** `kattappa.versionName=0.2.0` at the end of the phase.

## Review Focus

1. **Tapping the core while listening or speaking.** Listening → stop and return to Idle. Speaking → stop speaking and start listening. Never two recognisers at once, never overlapping speech. Tested in Task 4.
2. **No recognition service at all** (no Google app or speech services). Show "Speech recognition isn't available on this phone", and typing still works. Tested in Tasks 4 and 5.
3. **Microphone permission revoked while the app is open.** The next tap asks for permission. It doesn't crash and doesn't listen silently to nothing. Tested in Tasks 4 and 7.
4. **Leaving Home mid-turn** (Home pressed, screen off, another app opened). Listening and speaking stop and the microphone is released. Tested in Tasks 4 and 7.
5. **Silence or an unrecognisable utterance.** KATTAPPA says "I didn't hear anything" or "I didn't catch that" once, then returns to Idle with no retry loop. Tested in Task 4.

---

### Task 1: Speech contracts, routing policy and text normalisation (`:domain`)

**Files:**
- Create under `domain/src/main/kotlin/com/kattappa/assistant/domain/`:
  - `speech/SpeechContracts.kt`
  - `speech/SpeechRoute.kt`
  - `text/TextNormalizer.kt`
- Test:
  - `domain/src/test/kotlin/com/kattappa/assistant/domain/speech/SpeechRouteTest.kt`
  - `domain/src/test/kotlin/com/kattappa/assistant/domain/text/TextNormalizerTest.kt`

**Interfaces (produces):**
- `enum class SpeechAvailability { InstalledOffline, DownloadableOffline, Downloading, OnlineOnly, NotSupported, Unknown }`
- `sealed interface SttEvent`, with the cases:
  - `data object Ready`
  - `data class Level(val level: Float)`
  - `data class Partial(val text: String)`
  - `data class Final(val alternatives: List<String>, val detectedLanguage: AppLanguage?)`
  - `data class Error(val error: SttError)`
- `enum class SttError { NoSpeech, NoMatch, MicPermission, LanguageUnavailable, LanguageNotSupported, Network, Busy, ServiceMissing, Other }`
- `interface SpeechToTextEngine`:
  - `fun isAvailable(): Boolean`
  - `fun hasOnDeviceRecognizer(): Boolean`
  - `suspend fun availability(language: AppLanguage): SpeechAvailability`
  - `fun requestOfflineDownload(language: AppLanguage)`
  - `fun listen(language: AppLanguage, online: Boolean): Flow<SttEvent>`: cold; collecting starts listening, cancelling stops it and releases the microphone
- `data class VoiceOption(val id: String, val label: String, val language: AppLanguage, val offline: Boolean)`
- `sealed interface SpeakResult { data object Done; data object Interrupted; data object NoVoice; data class Failed(val reason: String) }`
- `interface TextToSpeechEngine`:
  - `suspend fun voices(language: AppLanguage): List<VoiceOption>`
  - `suspend fun speak(text: String, language: AppLanguage, voiceId: String?, pitch: Float): SpeakResult`
  - `fun stop()`
- `sealed interface SpeechRoute`:
  - `data object OnDevice`
  - `data object Online`
  - `data class NeedsDownload(val language: AppLanguage)`
  - `data class NeedsOnlineConsent(val language: AppLanguage)`
  - `data object Unavailable`
- `fun speechRoute(language: AppLanguage, availability: SpeechAvailability, onDeviceRecognizer: Boolean, onlineConsent: Boolean): SpeechRoute`
- `fun levelFromRms(rmsDb: Float): Float` = `((rmsDb + 2f) / 12f).coerceIn(0f, 1f)`
- `object TextNormalizer`:
  - `fun normalize(s: String): String`: NFC; lowercase; Devanagari/Gujarati digits → ASCII; remove nukta (U+093C, U+0ABC); chandrabindu U+0901 → anusvara U+0902 and U+0A81 → U+0A82; strip punctuation (`.,!?;:'"’“”।`); join digit groups split by spaces ("98765 43210" → "9876543210"); collapse whitespace; trim
  - `fun similarity(a: String, b: String): Double`: 1 − Levenshtein(normalize a, normalize b) / max(length, 1)

- [ ] **Step 1:** Write `SpeechRouteTest`, one test per row:

  | onDeviceRecognizer | availability | consent | → route |
  |---|---|---|---|
  | true | InstalledOffline | false | OnDevice |
  | true | Unknown | false | OnDevice (Android 12: try; errors decide) |
  | true | DownloadableOffline | true | NeedsDownload(lang) |
  | true | Downloading | false | NeedsDownload(lang) |
  | true | Downloading | true | Online |
  | true | OnlineOnly | false | NeedsOnlineConsent(lang) |
  | true | OnlineOnly | true | Online |
  | true | NotSupported | true | Unavailable |
  | false | (any) | false | NeedsOnlineConsent(lang) |
  | false | (any) | true | Online |

  Also: `levelFromRms(-2f) == 0f`, `levelFromRms(10f) == 1f`, `levelFromRms(4f) == 0.5f`, `levelFromRms(-50f) == 0f`.
- [ ] **Step 2:** Write `TextNormalizerTest`:
  - `normalize("Call 98765 43210!") == "call 9876543210"`
  - `normalize("९८७६५") == "98765"`
  - `normalize("૧૦ મિનિટ") == "10 મિનિટ"`
  - `normalize("हूँ") == normalize("हूं")`
  - `normalize("ज़") == normalize("ज")`
  - `normalize("  Open   WhatsApp. ") == "open whatsapp"`
  - `similarity("open whatsapp", "Open WhatsApp") == 1.0`
  - `similarity("abc", "abd")` within 0.001 of 0.667
  - `similarity("", "") == 1.0`
- [ ] **Step 3:** Run `./gradlew :domain:test`. Expected: FAIL (unresolved).
- [ ] **Step 4:** Implement.
- [ ] **Step 5:** Run `./gradlew :domain:test`. Expected: PASS.
- [ ] **Step 6:** Commit: `feat(domain): speech contracts, routing policy, text normaliser`.

### Task 2: Localised phrases and the localised echo engine (`:domain`)

**Files:**
- Create `domain/src/main/kotlin/com/kattappa/assistant/domain/Phrases.kt`.
- Modify `EchoAssistantEngine.kt`.
- Test: `PhrasesTest.kt`; update `EchoAssistantEngineTest.kt`.

**Interfaces (produces):** `object Phrases`, every function taking `l: AppLanguage` and returning a String:
- `heard(text: String, l)`
- `didNotHear(l)`
- `didNotCatch(l)`
- `micNeeded(l)`
- `downloadNeeded(l)`
- `onlineConsentNeeded(l)`
- `network(l)`
- `busy(l)`
- `recognizerMissing(l)`
- `unavailable(l)`
- `voiceMissing(l)`
- `sample(l)` (the voice preview sentence)
- `openingSettings(l)`

The exact copy (Hindi and Gujarati drafted by the builder, for the owner's review):

| fn | English | हिंदी | ગુજરાતી |
|---|---|---|---|
| heard | `I heard: "{t}". Understanding commands arrives in phase 3.` | `मैंने सुना: "{t}"। कमांड समझना फ़ेज़ 3 में आएगा।` | `મેં સાંભળ્યું: "{t}". કમાન્ડ સમજવાનું ફેઝ 3 માં આવશે.` |
| didNotHear | `I didn't hear anything.` | `मुझे कुछ सुनाई नहीं दिया।` | `મને કંઈ સંભળાયું નહીં.` |
| didNotCatch | `I didn't catch that. Please try again.` | `मैं समझ नहीं पाया। फिर से कहिए।` | `હું સમજી ન શક્યો. ફરી કહો.` |
| micNeeded | `I need microphone permission to listen.` | `सुनने के लिए मुझे माइक्रोफ़ोन की अनुमति चाहिए।` | `સાંભળવા માટે મને માઇક્રોફોનની પરવાનગી જોઈએ.` |
| downloadNeeded | `This language isn't downloaded for offline use yet.` | `यह भाषा अभी ऑफ़लाइन उपयोग के लिए डाउनलोड नहीं हुई है।` | `આ ભાષા હજી ઑફલાઇન ઉપયોગ માટે ડાઉનલોડ થઈ નથી.` |
| onlineConsentNeeded | `This language needs Google's online recognition. Allow it?` | `इस भाषा के लिए Google की ऑनलाइन पहचान चाहिए। अनुमति दें?` | `આ ભાષા માટે Google ની ઑનલાઇન ઓળખ જોઈએ. મંજૂરી આપશો?` |
| network | `I couldn't reach the speech service. Check your connection.` | `स्पीच सेवा से जुड़ नहीं पाया। इंटरनेट जाँचिए।` | `સ્પીચ સેવા સાથે જોડાઈ ન શક્યો. ઇન્ટરનેટ તપાસો.` |
| busy | `Speech recognition is busy. Try again in a moment.` | `स्पीच पहचान अभी व्यस्त है। थोड़ी देर में फिर कोशिश करें।` | `સ્પીચ ઓળખ હમણાં વ્યસ્ત છે. થોડી વારમાં ફરી પ્રયાસ કરો.` |
| recognizerMissing | `Speech recognition isn't available on this phone. You can still type.` | `इस फ़ोन पर स्पीच पहचान उपलब्ध नहीं है। आप टाइप कर सकते हैं।` | `આ ફોન પર સ્પીચ ઓળખ ઉપલબ્ધ નથી. તમે ટાઇપ કરી શકો છો.` |
| unavailable | `I can't recognise this language on this phone.` | `मैं इस फ़ोन पर यह भाषा नहीं पहचान सकता।` | `હું આ ફોન પર આ ભાષા ઓળખી શકતો નથી.` |
| voiceMissing | `No voice is installed for this language.` | `इस भाषा के लिए कोई आवाज़ इंस्टॉल नहीं है।` | `આ ભાષા માટે કોઈ અવાજ ઇન્સ્ટોલ નથી.` |
| sample | `Hello, I am KATTAPPA. How can I help you?` | `नमस्ते, मैं कटप्पा हूँ। मैं आपकी क्या मदद कर सकता हूँ?` | `નમસ્તે, હું કટપ્પા છું. હું તમારી શું મદદ કરી શકું?` |
| openingSettings | `Opening settings.` | `सेटिंग्स खोल रहा हूँ।` | `સેટિંગ્સ ખોલું છું.` |

- [ ] **Step 1:** Write `PhrasesTest`:
  - each function returns a non-blank string for every language
  - `heard("x", ENGLISH)` equals the English row with `{t}` = x
  - Hindi output contains Devanagari and Gujarati output contains Gujarati script (Unicode block check)
- [ ] **Step 2:** Update `EchoAssistantEngineTest`:
  - the English expectations are unchanged
  - `handle("call papa", HINDI)!!.text == Phrases.heard("call papa", HINDI)`
  - `handle("settings", GUJARATI) == AssistantReply(Phrases.openingSettings(GUJARATI), OpenSettings)`
- [ ] **Step 3:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 4:** Implement. Echo truncation (120 characters + `…`) still applies inside `{t}`.
- [ ] **Step 5:** Run the same command. Expected: PASS.
- [ ] **Step 6:** Commit: `feat(domain): spoken phrases in English, Hindi and Gujarati`.

### Task 3: Voice settings (`:core:data`)

**Files:**
- Modify `AssistantSettings.kt`, `SettingsRepository.kt` and `DataStoreSettingsRepository.kt`.
- Create `InMemorySettingsRepository.kt`, which replaces the four per-module test fakes. Update the launcher, settings and onboarding tests to use it.
- Test: extend `DataStoreSettingsRepositoryTest`.

**Interfaces (produces):**
- `AssistantSettings` gains:
  - `val voiceIds: Map<AppLanguage, String> = emptyMap()`
  - `val voiceDepth: Float = 0.9f`
  - `val onlineSpeechConsent: Set<AppLanguage> = emptySet()`
- `SettingsRepository` gains:
  - `suspend fun setVoice(language: AppLanguage, voiceId: String?)` (null clears the choice)
  - `suspend fun setVoiceDepth(depth: Float)` (clamped to 0.80–1.00)
  - `suspend fun setOnlineSpeechConsent(language: AppLanguage, allowed: Boolean)`
- `class InMemorySettingsRepository(initial: AssistantSettings = AssistantSettings()) : SettingsRepository`, which also exposes `val current: AssistantSettings`.
- **Storage keys:**
  - `voice_<tag>` (string), for example `voice_hi-IN`
  - `voice_depth` (float)
  - `online_speech` (string set of tags)

- [ ] **Step 1:** Write the tests:
  - `voices_roundTripPerLanguage`
  - `setVoice_null_clears`
  - `depth_isClamped` (0.5 → 0.8, 1.4 → 1.0)
  - `onlineConsent_addAndRemove`
  - `unknownConsentTag_isIgnored` (raw set `{"xx","gu-IN"}` → `{GUJARATI}`)
- [ ] **Step 2:** Run `./gradlew :core:data:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. Then switch the feature tests to `InMemorySettingsRepository` and delete their private fakes.
- [ ] **Step 4:** Run `./gradlew :core:data:testDebugUnitTest :feature:launcher:testDebugUnitTest :feature:settings:testDebugUnitTest :feature:onboarding:testDebugUnitTest`. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(data): voice, depth and online-speech consent settings`.

### Task 4: `ConversationController` (`:domain`)

**Files:**
- Create `domain/src/main/kotlin/com/kattappa/assistant/domain/conversation/ConversationController.kt`.
- Create `core/testing` (Kotlin JVM module, `api(project(":domain"))`) with `FakeSpeechToTextEngine.kt` and `FakeTextToSpeechEngine.kt`. Tasks 4 and 7–10 use these through `testImplementation(project(":core:testing"))`.
  - `FakeSpeechToTextEngine(var available = true, var onDevice = true, var availabilityOf: (AppLanguage) -> SpeechAvailability = { InstalledOffline })`. It records `listenCalls: List<Pair<AppLanguage, Boolean>>`, `activeCollectors: Int` and `downloads: List<AppLanguage>`. `script: MutableList<List<SttEvent>>` holds the events for each `listen` call; a call with no script hangs until cancelled.
  - `FakeTextToSpeechEngine(var voices: Map<AppLanguage, List<VoiceOption>> = emptyMap(), var result: SpeakResult = Done, var hang = false)`. It records `spoken: List<Spoken(text, language, voiceId, pitch)>` and `stopCalls`. When `hang` is set, `speak` suspends until `stop()` and then returns Interrupted.
- Test: `domain/src/test/kotlin/com/kattappa/assistant/domain/conversation/ConversationControllerTest.kt` (fakes from `:core:testing`; the real `EchoAssistantEngine`; `TestScope`).

**Interfaces:**
- Consumes everything from Tasks 1 and 2, plus `AssistantEngine`.
- Produces:
  - `enum class ConversationPhase { Idle, Listening, Understanding, Speaking }`
  - `sealed interface ConversationPrompt`:
    - `data object MicPermission`
    - `data class Download(val language: AppLanguage)`
    - `data class OnlineConsent(val language: AppLanguage)`
    - `data object RecognizerMissing`
    - `data class VoiceMissing(val language: AppLanguage)`
  - `data class ConversationState(val phase: ConversationPhase = ConversationPhase.Idle, val level: Float = 0f, val userLine: String? = null, val replyLine: String? = null, val prompt: ConversationPrompt? = null)`
  - `data class VoicePrefs(val language: AppLanguage, val voiceId: String?, val pitch: Float, val onlineConsent: Set<AppLanguage>)`
  - `class ConversationController(stt: SpeechToTextEngine, tts: TextToSpeechEngine, engine: AssistantEngine, prefs: suspend () -> VoicePrefs, micGranted: () -> Boolean, scope: CoroutineScope)`:
    - `val state: StateFlow<ConversationState>`
    - `val actions: Flow<AssistantAction>`
    - `fun onCoreTap()`
    - `fun onTyped(text: String)`
    - `fun cancel()`
    - `fun dismissPrompt()`

**Behaviour:** a single `turn: Job`, so starting a new turn cancels the old one.

- **`onCoreTap()`:**

  | Phase | Action |
  |---|---|
  | Idle | `startListening()` |
  | Listening | cancel → Idle (level 0) |
  | Understanding | ignored |
  | Speaking | `tts.stop()`, then `startListening()` |

- **`startListening()`**, in order:
  1. No microphone permission → `prompt = MicPermission`, reply `micNeeded` (shown, not spoken).
  2. No recogniser → `RecognizerMissing` with `recognizerMissing` (shown).
  3. Otherwise compute `speechRoute`. NeedsDownload → prompt `Download(lang)` with `downloadNeeded`; NeedsOnlineConsent → `OnlineConsent(lang)` with `onlineConsentNeeded`; Unavailable → `unavailable` (all shown, not spoken).
  4. Otherwise go to Listening and collect `listen(lang, online = route == Online)`:

     | Event | Effect |
     |---|---|
     | Level | update `level` |
     | Partial | update `userLine` |
     | Final | `userLine` = first alternative; go to Understanding, then respond |
     | Error | see the table below |

     | Error | Result |
     |---|---|
     | NoSpeech | speak `didNotHear` |
     | NoMatch, Other | speak `didNotCatch` |
     | MicPermission | MicPermission prompt |
     | LanguageUnavailable | Download prompt |
     | LanguageNotSupported | OnlineConsent prompt |
     | Network | speak `network` |
     | Busy | speak `busy` |
     | ServiceMissing | RecognizerMissing prompt |

     Then Idle. Never retry automatically.
- **Responding:**
  - reply language = `detectedLanguage ?: prefs.language`
  - `engine.handle(text, replyLang)` → `replyLine`; emit `reply.action` on `actions` when it isn't None
  - go to Speaking and call `tts.speak(reply.text, replyLang, prefs.voiceIds-for-lang, prefs.pitch)`
  - `NoVoice` → prompt `VoiceMissing(lang)` (the text stays on screen)
  - then Idle
- **`onTyped(text)`:** cancel the current turn. Blank → ignore. Otherwise `userLine = capped(text)` and respond with `prefs.language`.
- **`cancel()`:** cancel the turn, `tts.stop()`, then Idle with level 0. The lines and prompt are kept.

- [ ] **Step 1:** Write the tests, with exact expectations:
  - `tapFromIdle_listens_thenFinalIsSpokenInSelectedLanguage`: the fake STT emits Ready, Partial("call"), Final(["call papa"], null). Expect the spoken text to equal `Phrases.heard("call papa", ENGLISH)` and the final phase to be Idle.
  - `detectedLanguage_overridesSelected`: Final(["पापा को कॉल करो"], HINDI) while the selected language is English → spoken in HINDI.
  - `tapWhileListening_stopsAndReturnsIdle`: the fake STT flow never completes. After the second tap, phase is Idle and the fake STT's active collectors == 0.
  - `tapWhileSpeaking_stopsSpeech_andListensAgain`: the fake TTS suspends until stopped. Expect `tts.stopCalls == 1`, listening count 2 and phase Listening.
  - `noMic_promptsPermission_doesNotListen`
  - `noRecognizer_promptsRecognizerMissing`
  - `onlineOnlyWithoutConsent_promptsConsent_doesNotListen`
  - `onlineOnlyWithConsent_listensOnline`: the fake records `online == true`.
  - `noSpeech_saysDidNotHearOnce_noRetry`: one listen call, spoken `didNotHear`, then Idle.
  - `languageNotSupportedError_promptsConsent`
  - `settingsTyped_emitsOpenSettingsAction`
  - `typedWhileListening_cancelsListening`
  - `noVoice_showsVoiceMissingPrompt_keepsReply`
  - `levelEvents_updateLevel_resetOnIdle`
  - `cancel_stopsEverything_releasesMic`
- [ ] **Step 2:** Run `./gradlew :domain:test`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(domain): conversation controller for one spoken turn`.

### Task 5: `:voice`, speech recognition on Android

**Files:**
- Create `voice/build.gradle.kts` (Android library; Hilt).
- Create `voice/src/main/AndroidManifest.xml`: `<queries>` for the `android.speech.RecognitionService` intent and the `android.intent.action.TTS_SERVICE` intent.
- Create under `voice/src/main/kotlin/com/kattappa/assistant/voice/`:
  - `stt/AndroidSpeechEngine.kt`
  - `stt/RecognizerErrors.kt`
  - `stt/RecognitionSupportMapper.kt`
  - `di/VoiceModule.kt`
- Test:
  - `voice/src/test/kotlin/.../stt/RecognizerErrorsTest.kt`
  - `voice/src/test/kotlin/.../stt/RecognitionSupportMapperTest.kt`
  - `voice/src/test/kotlin/.../stt/AndroidSpeechEngineTest.kt` (Robolectric)

**Interfaces:**
- Consumes the Task 1 contracts.
- Produces:
  - `fun sttErrorOf(code: Int): SttError`, mapping `SpeechRecognizer` error codes:

    | Codes | SttError |
    |---|---|
    | `ERROR_SPEECH_TIMEOUT` | NoSpeech |
    | `ERROR_NO_MATCH` | NoMatch |
    | `ERROR_INSUFFICIENT_PERMISSIONS` | MicPermission |
    | `ERROR_LANGUAGE_UNAVAILABLE` | LanguageUnavailable |
    | `ERROR_LANGUAGE_NOT_SUPPORTED` | LanguageNotSupported |
    | `ERROR_NETWORK`, `ERROR_NETWORK_TIMEOUT`, `ERROR_SERVER`, `ERROR_SERVER_DISCONNECTED` | Network |
    | `ERROR_RECOGNIZER_BUSY`, `ERROR_TOO_MANY_REQUESTS` | Busy |
    | anything else | Other |
  - `fun availabilityOf(tag: String, installed: List<String>, supported: List<String>, pending: List<String>, online: List<String>): SpeechAvailability`:
    - compare on the language part, case-insensitive
    - order of checks: installed → InstalledOffline; pending → Downloading; supported → DownloadableOffline; online → OnlineOnly; else NotSupported
  - `fun languageOfTag(tag: String?): AppLanguage?`: null for languages other than en/hi/gu
  - `class AndroidSpeechEngine(context: Context) : SpeechToTextEngine`:
    - `isAvailable` = `SpeechRecognizer.isRecognitionAvailable`
    - `hasOnDeviceRecognizer` = `SpeechRecognizer.isOnDeviceRecognitionAvailable`
    - `availability`: on API 33+, `checkRecognitionSupport` (on the main thread, through a suspend wrapper) → `availabilityOf`; otherwise Unknown
    - `requestOfflineDownload`: `triggerModelDownload` on API 33+
    - `listen`: a `callbackFlow` on `Dispatchers.Main`.
      - The recogniser is `createOnDeviceSpeechRecognizer` when `!online`, otherwise `createSpeechRecognizer`.
      - Intent extras: `EXTRA_LANGUAGE_MODEL=FREE_FORM`, `EXTRA_LANGUAGE=tag`, `EXTRA_PARTIAL_RESULTS=true`, `EXTRA_MAX_RESULTS=5`, and `EXTRA_PREFER_OFFLINE=!online`.
      - On API 34+, also `EXTRA_ENABLE_LANGUAGE_DETECTION=true` with `EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES` = the three tags.
      - Listener mapping: `onRmsChanged` → Level(`levelFromRms`); `onPartialResults` → Partial; `onResults` → Final(`RESULTS_RECOGNITION`, the detected language from `onLanguageDetection` if any); `onError` → Error(`sttErrorOf`).
      - After Final or Error the flow closes. `awaitClose` calls `cancel()` then `destroy()`.

- [ ] **Step 1:** Write `RecognizerErrorsTest` covering every mapped code plus an unknown code (99 → Other), and `RecognitionSupportMapperTest` covering each availability branch plus the case-insensitive `"HI-in"`.
- [ ] **Step 2:** Write `AndroidSpeechEngineTest` (Robolectric, sdk 35):
  - with no recognition service, `isAvailable()` is false
  - `listen` on API 35 starts a recogniser whose intent has the extras above, verified through `ShadowSpeechRecognizer.getLastRecognizerIntent()`
  - when the shadow triggers `onResults` with two alternatives, the emitted Final carries both
  - cancelling the collector destroys the recogniser
- [ ] **Step 3:** Run `./gradlew :voice:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 4:** Implement. Add `include(":voice")`.
- [ ] **Step 5:** Run the same command. Expected: PASS.
- [ ] **Step 6:** Commit: `feat(voice): Android speech recogniser engine, on-device first`.

### Task 6: `:voice`, spoken replies on Android

**Files:**
- Create under `voice/src/main/kotlin/com/kattappa/assistant/voice/`:
  - `tts/AndroidTtsEngine.kt`
  - `tts/VoiceOptions.kt`
- Test:
  - `voice/src/test/kotlin/.../tts/VoiceOptionsTest.kt`
  - `voice/src/test/kotlin/.../tts/AndroidTtsEngineTest.kt` (Robolectric `ShadowTextToSpeech`)

**Interfaces (produces):**
- `data class VoiceInfo(val name: String, val localeTag: String, val networkRequired: Boolean, val notInstalled: Boolean)`
- `fun voiceOptions(voices: List<VoiceInfo>, language: AppLanguage): List<VoiceOption>`:
  - keep voices whose locale matches the tag's language and country (`hi-IN`; `en-IN` only for English)
  - drop `notInstalled`
  - order offline first, then by name
  - label `Voice N · <English|Hindi|Gujarati> · offline|online`
  - `id` is the engine voice name
- `class AndroidTtsEngine(context: Context) : TextToSpeechEngine`:
  - lazy `TextToSpeech` initialisation, awaiting `onInit` SUCCESS
  - `AudioAttributes(USAGE_ASSISTANT, CONTENT_TYPE_SPEECH)`
  - `speak`:
    - voice = the requested id if it is available, otherwise the first offline option, otherwise `setLanguage(locale)`
    - if `setLanguage` returns `LANG_MISSING_DATA` or `LANG_NOT_SUPPORTED`, return NoVoice
    - `setPitch(pitch.coerceIn(0.8f, 1f))`, `setSpeechRate(0.95f)`
    - suspends until `UtteranceProgressListener.onDone` (Done), `onStop` (Interrupted) or `onError` (Failed)
  - `stop()`: `tts.stop()`
- `fun installVoiceDataIntent(): Intent` = `Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)`

- [ ] **Step 1:** Write `VoiceOptionsTest`:
  - filtering by language
  - `en-US` excluded for English, `en-IN` kept
  - `notInstalled` dropped
  - ordering and labels (`Voice 1 · Hindi · offline`, `Voice 2 · Hindi · online`)
  - empty input → empty
- [ ] **Step 2:** Write `AndroidTtsEngineTest` (Robolectric): `speak` returns Done after the shadow finishes the utterance; `stop()` during speech → Interrupted; with `setLanguage` reporting missing data → NoVoice.
- [ ] **Step 3:** Run `./gradlew :voice:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 4:** Implement.
- [ ] **Step 5:** Run the same command. Expected: PASS.
- [ ] **Step 6:** Commit: `feat(voice): text-to-speech with voice picking and depth`.

### Task 7: Home speaks (`:feature:launcher`)

**Files:**
- Modify `HomeHint.kt`, `HomeUiState.kt`, `HomeViewModel.kt` and `HomeScreen.kt`.
- Test: update `HomeHintTest` and `HomeViewModelTest`, using `FakeSpeechToTextEngine` and `FakeTextToSpeechEngine` from `:core:testing` (Task 4).

**Interfaces:**
- `StatusLine`:
  - `data class StatusLine(val text: String, val warning: Boolean, val fix: StatusFix?)`, `enum class StatusFix { HomeRole, Microphone }`
  - `fun statusLine(s: SystemStatus): StatusLine`. The first problem wins:
    - not Home → `NOT SET AS HOME APP` / HomeRole
    - no microphone → `MICROPHONE PERMISSION NEEDED` / Microphone
    - otherwise `READY TO ASSIST YOU`
- `HomeUiState`:
  - gains `level: Float` and `prompt: ConversationPrompt?`
  - `coreState` maps from `ConversationPhase` (Idle→Idle, Listening→Listening, Understanding→Understanding, Speaking→Speaking); any prompt → Attention
- `HomeEvent` gains `RequestMicPermission`, `InstallVoiceData` and `OpenSpeechSettings`.
- `HomeViewModel`:
  - injects `SpeechToTextEngine`, `TextToSpeechEngine`, `AssistantEngine`, `SettingsRepository`, `SystemStatusReader`, `Capabilities` and `StartupInitializer`
  - owns a `ConversationController` on `viewModelScope`
  - `onCoreTap`, `onTypedSubmit` and `onPause()` (→ `cancel`)
  - `onPromptAction()`:

    | Prompt | Action |
    |---|---|
    | MicPermission | event RequestMicPermission |
    | Download | `requestOfflineDownload`, then dismiss |
    | OnlineConsent | `setOnlineSpeechConsent(lang, true)`, then `onCoreTap()` |
    | VoiceMissing | event InstallVoiceData |
    | RecognizerMissing | dismiss |
  - `onPromptDismiss()`
  - `onMicPermissionResult(granted: Boolean)`: if granted, `onResume()` then `onCoreTap()`
- `HomeScreen`:
  - live `level` feeds `KattappaCore` and the `Waveform`s
  - a prompt shows as a HUD panel above the status line, with the prompt text and one action button, labelled per prompt: "Allow microphone", "Download", "Allow online", "Install voices" or "OK", plus "Not now"
  - `LifecycleResumeEffect` → `onResume`, and `onPauseOrDispose` → `onPause`
  - the microphone permission uses `RequestPermission`

- [ ] **Step 1:** Update the tests:
  - `HomeHintTest`: the StatusLine rows
  - `HomeViewModelTest` (keep the Phase 1 behaviours that still hold; replace "Voice input arrives in phase 2"):
    - `tap_listens_showsPartialThenSpeaksReply`
    - `tapWithoutMic_emitsRequestMicPermission_afterPromptAction`
    - `onlineConsentPrompt_allow_savesConsentAndListens`
    - `pause_cancelsTurn`
    - `micStatusLine_whenRevoked`
- [ ] **Step 2:** Run `./gradlew :feature:launcher:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(launcher): tap to speak, live transcript, spoken replies`.

### Task 8: Voice and speech in Settings (`:feature:settings`)

**Files:**
- Modify `SettingsUiState.kt`, `SettingsViewModel.kt` and `SettingsScreen.kt`.
- Test: extend `SettingsViewModelTest`.

**Interfaces:**
- `SettingsUiState` gains:
  - `voiceOptions: List<VoiceOption>`
  - `selectedVoiceId: String?`
  - `voiceDepth: Float`
  - `speech: List<LanguageSpeech>`, where `data class LanguageSpeech(val language: AppLanguage, val availability: SpeechAvailability, val onlineConsent: Boolean)`
  - `developerTools: Boolean`
- `fun availabilityText(a: SpeechAvailability): String`:

  | Availability | Text |
  |---|---|
  | InstalledOffline | `Works offline` |
  | DownloadableOffline | `Offline pack available to download` |
  | Downloading | `Downloading offline pack…` |
  | OnlineOnly | `Needs Google's online recognition` |
  | NotSupported | `Not supported on this phone` |
  | Unknown | `Checked when you speak` |
- `SettingsViewModel` gains:
  - `selectVoice(id: String)`
  - `setDepth(depth: Float)`
  - `previewVoice()`: speaks `Phrases.sample(language)` with the selected voice and depth
  - `downloadSpeech(l)`
  - `setOnlineConsent(l, allowed)`
  - `refreshSpeech()`: called in `onResume`; reads `availability` for the three languages
- **New panels** (between Messaging and Home app):
  - **Voice Response:** the voice radio list for the current language, `▶ Preview`, and a "Depth" slider (0.80–1.00, steps of 0.05). An empty list shows `Phrases.voiceMissing` plus "Install voice data".
  - **Speech & Privacy:** one row per language with the availability text, a "Download" button when DownloadableOffline, and an "Allow Google online recognition" switch. The footer says "Recordings are never stored."
  - **Developer** (only when `developerTools`): "Phrase test".
- `SettingsRoute` gains `onOpenPhraseTest: () -> Unit`.

- [ ] **Step 1:** Write the tests:
  - `voices_listedForSelectedLanguage_andSelectionPersists`
  - `depth_persists`
  - `preview_speaksSampleWithChosenVoiceAndDepth` (fake TTS records the text, voice and pitch)
  - `speechStatus_readForAllThreeLanguages`
  - `onlineConsent_toggles`
  - `availabilityText_everyValue` (exact strings above)
  - `developerPanel_onlyWhenEnabled`
- [ ] **Step 2:** Run `./gradlew :feature:settings:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(settings): voice picker, depth, speech availability and consent`.

### Task 9: Setup gains the speech and voice steps (`:feature:onboarding`)

**Files:**
- Modify `OnboardingStep.kt`, `OnboardingViewModel.kt` and `OnboardingScreen.kt`.
- Test: extend `OnboardingViewModelTest`.

**Interfaces:**
- `OnboardingStep` order: Language, Microphone, **Speech**, **Voice**, Notifications, HomeApp, Updates, Summary.
- `isSatisfied(Speech, status, availability, consent)` is true when availability is InstalledOffline, or Unknown, or the selected language has consent. The function gains those parameters.
- The Voice step:
  - "▶ Preview" speaks `Phrases.sample` with the default voice
  - text: "You can choose another voice and its depth in Settings › Voice Response."
  - Continue is always available
- The Speech step's buttons:

  | Availability | Button |
  |---|---|
  | DownloadableOffline | "Download offline speech" |
  | OnlineOnly | "Allow Google online recognition" |
  | NotSupported | none; text = `availabilityText` |
- The Summary adds "Offline speech (<language>)" with its real state.

- [ ] **Step 1:** Write the tests:
  - the new step order
  - `speechStep_satisfied_whenInstalled`
  - `speechStep_consentSatisfies`
  - `voiceStep_preview_speaksSample`
  - `summary_includesSpeech`
- [ ] **Step 2:** Run `./gradlew :feature:onboarding:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat(onboarding): offline speech and voice steps`.

### Task 10: Phrase test (debug builds only)

**Files:**
- Create `domain/src/main/kotlin/com/kattappa/assistant/domain/speech/PhraseTestSet.kt` (30 phrases per language) and `PhraseScoring.kt`.
- Create under `feature/settings/src/main/kotlin/com/kattappa/assistant/feature/settings/phrasetest/`:
  - `PhraseTestViewModel.kt`
  - `PhraseTestScreen.kt`
  - `PhraseTestResults.kt` (CSV writer)
- Test: `PhraseScoringTest.kt` (domain) and `PhraseTestViewModelTest.kt`.

**Interfaces:**
- `object PhraseTestSet { val en: List<String>; val hi: List<String>; val gu: List<String>; fun forLanguage(l: AppLanguage): List<String> }`, each list exactly 30 items, taken from the Phase 2 phrase list in `docs/phase2-phrase-test.md`, written in this task.
- `data class PhraseScore(val expected: String, val heard: List<String>, val exact: Boolean, val bestSimilarity: Double)`
- `fun score(expected: String, heard: List<String>): PhraseScore`:
  - `exact` = any alternative where `normalize(alternative) == normalize(expected)`
  - `bestSimilarity` = the maximum `similarity` across the alternatives (0.0 when there are none)
- `data class PhraseTestSummary(val language: AppLanguage, val attempted: Int, val exact: Int, val meanSimilarity: Double)`
- `PhraseTestViewModel(stt, settings, writer)`:
  - `listen()`: one recognition through `speechRoute`
  - `next()`, `skip()`, `summary`
  - each result is appended through `writer.append(language, score)`
- `PhraseTestResults` writes `filesDir/phrase-tests/<tag>-<yyyyMMdd-HHmm>.csv` with the header `expected,heard_1,heard_2,heard_3,exact,similarity`, quoting fields that contain commas.

- [ ] **Step 1:** Write the tests:
  - `PhraseScoringTest`: exact through normalisation (`"Open WhatsApp."` vs `"open whatsapp"`), no alternatives → 0.0, the best of several alternatives is chosen
  - `PhraseTestSet`: three lists of 30, no blanks, no duplicates
  - `PhraseTestViewModelTest`: listen → score → append → advance; the summary is computed
- [ ] **Step 2:** Run `./gradlew :domain:test :feature:settings:testDebugUnitTest`. Expected: FAIL.
- [ ] **Step 3:** Implement. The screen shows the phrase in large text, `i / 30`, a "Listen" button, the heard alternatives with ✓ or similarity %, and Next / Skip. The language tabs are English, हिंदी and ગુજરાતી.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5:** Commit: `feat: phrase test for measuring recognition on the phone (debug only)`.

### Task 11: Wiring, version 0.2.0 and the device check

**Files:**
- Modify:
  - `app/build.gradle.kts` (depend on `:voice`)
  - `di/AppModule.kt`:
    - `Capabilities(voiceInput = true, wakeWord = false, powerButton = false)`
    - a `DeveloperTools(enabled = BuildConfig.DEBUG)` binding
  - `KattappaNavHost.kt` (`PhraseTest` route)
  - `gradle.properties` (`kattappa.versionName=0.2.0`)
  - `CHANGELOG.md` (`## [0.2.0]`)
  - `README.md` (status table)
- Create `docs/phase2-device-check.md`.

- [ ] **Step 1:** Wire the modules. Run `./gradlew testDebugUnitTest :core:common:test :domain:test lintDebug assembleDebug assembleRelease`. Expected: BUILD SUCCESSFUL, every test passes, lint has 0 errors.
- [ ] **Step 2:** Emulator check (`test_device`; the emulator's microphone may be unavailable). Record screenshots in `docs/screenshots/phase2/`:
  1. the setup Speech and Voice steps
  2. Home: tap the core, then either Listening with the live waveform or an honest prompt
  3. Settings with the Voice Response and Speech & Privacy panels
  4. a typed command, with the reply spoken through TTS (audible on the PC)
- [ ] **Step 3:** Write `docs/phase2-device-check.md` with the on-phone checklist:
  - speak in each language
  - offline-pack download
  - online consent
  - pick a voice by ear
  - the phrase test, 30 phrases per language: record exact count and mean similarity per language
  - revoke the microphone mid-session
  - press Home while listening
- [ ] **Step 4:** Commit: `build: wire voice, version 0.2.0`.
