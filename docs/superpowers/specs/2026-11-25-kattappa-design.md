# KATTAPPA: design

**Status:** awaiting owner approval · **Date:** 2026-11-25
**Source:** `KATTAPPA_AI_Complete_Blueprint.html` (product blueprint v1.0, with approved UI images and a voice sample), plus the decisions recorded below.
**Target device:** the owner's Nothing Phone (2a). It has a MediaTek Dimensity 7200 Pro, 8 GB of real RAM and 128 GB of storage, and runs Android 16. It is expected to receive Android 17.

---

## 1. Intent

KATTAPPA replaces the phone's home screen with a single glowing microphone "core". The owner talks to it in English, Hindi or Gujarati, and it opens apps, calls people, prepares messages, reads notifications and gives a morning briefing. It should feel like a calm, capable personal assistant ("One button. One voice. Complete assistance."), it should work offline wherever Android allows, and it should never need a paid API key.

It is a personal project for the owner's own phone. It is distributed by sideloading from GitHub Releases, not the Play Store, and it updates itself from those releases.

## 2. Goals, non-goals, anti-goals

**Goals**
- A default home app whose home screen is one interactive core, with nothing else visible.
- Voice in and voice out in English, Hindi and Gujarati, plus mixed speech such as "Papa ko call karo".
- Ways to activate it: tap the core; hold the power button (KATTAPPA as default digital assistant); say "Hey Kattappa" or "Kattappa" (optional wake word); long-press the core to type.
- Safe, truthful actions: open apps, call, prepare SMS/WhatsApp/Telegram messages, read notifications, give a calendar and weather briefing, and a small set of device actions.
- An "Only my voice" option for the wake word, off by default.
- In-app updates from GitHub Releases.

**Non-goals (v1)**
- No on-device LLM and no cloud AI. General questions are answered with an offer to open a web search.
- No app drawer, app grid or shortcuts.
- No automatic message sending. KATTAPPA prepares the message and the owner taps send in the target app. There is no Accessibility service and no `SEND_SMS`.
- No replacement of the secure lock screen and no voice unlock.
- No Play Store release, no iOS, no analytics or crash-reporting SDKs.
- No reminders created by KATTAPPA itself in v1 (see §6.7).

**Anti-goals: failure even if it "works"**
- Showing or saying success when nothing happened. For example, "Message sent" when WhatsApp merely opened, or a settings toggle that shows "on" while the permission is missing.
- Acting on a guess. An ambiguous app or contact always triggers a question.
- Sending microphone audio off the phone without the owner's explicit consent.
- Committing the signing key or any secret to the public repo.
- Changing the signing key or package name after the first install, which breaks updates.
- Any Marvel or other copyrighted character imagery or naming. The concept art's helmet and the "Jarvis" voice label are replaced with original designs and names.

## 3. Constraints

- **Platform:** Kotlin and Jetpack Compose. `minSdk 31` (Android 12), `targetSdk 36`, and `compileSdk` set to the latest stable platform the toolchain supports (API 37 is installed). Raise `targetSdk` to 37 after testing on Android 17.
- **Android rules that shape the design:**
  - Only system apps get the built-in hotword path, so the wake word runs in our own microphone foreground service.
  - That service must be started while KATTAPPA is visible (Android 14+ and Android 17 background-audio rules).
  - A sideloaded app needs "Allow restricted settings" before it can get notification access.
  - The digital-assistant role cannot be requested with a dialog, so the owner is sent to the system's default-apps screen.
  - A launcher cannot replace the lock screen.
- **Distribution:**
  - Sideloaded APKs, signed with one release key for life.
  - Google's developer verification for sideloaded apps is expected to reach India in 2027. Before then, the owner registers the package name and key in the Android Developer Console; ADB installs are unaffected.
- **Build machine:**
  - JDK 21 and JDK 17, Android SDK 34–37, build-tools 37, NDK 27/28 and CMake 3.22.1 are installed.
  - There is no global Gradle, so the project uses the Gradle wrapper.
  - The Android user home is `D:\.android`; see the owner's global CLAUDE.md.
- **Size:** the release APK targets about 30 MB, built for `arm64-v8a` only. Debug builds also include `x86_64` for the emulator.

## 4. Approaches considered

| | Approach | Trade-off |
|---|---|---|
| A | Fully offline, open-source only: whisper.cpp or IndicConformer for speech recognition, llama.cpp with Gemma 4 E2B, sherpa-onnx wake word | Most private and independent of Google, but Gujarati accuracy was unproven and it downloads about 3.2–3.6 GB |
| B | Best engine per language: A plus Android's recogniser, benchmarked on the owner's voice | Best offline accuracy, about 3.2–3.8 GB, the most work |
| **C** | **Android built-in services: Android `SpeechRecognizer`, Android TTS, rule-based understanding, no LLM** | **Smallest (about 0.2–0.5 GB in total) and fastest to build. No general Q&A, and Gujarati may need online recognition** |

**Chosen: C, plus the sherpa-onnx wake-word add-on.** The owner preferred the small download and the built-in Android path, and wants both tap-to-speak and a spoken wake word. Speech recognition stays behind an interface, so an AI model can be added later without a rewrite.

This overrides the blueprint in several places: it removes whisper.cpp, llama.cpp, the model manager, the intent-classifier model and the Cloud AI option.

## 5. Decisions made by the owner

1. Option C: Android's built-in speech recognition and voices, no AI model.
2. Both tap-to-speak and a wake word. The wake phrases are "Hey Kattappa" and "Kattappa".
3. The target phone is the Nothing Phone (2a) on Android 16.
4. Updates come from GitHub Releases through an in-app updater.
5. The owner provides a public GitHub repo after development is done, and the code is pushed there.
6. From the blueprint, still binding: one-button home screen; the approved HUD look (dark navy/black, electric cyan, glowing core, restrained animation); EN/HI/GU; "do not guess"; confirmation before any message handoff; a truthful report of what actually happened; "Only my voice" off by default; settings opened by voice; and the definition of done in §11, adjusted for option C.

## 6. Product behaviour

### 6.1 Surfaces

**Splash (cold start only)**
- Uses the Android 12 SplashScreen API for the first frame (the K-core icon), then an animated Compose screen: K core, "KATTAPPA", "YOUR PERSONAL AI ASSISTANT".
- The progress line shows **real** start-up steps (checking permissions, loading aliases, warming up the voice) and finishes as soon as they're done, with a ceiling of about 1.5 s. There is no fake percentage.
- It never appears when the owner presses Home on a running app.

**Home**
- Matches the approved image: title, subtitle, the core in the centre with waveform bars either side, a hint line, a status line ("READY TO ASSIST YOU / ALL SYSTEMS STANDBY") and a floor ring.
- The hint line reflects what is actually on: "Say "Hey Kattappa" or tap the core" when the wake word is on, otherwise "Tap the core or hold the power button".
- The status line shows real problems, for example "MICROPHONE PERMISSION NEEDED". Tapping the core then explains the problem and offers the fix.
- Subtitles under the core show the live transcript and KATTAPPA's reply.
- A long press on the core opens a hidden text field for typed commands. It is not visible until long-pressed.
- Back does nothing on Home. Home stays on Home.

**Assistant overlay**
- Opened by holding the power button, by the wake word, or by tapping the briefing notification.
- The same core and subtitles appear in an activity over whatever app is open, and over the lock screen.
- Started through the VoiceInteractionService session (`startAssistantActivity`).

**Onboarding** (first run, HUD style, one step per screen, each with "Why", "Grant" and "Skip")
1. Language
2. Microphone
3. Offline speech pack for each chosen language
4. Voice choice with preview
5. Set as Home app
6. Set as digital assistant, plus how to set Nothing OS's "Press and hold power button → Digital assistant"
7. Contacts
8. Notification access, with a guide to "Allow restricted settings"
9. Calendar
10. Location, once, or type a city
11. Allow installing updates
12. Wake word (optional)
13. Only my voice (optional)

A final summary shows what is on and what is off.

**Settings** (HUD panels from the approved image, plus what this design needs)
- Language (English | हिंदी | ગુજરાતી)
- Wake word: phrases plus on/off
- Only my voice: on/off, re-enrol, strictness
- Preferred messaging app: WhatsApp, WhatsApp Business, Telegram, SMS
- Voice response: voice per language, ▶ preview, "depth" slider
- Contacts: access plus relationships ("Papa", "पापा", "પપ્પા" → a contact)
- App aliases
- Notification access
- Calendar access
- Morning briefing: time, days, sources, auto-speak
- Weather location
- Speech & Privacy:
  - offline-pack status per language
  - online-recognition consent per language
  - conversation history (retention, clear)
- Calling: "Call directly after I confirm"
- Default apps status (Home, Assistant) with "Fix" buttons
- Updates: current version, check now, last checked, auto-check
- About: version, licences, Open-Meteo attribution

**Every toggle reflects real system state** (permission granted, role held, service running), not a stored flag.

**Lock-screen wallpaper (optional, in Settings)**
- Renders an original HUD artwork (K-core emblem, rings, dark navy and cyan) at screen resolution and applies it with `WallpaperManager.setBitmap(..., FLAG_LOCK)`.
- The clock is the system's own.
- No helmet or character art.

### 6.2 Conversation behaviour

```
Idle ──activate──▶ Listening ──final text──▶ Understanding
                       │                         │
                       ▼                         ├─ unclear / missing slot ─▶ Clarifying ─▶ Listening
                    (error) ─▶ Speaking          ├─ needs confirmation ─▶ AwaitingConfirmation ─yes─▶ Executing
                                                 └─ safe ─▶ Executing ─▶ Speaking ─▶ Idle
```

- **Pending actions** live in memory and expire after 30 s. "Cancel", "रद्द करो", "રહેવા દો", "no" or "stop" cancels immediately at any state. Process death cancels too, which is the safe failure.
- **Confirmation words:**
  - yes: yes, haan/हाँ/हां, ha/હા, ok/ठीक है
  - no: no, nahi/नहीं, na/ના
  - ordinal picks: first/second, pehla/doosra, પહેલો/બીજો
- **Truthful results:** every executor returns `Opened`, `HandedOff(app)`, `NeedsPermission`, `NotFound`, `Cancelled` or `Failed(reason)`, and the spoken reply is generated from that result. For example: "WhatsApp is open with your message to Harsh Patel. Tap send."
- **Follow-up context:** the last resolved contact or app supports "call again" or "redial". Anything richer is out of scope.
- **While the phone is locked:**
  - These run without unlocking: TIME_DATE, WEATHER, DEVICE_ACTION (flashlight, volume, alarm or timer) and CANCEL_ACTION.
  - Everything else first asks to unlock with `KeyguardManager.requestDismissKeyguard`, then continues the same pending action. If unlock is cancelled, so is the action.
  - The morning briefing gives date and weather while locked, and adds calendar and notifications after unlock.

### 6.3 Languages

- **Recognition language:**
  - The selected language: `en-IN`, `hi-IN` or `gu-IN`.
  - On Android 14+, when the recogniser supports it, enable language detection and switching among the three languages.
- **Reply language:** the language the turn was recognised in. "Speak Gujarati", "Gujarati mein bolo" or "ગુજરાતીમાં બોલો" changes the selected language permanently.
- **Text:**
  - The UI chrome is in English for v1.
  - Spoken replies and subtitles are in EN/HI/GU from string resources (`values`, `values-hi`, `values-gu`).
  - The builder drafts the Hindi and Gujarati strings; **the owner reviews them for natural wording** (a checkpoint in phase 3).
- **Fonts:** bundled OFL fonts. A HUD display face like Orbitron for headings, a clean sans for body text, and Noto Sans Devanagari and Noto Sans Gujarati for Indic scripts.

### 6.4 Intent catalogue and policy

| Intent | Examples | Policy |
|---|---|---|
| OPEN_APP | "Open WhatsApp", "व्हाट्सएप खोलो", "વોટ્સએપ ખોલો" | Unique exact match (label or alias): launch. Several exact matches: ask which. Synonym or fuzzy match: suggest and wait for yes. |
| CALL_CONTACT | "Call Harsh", "Papa ko call karo", "પપ્પાને ફોન કરો" | Resolve the contact. Duplicates or several numbers: ask. Then dial (see §6.6). |
| CALL_NUMBER | "Call 98765 43210" | Read the number back digit by digit, wait for yes, then dial. |
| SEND_MESSAGE | "WhatsApp Harsh that I'll be late", "हर्ष को व्हाट्सएप पर भेजो कि मैं लेट हूँ" | Resolve the recipient and app. The app is the one named, otherwise the preferred messaging app from Settings. Missing body: ask "What should it say?". Show and speak a preview, wait for yes, then hand off. |
| SEND_SMS | "SMS Papa I'm on my way" | As SEND_MESSAGE, through the default SMS app. |
| READ_NOTIFICATIONS | "What messages arrived?", "Read Harsh's message" | Summary, then details on request. Content only when the phone is unlocked. |
| MORNING_BRIEF | "Give me today's briefing" | Assemble from enabled, permitted sources. |
| WEATHER | "What's the weather?" | Open-Meteo for the saved location. |
| TIME_DATE | "What time is it?" | Local answer. |
| DEVICE_ACTION | Flashlight on/off, volume up/down/mute, set alarm/timer, open Wi-Fi/Bluetooth panel | Supported Android APIs only. |
| OPEN_SETTINGS | "Open settings" | KATTAPPA settings. "Phone settings" or "Android settings" opens system Settings. |
| CHANGE_PREFERENCE | "Speak Gujarati", "Use Telegram for messages" | Persist and confirm out loud. |
| CHECK_UPDATES | "Check for updates" | Run the updater check (§6.10). |
| CANCEL_ACTION | "Cancel that" | Clear the pending action immediately. |
| GENERAL_QUESTION | "Explain quantum computing" | "I can't answer that offline. Shall I search the web?" Yes opens the default browser with the query. |
| UNKNOWN | anything else | "I didn't catch that. You can say 'open WhatsApp' or 'call Papa'." No action. |

### 6.5 Understanding speech without an LLM

The pipeline lives in the pure-Kotlin `:domain` module and is heavily unit-tested.

1. **Normalise:**
   - lowercase
   - strip punctuation
   - convert Devanagari and Gujarati digits (०–९, ૦–૯) to ASCII
   - unify nukta and anusvara variants
   - collapse whitespace
2. **Detect intent:** look for per-language trigger lexicons (verbs and markers such as open/khol/खोलो/ખોલો, call/फोन/કૉલ, message/भेजो/મોકલો, plus app names like WhatsApp/व्हाट्सएप/વોટ્સએપ). Intents are checked in a fixed priority order. **Use all n-best hypotheses** from the recogniser (up to 5) and pick the best-scoring parse.
3. **Extract slots** with language-specific patterns:
   - targets before the particles को/ने/ને/"ko"/"ne"
   - message bodies after कि/કે/"ke"/"that"/"saying"
   - apps after "on"/पर/"par"/પર
   - spoken numbers
4. **Resolve** apps and contacts (§6.6), then apply the policy in §6.4.

**Script bridging:** recognised Hindi and Gujarati arrive in native script, but app and contact names are mostly Latin. The process:
- Transliterate the spoken target to Latin with ICU (`Devanagari-Latin; Latin-ASCII`, `Gujarati-Latin; Latin-ASCII`).
- Compare in a **phonetic key** space: collapse doubled letters, aa→a, w→v, sh→s, z→j, ph→f, drop trailing schwa-like vowels.
- `:domain` defines a `Transliterator` interface; Android's ICU implements it in the app, and ICU4J backs JVM tests.

**App resolution:**
- **Index:** launchable activities via `LauncherApps`, refreshed on package changes.
- **Matching:** user aliases are exact. A built-in synonym table covers phone/call/dialer/फोन/ફોન → the default dialer, camera, messages/SMS → the default SMS app, browser, settings and similar. Fuzzy matching (Jaro-Winkler on phonetic keys, threshold tuned by tests) only ever produces suggestions.
- "Open Call" → "I couldn't find Call. Did you mean Phone?" (as in the blueprint).
- **Learning:** after the owner accepts a suggestion, ask "Remember that 'Call' means Phone?". Yes creates an alias.

**Contact resolution:**
- **Source:** Contacts Provider is the source of truth. Contacts are read with `READ_CONTACTS` into an in-memory index refreshed by a `ContentObserver`, and are **never copied into Room**.
- **Match order:** relationship alias → contact nickname → full name → first name → fuzzy (suggestion only).
- **Several numbers:** use the super-primary number if one is set, otherwise ask by label ("mobile or work?").
- After a clarification, offer to save the answer as an alias ("Remember this as Papa?").
- **Number normalisation:** India-first E.164 (+91 default), using a phone-number library (builder's choice, for example `libphonenumber-android`).

### 6.6 Calls and messages

- **Calls:**
  - The default is `ACTION_DIAL` with the number filled in. The dialler itself requires the owner's tap, so no extra spoken confirmation is needed. KATTAPPA says "Dialler is open for Harsh Patel."
  - Optional setting: "Call directly after I confirm" requests `CALL_PHONE` and uses `ACTION_CALL` after a spoken yes.
  - Unsaved numbers are always read back and confirmed.
- **WhatsApp / WhatsApp Business:**
  - `ACTION_VIEW` of `https://api.whatsapp.com/send?phone=<E164 digits>&text=<urlencoded>` with `setPackage` set.
  - If the app is missing, say so and offer SMS.
- **Telegram:** there's no supported deep link that pre-selects a phone contact. The handoff is `ACTION_SEND` text to the Telegram package, and the owner picks the chat. The preview says so ("You'll choose the chat in Telegram").
- **SMS:** `ACTION_SENDTO smsto:<number>` with `sms_body` goes to the default SMS app.
- **Message bodies** are sent exactly as dictated, with no translation.
- **Package visibility:** `<queries>` covers:
  - the MAIN/LAUNCHER intent
  - the WhatsApp, WhatsApp Business and Telegram packages
  - DIAL, SENDTO smsto and VIEW https
  - the TTS and RecognitionService intents

  **No `QUERY_ALL_PACKAGES`.**

### 6.7 Personal assistant

- **Notifications:**
  - Read through a `NotificationListenerService`.
  - The last 50 non-ongoing, non-silent notifications (excluding KATTAPPA's own) are held **in memory only**: app, sender (MessagingStyle-aware), text, time.
  - Summary: "3 WhatsApp messages from Harsh and Papa, 1 Gmail." Details on request. Content is read only while the phone is unlocked.
  - Apps that hide content show only what they expose.
- **Calendar:** `READ_CALENDAR`, today's events from `CalendarContract.Instances`.
- **Weather:**
  - [Open-Meteo](https://open-meteo.com): free, no key, attribution shown in About.
  - Location is captured once with coarse location while the app is open. It is stored rounded to 2 decimals, with a place name from Android `Geocoder`. Alternatively the owner types a city, resolved through the Open-Meteo geocoding API. **No background location.**
  - Forecasts are cached for 1 hour. WMO weather codes map to EN/HI/GU phrases.
- **Morning briefing:**
  - Default 07:30, every day, enabled in onboarding.
  - Sources: date, weather, calendar events, notification summary.
  - "Reminders" in v1 means calendar events and their reminders. KATTAPPA-created reminders are out of scope.
  - At the scheduled time (WorkManager, inexact by a few minutes) it prepares the data and posts "Good morning — your briefing is ready ▶".
  - **Auto-speak:** the first time Home is shown after the briefing time that day, if the ringer is in normal mode and no call is active, KATTAPPA speaks the briefing. This is a setting, on by default. If the phone is silent it shows the text instead.
  - Also available any time by voice.

### 6.8 Wake word and "Only my voice"

- **Engine:** sherpa-onnx open-vocabulary keyword spotting with a small streaming English-BPE zipformer KWS model, bundled in the APK (a few MB).
  - Default phrases: "HEY KATTAPPA" and "KATTAPPA". The owner can edit the list in Settings.
  - **Builder verifies:** that custom phrases can be tokenised on the device. Recent sherpa-onnx versions accept plain-text keywords with a BPE vocab. If they can't, editing falls back to a fixed set of pre-tokenised phrases.
  - Tune the boost and threshold per phrase on the owner's phone.
- **Service:**
  - `WakeWordService` is a foreground service of type `microphone` with a persistent notification ("KATTAPPA is listening for "Hey Kattappa"").
  - **It is only started while KATTAPPA is visible.** If killed, it restarts the next time Home is shown.
  - Requests a battery-optimisation exemption.
  - Off by default. Turning it on requires KATTAPPA to be the default assistant (needed to show the overlay from the background), plus notification permission.
- **Microphone arbitration:** one owner of the microphone at a time.
  - `WakeWordService` (`AudioRecord`, 16 kHz mono, `VOICE_RECOGNITION`) releases the microphone before `SpeechRecognizer` starts, and resumes when the conversation ends.
  - It pauses during phone and VoIP calls and when another app's recording silences it.
  - On detection it calls `VoiceInteractionService.showSession()`. The overlay appears, turning the screen on and showing over the lock screen.
- **Only my voice (off by default):**
  - Enabling it downloads a speaker-embedding model, a single `.onnx` file from sherpa-onnx's release assets. The URL and SHA-256 are pinned in code, and the builder picks a model under a permissive licence.
  - **Enrolment:** the owner says the wake phrase 5 times. The averaged embedding is stored encrypted (AES-GCM, key in Android Keystore).
  - On each detection, the last about 2 s of audio from an in-memory ring buffer is embedded and compared by cosine similarity. Below threshold, the detection is ignored silently.
  - Strictness: low, medium or high.
  - **It applies only to the wake word.** Tapping, the power button and typing are physical actions.
  - The UI states plainly that it is not security: recordings can fool it.

### 6.9 Speech recognition and voices

- **Recognition:**
  - `SpeechToTextEngine` interface, implemented by `AndroidSpeechEngine`.
  - Prefer `SpeechRecognizer.createOnDeviceSpeechRecognizer`.
  - Check per-language support with `checkRecognitionSupport` (API 33+) and offer `triggerModelDownload` for missing packs.
  - If a language has no on-device support, use the default recogniser **only after the owner consents for that language.** Consent defaults to off and is asked the first time it's needed.
  - Extras: partial results (for subtitles), `EXTRA_MAX_RESULTS 5`, RMS callbacks to drive the waveform, and language detection and switching where supported.
- **Voices:**
  - `TextToSpeechEngine` interface, implemented by Android `TextToSpeech` (the system default engine).
  - Lists voices for `en-IN`, `hi-IN` and `gu-IN`, preferring offline ones.
  - Android doesn't expose a voice's gender, so **the owner picks by ear** in Settings. The voices are labelled with our own names, for example "Voice 1 · Hindi · offline".
  - "Depth" slider: pitch 0.80–1.00, default 0.90. Speech rate is 0.95.
  - Missing voice data → `ACTION_INSTALL_TTS_DATA`.
  - The approved voice sample is the reference the owner compares against. There is no claim of matching it exactly.

### 6.10 In-app updates (GitHub Releases)

- **Source:**
  - `BuildConfig.UPDATE_REPO = "owner/repo"`. It stays empty until the owner gives the repo, and while empty, Settings says "Update source not configured". Nothing pretends to check.
  - `GET https://api.github.com/repos/{owner}/{repo}/releases/latest` (stable releases only), with an ETag to save the 60-requests-per-hour unauthenticated limit.
- **Release assets:** `kattappa-X.Y.Z.apk` and `kattappa-X.Y.Z.apk.sha256`, tag `vX.Y.Z`. The release body is the change list.
- **When it checks:**
  - every 24 h (WorkManager, network required)
  - "Check now" in Settings
  - the voice command "check for updates"
- **When a newer version is found:** a notification and a Settings banner, with the version and notes.
- **Download and install:**
  1. Download to the app cache with progress; retry once.
  2. **Verify before install:**
     - the SHA-256 matches
     - `getPackageArchiveInfo` shows the same package name
     - its `versionCode` is higher than the installed one
     - its signing certificate digest equals both the installed app's and the digest pinned in `BuildConfig`

     Any mismatch → reject and say why.
  3. Install with a `PackageInstaller` session.
     - On API 31+, use `setRequireUserAction(USER_ACTION_NOT_REQUIRED)` with the `UPDATE_PACKAGES_WITHOUT_USER_ACTION` permission.
     - On API 34+, use `setRequestUpdateOwnership(true)`.
     - Handle `STATUS_PENDING_USER_ACTION` by showing the system prompt. The first update always shows it.
  4. After restart, say once: "Updated to version X.Y.Z."
- **Install permission:** `canRequestPackageInstalls()` false → guide the owner to "Install unknown apps".
- **Version scheme:** `versionName = X.Y.Z` and `versionCode = X*10000 + Y*100 + Z`, from one source of truth (`gradle.properties`).

## 7. Architecture

### 7.1 Modules (builder may adjust boundaries)

| Module | Contents |
|---|---|
| `:app` | Application, `HomeActivity` (HOME), `AssistantActivity` (overlay), navigation, Hilt wiring |
| `:core:designsystem` | HUD theme, colours, fonts, the Core, Rings, Waveform, Panel and Toggle components, motion specs |
| `:core:data` | Room, DataStore, Keystore crypto helper, repositories |
| `:core:common` | Dispatchers, result types, redacting logger, `AppLanguage` |
| `:domain` | Pure Kotlin: intents, lexicons, normaliser, parser, matching, confirmation policy, conversation state machine |
| `:voice` | `AndroidSpeechEngine`, `AndroidTtsEngine`, `WakeWordService` (sherpa-onnx), `SpeakerVerifier`, `MicArbiter` |
| `:integration` | `LauncherApps` index, contacts, call/SMS/WhatsApp/Telegram handoff, notification listener, calendar, Open-Meteo client, device actions, roles, `VoiceInteractionService` and session |
| `:updater` | GitHub release client, downloader, verifier, `PackageInstaller` wrapper, update worker |
| `:feature:launcher`, `:feature:settings`, `:feature:onboarding` | Compose screens and ViewModels |

**Stack:**
- Kotlin, Coroutines/Flow, Compose (BOM), Hilt, Room, DataStore, WorkManager
- OkHttp with kotlinx.serialization
- sherpa-onnx: Kotlin API with prebuilt arm64 libraries, at a pinned version. The builder verifies 16 KB page alignment.
- Tests: JUnit, Turbine, Robolectric where useful, Compose UI tests

The builder picks current stable versions of all of these.

### 7.2 Data

- **DataStore:** all settings in §6.1, consents, briefing configuration, weather location and updater state.
- **Room:**
  - `AppAlias(alias, key, packageName, activity)`
  - `ContactAlias(alias, key, lookupKey, phoneDataId?)`
  - `ConversationTurn(time, role, text, language, intent)`, with 7-day retention (setting: 0/1/7/30 days) and "Clear history"
- **Encrypted file:** speaker embedding.
- **Not stored:** audio, notification content, contacts and pending actions.
- **Backup:** `allowBackup=false`.

### 7.3 Permissions

| Permission | Why | When requested |
|---|---|---|
| RECORD_AUDIO | Speech, wake word | Onboarding |
| READ_CONTACTS | Contact resolution | Onboarding |
| CALL_PHONE | Direct calling (optional) | Only when that setting is turned on |
| READ_CALENDAR | Briefing | Onboarding |
| ACCESS_COARSE_LOCATION | Weather location, once, in the foreground | Onboarding (or type a city) |
| POST_NOTIFICATIONS | Wake-word, briefing and update notifications | Onboarding |
| FOREGROUND_SERVICE, FOREGROUND_SERVICE_MICROPHONE | Wake word | Manifest |
| REQUEST_IGNORE_BATTERY_OPTIMIZATIONS | Wake word reliability | When the wake word is turned on |
| REQUEST_INSTALL_PACKAGES, UPDATE_PACKAGES_WITHOUT_USER_ACTION | Updater | Onboarding (settings screen) |
| INTERNET, ACCESS_NETWORK_STATE | Weather, updates, model download, online speech with consent | Manifest |
| SET_WALLPAPER, SET_ALARM | Lock-screen wallpaper, alarms and timers | Manifest |
| Notification listener, digital assistant role, Home role | Special access via system screens | Onboarding |

**Not used:** QUERY_ALL_PACKAGES, SEND_SMS, READ_SMS, READ_CALL_LOG, Accessibility, SYSTEM_ALERT_WINDOW, background location.

### 7.4 Background work

- **WakeWordService:** see §6.8. Whether a partial wake lock is needed with the screen off is decided by measurement.
- **Briefing:** a WorkManager one-time job rescheduled after each run.
- **Update check:** a WorkManager periodic job, every 24 h.

## 8. Build, signing and release

- **Signing:**
  - One release keystore (RSA 4096, 30-year validity), generated once.
  - **It is stored outside the project folder.** Proposed path: `D:\Hemang\Keys\kattappa-release.jks`.
  - The owner backs it up somewhere off this PC.
  - `keystore.properties`, which is git-ignored, points local release builds at it.
  - Debug builds use `applicationIdSuffix ".debug"`, so debug and release installs can live side by side.
- **Package name:** `com.kattappa.assistant`. It is permanent once released.
- **.gitignore:** `local.properties`, `keystore.properties`, `*.jks`, `*.keystore`, `build/`, `.gradle/`, IDE files and `*.apk`.
- **CI** (`.github/workflows/ci.yml`): on every push and pull request, run lint, unit tests and `assembleDebug`.
- **Release** (`.github/workflows/release.yml`), on a `vX.Y.Z` tag:
  1. Check that the tag equals `versionName`.
  2. Decode the keystore from secrets: `KATTAPPA_KEYSTORE_BASE64`, `KATTAPPA_KEYSTORE_PASSWORD`, `KATTAPPA_KEY_ALIAS`, `KATTAPPA_KEY_PASSWORD`.
  3. Run unit tests and `assembleRelease`.
  4. Rename the APK and compute its `.sha256`.
  5. `gh release create` with the notes from `CHANGELOG.md`.
- **Before the repo exists:** local commits only. Builds reach the phone through `adb install` over USB, with the owner's phone in USB-debugging mode.
- **Hand-over at the end:** push to the owner's repo, set the secrets with `gh secret set` (with the owner's OK), tag `v1.0.0`, then publish `v1.0.1` to prove the update path end to end.

## 9. Privacy and security

- Microphone audio never leaves the phone, except through Google's online recogniser for a language the owner has explicitly allowed.
- No audio is ever written to disk. The wake-word ring buffer (about 2 s) lives in memory only.
- Release logs never contain transcripts, contact names, numbers or notification text.
- Network calls are limited to:
  - Open-Meteo (rounded coordinates)
  - GitHub (update checks and downloads)
  - a one-time speaker-model download
  - Google's speech service, with consent
- Exported components are limited to what roles require, protected by the system `BIND_*` permissions.
- The updater rejects any APK whose hash, package name, version or signing certificate doesn't match.

## 10. Visual design

- **Reference:** the three approved images in the blueprint. The home and settings screens are "user approved"; the splash and lock screen are "concept approved".
  - Recreate them natively in Compose (Canvas and vector), rather than embedding the screenshots.
  - The lock-screen helmet is replaced with the K-core emblem.
- **Palette** (starting point, tuned against the references):

  | Role | Colour |
  |---|---|
  | Background | `#03070D` → `#071426` |
  | Primary cyan | `#22E4FF` |
  | Deep teal | `#0A8FA8` |
  | Text | `#DFF8FF` |
  | Muted text | `#6FA9B8` |
  | Warning | amber `#FFB020` |
- **Core states:**
  - Idle: slow breathe
  - Listening: brighter rings, waveform driven by real RMS
  - Understanding: ring sweep
  - Awaiting confirmation: preview card (recipient, app, message)
  - Speaking: pulse
  - Error or needs permission: brief amber, plus the reason
- Animations pause when Home isn't resumed, and respect the system's "remove animations" setting.

## 11. Definition of done (v1)

- [ ] KATTAPPA can be selected as the default Home app; Home shows only the core (typing via long-press).
- [ ] KATTAPPA can be selected as the default digital assistant; holding the power button opens it, including over the lock screen. Sensitive actions require unlock.
- [ ] Voice in and out works in English, Hindi and Gujarati. On-device recognition is used where available; online recognition only with per-language consent.
- [ ] Exact app names open the correct app; "Open Call" suggests Phone; aliases can be learned.
- [ ] Saved contacts resolve, including through relationship aliases; duplicates and multiple numbers trigger clarification.
- [ ] Calls and messages follow §6.4 and §6.6. WhatsApp and SMS handoffs work, and replies never claim a message was sent.
- [ ] "Hey Kattappa" and "Kattappa" wake it when enabled (off by default), including from other apps and the lock screen.
- [ ] Only my voice is off by default, and when enabled it rejects other speakers at the measured threshold.
- [ ] The briefing works with the permitted sources; notification summaries work once access is granted.
- [ ] Settings persist across restarts, and every toggle reflects real system state.
- [ ] Updater: a phone on v1.0.0 detects, downloads, verifies and installs v1.0.1 from GitHub Releases. A tampered or wrongly signed APK is rejected.
- [ ] Build, lint, unit tests and the core instrumentation tests pass; CI is green on the repo.
- [ ] README and `docs/` cover setup, permissions, restricted settings, power-button setup, limitations and licences, and describe the release process.
- [ ] Measured on the owner's phone and reported (not just claimed):
  - recognition success per language on a test list of about 30 phrases (written by the builder, read aloud by the owner through a debug-only test screen)
  - wake-word detection rate and false triggers per hour, with the TV or a conversation in the background
  - wake-word battery drain per hour

## 12. Phases

| # | Phase | Exit criteria |
|---|---|---|
| 1 | Foundation | Project, modules, design system, splash, Home (role), Settings with persistence, onboarding skeleton, typed commands reaching a stub "I heard: …" (clearly labelled), updater module with unit tests, CI and release workflows, keystore created. Builds and installs on the phone. |
| 2 | Voice | Android speech engine (offline packs, consent), TTS and voice picker, conversation state machine, HUD state animations, subtitles, debug phrase-test screen. |
| 3 | Phone actions | Normaliser, parser and lexicons (EN/HI/GU), transliteration, app and contact resolvers, aliases, calls, SMS, WhatsApp and Telegram, confirmations and cancel, device actions, web-search fallback. The owner reviews the HI/GU wording. |
| 4 | Assistant | Default assistant role (power button, lock screen), notification listener, calendar, weather, morning briefing. |
| 5 | Advanced voice | Wake-word service, mic arbitration, Only-my-voice enrolment and verification, lock-screen wallpaper, battery and false-trigger measurements. |
| 6 | Release | Hardening, security review, docs, push to the owner's repo, secrets, v1.0.0, then v1.0.1 to verify the update path. |

## 13. Risks and verification items

| Risk | Mitigation |
|---|---|
| Gujarati has no on-device recogniser pack on the phone | Check at runtime; per-language online consent; measure accuracy and report |
| An English KWS model may detect "Kattappa" poorly | Tune boost and threshold, try alternative sherpa-onnx KWS models, measure on the phone; tap and power button always work |
| Custom wake phrases can't be tokenised on the device | Fixed list of pre-tokenised phrases |
| VoiceInteractionService or assistant role behaves differently on Nothing OS | Verify early in phase 4; fallback is an `ACTION_ASSIST` activity (wake word then only works while Home is visible) |
| Microphone contention (wake word, recogniser, calls, other apps) | `MicArbiter`, recording callbacks, tests for each case |
| Background killing or battery drain | Battery exemption; measure; report if drain exceeds about 3% per hour |
| Restricted-settings or Enhanced Confirmation flow differs on Nothing OS | Onboarding guide with a deep link to App info; documented |
| Developer verification (India, 2027) | Owner registers the package name and key before enforcement; ADB stays available |
| Signing key lost | Stored outside the repo, plus the owner's off-PC backup; documented in README |
| Android 17 update changes behaviour | Design already follows Android 17 microphone rules; retest after the OS update |

**Left to the builder:**
- exact library versions
- how sherpa-onnx is integrated
- the KWS and speaker models (permissive licences)
- matching thresholds
- module boundaries within §7.1
- animation details within §10
- the test phrase list
