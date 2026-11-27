# Phase 4 wording review

Everything the Phase 4 features say (weather, calendar, notifications, the morning briefing and "off" answers), in English, Hindi and Gujarati.
**The Hindi and Gujarati are my first drafts and need your eye.** Tell me what to change (the phrase name in the first column is enough).
Generated from `domain/src/main/kotlin/com/kattappa/assistant/domain/Phrases.kt`. The same guidance as `docs/phase3-wording-review.md` applies:
natural everyday speech, respectful "आप" / "તમે", a male speaker, common English-origin loanwords are fine.

| Phrase | English | हिंदी | ગુજરાતી |
|---|---|---|---|
| featureOff · Weather | Weather is off. You can turn it on in Settings. | मौसम बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं। | હવામાન બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો. |
| featureOff · Calendar | Calendar is off. You can turn it on in Settings. | कैलेंडर बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं। | કેલેન્ડર બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો. |
| featureOff · Briefing | The morning briefing is off. You can turn it on in Settings. | सुबह की ब्रीफिंग बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं। | સવારની બ્રીફિંગ બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો. |
| featureOff · Notifications | Notification reading is off. You can turn it on in Settings. | नोटिफिकेशन पढ़ना बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं। | નોટિફિકેશન વાંચવાનું બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો. |
| featureOff · PowerButton | The power-button assistant is off. You can turn it on in Settings. | पावर-बटन असिस्टेंट बंद है। आप इसे सेटिंग्स में चालू कर सकते हैं। | પાવર-બટન આસિસ્ટન્ટ બંધ છે. તમે તેને સેટિંગ્સમાં ચાલુ કરી શકો છો. |
| weatherNow | In Ahmedabad it is 31 degrees and clear. Feels like 33. Today's high is 34, low 24, with a 10 percent chance of rain. | Ahmedabad में अभी 31 डिग्री है और मौसम साफ़ है। महसूस 33 डिग्री जैसा हो रहा है। आज का अधिकतम 34, न्यूनतम 24 डिग्री है, और बारिश की संभावना 10 प्रतिशत है। | Ahmedabad માં અત્યારે 31 ડિગ્રી છે અને હવામાન સ્વચ્છ છે. 33 ડિગ્રી જેવું લાગે છે. આજનું મહત્તમ 34, લઘુત્તમ 24 ડિગ્રી છે, અને વરસાદની શક્યતા 10 ટકા છે. |
| weatherCondition · clear | clear | साफ़ | સ્વચ્છ |
| weatherCondition · mostly clear | mostly clear | ज़्यादातर साफ़ | મોટે ભાગે સ્વચ્છ |
| weatherCondition · partly cloudy | partly cloudy | आंशिक रूप से बादल वाला | આંશિક વાદળછાયું |
| weatherCondition · cloudy | cloudy | बादलों से घिरा | વાદળછાયું |
| weatherCondition · foggy | foggy | कोहरे वाला | ધુમ્મસવાળું |
| weatherCondition · drizzle | drizzly | बूँदाबाँदी वाला | ઝરમર વરસાદવાળું |
| weatherCondition · freezing rain | icy with freezing rain | जमने वाली बारिश वाला | થીજવી દેતા વરસાદવાળું |
| weatherCondition · rain | rainy | बारिश वाला | વરસાદી |
| weatherCondition · snow | snowy | बर्फ़ीला | બરફવાળું |
| weatherCondition · showers | showery | बौछारों वाला | ઝાપટાંવાળું |
| weatherCondition · thunderstorm | stormy | आंधी-तूफ़ान वाला | વાવાઝોડાવાળું |
| weatherCondition · unknown code | mixed | मिला-जुला | મિશ્ર |
| weatherNoLocation | I don't know where you are. Choose a place for the weather in Settings. | मुझे नहीं पता आप कहाँ हैं। सेटिंग्स में मौसम के लिए जगह चुनिए। | મને ખબર નથી તમે ક્યાં છો. સેટિંગ્સમાં હવામાન માટે જગ્યા પસંદ કરો. |
| weatherUnreachable | I couldn't reach the weather service just now. Please try again later. | मैं अभी मौसम सेवा तक नहीं पहुँच पाया। कृपया बाद में फिर कोशिश कीजिए। | હું હમણાં હવામાન સેવા સુધી પહોંચી શક્યો નહીં. કૃપા કરીને પછી ફરી પ્રયાસ કરો. |
| calendarEmpty | You have nothing scheduled today. | आज आपका कुछ भी तय नहीं है। | આજે તમારું કંઈ નક્કી નથી. |
| calendarToday · 1 event | You have 1 event today: Standup at 9:30 AM. | आज आपका 1 कार्यक्रम है: Standup सुबह 9:30 बजे। | આજે તમારો 1 કાર્યક્રમ છે: Standup સવારે 9:30 વાગ્યે. |
| calendarToday · 2 events | You have 2 events today. Standup at 9:30 AM, then Dentist at 4 PM. | आज आपके 2 कार्यक्रम हैं। Standup सुबह 9:30 बजे, फिर Dentist शाम 4 बजे। | આજે તમારા 2 કાર્યક્રમો છે. Standup સવારે 9:30 વાગ્યે, પછી Dentist સાંજે 4 વાગ્યે. |
| calendarToday · all day | You have 1 event today: Diwali all day. | आज आपका 1 कार्यक्रम है: Diwali पूरे दिन। | આજે તમારો 1 કાર્યક્રમ છે: Diwali આખો દિવસ. |
| calendarToday · 8 events | You have 8 events today. Meeting 1 at 9 AM, then Meeting 2 at 10 AM, then Meeting 3 at 11 AM, then Meeting 4 at 12 PM, then Meeting 5 at 1 PM, and 3 more. | आज आपके 8 कार्यक्रम हैं। Meeting 1 सुबह 9 बजे, फिर Meeting 2 सुबह 10 बजे, फिर Meeting 3 सुबह 11 बजे, फिर Meeting 4 दोपहर 12 बजे, फिर Meeting 5 दोपहर 1 बजे, और 3 और। | આજે તમારા 8 કાર્યક્રમો છે. Meeting 1 સવારે 9 વાગ્યે, પછી Meeting 2 સવારે 10 વાગ્યે, પછી Meeting 3 સવારે 11 વાગ્યે, પછી Meeting 4 બપોરે 12 વાગ્યે, પછી Meeting 5 બપોરે 1 વાગ્યે, અને 3 વધુ. |
| needUnlock | Please unlock your phone first, then ask again. | कृपया पहले अपना फ़ोन अनलॉक कीजिए, फिर दोबारा पूछिए। | કૃપા કરીને પહેલા તમારો ફોન અનલૉક કરો, પછી ફરી પૂછો. |
| noNotifications | You have no new notifications. | आपके कोई नए नोटिफिकेशन नहीं हैं। | તમારા કોઈ નવા નોટિફિકેશન નથી. |
| noNotificationsFrom | I don't see any notifications from Harsh. | मुझे Harsh का कोई नोटिफिकेशन नहीं दिख रहा। | મને Harsh તરફથી કોઈ નોટિફિકેશન દેખાતું નથી. |
| notificationsSummary · 1 | You have 1 notification, from Gmail. | आपके पास 1 नोटिफिकेशन है, Gmail से। | તમારી પાસે 1 નોટિફિકેશન છે, Gmail તરફથી. |
| notificationsSummary · 3 | You have 3 notifications: 2 from WhatsApp, 1 from Gmail. | आपके 3 नोटिफिकेशन हैं: WhatsApp से 2, Gmail से 1। | તમારી પાસે 3 નોટિફિકેશન છે: WhatsApp તરફથી 2, Gmail તરફથી 1. |
| notificationsFrom | From Harsh: Are you coming? I am outside. | Harsh की ओर से: Are you coming? I am outside. | Harsh તરફથી: Are you coming? I am outside. |
| briefingIntro | Good morning. Today is Saturday, 28 November 2026. | सुप्रभात। आज शनिवार, 28 नवंबर 2026 है। | સુપ્રભાત. આજે શનિવાર, 28 નવેમ્બર 2026 છે. |
| briefingReady (notification) | Good morning, your briefing is ready ▶ | सुप्रभात, आपकी ब्रीफिंग तैयार है ▶ | સુપ્રભાત, તમારી બ્રીફિંગ તૈયાર છે ▶ |
| briefingSkipped · Weather · Off | I skipped the weather because it is off. | मैंने मौसम छोड़ दिया क्योंकि यह बंद है। | મેં હવામાન છોડી દીધું કારણ કે તે બંધ છે. |
| briefingSkipped · Weather · Locked | I skipped the weather because your phone is locked. | मैंने मौसम छोड़ दिया क्योंकि आपका फ़ोन लॉक है। | મેં હવામાન છોડી દીધું કારણ કે તમારો ફોન લૉક છે. |
| briefingSkipped · Weather · Failed | I skipped the weather because I couldn't get it. | मैंने मौसम छोड़ दिया क्योंकि मैं इसे नहीं ला पाया। | મેં હવામાન છોડી દીધું કારણ કે હું તે મેળવી શક્યો નહીં. |
| briefingSkipped · Calendar · Off | I skipped your calendar because it is off. | मैंने आपका कैलेंडर छोड़ दिया क्योंकि यह बंद है। | મેં તમારું કેલેન્ડર છોડી દીધું કારણ કે તે બંધ છે. |
| briefingSkipped · Calendar · Locked | I skipped your calendar because your phone is locked. | मैंने आपका कैलेंडर छोड़ दिया क्योंकि आपका फ़ोन लॉक है। | મેં તમારું કેલેન્ડર છોડી દીધું કારણ કે તમારો ફોન લૉક છે. |
| briefingSkipped · Calendar · Failed | I skipped your calendar because I couldn't get it. | मैंने आपका कैलेंडर छोड़ दिया क्योंकि मैं इसे नहीं ला पाया। | મેં તમારું કેલેન્ડર છોડી દીધું કારણ કે હું તે મેળવી શક્યો નહીં. |
| briefingSkipped · Notifications · Off | I skipped your notifications because it is off. | मैंने आपके नोटिफिकेशन छोड़ दिया क्योंकि यह बंद है। | મેં તમારા નોટિફિકેશન છોડી દીધું કારણ કે તે બંધ છે. |
| briefingSkipped · Notifications · Locked | I skipped your notifications because your phone is locked. | मैंने आपके नोटिफिकेशन छोड़ दिया क्योंकि आपका फ़ोन लॉक है। | મેં તમારા નોટિફિકેશન છોડી દીધું કારણ કે તમારો ફોન લૉક છે. |
| briefingSkipped · Notifications · Failed | I skipped your notifications because I couldn't get it. | मैंने आपके नोटिफिकेशन छोड़ दिया क्योंकि मैं इसे नहीं ला पाया। | મેં તમારા નોટિફિકેશન છોડી દીધું કારણ કે હું તે મેળવી શક્યો નહીં. |
