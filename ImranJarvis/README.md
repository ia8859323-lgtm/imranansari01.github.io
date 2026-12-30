# Imran Jarvis AI — v4.0.0 (`ImranJarvis-v4.0.apk`)

**Gemini with Real Hands** — अब **रियल-टाइम `gemini-live-1` वॉइस कॉल** + **ऑनलाइन Remote Hand Bridge (`GeminiHandBridge`)** के साथ! जैसे Gemini लाइव कॉल पर रियल टाइम में बात करता है, ठीक वैसे ही अब वह **बोलते-बोलते आपका फ़ोन देख और कंट्रोल** भी कर सकता है।

## v4.0.0 में नए फ़ीचर्स
1. **📞 रियल-टाइम Gemini Live कॉल (`gemini-live-1` • `BidiGenerateContent` `v1beta`)**
   - **`Jarvis` टैब** या **फ़्लोटिंग Mini-HUD (`📞 CALL`)** से 1-टैप में लाइव कॉल शुरू करें — कोई PC या अलग सर्वर ज़रूरी नहीं!
   - **16 kHz Live Mic + Hardware AEC/NS/AGC → 24 kHz Live Gemini Voice** (`Fola` डिफ़ॉल्ट, साथ में `Puck`, `Charon`, `Kore`!) — प्राकृतिक हिंदी/Hinglish बातचीत और तुरंत **Barge-in / Interruption**!
   - **Live Screen Vision + Tool Calling**: हर एक्शन (`tap_element`, `tap_at`, `double_tap`, `long_press`, `scroll`, `swipe`, `type_text`, `open_app`, `navigate`, `device_control`) के बाद ऑटो-वेरिफ़ाई और नई स्क्रीन Gemini को भेजी जाती है ताकि वह खुद देखकर अगला स्टेप ले।
   - **Smart Hand (`LOW` + `NON_BLOCKING`)** और **Turbo (`MINIMAL`)** दोनों मोड।
2. **⇄ ऑनलाइन Remote Hand Link (`लिंक` टैब + `GeminiHandBridge`)**
   - अपने फ़ोन को 6-अक्षर के **Room Code** से `GeminiHandBridge` Node.js रिले और ब्राउज़र **Live Console** से जोड़ें।
   - PC/ब्राउज़र पर लाइव Gemini Live से बात करें या मिरर स्क्रीन पर सीधे क्लिक/स्वाइप करें — फ़ोन रियल टाइम में काम करेगा!
3. **🔒 पहले जैसी सख्त सुरक्षा (`JarvisSafetyGuard`)**
   - बैंकिंग / UPI / वॉलेट ऐप्स और पासवर्ड/PIN/OTP फ़ील्ड पर ऑटो-क्लिक, टाइप और स्क्रीनशॉट हमेशा ब्लॉक।
   - `Post / Send / Delete` से पहले पुष्टि बटन (डिफ़ॉल्ट ON)।

## महत्वपूर्ण नोट
Google के Play Store वाले ऑफिशियल बंद Gemini ऐप में थर्ड-पार्टी Accessibility प्लगइन नहीं जोड़े जा सकते। इसलिए `ImranJarvis v4.0` Google के आधिकारिक **Gemini Live API (`gemini-live-1`)** का उपयोग करके बिल्कुल वही रियल-टाइम वॉइस अनुभव + रियल फ़ोन कंट्रोल देता है।

## सेटअप (OnePlus 11)
1. `ImranJarvis-v4.0.apk` इंस्टॉल करें।
2. **ऑटो** टैब में **Screen Operator (Accessibility)** और **Mini-HUD** चालू करें।
3. **दिमाग** टैब में अपनी निजी **Gemini API Key** सेव करें (वही Key Live कॉल में काम करेगी)।
4. **Jarvis** टैब में **`Live कॉल चालू करें`** दबाएँ (या **लिंक** टैब में Remote Bridge से जोड़ें)!
