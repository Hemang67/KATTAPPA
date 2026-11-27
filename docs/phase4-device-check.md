# Phase 4 device check

Status: **emulator check pending (see the results section when filled in); phone check pending.**

Phase 4 adds five features. **Every one of them is off until you turn it on in Settings › Assistant features**, asks for its permission only at that moment, and does nothing while off. This guide checks both halves: they work when on, and they are really silent when off.

Typing works for every command below: long-press the core, type, send.

## The rule being tested

| While a feature is off… | Expected |
|---|---|
| Asking for it | A plain answer: "Weather is off. You can turn it on in Settings." (in your language), with no network request, no permission dialog and no data read |
| Background | No scheduled job (briefing), no notification recording, no assistant action on the power button |
| Setup (first run) | The new **Extras** step only explains; it asks for nothing |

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
| 23 | Hold the power button (also: Settings › Special features › Press and hold power button › Digital assistant) | KATTAPPA opens and starts listening, also over the lock screen | |
| 24 | Switch the feature off in KATTAPPA but leave KATTAPPA as the assistant in Android, hold the power button | **Nothing visible happens** | |
| 25 | Everything off: `adb shell dumpsys notification` and `dumpsys jobscheduler` | No KATTAPPA listener bound, no briefing job | |

## Wording to review

The Hindi and Gujarati replies are drafts. The full list is in `docs/phase4-wording-review.md`.

## Known limits

- The weather's "My location" is a single coarse reading with the name "My location" (no reverse lookup); type a city for a named place.
- WorkManager may run the briefing job a few minutes late.
- The power-button path uses Android's assistant role; Nothing OS behaviour is exactly what check 22–23 verifies.
