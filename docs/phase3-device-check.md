# Phase 3 device check

Status: **emulator check done 2026-11-27 (Pixel 5 image, Android 15); phone check pending.**

Phase 3 makes KATTAPPA understand commands in English, Hindi and Gujarati and act on them. Every action is reported from what the phone actually did: if WhatsApp isn't installed, KATTAPPA says so; it never says "done" for something that failed.

Typing works for every check below: long-press the core, type the command, send. Use it on the emulator and wherever the microphone is awkward.

## Rules KATTAPPA follows

- A message is **never sent by KATTAPPA**. It prepares the message in WhatsApp / SMS / Telegram and says "Tap send".
- A call opens the dialler with the number filled in; you press call. Only with **Settings › Contacts & Calling › Call directly after I confirm** on does KATTAPPA place the call itself, and only after you say yes.
- A number you say aloud (not from Contacts) is **always read back** and needs a yes.
- A question lasts 30 seconds. After that "yes" means nothing.
- It asks "Remember that X means Y?" **before** opening the app, because once another app is on screen KATTAPPA cannot listen.

## Emulator results (typed commands)

| Check | Result |
|---|---|
| Setup has 9 steps; the new Contacts step explains why and offers Allow / Skip | Pass: `docs/screenshots/phase3/03-setup-contacts.png` |
| Setup summary lists Contacts with its real state | Pass: `04-setup-summary.png` |
| `call 9876543210` reads the number back digit by digit and waits | Pass: `06-call-number-readback.png` |
| `no` right after it | Pass: "Cancelled." (`07-answer-no.png`). Answered after the 30 s window it is, correctly, treated as a new command ("I didn't understand that…") |
| `yes` | Pass: the dialler opened with `tel:+919876543210` (checked from the activity stack); no call was placed |
| `flashlight on` | Pass: "Flashlight on." (this emulator image reports a flash unit) |
| `set a timer for 1 minute` | Pass: the Clock app opened; the timer really ran and rang |
| `open camera` | Pass: the camera app opened |
| `open settings` | Pass: KATTAPPA's Settings, with the new Contacts & Calling panel (`10-settings-contacts-calling.png`) |
| Settings › Names & aliases | Pass: People and Apps lists, "Add a person" (`11-names.png`) |
| `call papa` with no contacts access | Pass: "I need permission to read your contacts." with an Allow contacts button (`12-contacts-prompt.png`) |

Not checkable on the emulator (no contacts, no WhatsApp, no microphone audio): the real contact, duplicate and alias flows, message hand-offs, direct calling and spoken input. They are covered by unit tests and by the phone checks below.

Tip for typing on the emulator: `adb shell input text` drops characters when fed long strings; send a few characters at a time.

## Emulator checks (typed)

| # | Type | Expected |
|---|---|---|
| 1 | `open settings` | KATTAPPA's Settings opens, "Opening settings." |
| 2 | `open camera` | The camera opens; KATTAPPA says "Opening Camera." even though it has left the screen |
| 3 | `flashlight on`, `flashlight off` | Torch on and off (emulator: "This phone doesn't have a flashlight I can use" is the correct honest answer) |
| 4 | `set a timer for 1 minute` | The Clock app opens with a 1-minute timer |
| 5 | `set an alarm for 6:30 am` | The Clock app opens with 6:30 |
| 6 | `call 9876543210` | Reads the number back digit by digit and waits. Say `no` → "Cancelled." Say `yes` → dialler opens with +919876543210 |
| 7 | `volume up`, `mute` | The volume panel shows |
| 8 | `what time is it`, `what is the date` | Spoken time and date |
| 9 | `open whatsap` (misspelt) | "Did you mean WhatsApp?" → `yes` → "Remember that “whatsap” means WhatsApp?" → `yes`; next time `open whatsap` opens it directly |
| 10 | `call papa` with no contact access | "I need access to your contacts" with an **Allow contacts** button |

## On the Nothing Phone (2a)

| # | Check | Expected | Result |
|---|---|---|---|
| 1 | Tap core, say "open YouTube" / "यूट्यूब खोलो" / "યુટ્યુબ ખોલો" | The app opens; reply in the language you spoke | |
| 2 | "Call <a saved contact>" in each language | Dialler opens with the right number; no call is placed | |
| 3 | A name with two contacts (for example two "Harsh") | Asks which one, listing them; answer "the second one" or "Shah" | |
| 4 | A contact with Mobile and Work numbers | Asks which number; answer "mobile" or "the first one" | |
| 5 | Say a name slightly wrong ("Harsj") | "Did you mean Harsh Patel?" → yes → "Remember that…?" → yes; next time it just works | |
| 6 | "Call my father" / "mummy ko call karo" / "પપ્પાને ફોન કરો" | Works if a contact is named Papa, Dad, Father etc. or you taught the alias | |
| 7 | "Send WhatsApp to <contact> saying I will be late" | WhatsApp opens with the message ready; KATTAPPA says "Tap send." Nothing is sent | |
| 8 | Same with WhatsApp Business / Telegram / SMS | Each opens the right app (Telegram: share sheet, you pick the chat) | |
| 9 | WhatsApp uninstalled (or use Business that isn't installed) | "WhatsApp isn't installed. Shall I prepare it as an SMS instead of WhatsApp?" → yes → SMS opens with the text | |
| 10 | "Message <contact>" with no text | "What should I say?" → dictate → reads it back → yes | |
| 11 | Turn on **Call directly after I confirm** (asks for the calling permission); "call <contact>" | Reads the name back; after "yes" the call is placed | |
| 12 | Deny the calling permission | The switch stays off | |
| 13 | "Flashlight on / off", "volume up / down / mute" | Works; volume panel visible | |
| 14 | "Set an alarm for 6:30" / "ten minute timer" | Clock app shows it; KATTAPPA confirms in your language | |
| 15 | "Open Bluetooth settings", "Wi-Fi settings" | The right system screen | |
| 16 | "Speak Gujarati" / "हिंदी में बोलो" | Confirms in the new language and switches | |
| 17 | "Check for updates" | "Checking for updates." Result under Settings › Updates | |
| 18 | "Call 98765 43210" (not a contact) | Number read back; only "yes" proceeds | |
| 19 | Ask something unknown ("who is the prime minister") | Offers to search the web; "yes" opens the search | |
| 20 | Start a question, wait 40 s, then say "yes" | Treated as a fresh command, not as the answer | |
| 21 | Say "cancel" at any question | "Cancelled." | |
| 22 | Settings › Contacts & Calling › Names & aliases | Lists learned names; delete one; Add a person (system picker) then type the name | |
| 23 | Setup (fresh install) | New "Contacts" step after Voice | |

## Wording to review

The Hindi and Gujarati replies are drafts written by the assistant. The complete list, generated from the code, is in `docs/phase3-wording-review.md`. Please read them and mark anything that sounds unnatural.

## Known limits (by design)

- KATTAPPA can't listen once another app is on screen, so questions are asked before an app opens.
- Sending a WhatsApp message always needs your tap on send (Android and WhatsApp don't allow otherwise).
- "Check for updates" starts the check; the outcome is shown in Settings.
