# Imran Jarvis AI — v2.0.0 (`ImranJarvis-v2.0.apk`)

हिंदी / Hinglish / English में चलने वाला पर्सनल Android AI एजेंट — लेटेस्ट **Gemini Interactions API (`gemini-helium`)**, **फ़्लोटिंग Mini-HUD**, **एनिमेटेड पॉइंटर ऐरो**, और **लाइव स्क्रीन-विज़न** के साथ।

## v2.0.0 में नए फ़ीचर्स
- **Latest Gemini Brain (`POST /v1/interactions`)**
  - डिफ़ॉल्ट मॉडल: **`gemini-helium`** (तेज़, स्मार्ट, एजेंटिक कंट्रोल)
  - चुनने योग्य मॉडल: `gemini-4-neon`, `gemini-3.5-flash-lite`, `gemini-4-carbon`
  - यूज़र अपनी निजी Gemini API Key `दिमाग` टैब में सेव करता है (APK या GitHub में कोई Key हार्डकोड नहीं है)।
- **फ़्लोटिंग Mini-HUD एजेंट (ऐप के बाहर से सीधे कंट्रोल)**
  - YouTube, Shorts, Instagram Reels या किसी भी ऐप के ऊपर ड्रैगेबल **`J` बबल**।
  - टैप करने पर Mini-HUD खुलता है: **Voice Mic**, **Text Input**, **Live Step Status**, **Confirm/Cancel कार्ड**, और **Quick Pills (`↓ नीचे`, `↑ ऊपर`, `लाइक`, `कमेंट`, `← बैक`, `⌂ होम`)**।
- **एनिमेटेड सायन पॉइंटर ऐरो (`JarvisPointerOverlay`)**
  - हर टैप से पहले चमकता पॉइंटर ऐरो + रिपल रिंग + एक्शन लेबल पिल स्क्रीन के ठीक `(x, y)` कोऑर्डिनेट पर जाता है।
  - स्क्रॉल/स्वाइप करते समय ऐरो स्क्रॉल पाथ के साथ स्लाइड करता है।
- **लाइव स्क्रीन-विज़न (Android 11+ `AccessibilityService.takeScreenshot()`)**
  - बिना अतिरिक्त स्क्रीन-रिकॉर्डिंग पॉपअप के (OnePlus 11 Android 13–15 पर) स्क्रीन देखकर और UI ट्री `[id]` के साथ मिलकर सटीक बटन/आइकन टैप करता है।
- **इंसानों जैसा मल्टी-स्टेप ऑपरेटर (`JarvisAgentExecutor`, अधिकतम 8 स्टेप्स)**
  - YouTube/सोशल ऐप्स पर *लाइक करो*, *कमेंट खोलो*, *अच्छा कमेंट लिखो*, *स्क्रॉल करो*, *सर्च करो*, *सब्सक्राइब करो* जैसे कमांड स्टेप-बाय-स्टेप पूरा करता है।
- **सख्त सुरक्षा लॉक (`JarvisSafetyGuard`)**
  - बैंकिंग/UPI/वॉलेट ऐप्स (GPay, PhonePe, Paytm, BHIM, ICICI, HDFC, SBI, Axis, ImranCoinWallet) और पासवर्ड/PIN/OTP स्क्रीन पर ऑटो-क्लिक, टाइप और स्क्रीनशॉट-विज़न हमेशा ब्लॉक रहते हैं।
  - **`Post / Send / Delete से पहले पूछें`** स्विच (डिफ़ॉल्ट ON) — पब्लिक कमेंट पोस्ट या मैसेज भेजने से पहले HUD पर Confirm/Cancel बटन आता है।

## OnePlus 11 पर सेटअप (3 स्टेप्स)
1. `ImranJarvis-v2.0.apk` इंस्टॉल करें और खोलें।
2. **ऑटोमेशन** टैब में:
   - `Accessibility चालू करें` → **Imran Jarvis Screen Operator** ON करें।
   - `फ़्लोटिंग Jarvis Mini-HUD` चालू करें (`Display over other apps` अनुमति दें)।
3. **दिमाग** टैब में अपनी निजी Gemini API Key (Google AI Studio से) पेस्ट करके सेव करें।

## बिल्ड & वेरिफ़िकेशन
- Package: `com.imran.jarvis` (`versionCode = 2`, `versionName = "2.0.0"`)
- `minSdk = 26`, `targetSdk = 35`
- No hardcoded API keys or passwords.
