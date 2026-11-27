# Phase 3 wording review

Everything KATTAPPA says about phone actions, in English, Hindi and Gujarati.
**The Hindi and Gujarati are my first drafts and need your eye.** Please check that they sound natural
for how you and your family actually speak, and tell me what to change (the phrase name in the first
column is enough). Generated from `domain/src/main/kotlin/com/kattappa/assistant/domain/Phrases.kt`.

## What to look for

- **Natural, not textbook.** Would you say it like that? Everyday words are fine ("मतलब", "નંબર", "એપ").
- **Politeness.** Hindi uses the respectful "आप" form; Gujarati uses "તમે".
- **The speaker is male**, matching the approved voice (for example "रहा हूँ", "बोलूँगा", "બોલીશ").
- **Loanwords.** Apps and settings keep common English-origin words (कॉल, डायलर, નોટિફિકેશન). Say if you prefer others.
- **Nothing claims a message was sent.** KATTAPPA opens the app with your message ready and you tap send.

## Placeholders

`{name}`, `{app}`, `{body}` and similar are filled in at run time (a contact, an app, your dictated message).
Lists, times, dates and durations are built by small helpers; they read like this:

| Helper | English | हिंदी | ગુજરાતી |
|---|---|---|---|
| list (`{choices}`, `{labels}`) | A, B or C | A, B या C | A, B અથવા C |
| time (`{at}`) | 6:30 PM | शाम 6:30 | સાંજે 6:30 |
| duration (`{length}`) | 1 hour 30 minutes | 1 घंटा 30 मिनट | 1 કલાક 30 મિનિટ |
| date | Friday, 27 November 2026 | शुक्रवार, 27 नवंबर 2026 | શુક્રવાર, 27 નવેમ્બર 2026 |

Parts of the day: सुबह / दोपहर / शाम / रात and સવારે / બપોરે / સાંજે / રાત્રે (5–11, 12–15, 16–19, otherwise).

## The phrases

| Phrase | English | हिंदी | ગુજરાતી |
|---|---|---|---|
| `opening` | Opening {app}. | {app} खोल रहा हूँ। | {app} ખોલું છું. |
| `appNotFound` | I couldn't find {name}. | मुझे {name} नहीं मिला। | મને {name} મળ્યું નહીં. |
| `didYouMeanApp` | I couldn't find {name}. Did you mean {suggestion}? | मुझे {name} नहीं मिला। क्या आपका मतलब {suggestion} है? | મને {name} મળ્યું નહીં. શું તમારો મતલબ {suggestion} છે? |
| `whichOne` | Which one: {choices}? | कौन सा: {choices}? | કયું: {choices}? |
| `rememberAlias` | Should I remember that {alias} means {target}? | क्या मैं याद रखूँ कि {alias} का मतलब {target} है? | શું હું યાદ રાખું કે {alias} એટલે {target}? |
| `remembered` | Okay, I'll remember that. | ठीक है, मैं याद रखूँगा। | ઠીક છે, હું યાદ રાખીશ. |
| `contactNotFound` | I couldn't find {name} in your contacts. | आपके कॉन्टैक्ट्स में मुझे {name} नहीं मिला। | તમારા કોન્ટેક્ટ્સમાં મને {name} મળ્યું નહીં. |
| `didYouMeanContact` | I couldn't find {name}. Did you mean {suggestion}? | मुझे {name} नहीं मिला। क्या आपका मतलब {suggestion} है? | મને {name} મળ્યું નહીં. શું તમારો મતલબ {suggestion} છે? |
| `contactsPermission` | I need permission to read your contacts. | आपके कॉन्टैक्ट्स देखने के लिए मुझे अनुमति चाहिए। | તમારા કોન્ટેક્ટ્સ જોવા માટે મને પરવાનગી જોઈએ. |
| `whichNumber` | Which number for {name}: {choices}? | {name} का कौन सा नंबर: {choices}? | {name} નો કયો નંબર: {choices}? |
| `dialerOpen` | The dialler is open for {name}. | {name} के लिए डायलर खुला है। | {name} માટે ડાયલર ખુલ્લું છે. |
| `confirmCall` | Call {name}? | {name} को कॉल करूँ? | {name} ને કૉલ કરું? |
| `calling` | Calling {name}. | {name} को कॉल कर रहा हूँ। | {name} ને કૉલ કરું છું. |
| `confirmNumber` | Call {spokenDigits}? Say yes to dial. | {spokenDigits} पर कॉल करूँ? डायल करने के लिए हाँ कहिए। | {spokenDigits} પર કૉલ કરું? ડાયલ કરવા માટે હા કહો. |
| `noCallToRepeat` | I haven't called anyone yet. | मैंने अभी तक किसी को कॉल नहीं किया है। | મેં હજી સુધી કોઈને કૉલ કર્યો નથી. |
| `callPermission` | I need permission to place calls directly. | सीधे कॉल करने के लिए मुझे अनुमति चाहिए। | સીધો કૉલ કરવા માટે મને પરવાનગી જોઈએ. |
| `askBody` | What should I tell {name}? | {name} को क्या संदेश भेजूँ? | {name} ને શું સંદેશ મોકલું? |
| `confirmMessage` | {app} message to {name}: {body}. Say yes to open it. | {app} पर {name} को संदेश: {body}। खोलने के लिए हाँ कहिए। | {app} પર {name} ને સંદેશ: {body}. ખોલવા માટે હા કહો. |
| `messageReady` | {app} is open with your message to {name}. Tap send. | {app} में {name} के लिए संदेश तैयार है। भेजें दबाइए। | {app} માં {name} માટે સંદેશ તૈયાર છે. મોકલો દબાવો. |
| `telegramChooseChat` | Telegram is open with your message. Choose {name}'s chat. | टेलीग्राम में संदेश तैयार है। {name} की चैट चुनिए। | ટેલિગ્રામમાં સંદેશ તૈયાર છે. {name} ની ચેટ પસંદ કરો. |
| `appNotInstalled` | {app} isn't installed on this phone. | इस फ़ोन में {app} इंस्टॉल नहीं है। | આ ફોનમાં {app} ઇન્સ્ટોલ નથી. |
| `offerSms` | Shall I prepare it as an SMS instead of {app}? | क्या मैं इसे {app} की जगह एसएमएस के रूप में तैयार करूँ? | શું હું તેને {app} ને બદલે એસએમએસ તરીકે તૈયાર કરું? |
| `flashlight` (1) | Flashlight on. | टॉर्च चालू। | ટોર્ચ ચાલુ. |
| `flashlight` (2) | Flashlight off. | टॉर्च बंद। | ટોર્ચ બંધ. |
| `noFlashlight` | This phone doesn't have a flashlight I can use. | इस फ़ोन में मेरे उपयोग लायक टॉर्च नहीं है। | આ ફોનમાં મારા ઉપયોગ માટે ટોર્ચ નથી. |
| `volume` (1) | Volume up. | आवाज़ बढ़ा दी। | અવાજ વધાર્યો. |
| `volume` (2) | Volume down. | आवाज़ कम कर दी। | અવાજ ઘટાડ્યો. |
| `volume` (3) | Muted. | आवाज़ बंद कर दी। | અવાજ બંધ કર્યો. |
| `alarmSet` | Setting an alarm for {at}. | {at} बजे का अलार्म लगा रहा हूँ। | {at} વાગ્યાનું એલાર્મ મૂકું છું. |
| `timerSet` | Setting a timer for {length}. | {length} का टाइमर लगा रहा हूँ। | {length} નું ટાઈમર મૂકું છું. |
| `timeNow` | It's {at}. | अभी {at} बजे हैं। | અત્યારે {at} વાગ્યા છે. |
| `languageChanged` | I'll speak English now. | अब मैं हिंदी में बोलूँगा। | હવે હું ગુજરાતીમાં બોલીશ. |
| `checkingUpdates` | Checking for updates. | अपडेट जाँच रहा हूँ। | અપડેટ તપાસું છું. |
| `questionOffline` | I can't answer that offline. Shall I search the web? | मैं इसका जवाब ऑफ़लाइन नहीं दे सकता। क्या वेब पर खोजूँ? | હું તેનો જવાબ ઑફલાઇન આપી શકતો નથી. શું વેબ પર શોધું? |
| `searching` | Searching the web for {query}. | वेब पर {query} खोज रहा हूँ। | વેબ પર {query} શોધું છું. |
| `notUnderstood` | I didn't understand that. You can say "open WhatsApp" or "call Papa". | मैं समझ नहीं पाया। आप कह सकते हैं "व्हाट्सएप खोलो" या "पापा को कॉल करो"। | હું સમજી શક્યો નહીં. તમે કહી શકો છો "વોટ્સએપ ખોલો" અથવા "પપ્પાને ફોન કરો". |
| `comingLater` (1) | Weather arrives in a later update. | मौसम की जानकारी बाद के अपडेट में आएगी। | હવામાનની માહિતી પછીના અપડેટમાં આવશે. |
| `comingLater` (2) | The morning briefing arrives in a later update. | सुबह की ब्रीफिंग बाद के अपडेट में आएगी। | સવારની બ્રીફિંગ પછીના અપડેટમાં આવશે. |
| `comingLater` (3) | Reading your notifications arrives in a later update. | आपके नोटिफिकेशन पढ़ना बाद के अपडेट में आएगा। | તમારા નોટિફિકેશન વાંચવાનું પછીના અપડેટમાં આવશે. |
| `cancelled` | Cancelled. | रद्द कर दिया। | રદ કર્યું. |
| `sayYesOrNo` | Please say yes or no. | कृपया हाँ या नहीं कहिए। | કૃપા કરીને હા કે ના કહો. |
| `failed` | Sorry, that didn't work. | माफ़ कीजिए, यह नहीं हो पाया। | માફ કરજો, આ થઈ શક્યું નહીં. |
