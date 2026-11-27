# Phase 4 device check

Status: **emulator check done 2026-11-28 (Pixel 5 image, Android 15); phone check pending.**

Phase 4 adds five features. **Every one of them is off until you turn it on in Settings › Assistant features**, asks for its permission only at that moment, and does nothing while off. This guide checks both halves: they work when on, and they are really silent when off.

Typing works for every command below: long-press the core, type, send.

## The rule being tested

| While a feature is off… | Expected |
|---|---|
| Asking for it | A plain answer: "Weather is off. You can turn it on in Settings." (in your language), with no network request, no permission dialog and no data read |
| Background | No scheduled job (briefing), no notification recording, no assistant action on the power button |
| Setup (first run) | The new **Extras** step only explains; it asks for nothing |

## Emulator results (typed commands)

| Check | Result |
|---|---|
| Fresh install: setup has 10 steps; the new Extras step explains the features and asks for nothing | Pass: `docs/screenshots/phase4/01-setup-extras.png` |
| `what is the weather` with Weather off | Pass: "Weather is off. You can turn it on in Settings." with no permission dialog (`02-weather-off.png`) |
| Settings › Assistant features on a fresh install | Pass: all five switches off (`03-settings-features-off.png`) |
| Turning Calendar on | Pass: Android's calendar permission dialog appears and the switch stays off until Allow (`04-calendar-asks-permission.png`), then reads on (`05-calendar-on.png`) |
| `what is on my calendar` with Calendar on | Pass: "You have nothing scheduled today." (`06-calendar-today.png`) |
| Calendar permission revoked with `adb shell pm revoke`, ask again | Pass: "Calendar is off. You can turn it on in Settings." (`07-calendar-revoked.png`) |
| Everything off: background state | Pass: `dumpsys jobscheduler` shows no briefing job, `dumpsys notification` shows no bound KATTAPPA listener, the assistant role holder is still Google |

Not checkable here (no network for Open-Meteo, no real notifications, and the System UI on this emulator image freezes often): live weather, notification reading, the scheduled briefing and the power-button session. They are covered by unit tests and by the phone checks below.

## Emulator or phone (typed commands)

| # | Check | Expected |
|---|---|---|
| 1 | Fresh install: Settings › Assistant features | Five panels, every switch **off**; none shows "needs permission" |
| 2 | `what's the weather` (weather off) | "Weather is off…"; no permission dialog |
| 3 | Turn Weather on, type `Pune`, Search, pick a result | The switch turns on and shows the place |
| 4 | `what's the weather` | Spoken report (needs network); with Wi-Fi/data off: "I couldn't reach the weather service" and **no forecast** is spoken |
| 5 | Turn Weather off, ask again | "Weather is off…" at once |
| 6 | Weather: "Use my location" | Asks for location once; saves "My location"; denying it saves nothing |
| 7 | `what's on my calendar` (calendar off) | "Calendar is off…" |
| 8 | Turn Calendar on → allow the calendar permission → add an event on the phone → ask again | Events are read with times; an all-day event says "all day" |
| 9 | Calendar on, then revoke the permission in Android's App info, return to KATTAPPA | The Calendar switch now reads **off** and the command says it is off |
| 10 | Lock the phone, `what's on my calendar` (use the assistant/voice on the lock screen if possible) | "Please unlock your phone first" and nothing read |

## Nothing Phone (2a)

| # | Check | Expected | Result |
|---|---|---|---|
| 11 | Notification reading: turn on | Opens Android's Notification access; if KATTAPPA is greyed out, App info › ⋮ › Allow restricted settings, then back and switch it on; KATTAPPA's switch turns on when you return | |
| 12 | Get a WhatsApp message; say "what messages arrived" | "You have 1 notification, from WhatsApp." | |
| 13 | "Read Harsh's message" (a contact who messaged) | Reads their latest texts, oldest first | |
| 14 | Ongoing/silent notifications (music player, a muted chat) | Not counted or read | |
| 15 | Turn Notification reading off, ask again | "Notification reading is off…"; nothing remembered (ask with it on again: the old messages are gone) | |
| 16 | Morning briefing: turn on | Asks for notification permission (Android 13+), then shows time 08:00, three source checkboxes and "Speak it aloud" (off) | |
| 17 | Set the time two minutes ahead, wait | A "Good morning, your briefing is ready ▶" notification; tapping it opens KATTAPPA and shows (and speaks, if the ringer is normal) the briefing | |
| 18 | Briefing with the phone locked | Date and weather only; calendar and notifications are named as skipped "because your phone is locked" | |
| 19 | Untick all sources | The briefing is just the date; the panel says "date only" | |
| 20 | Turn "Speak it aloud" on; put the phone on silent; open KATTAPPA after the time | The text is shown, nothing is spoken; with the ringer normal it speaks once, not again the same day | |
| 21 | Turn the briefing off | No more notification at the time (check `adb shell dumpsys jobscheduler \| findstr kattappa` shows no briefing job) | |
| 22 | Power-button assistant: turn on | Opens Android's "Default digital assistant app"; choose KATTAPPA. **If KATTAPPA is not in the list, tell me: the fallback is an `ACTION_ASSIST` activity** | |
| 23 | Hold the power button (also: Settings › Special features › Press and hold power button › Digital assistant) | KATTAPPA opens and starts listening **on an unlocked phone**. Over the lock screen it does not yet (known deviation, Phase 5) | |
| 24 | Switch the feature off in KATTAPPA but leave KATTAPPA as the assistant in Android, hold the power button | **Nothing visible happens** | |
| 24b | After choosing KATTAPPA as the digital assistant, run `adb shell settings get secure voice_recognition_service` and note it, then tap the core and speak (also try another app's voice typing) | The value is still the usual Google recogniser, and speech recognition still works everywhere. If it changed to KATTAPPA, tell me | |
| 24c | Briefing on a cold process: set the time two minutes ahead, then force-stop KATTAPPA from App info and wait | The notification still arrives (the pending job survives a restart) | |
| 24d | Briefing: revoke the notification permission in App info, then allow it again, then open KATTAPPA | The Morning briefing switch is on and the job is scheduled again (no process restart needed) | |
| 24e | Notification reading: leave Android's notification access on, switch KATTAPPA's switch off, then ask | "Notification reading is off"; nothing was read meanwhile. Switch it on again with the shade full: "what messages arrived" counts what is already there | |
| 25 | Everything off: `adb shell dumpsys notification` and `dumpsys jobscheduler` | No KATTAPPA listener bound, no briefing job | |

## Wording to review

The Hindi and Gujarati replies are drafts. The full list is in `docs/phase4-wording-review.md`.

## Known limits

- The weather's "My location" is a single coarse reading with the name "My location" (no reverse lookup); type a city for a named place.
- WorkManager may run the briefing job a few minutes late.
- The power-button path uses Android's assistant role; Nothing OS behaviour is exactly what check 22–23 verifies.
