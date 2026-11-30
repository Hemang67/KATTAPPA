# Phase 5b device check

Status: **emulator checks done 2026-11-30; phone check pending.**

Phase 5b adds **"Only my voice"** (a check on the wake word, off by default) and an **optional lock-screen wallpaper**. The voice check can only be judged with your real voice on the Nothing Phone (2a); everything marked "phone" needs it.

## The rule being tested

| While "Only my voice" is off… | Expected |
|---|---|
| Wake word | Anyone saying "Hey Kattappa" / "Kattappa" starts KATTAPPA, exactly as in 0.5.0 |
| Storage and background | No speaker model downloaded, no voice print file, no extra audio kept in memory |
| Wallpaper | Never changed unless you press the button |

## Setup (phone)

Needs the wake word already on (Settings › Wake word). Then turn **Only my voice** on. It walks you through:

| # | Step | Expected |
|---|---|---|
| 1 | Without the wake word on | "Turn on the wake word first, then Only my voice." The switch stays off |
| 2 | Voice model | A progress bar (about 26 MB) with **Cancel**. A cut-short or wrong file is discarded. Cancel leaves the switch off |
| 3 | Five recordings of "Hey Kattappa" | "Say “Hey Kattappa” now (1 of 5)…". A too-quiet or too-loud one is refused with a hint and that round is repeated |
| done | | The switch turns on; strictness and **Re-enrol / Delete my voice** appear |

## Does it know you? (phone)

Quiet room, phone on a table 1 m away. Say the phrase 10 times each, with a pause between. Use the debug panel's "Accepted / turned away" counts and "Last voice score".

| # | Who / what | Expected | Result |
|---|---|---|---|
| 1 | You, normal voice, strictness Medium | Starts listening | _/10 |
| 2 | You, with a cold or whispering | Starts, or is turned away (note which) | _/10 |
| 3 | Someone else (family) | Ignored silently: no sound, no overlay | _/10 turned away |
| 4 | A video or TV saying the phrase | Ignored | _/10 turned away |
| 5 | A recording of **your** voice | Probably accepted: this is **not a lock** | |
| 6 | Same checks at Low and at High | Low accepts more, High less | |
| 7 | Tap the core / power button | Always works, whatever the voice check says | |

If it misses you often, try **Low**, or **Re-enrol** in the place and way you normally speak. If strangers get in, try **High**. Note the "Last voice score" for you and for others at each setting: those numbers decide the final thresholds (now Low 0.30 / Medium 0.40 / High 0.50).

## When something goes missing (phone)

| Check | Expected |
|---|---|
| Delete my voice | The switch reads off with "your voice is not enrolled"; anyone can wake KATTAPPA; Re-enrol brings it back by itself |
| Delete the wake-word model while Only my voice is on | The wake word goes off first; the voice check says the wake word is off |
| Turn the switch off mid-setup | The download/enrolment stops at once; nothing is saved |
| Take the microphone away during a recording | A message; no print is saved |

## Lock-screen wallpaper (phone)

Settings › Lock-screen wallpaper.

| # | Check | Expected |
|---|---|---|
| 1 | Install or update | The lock screen is **not** changed |
| 2 | Press "Set HUD lock-screen wallpaper" | "The HUD wallpaper is now on your lock screen." The lock screen shows the artwork with the system clock clear of the emblem; the home screen is unchanged |
| 3 | Press "Remove" | "The lock screen is back to the phone's default picture." (Your earlier picture is **not** restored: Android cannot read it back) |
| 4 | If Nothing OS refuses | A plain sentence, no crash |

## Battery (phone)

One idle hour with Only my voice **on** versus **off** (wake word on in both). The check costs nothing between detections; expect no visible difference beyond the ~3 s audio window being kept in memory.

## Emulator results

| Check | Result |
|---|---|
| Real speaker model on the emulator (instrumented `SherpaSpeakerVerifierTest`, 5 tests) | Pass: enrolled from one synthetic voice, the same voice's other recording scored **0.84** and was accepted; the other voice scored **0.25** and was rejected at Medium (gap +0.59); the embedding length is stable; a closed embedder returns nothing instead of crashing |
| Real Android Keystore (instrumented `KeystoreCipherTest`, 4 tests) | Pass after a fix: the Keystore rejects a nonce chosen by the app, which would have crashed saving the voice print on a phone; the cipher now chooses it. Wrong key and tampered data fail closed |
| Models measured before choosing (real speakers, 2 s windows, gap between same-voice minimum and other-voice maximum) | 3D-Speaker ERes2Net (English): +0.31 (chosen, Apache-2.0 model card); 3D-Speaker CAM++: +0.24; NeMo TitaNet-small: +0.17; WeSpeaker CAM++: +0.14; WeSpeaker ResNet34: -0.10 |
| Voice check off: no speaker model, no print file, no ring audio | Pass (unit-tested: the listener allocates no ring buffer without a verifier). On a fresh debug install `dumpsys` shows no wake-word service and no KATTAPPA notification, and the app's private folder holds no print or model file (`docs/screenshots/phase5b/01-wake-word-and-wallpaper-off.png`) |
| Settings › Lock-screen wallpaper | Pass: pressing "Set HUD lock-screen wallpaper" on the emulator says "The HUD wallpaper is now on your lock screen." (`04-wallpaper-applied-status.png`). The first screenshot showed the Remove button squeezed into a thin strip beside the long label; the two buttons are now stacked (`02-wallpaper-panel.png`). The lock screen itself could not be captured (the emulator ignored the power key); the artwork is covered by pixel tests (navy corners, cyan emblem, clock area clear) |
| Version | Pass: 0.6.0 in Updates and About; debug panel shows "Voice check: off" (`03-developer-voice-check.png`) |
| Signed release build | Pass: pinned key (`f76e8492…0bf2`), versionCode 600, native libraries 16 KB aligned, `SET_WALLPAPER` present, APK 31.76 MB (0.5.0: 31.71 MB; the speaker model is downloaded, not bundled) |

## What could not be checked here

- How well it recognises **your** real voice through the phone's microphone, and false accepts for family and TV.
- The 26 MB model download from GitHub on the phone, and the five-recording enrolment through the real microphone.
- Nothing OS's handling of the lock-screen wallpaper.
