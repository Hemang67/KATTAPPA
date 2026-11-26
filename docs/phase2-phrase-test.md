# Phase 2 phrase test

Measures how well your phone recognises each language before Phase 3 builds command understanding on top of it. Debug builds only.

## How to run it

1. Install a debug build and finish setup (microphone allowed, offline speech downloaded or online recognition allowed for each language you test).
2. Open **Settings › Developer › Phrase test**.
3. Pick a language, read the phrase shown at normal speed, tap **Listen** first, then speak. Tap **Next** after each result (or **Skip**).
4. The bottom line shows exact matches and mean similarity. Results are saved per language and session.

Collect the files from the PC:

```bash
adb shell run-as com.kattappa.assistant.debug ls files/phrase-tests
adb shell run-as com.kattappa.assistant.debug cat files/phrase-tests/<file>.csv > <file>.csv
```

Columns: `expected, heard_1, heard_2, heard_3, exact, similarity`. "Exact" ignores case, punctuation, digit spacing, nukta and chandrabindu/anusvara differences; "similarity" is 1 − edit distance / length of the best alternative.

## The phrases

| # | English | हिंदी | ગુજરાતી |
|---|---|---|---|
| 1 | open WhatsApp | व्हाट्सएप खोलो | વોટ્સએપ ખોલો |
| 2 | open YouTube | यूट्यूब खोलो | યુટ્યુબ ખોલો |
| 3 | open camera | कैमरा खोलो | કેમેરા ખોલો |
| 4 | open settings | सेटिंग्स खोलो | સેટિંગ્સ ખોલો |
| 5 | open Google Maps | पापा को कॉल करो | પપ્પાને ફોન કરો |
| 6 | call Papa | मम्मी को फोन लगाओ | મમ્મીને કોલ કરો |
| 7 | call Mummy | हर्ष को कॉल करो | હર્ષને ફોન કરો |
| 8 | call Harsh | हर्ष को व्हाट्सएप पर मैसेज भेजो कि मैं लेट हो जाऊंगा | હર્ષને વોટ્સએપ પર મેસેજ કરો કે હું મોડો આવીશ |
| 9 | call 98765 43210 | पापा को एसएमएस भेजो कि मैं रास्ते में हूं | પપ્પાને એસએમએસ મોકલો કે હું રસ્તામાં છું |
| 10 | message Harsh on WhatsApp that I will be late | कौन से मैसेज आए हैं | કયા મેસેજ આવ્યા છે |
| 11 | send SMS to Papa I am on my way | हर्ष का मैसेज पढ़ो | હર્ષનો મેસેજ વાંચો |
| 12 | what messages arrived | आज की ब्रीफिंग सुनाओ | આજની બ્રીફિંગ સંભળાવો |
| 13 | read Harsh's message | मौसम कैसा है | હવામાન કેવું છે |
| 14 | give me today's briefing | कितने बजे हैं | કેટલા વાગ્યા છે |
| 15 | what's the weather | टॉर्च चालू करो | ટોર્ચ ચાલુ કરો |
| 16 | what time is it | टॉर्च बंद करो | ટોર્ચ બંધ કરો |
| 17 | turn on the flashlight | आवाज़ बढ़ाओ | અવાજ વધારો |
| 18 | turn off the flashlight | सुबह 6 बजे का अलार्म लगाओ | સવારે 6 વાગ્યાનું એલાર્મ મૂકો |
| 19 | volume up | 10 मिनट का टाइमर लगाओ | 10 મિનિટનું ટાઈમર મૂકો |
| 20 | set an alarm for 6 am | गुजराती में बोलो | હિન્દીમાં બોલો |
| 21 | set a timer for 10 minutes | अंग्रेज़ी में बोलो | અંગ્રેજીમાં બોલો |
| 22 | speak Gujarati | रद्द करो | રહેવા દો |
| 23 | speak Hindi | हाँ | હા |
| 24 | cancel that | नहीं | ના |
| 25 | yes | फिर से कॉल करो | ફરીથી ફોન કરો |
| 26 | no | अपडेट चेक करो | અપડેટ ચેક કરો |
| 27 | open phone settings | फोन की सेटिंग्स खोलो | ફોનના સેટિંગ્સ ખોલો |
| 28 | check for updates | मम्मी को व्हाट्सएप करो | મમ્મીને વોટ્સએપ કરો |
| 29 | call again | कैमरा चालू करो | કેમેરા ચાલુ કરો |
| 30 | explain quantum computing | क्वांटम कंप्यूटिंग समझाओ | ક્વોન્ટમ કમ્પ્યુટિંગ સમજાવો |

The source of truth is `domain/src/main/kotlin/com/kattappa/assistant/domain/speech/PhraseTestSet.kt`.
