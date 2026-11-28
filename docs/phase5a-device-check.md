# Phase 5a device check

Status: **emulator checks done 2026-11-28 (Android 15 image); phone check pending.**

Phase 5a adds the wake word ("Hey Kattappa" / "Kattappa"), a listening overlay that also appears over the lock screen, one-microphone-owner-at-a-time, and the locked-phone safety rules. **The wake word is off until you turn it on** in Settings › Assistant features › Wake word. This guide checks that it works when on, that it is silent when off, and measures how well it hears you.

The wake word is only measurable on a real phone with your real voice. Everything below marked "phone" needs the Nothing Phone (2a).

## The rule being tested

| While the wake word is off… | Expected |
|---|---|
| Background | No KATTAPPA foreground service (`adb shell dumpsys activity services com.kattappa.assistant` shows no `WakeWordService`), no "listening" notification, no microphone use |
| Setup | Nothing is downloaded and no permission is asked before you turn the switch on |
| Saying "Hey Kattappa" | Nothing happens |
| Home hint | "Tap the core to speak" (no mention of the wake word) |

## Setup walk (phone)

Turn **Wake word** on. It walks you through, one step at a time, coming back to Settings after each:

| # | Step | Expected |
|---|---|---|
| 1 | Microphone | Android's permission dialog; **Deny** ends the walk and the switch stays off |
| 2 | Notifications | Android's permission dialog (Android 13+) |
| 3 | Digital assistant | Android's "Default digital assistant app" screen; choose KATTAPPA. Coming back without choosing ends the walk, switch off |
| 4 | Model | A progress bar (about 17 MB) with **Cancel**. A wrong or cut-short file is discarded and says so. Cancel leaves the switch off |
| done | | The switch turns on; a "KATTAPPA is listening for “Hey Kattappa”" notification with a **Turn off** button appears (only while KATTAPPA is open or has been opened) |

Optional afterwards: "Allow background running" (battery optimisation).

## Does it hear you? (phone)

Do each in a quiet room, phone on a table 1 m away, normal voice. Say it 10 times, with a pause between.

| # | Check | Expected | Result |
|---|---|---|---|
| 1 | "Hey Kattappa" with KATTAPPA open | Core starts listening | _/10 |
| 2 | "Kattappa" alone, KATTAPPA open | Core starts listening | _/10 |
| 3 | In another app (e.g. Chrome) | The overlay appears over it and listens | _/10 |
| 4 | Screen off, phone locked | The screen turns on and the overlay listens | _/10 |
| 5 | Locked, then "what time is it" | Answers the time | |
| 6 | Locked, then "open WhatsApp" / "call Papa" | "Please unlock your phone first…" and nothing opens | |
| 7 | Locked, hold the power button (Power-button assistant on) | The overlay appears over the lock screen | |

If it misses you: Settings › Wake word › **Teach** the phrase (three tries), or raise **Sensitivity**. Record the counts before and after.

## False triggers and battery (phone)

| Check | How | Result |
|---|---|---|
| False triggers with the TV on | Normal TV/YouTube speech for 1 hour, phone nearby, wake word on, Medium | _ per hour |
| Same at Low / High | Repeat | Low _ / High _ per hour |
| Battery | Settings › Battery, one idle hour with the wake word on vs off | _ % per hour on, _ % off |
| Cooldown | Repeat the phrase twice within 3 s | Second one ignored |

## Microphone hand-off (phone)

| Check | Expected |
|---|---|
| Tap the core and talk | The wake word pauses (no double listening); it resumes after KATTAPPA finishes |
| Receive or place a phone call | The wake word lets go of the microphone; it comes back about 3 s after the call |
| Record a voice note in another app | The wake word lets go; it retries every few seconds and resumes afterwards |
| Turn the switch off, or tap **Turn off** in the notification | The notification disappears and `dumpsys activity services` shows no `WakeWordService` at once |
| Delete the model | The switch turns off; the notification disappears |
| Take the assistant role away in Android settings | The switch reads off the next time Settings or Home is shown |
| Kill KATTAPPA from Recents, wait | The service does not come back by itself; it comes back the next time KATTAPPA is shown |

## Teach it my pronunciation (phone)

Settings › Wake word › **Teach** next to a phrase. Say the phrase when it says "now" (three times). Expected: each try shows what the model heard ("1. heard “cut a pa”"); the usable ones show under the phrase as "Learned from you"; **Forget learned pronunciations** removes them. Compare the "Does it hear you?" counts before and after.

## What I could not check without the phone

- Whether Android lets the wake-word service start the overlay through the assistant session while KATTAPPA is in the background, and from the lock screen (the Phase 4 power-button path was never run on a phone either).
- Whether Nothing OS keeps the microphone service alive with the screen off for long periods.
- Detection rate and false triggers with a real voice and room noise.

## Emulator results

| Check | Result |
|---|---|
| Native detector on the emulator against recorded speech (instrumented `SherpaKeywordDetectorTest`, 9 tests) | Pass: both synthetic voices detected for "Hey Kattappa" and "Kattappa"; another sentence and silence never trigger at any sensitivity; the teach round trip (model transcribes a recording, the spelling is learned, the detector then finds it) passes |
| Fresh debug install, wake word off: `dumpsys activity services`, `dumpsys notification`, `dumpsys jobscheduler` | Pass: no KATTAPPA service, no KATTAPPA notification, no scheduled job |
| Settings › Wake word on a fresh install | Pass: switch off, explains the four steps, says nothing is downloaded until finished (`docs/screenshots/phase5a/02-wake-word-off.png`) |
| Developer panel (debug build) | Pass: service not running, microphone not in use, 0 detections, simulate button (`03-developer-diagnostics.png`) |
| Version | Pass: 0.5.0 in Updates and About |
| Signed release build | Pass: signed with the pinned key (`f76e8492…0bf2`), versionCode 500, native libraries 16 KB aligned. APK size 31.7 MB (was 3.8 MB in 0.4.0): the sherpa-onnx and ONNX Runtime libraries are stored uncompressed |

Not checkable on the emulator: the microphone path itself, the assistant-session overlay from the background and over a lock screen, the setup walk through real Android dialogs, and the 17 MB model download. They are covered by unit tests and by the phone checks above.
