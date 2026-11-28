# Phase 5a wording review

Everything new that KATTAPPA *says or shows in a notification* in Phase 5a, in English, Hindi and Gujarati.
**The Hindi and Gujarati are my first drafts and need your eye.** Tell me what to change (the phrase name in the first column is enough).
Generated from `domain/src/main/kotlin/com/kattappa/assistant/domain/Phrases.kt`. The same guidance as `docs/phase3-wording-review.md` applies:
natural everyday speech, respectful "आप" / "તમે", a male speaker, common English-origin loanwords are fine.

| Phrase | English | हिंदी | ગુજરાતી |
|---|---|---|---|
| featureOff · WakeWord | The wake word is off. You can turn it on in Settings. | वेक वर्ड बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं। | વેક વર્ડ બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો. |
| wakeWordListening (the ongoing notification) | KATTAPPA is listening for “Hey Kattappa” | KATTAPPA “हे कट्टप्पा” सुनने के लिए तैयार है | KATTAPPA “હે કટ્ટપ્પા” સાંભળવા તૈયાર છે |
| wakeWordStop (the notification's button) | Turn off | बंद करें | બંધ કરો |
| needUnlock (said when a command needs the phone unlocked; reused from Phase 4, now also used for apps, calls, messages and web searches) | Please unlock your phone first, then ask again. | कृपया पहले अपना फ़ोन अनलॉक कीजिए, फिर दोबारा पूछिए। | કૃપા કરીને પહેલા તમારો ફોન અનલૉક કરો, પછી ફરી પૂછો. |

Not translated on purpose: the Settings panel text (setup steps, sensitivity, phrases, "Teach"), which is English like the rest of Settings, and the English-only wake phrase itself ("Hey Kattappa" is a name; the model hears English).

One question for you: the Hindi/Gujarati notification writes the phrase as “हे कट्टप्पा” / “હે કટ્ટપ્પા”. The wake word itself is detected as the English sound, so the notification only needs to read naturally to you.
