# KATTAPPA

**One button. One voice. Complete assistance.**

KATTAPPA is a voice-first Android home screen. The home screen is a single glowing core: you tap it (or, later, say "Hey Kattappa") and talk to it in English, Hindi or Gujarati. It opens apps, prepares calls and messages, reads your notifications and gives a morning briefing. It works on the phone wherever Android allows, and needs no paid API keys.

It is a personal project, installed from this repository's GitHub Releases, and it updates itself from them.

## Status

| Phase | What | State |
|---|---|---|
| 1 | Foundation: HUD design, launcher, settings, first-run setup, self-updater, release pipeline | Built; checked on the emulator |
| 2 | Voice: speech recognition and spoken replies (EN/HI/GU) | Built and unit-tested; on-phone check pending |
| 3 | Phone actions: apps, contacts, calls, SMS/WhatsApp/Telegram handoff | Built and unit-tested; on-phone check pending |
| 4 | Assistant: power-button activation, notifications, calendar, weather, morning briefing (each opt-in, off by default) | Built and unit-tested; on-phone check pending |
| 5 | "Hey Kattappa" wake word, "Only my voice", lock-screen wallpaper | Built and unit-tested; on-phone check pending |
| 6 | First public release (v1.0.0) | Released; see the changelog |

KATTAPPA listens, understands and acts in English, Hindi and Gujarati: open apps, call, message (WhatsApp, WhatsApp Business, Telegram, SMS), search, flashlight, volume, alarms and timers, the time and date. It never sends a message for you (you tap send), opens the dialler for calls unless you turn on direct calling, reads back any number you say, and tells you plainly when something didn't work. Phase 4 adds weather, today's calendar, reading your latest messages, a morning briefing and a power-button shortcut. **All five are off until you turn them on** in Settings › Assistant features; each asks for its permission only then and does nothing while off. Notification text lives in memory only. Phase 5a adds an opt-in wake word ("Hey Kattappa"), a listening overlay that also works over the lock screen, and safe-while-locked rules. Phase 5b adds an optional "Only my voice" check on the wake word (off by default) and an optional HUD lock-screen wallpaper. Long-press the core to type instead of speaking.

## Install

1. Download `kattappa-X.Y.Z.apk` from the latest [release](../../releases/latest) on the phone and open it.
2. Allow your browser or file manager to install apps when Android asks.
3. Follow KATTAPPA's setup. To get updates later, allow "Install unknown apps" for KATTAPPA when setup asks.

Android 12 or newer is required. Updates are installed only if they are signed with KATTAPPA's release key.

## Build

Requirements: JDK 17 or 21, bash, curl, and the Android SDK with platform 37.2. The Gradle wrapper downloads Gradle 9.8.1.

The wake-word libraries (sherpa-onnx, pinned and checksum-verified) are not stored in git. Fetch them once before the first build:

```bash
bash tools/fetch-sherpa.sh
```

Then:

```bash
./gradlew testDebugUnitTest :core:common:test :domain:test   # all unit tests
./gradlew lintDebug                                          # lint
./gradlew assembleDebug                                      # app/build/outputs/apk/debug/
./gradlew assembleRelease                                    # needs the release key, see docs/release.md
```

Debug builds install alongside a release build as `com.kattappa.assistant.debug`.

## Release signing — read this

Every release must be signed with the same key, or phones cannot update.

- The key lives **outside** this repository (`D:\Hemang\Docs\Mine\Keys\KATTAPPA\kattappa-release.jks` on the build PC), and its password is in the git-ignored `keystore.properties`.
- **Back up both somewhere off the PC.** If the key is lost, installed copies can never be updated again; they would have to be uninstalled, losing their settings.
- Never commit the key, its password or `keystore.properties`.

How to publish a release: [docs/release.md](docs/release.md).

## Project layout

| Module | Purpose |
|---|---|
| `app` | Application, launcher activity, navigation, dependency wiring |
| `core/common` | Languages, messaging apps, dispatchers (pure Kotlin) |
| `core/data` | Settings storage (DataStore) |
| `core/designsystem` | HUD theme, fonts, the core, waveform and panels |
| `domain` | Assistant engine contract (pure Kotlin) |
| `integration` | Real system state: roles, permissions, installed apps |
| `updater` | GitHub Releases check, download, verification, install |
| `feature/launcher`, `feature/settings`, `feature/onboarding` | Screens |

Design and plans: [`docs/superpowers/specs`](docs/superpowers/specs) and [`docs/superpowers/plans`](docs/superpowers/plans).

## Privacy

- No analytics, no crash reporting and no backups to Google.
- Phase 1 talks to one service: GitHub, to check for and download updates.
- The wake word, if you turn it on, downloads its listening model once from the sherpa-onnx GitHub release; after that it works with no network. Microphone audio is processed in memory on the phone and never stored or sent.
- "Only my voice", if you turn it on, downloads a small speaker model once from the sherpa-onnx GitHub release. Your voice print is stored encrypted on the phone and never leaves it; no audio is saved or sent.
- Later phases add only what the design lists: weather from Open-Meteo, and Google's online speech recognition for a language only if you allow it.

## Licences

Fonts: Orbitron and Exo 2 under the SIL Open Font License 1.1 (texts in `core/designsystem/src/main/assets/licenses`). Libraries: AndroidX, Kotlin, Dagger/Hilt and OkHttp under the Apache License 2.0. The wake word uses sherpa-onnx (Apache License 2.0) and ONNX Runtime (MIT), see `voice/NOTICE`. **Its listening model is not part of KATTAPPA**: it is downloaded from the sherpa-onnx project when you turn the wake word on. The model's own card says Apache License 2.0, but the project has not answered whether the speech data it was trained on (GigaSpeech) restricts models made from it, so it is not redistributed here. "Only my voice" uses the 3D-Speaker ERes2Net speaker model (Alibaba / ModelScope; the model card and toolkit state Apache License 2.0). It is downloaded when you turn the option on and is not part of KATTAPPA; its training data (VoxCeleb) is research-licensed, so the weights are not redistributed here. The app's "Open-source licences" screen lists all of this too.
