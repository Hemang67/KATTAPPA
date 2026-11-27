# Phase 4 design: the assistant features, all opt-in

Date: 2026-11-27. Approved by the owner in conversation the same day.
Builds on the main design (`2026-11-25-kattappa-design.md`, sections 6 to 9). Where this document differs, this document wins.

## Intent

Phase 3 made KATTAPPA act on commands. Phase 4 adds five things that read or watch something on the phone: the power-button assistant, notification reading, calendar, weather and a morning briefing.

The owner's rule: **each feature exists only if the owner set it up and turned it on.** While it is off, nothing runs, nothing is read or fetched, and no permission is requested.

## Goals

- Five independent switches in Settings › Assistant features, all off by default.
- Turning a switch on walks the owner through exactly what that feature needs, then enables it.
- A switch always shows the real state: a revoked permission or a dropped role shows as off.
- A feature that is off is silent and inert, and KATTAPPA says so when asked for it.
- Every spoken and written reply works in English, Hindi and Gujarati, like the rest of the app.

## Non-goals

- The wake word, "Only my voice" and the lock-screen wallpaper (Phase 5).
- Reminders created by KATTAPPA ("reminders" means calendar events and their reminders).
- Replying to notifications, or opening them.
- Weather beyond today and the next hours (no weekly forecast, no alerts).

## Anti-goals (a failure even if it technically works)

- Asking for a permission before the owner turned the feature on.
- A background job, listener or foreground service running while its switch is off.
- A switch that says "on" while the permission or role is missing.
- Notification text written to disk or logs, or read aloud on a locked phone.
- Saying a briefing or a weather answer that was not actually fetched.

## Constraints

- Local-first, no paid API keys. Weather uses Open-Meteo (free, no key).
- The default-assistant role cannot be requested with a dialog; the owner is sent to the system's default-apps screen. A sideloaded app also needs "Allow restricted settings" before notification access.
- Nothing OS (Nothing Phone (2a)) may treat the assistant role differently; verify on the phone. Fallback: an `ACTION_ASSIST` activity.
- Notification text stays in memory only (the last 50 non-ongoing, non-silent, not KATTAPPA's own). Details are spoken only when the phone is unlocked.
- Android 12 to 17 (minSdk 31), version-checked APIs only, lint at 0 errors.

## Approaches considered

1. **One shared "assistant features" settings model with a per-feature gate (chosen).** Each feature has a small object that knows its requirement (permission, special access or role), reads the real state, and exposes `enabled = switchOn && requirementMet`. The engine and the background jobs ask the gate before doing anything. One place enforces the owner's rule.
2. Each feature guards itself ad hoc. Simpler to start, but the "off means inert" rule would be re-implemented five times and drift.
3. Ask for everything in setup and enable all by default (the original spec). Rejected: it contradicts the owner's rule.

## Design

**Settings.** A new section "Assistant features" with five switches:

| Switch | Requirement checked | What turning it on does |
|---|---|---|
| Weather | A saved location (one coarse reading, or a typed city) | Asks for location only if the owner chooses "use my location" |
| Calendar | `READ_CALENDAR` | Requests it |
| Morning briefing | `POST_NOTIFICATIONS` (Android 13+) | Requests it; asks for time and which sources (date and weather, calendar, notifications); a separate "speak it aloud" switch, off until the owner turns it on |
| Notification reading | Notification access (special) and "Allow restricted settings" if the system says so | Sends the owner to the right system screens, then confirms the real state on return |
| Power-button assistant | KATTAPPA holds the digital-assistant role | Sends the owner to the default-apps screen, with Nothing OS's power-button setting explained |

Each switch is on only when its stored choice is on **and** its requirement is met right now.

**Setup.** One optional "Extras" step that explains the features and points to Settings. It requests nothing.

**When a feature is off.** The engine answers in the owner's language, for example "Weather is off. You can turn it on in Settings.", with no fetch, no listener and no permission dialog.

**Engine commands.** WEATHER, READ_NOTIFICATIONS, CALENDAR (today's events) and MORNING_BRIEF join the command set in the three languages. Each checks its gate first. The briefing speaks only the sources that are both selected and enabled; a source that cannot run is skipped and named ("I skipped your calendar, it is off").

**Morning briefing schedule.** A WorkManager one-time job (a few minutes of drift is fine), scheduled only while the briefing switch is on and cancelled the moment it goes off. At its time it prepares the data and posts "Good morning, your briefing is ready". Auto-speak, if the owner turned it on, speaks on the first Home display after that time when the ringer is normal and no call is active; otherwise it shows the text.

**Notifications.** A `NotificationListenerService` that does nothing unless the notification-reading switch is on; the held list is cleared when it goes off or access is lost.

**Weather.** Open-Meteo client with a one-hour cache and WMO weather codes mapped to English, Hindi and Gujarati phrases. If the fetch fails, KATTAPPA says it could not reach the weather service; it never speaks stale data as fresh.

**Assistant role.** A `VoiceInteractionService` and session, so holding the power button opens KATTAPPA, including over the lock screen. Sensitive actions still need unlock.

## Build order

1. The gate model and the Assistant features section in Settings (switches and states).
2. Weather (client, phrases, command, switch).
3. Calendar (reader, command, switch).
4. Morning briefing (assembly, schedule, notification, auto-speak switch).
5. Notification reading (listener, command, switch).
6. Power-button assistant (service, role flow).
7. Version 0.4.0, changelog, `docs/phase4-device-check.md`, tests, lint, release build, emulator check.

## Left to the builder

- Exact wording of the Hindi and Gujarati replies (drafts go into the wording review, as in Phase 3).
- Layout of the five switches and their setup sheets, in the existing HUD style.
- WorkManager constraints and the choice of coarse-location API.
- Name and layout of the gate classes.

## Calls made without asking (check these)

- Briefing auto-speak is **off** until turned on (the main spec had it on by default).
- Setup asks for nothing from these features.
- Build order as in the list above.
