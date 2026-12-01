# Phase 6b device check

Status: **emulator checks done 2026-12-01 (Android 15); phone check pending.**

Phase 6b gives Home seven animated themes chosen in Settings, the Glitch K logo and Zen Dots headings, and removes all text from Home, the splash screen and the listening overlay.

## Emulator results (Android 15, google_apis)

| Check | Result |
|---|---|
| Home shows no text | `uiautomator dump` of Home lists no text node; the layout test also finds no text and no content description in any core state |
| All seven themes show on Home | Screenshots in `docs/screenshots/phase6b/` (Reactor core, Hex radar, Neural net, Hologram globe, Voice ring, Telemetry, Double helix) |
| Settings has a "Home theme" section with a live preview for each theme | Yes (`01-settings-themes.png`); choosing one changes Home at once |
| Settings shows "Needs attention" only when something is open | Yes: with offline speech data missing it lists a Download button |
| Header title fits | "KATTAPPA SETTINGS" fits on one line in Zen Dots |

## Phone (Nothing Phone (2a)): to do

| # | Step | Expected | Result |
|---|---|---|---|
| 1 | Open each of the seven themes in turn | Each animates smoothly; none stutters | |
| 2 | Watch Home for a minute with a theme on, then press the power button and check battery use after an hour | Animation stops when the screen is off or KATTAPPA is in the background | |
| 3 | Revoke the microphone permission in Android, return to Home | The core turns amber, the phone vibrates twice, Settings lists "Microphone permission is off" | |
| 4 | Say a command | A short vibration when listening starts and when the reply is spoken | |
| 5 | Turn animations off in Developer options | Home shows one still frame and does not animate | |
| 6 | Launcher icon, splash screen | The Glitch K, no words on the splash | |
| 7 | Settings, Licences | Zen Dots is listed with its licence | |
| 8 | Wake word or power button opens the overlay | The overlay shows the theme dimmed and the K, no words | |

Known change to look at: replies and the morning briefing are no longer shown as text on Home. They are spoken only. With "Speak it aloud" off, a silent ringer, or during a call, the briefing is therefore not heard or shown at all.
