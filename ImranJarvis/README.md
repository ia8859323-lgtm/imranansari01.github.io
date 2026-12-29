# Imran Jarvis AI — v3.0.0 (`ImranJarvis-v3.0.apk`)

**Skydive-स्टाइल रियल-टाइम वॉइस + विज़ुअल Android AI एजेंट** — हैंड्स-फ्री लगातार सुनने (`Wake-Word: "जार्विस"`), **120Hz GPU पॉइंटर ऐरो & टारगेट बॉक्स**, **सुधारित Hybrid Smart Scroll / Multi-Window क्लिक**, और **लेटेस्ट Gemini Interactions API (`gemini-helium`)** के साथ।

## v3.0.0 में नए फ़ीचर्स और मुख्य बग-फ़िक्स
- **Hands-Free लगातार लाइव सुनना (`JarvisOverlayService` + `JarvisWakeFilter`)**
  - एक बार **`LIVE सुनना`** चालू करें — बार-बार माइक बटन दबाने की ज़रूरत नहीं।
  - **स्मार्ट Wake-Word फ़िल्टर**: टीवी/कमरे की फ़ालतू बातें इग्नोर करता है और सिर्फ़ **"Jarvis" / "जार्विस"** सुनकर काम करता है (जवाब के बाद 15 सेकंड तक बिना "जार्विस" बोले लगातार बातचीत जारी रख सकते हैं!)।
  - **वॉइस इंटरप्ट (Skydive-स्टाइल)**: कोई भी एक्शन चलते समय *"रुको"* / *"stop"* बोलें — तुरंत रुक जाएगा!
  - TTS बोलते समय माइक अपने-आप म्यूट रहता है ताकि अपनी आवाज़ न सुने।
- **स्क्रॉलिंग, क्लिकिंग, टाइपिंग और टच के सभी मुख्य बग-फ़िक्स (`JarvisAccessibilityService`)**
  - **Awaited Gesture Callback**: हर टैप/स्वाइप अब Android के पूरे होने (`onCompleted`) का इंतज़ार करता है — कोई टच ड्रॉप या झूठा OK नहीं।
  - **Hybrid Smart Scroll**: कर्व्ड Bezier मानव-जैसे स्वाइप + `ACTION_SCROLL_FORWARD/BACKWARD` फ़ॉलबैक (YouTube Shorts, Reels, कमेंट शीट, Chrome, Settings में मक्खन जैसा स्क्रॉल)।
  - **Scored Social Click**: `"Like"` कभी `"Dislike"` पर नहीं दबेगा; हिंदी/अंग्रेज़ी समानार्थी शब्द + `ACTION_CLICK` → फिजिकल टैप फ़ॉलबैक।
  - **Multi-Window Tree**: YouTube कमेंट शीट, पॉपअप और डायलॉग को भी पढ़ता है।
  - **Smart Typing**: `ACTION_SET_TEXT` विफल होने पर Clipboard `ACTION_PASTE` फ़ॉलबैक।
  - **Double-Tap, Long-Press, और Custom Swipe** सपोर्ट।
- **120Hz GPU-Accelerated पॉइंटर ऐरो (`JarvisPointerOverlay`)**
  - OnePlus 11 पंच-होल कटआउट-अलाइनमेंट (`shortEdges`) और बिना CPU लैग के 120 FPS सायन ग्लो + **टारगेट हाईलाइट बॉक्स** + **डबल-टैप रिपल** + **लॉन्ग-प्रेस रिंग**।
- **लेटेस्ट Gemini Brain (`POST /v1/interactions`)**
  - डिफ़ॉल्ट **`gemini-helium`** (`gemini-4-neon`, `gemini-3.5-flash-lite`, `gemini-4-carbon`) + **1-टैप `API टेस्ट करें` बटन** + स्पष्ट हिंदी HTTP त्रुटि संदेश।
  - **Auto-Verify**: हर टैप/स्क्रॉल के बाद स्क्रीन बदली या नहीं यह जाँचकर खुद को ठीक करता है।
- **सख्त सुरक्षा लॉक (`JarvisSafetyGuard`)**
  - बैंकिंग/UPI/वॉलेट ऐप्स व पासवर्ड/PIN/OTP स्क्रीन पर ऑटो-क्लिक, टाइप और स्क्रीनशॉट-विज़न हमेशा ब्लॉक।
  - **`Post / Send / Delete से पहले पूछें`** (डिफ़ॉल्ट ON)।

## OnePlus 11 सेटअप (3 स्टेप्स)
1. `ImranJarvis-v3.0.apk` इंस्टॉल करके खोलें।
2. **ऑटोमेशन** टैब में **Imran Jarvis Screen Operator (Accessibility)** चालू करें और **फ़्लोटिंग Mini-HUD** ON करें।
3. **दिमाग** टैब में अपनी निजी **Gemini API Key** सेव करके **`API टेस्ट करें`** दबाएँ, फिर **Jarvis** टैब में **`LIVE सुनना`** ON करें — अब कहीं भी **"जार्विस..."** बोलकर फ़ोन चलाएँ!

*(यह प्रोजेक्ट OpenAI Skydive जैसे रियल-टाइम वॉइस + विज़ुअल कंप्यूटर-यूज़ कॉन्सेप्ट्स से प्रेरित होकर पूरी तरह से नया, सुरक्षित Android-नेटिव कोड है — इसमें किसी प्रोप्रायटरी कोड की कॉपी या हार्डकोडेड API Key नहीं है।)*
