# Changelog

All notable changes to KATTAPPA. Each version's section becomes its GitHub release notes, which the app shows before you install the update.

## [1.1.3] - 2026-12-04

Cleaner screen, lighter on the battery, a second way to hear you.

- **The words clear themselves.** Once a command is done, what you said and what KATTAPPA answered fade away after a few seconds (longer for a long answer, and never while it is waiting for you to allow something).
- **Less battery.** The animation on Home is drawn at a lower rate when nothing is happening, and the wake word no longer runs its listening model while the room is silent (it still catches the start of "Hey Kattappa"). Wake word settings have a new switch, **Keep listening with the screen off**: switch it off to save more battery.
- **KATTAPPA's own voice engine (optional).** Settings, Voice engine: switch it on to download a recognition model (about 296 MB once, 71 MB kept, best on Wi-Fi) and KATTAPPA hears your commands itself instead of through the phone's speech service. It shows your words as you say them, turns a quiet voice up and keeps working when the phone's speech service is slow or missing. English only; nothing is saved or sent. If it ever cannot start, the phone's own recogniser takes over for that command.
- **Removed from Settings:** the options to set KATTAPPA as the Home app and to put the voice ring on the lock screen.

## [1.1.2] - 2026-12-03

Your words on screen, and an answer when it starts listening.

- **KATTAPPA tells you it is listening.** When it wakes or you start it, it says "Yes boss, I'm listening.", shows the same words under the voice ring, and then opens the microphone. Speak after it finishes. It does not repeat this for a typed command, for the answer to its own question, or for its quiet second try.
- **What you say and what KATTAPPA answers are shown again**, in white under the voice ring, on Home and on the listening screen. A long reply scrolls. There are no hints, labels or buttons.
- **The wake word turns a quiet voice up before listening to it**, which helps a little when you speak from farther away. It cannot lift your voice out of a TV or fan that is as loud as you are. This changes only the wake word; commands are still heard by your phone's own speech recogniser.
- **If KATTAPPA misses you, it is easier to start again by hand**, on Home and on the listening screen.
- **The listening screen stays up for six seconds** after it finishes (it was two), so there is time to read the answer or try again.

## [1.1.1] - 2026-12-03

Hears you the first time, and one look.

- **KATTAPPA hears you more readily.** "Hey Kattappa" is now caught on the first try more often: every sensitivity level listens a little harder than before. If nothing is heard or understood after you speak, KATTAPPA quietly listens one more time before saying it did not catch that. It also waits a little longer for the end of a sentence, so a short breath in the middle of a command does not cut it off.
- **The wake word keeps listening with the screen off.** KATTAPPA asks Android to keep the processor awake (never the screen) while the wake word is on. In 1.1.0 the request was missing a permission, so Android would have refused it.
- **One look: the voice ring.** Home, the listening screen and the animated lock-screen wallpaper all show the voice ring. The other Home and lock-screen themes and their pages in Settings are gone; Settings has a single Lock screen section for putting the voice ring on the lock screen.
- **Removed: "Only my voice."** The voice check, its voice model download and the voice-enrolment steps are removed. Anyone nearby can say the wake word, as the wake word panel says. A voice print or voice model saved by an earlier version is deleted from the phone.
- **Removed: lock the phone by double-tapping the home screen.** Saying "lock my phone" still works once Phone lock is on.

## [1.1.0] - 2026-12-01

A new look.

- **Seven animated Home themes** to choose from in Settings: Reactor core, Hex radar, Neural net, Hologram globe, Voice ring, Telemetry and Double helix. Each reacts to what KATTAPPA is doing.
- **A new logo**, the Glitch K, and Zen Dots for headings.
- **Home, the start-up screen and the listening overlay show no words.** The core's colour and a short vibration tell you what is happening: it turns amber and the phone vibrates twice when something needs attention. Replies are spoken, not written on screen.
- **Settings shows a "Needs attention" section at the top** when the microphone, the Home app or offline speech data needs fixing.
- English only for now; Hindi and Gujarati were removed because they misbehaved. KATTAPPA also finds an exactly saved contact name first, and opens an app whose name starts with "call" when you ask to open it.
- **Settings has a new Appearance section** with two pages, Home screen and Lock screen, each showing live previews of its themes to choose from.
- **Six animated lock-screen themes** (Radar sweep, Circuit pulse, Data rain, Planet horizon, Hex ripple, Target lock) as a real animated wallpaper: the Lock screen page opens Android's own preview so you can confirm it. It stops drawing when hidden and shows a still frame in battery saver. A still-picture version is there for phones that do not animate the lock screen.
- **"Today's briefing"** now reads the date, weather and today's calendar whenever you ask, and tells you which source is off. **"Notifications" brief** reads your unread notifications aloud at a raised volume, then puts the volume back.
- **Phone lock** (Settings, off until you turn it on): lock the phone by saying "lock my phone" or by double-tapping the home screen. It uses an Android accessibility service that only presses the lock button (and screenshot, notification panel and quick settings); it cannot read your screen. You switch it on in Android's Accessibility screen.
- **New voice commands:** brightness up, down, maximum and minimum; play, pause, next and previous song; battery level; take a screenshot; open quick settings; show notifications. Hotspot, Wi-Fi, Bluetooth, airplane mode, NFC and location open the right Settings screen, because Android does not let an app switch them on or off.
- Saying "notification brief" now reads your notifications (it used to read the weather and calendar briefing).

## [1.0.2] - 2026-12-01

- **KATTAPPA now appears under Default digital assistant app**, which the power-button shortcut and the "Hey Kattappa" wake word need. It was missing from that list.
- **"Only my voice" has its own section in Settings.** It used to be hidden inside the Wake word panel and only showed once the wake word was on. Now it is always visible, and when the wake word is not set up it says so and offers a button to start the setup.

## [1.0.1] - 2026-11-30

A small maintenance release. It changes nothing you will notice; it confirms that updating from 1.0.0 works end to end (download, fingerprint check, install).

## [1.0.0] - 2026-11-30

The first public release. Everything from the earlier builds, in one app: a voice-first home screen you talk to in English, Hindi or Gujarati.

- **Speak or type** to open apps, call, message (WhatsApp, WhatsApp Business, Telegram, SMS; you always tap send), search, and use the flashlight, volume, alarms, timers, the time and the date. It tells you plainly when something did not work.
- **Optional extras, all off until you switch them on:** weather, today's calendar, reading your latest messages, a morning briefing, the power-button shortcut, the "Hey Kattappa" wake word with a lock-screen overlay, "Only my voice" for the wake word, and a HUD lock-screen wallpaper. Each asks for its permission only when you turn it on.
- **Local first.** Speech recognition and replies use Android's own services; no account, no paid keys, no analytics. Nothing is backed up to the cloud.
- **Updates itself** from this repository's releases: it checks the download's fingerprint, package name, version and signing key before installing.
- Fixes since 0.6.0: a long reply such as the morning briefing is now shown in full and scrolls, instead of being cut off after two lines; the release build now keeps the speech libraries intact.

## [0.6.0] - 2026-11-30

Phase 5b: "Only my voice", and an optional lock-screen wallpaper. **Both are off / untouched until you ask.**

- **Only my voice** (Settings › Wake word): off by default. While it is off, anyone who says "Hey Kattappa" or "Kattappa" starts KATTAPPA, as before. Turn it on and only your voice does: when the wake word is heard, the couple of seconds just before it are compared with your enrolled voice and, if they do not match, the detection is ignored silently.
  - Setup: a one-time download of a small voice model (about 26 MB, checked against a fixed fingerprint before use), then you say the wake phrase 5 times. Recordings that are too quiet or too loud are redone.
  - Your voice print is a few hundred numbers, stored encrypted on the phone (the key lives in Android's Keystore). No recording is ever saved, and nothing is sent anywhere. While the check is on, KATTAPPA keeps the last ~3 seconds of microphone audio in memory only; while it is off, nothing is kept.
  - Strictness Low / Medium / High, **Re-enrol** and **Delete my voice**. If the voice model or your enrolment goes missing, the switch reads off and says so, and anyone can wake KATTAPPA until it is fixed (it never locks you out); it returns by itself once you re-enrol.
  - It checks the wake word only. Tapping the core, the power button and typing always work, and the command you speak afterwards is taken from whoever is speaking.
  - **It is not a lock:** a recording of your voice can fool it, and it will sometimes miss you.
- **Lock-screen wallpaper** (Settings): "Set HUD lock-screen wallpaper" draws KATTAPPA's artwork at your screen size and puts it on the lock screen only, when you press the button. "Remove" puts the lock screen back to the phone's default picture, not the one you had before. Nothing changes at install or update.
- The debug panel shows the voice check's state, how many detections it accepted and turned away, and the last similarity score.

## [0.5.0] - 2026-11-28

Phase 5a, the wake word. **Off until you turn it on** in Settings › Assistant features › Wake word: nothing listens, nothing is downloaded and no permission is asked before that.

- **Say "Hey Kattappa" or "Kattappa"** and KATTAPPA starts listening, from any app, with the screen off, and from the lock screen. The phrases are editable (up to five) and there are three sensitivities (Low, Medium, High). Detection runs on the phone; audio is looked at for an instant and never stored.
- **Guided setup**, one step at a time, re-checked after each: microphone, notifications (Android shows a notification while it listens), choosing KATTAPPA as the digital assistant (how it opens over other apps and the lock screen), then a one-time download of the listening model (about 17 MB; checked against a fixed fingerprint before use, cancellable, deletable). Turning the switch off, or deleting the model, stops everything at once.
- **Teach it my pronunciation:** say a phrase three times in Settings; what the model hears from you is added as extra spellings the wake word listens for. Audio is used once and never saved; "Forget learned pronunciations" clears it.
- **A listening overlay** now appears over any app and over the lock screen after the wake word or the power button, listens, answers and goes away a moment later. This closes the Phase 4 gap where the power button did not work on the lock screen.
- **Safe on a locked phone:** while locked, only the time and date, weather, flashlight, volume, alarms, timers, language changes, update checks and cancel run. Anything that opens an app, calls, messages, or reads private information says "Please unlock your phone first".
- **One microphone owner at a time:** the wake word lets go of the microphone while you talk to KATTAPPA, during a call, and when another app records, and takes it back afterwards.
- The Home hint says what is really on: "Say “Hey Kattappa” or tap the core" only while the wake word is on.
- The wake word is **a convenience, not a lock**: anyone nearby can say it. "Only my voice" comes in a later update.
- The app is larger (the native speech-detection libraries); the listening model itself is not part of the app.

## [0.4.0] - 2026-11-28

Phase 4, the assistant features. **Every one of them is off until you turn it on** in Settings › Assistant features. Each asks for its permission only when you turn it on, and does nothing, reads nothing and runs nothing while it is off.

- **Weather:** today's weather for a city you type (or your location once), from Open-Meteo, in English, Hindi or Gujarati. It never speaks an old forecast as current; with no network it says it could not reach the service.
- **Calendar:** hear today's events when you ask. Read from your phone's calendar only when you ask and only on an unlocked phone.
- **Notification reading:** "what messages arrived", "read Harsh's message". Notification text is kept in memory only (the last 50), never saved or sent, and forgotten the moment you switch it off. Read aloud only on an unlocked phone.
- **Morning briefing:** a "Good morning, your briefing is ready" notification at the time you choose; opening it presents the date plus the weather, calendar and notification summary you ticked. Anything that cannot be included is named ("I skipped your calendar because your phone is locked"). Speaking it aloud is a separate switch, also off by default, and it never speaks over a silent phone or a call.
- **Power-button assistant:** choose KATTAPPA as Android's digital assistant and holding the power button opens it listening. With the switch off it does nothing, even if KATTAPPA is still selected in Android.
- A switch always shows what is really allowed right now: if you take a permission away in Android's settings, the switch reads off.
- Setup gains an "Extras" step that only explains these features and asks for nothing.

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
