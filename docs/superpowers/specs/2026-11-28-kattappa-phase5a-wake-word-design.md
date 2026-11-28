# Phase 5a design: the wake word, and the lock-screen overlay

Date: 2026-11-28. The owner chose to split Phase 5 in two ("two steps is fine, go ahead"): **5a is this document** (wake word plus the lock-screen overlay), **5b is "Only my voice" plus the lock-screen wallpaper** and gets its own design after 5a has been measured on the phone.
Builds on `2026-11-25-kattappa-design.md` (§6.1, §6.2, §6.8) and `2026-11-27-kattappa-phase4-assistant-design.md`. Where this document differs, this document wins.

## Intent

Let the owner say "Hey Kattappa" or "Kattappa" and have KATTAPPA start listening, from any app and from the lock screen, with no tap. It is a convenience layered on top of tap and the power button, never the only way in.

## Goals

- A wake word, **off by default and opt-in like every Phase 4 feature**: no microphone use, no service, no model download and no permission request until the owner turns it on and finishes its setup.
- "Hey Kattappa" and "Kattappa" detected on-device (sherpa-onnx keyword spotting), with the phrases editable and the sensitivity adjustable (low, medium, high).
- One owner of the microphone at a time: the wake word listens only when nothing else needs the microphone, and gives it up before a conversation, a call or another app's recording.
- The overlay: after a detection, or a power-button hold, KATTAPPA's core appears over whatever app is open **and over the lock screen**, listens, answers, then goes away. This also closes the Phase 4 spec deviation (power button over the lock screen).
- Safe while locked: only time/date, weather, device actions (flashlight, volume, alarm, timer) and cancel run without unlocking; everything else asks to unlock first (spec §6.2).
- The Home hint line says what is really on ("Say “Hey Kattappa” or tap the core" only while the wake word is enabled).
- Honest measurement tools on the phone (detections, last detection, mic state) so the owner can tune and report false triggers and battery.

## Non-goals

- "Only my voice" (speaker verification) and the lock-screen wallpaper: **5b**.
- Reading or recording audio beyond the detector's short in-memory window; no audio is ever written to disk.
- Voice unlock, replacing the lock screen, or running any sensitive action on a locked phone.
- Wake word in Hindi or Gujarati (the keyword model is English; "Hey Kattappa" is a name, spoken the same way). Commands after it are recognised in the owner's chosen language as usual.

## Anti-goals (a failure even if it technically works)

- Any microphone capture, foreground service, notification or download before the wake-word switch is on.
- Holding the microphone while a call, a conversation or another app's recording needs it.
- Writing audio, or the detector's keyword results, to disk or logs.
- A switch reading "on" while the role, permission or model is missing.
- A detection that opens KATTAPPA over the lock screen and then runs a sensitive action without unlocking.

## Constraints

- minSdk 31, targetSdk 36; Nothing Phone (2a), Android 16 (a 4 KB-page device, but the native libraries are 16 KB aligned anyway: checked).
- **Android rules:** the microphone foreground service may only be started while KATTAPPA is visible (Android 14+ rules); an app cannot start an activity from the background except through the assistant session, so a detection while KATTAPPA is in the background opens the overlay through `VoiceInteractionService.showSession`, which needs the assistant role (Phase 4's Power-button assistant requirement).
- **Licences:** sherpa-onnx is Apache-2.0 and onnxruntime is MIT, both fine to ship. **The keyword model's licence is only partly settled:** its model card says Apache-2.0, but upstream never answered whether GigaSpeech (its training data) restricts derived models, and says to check the model's licence separately. So the model is **not bundled in the APK**: it is downloaded from the upstream release when the owner turns the wake word on, verified by a pinned SHA-256, and the README and licences screen say so.
- Pinned versions: sherpa-onnx **v2.0.3** (native `libsherpa-onnx-jni.so` + `libonnxruntime.so`, arm64-v8a for release builds, plus x86_64 in debug builds for the emulator; Kotlin API sources vendored under their original package `com.k2fsa.sherpa.onnx` because the JNI names depend on it); model `sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01.tar.bz2` (the "mobile" variant was tried first and crashes with sherpa-onnx 2.0.3), 17,626,723 bytes, SHA-256 `f170013b4716e41b62b9bfd809687c207cef798ef9bc6534d524e17af9b6561a` (only the int8 encoder, int8 decoder, int8 joiner, `tokens.txt` and `bpe.model` are kept: about 5.5 MB on disk).
- APK size grows by roughly 10–12 MB compressed (the native libraries); to be measured and reported.

## Approaches considered

1. **Bundle the model in the APK** (the main spec). Simplest and works offline from install, but redistributes weights with no stated licence and adds 5–16 MB to every install. Rejected.
2. **Download the model when the wake word is turned on (chosen).** Nothing wake-word-related is installed or loaded until the owner opts in; the repo never redistributes the weights; the APK stays small. Cost: the first enable needs a network connection.
3. Use Android's `SpeechRecognizer` in a loop to listen for the phrase. No native code, but it uses the recogniser continuously (battery, the system beep, privacy). Rejected.

## Design

**Feature and gate.** `AssistantFeature` gains `WakeWord`. Switch `wakeWordOn`; requirement = KATTAPPA holds the assistant role **and** the microphone permission **and** (Android 13+) the notification permission **and** the model is on the phone and verified. The same `FeatureGate` guards every entry point.

**Setup is a guided sequence, one step at a time, re-checked after each return** (like Phase 4's pending flow): microphone permission → notification permission → choose KATTAPPA as the digital assistant (system screen) → download the model (progress shown, cancellable, SHA-256 checked, deleted if wrong) → ask for the battery-optimisation exemption (offered, not required). The switch turns on only when every required step is met.

**Detection pipeline (`:voice`).** `AudioSource` (an `AudioRecord`, 16 kHz mono, `VOICE_RECOGNITION`) → fixed chunks → `KeywordDetector` (wraps sherpa-onnx `KeywordSpotter`; an interface so everything else is unit-tested with a fake) → `WakeWordListener`, which applies a cooldown (a second detection within 3 s is ignored), counts detections, and calls `onDetected(phrase)`. The phrases list and the sensitivity (threshold and boost per level) are read at start; changing them restarts the detector. Phrases are validated by creating a stream: a phrase the model cannot tokenise is rejected with a message.

**Microphone arbitration (`MicArbiter`).** One owner at a time. `ConversationController` asks the arbiter to pause the wake word before it opens the recogniser and resumes it when the conversation ends. The listener also pauses during calls and VoIP (audio mode) and when Android silences its recording because another app took the microphone, and retries every few seconds. All states are covered by tests with a fake clock and fake audio source.

**Service.** `WakeWordService` is a foreground service of type `microphone` with a persistent notification ("KATTAPPA is listening for “Hey Kattappa”") and a Stop action. A `FeatureResync` step starts it only while the feature is enabled **and KATTAPPA is visible** (on Home resume), and stops it the moment the feature is disabled. If it is killed it comes back the next time Home shows. Nothing runs, and nothing is posted, while off.

**Opening KATTAPPA after a detection.** If KATTAPPA is already in the foreground the detection goes straight to Home as a Listen request. Otherwise the service asks the running `VoiceInteractionService` to `showSession` (it registers itself when ready); the session asks `AssistRouter`, which now takes the trigger (`PowerButton` or `WakeWord`) and checks that trigger's own gate, then starts the overlay.

**The overlay (`AssistantOverlayActivity`).** A transparent-themed activity with `showWhenLocked` and `turnScreenOn`, hosting the same core and subtitles as Home, starting to listen at once. It finishes itself a couple of seconds after the conversation goes idle, or on back. It never offers settings or navigation.

**Locked phone.** The engine learns about the lock for every command: while the phone is locked, only time/date, weather, flashlight, volume, alarm, timer, language change, cancel, yes/no answers to its own question, and "check for updates" run; everything else answers "Please unlock your phone first" and does nothing. (The spec's "unlock, then continue the same action" via `requestDismissKeyguard` needs an activity round trip and is deferred; stopping with a clear message is the safe version.) Calendar, notifications and the briefing already follow this.

**Home.** Capabilities become live: the wake-word and power-button hints follow the gate (this also fixes a Phase 4 minor).

**Measurement.** A debug-only "Wake word diagnostics" panel shows service running, microphone owner, detections since start, the last detection time, and lets the owner trigger a test. `docs/phase5a-device-check.md` lists how to measure detection rate, false triggers per hour with the TV on, and battery per hour.

## Build order

1. Feature, settings, gate, phrases, live capabilities.
2. Lock policy in the engine.
3. sherpa-onnx integration: native libraries, vendored Kotlin API, `KeywordDetector`; an emulator test that runs the real model on a generated "Hey Kattappa" recording.
4. Model store: download, verify, extract, delete.
5. `WakeWordListener` and `AudioSource`, with cooldown and sensitivity.
6. `MicArbiter` and its use in `ConversationController`.
7. `WakeWordService`, notification, start/stop sync.
8. Detection to overlay: router triggers, session registry, `AssistantOverlayActivity`.
9. Settings: wake-word panel and guided setup, sensitivity, phrases, model progress.
10. Diagnostics, version 0.5.0, docs and licences, measurements, review.

## Left to the builder

Chunk size and ring-buffer length; the exact threshold and boost numbers per sensitivity level (start from the model's defaults, finish on the phone); layout of the panel; notification channel details.

## Calls made without asking (check these)

- The model is downloaded on enable, not bundled (licence reasons above).
- Wake word is English-only.
- Locked-phone sensitive actions say "unlock first" rather than unlock-and-continue.
- The overlay hosts the same Home screen content rather than a new design.

## Amendments found while building (Task 3)

- **Phrases are spelled several ways.** A made-up word is heard differently by each listener (the model hears the synthetic voices saying "Kattappa" as CATAPA, KATAPA, "KATH EVER"...), so every phrase is registered under several spellings that share one label (`PhraseVariants`), and phrases are tokenised in Kotlin and checked against the model's token list because the native spotter aborts the whole app on an unknown token.
- **"Teach it my pronunciation" is part of 5a** (owner decision): the owner says the phrase three times in Settings; the model's own transcription (the same model files run as an ordinary recogniser) is stored as additional spellings. Audio stays in memory, nothing is saved.
- **Native libraries are fetched, not committed** (`tools/fetch-sherpa.sh`, pinned version and SHA-256).
