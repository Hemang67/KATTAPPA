# Phase 6c device check

Status: **emulator checks done 2026-12-01 (Android 15); phone check pending.**

Phase 6c adds a "Phone lock" switch (an accessibility service that only presses Android's lock, screenshot, notification-panel and quick-settings buttons), voice commands for everyday phone controls, and locking the phone by double-tapping the home screen.

## Emulator results (Android 15, google_apis)

| Check | Result |
|---|---|
| The accessibility service, once switched on, is bound with `capabilities=0` and no event types | Yes (`dumpsys accessibility`): it cannot read the screen |
| Settings shows a **Phone lock** switch that stays off until the service is on in Android | Yes (unit-tested walk; the switch turned on once the service was enabled) |
| Two quick taps on the home screen | The screen locked (`mWakefulness=Asleep`) |
| One tap | Nothing |

## Phone (Nothing Phone (2a)): to do

| # | Step | Expected | Result |
|---|---|---|---|
| 1 | Settings, switch **Phone lock** on | Android's Accessibility screen opens; after switching KATTAPPA on and coming back, the switch is on. If KATTAPPA is greyed out: App info, three dots, Allow restricted settings | |
| 2 | Say "lock my phone" | The screen locks. With Phone lock off, KATTAPPA says it is off | |
| 3 | Double-tap the home screen | The phone locks. Fingerprint or PIN unlock works as before | |
| 4 | "Brightness up" / "down" / "maximum" / "minimum" | The first time, Android's "Modify system settings" screen opens; allow KATTAPPA and ask again. Then the brightness moves in 20% steps | |
| 5 | Play music, then "pause", "play", "next song", "previous song" | The music app obeys | |
| 6 | "Battery level" | "Battery is at N percent." | |
| 7 | "Take a screenshot", "open quick settings", "show notifications" | Each happens (needs Phone lock on) | |
| 8 | "Turn on hotspot", "airplane mode", "turn on NFC", "location settings", "turn off wifi", "turn on bluetooth" | The matching Settings screen opens and KATTAPPA says "Opening ... settings." It never says the thing is on | |
| 9 | With the phone locked, say "brightness up" or "battery level" | Works. "Take a screenshot" or any Settings screen says to unlock first | |
| 10 | "Notification brief" | Reads your notifications loudly; "today's briefing" reads the weather and calendar | |
