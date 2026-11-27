# Changelog

All notable changes to KATTAPPA. Each version's section becomes its GitHub release notes, which the app shows before you install the update.

## [0.3.0] - 2026-11-27

Phase 3, phone actions.

- KATTAPPA now understands commands in English, Hindi and Gujarati and acts on them: open any app, call, message, search, flashlight, volume, alarms and timers, Wi-Fi and Bluetooth settings, the time and the date.
- Calls open the dialler with the number ready. A message is prepared in WhatsApp, WhatsApp Business, Telegram or SMS and you tap send; KATTAPPA never sends it for you.
- It finds people in your contacts by name, including relations ("my father", "mummy", "પપ્પા"), asks which one when two people match, and which number when a person has several. An unsaved number is always read back first.
- When a name sounds close but not exact, it asks "Did you mean…?" and then offers to remember it ("Remember that Papa means Rajesh Patel?"). Learned names are listed, and removable, in Settings › Contacts & Calling › Names & aliases, where you can also add a person yourself.
- Optional "Call directly after I confirm": KATTAPPA places the call itself after a spoken yes. Off by default; needs the calling permission.
- Honest results: if an app isn't installed, a permission is missing or the phone can't do something, KATTAPPA says so instead of claiming it worked. If WhatsApp is missing it offers to send an SMS instead.
- Questions last 30 seconds; "cancel" stops anything.
- Setup gains a Contacts step.
- Voice commands "speak Hindi" and "check for updates" work.

## [0.2.0] - 2026-11-26

Phase 2, voice.

- Tap the core and speak English, Hindi or Gujarati. What you say appears live under the core and the waveform follows your voice.
- KATTAPPA answers aloud in the language you spoke, in a voice you pick by ear (Settings › Voice Response, with ▶ Preview and five depth steps).
- On-device recognition first. A language without an offline pack offers a download; Google's online recognition is used only for a language you allow (Settings › Speech & Privacy).
- Honest prompts when something is missing: microphone permission, offline pack, online consent, voice data.
- Setup gains "Offline speech" and "Voice" steps.
- Debug builds: a phrase test (30 phrases per language) to measure recognition on your phone.
- Commands are still not understood: KATTAPPA repeats what it heard and says that understanding arrives in phase 3.

## [0.1.0] - 2026-11-26

Phase 1, the foundation.

- KATTAPPA can be your home screen: a single glowing core in the approved HUD style, with no app drawer.
- First-run setup covers language, microphone, notifications, Home app and permission to install updates. It shows what is really on or off.
- Settings: language (English, हिंदी, ગુજરાતી), preferred messaging app, Home-app status, updates, licences. Choices survive restarts.
- Long-press the core to type. "settings" opens Settings; anything else gets an honest "understanding arrives in phase 3".
- In-app updates from GitHub Releases. KATTAPPA checks daily, then downloads and verifies the checksum, package, version and signing key before Android installs anything.
- Splash only on a cold start, showing real start-up steps.
